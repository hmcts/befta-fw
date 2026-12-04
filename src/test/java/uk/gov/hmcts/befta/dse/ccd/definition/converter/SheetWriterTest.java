package uk.gov.hmcts.befta.dse.ccd.definition.converter;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.befta.dse.ccd.CcdEnvironment;
import uk.gov.hmcts.befta.exception.DefinitionTransformerException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SheetWriterTest {
    private final ObjectMapper mapper = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    @TempDir
    Path temporaryDirectory;

    @Test
    void shouldIncludeOptionalFieldFirstPresentInLaterRecord() throws Exception {
        ArrayNode rows = rows("[{\"ID\":\"A\",\"Name\":\"First\"},"
            + "{\"ID\":\"B\",\"Name\":\"Second\",\"CaseTypesOrder\":63}]");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            new SheetWriter().addSheetToXlxs(workbook, "CaseType", rows);
            var sheet = workbook.getSheet("CaseType");

            assertThat(sheet.getRow(2).getCell(2).getStringCellValue()).isEqualTo("CaseTypesOrder");
            assertThat(sheet.getRow(3).getCell(2).getCellType()).isEqualTo(CellType.BLANK);
            assertThat(sheet.getRow(4).getCell(2).getNumericCellValue()).isEqualTo(63);
            var result = new SheetReader().transformToJson(sheet);
            assertThat(result.get(0).get("ID").asText()).isEqualTo("A");
            assertThat(result.get(0).get("CaseTypesOrder").asText()).isEmpty();
            assertThat(result.get(1).get("CaseTypesOrder").intValue()).isEqualTo(63);
        }
    }

    @Test
    void shouldWriteValuesByNameWhenJsonKeysAreReordered() throws Exception {
        ArrayNode rows = rows("[{\"ID\":\"A\",\"Name\":\"First\",\"CaseTypesOrder\":63},"
            + "{\"Name\":\"Second\",\"CaseTypesOrder\":7,\"ID\":\"B\"}]");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            new SheetWriter().addSheetToXlxs(workbook, "CaseType", rows);
            var sheet = workbook.getSheet("CaseType");

            assertThat(sheet.getRow(4).getCell(0).getStringCellValue()).isEqualTo("B");
            assertThat(sheet.getRow(4).getCell(1).getStringCellValue()).isEqualTo("Second");
            assertThat(sheet.getRow(4).getCell(2).getNumericCellValue()).isEqualTo(7);
            var result = new SheetReader().transformToJson(sheet);
            assertThat(result.get(1).get("ID").asText()).isEqualTo("B");
            assertThat(result.get(1).get("Name").asText()).isEqualTo("Second");
        }
    }

    @Test
    void shouldKeepLaterColumnsAlignedWhenAnOrderIsMissingOrNull() throws Exception {
        ArrayNode rows = rows("[{\"ID\":\"A\",\"CaseTypesOrder\":63,\"Name\":\"First\"},"
            + "{\"ID\":\"B\",\"Name\":\"Second\"},"
            + "{\"ID\":\"C\",\"Name\":\"Third\",\"CaseTypesOrder\":null}]");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            new SheetWriter().addSheetToXlxs(workbook, "CaseType", rows);
            var sheet = workbook.getSheet("CaseType");

            assertThat(sheet.getRow(4).getCell(1).getCellType()).isEqualTo(CellType.BLANK);
            assertThat(sheet.getRow(5).getCell(1).getCellType()).isEqualTo(CellType.BLANK);
            assertThat(sheet.getRow(4).getCell(2).getStringCellValue()).isEqualTo("Second");
            assertThat(sheet.getRow(5).getCell(2).getStringCellValue()).isEqualTo("Third");
        }
    }

    @Test
    void shouldUseOneOrderColumnForCaseVariantsAcrossRows() throws Exception {
        ArrayNode rows = rows("[{\"ID\":\"A\",\"CaseTypesOrder\":63},"
            + "{\"ID\":\"B\",\"caseTypesOrder\":7}]");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            new SheetWriter().addSheetToXlxs(workbook, "CaseType", rows);
            var sheet = workbook.getSheet("CaseType");

            assertThat(sheet.getRow(2).getLastCellNum()).isEqualTo((short) 2);
            assertThat(sheet.getRow(3).getCell(1).getNumericCellValue()).isEqualTo(63);
            assertThat(sheet.getRow(4).getCell(1).getNumericCellValue()).isEqualTo(7);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "7", "1.5"})
    void shouldRejectAmbiguousOrderFieldsWithinOneRecord(String value) throws Exception {
        ArrayNode rows = rows("[{\"ID\":\"A\",\"CaseTypesOrder\":63,\"caseTypesOrder\":" + value + "}]");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            SheetWriter writer = new SheetWriter();

            assertThatThrownBy(() -> writer.addSheetToXlxs(workbook, "CaseType", rows))
                .isInstanceOf(DefinitionTransformerException.class).hasMessageContaining("duplicate fields");
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 63, 99})
    void shouldRoundTripValidWholeNumbers(int value) throws Exception {
        ArrayNode rows = rows("[{\"ID\":\"A\",\"CaseTypesOrder\":" + value + "}]");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            new SheetWriter().addSheetToXlxs(workbook, "CaseType", rows);

            assertThat(new SheetReader().transformToJson(workbook.getSheet("CaseType")))
                .isEqualTo(rows);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.5", "1.0000000000000002", "1.00000000000000001", "0", "-1", "100",
        "2147483648", "4294967297", "true", "{}", "[]", "\"text\"", "\"1.5\""})
    void shouldRejectInvalidOrdersWithoutTruncation(String value) throws Exception {
        ArrayNode rows = rows("[{\"ID\":\"A\",\"CaseTypesOrder\":" + value + "}]");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            SheetWriter writer = new SheetWriter();

            assertThatThrownBy(() -> writer.addSheetToXlxs(workbook, "CaseType", rows))
                .isInstanceOf(DefinitionTransformerException.class)
                .hasMessageContaining("CaseTypesOrder").hasMessageContaining("row 4");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"\"", "\" \"", "\"63\"", "\" 99 \""})
    void shouldSupportOptionalAndTrimmedText(String value) throws Exception {
        ArrayNode rows = rows("[{\"ID\":\"A\",\"CaseTypesOrder\":" + value + "}]");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            new SheetWriter().addSheetToXlxs(workbook, "CaseType", rows);
            var result = new SheetReader().transformToJson(workbook.getSheet("CaseType"));

            assertThat(result.get(0).get("CaseTypesOrder").asText()).isEqualTo(rows.get(0)
                .get("CaseTypesOrder").asText().trim());
        }
    }

    @Test
    void shouldPreserveLegacySheetsWithoutOrderColumn() throws Exception {
        ArrayNode rows = rows("[{\"ID\":\"A\",\"Name\":\"First\",\"DisplayOrder\":2}]");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            new SheetWriter().addSheetToXlxs(workbook, "CaseField", rows);

            assertThat(new SheetReader().transformToJson(workbook.getSheet("CaseField"))).isEqualTo(rows);
        }
    }

    @Test
    void shouldConvertJsonFilesWithLaterOptionalFields() throws Exception {
        Path common = temporaryDirectory.resolve("input/common");
        Files.createDirectories(common);
        Files.writeString(common.resolve("CaseType.json"), "[{\"ID\":\"A\",\"Name\":\"First\"},"
            + "{\"ID\":\"B\",\"Name\":\"Second\",\"CaseTypesOrder\":63}]");
        JsonTransformer transformer = new JsonTransformer(CcdEnvironment.LOCAL, common.getParent().toString(),
            temporaryDirectory.resolve("output").toString());

        Path path = Path.of(transformer.transformToExcel());

        try (var input = Files.newInputStream(path); XSSFWorkbook workbook = new XSSFWorkbook(input)) {
            var result = new SheetReader().transformToJson(workbook.getSheet("CaseType"));
            assertThat(result).hasSize(2);
            assertThat(result.get(0).get("CaseTypesOrder").asText()).isEmpty();
            assertThat(result.get(1).get("CaseTypesOrder").intValue()).isEqualTo(63);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.5", "1.00000000000000001"})
    void shouldRejectExactFractionsReadFromJsonFiles(String value) throws Exception {
        Path common = temporaryDirectory.resolve("input/common");
        Files.createDirectories(common);
        Files.writeString(common.resolve("CaseType.json"), "[{\"ID\":\"A\",\"CaseTypesOrder\":" + value + "}]");
        JsonTransformer transformer = new JsonTransformer(CcdEnvironment.LOCAL, common.getParent().toString(),
            temporaryDirectory.resolve("output").toString());

        assertThatThrownBy(transformer::transformToExcel).isInstanceOf(DefinitionTransformerException.class)
            .hasMessageContaining(value);
        assertThat(temporaryDirectory.resolve("output/input.xlsx")).doesNotExist();
    }

    private ArrayNode rows(String json) throws Exception {
        return (ArrayNode) mapper.readTree(json);
    }
}
