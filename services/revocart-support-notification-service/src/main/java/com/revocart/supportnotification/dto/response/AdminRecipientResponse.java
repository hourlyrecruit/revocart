package com.revocart.supportnotification.dto.response;

import java.util.UUID;

public record AdminRecipientResponse(UUID id, UUID adminId, String eventCategory, String email,
                                     String mobile, boolean active) {
}
