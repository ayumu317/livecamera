package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class Stage3WorkflowAndCameraTest {

    @Test
    public void manifestRegistersMultiImageShareTarget() {
        Context context = ApplicationProvider.getApplicationContext();
        PackageManager pm = context.getPackageManager();

        Intent multiShare = new Intent(Intent.ACTION_SEND_MULTIPLE);
        multiShare.setType("image/jpeg");
        multiShare.setPackage(context.getPackageName());

        List<ResolveInfo> targets = pm.queryIntentActivities(multiShare, 0);
        assertNotNull(targets);
        assertFalse("Expected ACTION_SEND_MULTIPLE image/* target in manifest", targets.isEmpty());

        boolean resolvesToMain = false;
        for (ResolveInfo info : targets) {
            if (info.activityInfo != null
                    && MainActivity.class.getName().equals(info.activityInfo.name)) {
                resolvesToMain = true;
                break;
            }
        }
        assertTrue("Expected ACTION_SEND_MULTIPLE to resolve to MainActivity", resolvesToMain);
    }

    @Test
    public void imageCropSheetOpensAndRunsAutoDeletterboxWithoutCrashing() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        File testFile = new File(
                MainMediaBitmapHelper.getPrivateCaptureDirectory(context),
                "stage3_letterbox_fixture.jpg"
        );
        Bitmap bmp = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bmp);
            canvas.drawColor(Color.BLACK);
            Paint paint = new Paint();
            paint.setColor(Color.rgb(96, 178, 245));
            canvas.drawRect(0f, 64f, 480f, 200f, paint);
            paint.setColor(Color.rgb(248, 196, 128));
            canvas.drawRect(0f, 200f, 480f, 296f, paint);

            DeletterboxCropHelper.CropRect detected = DeletterboxCropHelper.detectContentBounds(bmp);
            assertNotNull(detected);
            assertTrue("Expected letterbox black bars to be detected", detected.hasTrim);

            try (FileOutputStream fos = new FileOutputStream(testFile)) {
                bmp.compress(Bitmap.CompressFormat.JPEG, 94, fos);
            }
        } finally {
            bmp.recycle();
        }

        Uri fixtureUri = FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                testFile
        );

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            SystemClock.sleep(500L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity ->
                    ImageCropBottomSheet.show(activity, fixtureUri, croppedUri -> {})
            );
            SystemClock.sleep(750L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                assertFalse("MainActivity must stay alive while crop sheet is shown", activity.isFinishing());
                assertFalse("MainActivity must not be destroyed while crop sheet is shown", activity.isDestroyed());
            });
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(350L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                assertFalse("MainActivity must stay alive after crop sheet dismissal", activity.isFinishing());
                assertFalse("MainActivity must not be destroyed after crop sheet dismissal", activity.isDestroyed());
            });
        } finally {
            MainMediaBitmapHelper.deleteFileQuietly(testFile);
        }
    }

    @Test
    public void ghostOverlayCameraDisplaysHorizonLevelAndCompassBadge() {
        Context context = ApplicationProvider.getApplicationContext();
        Intent intent = new Intent(context, GhostOverlayCameraActivity.class);
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_TITLE, "镰仓高校前站");
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_SUBTITLE, "灌篮高手 · 实景水平仪测试");

        try (ActivityScenario<GhostOverlayCameraActivity> scenario = ActivityScenario.launch(intent)) {
            SystemClock.sleep(600L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                View horizonLevel = activity.findViewById(R.id.viewGhostHorizonLevel);
                TextView compassBadge = activity.findViewById(R.id.tvGhostCompassBadge);
                assertNotNull("Expected R.id.viewGhostHorizonLevel in GhostOverlayCameraActivity", horizonLevel);
                assertNotNull("Expected R.id.tvGhostCompassBadge in GhostOverlayCameraActivity", compassBadge);
                assertEquals(View.VISIBLE, horizonLevel.getVisibility());
                assertEquals(View.VISIBLE, compassBadge.getVisibility());
                assertTrue(
                        "Expected non-empty compass/shutter badge text",
                        compassBadge.getText() != null && !compassBadge.getText().toString().trim().isEmpty()
                );
            });
        }
    }
}
