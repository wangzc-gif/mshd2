package com.mshd2.model;

public record SessionUser(
        Long id,
        String username,
        String displayName,
        String role,
        String apiKey
) {
}
