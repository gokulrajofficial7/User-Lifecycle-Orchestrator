package com.ulo.provisioning;

public record ConnectorOutcome(
        boolean success,
        boolean transientFailure,
        String externalAccountId,
        String errorCode,
        String sanitizedError,
        boolean simulated,
        boolean verifiedRemoteAbsence
) {
    public ConnectorOutcome(
            boolean success,
            boolean transientFailure,
            String externalAccountId,
            String errorCode,
            String sanitizedError
    ) {
        this(success, transientFailure, externalAccountId, errorCode, sanitizedError, false, false);
    }

    public static ConnectorOutcome ok(String externalAccountId) {
        return new ConnectorOutcome(true, false, externalAccountId, null, null, false, false);
    }

    public static ConnectorOutcome revokedVerified(String externalAccountId, boolean simulated) {
        return new ConnectorOutcome(true, false, externalAccountId, null, null, simulated, true);
    }

    public static ConnectorOutcome simulatedOk(String externalAccountId) {
        return new ConnectorOutcome(true, false, externalAccountId, null, null, true, false);
    }

    public static ConnectorOutcome transientError(String errorCode, String sanitizedError) {
        return new ConnectorOutcome(false, true, null, errorCode, truncate(sanitizedError), false, false);
    }

    public static ConnectorOutcome permanentError(String errorCode, String sanitizedError) {
        return new ConnectorOutcome(false, false, null, errorCode, truncate(sanitizedError), false, false);
    }

    private static String truncate(String msg) {
        if (msg == null) return null;
        return msg.length() <= 500 ? msg : msg.substring(0, 500);
    }
}
