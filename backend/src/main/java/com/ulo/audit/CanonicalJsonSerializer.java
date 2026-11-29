package com.ulo.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Produces deterministic canonical JSON with sorted keys and secret redaction.
 */
@Component
public class CanonicalJsonSerializer {

    public static final String REDACTED_VALUE = "[REDACTED]";

    private static final Set<String> SENSITIVE_KEY_FRAGMENTS = Set.of(
            "password",
            "secret",
            "token",
            "authorization",
            "apikey",
            "api_key",
            "privatekey",
            "private_key",
            "credential"
    );

    private final ObjectMapper canonicalMapper;

    public CanonicalJsonSerializer() {
        this.canonicalMapper = JsonMapper.builder()
                .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
                .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true)
                .configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false)
                .build();
    }

    public String serialize(Object payload) {
        if (payload == null) {
            return "{}";
        }
        try {
            Object normalized = normalizeAndRedact(toGenericStructure(payload));
            return canonicalMapper.writeValueAsString(normalized);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize canonical audit payload", e);
        }
    }

    @SuppressWarnings("unchecked")
    private Object toGenericStructure(Object payload) {
        if (payload instanceof Map<?, ?> || payload instanceof List<?>) {
            return payload;
        }
        return canonicalMapper.convertValue(payload, LinkedHashMap.class);
    }

    private Object normalizeAndRedact(Object value) {
        if (value instanceof Map<?, ?> map) {
            TreeMap<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if (isSensitiveKey(key)) {
                    sorted.put(key, REDACTED_VALUE);
                } else {
                    sorted.put(key, normalizeAndRedact(entry.getValue()));
                }
            }
            return sorted;
        }
        if (value instanceof List<?> list) {
            List<Object> normalizedList = new ArrayList<>(list.size());
            for (Object item : list) {
                normalizedList.add(normalizeAndRedact(item));
            }
            return normalizedList;
        }
        return value;
    }

    private boolean isSensitiveKey(String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        for (String fragment : SENSITIVE_KEY_FRAGMENTS) {
            if (lower.contains(fragment)) {
                return true;
            }
        }
        return false;
    }
}
