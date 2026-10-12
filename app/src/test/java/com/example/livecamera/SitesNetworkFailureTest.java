package com.example.livecamera;

import java.io.IOException;
import java.util.concurrent.ExecutionException;
import org.junit.Test;
import static org.junit.Assert.*;

public class SitesNetworkFailureTest {
    @Test public void detectsNestedCronetProxyFailureButNotServerRejection() {
        Throwable proxy = new IOException("transport", new ExecutionException(
                new IOException("net::ERR_PROXY_CONNECTION_FAILED, InternalErrorCode=-130")));
        assertTrue(SitesNetworkFailure.isProxyConnectionFailure(proxy));
        assertFalse(SitesNetworkFailure.isProxyConnectionFailure(new IOException("HTTP 401")));
    }
}
