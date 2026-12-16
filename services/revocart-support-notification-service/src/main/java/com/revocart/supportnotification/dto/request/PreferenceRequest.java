package com.revocart.supportnotification.dto.request;

public record PreferenceRequest(String eventCategory, String channel, Boolean enabled) {
}
