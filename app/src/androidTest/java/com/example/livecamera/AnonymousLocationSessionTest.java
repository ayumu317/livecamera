package com.example.livecamera;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import okhttp3.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AnonymousLocationSessionTest {
    @Test public void returnedSessionIsReusedOnlyForItsOriginalBackend() {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs=c.getSharedPreferences("location_anonymous_session",Context.MODE_PRIVATE);
        String oldValue=prefs.getString("token",null),oldOrigin=prefs.getString("origin",null);
        try {
            SitesApiSupport support=new SitesApiSupport(c);
            HttpUrl url=support.newUrlBuilder("api/app/trial/status").build();
            Request request=new Request.Builder().url(url).build();
            support.captureAnonymousSession(new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").header("X-Anonymous-Token","test-only-anonymous-session").build());
            assertEquals("test-only-anonymous-session",support.newRequestBuilder(url).build().header("X-Anonymous-Token"));
            assertNull(support.newRequestBuilder(HttpUrl.get("https://third-party.example/path")).build().header("X-Anonymous-Token"));
            prefs.edit().putString("origin","https://different-backend.example:443").commit();
            assertNull(support.newRequestBuilder(url).build().header("X-Anonymous-Token"));
        } finally {
            prefs.edit().putString("token",oldValue).putString("origin",oldOrigin).commit();
        }
    }
}
