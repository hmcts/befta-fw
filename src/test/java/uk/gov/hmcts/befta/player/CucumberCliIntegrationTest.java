package uk.gov.hmcts.befta.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;

import io.cucumber.core.cli.Main;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import io.cucumber.java.en.Given;
import io.cucumber.plugin.ConcurrentEventListener;
import io.cucumber.plugin.event.EventPublisher;
import io.cucumber.plugin.event.Status;
import io.cucumber.plugin.event.TestCaseFinished;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import uk.gov.hmcts.befta.BeftaMain;
import uk.gov.hmcts.befta.factory.BeftaScenarioContextFactory;
import uk.gov.hmcts.befta.util.BeftaUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class CucumberCliIntegrationTest {

    private Scenario scenario;

    @Before
    public void captureScenario(Scenario scenario) {
        this.scenario = scenario;
    }

    @Given("the CLI fixture passes")
    public void pass() {
    }

    @Given("the CLI fixture is skipped")
    public void skip() {
        BeftaUtils.skipScenario(scenario, "fixture skip");
    }

    @Test
    void cliDoesNotReinitializeBeftaAndRecognizesAbortedScenarios(@TempDir Path tempDir) throws IOException {
        Path feature = tempDir.resolve("fixture.feature");
        Files.writeString(feature, """
                Feature: CLI lifecycle
                  Scenario: pass
                    Given the CLI fixture passes
                  Scenario: skip
                    Given the CLI fixture is skipped
                """);
        Results.statuses.clear();

        try (MockedStatic<BeftaMain> main = mockStatic(BeftaMain.class);
             MockedStatic<BeftaScenarioContextFactory> contextFactory = mockStatic(BeftaScenarioContextFactory.class)) {
            contextFactory.when(BeftaScenarioContextFactory::createBeftaScenarioContext)
                    .thenReturn(mock(BackEndFunctionalTestScenarioContext.class));

            byte exitCode = Main.run(new String[] {
                "--glue", "uk.gov.hmcts.befta.player",
                "--plugin", Results.class.getName(),
                feature.toString()
            }, getClass().getClassLoader());

            assertEquals(0, exitCode);
            assertEquals(List.of(Status.PASSED, Status.SKIPPED), Results.statuses);
            main.verify(BeftaMain::setUp, never());
            main.verify(BeftaMain::tearDown, never());
        }
    }

    public static class Results implements ConcurrentEventListener {
        static final List<Status> statuses = new ArrayList<>();

        @Override
        public void setEventPublisher(EventPublisher publisher) {
            publisher.registerHandlerFor(TestCaseFinished.class, event -> statuses.add(event.getResult().getStatus()));
        }
    }
}
