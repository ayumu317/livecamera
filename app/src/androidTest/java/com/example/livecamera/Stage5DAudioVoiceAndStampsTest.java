package com.example.livecamera;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;

import org.hamcrest.Matcher;
import org.hamcrest.Matchers;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class Stage5DAudioVoiceAndStampsTest {

    @Test
    public void liveAndroid15TtsDiscoveryAndPlaybackInitializesCleanly() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        List<String> discoveredEngines = PilgrimAudioGuideHelper.discoverTtsEnginePackages(context);
        assertNotNull("Expected non-null TTS engine package list", discoveredEngines);
        assertFalse(
                "Expected Android 15 <queries> to discover at least one TTS engine on device",
                discoveredEngines.isEmpty()
        );

        CountDownLatch readyLatch = new CountDownLatch(1);
        AtomicBoolean reachedReadyPlayback = new AtomicBoolean(false);
        AtomicReference<String> errorHint = new AtomicReference<>(null);
        AtomicReference<PilgrimAudioGuideHelper.AudioGuidePlayer> playerRef = new AtomicReference<>(null);

        try {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                PilgrimAudioGuideHelper.AudioGuidePlayer player = new PilgrimAudioGuideHelper.AudioGuidePlayer(
                        context,
                        (playing, activeKey, speed, statusHint) -> {
                            if (statusHint != null
                                    && (statusHint.contains("语音引擎不可用")
                                    || statusHint.contains("初始化失败")
                                    || statusHint.contains("播报失败")
                                    || statusHint.contains("启动失败"))) {
                                errorHint.compareAndSet(null, statusHint);
                                readyLatch.countDown();
                                return;
                            }
                            if (playing && "test_tts".equals(activeKey) && statusHint == null) {
                                reachedReadyPlayback.set(true);
                                readyLatch.countDown();
                            }
                        }
                );
                playerRef.set(player);
                player.toggleSpeak("test_tts", "东京台场彩虹大桥巡礼解说测试");
            });

            boolean signaled = readyLatch.await(5L, TimeUnit.SECONDS);
            assertNull(
                    "TTS player reported error hint: " + errorHint.get()
                            + " (discoveredEngines=" + discoveredEngines + ")",
                    errorHint.get()
            );
            assertTrue(
                    "Timed out waiting for AudioGuidePlayer to initialize and start speaking (discoveredEngines="
                            + discoveredEngines + ")",
                    signaled
            );
            assertTrue(
                    "Expected AudioGuidePlayer to reach active/ready playback state",
                    reachedReadyPlayback.get()
            );
        } finally {
            PilgrimAudioGuideHelper.AudioGuidePlayer player = playerRef.get();
            if (player != null) {
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                    player.stop();
                    player.release();
                });
            }
        }
    }

    @Test
    public void diaryPassportOpensShrineAchievementGalleryAndRendersShareCard() {
        List<PilgrimRecord> fixtures = buildPassportFixtureRecords();

        try (ActivityScenario<PilgrimDiaryActivity> scenario = ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            SystemClock.sleep(600L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                invokeRenderRecords(activity, fixtures);

                try {
                    Field galleryBtnField = PilgrimDiaryActivity.class.getDeclaredField("btnDiaryAchievementGallery");
                    galleryBtnField.setAccessible(true);
                    MaterialButton galleryButton = (MaterialButton) galleryBtnField.get(activity);
                    assertNotNull("Expected btnDiaryAchievementGallery in PilgrimDiaryActivity", galleryButton);
                    assertEquals(View.VISIBLE, galleryButton.getVisibility());
                    String label = galleryButton.getText() == null ? "" : galleryButton.getText().toString();
                    assertTrue(
                            "Expected gallery button text to contain '✦ 朱印馆', got: " + label,
                            label.contains("✦ 朱印馆")
                    );
                } catch (Exception e) {
                    throw new AssertionError("Failed to inspect btnDiaryAchievementGallery", e);
                }
            });

            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText(containsString("✦ 朱印馆")))
                    .check(matches(isDisplayed()))
                    .perform(directClick());

            SystemClock.sleep(500L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("✦ 巡礼护照 · 朱印成就馆"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("初踏圣地"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            scenario.onActivity(activity -> {
                PilgrimAchievementHelper.AchievementSummary summary =
                        PilgrimAchievementHelper.evaluate(fixtures, TimeZone.getTimeZone("Asia/Tokyo"));
                assertTrue("Expected at least 3 unlocked stamps for Tokyo + Hangzhou fixtures", summary.unlockedCount >= 3);

                PilgrimAchievementHelper.StampAchievement unlockedStamp = null;
                PilgrimAchievementHelper.StampAchievement lockedStamp = null;
                for (PilgrimAchievementHelper.StampAchievement item : summary.achievements) {
                    if (item.unlocked && unlockedStamp == null) {
                        unlockedStamp = item;
                    } else if (!item.unlocked && lockedStamp == null) {
                        lockedStamp = item;
                    }
                }
                assertNotNull("Expected an unlocked stamp achievement", unlockedStamp);
                assertNotNull("Expected a locked stamp achievement", lockedStamp);

                Bitmap shareCard = PilgrimAchievementHelper.renderShareableStampCard(
                        activity,
                        unlockedStamp,
                        summary
                );
                try {
                    assertNotNull("Expected non-null shareable stamp card bitmap", shareCard);
                    assertEquals(PilgrimAchievementHelper.SHARE_CARD_WIDTH, shareCard.getWidth());
                    assertEquals(PilgrimAchievementHelper.SHARE_CARD_HEIGHT, shareCard.getHeight());
                    assertEquals(900, shareCard.getWidth());
                    assertEquals(1200, shareCard.getHeight());
                    assertTrue("Expected rendered share card to have non-transparent pixels", hasNonZeroPixels(shareCard));
                } finally {
                    if (shareCard != null && !shareCard.isRecycled()) {
                        shareCard.recycle();
                    }
                }

                // Offscreen 128x128 rendering of PilgrimStampBadgeView across unlocked & locked states
                assertStampBadgeDrawsOffscreen(activity, unlockedStamp, false);
                assertStampBadgeDrawsOffscreen(activity, lockedStamp, false);
                assertStampBadgeDrawsOffscreen(activity, unlockedStamp, true);
                assertStampBadgeDrawsOffscreen(activity, lockedStamp, true);
            });

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                assertFalse("PilgrimDiaryActivity should remain alive after closing gallery", activity.isFinishing());
                assertFalse("PilgrimDiaryActivity should not be destroyed after closing gallery", activity.isDestroyed());
            });
        }
    }

    @Test
    public void fourCardStylesAndFiveStampShapesRenderDistinctDesignsAndShowStyleSwitcher() {
        List<PilgrimRecord> fixtures = buildPassportFixtureRecords();

        try (ActivityScenario<PilgrimDiaryActivity> scenario = ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            SystemClock.sleep(600L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                invokeRenderRecords(activity, fixtures);

                PilgrimAchievementHelper.AchievementSummary summary =
                        PilgrimAchievementHelper.evaluate(fixtures, TimeZone.getTimeZone("Asia/Tokyo"));
                PilgrimAchievementHelper.StampAchievement firstUnlocked = summary.achievements.get(0);
                assertTrue("Expected first_step to be unlocked", firstUnlocked.unlocked);

                // Verify all 5 StampShape silhouettes draw crisply offscreen in both unlocked and locked states
                Set<PilgrimAchievementHelper.StampShape> renderedShapes = new HashSet<>();
                for (PilgrimAchievementHelper.StampAchievement item : summary.achievements) {
                    if (renderedShapes.add(item.shape)) {
                        assertStampBadgeDrawsOffscreen(activity, item, false);
                        assertStampBadgeDrawsOffscreen(activity, item, true);
                    }
                }
                assertEquals(
                        "Expected all 5 StampShape variants across the 12 achievements",
                        PilgrimAchievementHelper.StampShape.values().length,
                        renderedShapes.size()
                );

                // Render all 4 CardStyle variants at 900x1200 and verify distinct background/corner pixel signatures
                PilgrimAchievementHelper.CardStyle[] allStyles = PilgrimAchievementHelper.CardStyle.values();
                assertEquals(4, allStyles.length);
                Set<String> styleSignatures = new HashSet<>();
                for (PilgrimAchievementHelper.CardStyle style : allStyles) {
                    Bitmap cardBitmap = PilgrimAchievementHelper.renderShareableStampCard(
                            activity,
                            firstUnlocked,
                            summary,
                            style
                    );
                    try {
                        assertNotNull("Expected non-null bitmap for CardStyle " + style, cardBitmap);
                        assertEquals(900, cardBitmap.getWidth());
                        assertEquals(1200, cardBitmap.getHeight());
                        assertTrue("Expected non-empty pixels for " + style, hasNonZeroPixels(cardBitmap));

                        String signature = sampleBackgroundCornerSignature(cardBitmap);
                        assertTrue(
                                "Expected distinct background/corner signature for CardStyle " + style
                                        + " (signature=" + signature + ", seen=" + styleSignatures + ")",
                                styleSignatures.add(signature)
                        );
                    } finally {
                        if (cardBitmap != null && !cardBitmap.isRecycled()) {
                            cardBitmap.recycle();
                        }
                    }
                }
                assertEquals(4, styleSignatures.size());
            });

            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            // Open gallery sheet and tap unlocked stamp card "初踏圣地"
            onView(withText(containsString("✦ 朱印馆")))
                    .check(matches(isDisplayed()))
                    .perform(directClick());

            SystemClock.sleep(500L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("初踏圣地"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
                    .perform(clickNearestClickableAncestor());

            SystemClock.sleep(550L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            // Verify all 4 style switcher pills are present and display cleanly
            String[] styleLabels = {"和纸御朱印", "铁道车票", "黑金星夜", "晴空手帐"};
            for (String label : styleLabels) {
                onView(withText(label))
                        .inRoot(isDialog())
                        .perform(bringIntoViewport())
                        .check(matches(isDisplayed()));
            }

            // Switch live style to 黑金星夜 and verify CTA remains visible without crash
            onView(withText("黑金星夜"))
                    .inRoot(isDialog())
                    .perform(bringIntoViewport(), clickNearestClickableAncestor());

            SystemClock.sleep(350L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("分享朱印成就卡"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            // Dismiss unlocked detail sheet and gallery sheet cleanly
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                assertFalse("PilgrimDiaryActivity should remain alive", activity.isFinishing());
                assertFalse("PilgrimDiaryActivity should not be destroyed", activity.isDestroyed());
            });
        }
    }

    @Test
    public void diaryDetailShowsWhisperAudioGuideAndCyclesSpeed() {
        try (ActivityScenario<PilgrimDiaryActivity> scenario = ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            SystemClock.sleep(600L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                PilgrimRecord fixture = new PilgrimRecord();
                fixture.id = -510L;
                fixture.animeName = "虹咲学园学园偶像同好会";
                fixture.locationName = "東京ビッグサイト";
                fixture.description = "江东区有明圣地打卡纪念，适合傍晚海风漫步与分镜复刻。";
                fixture.timestamp = 1789800000000L;

                invokeRenderRecords(activity, Collections.singletonList(fixture));

                LinearLayout rows = activity.findViewById(R.id.layoutDiaryRecords);
                assertNotNull("Expected layoutDiaryRecords", rows);
                assertEquals(1, rows.getChildCount());
                View detailButton = rows.getChildAt(0).findViewById(R.id.btnRecordDetail);
                assertNotNull("Expected btnRecordDetail on rendered record row", detailButton);
                detailButton.performClick();
            });

            SystemClock.sleep(650L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withId(R.id.btnDetailAudioGuide))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
                    .check(matches(withText("🎧 朗读解说")));

            onView(withId(R.id.tvDetailAudioSpeed))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
                    .check(matches(withText("1.0x")))
                    .perform(directClick());

            onView(withId(R.id.tvDetailAudioSpeed))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
                    .check(matches(withText("1.25x")))
                    .perform(directClick());

            onView(withId(R.id.tvDetailAudioSpeed))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
                    .check(matches(withText("1.5x")))
                    .perform(directClick());

            onView(withId(R.id.tvDetailAudioSpeed))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
                    .check(matches(withText("1.0x")));

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                assertFalse("PilgrimDiaryActivity should remain alive", activity.isFinishing());
                assertFalse("PilgrimDiaryActivity should not be destroyed", activity.isDestroyed());
            });
        }
    }

    @Test
    public void agentDisplaysVoiceInputButtonAndMergesDictationTranscript() {
        final String dictationText = "帮我规划台场半日巡礼";

        try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(AgentAssistantActivity.class)) {
            SystemClock.sleep(500L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withId(R.id.btnAgentVoiceInput))
                    .check(matches(isDisplayed()));

            scenario.onActivity(activity -> {
                View voiceButton = activity.findViewById(R.id.btnAgentVoiceInput);
                assertNotNull("Expected R.id.btnAgentVoiceInput in AgentAssistantActivity", voiceButton);
                assertEquals(View.VISIBLE, voiceButton.getVisibility());

                EditText input = activity.findViewById(R.id.etAgentInput);
                assertNotNull("Expected R.id.etAgentInput in AgentAssistantActivity", input);
                input.setText("");

                try {
                    Field controllerField = AgentAssistantActivity.class.getDeclaredField("controller");
                    controllerField.setAccessible(true);
                    Object controllerObj = controllerField.get(activity);
                    assertNotNull("Expected non-null AgentAssistantController", controllerObj);

                    Method onVoiceMethod = controllerObj.getClass()
                            .getDeclaredMethod("onVoiceDictationResult", String.class);
                    onVoiceMethod.setAccessible(true);
                    onVoiceMethod.invoke(controllerObj, dictationText);
                } catch (Exception e) {
                    throw new AssertionError("Failed to invoke controller.onVoiceDictationResult via reflection", e);
                }
            });

            SystemClock.sleep(300L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withId(R.id.etAgentInput))
                    .check(matches(isDisplayed()))
                    .check(matches(withText(containsString(dictationText))));

            scenario.onActivity(activity -> {
                EditText input = activity.findViewById(R.id.etAgentInput);
                assertNotNull(input);
                String currentText = input.getText() == null ? "" : input.getText().toString();
                assertTrue(
                        "Expected etAgentInput to contain dictation transcript, got: " + currentText,
                        currentText.contains(dictationText)
                );
                assertFalse("AgentAssistantActivity should remain alive", activity.isFinishing());
                assertFalse("AgentAssistantActivity should not be destroyed", activity.isDestroyed());
            });
        }
    }

    @Test
    public void settingsDisplaysSystemTtsSettingsRow() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            SystemClock.sleep(450L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                View rowTts = activity.findViewById(R.id.rowSystemTtsSettings);
                assertNotNull("Expected R.id.rowSystemTtsSettings in SettingsActivity", rowTts);
                assertEquals(View.VISIBLE, rowTts.getVisibility());

                TextView tvTitle = rowTts.findViewById(R.id.tvSettingTitle);
                assertNotNull("Expected tvSettingTitle inside rowSystemTtsSettings", tvTitle);
                assertEquals("系统语音与日语语音包", tvTitle.getText().toString());

                NestedScrollView scrollView = activity.findViewById(R.id.scrollSettingsContent);
                if (scrollView != null && scrollView.getChildCount() > 0) {
                    View scrollRoot = scrollView.getChildAt(0);
                    int offsetY = 0;
                    View cursor = rowTts;
                    while (cursor != null && cursor != scrollRoot) {
                        offsetY += cursor.getTop();
                        if (cursor.getParent() instanceof View) {
                            cursor = (View) cursor.getParent();
                        } else {
                            break;
                        }
                    }
                    scrollView.scrollTo(0, Math.max(0, offsetY - 120));
                }
            });

            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withId(R.id.rowSystemTtsSettings))
                    .check(matches(isDisplayed()));
            onView(withText("系统语音与日语语音包"))
                    .check(matches(isDisplayed()));
        }
    }

    private static List<PilgrimRecord> buildPassportFixtureRecords() {
        PilgrimRecord tokyoAnime = new PilgrimRecord();
        tokyoAnime.id = -501L;
        tokyoAnime.animeName = "虹咲学园学园偶像同好会";
        tokyoAnime.locationName = "東京ビッグサイト";
        tokyoAnime.description = "日本东京都江东区有明海滨圣地巡礼纪念。";
        tokyoAnime.timestamp = 1789800000000L;

        PilgrimRecord hangzhouDomestic = new PilgrimRecord();
        hangzhouDomestic.id = -502L;
        hangzhouDomestic.animeName = "";
        hangzhouDomestic.locationName = "杭州西湖断桥残雪";
        hangzhouDomestic.description = "浙江省杭州市西湖风景名胜区湖畔漫步记录。";
        hangzhouDomestic.timestamp = 1789886400000L;

        return Arrays.asList(tokyoAnime, hangzhouDomestic);
    }

    private static void invokeRenderRecords(PilgrimDiaryActivity activity, List<PilgrimRecord> records) {
        try {
            Method renderMethod = PilgrimDiaryActivity.class.getDeclaredMethod("renderRecords", List.class);
            renderMethod.setAccessible(true);
            renderMethod.invoke(activity, records);
        } catch (Exception e) {
            throw new AssertionError("Failed to invoke PilgrimDiaryActivity.renderRecords", e);
        }
    }

    private static void assertStampBadgeDrawsOffscreen(
            PilgrimDiaryActivity activity,
            PilgrimAchievementHelper.StampAchievement achievement,
            boolean darkTheme
    ) {
        PilgrimStampBadgeView badgeView = new PilgrimStampBadgeView(activity);
        badgeView.bindStamp(achievement, darkTheme);
        int exactSpec = View.MeasureSpec.makeMeasureSpec(128, View.MeasureSpec.EXACTLY);
        badgeView.measure(exactSpec, exactSpec);
        assertEquals(128, badgeView.getMeasuredWidth());
        assertEquals(128, badgeView.getMeasuredHeight());
        badgeView.layout(0, 0, 128, 128);

        Bitmap offscreen = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(offscreen);
            badgeView.draw(canvas);
            assertTrue(
                    "Expected PilgrimStampBadgeView offscreen draw to render pixels (shape="
                            + achievement.shape + ", unlocked=" + achievement.unlocked + ", dark=" + darkTheme + ")",
                    hasNonZeroPixels(offscreen)
            );
        } finally {
            if (!offscreen.isRecycled()) {
                offscreen.recycle();
            }
        }
    }

    private static String sampleBackgroundCornerSignature(Bitmap bitmap) {
        int[][] points = {
                {16, 16},
                {bitmap.getWidth() - 17, 16},
                {16, bitmap.getHeight() - 17},
                {bitmap.getWidth() - 17, bitmap.getHeight() - 17},
                {bitmap.getWidth() / 2, 24}
        };
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < points.length; i++) {
            if (i > 0) sb.append('|');
            sb.append(Integer.toHexString(bitmap.getPixel(points[i][0], points[i][1])));
        }
        return sb.toString();
    }

    private static boolean hasNonZeroPixels(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int stepX = Math.max(1, width / 16);
        int stepY = Math.max(1, height / 16);
        for (int y = 0; y < height; y += stepY) {
            for (int x = 0; x < width; x += stepX) {
                if ((bitmap.getPixel(x, y) >>> 24) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static ViewAction directClick() {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public String getDescription() {
                return "perform direct View.performClick() without being intercepted by system/PiP overlays";
            }

            @Override
            public void perform(UiController uiController, View view) {
                view.performClick();
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    private static ViewAction clickNearestClickableAncestor() {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public String getDescription() {
                return "walk up to nearest clickable ancestor and invoke performClick()";
            }

            @Override
            public void perform(UiController uiController, View view) {
                View target = view;
                while (target != null && !target.isClickable()) {
                    ViewParent parent = target.getParent();
                    target = parent instanceof View ? (View) parent : null;
                }
                if (target != null) {
                    target.performClick();
                } else {
                    view.performClick();
                }
                uiController.loopMainThreadUntilIdle();
            }
        };
    }

    private static ViewAction bringIntoViewport() {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return Matchers.any(View.class);
            }

            @Override
            public String getDescription() {
                return "request view rectangle on screen within enclosing scroll container";
            }

            @Override
            public void perform(UiController uiController, View view) {
                Rect rect = new Rect(0, 0, Math.max(1, view.getWidth()), Math.max(1, view.getHeight()));
                view.requestRectangleOnScreen(rect, true);
                uiController.loopMainThreadUntilIdle();
            }
        };
    }
}
