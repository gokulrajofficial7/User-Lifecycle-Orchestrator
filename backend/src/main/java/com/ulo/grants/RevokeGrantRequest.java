package com.ulo.grants;

import jakarta.validation.constraints.Size;

public record RevokeGrantRequest(
        @Size(max = 500, message = "Revocation reason must be at most 500 characters.")
        String reason
) {
}
