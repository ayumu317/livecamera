package com.example.livecamera;

import android.content.Context;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

import static org.junit.Assert.*;

/** Opt-in probe of the signed-in gateway and the app's public metadata fallback. */
@RunWith(AndroidJUnit4.class)
public class AnitabiNetworkIntegrationTest {
    private static final String TAG = "AnitabiNetworkQA";
    private static final int SUBJECT_ID = 296659;

    @Test public void nijigasakiPointsReachTheClient() throws Exception {
        Assume.assumeTrue("Explicit live-service test only", "true".equals(
                InstrumentationRegistry.getArguments().getString("anitabiNetwork")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SitesApiSupport gateway = new SitesApiSupport(context);
        Request request = gateway.newRequestBuilder(gateway.newUrlBuilder(
                "api/app/metadata/anitabi/" + SUBJECT_ID + "/points")
                .addQueryParameter("have_image", "true").build()).build();
        OkHttpClient http = new OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build();
        try (Response response = http.newCall(request).execute()) {
            if (response.isSuccessful()) {
                Log.i(TAG, "gateway HTTP " + response.code());
            } else {
                String body = response.body() == null ? "" : response.body().string();
                String upstream = body.contains("Anitabi HTTP 403") ? " upstream=403" : "";
                Log.i(TAG, "gateway HTTP " + response.code() + upstream);
            }
        }

        AtomicReference<List<AnitabiApiClient.PointDetail>> points = new AtomicReference<>();
        AtomicReference<Exception> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        new AnitabiApiClient(context).getPointsDetail(SUBJECT_ID, true, new AnitabiApiClient.ApiCallback<List<AnitabiApiClient.PointDetail>>() {
            @Override public void onSuccess(List<AnitabiApiClient.PointDetail> result) {
                points.set(result);
                done.countDown();
            }

            @Override public void onFailure(Exception error) {
                failure.set(error);
                done.countDown();
            }
        });
        assertTrue("timed out waiting for point metadata", done.await(70, TimeUnit.SECONDS));
        assertNull(failure.get());
        assertNotNull(points.get());
        assertFalse(points.get().isEmpty());
        AnitabiApiClient.BangumiLiteResponse work = new AnitabiApiClient.BangumiLiteResponse();
        work.setId(String.valueOf(SUBJECT_ID));
        SceneReference bridge = null;
        for (AnitabiApiClient.PointDetail point : points.get()) {
            if (point != null && SceneReference.matchesLandmark(
                    "彩虹大桥", point.getName(), point.getCn())) {
                bridge = SceneReference.forPoint(point, work, true);
                if (bridge != null) break;
            }
        }
        Log.i(TAG, "client points=" + points.get().size() + ", rainbowBridgeFrame=" + (bridge != null));
        if (bridge != null) {
            try (Response response = http.newCall(new Request.Builder().url(bridge.imageUrl).build()).execute()) {
                assertTrue("frame HTTP " + response.code(), response.isSuccessful());
                assertTrue(response.header("Content-Type", "").startsWith("image/"));
                Log.i(TAG, "point frame HTTP " + response.code());
            }
        }
    }
}
