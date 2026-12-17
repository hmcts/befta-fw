/**
 * 
 */
package uk.gov.hmcts.befta.dse.ccd.definition.converter;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;

import uk.gov.hmcts.befta.exception.DefinitionTransformerException;
import uk.gov.hmcts.befta.util.FileUtils;

/**
 * @author korneleehenry
 *
 */
class ExcelTransformerTest {

    private static final String DEFAULT_DEFINITIONS_PATH_EXCEL = "src/test/resources/uk/gov/hmcts/befta/dse/ccd/definitions/excel/CCD_CNP_27.xlsx";

    private static final String TEMPORARY_DEFINITION_FOLDER = "temp_dir/ExcelTransformerTest/"
            + System.currentTimeMillis() + "/definition_files";

    @AfterEach
    void cleanup() {
        FileUtils.deleteDirectory(TEMPORARY_DEFINITION_FOLDER);
        FileUtils.deleteDirectory("temp_dir/ExcelTransformerTest");
    }

	/**
	 * Test method for {@link uk.gov.hmcts.befta.dse.ccd.definition.converter.ExcelTransformer#transformToJson()}.
	 */
	@Test
	void testTransformToJson() {
		ExcelTransformer excelTransformer = new ExcelTransformer(DEFAULT_DEFINITIONS_PATH_EXCEL,TEMPORARY_DEFINITION_FOLDER,true);
		excelTransformer.transformToJson();
    	assertTrue(FileUtils.deleteDirectory(TEMPORARY_DEFINITION_FOLDER));
	}

	/**
	 * Test method for {@link uk.gov.hmcts.befta.dse.ccd.definition.converter.ExcelTransformer#ExcelTransformer(java.lang.String, java.lang.String, boolean)}.
	 */
	@Test
	void testExcelTransformerStringStringBoolean() {
		ExcelTransformer excelTransformer = new ExcelTransformer(DEFAULT_DEFINITIONS_PATH_EXCEL,TEMPORARY_DEFINITION_FOLDER,true);
		assertNotNull(excelTransformer);
	}

	/**
	 * Test method for {@link uk.gov.hmcts.befta.dse.ccd.definition.converter.ExcelTransformer#ExcelTransformer(java.lang.String)}.
	 */
	@Test
	void testExcelTransformerString() {
		ExcelTransformer excelTransformer = new ExcelTransformer(DEFAULT_DEFINITIONS_PATH_EXCEL);
		assertNotNull(excelTransformer);
	}

    @Test
    void missingExcelFileProducesDefinitionTransformerException() {
        ExcelTransformer excelTransformer =
            new ExcelTransformer("target/does-not-exist.xlsx", TEMPORARY_DEFINITION_FOLDER, true);

        DefinitionTransformerException exception =
            assertThrows(DefinitionTransformerException.class, excelTransformer::transformToJson);

        assertTrue(exception.getMessage().contains("Unable to read Excel file"));
    }

}
