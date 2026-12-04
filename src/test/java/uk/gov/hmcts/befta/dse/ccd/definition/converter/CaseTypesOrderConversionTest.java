package uk.gov.hmcts.befta.dse.ccd.definition.converter;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.befta.exception.DefinitionTransformerException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CaseTypesOrderConversionTest {

    @ParameterizedTest
    @ValueSource(doubles = {1, 63, 99})
    void shouldPreserveWholeNumbers(double value) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Cell cell = orderCell(workbook);
            cell.setCellValue(value);

            assertThat(new SheetReader().transformToJson(cell.getSheet()).get(0).get("CaseTypesOrder").intValue())
                .isEqualTo((int) value);
        }
    }

    @ParameterizedTest
    @ValueSource(doubles = {1.5, 1.0000000000000002, 98.99999999999999, 99.00000000000001,
        -1, 0, 100, 2147483648.0})
    void shouldRejectInvalidNumbersBeforeConversion(double value) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Cell cell = orderCell(workbook);
            cell.setCellValue(value);
            var style = workbook.createCellStyle();
            style.setDataFormat(workbook.createDataFormat().getFormat("0"));
            cell.setCellStyle(style);
            SheetReader reader = new SheetReader();
            Sheet sheet = cell.getSheet();

            assertThatThrownBy(() -> reader.transformToJson(sheet))
                .isInstanceOf(DefinitionTransformerException.class)
                .hasMessageContaining("CaseTypesOrder").hasMessageContaining("CaseType")
                .hasMessageContaining("row 4");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "63", " 99 ", "text", "1.5", "100"})
    void shouldValidateTextWithoutTruncation(String value) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Cell cell = orderCell(workbook);
            cell.setCellValue(value);
            SheetReader reader = new SheetReader();
            Sheet sheet = cell.getSheet();
            if (value.equals("text") || value.equals("1.5") || value.equals("100")) {
                assertThatThrownBy(() -> reader.transformToJson(sheet))
                    .isInstanceOf(DefinitionTransformerException.class);
            } else {
                assertThat(reader.transformToJson(sheet).get(0).get("CaseTypesOrder").asText())
                    .isEqualTo(value.trim());
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"formula", "error", "boolean"})
    void shouldRejectUnsupportedCellTypes(String type) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Cell cell = orderCell(workbook);
            if (type.equals("formula")) {
                cell.setCellFormula("1+1");
            } else if (type.equals("error")) {
                cell.setCellErrorValue(FormulaError.DIV0.getCode());
            } else {
                cell.setCellValue(true);
            }
            SheetReader reader = new SheetReader();
            Sheet sheet = cell.getSheet();

            assertThatThrownBy(() -> reader.transformToJson(sheet))
                .isInstanceOf(DefinitionTransformerException.class)
                .hasMessageContaining("row 4");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"CaseTypesOrder", "caseTypesOrder", "casetypesorder", "CASETYPESORDER"})
    void shouldRejectFractionRegardlessOfHeadingCapitalisation(String heading) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Cell cell = orderCell(workbook);
            cell.getSheet().getRow(2).getCell(1).setCellValue(heading);
            cell.setCellValue(1.5);
            SheetReader reader = new SheetReader();
            Sheet sheet = cell.getSheet();

            assertThatThrownBy(() -> reader.transformToJson(sheet))
                .isInstanceOf(DefinitionTransformerException.class)
                .hasMessageContaining("CaseTypesOrder").hasMessageContaining("1.5")
                .hasMessageContaining("row 4");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"CaseTypesOrder", "caseTypesOrder", "casetypesorder", "CASETYPESORDER"})
    void shouldPreserveWholeNumberRegardlessOfHeadingCapitalisation(String heading) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Cell cell = orderCell(workbook);
            cell.getSheet().getRow(2).getCell(1).setCellValue(heading);
            cell.setCellValue(63);

            assertThat(new SheetReader().transformToJson(cell.getSheet()).get(0).get("CaseTypesOrder").intValue())
                .isEqualTo(63);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.00000000000000001", "98.99999999999999999", "99.00000000000000001"})
    void shouldValidateStoredNumericTextBeforeDoubleConversion(String value) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            var cell = (org.apache.poi.xssf.usermodel.XSSFCell) orderCell(workbook);
            cell.setCellValue(1);
            cell.getCTCell().setV(value);
            SheetReader reader = new SheetReader();
            Sheet sheet = cell.getSheet();

            assertThatThrownBy(() -> reader.transformToJson(sheet))
                .isInstanceOf(DefinitionTransformerException.class).hasMessageContaining(value);
        }
    }

    private Cell orderCell(XSSFWorkbook workbook) {
        Sheet sheet = workbook.createSheet("CaseType");
        sheet.createRow(0).createCell(0).setCellValue("CaseType");
        sheet.createRow(1);
        var headings = sheet.createRow(2);
        headings.createCell(0).setCellValue("ID");
        headings.createCell(1).setCellValue("CaseTypesOrder");
        var row = sheet.createRow(3);
        row.createCell(0).setCellValue("TestCase");
        return row.createCell(1);
    }
}
