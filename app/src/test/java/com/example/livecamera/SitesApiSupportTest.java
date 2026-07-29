package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.IOException;

import okhttp3.HttpUrl;

public class SitesApiSupportTest {

    @Test
    public void unwrapsSuccessfulEnvelope() throws Exception {
        assertEquals(
                "{\"value\":42}",
                SitesApiSupport.unwrapData(
                        "{\"success\":true,\"data\":{\"value\":42},\"message\":\"ok\"}"
                )
        );
    }

    @Test
    public void acceptsRawCompatibilityPayload() throws Exception {
        assertEquals(
                "{\"value\":42}",
                SitesApiSupport.unwrapData("{\"value\":42}")
        );
    }

    @Test
    public void rejectsFailedEnvelopeWithoutLeakingBody() {
        try {
            SitesApiSupport.unwrapData(
                    "{\"success\":false,\"message\":\"额度已用完\","
                            + "\"debug\":\"sensitive-upstream-body\"}"
            );
            fail("Expected IOException");
        } catch (IOException exception) {
            assertEquals("额度已用完", exception.getMessage());
        }
    }

    @Test
    public void buildsSitesPathAndAnonymousIdentity() {
        SitesApiSupport support = new SitesApiSupport(
                "https://sites.example.com/",
                null,
                null
        );

        HttpUrl url = support.addIdentity(
                        support.newUrlBuilder("api/app/location/search")
                )
                .addQueryParameter("keyword", "东京")
                .build();

        assertEquals("/api/app/location/search", url.encodedPath());
        assertEquals("android-local", url.queryParameter("app_user_id"));
        assertEquals("", url.queryParameter("device_id"));
        assertTrue(url.isHttps());
    }
}
