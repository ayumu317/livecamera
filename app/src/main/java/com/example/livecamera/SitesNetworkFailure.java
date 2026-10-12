package com.example.livecamera;

/** Identify a failed proxy hop without exposing transport internals to the UI. */
final class SitesNetworkFailure {
    private SitesNetworkFailure() { }

    static boolean isProxyConnectionFailure(Throwable error) {
        for (int depth = 0; error != null && depth < 8; depth++, error = error.getCause()) {
            String detail = error.getMessage();
            if (detail != null && detail.contains("ERR_PROXY_CONNECTION_FAILED")) return true;
        }
        return false;
    }
}
