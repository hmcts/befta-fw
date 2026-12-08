package uk.gov.hmcts.befta.dse.ccd.definition.converter;

import java.math.BigDecimal;
import uk.gov.hmcts.befta.exception.DefinitionTransformerException;

final class CaseTypesOrderValue {
    static final String COLUMN = "CaseTypesOrder";

    private CaseTypesOrderValue() {
    }

    static boolean isColumn(String sheet, String column) {
        return "CaseType".equals(sheet) && COLUMN.equalsIgnoreCase(column);
    }

    static Integer parse(String value, int row) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        final int order;
        try {
            order = new BigDecimal(value.trim()).intValueExact();
        } catch (NumberFormatException | ArithmeticException exception) {
            throw invalid(row, value);
        }
        if (order < 1 || order > 99) {
            throw invalid(row, value);
        }
        return order;
    }

    static DefinitionTransformerException invalid(int row, String value) {
        return new DefinitionTransformerException("Invalid CaseTypesOrder '" + value
            + "' in sheet 'CaseType', row " + row + ": expected a whole number from 1 to 99");
    }
}
