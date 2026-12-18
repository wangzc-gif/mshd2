package com.mshd2.service;

import com.mshd2.common.ApiException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class ImportParser {
    private static final int MAX_ROWS = 20_000;
    private static final Set<String> ID_HEADERS = Set.of("id", "编码", "一体化编码", "灾情编码");
    private static final Set<String> DESCRIPTION_HEADERS = Set.of("description", "描述", "灾情描述", "内容");

    public List<ImportRow> parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(400, "请选择要导入的文件");
        }
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String lower = filename.toLowerCase(Locale.ROOT);
        try {
            if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
                try (InputStream input = file.getInputStream()) {
                    return parseExcel(input);
                }
            }
            if (lower.endsWith(".csv")) {
                return parseCsv(file.getBytes());
            }
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(400, "文件解析失败：" + e.getMessage());
        }
        throw new ApiException(400, "仅支持 .xlsx、.xls 或 .csv 文件");
    }

    private List<ImportRow> parseExcel(InputStream input) throws Exception {
        List<ImportRow> rows = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow == null) {
                throw new ApiException(400, "表格为空");
            }
            DataFormatter formatter = new DataFormatter();
            int idCol = -1;
            int descCol = -1;
            for (int i = 0; i < headerRow.getLastCellNum(); i++) {
                String header = normalizeHeader(formatter.formatCellValue(headerRow.getCell(i)));
                if (idCol < 0 && ID_HEADERS.contains(header)) {
                    idCol = i;
                }
                if (descCol < 0 && DESCRIPTION_HEADERS.contains(header)) {
                    descCol = i;
                }
            }
            if (idCol < 0 || descCol < 0) {
                throw new ApiException(400, "表头必须包含 id 和 description 两列（或“编码”“描述”）");
            }
            int last = Math.min(sheet.getLastRowNum(), MAX_ROWS);
            for (int i = sheet.getFirstRowNum() + 1; i <= last; i++) {
                Row row = sheet.getRow(i);
                if (row == null) {
                    continue;
                }
                String id = cellValue(row.getCell(idCol), formatter);
                String description = cellValue(row.getCell(descCol), formatter);
                if (id.isBlank() && description.isBlank()) {
                    continue;
                }
                rows.add(new ImportRow(i + 1, id, description));
            }
        }
        return rows;
    }

    private List<ImportRow> parseCsv(byte[] bytes) throws Exception {
        String text = decodeText(bytes);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setTrim(true)
                .build();
        List<ImportRow> rows = new ArrayList<>();
        try (CSVParser parser = CSVParser.parse(new StringReader(text), format)) {
            List<String> headerNames = parser.getHeaderNames();
            String idHeader = findHeader(headerNames, ID_HEADERS);
            String descHeader = findHeader(headerNames, DESCRIPTION_HEADERS);
            if (idHeader == null || descHeader == null) {
                throw new ApiException(400, "表头必须包含 id 和 description 两列（或“编码”“描述”）");
            }
            int count = 0;
            for (CSVRecord record : parser) {
                if (++count > MAX_ROWS) {
                    throw new ApiException(400, "单次导入最多支持 20000 行");
                }
                String id = record.get(idHeader);
                String description = record.get(descHeader);
                id = id == null ? "" : id.trim();
                description = description == null ? "" : description.trim();
                if (id.isBlank() && description.isBlank()) {
                    continue;
                }
                rows.add(new ImportRow((int) record.getRecordNumber() + 1, id, description));
            }
        }
        return rows;
    }

    private String decodeText(byte[] bytes) {
        int offset = 0;
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            offset = 3;
        }
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, offset, bytes.length - offset))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, offset, bytes.length - offset, Charset.forName("GBK"));
        }
    }

    private String findHeader(java.util.Collection<String> headers, Set<String> candidates) {
        for (String header : headers) {
            if (candidates.contains(normalizeHeader(header))) {
                return header;
            }
        }
        return null;
    }

    private String normalizeHeader(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT);
    }

    private String cellValue(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        return formatter.formatCellValue(cell).trim();
    }

    public record ImportRow(int rowNumber, String id, String description) {
    }
}
