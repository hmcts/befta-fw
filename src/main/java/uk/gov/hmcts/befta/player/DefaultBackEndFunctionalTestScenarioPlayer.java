package uk.gov.hmcts.befta.player;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.rholder.retry.Attempt;
import com.github.rholder.retry.RetryException;
import com.github.rholder.retry.RetryListener;
import com.github.rholder.retry.Retryer;
import com.github.rholder.retry.RetryerBuilder;
import com.github.rholder.retry.StopStrategies;
import com.github.rholder.retry.StopStrategy;
import com.github.rholder.retry.WaitStrategies;
import com.github.rholder.retry.WaitStrategy;
import com.google.common.base.Predicates;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.RestAssured;
import io.restassured.http.Method;
import io.restassured.response.Response;
import io.restassured.specification.QueryableRequestSpecification;
import io.restassured.specification.RequestSpecification;
import io.restassured.specification.SpecificationQuerier;
import org.apache.commons.collections4.map.HashedMap;
import org.apache.commons.lang3.math.NumberUtils;
import org.apache.http.NoHttpResponseException;
import org.apache.http.conn.ConnectTimeoutException;
import org.apache.http.impl.EnglishReasonPhraseCatalog;
import org.aspectj.util.FileUtil;
import org.junit.Assert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import uk.gov.hmcts.befta.AuthenticationRetryConfiguration;
import uk.gov.hmcts.befta.BeftaMain;
import uk.gov.hmcts.befta.TestAutomationConfig;
import uk.gov.hmcts.befta.TestAutomationConfig.ResponseHeaderCheckPolicy;
import uk.gov.hmcts.befta.data.FileInBody;
import uk.gov.hmcts.befta.data.HttpTestData;
import uk.gov.hmcts.befta.data.RequestData;
import uk.gov.hmcts.befta.data.ResponseData;
import uk.gov.hmcts.befta.data.UserData;
import uk.gov.hmcts.befta.exception.FeatureToggleCheckFailureException;
import uk.gov.hmcts.befta.exception.FunctionalTestException;
import uk.gov.hmcts.befta.exception.InvalidTestDataException;
import uk.gov.hmcts.befta.exception.UnconfirmedApiCallException;
import uk.gov.hmcts.befta.exception.UnconfirmedDataSpecException;
import uk.gov.hmcts.befta.factory.BeftaScenarioContextFactory;
import uk.gov.hmcts.befta.featuretoggle.FeatureToggleService;
import uk.gov.hmcts.befta.featuretoggle.ScenarioFeatureToggleInfo;
import uk.gov.hmcts.befta.util.BeftaUtils;
import uk.gov.hmcts.befta.util.DynamicValueInjector.MissingPollResponseDataException;
import uk.gov.hmcts.befta.util.EnvironmentVariableUtils;
import uk.gov.hmcts.befta.util.JsonUtils;
import uk.gov.hmcts.befta.util.MapVerificationResult;
import uk.gov.hmcts.befta.util.MapVerifier;
import uk.gov.hmcts.befta.util.Retryable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.text.DecimalFormat;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;

public class DefaultBackEndFunctionalTestScenarioPlayer implements BackEndFunctionalTestAutomationDSL {

    static final String HTTP_S_REGEX = "^(http|https):.*";
    static final String PREREQUISITE_SPEC = "As a prerequisite";

    static final String BEFTA_RETRY_TRANSPORT_FAILURE_MAX_ATTEMPTS = "BEFTA_RETRY_TRANSPORT_FAILURE_MAX_ATTEMPTS";
    static final String BEFTA_RETRY_TRANSPORT_FAILURE_DELAY = "BEFTA_RETRY_TRANSPORT_FAILURE_DELAY";
    private static final int DEFAULT_TRANSPORT_FAILURE_MAX_ATTEMPTS = 3;
    private static final long DEFAULT_TRANSPORT_FAILURE_DELAY_MILLIS = 1000L;
    private static final long POLL_INTERVAL_MILLIS = 500;
    private static final ExecutorService POLLING_REQUESTS = Executors.newVirtualThreadPerTaskExecutor();

    private Logger logger = LoggerFactory.getLogger(DefaultBackEndFunctionalTestScenarioPlayer.class);

    private final BackEndFunctionalTestScenarioContext scenarioContext;
    private Scenario scenario;
    private ObjectMapper mapper = new ObjectMapper();

    public DefaultBackEndFunctionalTestScenarioPlayer() {
        RestAssured.useRelaxedHTTPSValidation();
        scenarioContext = BeftaScenarioContextFactory.createBeftaScenarioContext();
    }

    @Before
    public void cucumberPrepare(Scenario scenario) {
        this.scenario = scenario;
        FeatureToggleService<Scenario, ScenarioFeatureToggleInfo> toggleService = BeftaMain.getFeatureToggleService();
        if (toggleService != null) {
            try {
                ScenarioFeatureToggleInfo toggleInfo = toggleService.getToggleStatusFor(scenario);
                if (toggleInfo != null && !toggleInfo.shouldScenarioBeRun()) {
                    BeftaUtils.skipScenario(scenario, toggleInfo);
                }
            } catch (FeatureToggleCheckFailureException e) {
                BeftaUtils.defaultLog(
                        scenario,
                        "Feature toggle check failed, will assume toggle on and run the scenario. Failure message: "
                                + e.getMessage());
            }
        }
    }

    @Override
    @Given("an appropriate test context as detailed in the test data source")
    public void initializeAppropriateTestContextAsDetailedInTheTestDataSource() {
        scenarioContext.initializeTestDataFor(scenario);
        String logPrefix = scenarioContext.getCurrentScenarioTag() + ": Test data ";
        if (scenarioContext.getTestData() != null) {
            logger.info(logPrefix + "was loaded successfully");
        } else {
            logger.info(logPrefix + "was not found");
        }
    }

    @Override
    @Given("a case that has just been created as in [{}]")
    public void createCaseWithTheDataProvidedInATestDataObject(String caseCreationDataId) throws IOException {
        createCase("to create a full case", caseCreationDataId);
    }

    @Override
    @Given("a case [{}] created as in [{}]")
    public void createCaseWithTheDataProvidedInATestDataObject(String specAboutCase, String caseCreationDataId)
            throws IOException {
        createCase(specAboutCase, caseCreationDataId);
    }

    private void createCase(String specAboutCase, String caseCreationDataId) throws IOException {
        String accompanyingTokenCreationDataId = caseCreationDataId + "_Token_Creation";
        HttpTestData tokenCreationData = BackEndFunctionalTestScenarioContext.DATA_SOURCE
                .getDataForTestCall(accompanyingTokenCreationDataId);
        if (tokenCreationData == null) {
            accompanyingTokenCreationDataId = "Standard_Token_Creation_Data_For_Case_Creation";
        }
        performAndVerifyTheExpectedResponseForAnApiCall("to create a token for case creation",
                accompanyingTokenCreationDataId);
        performAndVerifyTheExpectedResponseForAnApiCall(specAboutCase, caseCreationDataId);
    }

    @Override
    @Given("a user [{}]")
    @Given("a user with [{}]")
    public void verifyThatThereIsAUserInTheContextWithAParticularSpecification(String specificationAboutAUser) {
        verifyThatThereIsAUserInTheContextWithAParticularSpecification(this.scenarioContext, specificationAboutAUser);
    }

    private void verifyThatThereIsAUserInTheContextWithAParticularSpecification(
            BackEndFunctionalTestScenarioContext scenarioContext, String specificationAboutAUser) {
        boolean doesTestDataMeetSpec = scenarioContext.getTestData().meetsSpec(specificationAboutAUser);
        if (!doesTestDataMeetSpec) {
            throw new UnconfirmedDataSpecException(specificationAboutAUser);
        }

        Entry<String, UserData> userDataEntry = scenarioContext.getNextUserToAuthenticate();

        if (userDataEntry != null) {
            verifyTheUserBeingSpecifiedInTheContext(scenarioContext, userDataEntry.getKey(), userDataEntry.getValue());
        } else {
            String message = "The user [" + specificationAboutAUser
                    + "] will not be verified with authentication as it is not listed in test data.";
            scenario.log(message);
            logger.warn(message);
        }
    }

    @Override
    @Given("[{}] in the context of the scenario")
    @Given("[{}] in the context")
    public void verifyThatASpecificationAboutScenarioContextIsConfirmed(String specificationAboutScenarioContext) {
        if (specificationAboutScenarioContext.toLowerCase().startsWith("a user ")) {
            verifyThatThereIsAUserInTheContextWithAParticularSpecification(specificationAboutScenarioContext);
        } else {
            boolean doesTestDataMeetSpec = scenarioContext.getTestData().meetsSpec(specificationAboutScenarioContext);
            if (!doesTestDataMeetSpec) {
                throw new UnconfirmedDataSpecException(specificationAboutScenarioContext);
            }
        }
    }

    @Override
    @When("a request is prepared with appropriate values")
    public void prepareARequestWithAppropriateValues() throws IOException {
        runPrerequisitesSpecifiedInTheContext(this.scenarioContext);
        prepareARequestWithAppropriateValues(this.scenarioContext);
    }

    private void prepareARequestWithAppropriateValues(BackEndFunctionalTestScenarioContext scenarioContext)
            throws IOException {
        scenarioContext.injectDataFromContextBeforeApiCall();
        RequestSpecification raRequest = buildRestAssuredRequestWith(scenarioContext.getTestData());

        scenarioContext.setTheRequest(raRequest);
        scenario.log(
                "Request prepared with the following variables: "
                + JsonUtils.getPrettyJsonFromObject(scenarioContext.getTestData().getRequest()));
    }

    private void runPrerequisitesSpecifiedInTheContext(final BackEndFunctionalTestScenarioContext scenarioContext)
            throws IOException {

        List<Object> prerequisites = scenarioContext.getTestData().getPrerequisites();

        if (prerequisites != null && !prerequisites.isEmpty()) {
            scenario.log("Prerequisite processing started: [" + scenarioContext.getContextId() + "]");

            // prerequisites as list of objects
            for (Object prerequisite : prerequisites) {
                // if prerequisite is just a string
                if (prerequisite instanceof String) {
                    String prerequisiteAsString = (String) prerequisite;
                    runSinglePrerequisite(scenarioContext, prerequisiteAsString, prerequisiteAsString);

                    // if prerequisites is a map of pairs: "context_id": "test_data_id"
                } else if (prerequisite instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, String> prerequisiteAsMap = (Map<String, String>) prerequisite;
                    for (Map.Entry<String, String> prerequisiteAsEntry : prerequisiteAsMap.entrySet()) {
                        runSinglePrerequisite(scenarioContext, prerequisiteAsEntry.getKey(),
                                prerequisiteAsEntry.getValue());
                    }

                } else {
                    throw new FunctionalTestException("Unrecognised prerequisite data type");
                }
            }

            scenario.log("Prerequisite processing complete: [" + scenarioContext.getContextId() + "]");
        }
    }

    private void runSinglePrerequisite(final BackEndFunctionalTestScenarioContext parentContext, String subcontextId,
            String testDataId) throws IOException {

        checkCyclicPrerequisiteDependency(parentContext, subcontextId);

        // avoid undesirable re-execution
        if (shouldExecutePrerequisite(parentContext, subcontextId)) {
            scenario.log("Prerequisite: [" + parentContext.getContextId() + "].[" + subcontextId
                    + "] from ["
                    + testDataId + "]");
            performAndVerifyTheExpectedResponseForAnApiCall(parentContext, PREREQUISITE_SPEC, testDataId, subcontextId);
        } else {
            scenario.log("Skipping prerequisite: [" + parentContext.getContextId() + "].[" + subcontextId + "]");
        }
    }

    private boolean shouldExecutePrerequisite(BackEndFunctionalTestScenarioContext parentContext, String subcontextId) {
        boolean prerequisiteAlreadyDefined = parentContext.getChildContexts().containsKey(subcontextId);
        boolean prerequisiteAlreadyExecuted = prerequisiteAlreadyDefined
                && parentContext.getChildContexts().get(subcontextId).getTestData().getActualResponse() != null;
        return !prerequisiteAlreadyExecuted;
    }

    private void checkCyclicPrerequisiteDependency(BackEndFunctionalTestScenarioContext parentContext,
            String subcontextId) {

        if (subcontextId.equals(parentContext.getContextId())) {
            throw new InvalidTestDataException(
                    "Cyclic dependency discovered for prerequisite with contextId: " + subcontextId);
        } else if (parentContext.getParentContext() != null) {
            checkCyclicPrerequisiteDependency(parentContext.getParentContext(), subcontextId);
        }
    }

    private RequestSpecification buildRestAssuredRequestWith(HttpTestData testData) throws IOException {
        RequestSpecification aRequest = RestAssured.given();

        try {
            Method.valueOf(testData.getMethod().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new FunctionalTestException("Method '" + testData.getMethod() + "' in test data file not recognised");
        }

        RequestData requestData = testData.getRequest();
        if (requestData.getHeaders() != null) {
            requestData.getHeaders().forEach((header, value) -> aRequest.header(header, value));
        }

        if (requestData.getPathVariables() != null) {
            requestData.getPathVariables().forEach((pathVariable, value) -> aRequest.pathParam(pathVariable, value));
        }

        if (requestData.getQueryParams() != null) {
            requestData.getQueryParams().forEach((queryParam, value) -> aRequest.queryParam(queryParam, value));
        }

        if (requestData.getBody() != null) {
            buildRequestBody(aRequest, requestData);
        }
        return aRequest;
    }

    private void buildRequestBody(RequestSpecification request, RequestData requestData) throws IOException {

        Object requestBodyContent = requestData.getBody();
        if (requestData.getBody().containsKey("arrayInMap"))
            requestBodyContent = requestData.getBody().get("arrayInMap");

        if (requestData.isMultipart()) {
            if (requestBodyContent instanceof List<?>) {
                for (Object object : (List<?>) requestBodyContent) {
                    putMultipartToRequest(request, object);
                }
            } else {
                putMultipartToRequest(request, requestBodyContent);

            }
        } else {
            request.body(mapper.writeValueAsBytes(requestBodyContent));
        }
    }

    private void putMultipartToRequest(RequestSpecification request, Object multipartObject) {
        @SuppressWarnings("unchecked")
        Map<String, String> multipartInfo = (Map<String, String>) multipartObject;
        String controlName = multipartInfo.get("key");
        Object multipartValue = multipartInfo.get("value");

        File fileToUpload = null;
        Boolean deleteAfterUpload = true;
        try {
            if (multipartInfo.containsKey("filePath")) {
                fileToUpload = BeftaUtils.getClassPathResourceIntoTemporaryFile(multipartInfo.get("filePath"));
                multipartValue = fileToUpload;
            } else if (multipartInfo.containsKey("localFilePath")) {
                fileToUpload = new File(multipartInfo.get("localFilePath"));
                multipartValue = fileToUpload;
                deleteAfterUpload = false;
            }
            request.multiPart(controlName, multipartValue);
        } catch (Exception e) {
            throw new FunctionalTestException("Failed to put multi-part into the request: " + controlName, e);
        } finally {
            if (fileToUpload != null && deleteAfterUpload) {
                fileToUpload.deleteOnExit();
            }
        }
    }

    @Override
    @When("the request [{}]")
    public void verifyTheRequestInTheContextWithAParticularSpecification(String requestSpecification) {
        verifyTheRequestInTheContextWithAParticularSpecification(this.scenarioContext, requestSpecification);
    }

    private void verifyTheRequestInTheContextWithAParticularSpecification(
            BackEndFunctionalTestScenarioContext scenarioContext, String requestSpecification) {
        if (!scenarioContext.getTestData().meetsSpec(requestSpecification)) {
            throw new UnconfirmedDataSpecException(requestSpecification);
        }
    }

    @Override
    @When("it is submitted to call the [{}] operation of [{}]")
    public void submitTheRequestToCallAnOperationOfAProduct(String operation, String productName) throws IOException {
        submitTheRequestToCallAnOperationOfAProduct(this.scenarioContext, operation, productName);
    }

    @Override
    @When("it is submitted to call the [{}] operation of [{}] with a delay of [{}] seconds [{}] the call")
    public void submitTheRequestToCallAnOperationOfAProductWithDelay(String operation, String productName, int delay,
                                                                     String delayPosition) throws IOException, InterruptedException {
        long delayInMillisecond = delay * 1000L;
        boolean isAfter = "after".equalsIgnoreCase(delayPosition);

        // Delay before the request if specified
        if (!isAfter) {
            logger.info("Delaying {} seconds before executing the '{}' operation on the '{}'", delay, operation,
                    productName);
            Thread.sleep(delayInMillisecond);
        }

        // Perform the request
        submitTheRequestToCallAnOperationOfAProduct(this.scenarioContext, operation, productName);

        // Delay after the request if specified
        if (isAfter) {
            logger.info("Delaying {} seconds after executing the '{}' operation on the '{}'", delay, operation,
                    productName);
            Thread.sleep(delayInMillisecond);
        }
    }

    /**
     * Replays the prepared request, so this step is only suitable for operations that are safe to repeat.
     */
    @When("it polls the [{}] operation of [{}] for up to [{int}] seconds [{}]")
    public void pollTheOperationUntilExpected(String operationName, String productName, int timeoutSeconds,
                                               String reason) throws IOException, InterruptedException {
        if (timeoutSeconds <= 0) {
            throw new IllegalArgumentException("Expected response polling requires a positive timeout");
        }
        HttpTestData testData = scenarioContext.getTestData();
        confirmOperation(testData, operationName, productName);
        if (scenarioContext.getTheRequest() == null) {
            throw new FunctionalTestException("Prepare the request before polling " + operationName);
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        var poll = new ResponsePoll(testData, deadline);
        var retryer = RetryerBuilder.<Boolean>newBuilder()
                .retryIfResult(matches -> !matches)
                .withStopStrategy(attempt -> System.nanoTime() >= deadline)
                .withWaitStrategy(attempt -> Math.min(POLL_INTERVAL_MILLIS, Math.max(0,
                        TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime()))))
                .build();
        try {
            retryer.call(poll::check);
        } catch (RetryException deadlineReached) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Interrupted while polling " + operationName + " of " + productName);
            }
            throw new FunctionalTestException("Timed out waiting up to " + timeoutSeconds + " seconds for "
                    + operationName + " of " + productName + " (" + reason + ") after " + poll.attempts
                    + " attempts. Last mismatch: " + poll.lastMismatch + poll.transportIssue);
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof InterruptedException interrupted) {
                throw interrupted;
            }
            if (failure.getCause() instanceof IOException ioException) {
                throw ioException;
            }
            if (failure.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new FunctionalTestException("Could not poll " + operationName + " of " + productName,
                    failure.getCause());
        }
    }

    private final class ResponsePoll {
        private final HttpTestData testData;
        private final ResponseData expectedTemplate;
        private final long deadline;
        private int attempts;
        private String lastMismatch = "no response received";
        private String transportIssue = "";

        private ResponsePoll(HttpTestData testData, long deadline) {
            this.testData = testData;
            this.expectedTemplate = testData.getExpectedResponse();
            this.deadline = deadline;
        }

        private boolean check() throws IOException, InterruptedException {
            if (System.nanoTime() >= deadline) {
                return false;
            }
            RequestSpecification request = buildRestAssuredRequestWith(testData);
            setBaseUriIfRelative(request, testData.getUri());
            QueryableRequestSpecification queryableRequest = SpecificationQuerier.query(request);
            attempts++;
            transportIssue = "";
            var attempt = POLLING_REQUESTS.submit(() -> send(request, queryableRequest));
            try {
                ResponseData candidate = attempt.get(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                // Expressions can refer to this attempt's response, so resolve a fresh copy of the fixture.
                testData.setExpectedResponse(new ResponseData(expectedTemplate));
                storeResponse(scenarioContext, queryableRequest, candidate);
                try {
                    scenarioContext.injectDataFromContextAfterPoll();
                    verifyThatTheResponseHasAllTheDetailsAsExpected(scenarioContext);
                    return System.nanoTime() <= deadline;
                } catch (AssertionError | MissingPollResponseDataException mismatch) {
                    lastMismatch = mismatch.getMessage();
                    return false;
                }
            } catch (TimeoutException timeout) {
                attempt.cancel(true);
                transportIssue = " The final request exceeded the deadline.";
                return false;
            } catch (ExecutionException failure) {
                Throwable cause = failure.getCause();
                if (cause instanceof TimeoutException) {
                    transportIssue = " The final request exceeded the deadline.";
                    return false;
                }
                if (isTransientTransportFailure(cause) || cause instanceof SocketTimeoutException
                        || cause instanceof ConnectTimeoutException) {
                    transportIssue = " The final request failed with " + cause.getClass().getSimpleName() + ".";
                    return false;
                }
                throw new FunctionalTestException("Execution exception when polling " + testData.getUri(), cause);
            } catch (InterruptedException interrupted) {
                attempt.cancel(true);
                throw interrupted;
            }
        }

        private ResponseData send(RequestSpecification request, QueryableRequestSpecification queryableRequest)
                throws IOException, TimeoutException {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                throw new TimeoutException();
            }
            int timeoutMillis = (int) Math.min(Integer.MAX_VALUE,
                    TimeUnit.NANOSECONDS.toMillis(remaining - 1) + 1);
            var config = queryableRequest.getConfig();
            request.config(config.httpClient(config.getHttpClientConfig()
                    .setParam("http.connection.timeout", timeoutMillis)
                    .setParam("http.socket.timeout", timeoutMillis)));
            Response response = request.request(testData.getMethod(), testData.getUri());
            // REST Assured may hand back a stream. Consume it before the worker returns.
            return convertRestAssuredResponseToBeftaResponse(expectedTemplate, response, logger::debug);
        }
    }

    @SuppressWarnings("UnstableApiUsage")
    private void submitTheRequestToCallAnOperationOfAProduct(BackEndFunctionalTestScenarioContext scenarioContext,
            String operationName, String productName) throws IOException {
        HttpTestData testData = scenarioContext.getTestData();
        RequestSpecification theRequest = requestForOperation(scenarioContext, testData, operationName, productName);
        QueryableRequestSpecification queryableRequest = SpecificationQuerier.query(theRequest);
        String uri = testData.getUri();

        Retryable retryable = scenarioContext.getRetryConfiguration();
        Retryer<Response> retryer;
        int transportFailureMaxAttempts = getTransportFailureMaxAttempts();
        long transportFailureDelay = getTransportFailureDelayInMilliseconds();

        logger.info("Calling: {} {}", testData.getMethod(), uri);
        if (retryable.getNonRetryableHttpMethods().contains("*") || retryable.getNonRetryableHttpMethods()
                                                                                .contains(testData.getMethod())) {
            logger.info("Applying no-retry policy (transient transport failures are still retried)...");
            // Transient TLS/socket failures (e.g. 'bad_record_mac') mean no HTTP response was received, so they are
            // retried on a fresh connection even when the configured policy does not retry this http method.
            retryer = RetryerBuilder.<Response>newBuilder()
                    .withRetryListener(transportFailureRetryListener(testData.getMethod(), uri,
                            transportFailureMaxAttempts))
                    .retryIfException(this::isTransientTransportFailure)
                    .withStopStrategy(transportAwareStopStrategy(1, transportFailureMaxAttempts))
                    .withWaitStrategy(transportAwareWaitStrategy(0, transportFailureDelay))
                    .build();
        } else {
            int maxAttempts = Math.max(retryable.getMaxAttempts(), transportFailureMaxAttempts);
            retryer = RetryerBuilder.<Response>newBuilder()
                    .withRetryListener(retryable.getRetryListener())
                    .withRetryListener(transportFailureRetryListener(testData.getMethod(), uri, maxAttempts))
                    .retryIfException(e -> {
                        boolean isRetryableException = retryable.getRetryableExceptions().contains(e.getClass());
                        Throwable cause = e.getCause();
                        boolean isRetryableCause = cause != null && retryable.getRetryableExceptions()
                                .contains(cause.getClass());
                        return isRetryableException || isRetryableCause || isTransientTransportFailure(e);
                    })
                    .retryIfResult(res -> retryable.getStatusCodes().contains(res.getStatusCode()))
                    .retryIfResult(res -> {
                        for (String match : retryable.getMatch()) {
                            Pattern pattern = Pattern.compile(match);
                            Matcher matcher = pattern.matcher(res.asString());
                            if (matcher.find()) {
                                return true;
                            }
                        }
                        return false;
                    })
                    .withStopStrategy(transportAwareStopStrategy(retryable.getMaxAttempts(),
                            transportFailureMaxAttempts))
                    .withWaitStrategy(transportAwareWaitStrategy(retryable.getDelay(), transportFailureDelay))
                    .build();

            logger.info("Applying active retry policy... {}", retryable);
        }

        Response response = executeHttpRequestWithRetry(theRequest, testData.getMethod(), uri, retryer);
        recordResponse(scenarioContext, queryableRequest, response);
    }

    private RequestSpecification requestForOperation(BackEndFunctionalTestScenarioContext scenarioContext,
            HttpTestData testData, String operationName, String productName) {
        confirmOperation(testData, operationName, productName);
        RequestSpecification request = scenarioContext.getTheRequest();
        setBaseUriIfRelative(request, testData.getUri());
        return request;
    }

    private void confirmOperation(HttpTestData testData, String operationName, String productName) {
        if (!testData.meetsOperationOfProduct(productName, operationName)) {
            throw new UnconfirmedApiCallException(productName, operationName);
        }
    }

    private void setBaseUriIfRelative(RequestSpecification request, String uri) {
        Matcher httpUriMatcher = Pattern.compile(HTTP_S_REGEX).matcher(uri.trim().toLowerCase());
        if (!httpUriMatcher.find()) {
            request.baseUri(TestAutomationConfig.INSTANCE.getTestUrl());
        }
    }

    private void recordResponse(BackEndFunctionalTestScenarioContext scenarioContext,
            QueryableRequestSpecification queryableRequest, Response response) throws IOException {
        ResponseData responseData = convertRestAssuredResponseToBeftaResponse(
                scenarioContext.getTestData().getExpectedResponse(), response, scenario::log);
        storeResponse(scenarioContext, queryableRequest, responseData);
        scenarioContext.injectDataFromContextAfterApiCall();
    }

    private void storeResponse(BackEndFunctionalTestScenarioContext scenarioContext,
            QueryableRequestSpecification queryableRequest, ResponseData responseData) throws IOException {
        scenarioContext.getTestData().setActualResponse(responseData);
        scenarioContext.setTheResponse(responseData);
        scenario.log("Called: " + queryableRequest.getMethod() + " " + queryableRequest.getURI());
        scenario.log("Response:\n" + JsonUtils.getPrettyJsonFromObject(scenarioContext.getTheResponse()));
    }

    private Response executeHttpRequestWithRetry(RequestSpecification theRequest, String method, String uri,
                                                        Retryer<Response> retryer) {
        try {
            Callable<Response> callable = () -> theRequest.request(method, uri);
            return retryer.call(callable);
        } catch (RetryException retryException) {
            throw new FunctionalTestException(
                    String.format("Retry Exception when calling %s", uri), retryException);
        } catch (ExecutionException executionException) {
            throw new FunctionalTestException(
                    String.format("Execution Exception when calling %s", uri),
                    executionException);
        }
    }

    protected int getTransportFailureMaxAttempts() {
        return Math.max(1, NumberUtils.toInt(
                EnvironmentVariableUtils.getOptionalVariable(BEFTA_RETRY_TRANSPORT_FAILURE_MAX_ATTEMPTS),
                DEFAULT_TRANSPORT_FAILURE_MAX_ATTEMPTS));
    }

    protected long getTransportFailureDelayInMilliseconds() {
        return Math.max(0L, NumberUtils.toLong(
                EnvironmentVariableUtils.getOptionalVariable(BEFTA_RETRY_TRANSPORT_FAILURE_DELAY),
                DEFAULT_TRANSPORT_FAILURE_DELAY_MILLIS));
    }

    /**
     * A transient transport failure is a TLS record or socket level failure where no HTTP response was received,
     * e.g. 'javax.net.ssl.SSLException: (bad_record_mac) Tag mismatch' or 'Connection reset'. Handshake and
     * certificate failures are configuration problems and are not treated as transient.
     */
    boolean isTransientTransportFailure(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof SSLHandshakeException || current instanceof SSLPeerUnverifiedException) {
                return false;
            }
            if (current instanceof SSLException
                    || current instanceof SocketException
                    || current instanceof NoHttpResponseException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private boolean isTransientTransportFailure(Attempt<?> attempt) {
        return attempt.hasException() && isTransientTransportFailure(attempt.getExceptionCause());
    }

    private StopStrategy transportAwareStopStrategy(int maxAttempts, int transportFailureMaxAttempts) {
        return attempt -> attempt.getAttemptNumber() >= (isTransientTransportFailure(attempt)
                ? Math.max(maxAttempts, transportFailureMaxAttempts)
                : maxAttempts);
    }

    private WaitStrategy transportAwareWaitStrategy(long delay, long transportFailureDelay) {
        return attempt -> isTransientTransportFailure(attempt)
                ? transportFailureDelay * attempt.getAttemptNumber()
                : delay;
    }

    private RetryListener transportFailureRetryListener(String method, String uri, int maxAttempts) {
        return new RetryListener() {
            @Override
            public <V> void onRetry(Attempt<V> attempt) {
                if (isTransientTransportFailure(attempt)) {
                    logger.warn("Transient transport failure calling {} {} on attempt {} of {}. Cause: {}",
                            method, uri, attempt.getAttemptNumber(), maxAttempts,
                            getRootCauseSummary(attempt.getExceptionCause()));
                }
            }
        };
    }

    private String getRootCauseSummary(Throwable exception) {
        Throwable rootCause = exception;
        while (rootCause.getCause() != null) {
            rootCause = rootCause.getCause();
        }
        return rootCause.getClass().getName() + ": " + rootCause.getMessage();
    }

    private ResponseData convertRestAssuredResponseToBeftaResponse(ResponseData expectedResponse,
            Response response, Consumer<String> log) throws IOException {
        Map<String, Object> responseHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        response.getHeaders().forEach(header -> responseHeaders.put(header.getName(), header.getValue()));
        ResponseData responseData = new ResponseData();
        responseData.setResponseCode(response.getStatusCode());
        String reasonPhrase = EnglishReasonPhraseCatalog.INSTANCE.getReason(response.getStatusCode(), null);
        responseData.setResponseMessage(reasonPhrase);
        responseData.setHeaders(responseHeaders);

        String jsonForBody;
        Map<String, Object> wrappedInMap = null;
        if (shouldTreatBodyAsAFile(expectedResponse)) {
            jsonForBody = getFileInMapJson(response);
        } else {
            jsonForBody = response.getBody() == null ? null : response.getBody().asString();
            if (jsonForBody != null && !jsonForBody.isEmpty()) {
                wrappedInMap = wrapInMapIfNecessary(jsonForBody, response.getContentType(), log);
            }
        }

        Map<String, Object> mapForBody = getMapForBodyFrom(wrappedInMap, jsonForBody, log);
        responseData.setBody(mapForBody);

        return responseData;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getMapForBodyFrom(Map<String, Object> wrappedInMap, String jsonForBody,
            Consumer<String> log) {
        if (wrappedInMap != null)
            return wrappedInMap;
        if (jsonForBody == null || jsonForBody.isEmpty())
            return null;
        try {
            return JsonUtils.readObjectFromJsonText(jsonForBody, Map.class);
        } catch (Exception e) {
            log.accept("Can't convert the body to JSON: \n" + jsonForBody);
            throw new FunctionalTestException("Can't convert the body to JSON.", e);
        }
    }

    private boolean shouldTreatBodyAsAFile(ResponseData expectedResponse) {
        return expectedResponse.getBody() != null && expectedResponse.getBody().containsKey("__fileInBody__");
    }

    private String getFileInMapJson(Response response) throws IOException {
        InputStream inputStream = response.getBody().asInputStream();
        if (inputStream == null) {
            return null;
        }
        File tempFile = new File("__download__" + System.currentTimeMillis());
        try (inputStream; FileOutputStream outputStream = new FileOutputStream(tempFile)) {
            FileUtil.copyStream(inputStream, outputStream);
            FileInBody fib = new FileInBody("file");
            fib.setSize("" + tempFile.length());
            fib.setContentHash("hash");
            String json = JsonUtils.getJsonFromObject(fib);
            json = "{\"__fileInBody__\":" + json + "}";
            return json;

        } finally {
            tempFile.delete();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> wrapInMapIfNecessary(String apiResponse, String contentType, Consumer<String> log) {
        Map<String, Object> wrapperMap = null;
        if (isResponseJson(apiResponse, contentType)) {
            if (isArrayInJson(apiResponse, contentType)) {
                String wrapperString = "{\"arrayInMap\":" + apiResponse + "}";
                try {
                    wrapperMap = JsonUtils.readObjectFromJsonText(wrapperString, Map.class);
                } catch (Exception e) {
                    log.accept("Can't convert the body to JSON: \n" + wrapperString);
                    throw new FunctionalTestException("Can't convert the body to JSON.", e);
                }
            }
        } else {
            wrapperMap = new HashedMap<>();
            wrapperMap.put("__plainTextValue__", apiResponse.replaceAll("\n", ""));
        }
        return wrapperMap;
    }

    private boolean isResponseJson(String apiResponse, String contentType) {

        return contentType != null && contentType.toLowerCase().contains("json");
    }

    private boolean isArrayInJson(String apiResponse, String contentType) {

        return isResponseJson(apiResponse, contentType) && apiResponse != null && apiResponse.startsWith("[")
                && apiResponse.endsWith("]");
    }

    @Override
    @Then("a positive response is received")
    public void verifyThatAPositiveResponseWasReceived() {
        int responseCode = scenarioContext.getTheResponse().getResponseCode();
        scenario.log("Response code: " + responseCode);
        boolean responseCodePositive = responseCode / 100 == 2;
        Assert.assertTrue("Response code '" + responseCode + "' is not a success code.", responseCodePositive);
    }

    @Override
    @Then("a negative response is received")
    public void verifyThatANegativeResponseWasReceived() {
        int responseCode = scenarioContext.getTheResponse().getResponseCode();
        scenario.log("Response code: " + responseCode);
        boolean responseCodePositive = responseCode / 100 == 2;
        Assert.assertFalse("Response code '" + responseCode + "' is unexpectedly a success code.",
                responseCodePositive);
    }

    @Override
    @Then("the response has all the details as expected")
    @Then("the response has all other details as expected")
    public void verifyThatTheResponseHasAllTheDetailsAsExpected() throws IOException {
        verifyThatTheResponseHasAllTheDetailsAsExpected(this.scenarioContext);
    }

    private void verifyThatTheResponseHasAllTheDetailsAsExpected(BackEndFunctionalTestScenarioContext scenarioContext)
            throws IOException {
        ResponseData expectedResponse = scenarioContext.getTestData().getExpectedResponse();
        ResponseData actualResponse = scenarioContext.getTheResponse();

        List<String> issuesInResponseHeaders = null, issuesInResponseBody = null;
        String issueWithResponseCode = null;

        if (actualResponse.getResponseCode() != expectedResponse.getResponseCode()) {
            issueWithResponseCode = "Response code mismatch, expected: " + expectedResponse.getResponseCode()
                    + ", actual: " + actualResponse.getResponseCode();
        }

        MapVerificationResult headerVerification = MapVerifier.createMapVerifier("actualResponse.headers", 1, false)
                .verifyMap(expectedResponse.getHeaders(), actualResponse.getHeaders());
        if (!headerVerification.isVerified()) {
            issuesInResponseHeaders = headerVerification.getAllIssues();
        }

        MapVerificationResult bodyVerification = MapVerifier.createMapVerifier("actualResponse.body", 20)
                .verifyMap(expectedResponse.getBody(), actualResponse.getBody());
        if (!bodyVerification.isVerified()) {
            issuesInResponseBody = bodyVerification.getAllIssues();
        }

        processAnyIssuesInResponse(issueWithResponseCode, issuesInResponseHeaders, issuesInResponseBody);
    }

    private void processAnyIssuesInResponse(String issueWithResponseCode, List<String> issuesInResponseHeaders,
            List<String> issuesInResponseBody) {
        StringBuffer allVerificationIssues = new StringBuffer(
                "Could not verify the actual response against expected one. Below are the issues.").append('\n');

        if (issueWithResponseCode != null) {
            allVerificationIssues.append(issueWithResponseCode).append('\n');
        }

        ResponseHeaderCheckPolicy headerPolicy = BeftaMain.getConfig().getResponseHeaderCheckPolicy();
        if (issuesInResponseHeaders != null) {
            if (headerPolicy.equals(ResponseHeaderCheckPolicy.JUST_WARN)) {
                logger.warn("Issues found in actual response headers as follows:");
                issuesInResponseHeaders.forEach(issue -> logger.warn(issue));
                allVerificationIssues.append("***").append(issuesInResponseHeaders)
                        .append(" issues in headers are listed just as warnings.").append('\n');
            }
            if (headerPolicy.equals(ResponseHeaderCheckPolicy.FAIL_TEST)) {
                issuesInResponseHeaders.forEach(issue -> allVerificationIssues.append(issue).append('\n'));
            }
        }

        if (issuesInResponseBody != null) {
            issuesInResponseBody.forEach(issue -> allVerificationIssues.append(issue).append('\n'));
        }

        boolean anyVerificationIssue = issueWithResponseCode != null
                || (issuesInResponseHeaders != null && headerPolicy.equals(ResponseHeaderCheckPolicy.FAIL_TEST))
                || issuesInResponseBody != null;
        Assert.assertFalse(allVerificationIssues.toString(), anyVerificationIssue);
    }

    @Override
    @Then("the response [{}]")
    public void verifyTheResponseInTheContextWithAParticularSpecification(String responseSpecification) {
        boolean responseSpecificationConfirmed = scenarioContext.getTestData().meetsSpec(responseSpecification);
        if (!responseSpecificationConfirmed) {
            throw new UnconfirmedDataSpecException(responseSpecification);
        }
    }

    @Override
    @Given("a successful call [{}] as in [{}]")
    @Given("another successful call [{}] as in [{}]")
    @Then("a call [{}] will get the expected response as in [{}]")
    @Then("another call [{}] will get the expected response as in [{}]")
    public void performAndVerifyTheExpectedResponseForAnApiCall(String testDataSpec, String testDataId)
            throws IOException {
        performAndVerifyTheExpectedResponseForAnApiCall(this.scenarioContext, testDataSpec, testDataId, null);
    }

    private void performAndVerifyTheExpectedResponseForAnApiCall(BackEndFunctionalTestScenarioContext parentContext,
            String testDataSpec, String testDataId, String contextId) throws IOException {
        BackEndFunctionalTestScenarioContext subcontext = BeftaScenarioContextFactory.createBeftaScenarioContext();
        subcontext.initializeTestDataFor(testDataId);
        subcontext.setRetryableTag(this.scenarioContext.getRetryableTag());
        if (contextId == null) {
            parentContext.addChildContext(subcontext);
        } else {
            parentContext.addChildContext(contextId, subcontext);
        }
        verifyAllUsersInTheContext(subcontext);
        runPrerequisitesSpecifiedInTheContext(subcontext);
        prepareARequestWithAppropriateValues(subcontext);
        verifyTheRequestInTheContextWithAParticularSpecification(subcontext, testDataSpec);
        submitTheRequestToCallAnOperationOfAProduct(subcontext, subcontext.getTestData().getOperationName(),
                subcontext.getTestData().getProductName());
        verifyThatTheResponseHasAllTheDetailsAsExpected(subcontext);
    }

    private void verifyAllUsersInTheContext(BackEndFunctionalTestScenarioContext scenarioContext) {
        scenarioContext.getTestData().getUsers()
                .forEach((key, userData) -> verifyTheUserBeingSpecifiedInTheContext(scenarioContext, key, userData));
    }

    private void verifyTheUserBeingSpecifiedInTheContext(final BackEndFunctionalTestScenarioContext scenarioContext,
            final String userKey, final UserData userBeingSpecified) {
        String prefix = "users[" + userKey + "]";
        resolveUserData(scenarioContext, prefix, userBeingSpecified);
        scenario.log("User Email Id [" + userBeingSpecified.getUsername() + "]...");
        authenticateUser(scenarioContext, prefix, userBeingSpecified);
        scenario.log("User Id [" + userBeingSpecified.getId() + "].");
    }

    private void resolveUserData(final BackEndFunctionalTestScenarioContext scenarioContext, String prefix,
            UserData aUser) {
        String resolvedUsername = EnvironmentVariableUtils.resolvePossibleVariable(aUser.getUsername());

        String resolvedPassword = EnvironmentVariableUtils.resolvePossibleVariable(aUser.getPassword());
        if (resolvedPassword.equals(aUser.getPassword())) {
            logger.warn(scenarioContext.getTestData().get_guid_()
                    + ": Expected environment variable declaration "
                    + "for " + prefix + ".password but found a hard coded value!'");
        }

        aUser.setUsername(resolvedUsername);
        aUser.setPassword(resolvedPassword);
    }

    private void authenticateUser(final BackEndFunctionalTestScenarioContext scenarioContext, String prefix,
            UserData user) {
        String logPrefix = scenarioContext.getTestData().get_guid_() + ": " + prefix + " [" + user.getUsername() + "] ";
        String preferredTokenProviderClientId = scenarioContext.getTestData().getUserTokenClientId();

        AuthenticationRetryConfiguration authenticationRetryConfiguration =
                BeftaMain.getConfig().getAuthenticationRetryConfiguration();

        scenario.log("User service: " + preferredTokenProviderClientId + ".");
        if (authenticationRetryConfiguration.isRetryDisabled()) {
            try {
                BeftaMain.getAdapter().authenticate(user, preferredTokenProviderClientId);
                BeftaUtils.defaultLog(logPrefix + "authenticated.");
            } catch (Exception ex) {
                throw new FunctionalTestException(logPrefix + "could not authenticate.", ex);
            }
        } else {
            BeftaUtils.defaultLog("Authentication retry enabled");
            AtomicInteger counter = new AtomicInteger(0);
            logger.info("Attempting to authenticate {}. Retry no = {}.", user.getUsername(), counter.incrementAndGet());
            authenticateUserWithRetry(authenticationRetryConfiguration, user, preferredTokenProviderClientId);
        }
    }

    private void authenticateUserWithRetry(AuthenticationRetryConfiguration config,
                                           UserData user,
                                           String preferredTokenProviderClientId) {
        Callable<Boolean> callable = () -> {
            BeftaMain.getAdapter().authenticate(user, preferredTokenProviderClientId);
            return true;
        };

        Retryer<Boolean> retryer = RetryerBuilder.<Boolean>newBuilder()
                .retryIfResult(Predicates.isNull())
                .retryIfExceptionOfType(IOException.class)
                .retryIfExceptionOfType(ConnectException.class)
                .retryIfRuntimeException()
                .withStopStrategy(StopStrategies.stopAfterAttempt(config.getRetryAttempts()))
                .withWaitStrategy(WaitStrategies.fibonacciWait(config.getRetryMultiplierTimeinMilliseconds(),
                        config.getRetryMaxTimeInSeconds(),
                        TimeUnit.SECONDS))
                .build();
        try {
            retryer.call(callable);
        } catch (RetryException retryException) {
            throw new FunctionalTestException(
                    String.format("Retry Exception when authenticating user %s", user.getUsername()), retryException);
        } catch (ExecutionException executionException) {
            throw new FunctionalTestException(
                    String.format("Execution Exception when authenticating user %s", user.getUsername()),
                    executionException);
        }
    }

    @Override
    @When("a wait time of [{}] seconds [{}]")
    @When("a wait time is allowed for [{}] seconds [{}]")
    public void suspendExecutionOnPurposeForAGivenNumberOfSeconds(String waitTime, String specAboutWaitTime)
            throws InterruptedException {
        try {
            DecimalFormat df = new DecimalFormat("#.##");
            TimeUnit.MILLISECONDS.sleep((long) (Double.valueOf(df.format(Double.parseDouble(waitTime))) * 1000));
        } catch (NumberFormatException ex) {
            throw new FunctionalTestException("Wait time provided is not a valid number: " + waitTime, ex);
        }
    }
}
