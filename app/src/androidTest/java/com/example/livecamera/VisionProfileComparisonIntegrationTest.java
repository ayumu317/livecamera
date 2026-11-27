package com.example.livecamera;

import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Base64;

import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

/** Opt-in comparison of the same public image bytes through the app's signed-in gateway client. */
@RunWith(AndroidJUnit4.class)
public class VisionProfileComparisonIntegrationTest {
    @Test public void modelPickerShowsBothNewProfilesAndTheCurrentDefault() {
        Assume.assumeTrue("Explicit live-service test only", "true".equals(
                InstrumentationRegistry.getArguments().getString("visionProfileNetwork")));
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(activity -> activity.findViewById(R.id.rowVisionModel).performClick());
            long deadline = SystemClock.uptimeMillis() + 20_000;
            while (SystemClock.uptimeMillis() < deadline) {
                try {
                    onView(withText("豆包 Seed 2.0 Pro")).check(matches(isDisplayed()));
                    onView(withText("DeepSeek V4.1 Flash")).check(matches(isDisplayed()));
                    onView(withText("当前默认：豆包 Seed 2.1 Lite")).check(matches(isDisplayed()));
                    return;
                } catch (NoMatchingViewException waitingForCatalog) {
                    SystemClock.sleep(400);
                }
            }
            fail("Model picker did not display the live catalog");
        }
    }

    @Test public void compareEnabledModelsWithIdenticalPhotosAndThinking() throws Exception {
        Assume.assumeTrue("Explicit live-service test only", "true".equals(
                InstrumentationRegistry.getArguments().getString("visionProfileNetwork")));
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Sign in before running the comparison", new TourAuthSession(app).isLoggedIn());
        VisionSettings settings = new VisionSettings(app);
        String oldProfile = settings.profile();
        String oldLabel = settings.modelLabel();
        String oldThinking = settings.thinking();
        String[][] profiles = {
                {"seed-2.1-lite", "doubao-seed-2-1-lite-260915"},
                {"seed-2.0-pro", "doubao-seed-2-0-pro-260215"},
                {"deepseek-v4.1-flash", "deepseek-v4-1-flash-261017"},
        };
        try {
            settings.setThinking(VisionSettings.DISABLED);
            for (String file : new String[]{"big-sight.jpg", "kamakura.jpg"}) {
                byte[] bytes = Files.readAllBytes(new File(app.getCacheDir(), "vision-profile-qa/" + file).toPath());
                String image = Base64.encodeToString(bytes, Base64.NO_WRAP);
                for (String[] profile : profiles) {
                    settings.setProfile(profile[0], profile[0]);
                    long started = SystemClock.elapsedRealtime();
                    DoubaoVisionClient.RecognitionResponse response = identify(app, image);
                    assertEquals("Gateway must use the selected model", profile[1], response.modelName);
                    JSONObject result = new JSONObject(response.businessJson);
                    assertFalse("Use a public fixture with no personal correction",
                            result.has("personal_correction_work"));
                    Bundle status = new Bundle();
                    status.putString("stream", "\n" + new JSONObject()
                            .put("photo", file)
                            .put("model", response.modelName)
                            .put("elapsedMs", SystemClock.elapsedRealtime() - started)
                            .put("place", result.optString("location_name"))
                            .put("candidates", result.getJSONArray("anime_names")) + "\n");
                    InstrumentationRegistry.getInstrumentation().sendStatus(2, status);
                }
            }
        } finally {
            settings.setProfile(oldProfile, oldLabel);
            settings.setThinking(oldThinking);
        }
    }

    private static DoubaoVisionClient.RecognitionResponse identify(Context app, String image) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<DoubaoVisionClient.RecognitionResponse> result = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        new DoubaoVisionClient(app).identifyLocation(image, null, "auto", new DoubaoVisionClient.Callback() {
            @Override public void onSuccess(DoubaoVisionClient.RecognitionResponse response) {
                result.set(response);
                done.countDown();
            }

            @Override public void onSuccess(String responseBody) {
                done.countDown();
            }

            @Override public void onFailure(Exception failure) {
                error.set(failure);
                done.countDown();
            }
        });
        assertTrue("Identify request timed out", done.await(75, TimeUnit.SECONDS));
        if (error.get() != null) throw error.get();
        assertNotNull("Expected a response with the effective model", result.get());
        return result.get();
    }
}
