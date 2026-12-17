package com.revocart.reporting.service;

import java.io.IOException;
import java.io.Writer;
import java.time.temporal.TemporalAccessor;
import java.util.List;

/** RFC 4180 CSV writer, plus neutralisation of spreadsheet formula injection. */
public final class CsvWriter {

    private final Writer out;

    public CsvWriter(Writer out) {
        this.out = out;
    }

    public void writeRow(List<?> cells) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escape(cells.get(i)));
        }
        sb.append("\r\n");
        out.write(sb.toString());
    }

    static String escape(Object cell) {
        if (cell == null) {
            return "";
        }
        String s = cell instanceof TemporalAccessor ? cell.toString() : cell.toString();
        // A cell starting with = + - @ would run as a formula in Excel; prefix a quote (OWASP guidance).
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0 && !(cell instanceof Number)) {
            s = "'" + s;
        }
        boolean needsQuotes = s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0;
        if (needsQuotes) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }
}
