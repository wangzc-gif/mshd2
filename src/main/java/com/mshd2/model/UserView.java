package com.mshd2.model;

import java.time.LocalDateTime;

public record UserView(
        Long id,
        String username,
        String displayName,
        String role,
        boolean enabled,
        String apiKey,
        LocalDateTime createdAt
) {
}
