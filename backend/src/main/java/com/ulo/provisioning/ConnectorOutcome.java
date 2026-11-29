package com.ulo.provisioning;

public record ConnectorOutcome(
        boolean success,
        boolean transientFailure,
        String externalAccountId,
        String errorCode,
        String sanitizedError
) {
    public static ConnectorOutcome ok(String externalAccountId) {
        return new ConnectorOutcome(true, false, externalAccountId, null, null);
    }

    public static ConnectorOutcome transientError(String errorCode, String sanitizedError) {
        return new ConnectorOutcome(false, true, null, errorCode, truncate(sanitizedError));
    }

    public static ConnectorOutcome permanentError(String errorCode, String sanitizedError) {
        return new ConnectorOutcome(false, false, null, errorCode, truncate(sanitizedError));
    }

    private static String truncate(String msg) {
        if (msg == null) return null;
        return msg.length() <= 500 ? msg : msg.substring(0, 500);
    }
}
