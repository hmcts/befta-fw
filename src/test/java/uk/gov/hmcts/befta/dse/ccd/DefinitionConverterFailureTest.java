package uk.gov.hmcts.befta.dse.ccd;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.befta.exception.DefinitionTransformerException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DefinitionConverterFailureTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void shouldPropagateValidationFailureToCaller() throws Exception {
        Path input = invalidWorkbook("CaseTypesOrder");
        String[] args = {"to-json", input.toString(), temporaryDirectory.resolve("output").toString(), "false"};

        assertThatThrownBy(() -> DefinitionConverter.main(args))
            .isInstanceOf(DefinitionTransformerException.class)
            .hasMessageContaining("CaseTypesOrder").hasMessageContaining("1.5");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CaseTypesOrder", "caseTypesOrder"})
    void shouldExitUnsuccessfullyAndPreserveExistingJson(String heading) throws Exception {
        Path input = invalidWorkbook(heading);
        Path output = temporaryDirectory.resolve("output");
        Path previous = output.resolve("definition/common/CaseType.json");
        Files.createDirectories(previous.getParent());
        String previousJson = "[{\"ID\":\"TestCase\",\"CaseTypesOrder\":63}]";
        Files.writeString(previous, previousJson);
        Path log = temporaryDirectory.resolve("conversion.log");
        String executable = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("befta.test.runtime.classpath", System.getProperty("java.class.path"));
        Process process = new ProcessBuilder(executable, "-cp", classpath, DefinitionConverter.class.getName(),
            "to-json", input.toString(), output.toString(), "false")
            .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertThat(process.waitFor(30, TimeUnit.SECONDS)).as("Converter must terminate").isTrue();
            assertThat(process.exitValue()).isNotZero();
            assertThat(Files.readString(log)).contains("CaseTypesOrder", "1.5", "row 4")
                .doesNotContain("Definition conversion completed successfully.");
            assertThat(Files.readString(previous)).isEqualTo(previousJson);
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private Path invalidWorkbook(String heading) throws Exception {
        Path path = temporaryDirectory.resolve("definition.xlsx");
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet("CaseType");
            sheet.createRow(0).createCell(0).setCellValue("CaseType");
            sheet.createRow(1);
            var headers = sheet.createRow(2);
            headers.createCell(0).setCellValue("ID");
            headers.createCell(1).setCellValue(heading);
            var row = sheet.createRow(3);
            row.createCell(0).setCellValue("TestCase");
            row.createCell(1).setCellValue(1.5);
            try (var output = Files.newOutputStream(path)) {
                workbook.write(output);
            }
        }
        return path;
    }
}
