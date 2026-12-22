package uk.gov.hmcts.jsonstore;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import java.util.Map;

import uk.gov.hmcts.befta.data.HttpTestData;
import uk.gov.hmcts.befta.data.HttpTestDataSource;
import uk.gov.hmcts.befta.data.JsonStoreHttpTestDataSource;
import uk.gov.hmcts.befta.exception.InvalidTestDataException;
import uk.gov.hmcts.befta.util.JsonUtils;
import uk.gov.hmcts.befta.util.MapVerificationResult;
import uk.gov.hmcts.befta.util.MapVerifier;


public class JsonStoreWithInheritanceTest {

    private static final String[] TEST_DATA_RESOURCE_PACKAGES = {"framework-test-data/features"};
    private static final HttpTestDataSource TEST_DATA_RESOURCE = new JsonStoreHttpTestDataSource(
            TEST_DATA_RESOURCE_PACKAGES);

    private static final String[] TEST_DATA_RESOURCE_PACKAGES_WITH_DUPLICATE_GUIDS = {"framework-test-data-duplicate-guids/features-with-duplicate-guids"};
    private static final HttpTestDataSource TEST_DATA_RESOURCE_WITH_DUPLICATE_GUIDS = new JsonStoreHttpTestDataSource(
            TEST_DATA_RESOURCE_PACKAGES_WITH_DUPLICATE_GUIDS);

    @Test
    public void shouldHaveOnlyUniqueGUID() {
        final RuntimeException exception = assertThrows(RuntimeException.class, () ->
                TEST_DATA_RESOURCE_WITH_DUPLICATE_GUIDS.getDataForTestCall("F-050_Test_Data_Base"));
        assertThat(exception.getMessage(), is("uk.gov.hmcts.befta.exception.InvalidTestDataException: Object with _guid_=F-050_Test_Data_Base already exists"));
        assertThat(exception.getCause(), is(instanceOf(InvalidTestDataException.class)));
    }

    @Test
    public void shouldHaveTheSameDataInBaseRequestAndExtensionResponseBodies() {
        HttpTestData base = TEST_DATA_RESOURCE.getDataForTestCall("F-050_Test_Data_Base");
        HttpTestData extension = TEST_DATA_RESOURCE.getDataForTestCall("S-301");

        @SuppressWarnings("unchecked")
        MapVerificationResult result = new MapVerifier("", 5).verifyMap(
                (Map<String, Object>) base.getRequest().getBody().get("data"),
                (Map<String, Object>) extension.getExpectedResponse().getBody().get("data"));

        Assertions.assertArrayEquals(new Object[]{"an active profile in CCD"}, base.getSpecs().toArray());
        Assertions.assertArrayEquals(new Object[]{"an active profile in CCD", "has the 200 return code"},
                                 extension.getSpecs().toArray());

        Assertions.assertTrue(result.isVerified());
    }

    @Test
    public void shouldHaveTheSameDataInExtensionRequestAndExtensionResponseBodies() {
        HttpTestData extension = TEST_DATA_RESOURCE.getDataForTestCall("S-301");

        @SuppressWarnings("unchecked")
        MapVerificationResult result = new MapVerifier("", 2).verifyMap(
                (Map<String, Object>) extension.getRequest().getBody().get("data"),
                (Map<String, Object>) extension.getExpectedResponse().getBody().get("data"));

        Assertions.assertTrue(result.isVerified());
    }

    @Test
    public void shouldMergeArraysStartingWithObjectsInBothOverlayPaths() throws Exception {
        JsonNode child = loadChild("""
            [
              {"_guid_": "parent", "direct": [{"value": "parent"}],
               "nested": {"items": [{"value": "parent"}]}},
              {"_guid_": "child", "_extends_": "parent", "direct": [{"value": "child"}],
               "nested": {"items": [{"value": "child"}]}}
            ]
            """);

        for (JsonNode items : new JsonNode[]{child.get("direct"), child.get("nested").get("items")}) {
            assertThat(items.size(), is(2));
            assertThat(items.get(0).get("value").asString(), is("parent"));
            assertThat(items.get(1).get("value").asString(), is("child"));
        }
    }

    @Test
    public void shouldStillReplaceArraysStartingWithTheMarker() throws Exception {
        JsonNode child = loadChild("""
            [
              {"_guid_": "parent", "direct": ["parent"], "nested": {"items": ["parent"]}},
              {"_guid_": "child", "_extends_": "parent", "direct": ["__befta_replace__", "child"],
               "nested": {"items": ["__befta_replace__", "child"]}}
            ]
            """);

        assertThat(child.get("direct").get(1).asString(), is("child"));
        assertThat(child.get("nested").get("items").size(), is(1));
        assertThat(child.get("nested").get("items").get(0).asString(), is("child"));
    }

    private JsonNode loadChild(String json) throws Exception {
        JsonStoreWithInheritance store = new JsonStoreWithInheritance() {
            @Override
            protected void buildObjectStore() {
                rootNode = JsonUtils.getJsonMapper().readTree(json);
            }
        };
        return store.getRootNode().get(1);
    }
}
