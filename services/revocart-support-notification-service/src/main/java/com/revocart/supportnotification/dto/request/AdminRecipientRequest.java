package com.revocart.supportnotification.dto.request;

public record AdminRecipientRequest(String eventCategory, String email, String mobile) {
}
