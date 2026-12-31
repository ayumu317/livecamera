package com.example.livecamera;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Stage 6A instrumentation verification:
 * 1. AgentModelPickerSheet quick switcher & full sheet across light/dark themes with channel badges/dots.
 * 2. PilgrimEvidenceCardHelper 4-tier evidence pills, source pill button, and ResearchLinks frosted sheet.
 * 3. PilgrimDiaryActivity recap button ("✦ 回顾"), PilgrimDiaryRecapHelper sheet, and 2-column grid badges/dates.
 */
@RunWith(AndroidJUnit4.class)
public class Stage6AVisualPolishAndRecapTest {

    private static final String TEST_PROFILE_ID = "stage6a_verify_profile";

    @Test
    public void modelPickerSheetsLaunchCleanlyAcrossLightAndDarkThemesWithBadgesAndDots() {
        Context appContext = ApplicationProvider.getApplicationContext();
        SharedPreferences prefs = appContext.getSharedPreferences(
                TourManagementBackendConfig.PREFS_NAME, Context.MODE_PRIVATE);
        boolean hadThemePref = prefs.contains(AppThemeStyler.PREF_COLOR_THEME);
        String originalTheme = prefs.getString(AppThemeStyler.PREF_COLOR_THEME, AppThemeStyler.THEME_DEFAULT);

        AgentModelSettings settings = new AgentModelSettings(appContext);
        boolean originalDirectEnabled = settings.isAdvancedDirectModelEnabled();
        String originalActiveCustomId = settings.getActiveCustomProfileId();

        AgentModelSettings.CustomModelProfile testProfile = new AgentModelSettings.CustomModelProfile(
                TEST_PROFILE_ID,
                "Stage6A Verify Chat",
                "https://api.example.com/v1",
                "gpt-4o-mini",
                AgentModelSettings.PROTOCOL_OPENAI_CHAT,
                "fixture-cred-001",
                true
        );
        settings.upsertCustomProfile(testProfile);

        try {
            String[] themesToCheck = {AppThemeStyler.THEME_DEFAULT, AppThemeStyler.THEME_DARK};
            for (String themeKey : themesToCheck) {
                prefs.edit().putString(AppThemeStyler.PREF_COLOR_THEME, themeKey).commit();

                try (ActivityScenario<AgentSettingsActivity> scenario =
                             ActivityScenario.launch(AgentSettingsActivity.class)) {
                    SystemClock.sleep(450L);
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                    // 1) Launch quick model switcher and verify channel badges + status dots
                    scenario.onActivity(activity -> {
                        AgentModelSettings activitySettings = new AgentModelSettings(activity);
                        AgentModelPickerSheet.showQuickModelSwitcher(activity, activitySettings, () -> {});
                    });
                    SystemClock.sleep(450L);
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                    onView(withText("切换对话模型"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withText("巡礼云端"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withText("OpenAI Chat"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withText("api.example.com"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withText("巡礼服务端（默认）"))
                            .inRoot(isDialog())
                            .check((view, noViewFoundException) -> {
                                if (noViewFoundException != null) {
                                    throw noViewFoundException;
                                }
                                assertTrue(
                                        "Expected channel row to contain visible oval status dot for theme=" + themeKey,
                                        hasVisibleStatusDotInAncestorRow(view)
                                );
                            });

                    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                    SystemClock.sleep(250L);
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                    // 2) Launch full model & reasoning settings sheet and verify sections + badges
                    scenario.onActivity(activity -> {
                        AgentModelSettings activitySettings = new AgentModelSettings(activity);
                        AgentModelPickerSheet.show(activity, activitySettings, () -> {});
                    });
                    SystemClock.sleep(450L);
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                    onView(withText("模型与推理设置"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withText("对话模型通道"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));
                    onView(withText("巡礼云端"))
                            .inRoot(isDialog())
                            .check(matches(isDisplayed()));

                    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                    SystemClock.sleep(250L);
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                    scenario.onActivity(activity -> {
                        assertFalse("AgentSettingsActivity should stay alive in theme=" + themeKey, activity.isFinishing());
                        assertFalse("AgentSettingsActivity should not be destroyed in theme=" + themeKey, activity.isDestroyed());
                    });
                }
            }
        } finally {
            settings.deleteCustomProfile(TEST_PROFILE_ID);
            settings.setAdvancedDirectModelEnabled(originalDirectEnabled);
            if (originalActiveCustomId != null && !originalActiveCustomId.isEmpty()) {
                settings.selectCustomProfile(originalActiveCustomId);
            }
            if (hadThemePref) {
                prefs.edit().putString(AppThemeStyler.PREF_COLOR_THEME, originalTheme).commit();
            } else {
                prefs.edit().remove(AppThemeStyler.PREF_COLOR_THEME).commit();
            }
        }
    }

    @Test
    public void evidenceBadgeRowSourcePillAndFrostedSourcesSheetRenderCleanly() {
        List<String> twoSources = Arrays.asList(
                "https://bgm.tv/subject/302418",
                "https://anitabi.cn/map?c=35.6301,139.7945"
        );

        AnimeCandidateGroups.Work sceneWork = new AnimeCandidateGroups.Work(
                "虹咲学园学园偶像同好会", "ラブライブ！虹ヶ咲", Collections.emptyList(),
                302418, "scene", 1, "东京国际展示场广场", "cross_checked", twoSources
        );
        AnimeCandidateGroups.Work eventWork = new AnimeCandidateGroups.Work(
                "孤独摇滚！", "ぼっち・ざ・ろっく！", Collections.emptyList(),
                328609, "collaboration", 0, "下北泽联名企划", "page_checked", twoSources
        );
        AnimeCandidateGroups.Work crossCheckedWork = new AnimeCandidateGroups.Work(
                "你的名字。", "君の名は。", Collections.emptyList(),
                160209, "", 0, "", "cross_checked", twoSources
        );
        AnimeCandidateGroups.Work pendingWork = new AnimeCandidateGroups.Work(
                "待核实作品", "", Collections.emptyList(),
                0, "", 0, "", "snippet", Collections.emptyList()
        );

        try (ActivityScenario<AgentSettingsActivity> scenario =
                     ActivityScenario.launch(AgentSettingsActivity.class)) {
            SystemClock.sleep(450L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                String[] palettes = {AppThemeStyler.THEME_DEFAULT, AppThemeStyler.THEME_DARK};
                for (String key : palettes) {
                    AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(key);

                    View sceneRow = PilgrimEvidenceCardHelper.createEvidenceBadgeRow(activity, sceneWork, palette);
                    assertContainsText(sceneRow, PilgrimEvidenceCardHelper.EvidenceTier.SCENE_VERIFIED.chipText());
                    assertContainsText(sceneRow, "Bangumi #302418");

                    View eventRow = PilgrimEvidenceCardHelper.createEvidenceBadgeRow(activity, eventWork, palette);
                    assertContainsText(eventRow, PilgrimEvidenceCardHelper.EvidenceTier.EVENT_OFFICIAL.chipText());

                    View crossRow = PilgrimEvidenceCardHelper.createEvidenceBadgeRow(activity, crossCheckedWork, palette);
                    assertContainsText(crossRow, PilgrimEvidenceCardHelper.EvidenceTier.PUBLIC_CROSS_CHECKED.chipText());

                    View pendingRow = PilgrimEvidenceCardHelper.createEvidenceBadgeRow(activity, pendingWork, palette);
                    assertContainsText(pendingRow, PilgrimEvidenceCardHelper.EvidenceTier.PENDING_CLUE.chipText());
                    assertContainsText(pendingRow, "AI 推测 · 待核实");

                    TextView sourcePill = PilgrimEvidenceCardHelper.createSourcePillButton(activity, twoSources, palette);
                    assertEquals(View.VISIBLE, sourcePill.getVisibility());
                    assertEquals(
                            PilgrimEvidenceCardHelper.formatSourcePillCaption(twoSources),
                            sourcePill.getText().toString()
                    );

                    TextView emptyPill = PilgrimEvidenceCardHelper.createSourcePillButton(
                            activity, Collections.emptyList(), palette
                    );
                    assertEquals(View.GONE, emptyPill.getVisibility());
                }

                // Open the 5-theme frosted-glass sources BottomSheet via ResearchLinks.open
                ResearchLinks.open(activity, twoSources);
            });

            SystemClock.sleep(450L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("✦ 公开资料与巡礼证据来源"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("2 条来源"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("bgm.tv"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("anitabi.cn"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                assertFalse("Activity should remain alive after closing source sheet", activity.isFinishing());
                assertFalse("Activity should not be destroyed after closing source sheet", activity.isDestroyed());
            });
        }
    }

    @Test
    public void diaryDisplaysRecapButtonOpensRecapSheetAndBindsGridMetaBadgeAndDate() {
        List<PilgrimRecord> fixtures = buildRecapAndGridFixtures();

        try (ActivityScenario<PilgrimDiaryActivity> scenario =
                     ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            SystemClock.sleep(550L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                invokeRenderRecords(activity, fixtures);

                MaterialButton recapBtn = getField(activity, "btnDiaryRecap", MaterialButton.class);
                assertNotNull("Expected btnDiaryRecap in PilgrimDiaryActivity", recapBtn);
                assertEquals(View.VISIBLE, recapBtn.getVisibility());
                String label = recapBtn.getText() == null ? "" : recapBtn.getText().toString();
                assertTrue("Expected btnDiaryRecap label to contain '✦ 回顾', got: " + label,
                        label.contains("✦ 回顾"));
            });

            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            // 1) Tap "✦ 回顾" button and verify PilgrimDiaryRecapHelper sheet renders cleanly
            onView(withText(containsString("✦ 回顾")))
                    .check(matches(isDisplayed()))
                    .perform(directClick());

            SystemClock.sleep(500L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("✦ 巡礼足迹 · 作品与月度回顾"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("✦ 常去作品榜"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("✦ 月度巡礼热力条"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("收起回顾"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()))
                    .perform(directClick());

            SystemClock.sleep(300L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            // 2) Verify direct PilgrimDiaryRecapHelper.showRecapSheet also handles empty list cleanly
            AtomicReference<BottomSheetDialog> emptyDialogRef = new AtomicReference<>(null);
            scenario.onActivity(activity -> {
                BottomSheetDialog emptyDialog = PilgrimDiaryRecapHelper.showRecapSheet(
                        activity, Collections.emptyList()
                );
                assertNotNull("Expected non-null recap dialog for empty records", emptyDialog);
                emptyDialogRef.set(emptyDialog);
            });

            SystemClock.sleep(400L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            onView(withText("巡礼画卷尚未展开"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));

            scenario.onActivity(activity -> {
                BottomSheetDialog dialog = emptyDialogRef.get();
                if (dialog != null && dialog.isShowing()) {
                    dialog.dismiss();
                }
            });

            SystemClock.sleep(250L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            // 3) Switch to 2-column gallery mode and verify tvGridMetaBadge + tvGridDate bindings
            scenario.onActivity(activity -> {
                setBooleanField(activity, "isGridMode", true);
                invokeRenderRecords(activity, fixtures);

                LinearLayout container = activity.findViewById(R.id.layoutDiaryRecords);
                assertNotNull("Expected layoutDiaryRecords in PilgrimDiaryActivity", container);
                assertTrue("Expected at least 1 grid row in layoutDiaryRecords", container.getChildCount() >= 1);

                List<TextView> metaBadges = collectViewsById(container, R.id.tvGridMetaBadge);
                List<TextView> dateViews = collectViewsById(container, R.id.tvGridDate);
                assertEquals("Expected 3 grid cards bound for 3 fixtures", 3, metaBadges.size());
                assertEquals("Expected 3 grid date views bound for 3 fixtures", 3, dateViews.size());

                assertEquals(View.VISIBLE, metaBadges.get(0).getVisibility());
                assertEquals(PilgrimDiaryRecapHelper.BADGE_REFERENCE, metaBadges.get(0).getText().toString());
                assertEquals(View.VISIBLE, metaBadges.get(1).getVisibility());
                assertEquals(PilgrimDiaryRecapHelper.BADGE_GEO, metaBadges.get(1).getText().toString());
                assertEquals(View.VISIBLE, metaBadges.get(2).getVisibility());
                assertEquals(PilgrimDiaryRecapHelper.BADGE_PHOTO, metaBadges.get(2).getText().toString());

                for (TextView tvDate : dateViews) {
                    assertEquals("Expected tvGridDate to be visible when timestamp > 0",
                            View.VISIBLE, tvDate.getVisibility());
                    assertFalse("Expected non-empty tvGridDate text",
                            tvDate.getText() == null || tvDate.getText().toString().trim().isEmpty());
                }

                assertFalse("PilgrimDiaryActivity should remain alive", activity.isFinishing());
                assertFalse("PilgrimDiaryActivity should not be destroyed", activity.isDestroyed());
            });
        }
    }

    private static List<PilgrimRecord> buildRecapAndGridFixtures() {
        PilgrimRecord refRecord = new PilgrimRecord();
        refRecord.id = -601L;
        refRecord.animeName = "虹咲学园学园偶像同好会";
        refRecord.locationName = "東京ビッグサイト";
        refRecord.description = "有明海滨分镜复刻";
        refRecord.referenceImageUrl = "https://anitabi.cn/ref/bigsight.jpg";
        refRecord.localImageUri = "content://stage6a/photo1.jpg";
        refRecord.timestamp = 1793404800000L;

        PilgrimRecord geoRecord = new PilgrimRecord();
        geoRecord.id = -602L;
        geoRecord.animeName = "孤独摇滚！";
        geoRecord.locationName = "下北泽 SHELTER";
        geoRecord.description = "坐标 35.6619, 139.6682 傍晚打卡";
        geoRecord.timestamp = 1796083200000L;

        PilgrimRecord photoRecord = new PilgrimRecord();
        photoRecord.id = -603L;
        photoRecord.animeName = "";
        photoRecord.locationName = "杭州西湖断桥";
        photoRecord.description = "晴日湖畔实拍";
        photoRecord.localImageUri = "content://stage6a/photo3.jpg";
        photoRecord.timestamp = 1798675200000L;

        return Arrays.asList(refRecord, geoRecord, photoRecord);
    }

    private static boolean hasVisibleStatusDotInAncestorRow(View anchor) {
        View current = anchor;
        for (int depth = 0; depth < 4 && current != null; depth++) {
            if (current instanceof LinearLayout) {
                LinearLayout row = (LinearLayout) current;
                if (row.getOrientation() == LinearLayout.HORIZONTAL && row.getChildCount() >= 2) {
                    View firstChild = row.getChildAt(0);
                    if (firstChild != null
                            && firstChild.getVisibility() == View.VISIBLE
                            && firstChild.getBackground() instanceof GradientDrawable) {
                        return true;
                    }
                }
            }
            current = current.getParent() instanceof View ? (View) current.getParent() : null;
        }
        return false;
    }

    private static void assertContainsText(View root, String expectedSubstring) {
        StringBuilder collected = new StringBuilder();
        collectAllText(root, collected);
        assertTrue(
                "Expected view tree to contain '" + expectedSubstring + "', found: " + collected,
                collected.toString().contains(expectedSubstring)
        );
    }

    private static void collectAllText(View view, StringBuilder out) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) {
                if (out.length() > 0) {
                    out.append(" | ");
                }
                out.append(text);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectAllText(group.getChildAt(i), out);
            }
        }
    }

    private static List<TextView> collectViewsById(View root, int id) {
        java.util.ArrayList<TextView> results = new java.util.ArrayList<>();
        collectViewsByIdRecursive(root, id, results);
        return results;
    }

    private static void collectViewsByIdRecursive(View view, int id, List<TextView> out) {
        if (view.getId() == id && view instanceof TextView) {
            out.add((TextView) view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectViewsByIdRecursive(group.getChildAt(i), id, out);
            }
        }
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

    private static <T> T getField(Object target, String name, Class<T> type) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(target));
        } catch (Exception e) {
            throw new AssertionError("Failed to read field " + name, e);
        }
    }

    private static void setBooleanField(Object target, String name, boolean value) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.setBoolean(target, value);
        } catch (Exception e) {
            throw new AssertionError("Failed to set field " + name, e);
        }
    }

    private static ViewAction directClick() {
        return new ViewAction() {
            @Override
            public Matcher<View> getConstraints() {
                return isDisplayed();
            }

            @Override
            public String getDescription() {
                return "perform direct View.performClick()";
            }

            @Override
            public void perform(UiController uiController, View view) {
                view.performClick();
                uiController.loopMainThreadUntilIdle();
            }
        };
    }
}
