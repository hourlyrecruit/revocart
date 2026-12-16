package com.revocart.operations.service;

import com.revocart.operations.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Dependency-free PDF and XLSX exports for acquisition reporting.
 */
@Service
public class AcquisitionReportService {

    private static final String[] COLUMNS = {"id", "request_reference", "status", "visit_type", "device_category",
            "brand", "model", "customer_name", "customer_phone", "offer_amount", "offer_currency",
            "customer_decision", "inspection_result", "collection_receipt", "created_at", "updated_at"};

    public byte[] exportPdf(String title, List<Map<String, Object>> rows) {
        StringBuilder lines = new StringBuilder();
        lines.append(title).append('\n');
        lines.append("Generated: ").append(Instant.now()).append('\n');
        lines.append("Records: ").append(rows.size()).append("\n\n");
        for (Map<String, Object> row : rows) {
            for (String column : COLUMNS) {
                lines.append(column).append(": ").append(row.get(column)).append('\n');
            }
            lines.append("---\n");
        }
        String[] rawLines = lines.toString().split("\n");
        StringBuilder content = new StringBuilder("BT\n/F1 9 Tf\n30 810 Td\n12 TL\n");
        for (String line : rawLines) {
            content.append('(').append(pdfEscape(line)).append(") Tj\nT*\n");
        }
        content.append("ET");
        byte[] contentBytes = content.toString().getBytes(StandardCharsets.ISO_8859_1);
        List<String> objects = List.of(
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>",
                "<< /Length " + contentBytes.length + " >>\nstream\n" + new String(contentBytes, StandardCharsets.ISO_8859_1) + "\nendstream",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
        );
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write("%PDF-1.4\n".getBytes(StandardCharsets.ISO_8859_1));
            int[] offsets = new int[objects.size() + 1];
            for (int i = 0; i < objects.size(); i++) {
                offsets[i + 1] = out.size();
                out.write(((i + 1) + " 0 obj\n" + objects.get(i) + "\nendobj\n").getBytes(StandardCharsets.ISO_8859_1));
            }
            int xref = out.size();
            out.write(("xref\n0 " + (objects.size() + 1) + "\n0000000000 65535 f \n").getBytes(StandardCharsets.ISO_8859_1));
            for (int i = 1; i <= objects.size(); i++) {
                out.write(String.format("%010d 00000 n \n", offsets[i]).getBytes(StandardCharsets.ISO_8859_1));
            }
            out.write(("trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n"
                    + xref + "\n%%EOF").getBytes(StandardCharsets.ISO_8859_1));
            return out.toByteArray();
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "EXPORT_FAILED", "Unable to generate PDF export.");
        }
    }

    public byte[] exportXlsx(String title, List<Map<String, Object>> rows) {
        StringBuilder sheetRows = new StringBuilder();
        sheetRows.append("<row>");
        for (String column : COLUMNS) {
            sheetRows.append("<c t=\"inlineStr\"><is><t>").append(xml(column)).append("</t></is></c>");
        }
        sheetRows.append("</row>");
        for (Map<String, Object> row : rows) {
            sheetRows.append("<row>");
            for (String column : COLUMNS) {
                sheetRows.append("<c t=\"inlineStr\"><is><t>").append(xml(String.valueOf(row.get(column))))
                        .append("</t></is></c>");
            }
            sheetRows.append("</row>");
        }
        String sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                + sheetRows + "</sheetData></worksheet>";
        String workbook = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"" + xml(title.substring(0, Math.min(31, title.length()))) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
        String rels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";
        String workbookRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "</Relationships>";
        String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "</Types>";
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(out)) {
                put(zip, "[Content_Types].xml", contentTypes);
                put(zip, "_rels/.rels", rels);
                put(zip, "xl/workbook.xml", workbook);
                put(zip, "xl/_rels/workbook.xml.rels", workbookRels);
                put(zip, "xl/worksheets/sheet1.xml", sheet);
            }
            return out.toByteArray();
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "EXPORT_FAILED", "Unable to generate XLSX export.");
        }
    }

    private void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String pdfEscape(String value) {
        StringBuilder out = new StringBuilder();
        for (char c : String.valueOf(value).toCharArray()) {
            if (c == '(' || c == ')' || c == '\\') {
                out.append('\\');
            }
            out.append(c >= 32 && c <= 126 ? c : '?');
        }
        return out.toString();
    }

    private String xml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }
}
