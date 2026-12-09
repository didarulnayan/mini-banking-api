package com.minibank.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of admin actions. A reason is mandatory: it goes into the audit log. */
public record ReasonRequest(
        @Schema(example = "Suspicious activity reported by the customer")
        @NotBlank(message = "A reason is required")
        @Size(max = 200, message = "Reason must be at most 200 characters")
        String reason) {
}
