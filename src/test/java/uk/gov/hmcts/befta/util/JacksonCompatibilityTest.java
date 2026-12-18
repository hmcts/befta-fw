package uk.gov.hmcts.befta.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import feign.Request;
import feign.RequestTemplate;
import feign.Response;
import feign.jackson3.Jackson3Decoder;
import feign.jackson3.Jackson3Encoder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import uk.gov.hmcts.befta.auth.AuthApi;
import uk.gov.hmcts.befta.data.FileInBody;
import uk.gov.hmcts.befta.data.HttpTestData;
import uk.gov.hmcts.befta.data.RecentExecutionsInfo;
import uk.gov.hmcts.befta.data.RequestData;
import uk.gov.hmcts.befta.data.ResponseData;
import uk.gov.hmcts.befta.dse.ccd.CcdRoleConfig;
import uk.gov.hmcts.jsonstore.JsonStoreWithInheritance;

class JacksonCompatibilityTest {

    @Test
    void preservesSnakeCaseRoleConfiguration() throws IOException {
        String json = "{\"role\":\"caseworker\",\"security_classification\":\"PUBLIC\"}";
        CcdRoleConfig role = JsonUtils.readObjectFromJsonText(json, CcdRoleConfig.class);

        assertEquals("caseworker", role.getRole());
        assertEquals("PUBLIC", role.getSecurityClassification());
        assertEquals(jsonMap(json), jsonMap(JsonUtils.getJsonFromObject(role)));
    }

    @Test
    void preservesRoleConfigurationArraysFromResources() throws IOException {
        CcdRoleConfig[] roles = JsonUtils.readObjectFromJsonResource(
                "ccd-roles-test-data/with-ccd-roles/ccd-roles.json", CcdRoleConfig[].class);

        assertEquals(3, roles.length);
        assertEquals("test-private", roles[1].getRole());
        assertEquals("PRIVATE", roles[1].getSecurityClassification());
        assertEquals(List.of(
                Map.of("role", "test-public", "security_classification", "PUBLIC"),
                Map.of("role", "test-private", "security_classification", "PRIVATE"),
                Map.of("role", "casetest-restricted", "security_classification", "RESTRICTED")),
                JsonUtils.readObjectFromJsonText(JsonUtils.getJsonFromObject(roles), List.class));
    }

    @Test
    void preservesLegacyDateFormat() throws IOException {
        Date date = Date.from(Instant.parse("2024-02-29T12:34:56.789Z"));
        String timestamp = "1709210096789";

        assertEquals(timestamp, JsonUtils.getJsonFromObject(date));
        assertEquals(date, JsonUtils.readObjectFromJsonText(timestamp, Date.class));
        assertEquals(date, JsonUtils.readObjectFromJsonText("\"2024-02-29T12:34:56.789Z\"", Date.class));
        assertEquals(date, JsonUtils.readObjectFromJsonText("1709210096789", Date.class));
    }

    private static class PrimitivePayload {
        public int count;
        public boolean enabled;
        public long total;
        public double ratio;
    }

    @Test
    void omittedPrimitivesUseJavaDefaults() throws IOException {
        PrimitivePayload payload = JsonUtils.readObjectFromJsonText("{}",
                PrimitivePayload.class);

        assertEquals(0, payload.count);
        assertEquals(false, payload.enabled);
        assertEquals(0L, payload.total);
        assertEquals(0.0d, payload.ratio);

        PrimitivePayload explicit = JsonUtils.readObjectFromJsonText(
                "{\"count\":0,\"enabled\":false,\"total\":0,\"ratio\":0.0}",
                PrimitivePayload.class);
        assertEquals(payload.count, explicit.count);
        assertEquals(payload.enabled, explicit.enabled);
        assertEquals(payload.total, explicit.total);
        assertEquals(payload.ratio, explicit.ratio);
    }

    @Test
    void preservesDeclaredRequestPropertyOrder() throws IOException {
        RequestData request = new RequestData();

        assertEquals(
                "{\"headers\":null,\"pathVariables\":null,\"queryParams\":null,\"body\":null,\"multipart\":false}",
                JsonUtils.getJsonFromObject(request));

        request.setHeaders(Map.of("Content-Type", "application/json"));
        request.setPathVariables(Map.of("caseId", "42"));
        request.setQueryParams(Map.of("page", "1"));
        request.setBody(Map.of("name", "test"));

        assertEquals(
                "{\"headers\":{\"Content-Type\":\"application/json\"},"
                        + "\"pathVariables\":{\"caseId\":\"42\"},"
                        + "\"queryParams\":{\"page\":\"1\"},"
                        + "\"body\":{\"name\":\"test\"},"
                        + "\"multipart\":false}",
                JsonUtils.getJsonFromObject(request));
    }

    @Test
    void preservesInheritedTestDataAndRequestBodyFormats() throws Exception {
        JsonStoreWithInheritance store = new JsonStoreWithInheritance() {
            @Override
            protected void buildObjectStore() {
                rootNode = new ObjectMapper().readTree("""
                    [
                      {
                        "_guid_": "base",
                        "users": { "invokingUser": { "username": "test-user", "id": "123" } },
                        "request": {
                          "body": {
                            "date_of_birth": "2024-02-29",
                            "created_at": "2024-02-29T12:34:56.789Z"
                          }
                        },
                        "expectedResponse": { "responseCode": 200, "body": { "case_status": "open" } }
                      },
                      {
                        "_guid_": "child",
                        "_extends_": "base",
                        "request": { "body": { "security_classification": "PUBLIC" } }
                      }
                    ]
                    """);
            }
        };
        HttpTestData data = store.getObjectWithId("child", HttpTestData.class);
        Map<String, Object> expectedBody = Map.of(
                "date_of_birth", "2024-02-29",
                "created_at", "2024-02-29T12:34:56.789Z",
                "security_classification", "PUBLIC");

        assertEquals("child", data.get_guid_());
        assertEquals("test-user", data.getUsers().get("invokingUser").getUsername());
        assertEquals(200, data.getExpectedResponse().getResponseCode());
        assertEquals(Map.of("case_status", "open"), data.getExpectedResponse().getBody());
        assertEquals(expectedBody, data.getRequest().getBody());
        assertEquals(expectedBody, jsonMap(JsonUtils.getJsonFromObject(data.getRequest().getBody())));
    }

    @Test
    void preservesRequestAndResponseJsonFormats() throws IOException {
        String requestJson = """
            {"headers":{"Content-Type":"application/json"},"pathVariables":{"caseId":"42"},
             "queryParams":{},"body":{"hearing_date":"2024-02-29"}}
            """;
        RequestData request = JsonUtils.readObjectFromJsonText(requestJson, RequestData.class);
        String expectedRequestJson = """
            {"headers":{"Content-Type":"application/json"},"pathVariables":{"caseId":"42"},
             "queryParams":{},"body":{"hearing_date":"2024-02-29"},"multipart":false}
            """;
        assertEquals(jsonMap(expectedRequestJson), jsonMap(JsonUtils.getJsonFromObject(request)));

        String responseJson = """
            {"responseCode":200,"responseMessage":"OK","headers":{"Content-Type":"application/json"},
             "body":{"last_modified":"2024-02-29T12:34:56.789Z","case_status":"open"}}
            """;
        ResponseData response = JsonUtils.readObjectFromJsonText(responseJson, ResponseData.class);
        assertEquals("application/json", response.getHeaders().get("content-type"));
        assertEquals(jsonMap(responseJson), jsonMap(JsonUtils.getJsonFromObject(response)));
        assertEquals(response, JsonUtils.readObjectFromJsonText(JsonUtils.getJsonFromObject(response), ResponseData.class));
    }

    @Test
    void preservesRecentExecutionInfoOnDisk(@TempDir Path tempDir) throws IOException {
        String json = """
            {"dataSetupEnvironment":"test","lastExecutionTime":"2024-02-29T12:34:56.789",
             "lastExecutionProjectRepo":"project","lastExecutionProjectBranch":"main"}
            """;
        RecentExecutionsInfo info = JsonUtils.readObjectFromJsonText(json, RecentExecutionsInfo.class);
        Path file = tempDir.resolve("recent-executions.json");

        JsonUtils.writeJsonToFile(file.toString(), info);
        RecentExecutionsInfo restored = JsonUtils.readObjectFromJsonFile(file.toString(), RecentExecutionsInfo.class);
        assertEquals("2024-02-29T12:34:56.789", restored.getLastExecutionTime());
        assertEquals(jsonMap(json), jsonMap(JsonUtils.getJsonFromObject(restored)));
    }

    @Test
    void preservesFileInBodyJsonFormat() throws IOException {
        FileInBody file = new FileInBody("file");
        file.setSize("123");
        file.setContentHash("hash");

        assertEquals(Map.of("fullPath", "file", "size", "123", "contentHash", "hash"),
                jsonMap(JsonUtils.getJsonFromObject(file)));
    }

    @Test
    void preservesFeignAuthenticationPayloads() throws IOException {
        Jackson3Decoder decoder = new Jackson3Decoder();
        AuthApi.AuthenticateUserResponse authorization = (AuthApi.AuthenticateUserResponse) decoder.decode(
                response("{\"code\":\"auth-code\"}"), AuthApi.AuthenticateUserResponse.class);
        AuthApi.TokenExchangeResponse token = (AuthApi.TokenExchangeResponse) decoder.decode(
                response("{\"access_token\":\"test-token\"}"), AuthApi.TokenExchangeResponse.class);
        AuthApi.User user = (AuthApi.User) decoder.decode(
                response("{\"id\":\"123\",\"roles\":[\"caseworker\"]}"), AuthApi.User.class);
        AuthApi.IdamUser idamUser = (AuthApi.IdamUser) decoder.decode(
                response("{\"uid\":\"456\",\"roles\":[\"citizen\"]}"), AuthApi.IdamUser.class);

        assertEquals("auth-code", authorization.getCode());
        assertEquals("test-token", token.getAccessToken());
        assertEquals("123", user.getId());
        assertEquals(List.of("caseworker"), user.getRoles());
        assertEquals("456", idamUser.getUid());
        assertEquals(List.of("citizen"), idamUser.getRoles());

        Map<String, String> serviceCredentials = Map.of("microservice", "test-service", "oneTimePassword", "123456");
        RequestTemplate template = new RequestTemplate();
        new Jackson3Encoder().encode(serviceCredentials, Map.class, template);
        assertEquals(serviceCredentials, jsonMap(new String(template.body(), StandardCharsets.UTF_8)));
    }

    private static Map<?, ?> jsonMap(String json) throws IOException {
        return JsonUtils.readObjectFromJsonText(json, Map.class);
    }

    private static Response response(String json) {
        Request request = Request.create(Request.HttpMethod.GET, "http://localhost", Map.of(),
                null, StandardCharsets.UTF_8, new RequestTemplate());
        return Response.builder().status(200).request(request).body(json, StandardCharsets.UTF_8).build();
    }
}
