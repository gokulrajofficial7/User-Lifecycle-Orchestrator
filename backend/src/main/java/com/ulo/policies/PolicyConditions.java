package com.ulo.policies;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = false)
public record PolicyConditions(
        @Valid List<PolicyCondition> all,
        @Valid List<PolicyCondition> any
) {
    @JsonIgnore
    public boolean isEmpty() {
        return (all == null || all.isEmpty()) && (any == null || any.isEmpty());
    }
}
