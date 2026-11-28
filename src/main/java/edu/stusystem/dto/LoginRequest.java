package edu.stusystem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(max = 128) String identifier,
        @NotBlank @Size(max = 256) String password,
        @Size(max = 64) String challengeId,
        @Size(max = 5) String captchaAnswer) {
}
