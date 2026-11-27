package com.example.livecamera;

import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;

import static org.junit.Assert.*;

/** Opt-in signed-in round trip. Select the known test photo when the picker opens. */
@RunWith(AndroidJUnit4.class)
public class PhotoCorrectionIntegrationTest {
    private static final String TAG = "PhotoCorrectionQA";
    private static final String WORK = "虹咲学园学园偶像同好会";

    @Test public void manualCorrectionIsRecalledForTheSelectedPhoto() {
        Assume.assumeTrue("Explicit live-service test only", "true".equals(
                InstrumentationRegistry.getArguments().getString("photoCorrectionNetwork")));
        assertTrue("The device must be signed in", new TourAuthSession(
                InstrumentationRegistry.getInstrumentation().getTargetContext()).isLoggedIn());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                activity.findViewById(R.id.btnModeAuto).performClick();
                activity.findViewById(R.id.btn_gallery).performClick();
            });
            milestone("Waiting for the Big Sight image in the picker");
            await(scenario, 180_000, "Pick the Big Sight photo",
                    activity -> activity.findViewById(R.id.btn_identify).isEnabled());
            scenario.onActivity(activity -> activity.findViewById(R.id.btn_identify).performClick());
            await(scenario, 85_000, "First recognition should return a fingerprint",
                    activity -> field(activity, "currentImageFingerprint") != null
                            && activity.findViewById(R.id.btn_identify).isEnabled());
            scenario.onActivity(activity -> {
                String location = ((TextView) activity.findViewById(R.id.tvLocationName)).getText().toString();
                String expectedId = InstrumentationRegistry.getArguments().getString("photoPickerId", "");
                Uri selected = (Uri) field(activity, "selectedImageUri");
                boolean sameSelection = !expectedId.isEmpty() && selected != null
                        && expectedId.equals(selected.getLastPathSegment());
                assertTrue("Expected the selected Big Sight photo, model returned place: " + location,
                        sameSelection || SceneReference.matchesLandmark("东京国际展示场", location));
                LinearLayout candidates = activity.findViewById(R.id.layoutAnimeCandidateList);
                milestone("First identify: model=" + field(activity, "lastDoubaoModelId")
                        + ", workCards=" + Math.max(0, candidates.getChildCount() - 1)
                        + ", location=" + location + ", samePickerItem=" + sameSelection);
                ((EditText) activity.findViewById(R.id.etManualAnimeName)).setText(WORK);
                activity.findViewById(R.id.btnSearchManualAnime).performClick();
            });
            await(scenario, 85_000, "Correction should be acknowledged and rematch should finish",
                    activity -> String.valueOf(field(activity, "lastCorrectionSyncStatus")).startsWith("已记录")
                            && activity.findViewById(R.id.btn_identify).isEnabled());
            milestone("Correction acknowledged; repeating identification");
            scenario.onActivity(activity -> activity.findViewById(R.id.btn_identify).performClick());
            await(scenario, 85_000, "Recall should render the corrected work as the first candidate", activity -> {
                LinearLayout candidates = activity.findViewById(R.id.layoutAnimeCandidateList);
                return candidates.getChildCount() >= 2
                        && hasText(candidates.getChildAt(1), WORK)
                        && hasText(candidates.getChildAt(1), "来自你对这张照片的纠正");
            });
            milestone("Second identify: first work candidate came from the same-photo correction");
        }
    }

    private static void milestone(String message) {
        Log.i(TAG, message);
        Bundle output = new Bundle();
        output.putString("stream", "\n" + message + "\n");
        InstrumentationRegistry.getInstrumentation().sendStatus(2, output);
    }

    private static Object field(MainActivity activity, String name) {
        try {
            Field field = MainActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(activity);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private static boolean hasText(View view, String expected) {
        if (view instanceof TextView && expected.contentEquals(((TextView) view).getText())) return true;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasText(group.getChildAt(i), expected)) return true;
            }
        }
        return false;
    }

    private static void await(ActivityScenario<MainActivity> scenario, long timeoutMs,
                              String message, Predicate<MainActivity> predicate) {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        AtomicBoolean ready = new AtomicBoolean();
        while (SystemClock.uptimeMillis() < deadline) {
            scenario.onActivity(activity -> ready.set(predicate.test(activity)));
            if (ready.get()) return;
            SystemClock.sleep(400);
        }
        fail(message);
    }
}
