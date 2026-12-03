package dev.springbox.auth.auth.dto;

import dev.springbox.auth.user.Role;

public record RegisterResponse(
        String email,
        Role role,
        boolean confirmationRequired,
        String message
) {
}
