package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class MobileIntegrationS4Test {

    @Test
    public void processTextIntentPrefillsAgentComposerAndShowsClipboardButton() {
        Context context = ApplicationProvider.getApplicationContext();
        String selectedText = "镰仓高校前江之电平交道";

        Intent intent = new Intent(context, AgentAssistantActivity.class);
        intent.setAction(Intent.ACTION_PROCESS_TEXT);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_PROCESS_TEXT, selectedText);

        try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                View workspace = activity.findViewById(R.id.layoutAgentWorkspace);
                EditText etInput = activity.findViewById(R.id.etAgentInput);
                View btnPasteClue = activity.findViewById(R.id.btnAgentPasteClue);

                assertNotNull("Expected layoutAgentWorkspace", workspace);
                assertEquals(View.VISIBLE, workspace.getVisibility());

                assertNotNull("Expected etAgentInput", etInput);
                String prefilled = etInput.getText() == null ? "" : etInput.getText().toString();
                assertTrue(
                        "Expected etAgentInput to contain selected process text, got: " + prefilled,
                        prefilled.contains(selectedText)
                );

                assertNotNull("Expected btnAgentPasteClue", btnPasteClue);
                assertEquals(View.VISIBLE, btnPasteClue.getVisibility());
            });
        }
    }

    @Test
    public void geoUriIntentPrefillsAgentComposerAndCarriesLocationContext() {
        Context context = ApplicationProvider.getApplicationContext();
        Uri geoUri = Uri.parse(
                "geo:35.6297,139.7939?q=35.6297,139.7939(%E4%B8%9C%E4%BA%AC%E5%9B%BD%E9%99%85%E5%B1%95%E7%A4%BA%E5%9C%BA)"
        );

        Intent intent = new Intent(Intent.ACTION_VIEW, geoUri, context, AgentAssistantActivity.class);

        try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                EditText etInput = activity.findViewById(R.id.etAgentInput);
                View contextBar = activity.findViewById(R.id.layoutAgentContextBar);
                TextView tvContextText = activity.findViewById(R.id.tvAgentContextText);

                assertNotNull("Expected etAgentInput", etInput);
                String prefilled = etInput.getText() == null ? "" : etInput.getText().toString();
                assertFalse("Expected geo: intent to prefill etAgentInput", prefilled.trim().isEmpty());
                assertTrue(
                        "Expected prefilled prompt to contain decoded place name, got: " + prefilled,
                        prefilled.contains("东京国际展示场")
                );

                assertNotNull("Expected layoutAgentContextBar", contextBar);
                assertEquals(View.VISIBLE, contextBar.getVisibility());
                assertNotNull("Expected tvAgentContextText", tvContextText);
                String contextText = tvContextText.getText() == null ? "" : tvContextText.getText().toString();
                assertTrue(
                        "Expected layoutAgentContextBar text to contain 东京国际展示场, got: " + contextText,
                        contextText.contains("东京国际展示场")
                );
            });
        }
    }

    @Test
    public void polaroidWidgetBuildsSafeRemoteViewsAndSettingsShowsPinRow() {
        Context context = ApplicationProvider.getApplicationContext();

        boolean[] darkModes = new boolean[] {false, true};
        for (boolean isDark : darkModes) {
            String themeKey = isDark ? AppThemeStyler.THEME_DARK : AppThemeStyler.THEME_DEFAULT;

            PilgrimPolaroidWidgetHelper.PolaroidState populatedState =
                    new PilgrimPolaroidWidgetHelper.PolaroidState(
                            true,
                            "孤独摇滚！",
                            "下北泽 SHELTER",
                            "2026.12.24",
                            "",
                            1,
                            3,
                            isDark,
                            themeKey
                    );
            assertPolaroidRemoteViewsInflates(context, populatedState, View.VISIBLE, "2/3");

            PilgrimPolaroidWidgetHelper.PolaroidState emptyState =
                    new PilgrimPolaroidWidgetHelper.PolaroidState(
                            false,
                            PilgrimPolaroidWidgetHelper.EMPTY_TITLE,
                            PilgrimPolaroidWidgetHelper.EMPTY_CAPTION,
                            PilgrimPolaroidWidgetHelper.EMPTY_DATE_STAMP,
                            "",
                            0,
                            0,
                            isDark,
                            themeKey
                    );
            assertPolaroidRemoteViewsInflates(context, emptyState, View.GONE, null);
        }

        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(activity -> {
                View row = activity.findViewById(R.id.rowAddPolaroidWidget);
                assertNotNull("Expected rowAddPolaroidWidget in SettingsActivity", row);
                assertEquals(View.VISIBLE, row.getVisibility());

                TextView tvTitle = row.findViewById(R.id.tvSettingTitle);
                TextView tvValue = row.findViewById(R.id.tvSettingValue);
                assertNotNull(tvTitle);
                assertNotNull(tvValue);
                assertEquals("2×2 圣地拍立得相框", tvTitle.getText().toString());
                assertEquals("添加到桌面", tvValue.getText().toString());
            });
        }
    }

    @Test
    public void travelPlanActivityInflatesOnsiteRadarViewsSafely() {
        try (ActivityScenario<TravelPlanActivity> scenario = ActivityScenario.launch(TravelPlanActivity.class)) {
            scenario.onActivity(activity -> {
                View btnToggleRadar = activity.findViewById(R.id.btnToggleOnsiteRadar);
                View cardRadar = activity.findViewById(R.id.cardTravelOnsiteRadar);
                View tvTitle = activity.findViewById(R.id.tvOnsiteRadarTitle);
                View tvSubtitle = activity.findViewById(R.id.tvOnsiteRadarSubtitle);
                View btnRefresh = activity.findViewById(R.id.btnOnsiteRadarRefresh);
                View layoutActions = activity.findViewById(R.id.layoutOnsiteRadarActions);
                View btnShoot = activity.findViewById(R.id.btnOnsiteRadarShoot);
                View btnCheckIn = activity.findViewById(R.id.btnOnsiteRadarCheckIn);

                assertNotNull("Expected btnToggleOnsiteRadar in view hierarchy", btnToggleRadar);
                assertNotNull("Expected cardTravelOnsiteRadar in view hierarchy", cardRadar);
                assertNotNull("Expected tvOnsiteRadarTitle in view hierarchy", tvTitle);
                assertNotNull("Expected tvOnsiteRadarSubtitle in view hierarchy", tvSubtitle);
                assertNotNull("Expected btnOnsiteRadarRefresh in view hierarchy", btnRefresh);
                assertNotNull("Expected layoutOnsiteRadarActions in view hierarchy", layoutActions);
                assertNotNull("Expected btnOnsiteRadarShoot in view hierarchy", btnShoot);
                assertNotNull("Expected btnOnsiteRadarCheckIn in view hierarchy", btnCheckIn);
            });
        }
    }

    private static void assertPolaroidRemoteViewsInflates(
            Context context,
            PilgrimPolaroidWidgetHelper.PolaroidState state,
            int expectedNextVisibility,
            String expectedIndexText
    ) {
        RemoteViews remoteViews = PilgrimPolaroidWidgetProvider.buildRemoteViews(context, state);
        assertNotNull("buildRemoteViews must return non-null RemoteViews", remoteViews);

        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            FrameLayout parent = new FrameLayout(context);
            View root = remoteViews.apply(context, parent);
            assertNotNull("RemoteViews.apply must inflate non-null root view", root);

            View photoView = root.findViewById(R.id.ivPolaroidPhoto);
            View placeholderView = root.findViewById(R.id.ivPolaroidPlaceholder);
            View nextBtn = root.findViewById(R.id.btnPolaroidNext);
            TextView tvIndex = root.findViewById(R.id.tvPolaroidIndex);
            TextView tvTitle = root.findViewById(R.id.tvPolaroidTitle);
            TextView tvMeta = root.findViewById(R.id.tvPolaroidMeta);

            assertNotNull(photoView);
            assertNotNull(placeholderView);
            assertNotNull(nextBtn);
            assertNotNull(tvIndex);
            assertNotNull(tvTitle);
            assertNotNull(tvMeta);

            assertEquals(state.title, tvTitle.getText().toString());
            assertEquals(PilgrimPolaroidWidgetHelper.buildMetaLine(state), tvMeta.getText().toString());
            assertEquals(expectedNextVisibility, nextBtn.getVisibility());
            if (expectedNextVisibility == View.VISIBLE && expectedIndexText != null) {
                assertEquals(expectedIndexText, tvIndex.getText().toString());
            }
        });
    }
}
