package com.example.livecamera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.net.Uri;
import android.view.View;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Offline visual verification for liquid-glass recognition animation overlay. */
@RunWith(AndroidJUnit4.class)
public class GlassScanPresentationTest {

    @Test
    public void glassScanOverlayActivatesAndCleansUpCleanly() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            android.os.SystemClock.sleep(600);
            scenario.onActivity(a -> {
                try {
                    Bitmap scene = Bitmap.createBitmap(1080, 720, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(scene);
                    Paint sky = new Paint();
                    sky.setShader(new LinearGradient(0, 0, 0, 500,
                            Color.rgb(92, 168, 245), Color.rgb(255, 206, 178), Shader.TileMode.CLAMP));
                    c.drawRect(0, 0, 1080, 500, sky);
                    Paint sea = new Paint();
                    sea.setShader(new LinearGradient(0, 500, 0, 720,
                            Color.rgb(34, 114, 176), Color.rgb(18, 64, 118), Shader.TileMode.CLAMP));
                    c.drawRect(0, 500, 1080, 720, sea);
                    Paint rail = new Paint();
                    rail.setColor(Color.rgb(42, 52, 74));
                    c.drawRect(0, 470, 1080, 505, rail);
                    Paint sun = new Paint(Paint.ANTI_ALIAS_FLAG);
                    sun.setColor(Color.rgb(255, 244, 202));
                    c.drawCircle(780, 220, 72, sun);

                    File file = new File(a.getCacheDir(), "glass-scan-fixture.png");
                    try (FileOutputStream out = new FileOutputStream(file)) {
                        scene.compress(Bitmap.CompressFormat.PNG, 100, out);
                    }
                    scene.recycle();
                    Uri uri = Uri.fromFile(file);
                    Field selected = MainActivity.class.getDeclaredField("selectedImageUri");
                    selected.setAccessible(true);
                    selected.set(a, uri);
                    Method render = MainActivity.class.getDeclaredMethod("renderSelectedImage", Uri.class);
                    render.setAccessible(true);
                    render.invoke(a, uri);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });

            AtomicBoolean loaded = new AtomicBoolean();
            for (int i = 0; i < 60 && !loaded.get(); i++) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(a -> loaded.set(a.findViewById(R.id.ivPreviewIllustration).getVisibility() == View.GONE));
                if (!loaded.get()) android.os.SystemClock.sleep(80);
            }
            assertTrue("Scene fixture must load", loaded.get());

            scenario.onActivity(a -> {
                try {
                    Method setLoading = MainActivity.class.getDeclaredMethod("updateLoadingState", boolean.class);
                    setLoading.setAccessible(true);
                    setLoading.invoke(a, true);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });

            android.os.SystemClock.sleep(850);
            scenario.onActivity(a -> {
                assertEquals(View.VISIBLE, a.findViewById(R.id.viewGlassScanOverlay).getVisibility());
                assertEquals(View.VISIBLE, a.findViewById(R.id.layoutGlassScanStatus).getVisibility());
            });

            Bitmap shot = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            File out = new File(InstrumentationRegistry.getInstrumentation().getTargetContext()
                    .getExternalFilesDir(null), "glass-scanning.png");
            try (FileOutputStream stream = new FileOutputStream(out)) {
                shot.compress(Bitmap.CompressFormat.PNG, 100, stream);
            }
            shot.recycle();

            scenario.onActivity(a -> {
                try {
                    Method setLoading = MainActivity.class.getDeclaredMethod("updateLoadingState", boolean.class);
                    setLoading.setAccessible(true);
                    setLoading.invoke(a, false);
                    assertEquals(View.GONE, a.findViewById(R.id.viewGlassScanOverlay).getVisibility());
                    assertEquals(View.GONE, a.findViewById(R.id.layoutGlassScanStatus).getVisibility());
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            });
        }
    }
}
