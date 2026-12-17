/**
 * 
 */
package uk.gov.hmcts.befta.dse.ccd.definition.converter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.apache.poi.EncryptedDocumentException;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.node.ArrayNode;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * @author korneleehenry
 *
 */
class SheetReaderTest {

    public static final String DEFAULT_DEFINITIONS_PATH_EXCEL = "src/test/resources/uk/gov/hmcts/befta/dse/ccd/definitions/excel/CCD_CNP_27.xlsx";

	/**
	 * Test method for {@link uk.gov.hmcts.befta.dse.ccd.definition.converter.SheetReader#transformToJson(org.apache.poi.ss.usermodel.Sheet)}.
	 * @throws IOException 
	 * @throws EncryptedDocumentException 
	 */
	@Test
	void testTransformToJson() throws EncryptedDocumentException, IOException {
        try (FileInputStream inputStream = new FileInputStream(new File(DEFAULT_DEFINITIONS_PATH_EXCEL));
             Workbook workbook = WorkbookFactory.create(inputStream)) {
	        Sheet sheet = workbook.getSheetAt(0);
	        int totalRows = sheet.getPhysicalNumberOfRows();
	        for (int i =3; i < totalRows; i++) {
	        	Row row = sheet.getRow(i);
		        sheet.removeRow(row);
	        }
	        SheetReader sheetTransformer = new SheetReader();
	        ArrayNode arrayNode = sheetTransformer.transformToJson(sheet);
	        assertNotNull(arrayNode);
	        assertTrue(arrayNode.size()==1);
        }
	}

    @Test
    void transformsSupportedCellTypesAndSkipsBlankRows() throws ParseException, IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Test");
            Row header = sheet.createRow(2);
            header.createCell(0).setCellValue("LiveFrom");
            header.createCell(1).setCellValue("Count");
            header.createCell(2).setCellValue("Enabled");
            header.createCell(3).setCellValue("Text");

            CreationHelper creationHelper = workbook.getCreationHelper();
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(creationHelper.createDataFormat().getFormat("DD/mm/YYYY"));

            Date date = new SimpleDateFormat("dd/MM/yyyy").parse("17/12/2026");
            Row data = sheet.createRow(3);
            data.createCell(0).setCellValue(date);
            data.getCell(0).setCellStyle(dateStyle);
            data.createCell(1).setCellValue(42.9);
            data.createCell(2).setCellValue(true);
            data.createCell(3).setCellValue("value");

            sheet.createRow(4);
            sheet.createRow(5).createCell(0).setBlank();

            ArrayNode result = new SheetReader().transformToJson(sheet);

            assertEquals(1, result.size());
            assertEquals("17/12/2026", result.get(0).get("LiveFrom").asString());
            assertEquals(42, result.get(0).get("Count").asInt());
            assertEquals("true", result.get(0).get("Enabled").asString());
            assertEquals("value", result.get(0).get("Text").asString());
        }
    }

}
