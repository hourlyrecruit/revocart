package com.revocart.identity.config;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class IdentityPropertiesValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void validOutboxConfigurationHasNoViolations() {
        IdentityProperties properties = new IdentityProperties();

        Set<ConstraintViolation<IdentityProperties>> violations = validator.validate(properties);

        assertThat(violations).isEmpty();
    }

    @Test
    void invalidNestedOutboxConfigurationHasViolations() {
        IdentityProperties properties = new IdentityProperties();
        properties.getOutbox().setClaimTimeoutMs(1000);
        properties.getOutbox().setBatchSize(50);

        Set<ConstraintViolation<IdentityProperties>> violations = validator.validate(properties);

        assertThat(violations).isNotEmpty();
        assertThat(violations).anyMatch(violation ->
                violation.getPropertyPath().toString().contains("outbox"));
    }
}
