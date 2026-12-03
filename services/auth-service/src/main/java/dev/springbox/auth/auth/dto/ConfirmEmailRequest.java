package dev.springbox.auth.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record ConfirmEmailRequest(
        @NotBlank @Email String email,
        @NotBlank String code
) {
}
