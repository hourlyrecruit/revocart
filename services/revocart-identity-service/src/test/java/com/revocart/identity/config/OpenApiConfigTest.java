package com.revocart.identity.config;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiConfigTest {

    @Test
    void customizerFormatsOperationDescriptionAndPreservesParameterAndResponseDescriptions() {
        Operation operation = new Operation()
                .description("""
                        PURPOSE:
                        Reads one role.

                        AUTHORIZATION:
                        Requires IDENTITY_ROLE_PERM_READ.
                        """)
                .addParametersItem(new Parameter()
                        .name("roleCode")
                        .description("Public role code."))
                .responses(new ApiResponses()
                        .addApiResponse("400", new ApiResponse().description("VALIDATION_FAILED.")));

        Operation result = new OpenApiConfig().operationDescriptionCustomizer().customize(operation, null);

        assertThat(result.getDescription())
                .contains("**PURPOSE:**\n\nReads one role.")
                .contains("**AUTHORIZATION:**\n\nRequires IDENTITY_ROLE_PERM_READ.");
        assertThat(result.getParameters().get(0).getDescription()).isEqualTo("Public role code.");
        assertThat(result.getResponses().get("400").getDescription()).isEqualTo("VALIDATION_FAILED.");
    }
}
