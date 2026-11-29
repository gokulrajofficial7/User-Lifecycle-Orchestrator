package com.ulo.policies;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum PolicyField {
    DEPARTMENT("department"),
    ROLE("role"),
    EMPLOYMENT_TYPE("employmentType"),
    LOCATION("location");

    private final String jsonName;

    PolicyField(String jsonName) {
        this.jsonName = jsonName;
    }

    @JsonValue
    public String getJsonName() {
        return jsonName;
    }

    @JsonCreator
    public static PolicyField fromJson(String value) {
        if (value == null) {
            return null;
        }
        for (PolicyField field : values()) {
            if (field.jsonName.equals(value)) {
                return field;
            }
        }
        throw new IllegalArgumentException("Unsupported policy condition field: " + value);
    }
}
