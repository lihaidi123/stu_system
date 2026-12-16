package edu.stusystem.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record AiChatRequest(
        @NotNull UUID conversationId,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,80}") String clientRequestId,
        @NotBlank @Size(max = 2000) String message,
        @NotNull Boolean consentToExternalProcessing,
        Boolean generateChart) {
    public AiChatRequest(UUID conversationId, String clientRequestId, String message, Boolean consentToExternalProcessing) {
        this(conversationId, clientRequestId, message, consentToExternalProcessing, false);
    }
}
