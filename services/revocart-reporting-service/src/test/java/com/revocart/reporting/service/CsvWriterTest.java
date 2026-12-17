package com.revocart.reporting.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CsvWriterTest {

    private String render(List<?> row) throws IOException {
        StringWriter out = new StringWriter();
        new CsvWriter(out).writeRow(row);
        return out.toString();
    }

    @Test
    void quotesCommasQuotesAndNewlines() throws IOException {
        assertEquals("a,\"b,c\",\"say \"\"hi\"\"\",\"x\ny\"\r\n", render(List.of("a", "b,c", "say \"hi\"", "x\ny")));
    }

    @Test
    void nullsAreEmptyAndNumbersUntouched() throws IOException {
        assertEquals(",-5.50,7\r\n", render(Arrays.asList(null, new BigDecimal("-5.50"), 7)));
    }

    @Test
    void formulaCellsAreNeutralised() throws IOException {
        assertEquals("'=SUM(A1),'@cmd,ok\r\n", render(List.of("=SUM(A1)", "@cmd", "ok")));
    }
}
