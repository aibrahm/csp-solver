package com.cspsolver.api.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Request for solving a cryptarithmetic puzzle: word1 + word2 = result.
 *
 * <p>Each letter stands for a distinct digit and leading letters cannot be zero.
 */
@Schema(description = "Request to solve a cryptarithmetic puzzle (word1 + word2 = result)")
public record CryptarithmeticRequest(
        @Schema(description = "First addend", example = "SEND", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "word1 is required")
        @Pattern(regexp = "[A-Za-z]{1,10}", message = "word1 must be 1-10 letters")
        String word1,

        @Schema(description = "Second addend", example = "MORE", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "word2 is required")
        @Pattern(regexp = "[A-Za-z]{1,10}", message = "word2 must be 1-10 letters")
        String word2,

        @Schema(description = "Sum", example = "MONEY", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "result is required")
        @Pattern(regexp = "[A-Za-z]{1,10}", message = "result must be 1-10 letters")
        String result,

        @Schema(description = "Timeout in milliseconds", example = "60000", defaultValue = "60000")
        Long timeoutMs
) {
    public CryptarithmeticRequest {
        if (timeoutMs == null) timeoutMs = 60000L;
    }
}
