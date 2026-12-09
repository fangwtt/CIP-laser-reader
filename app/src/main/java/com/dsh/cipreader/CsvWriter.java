package com.dsh.cipreader;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class CsvWriter {

    private CsvWriter() {
    }

    public static void writeRows(OutputStream os, List<String[]> rows) throws IOException {
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(os, StandardCharsets.UTF_8));
        writer.write('\uFEFF'); // Excel-friendly UTF-8 BOM
        for (String[] row : rows) {
            for (int i = 0; i < row.length; i++) {
                if (i > 0) writer.write(',');
                writer.write(escape(row[i]));
            }
            writer.write("\r\n");
        }
        writer.flush();
    }

    private static String escape(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")
                || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
