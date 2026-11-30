package com.example.livecamera;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Full-screen pilgrimage navigator Agent screen sharing the unified secondary glass header
 * and AppThemeStyler 5-theme palette system.
 */
public class AgentAssistantActivity extends AppCompatActivity {

    public static final String EXTRA_CONTEXT_JSON = "extra_agent_context_json";

    private View layoutHeader;
    private View layoutComposer;
    @Nullable private TextView tvHeaderBadge;
    @Nullable private AgentAssistantController controller;

    public static void launch(
            @NonNull Context context,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot
    ) {
        Intent intent = new Intent(context, AgentAssistantActivity.class);
        if (contextSnapshot != null) {
            intent.putExtra(EXTRA_CONTEXT_JSON, contextSnapshot.toJsonString());
        }
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_agent_assistant);

        View root = findViewById(R.id.mainAgentAssistant);
        layoutHeader = findViewById(R.id.layoutAgentHeader);
        layoutComposer = findViewById(R.id.layoutAgentComposer);
        tvHeaderBadge = layoutHeader.findViewById(R.id.tvSecondaryHeaderBadge);

        AppThemeStyler.applyToSecondaryScreen(this, root);
        AppThemeStyler.bindSecondaryHeader(
                this,
                layoutHeader,
                "巡礼助手",
                "圣地考据 · 路线编排 · 手帐领航",
                null
        );

        View btnTopSettings = findViewById(R.id.btnAgentTopSettings);
        if (btnTopSettings != null) {
            UiMotionHelper.attachSpringPress(btnTopSettings);
            btnTopSettings.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                startActivity(new Intent(AgentAssistantActivity.this, AgentSettingsActivity.class));
            });
        }

        applyWindowInsets(root);

        String ctxJson = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_CONTEXT_JSON);
        TourAgentModels.AgentContextSnapshot ctx = TourAgentModels.AgentContextSnapshot.fromJsonString(ctxJson);

        controller = new AgentAssistantController(
                this,
                findViewById(R.id.layoutAgentWorkspace),
                ctx,
                new AgentAssistantController.HostCallbacks() {
                    @Override
                    public void onPendingCountChanged(int pendingProposals) {
                        if (tvHeaderBadge == null) return;
                        if (pendingProposals > 0) {
                            tvHeaderBadge.setText(pendingProposals + " 项待确认");
                        } else {
                            tvHeaderBadge.setText("就绪");
                        }
                    }

                    @Override
                    public void onOpenTravelPlans() {
                        startActivity(new Intent(AgentAssistantActivity.this, TravelPlanActivity.class));
                    }

                    @Override
                    public void onRequestClose() {
                        finish();
                    }
                }
        );

        ViewCompat.requestApplyInsets(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (controller != null) {
            controller.refreshModelControls();
            controller.refreshLiveAppChannel();
        }
    }

    @Override
    protected void onDestroy() {
        if (controller != null) {
            controller.destroy();
            controller = null;
        }
        super.onDestroy();
    }

    private void applyWindowInsets(@NonNull View root) {
        final int headerStart = layoutHeader.getPaddingStart();
        final int headerTop = layoutHeader.getPaddingTop();
        final int headerEnd = layoutHeader.getPaddingEnd();
        final int headerBottom = layoutHeader.getPaddingBottom();

        final int compStart = layoutComposer.getPaddingStart();
        final int compTop = layoutComposer.getPaddingTop();
        final int compEnd = layoutComposer.getPaddingEnd();
        final int compBottom = layoutComposer.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            int bottom = Math.max(sys.bottom, ime.bottom);

            layoutHeader.setPaddingRelative(
                    headerStart + sys.left,
                    headerTop + sys.top,
                    headerEnd + sys.right,
                    headerBottom
            );
            layoutComposer.setPaddingRelative(
                    compStart + sys.left,
                    compTop,
                    compEnd + sys.right,
                    compBottom + bottom
            );
            return insets;
        });
    }
}
