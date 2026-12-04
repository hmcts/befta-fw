package uk.gov.hmcts.befta.dse.ccd.definition.converter;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

public class SheetWriter {

    private ArrayList<String> keys;
    private CellStyle cellDateStyle;

    public XSSFWorkbook addSheetToXlxs(XSSFWorkbook workbook, String sheetName, ArrayNode sheetArrayNode) {
        setCellDateStyle(ExcelProcessingUtils.getExcelDateCellStyle(workbook));
        if (!sheetArrayNode.isEmpty()) {
            Sheet sheet = workbook.createSheet(sheetName);
            sheet.createRow(0).createCell(0).setCellValue(sheetName);
            sheet.createRow(1); // blank row required - normally contains description
            createHeaderRow(sheet, sheetArrayNode);

            for (JsonNode row : sheetArrayNode) {
                writeRowToSheet(sheet, row);
            }

        }

        return workbook;

    }

    /**
     * Create a row consisting of the column headers for the particular ccd
     * definition sheet/tab
     * 
     * @param sheet sheet
     * @param sheetArrayNode sheetArrayNode
     */
    private void createHeaderRow(Sheet sheet, ArrayNode sheetArrayNode) {
        Set<String> headers = new LinkedHashSet<>();
        for (JsonNode record : sheetArrayNode) {
            record.fieldNames().forEachRemaining(column -> headers.add(
                CaseTypesOrderValue.isColumn(sheet.getSheetName(), column) ? CaseTypesOrderValue.COLUMN : column));
        }
        ArrayList<String> keys = new ArrayList<>(headers);
        int nextRow = sheet.getPhysicalNumberOfRows();
        Row row = sheet.createRow(nextRow);
        for (int columnIndex = 0; columnIndex < keys.size(); columnIndex++) {
            row.createCell(columnIndex).setCellValue(keys.get(columnIndex));
        }

        setKeys(keys);
    }

    /**
     * Generate a row on the excel sheet/tab from the json node
     * 
     * @param sheet sheet
     * @param jsonNodeRow jsonNodeRow
     */
    private void writeRowToSheet(Sheet sheet, JsonNode jsonNodeRow) {
        int nextRow = sheet.getPhysicalNumberOfRows();
        Row row = sheet.createRow(nextRow);
        for (int columnIndex = 0; columnIndex < getKeys().size(); columnIndex++) {
            String column = getKeys().get(columnIndex);
            Cell cell = row.createCell(columnIndex);
            JsonNode jsonCellObject = valueForColumn(jsonNodeRow, sheet.getSheetName(), column, row.getRowNum() + 1);
            if (jsonCellObject == null || jsonCellObject.isNull()) {
                continue;
            }
            if (CaseTypesOrderValue.isColumn(sheet.getSheetName(), column)) {
                if (!jsonCellObject.isNumber() && !jsonCellObject.isTextual()) {
                    throw CaseTypesOrderValue.invalid(row.getRowNum() + 1, jsonCellObject.toString());
                }
                Integer order = CaseTypesOrderValue.parse(jsonCellObject.asText(), row.getRowNum() + 1);
                if (order != null) {
                    cell.setCellValue(order);
                }
                continue;
            }

            switch (jsonCellObject.getNodeType()) {
            case STRING:
                String value = jsonCellObject.asText();
                if ((column.equals("LiveFrom") || column.equals("LiveTo")) && !value.isEmpty()) {
                    try {
                        Date dt = new SimpleDateFormat("dd/MM/yy").parse(value);
                        cell.setCellValue(dt);
                        cell.setCellStyle(getCellDateStyle());
                    } catch (ParseException e) {
                        throw new RuntimeException(e);
                    }
                } else if (!value.isEmpty()) {
                    cell.setCellValue(jsonCellObject.asText());
                }
                break;
            case NUMBER:
                cell.setCellValue(jsonCellObject.asInt());
                break;
            default:
                throw new RuntimeException("not sure what data type this json node is");
            }
        }
    }

    private JsonNode valueForColumn(JsonNode record, String sheet, String column, int row) {
        if (!CaseTypesOrderValue.isColumn(sheet, column)) {
            return record.get(column);
        }
        JsonNode value = null;
        Iterator<String> fields = record.fieldNames();
        while (fields.hasNext()) {
            String field = fields.next();
            if (CaseTypesOrderValue.COLUMN.equalsIgnoreCase(field)) {
                if (value != null) {
                    throw CaseTypesOrderValue.invalid(row, "duplicate fields");
                }
                value = record.get(field);
            }
        }
        return value;
    }

    private ArrayList<String> getKeys() {
        return keys;
    }

    private void setKeys(ArrayList<String> keys) {
        this.keys = keys;
    }

    public CellStyle getCellDateStyle() {
        return cellDateStyle;
    }

    public void setCellDateStyle(CellStyle cellDateStyle) {
        this.cellDateStyle = cellDateStyle;
    }

}
