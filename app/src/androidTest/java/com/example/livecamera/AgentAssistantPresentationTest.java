package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AgentAssistantPresentationTest {

    @Test
    public void fullScreenAgentAssistant_rendersGlassHeaderContextPillAndQuickCards() {
        Context appContext = ApplicationProvider.getApplicationContext();
        TourAgentModels.AgentContextSnapshot snapshot = new TourAgentModels.AgentContextSnapshot(
                "home_result",
                "LoveLive! 虹咲学园学园偶像同好会",
                296659,
                "东京国际展示场",
                "东京都江东区有明 3-11-1",
                35.6298,
                139.7942,
                0,
                "",
                null,
                null,
                "",
                ""
        );
        Intent intent = new Intent(appContext, AgentAssistantActivity.class);
        intent.putExtra(AgentAssistantActivity.EXTRA_CONTEXT_JSON, snapshot.toJsonString());

        try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> {
                TextView tvTitle = activity.findViewById(R.id.tvSecondaryHeaderTitle);
                View contextBar = activity.findViewById(R.id.layoutAgentContextBar);
                TextView tvContext = activity.findViewById(R.id.tvAgentContextText);
                View btnClear = activity.findViewById(R.id.btnAgentClearContext);
                View cardWelcome = activity.findViewById(R.id.cardAgentWelcome);
                View btnSend = activity.findViewById(R.id.btnAgentSend);

                assertNotNull(tvTitle);
                assertEquals("巡礼助手", tvTitle.getText().toString());
                assertEquals(View.VISIBLE, contextBar.getVisibility());
                assertTrue(tvContext.getText().toString().contains("东京国际展示场"));
                assertEquals(View.VISIBLE, cardWelcome.getVisibility());
                assertEquals(View.VISIBLE, btnSend.getVisibility());

                btnClear.performClick();
                assertEquals(View.GONE, contextBar.getVisibility());

                // Verify Codex-style reasoning effort popover, 6-stop slider & UltraFast bolt
                View btnEffort = activity.findViewById(R.id.btnAgentModelEffort);
                View popover = activity.findViewById(R.id.cardAgentReasoningPopover);
                ReasoningEffortSliderView slider = activity.findViewById(R.id.sliderReasoningEffort);
                TextView tvLevel = activity.findViewById(R.id.tvEffortPopoverLevel);
                View btnFast = activity.findViewById(R.id.btnEffortPopoverFast);
                View tvFastBadge = activity.findViewById(R.id.tvUltraFastBadge);
                View btnTopSettings = activity.findViewById(R.id.btnAgentTopSettings);
                assertNotNull(btnEffort);
                assertNotNull(popover);
                assertNotNull(slider);
                assertNotNull(btnFast);
                assertNotNull(btnTopSettings);
                assertEquals(View.GONE, popover.getVisibility());

                btnEffort.performClick();
                assertEquals(View.VISIBLE, popover.getVisibility());
                slider.setCurrentStep(4, true);
                assertEquals("Max", tvLevel.getText().toString());
                slider.setCurrentStep(5, true);
                assertEquals("Ultra", tvLevel.getText().toString());

                boolean beforeFast = tvFastBadge.getVisibility() == View.VISIBLE;
                btnFast.performClick();
                assertEquals(beforeFast ? View.GONE : View.VISIBLE, tvFastBadge.getVisibility());
                btnFast.performClick(); // restore cleanly

                // Verify live APP channel badge, real-time context meter & compact button
                TextView tvBridgeChip = activity.findViewById(R.id.tvAgentBridgeChip);
                TextView tvCtxMeter = activity.findViewById(R.id.tvAgentContextMeterText);
                View pbCtx = activity.findViewById(R.id.pbAgentContextProgress);
                View btnCompact = activity.findViewById(R.id.btnAgentCompact);
                assertNotNull(tvBridgeChip);
                assertNotNull(tvCtxMeter);
                assertNotNull(pbCtx);
                assertNotNull(btnCompact);
                assertEquals(View.VISIBLE, tvBridgeChip.getVisibility());
                String expectedWindow = new AgentModelSettings(appContext).getContextWindowDisplayLabel();
                assertTrue(tvCtxMeter.getText().toString().contains("上下文"));
                assertTrue("Expected context meter to include " + expectedWindow + " but got: " + tvCtxMeter.getText(),
                        tvCtxMeter.getText().toString().contains(expectedWindow));
            });
        }

        // Also verify dedicated AgentSettingsActivity shows context window + auto-compact + takeover
        try (ActivityScenario<AgentSettingsActivity> s2 = ActivityScenario.launch(AgentSettingsActivity.class)) {
            s2.onActivity(settingsActivity -> {
                TextView title = settingsActivity.findViewById(R.id.tvSecondaryHeaderTitle);
                View rowCtx = settingsActivity.findViewById(R.id.rowAgentContextWindow);
                View rowAutoCompact = settingsActivity.findViewById(R.id.rowAgentAutoCompact);
                View rowAppTakeover = settingsActivity.findViewById(R.id.rowAgentAppTakeover);
                TextView ctxVal = rowCtx.findViewById(R.id.tvSettingValue);
                String expectedWindow = new AgentModelSettings(appContext).getContextWindowDisplayLabel();
                assertEquals("巡礼助手设置", title.getText().toString());
                assertTrue(ctxVal.getText().toString().contains(expectedWindow));
                assertNotNull(rowAutoCompact);
                assertNotNull(rowAppTakeover);
                assertEquals(View.VISIBLE, rowAutoCompact.getVisibility());
                assertEquals(View.VISIBLE, rowAppTakeover.getVisibility());
            });
        }
    }

    @Test
    public void homeToolbarAgentButton_visibleAndDoesNotOverlapDiary() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                View btnAgent = activity.findViewById(R.id.btn_agent);
                View btnDiary = activity.findViewById(R.id.btn_diary);
                assertNotNull(btnAgent);
                assertNotNull(btnDiary);
                assertEquals(View.VISIBLE, btnAgent.getVisibility());
                assertEquals(View.VISIBLE, btnDiary.getVisibility());
                assertTrue("btn_agent should sit cleanly to the left of btn_diary",
                        btnAgent.getRight() <= btnDiary.getLeft());
            });
        }
    }
}
