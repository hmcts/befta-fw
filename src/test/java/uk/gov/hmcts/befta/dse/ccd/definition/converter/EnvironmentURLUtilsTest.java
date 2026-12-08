package uk.gov.hmcts.befta.dse.ccd.definition.converter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junitpioneer.jupiter.ClearEnvironmentVariable;
import org.junitpioneer.jupiter.SetEnvironmentVariable;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.MalformedURLException;

import uk.gov.hmcts.befta.dse.ccd.CcdEnvironment;
import uk.gov.hmcts.befta.exception.InvalidTestDataException;

public class EnvironmentURLUtilsTest {

    private static final String CASE_EVENT =  "CaseEvent";
    private static final String LOCALHOST_URL = "http://localhost:8080";

    private static final String MCA_API_BASE_URL = "MCA_API_BASE_URL";
    private static final String TEST_STUB_SERVICE_BASE_URL = "TEST_STUB_SERVICE_BASE_URL";

    ObjectMapper objectMapper = new ObjectMapper();

    JsonNode caseEventJson;

    private static final String CASE_TYPE_TEMPLATE = """
        [
          {
            "LiveFrom": "01/01/2017",
            "LiveTo": "",
            "ID": "AAT_AUTH_15",
            "Name": "Demo case AAT_AUTH_15",
            "Description": "Demonstrate everything CCD can do!",
            "JurisdictionID": "AUTOTEST1",
            "PrintableDocumentsUrl": "",
            "RetriesTimeoutURLPrintEvent": "",
            "SecurityClassification": "PUBLIC",
            "CallbackGetCaseUrl": "%s%s",
            "RetriesGetCaseUrl": ""
          },
          {
            "LiveFrom": "01/01/2017",
            "LiveTo": "",
            "ID": "AAT_AUTH_3",
            "Name": "Demo case AAT_AUTH_3",
            "Description": "Demonstrate AAT_AUTH_3's capability",
            "JurisdictionID": "AUTOTEST1",
            "PrintableDocumentsUrl": "",
            "RetriesTimeoutURLPrintEvent": "",
            "SecurityClassification": "PUBLIC",
            "CallbackGetCaseUrl": "",
            "RetriesGetCaseUrl": ""
          }
        ]
        """;

    private static final String CASE_EVENT_TO_FIELDS_TEMPLATE = """
        [
          {
            "CaseTypeID": "FT_MultiplePages",
            "CaseEventID": "createCase",
            "CaseFieldID": "TextFieldFName",
            "PageID": "MuliFormPage1",
            "PageLabel": "Case Multiple Pages: Page 1/3",
            "CallBackURLMidEvent": "%s%s"
          },
          {
            "CaseTypeID": "FT_MultiplePages",
            "CaseEventID": "createCase",
            "CaseFieldID": "TextFieldMName",
            "PageID": "MuliFormPage2",
            "PageLabel": "Case Multiple Pages: Page 2/3",
            "CallBackURLMidEvent": ""
          }
        ]
        """;

    private static final String CASE_EVENT_CONTENT_TEMPLATE = """
        [
          {
            "CaseTypeID": "FT_NoCAutoApprovalCaseType",
            "ID": "createCase",
            "Name": "Create Case",
            "Description": "",
            "CallBackURLAboutToStartEvent": "",
            "RetriesTimeoutAboutToStartEvent": "",
            "CallBackURLAboutToSubmitEvent": "",
            "RetriesTimeoutURLAboutToSubmitEvent": "",
            "CallBackURLSubmittedEvent": "",
            "RetriesTimeoutURLSubmittedEvent": "",
            "SecurityClassification": "Public"
          },
          {
            "CaseTypeID": "FT_NoCAutoApprovalCaseType",
            "ID": "nocRequest_autoApproval",
            "Name": "NoC Request",
            "Description": "Notice of Change Request",
            "CallBackURLAboutToStartEvent": "",
            "RetriesTimeoutAboutToStartEvent": "",
            "CallBackURLAboutToSubmitEvent": "",
            "RetriesTimeoutURLAboutToSubmitEvent": "",
            "CallBackURLSubmittedEvent": "%s%s",
            "RetriesTimeoutURLSubmittedEvent": "",
            "SecurityClassification": "Public"
          },
          {
            "CaseTypeID": "FT_NoCAutoApprovalCaseType",
            "ID": "ApplyNoCDecision",
            "Name": "Apply NoC Decision",
            "Description": "Apply Notice of Change Request",
            "CallBackURLAboutToStartEvent": "%s%s",
            "RetriesTimeoutAboutToStartEvent": "",
            "CallBackURLAboutToSubmitEvent": "",
            "RetriesTimeoutURLAboutToSubmitEvent": "",
            "CallBackURLSubmittedEvent": "",
            "RetriesTimeoutURLSubmittedEvent": "",
            "SecurityClassification": "Public"
          }
        ]
        """;

    private static final String NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_DEFAULT_HOST = "http://localhost:4454";
    private static final String NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_HOST =
            String.format("${MCA_API_BASE_URL:%s}", NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_DEFAULT_HOST);
    private static final String NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_PATH = "/noc/check-noc-approval";

    private static final String APPLY_NOC_DECISION_SUBMIT_EVENT_DEFAULT_HOST = "http://localhost:5555";
    private static final String APPLY_NOC_DECISION_SUBMIT_EVENT_HOST =
            String.format("${TEST_STUB_SERVICE_BASE_URL:%s}", APPLY_NOC_DECISION_SUBMIT_EVENT_DEFAULT_HOST);
    private static final String APPLY_NOC_DECISION_SUBMIT_EVENT_PATH =
            "/callback_returning_simulated_completed_noc_request";

    private static final String CREATE_CASE_CALLBACK_MID_EVENT_DEFAULT_HOST
            = "http://ccd-test-stubs-service:5555";
    private static final String CREATE_CASE_CALLBACK_MID_EVENT_HOST
            = String.format("${TEST_STUB_SERVICE_BASE_URL:%s}", CREATE_CASE_CALLBACK_MID_EVENT_DEFAULT_HOST);
    private static final String CREATE_CASE_CALLBACK_MID_EVENT_PATH
            = "/case_type/fe-functional-test/mid_event_dynamic_list";

    private static final String GET_CASE_CALLBACK_DEFAULT_HOST
            = "http://ccd-test-stubs-service:5555";
    private static final String GET_CASE_CALLBACK_HOST
            = String.format("${TEST_STUB_SERVICE_BASE_URL:%s}", GET_CASE_CALLBACK_DEFAULT_HOST);
    private static final String GET_CASE_CALLBACK_PATH
            = "/case_type/fe-functional-test/callback_get_case";

    @BeforeEach
    void setup() throws IOException {
        caseEventJson = objectMapper.readTree(
                String.format(CASE_EVENT_CONTENT_TEMPLATE,
                        NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_HOST, NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_PATH,
                        APPLY_NOC_DECISION_SUBMIT_EVENT_HOST, APPLY_NOC_DECISION_SUBMIT_EVENT_PATH)
        );
    }

    @Test
    void unsupportedSheetNamesShouldNotModifyURLs() throws Exception{
        JsonNode nullJsonNode = objectMapper.nullNode();
        JsonNode modifiedJsonNode = EnvironmentURLUtils.updateCallBackURLs(nullJsonNode, "AFileNameThatIsNotCaseEvent",
                CcdEnvironment.PREVIEW);

        // check JSON has not been modified
        assertThat(modifiedJsonNode).isEqualTo(nullJsonNode);
    }

    @Test
    @SetEnvironmentVariable(key = TEST_STUB_SERVICE_BASE_URL, value = LOCALHOST_URL)
    void caseTypeSheetModifyTestStubURL() throws Exception {
        JsonNode caseTypeNode = objectMapper.readTree(String.format(CASE_TYPE_TEMPLATE,
                                                                    GET_CASE_CALLBACK_HOST,
                                                                    GET_CASE_CALLBACK_PATH));

        JsonNode modifiedJsonNode = EnvironmentURLUtils.updateCallBackURLs(caseTypeNode, "CaseType",
                                                                           CcdEnvironment.PREVIEW);

        // check JSON has been modified
        assertThat(modifiedJsonNode).isNotEqualTo(caseTypeNode);

        // check placeholders are not still present
        assertThat(modifiedJsonNode.toString()).doesNotContain(GET_CASE_CALLBACK_HOST);

        // check URLs have been substituted with correct values
        assertThat(modifiedJsonNode.toString()).contains(LOCALHOST_URL + GET_CASE_CALLBACK_PATH);
    }

    @Test
    @SetEnvironmentVariable(key = TEST_STUB_SERVICE_BASE_URL, value = LOCALHOST_URL)
    void caseEventToFieldsSheetModifyTestStubURL() throws Exception {
        JsonNode caseEventToFieldsNode = objectMapper.readTree(String.format(CASE_EVENT_TO_FIELDS_TEMPLATE,
                CREATE_CASE_CALLBACK_MID_EVENT_HOST,
                CREATE_CASE_CALLBACK_MID_EVENT_PATH));

        JsonNode modifiedJsonNode = EnvironmentURLUtils.updateCallBackURLs(caseEventToFieldsNode, "CaseEventToFields",
                CcdEnvironment.PREVIEW);

        // check JSON has been modified
        assertThat(modifiedJsonNode).isNotEqualTo(caseEventToFieldsNode);

        // check placeholders are not still present
        assertThat(modifiedJsonNode.toString()).doesNotContain(CREATE_CASE_CALLBACK_MID_EVENT_HOST);

        // check URLs have been substituted with correct values
        assertThat(modifiedJsonNode.toString()).contains(LOCALHOST_URL + CREATE_CASE_CALLBACK_MID_EVENT_PATH);
    }

    @Test
    @ClearEnvironmentVariable(key = TEST_STUB_SERVICE_BASE_URL)
    @ClearEnvironmentVariable(key = MCA_API_BASE_URL)
    void caseEventToFieldsUpdatedWithDefaultValuesWhenNoEnvironmentVariablesSet() throws Exception {
        JsonNode caseEventToFieldsNode = objectMapper.readTree(String.format(CASE_EVENT_TO_FIELDS_TEMPLATE,
                CREATE_CASE_CALLBACK_MID_EVENT_HOST,
                CREATE_CASE_CALLBACK_MID_EVENT_PATH));

        JsonNode modifiedJsonNode = EnvironmentURLUtils.updateCallBackURLs(caseEventToFieldsNode, "CaseEventToFields",
                CcdEnvironment.PREVIEW);

        // check JSON has been modified
        assertThat(modifiedJsonNode).isNotEqualTo(caseEventToFieldsNode);

        // check placeholders are not still present
        assertThat(modifiedJsonNode.toString()).doesNotContain(CREATE_CASE_CALLBACK_MID_EVENT_HOST);

        // check URLs have been substituted with correct values
        assertThat(modifiedJsonNode.toString())
            .contains(CREATE_CASE_CALLBACK_MID_EVENT_DEFAULT_HOST + CREATE_CASE_CALLBACK_MID_EVENT_PATH);
    }

    @Test
    @ClearEnvironmentVariable(key = TEST_STUB_SERVICE_BASE_URL)
    @ClearEnvironmentVariable(key = MCA_API_BASE_URL)
    void caseEventUrlsUpdatedWithDefaultValuesWheNoEnvironmentVariablesSet() throws Exception {
        JsonNode modifiedJsonNode = EnvironmentURLUtils.updateCallBackURLs(caseEventJson, CASE_EVENT,
                CcdEnvironment.PREVIEW);

        // check JSON has been modified
        assertThat(modifiedJsonNode).isNotEqualTo(caseEventJson);

        // check placeholders are not still present
        assertThat(modifiedJsonNode.toString()).doesNotContain(NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_HOST);
        assertThat(modifiedJsonNode.toString()).doesNotContain(APPLY_NOC_DECISION_SUBMIT_EVENT_HOST);

        // check URLs have been substituted with correct values
        assertThat(modifiedJsonNode.toString())
            .contains(NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_DEFAULT_HOST + NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_PATH);
        assertThat(modifiedJsonNode.toString())
            .contains(APPLY_NOC_DECISION_SUBMIT_EVENT_DEFAULT_HOST + APPLY_NOC_DECISION_SUBMIT_EVENT_PATH);
    }

    @Test
    @SetEnvironmentVariable(key = MCA_API_BASE_URL, value = LOCALHOST_URL)
    @ClearEnvironmentVariable(key = TEST_STUB_SERVICE_BASE_URL)
    void caseEventMcaApiBaseUrlUpdated() throws Exception {
        JsonNode modifiedJsonNode = EnvironmentURLUtils.updateCallBackURLs(caseEventJson, CASE_EVENT,
                CcdEnvironment.PREVIEW);

        // check JSON has been modified
        assertThat(modifiedJsonNode).isNotEqualTo(caseEventJson);

        // check placeholders are not still present
        assertThat(modifiedJsonNode.toString()).doesNotContain(NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_HOST);
        assertThat(modifiedJsonNode.toString()).doesNotContain(APPLY_NOC_DECISION_SUBMIT_EVENT_HOST);

        // check URLs have been substituted with correct values
        assertThat(modifiedJsonNode.toString()).contains(LOCALHOST_URL + NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_PATH);
        assertThat(modifiedJsonNode.toString()).doesNotContain(LOCALHOST_URL + APPLY_NOC_DECISION_SUBMIT_EVENT_PATH);
        assertThat(modifiedJsonNode.toString())
            .contains(APPLY_NOC_DECISION_SUBMIT_EVENT_DEFAULT_HOST + APPLY_NOC_DECISION_SUBMIT_EVENT_PATH);
    }

    @Test
    @ClearEnvironmentVariable(key = MCA_API_BASE_URL)
    @SetEnvironmentVariable(key = TEST_STUB_SERVICE_BASE_URL, value = "http://ccd-test-stubs-service-ithc.service.core-compute-ithc.internal")
    void caseEventTestStubServiceBaseUrlUpdated() throws Exception {
        JsonNode modifiedJsonNode = EnvironmentURLUtils.updateCallBackURLs(caseEventJson, CASE_EVENT,
                CcdEnvironment.PROD);

        // check JSON has been modified
        assertThat(modifiedJsonNode).isNotEqualTo(caseEventJson);

        // check placeholders are not still present
        assertThat(modifiedJsonNode.toString()).doesNotContain(NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_HOST);
        assertThat(modifiedJsonNode.toString()).doesNotContain(APPLY_NOC_DECISION_SUBMIT_EVENT_HOST);

        // check URLs have been substituted with correct values
        assertThat(modifiedJsonNode.toString())
            .contains(NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_DEFAULT_HOST + NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_PATH);
        assertThat(modifiedJsonNode.toString())
            .doesNotContain(LOCALHOST_URL + NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_PATH);
        assertThat(modifiedJsonNode.toString())
            .contains("http://ccd-test-stubs-service-prod.service.core-compute-prod.internal" + APPLY_NOC_DECISION_SUBMIT_EVENT_PATH);
    }

    @Test
    @SetEnvironmentVariable(key = MCA_API_BASE_URL, value = LOCALHOST_URL)
    @SetEnvironmentVariable(key = TEST_STUB_SERVICE_BASE_URL, value = "http://ccd-test-stubs-service-demo.service.core-compute-demo.internal")
    void caseEventAllBaseUrlsUpdated() throws Exception {
        JsonNode modifiedJsonNode = EnvironmentURLUtils.updateCallBackURLs(caseEventJson, CASE_EVENT,
                CcdEnvironment.AAT);

        // check JSON has been modified
        assertThat(modifiedJsonNode).isNotEqualTo(caseEventJson);

        // check placeholders are not still present
        assertThat(modifiedJsonNode.toString()).doesNotContain(NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_HOST);
        assertThat(modifiedJsonNode.toString()).doesNotContain(APPLY_NOC_DECISION_SUBMIT_EVENT_HOST);

        // check URLs have been substituted with correct values
        assertThat(modifiedJsonNode.toString()).contains(LOCALHOST_URL + NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_PATH);
        assertThat(modifiedJsonNode.toString())
            .contains("http://ccd-test-stubs-service-aat.service.core-compute-aat.internal" + APPLY_NOC_DECISION_SUBMIT_EVENT_PATH);
    }

    @Test
    @SetEnvironmentVariable(key = MCA_API_BASE_URL, value = "httpsMalformed://" + LOCALHOST_URL)
    void urlNotConvertedOnPreviewEnvironmentTestUrlMalformed()  {
        assertThatThrownBy(() -> EnvironmentURLUtils.updateCallBackURLs(caseEventJson, CASE_EVENT,
            CcdEnvironment.PREVIEW))
            .isInstanceOf(MalformedURLException.class)
            .hasMessageContaining("unknown protocol");
    }

    @Test
    void throwExceptionIfCallBackURLHasNoDefaultValue() throws Exception {
        final String invalidCallBackURLTemplate = "${HOST}";
        caseEventJson = objectMapper.readTree(
                String.format(CASE_EVENT_CONTENT_TEMPLATE,
                        invalidCallBackURLTemplate, NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_PATH,
                        APPLY_NOC_DECISION_SUBMIT_EVENT_HOST, APPLY_NOC_DECISION_SUBMIT_EVENT_PATH)
        );

        assertThatThrownBy(() -> EnvironmentURLUtils.updateCallBackURLs(caseEventJson, CASE_EVENT,
            CcdEnvironment.PREVIEW))
            .isInstanceOf(InvalidTestDataException.class)
            .hasMessage(invalidCallBackURLTemplate + " should be in the format ${ENVIRONMENT_VARIABLE:defaultValue}");
    }

    @Test
    void throwExceptionIfCallBackURLHasBlankDefaultValue() throws Exception {
        final String invalidCallBackURLTemplate = "${HOST:}";
        caseEventJson = objectMapper.readTree(
                String.format(CASE_EVENT_CONTENT_TEMPLATE,
                        invalidCallBackURLTemplate, NOC_REQUEST_AUTO_APPROVAL_SUBMIT_EVENT_PATH,
                        APPLY_NOC_DECISION_SUBMIT_EVENT_HOST, APPLY_NOC_DECISION_SUBMIT_EVENT_PATH)
        );

        assertThatThrownBy(() -> EnvironmentURLUtils.updateCallBackURLs(caseEventJson, CASE_EVENT,
            CcdEnvironment.PREVIEW))
            .isInstanceOf(InvalidTestDataException.class)
            .hasMessage(invalidCallBackURLTemplate + " should be in the format ${ENVIRONMENT_VARIABLE:defaultValue}");
    }

    @Test
    @SetEnvironmentVariable(key = "CCD_TEST_CALLBACK_BASE_URL", value = "http://invalid host")
    void shouldRejectInvalidUriAsMalformedUrl() throws Exception {
        JsonNode input = objectMapper.readTree(
            "[{\"CallbackGetCaseUrl\":\"${CCD_TEST_CALLBACK_BASE_URL:http://localhost}/callback\"}]");

        assertThatThrownBy(() -> EnvironmentURLUtils.updateCallBackURLs(input, "CaseType", CcdEnvironment.LOCAL))
            .isInstanceOf(MalformedURLException.class)
            .hasMessageContaining("CCD_TEST_CALLBACK_BASE_URL");
    }

    @Test
    @SetEnvironmentVariable(key = "CCD_TEST_CALLBACK_BASE_URL", value = "relative/callback")
    void shouldRejectRelativeUriAsMalformedUrl() throws Exception {
        JsonNode input = objectMapper.readTree(
            "[{\"CallbackGetCaseUrl\":\"${CCD_TEST_CALLBACK_BASE_URL:http://localhost}/callback\"}]");

        assertThatThrownBy(() -> EnvironmentURLUtils.updateCallBackURLs(input, "CaseType", CcdEnvironment.LOCAL))
            .isInstanceOf(MalformedURLException.class)
            .hasMessageContaining("CCD_TEST_CALLBACK_BASE_URL");
    }
}
