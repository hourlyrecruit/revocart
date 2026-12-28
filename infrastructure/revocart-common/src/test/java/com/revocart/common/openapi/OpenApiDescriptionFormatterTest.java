package com.revocart.common.openapi;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiDescriptionFormatterTest {

    @Test
    void formatsPlainTextSectionsAsMarkdownHeadings() {
        String description = """
                PURPOSE:
                Returns all permissions.

                WHAT THIS API DOES:
                Reads the permission catalogue.

                IMPORTANT BUSINESS RULES:
                - Does not filter by assignment.
                - Sorts by code.

                AUTHORIZATION:
                Requires IDENTITY_ROLE_PERM_READ.
                """;

        String result = OpenApiDescriptionFormatter.toMarkdown(description);

        assertThat(result).isEqualTo("""
                **PURPOSE:**

                Returns all permissions.

                **WHAT THIS API DOES:**

                Reads the permission catalogue.

                **IMPORTANT BUSINESS RULES:**

                - Does not filter by assignment.
                - Sorts by code.

                **AUTHORIZATION:**

                Requires IDENTITY_ROLE_PERM_READ.""");
    }

    @Test
    void formatsSingleLineDescriptionsWithInlineSectionLabels() {
        String result = OpenApiDescriptionFormatter.toMarkdown(
                "PURPOSE: Gets one supplier. WHAT: Loads the supplier by ID. WHEN: When viewing a supplier. AUTHORIZATION: Bearer token.");

        assertThat(result).isEqualTo("""
                **PURPOSE:**

                Gets one supplier.

                **WHAT:**

                Loads the supplier by ID.

                **WHEN:**

                When viewing a supplier.

                **AUTHORIZATION:**

                Bearer token.""");
    }

    @Test
    void preservesLineBreaksBetweenPlainTextLines() {
        String result = OpenApiDescriptionFormatter.toMarkdown("First line\nSecond line");

        assertThat(result).isEqualTo("First line  \nSecond line");
    }

    @Test
    void leavesExistingMarkdownAndSingleLineDescriptionsUnchanged() {
        String markdown = "## Purpose\n\n**Bold** text\n\n- one\n- two";

        assertThat(OpenApiDescriptionFormatter.toMarkdown(markdown)).isEqualTo(markdown);
        assertThat(OpenApiDescriptionFormatter.toMarkdown("Single line description."))
                .isEqualTo("Single line description.");
    }

    @Test
    void handlesNullAndBlankDescriptions() {
        assertThat(OpenApiDescriptionFormatter.toMarkdown(null)).isNull();
        assertThat(OpenApiDescriptionFormatter.toMarkdown("   ")).isEqualTo("   ");
    }
}
