package com.revocart.common.openapi;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Formats plain-text OpenAPI descriptions as readable Markdown for Swagger UI.
 */
public final class OpenApiDescriptionFormatter {

    private static final Pattern SECTION_HEADING = Pattern.compile("^[A-Z][A-Z0-9 /&()'.,-]{1,}:$");
    private static final Pattern ORDERED_LIST_ITEM = Pattern.compile("^\\d+\\.\\s.*");
    private static final Pattern SECTION_BEFORE = Pattern.compile("(?<![A-Z])\\s+(?=[A-Z][A-Z ]{2,}:)");
    private static final Pattern SECTION_AFTER = Pattern.compile("([A-Z][A-Z ]{2,}):\\s+");
    private static final Pattern INLINE_SECTION_LABEL = Pattern.compile("(?<![A-Za-z])[A-Z][A-Z ]{2,}:\\s*");

    private OpenApiDescriptionFormatter() {
    }

    public static String toMarkdown(String description) {
        if (description == null || description.isBlank()) {
            return description;
        }

        String normalized = description.replace("\r\n", "\n").replace('\r', '\n').strip();
        if (!normalized.contains("\n") && !INLINE_SECTION_LABEL.matcher(normalized).find()) {
            return normalized;
        }

        normalized = SECTION_BEFORE.matcher(normalized).replaceAll("\n\n");
        normalized = SECTION_AFTER.matcher(normalized).replaceAll("$1:\n");

        String[] lines = normalized.split("\n", -1);
        List<String> formatted = new ArrayList<>(lines.length + 8);
        for (int i = 0; i < lines.length; i++) {
            String line = stripTrailingWhitespace(lines[i]);
            String trimmed = line.trim();

            if (isSectionHeading(trimmed)) {
                formatted.add("**" + trimmed + "**");
                if (i + 1 < lines.length && !lines[i + 1].isBlank()) {
                    formatted.add("");
                }
                continue;
            }

            if (needsHardBreak(lines, i)) {
                line = line + "  ";
            }
            formatted.add(line);
        }
        return String.join("\n", formatted).strip();
    }

    private static boolean isSectionHeading(String line) {
        return SECTION_HEADING.matcher(line).matches() && !isMarkdownBlockStart(line);
    }

    private static boolean needsHardBreak(String[] lines, int index) {
        if (index + 1 >= lines.length) {
            return false;
        }
        String current = lines[index].trim();
        String next = lines[index + 1].trim();
        if (current.isEmpty() || next.isEmpty()) {
            return false;
        }
        return !isMarkdownBlockStart(current) && !isMarkdownBlockStart(next);
    }

    private static boolean isMarkdownBlockStart(String line) {
        return line.startsWith("#")
                || line.startsWith("**")
                || line.startsWith("- ")
                || line.startsWith("* ")
                || line.startsWith("+ ")
                || line.startsWith(">")
                || line.startsWith("|")
                || line.startsWith("```")
                || ORDERED_LIST_ITEM.matcher(line).matches();
    }

    private static String stripTrailingWhitespace(String value) {
        int end = value.length();
        while (end > 0 && Character.isWhitespace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }
}
