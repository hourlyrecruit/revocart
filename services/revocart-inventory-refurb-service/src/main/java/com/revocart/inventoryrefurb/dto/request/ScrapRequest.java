package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;

public record ScrapRequest(@NotBlank(message = "A scrap reason is required") String reason) {
}
