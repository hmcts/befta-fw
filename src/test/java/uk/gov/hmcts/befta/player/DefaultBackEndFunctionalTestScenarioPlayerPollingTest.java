package uk.gov.hmcts.befta.player;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.cucumber.java.Scenario;
import io.restassured.RestAssured;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.befta.BeftaMain;
import uk.gov.hmcts.befta.TestAutomationConfig;
import uk.gov.hmcts.befta.TestAutomationConfig.ResponseHeaderCheckPolicy;
import uk.gov.hmcts.befta.data.HttpTestData;
import uk.gov.hmcts.befta.data.RequestData;
import uk.gov.hmcts.befta.data.ResponseData;
import uk.gov.hmcts.befta.exception.FunctionalTestException;
import uk.gov.hmcts.befta.factory.BeftaScenarioContextFactory;
import uk.gov.hmcts.befta.util.DynamicValueInjector;
import uk.gov.hmcts.common.TestUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;

class DefaultBackEndFunctionalTestScenarioPlayerPollingTest {

    private static final String OPERATION = "read";
    private static final String PRODUCT = "test service";

    private final BackEndFunctionalTestScenarioContext context = new BackEndFunctionalTestScenarioContext();
    private final Scenario scenario = mock(Scenario.class);
    private HttpServer server;
    private TestAutomationConfig originalConfig;
    private DefaultBackEndFunctionalTestScenarioPlayer player;

    @BeforeEach
    void startServer() throws IOException {
        originalConfig = BeftaMain.getConfig();
        var config = spy(TestAutomationConfig.INSTANCE);
        doReturn(ResponseHeaderCheckPolicy.IGNORE).when(config).getResponseHeaderCheckPolicy();
        BeftaMain.setConfig(config);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
        BeftaMain.setConfig(originalConfig);
    }

    @Test
    void retriesTheSameRequestAndKeepsTheFirstMatchingResponse() throws Exception {
        var queries = new ConcurrentLinkedQueue<String>();
        var requests = new AtomicInteger();
        server.createContext("/poll", exchange -> {
            queries.add(exchange.getRequestURI().getRawQuery());
            respond(exchange, 200, requests.incrementAndGet() > 1 ? "{\"ready\":true}" : "{\"ready\":false}");
        });
        prepareRequest("/poll?limit=10", Map.of("ready", true));

        player.pollTheOperationUntilExpected(OPERATION, PRODUCT, 3, "wait for indexing");

        assertEquals(List.of("limit=10", "limit=10"), new ArrayList<>(queries));
        assertEquals(Map.of("ready", true), context.getTheResponse().getBody());
    }

    @Test
    void retriesAMismatchAndAConnectionResetInThePollingLoop() throws Exception {
        var requests = new AtomicInteger();
        var attempts = new AtomicInteger();
        server.createContext("/poll", exchange -> respond(exchange, 200,
                requests.incrementAndGet() > 1 ? "{\"ready\":true}" : "{\"ready\":false}"));
        var originalFilters = List.copyOf(RestAssured.filters());
        try {
            RestAssured.filters((request, response, filter) -> {
                if (attempts.incrementAndGet() == 2) {
                    throw new UncheckedIOException(new SocketException("Connection reset"));
                }
                return filter.next(request, response);
            });
            prepareRequest("/poll", Map.of("ready", true));

            player.pollTheOperationUntilExpected(OPERATION, PRODUCT, 5, "wait for indexing");

            assertEquals(3, attempts.get());
            assertEquals(2, requests.get());
            assertEquals(Map.of("ready", true), context.getTheResponse().getBody());
        } finally {
            RestAssured.replaceFiltersWith(originalFilters);
        }
    }

    @Test
    void boundsReadingAStreamingBodyAndPreservesTheLastMismatch() throws Exception {
        var requests = new AtomicInteger();
        var streaming = new CountDownLatch(1);
        server.createContext("/poll", exchange -> {
            if (requests.incrementAndGet() == 1) {
                respond(exchange, 202, "{}");
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, 0);
            streaming.countDown();
            try (var output = exchange.getResponseBody()) {
                for (int i = 0; i < 60; i++) {
                    output.write(' ');
                    output.flush();
                    Thread.sleep(100);
                }
                output.write("{\"ready\":true}".getBytes(StandardCharsets.UTF_8));
            } catch (IOException ignored) {
                // The client's deadline closes the streamed response.
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        prepareRequest("/poll", Map.of("ready", true));
        long start = System.nanoTime();

        var failure = assertThrows(FunctionalTestException.class,
                () -> player.pollTheOperationUntilExpected(OPERATION, PRODUCT, 2, "wait for indexing"));

        assertEquals(0, streaming.getCount());
        assertTrue(Duration.ofNanos(System.nanoTime() - start).compareTo(Duration.ofSeconds(4)) < 0);
        assertTrue(failure.getMessage().contains("The final request exceeded the deadline."));
        assertTrue(failure.getMessage().contains("Response code mismatch, expected: 200, actual: 202"));
    }

    @Test
    void surfacesAFixtureResolutionFailureWithoutRetrying() throws Exception {
        var requests = new AtomicInteger();
        server.createContext("/poll", exchange -> respond(exchange, 200, requests.incrementAndGet() > 1
                ? "{\"items\":[{\"id\":100},{\"id\":200}]}" : "{\"items\":[{\"id\":100}]}"));
        prepareRequest("/poll", Map.of("items", List.of(Map.of("id", 100),
                Map.of("id", "${[scenarioContext][testData][actualResponse][body][items][1][id]}"))));

        assertThrows(IndexOutOfBoundsException.class,
                () -> player.pollTheOperationUntilExpected(OPERATION, PRODUCT, 3, "wait for the second item"));
        assertEquals(1, requests.get());
    }

    @Test
    void surfacesAnInvalidResponseWithoutRetrying() throws Exception {
        var requests = new AtomicInteger();
        server.createContext("/poll", exchange -> {
            requests.incrementAndGet();
            respond(exchange, 200, "{");
        });
        prepareRequest("/poll", Map.of("ready", true));

        var failure = assertThrows(FunctionalTestException.class,
                () -> player.pollTheOperationUntilExpected(OPERATION, PRODUCT, 3, "wait for indexing"));
        assertEquals("Can't convert the body to JSON.", failure.getMessage());
        assertEquals(1, requests.get());
    }

    @Test
    void propagatesAnInterruptionDuringTheRetryPause() throws Exception {
        server.createContext("/poll", exchange -> respond(exchange, 202, "{}"));
        var responseStored = new CountDownLatch(1);
        doAnswer(invocation -> {
            responseStored.countDown();
            return null;
        }).when(scenario).log(startsWith("Response:\n"));
        prepareRequest("/poll", Map.of("ready", true));
        var failure = new AtomicReference<Throwable>();
        var thread = Thread.ofPlatform().daemon().start(() -> {
            try {
                player.pollTheOperationUntilExpected(OPERATION, PRODUCT, 15, "wait for indexing");
            } catch (Exception exception) {
                failure.set(exception);
            }
        });
        try {
            assertTrue(responseStored.await(5, TimeUnit.SECONDS));
        } finally {
            thread.interrupt();
            thread.join(TimeUnit.SECONDS.toMillis(5));
        }
        assertInstanceOf(InterruptedException.class, failure.get());
    }

    private void prepareRequest(String path, Map<String, Object> expectedBody) throws Exception {
        try (var factory = mockStatic(BeftaScenarioContextFactory.class)) {
            factory.when(BeftaScenarioContextFactory::createBeftaScenarioContext).thenReturn(context);
            player = new DefaultBackEndFunctionalTestScenarioPlayer();
        }
        player.cucumberPrepare(scenario);
        var expected = new ResponseData();
        expected.setResponseCode(200);
        expected.setBody(new LinkedHashMap<>(expectedBody));
        var testData = new HttpTestData();
        testData.setOperationName(OPERATION);
        testData.setProductName(PRODUCT);
        testData.setMethod("GET");
        testData.setUri("http://127.0.0.1:" + server.getAddress().getPort() + path);
        testData.setRequest(new RequestData());
        testData.setExpectedResponse(expected);
        context.testData = testData;
        context.setTheRequest(RestAssured.given());
        TestUtils.setFieldWithReflection(context,
                BackEndFunctionalTestScenarioContext.class.getDeclaredField("dynamicValueInjector"),
                new DynamicValueInjector(null, testData, context));
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
