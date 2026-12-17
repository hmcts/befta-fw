/**
 * 
 */
package uk.gov.hmcts.befta.dse.ccd.definition.converter;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junitpioneer.jupiter.SetEnvironmentVariable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import uk.gov.hmcts.befta.dse.ccd.CcdEnvironment;
import uk.gov.hmcts.befta.util.FileUtils;

/**
 * @author korneleehenry
 *
 */
class JsonTransformerTest {

    private static final String DEFAULT_DEFINITIONS_PATH_JSON_EMPTY_1_FILE = "src/test/resources/uk/gov/hmcts/befta/dse/ccd/definitions/invalid/test/1/empty.json";
    private static final String DEFAULT_DEFINITIONS_PATH_JSON_EMPTY = "src/test/resources/uk/gov/hmcts/befta/dse/ccd/definitions/invalid/test";
    private static final String DEFAULT_DEFINITIONS_PATH_JSON = "src/test/resources/uk/gov/hmcts/befta/dse/ccd/definitions/valid/CCD_CNP_27";

    private static final String TEMPORARY_DEFINITION_FOLDER = "temp_dir/JsonTransformerTest/"
            + System.currentTimeMillis() + "/definition_files";
    private static final String TEMPORARY_DEFINITION_FOLDER_EXCEL = TEMPORARY_DEFINITION_FOLDER + "/excel";

    @BeforeEach
    void setup() {
        File tempemptyFile = new File(DEFAULT_DEFINITIONS_PATH_JSON_EMPTY_1_FILE);
        File tempDir = tempemptyFile.getParentFile();
        FileUtils.createDirectoryHierarchy(tempDir);
        try {
            tempemptyFile.createNewFile();
        } catch (IOException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
        }
    }

    @AfterEach
    void cleanup() {
        File tempemptyFile = new File(DEFAULT_DEFINITIONS_PATH_JSON_EMPTY_1_FILE);
        tempemptyFile.delete();
        FileUtils.deleteDirectory(DEFAULT_DEFINITIONS_PATH_JSON_EMPTY);
        FileUtils.deleteDirectory(TEMPORARY_DEFINITION_FOLDER);
        FileUtils.deleteDirectory("temp_dir/JsonTransformerTest");
        new File(DEFAULT_DEFINITIONS_PATH_JSON + ".xlsx").delete();
    }

    /**
     * Test method for
     * {@link uk.gov.hmcts.befta.dse.ccd.definition.converter.JsonTransformer#transformToExcel()}.
     */
    @Test
    @SetEnvironmentVariable(key = "TEST_URL", value = "http://localhost:8080/dummy-api")
    void testTransformToExcel() {
        JsonTransformer jsonTransformer = new JsonTransformer(CcdEnvironment.PREVIEW, DEFAULT_DEFINITIONS_PATH_JSON,
                null);
        String expected = DEFAULT_DEFINITIONS_PATH_JSON + ".xlsx";
        File tempfile = new File(expected);
        String actual = jsonTransformer.transformToExcel();
        assertEquals(expected, actual);
        assertTrue(tempfile.delete());
    }

    /**
     * Test method for
     * {@link uk.gov.hmcts.befta.dse.ccd.definition.converter.JsonTransformer#JsonTransformer(java.lang.String, java.lang.String)}.
     */
    @Test
    void testJsonTransformerStringString() {
        JsonTransformer jsonTransformer = new JsonTransformer(CcdEnvironment.PREVIEW, DEFAULT_DEFINITIONS_PATH_JSON,
                TEMPORARY_DEFINITION_FOLDER_EXCEL);
        assertNotNull(jsonTransformer);
    }

    /**
     * Test method for
     * {@link uk.gov.hmcts.befta.dse.ccd.definition.converter.JsonTransformer#JsonTransformer(java.lang.String)}.
     */
    @Test
    void testJsonTransformerString() {
        JsonTransformer jsonTransformer = new JsonTransformer(CcdEnvironment.PREVIEW, DEFAULT_DEFINITIONS_PATH_JSON);
        assertNotNull(jsonTransformer);
    }

    /**
     * Test method for
     * {@link uk.gov.hmcts.befta.dse.ccd.definition.converter.JsonTransformer#parseDefinitionJson(java.lang.String)}.
     * 
     * @throws IOException
     */
    @Test
    @SetEnvironmentVariable(key = "TEST_URL", value = "http://localhost:8080/dummy-api")
    void testParseDefinitionJson() throws IOException {
        JsonTransformer jsonTransformer = new JsonTransformer(CcdEnvironment.PREVIEW,
                DEFAULT_DEFINITIONS_PATH_JSON_EMPTY);
        jsonTransformer.parseDefinitionJson(DEFAULT_DEFINITIONS_PATH_JSON_EMPTY);
        ;
        assertNotNull(jsonTransformer);
    }

    /**
     * Test method for
     * {@link uk.gov.hmcts.befta.dse.ccd.definition.converter.JsonTransformer#createWorkbook(java.lang.String)}.
     */
    @Test
    @SetEnvironmentVariable(key = "TEST_URL", value = "http://localhost:8080/dummy-api")
    void testCreateWorkbook() {
        JsonTransformer jsonTransformer = new JsonTransformer(CcdEnvironment.PREVIEW, DEFAULT_DEFINITIONS_PATH_JSON,
                TEMPORARY_DEFINITION_FOLDER_EXCEL);
        String expected = TEMPORARY_DEFINITION_FOLDER_EXCEL + "/CCD_CNP_27.xlsx";
        File tempfile = new File(expected);
        String actual = jsonTransformer.transformToExcel();
        assertEquals(expected, actual);
        assertTrue(tempfile.delete());
    }

    @Test
    @SetEnvironmentVariable(key = "TEST_URL", value = "http://localhost:8080/dummy-api")
    void roundtripsJsonThroughExcelAndBack(@TempDir Path tempDir) throws IOException {
        Path excelOutput = tempDir.resolve("excel");
        Path jsonOutput = tempDir.resolve("json");

        JsonTransformer jsonTransformer =
            new JsonTransformer(CcdEnvironment.PREVIEW, DEFAULT_DEFINITIONS_PATH_JSON,
                excelOutput.toString());

        String excelPath = jsonTransformer.transformToExcel();
        assertTrue(new File(excelPath).isFile());

        try (Workbook workbook = WorkbookFactory.create(new File(excelPath))) {
            Sheet jurisdictionSheet = workbook.getSheet("Jurisdiction");
            Sheet caseTypeSheet = workbook.getSheet("CaseType");

            assertNotNull(jurisdictionSheet);
            assertNotNull(caseTypeSheet);
            assertEquals("Jurisdiction", jurisdictionSheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("CaseType", caseTypeSheet.getRow(0).getCell(0).getStringCellValue());
        }

        ExcelTransformer excelTransformer =
            new ExcelTransformer(excelPath, jsonOutput.toString(), true);
        String roundtripFolder = excelTransformer.transformToJson();

        Path jurisdictionJson =
            Path.of(roundtripFolder, "common", "Jurisdiction.json");
        Path caseTypeJson =
            Path.of(roundtripFolder, "common", "CaseType.json");

        assertTrue(jurisdictionJson.toFile().isFile());
        assertTrue(caseTypeJson.toFile().isFile());

        ObjectMapper objectMapper = new ObjectMapper();
        JsonNode jurisdictions = objectMapper.readTree(jurisdictionJson.toFile());
        JsonNode caseTypes = objectMapper.readTree(caseTypeJson.toFile());

        assertEquals("AUTOTEST1", jurisdictions.get(0).get("ID").asString());
        assertEquals("AAT", caseTypes.get(0).get("ID").asString());
    }

}
