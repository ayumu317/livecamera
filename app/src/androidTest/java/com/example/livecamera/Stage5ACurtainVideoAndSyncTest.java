package com.example.livecamera;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(AndroidJUnit4.class)
public class Stage5ACurtainVideoAndSyncTest {

    @Test
    public void curtainMp4ExportProducesPlayableH264VideoFile() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Bitmap anime = createTestSceneBitmap(640, 480, false);
        Bitmap real = createTestSceneBitmap(640, 480, true);
        File mp4File = null;
        try {
            SceneCompositionAnalyzer.SyncAnalysis sync =
                    SceneCompositionAnalyzer.analyzeBitmaps(anime, real, 1.0f, 0f, 0f);
            int[] palette = SceneCompositionAnalyzer.extractCinemaPalette(anime, real);
            assertTrue("Expected high sync score for matching scenes, got " + sync.scorePercent,
                    sync.scorePercent >= 75);
            assertEquals(5, palette.length);

            SceneCurtainVideoExporter.VideoExportRequest request =
                    new SceneCurtainVideoExporter.VideoExportRequest(
                            anime,
                            real,
                            1.05f,
                            0.02f,
                            -0.01f,
                            "虹咲学园学园偶像同好会",
                            "东京台场彩虹大桥 · 第 09 话",
                            "Anitabi",
                            sync.scorePercent,
                            sync.gradeLabel,
                            palette,
                            System.currentTimeMillis()
                    );

            AtomicInteger lastPct = new AtomicInteger(0);
            mp4File = SceneCurtainVideoExporter.exportCurtainMp4(
                    context,
                    request,
                    36,
                    (pct, label) -> lastPct.set(pct)
            );
            assertTrue("MP4 file should exist", mp4File.exists());
            assertTrue("MP4 file should be non-trivial size, got " + mp4File.length(),
                    mp4File.length() > 10_000L);
            assertEquals(100, lastPct.get());

            MediaMetadataRetriever retriever = new MediaMetadataRetriever();
            try {
                retriever.setDataSource(mp4File.getAbsolutePath());
                String durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                String widthStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
                String heightStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                assertNotNull(durationStr);
                assertNotNull(widthStr);
                assertNotNull(heightStr);
                assertTrue("Duration should be > 800ms, got " + durationStr,
                        Long.parseLong(durationStr) >= 800L);
                assertTrue("Video width should be >= 720, got " + widthStr,
                        Integer.parseInt(widthStr) >= 720);
                assertTrue("Video height should be >= 720, got " + heightStr,
                        Integer.parseInt(heightStr) >= 720);
                Bitmap extractedFrame = retriever.getFrameAtTime(500_000L);
                assertNotNull("Should decode a valid frame from exported MP4", extractedFrame);
                extractedFrame.recycle();
            } finally {
                retriever.release();
            }
        } finally {
            anime.recycle();
            real.recycle();
            if (mp4File != null && mp4File.exists()) {
                mp4File.delete();
            }
        }
    }

    @Test
    public void compareSouvenirAndPostcardRenderSyncBadgeAndCinemaPaletteCleanly() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Bitmap anime = createTestSceneBitmap(640, 360, false);
        Bitmap real = createTestSceneBitmap(640, 360, true);
        Bitmap souvenir = null;
        Bitmap postcardWithPalette = null;
        Bitmap postcardWithoutPalette = null;
        try {
            int[] palette = SceneCompositionAnalyzer.extractCinemaPalette(anime, real);
            SceneCompareExportHelper.ExportRequest req = new SceneCompareExportHelper.ExportRequest(
                    anime,
                    real,
                    SceneCompareExportHelper.LAYOUT_CURTAIN,
                    SceneCompareView.MODE_CURTAIN,
                    0.5f,
                    0.5f,
                    1.0f,
                    0f,
                    0f,
                    "孤独摇滚！",
                    "下北泽 SHELTER 入口",
                    "Anitabi",
                    System.currentTimeMillis(),
                    91,
                    "S级复刻",
                    palette
            );
            souvenir = SceneCompareExportHelper.renderSouvenirBitmap(context, req);
            assertEquals(1440, souvenir.getWidth());
            assertTrue(souvenir.getHeight() > 900);

            PilgrimRecord record = new PilgrimRecord();
            record.id = 42L;
            record.animeName = "虹咲学园学园偶像同好会";
            record.locationName = "东京台场彩虹大桥";
            record.description = "晴空下的台场海滨公园与彩虹大桥同框纪念。";
            record.timestamp = System.currentTimeMillis();

            PilgrimPostcardGenerator.PostcardOptions withPalette =
                    PilgrimPostcardGenerator.PostcardOptions.defaults(context).withShowColorPalette(true);
            PilgrimPostcardGenerator.PostcardOptions withoutPalette =
                    withPalette.withShowColorPalette(false);

            postcardWithPalette = PilgrimPostcardGenerator.renderPostcardPreviewBitmap(
                    context, record, withPalette, real);
            postcardWithoutPalette = PilgrimPostcardGenerator.renderPostcardPreviewBitmap(
                    context, record, withoutPalette, real);

            assertEquals(PilgrimPostcardGenerator.PREVIEW_WIDTH, postcardWithPalette.getWidth());
            assertEquals(PilgrimPostcardGenerator.PREVIEW_HEIGHT, postcardWithPalette.getHeight());
            assertTrue("Toggling cinema palette should visually change the rendered postcard photo frame",
                    !postcardWithPalette.sameAs(postcardWithoutPalette));
        } finally {
            anime.recycle();
            real.recycle();
            if (souvenir != null) souvenir.recycle();
            if (postcardWithPalette != null) postcardWithPalette.recycle();
            if (postcardWithoutPalette != null) postcardWithoutPalette.recycle();
        }
    }

    @Test
    public void compareDialogDisplaysLiveSyncBadgeFiveSwatchesAndMp4ExportSheet() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File refFile = File.createTempFile("stage5a_ref_", ".png", context.getCacheDir());
        File realFile = File.createTempFile("stage5a_real_", ".png", context.getCacheDir());
        Bitmap refBmp = createTestSceneBitmap(640, 480, false);
        Bitmap realBmp = createTestSceneBitmap(640, 480, true);
        try {
            try (FileOutputStream out = new FileOutputStream(refFile)) {
                assertTrue(refBmp.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
            try (FileOutputStream out = new FileOutputStream(realFile)) {
                assertTrue(realBmp.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
        } finally {
            refBmp.recycle();
            realBmp.recycle();
        }

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                try {
                    Field selectedImageField = MainActivity.class.getDeclaredField("selectedImageUri");
                    selectedImageField.setAccessible(true);
                    selectedImageField.set(activity, Uri.fromFile(realFile));

                    Field currentSceneField = MainActivity.class.getDeclaredField("currentSceneReference");
                    currentSceneField.setAccessible(true);
                    java.lang.reflect.Constructor<SceneReference> sceneCtor = SceneReference.class.getDeclaredConstructor(
                            String.class,
                            String.class,
                            String.class,
                            String.class,
                            String.class,
                            String.class,
                            String.class,
                            boolean.class,
                            boolean.class
                    );
                    sceneCtor.setAccessible(true);
                    SceneReference localRef = sceneCtor.newInstance(
                            Uri.fromFile(refFile).toString(),
                            "东京台场彩虹大桥",
                            "9",
                            "754",
                            "测试分镜",
                            "Anitabi",
                            null,
                            false,
                            true
                    );
                    currentSceneField.set(activity, localRef);

                    Field compareControllerField = MainActivity.class.getDeclaredField("compareDialogController");
                    compareControllerField.setAccessible(true);
                    MainCompareDialogController controller =
                            (MainCompareDialogController) compareControllerField.get(activity);
                    assertNotNull(controller);
                    controller.openFullscreenSceneCompare(null);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });

            // Wait for Glide load + background composition analysis to populate the insight strip
            AtomicBoolean insightReady = new AtomicBoolean(false);
            long deadline = SystemClock.uptimeMillis() + 5000L;
            while (SystemClock.uptimeMillis() < deadline && !insightReady.get()) {
                try {
                    onView(withId(R.id.tvCompareSyncBadge))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()))
                            .check(matches(withText(containsString("机位同步率"))));
                    onView(withId(R.id.layoutComparePaletteSwatches))
                            .inRoot(isDialog())
                            .check((view, noViewFoundException) -> {
                                assertNotNull(view);
                                assertEquals(5, ((LinearLayout) view).getChildCount());
                            });
                    insightReady.set(true);
                } catch (AssertionError | Exception ignored) {
                    SystemClock.sleep(150L);
                }
            }
            assertTrue("Expected live sync badge & 5 palette swatches inside compare dialog", insightReady.get());

            // Tap export button to verify upgraded export sheet with MP4 option
            onView(withId(R.id.btnCompareExport)).inRoot(isDialog()).perform(click());
            SystemClock.sleep(250L);
            onView(withText("导出巡礼对照成片")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText("导出并分享 MP4")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText("保存拉帘视频")).inRoot(isDialog()).check(matches(isDisplayed()));
        } finally {
            refFile.delete();
            realFile.delete();
        }
    }

    @Test
    public void homeQuickCompareStudioButtonOpensTwoPhotoPickerSheet() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.btnHomeCompareStudio))
                    .check(matches(isDisplayed()))
                    .perform(click());
            SystemClock.sleep(250L);
            onView(withText("✦ 同框对照台 · 拉帘成片工坊"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("✦ 进入同框对照台 / 导出拉帘视频"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
        }
    }

    private static Bitmap createTestSceneBitmap(int w, int h, boolean warmTint) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint sky = new Paint(Paint.ANTI_ALIAS_FLAG);
        sky.setShader(new LinearGradient(
                0, 0, 0, h * 0.55f,
                warmTint ? Color.parseColor("#6B9DF2") : Color.parseColor("#548DF5"),
                warmTint ? Color.parseColor("#FFE0C2") : Color.parseColor("#D9ECFF"),
                Shader.TileMode.CLAMP
        ));
        c.drawRect(0, 0, w, h * 0.55f, sky);

        Paint sea = new Paint(Paint.ANTI_ALIAS_FLAG);
        sea.setColor(warmTint ? Color.parseColor("#2B5D8C") : Color.parseColor("#235591"));
        c.drawRect(0, h * 0.55f, w, h, sea);

        Paint tower = new Paint(Paint.ANTI_ALIAS_FLAG);
        tower.setColor(warmTint ? Color.parseColor("#F5EFE6") : Color.parseColor("#FFFFFF"));
        c.drawRect(w * 0.22f, h * 0.16f, w * 0.28f, h * 0.62f, tower);
        c.drawRect(w * 0.72f, h * 0.16f, w * 0.78f, h * 0.62f, tower);
        c.drawRect(w * 0.08f, h * 0.52f, w * 0.92f, h * 0.57f, tower);

        Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
        accent.setColor(Color.parseColor("#FF6B9D"));
        c.drawCircle(w * 0.84f, h * 0.22f, w * 0.05f, accent);
        return bmp;
    }
}
