package com.example.livecamera;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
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
 * Unified full-screen host for both:
 * 1) 「巡礼助手」 (Pilgrimage Navigator for all APP users)
 * 2) 「我的 PA」 (Personal Agent Stage C read-only bridge for paired desktop PA users)
 *
 * Shares the secondary glass header and AppThemeStyler 5-theme palette system.
 */
public class AgentAssistantActivity extends AppCompatActivity {

    public static final String EXTRA_CONTEXT_JSON = "extra_agent_context_json";
    public static final String EXTRA_INITIAL_TAB = "extra_agent_initial_tab";
    public static final String TAB_PILGRIM = "pilgrim";
    public static final String TAB_MY_PA = "my_pa";

    private View layoutHeader;
    private View layoutComposer;
    private View layoutPilgrimWorkspace;
    private View layoutMyPaWorkspace;
    private TextView tabModePilgrim;
    private TextView tabModeMyPa;
    @Nullable private TextView tvHeaderBadge;
    @Nullable private AgentAssistantController controller;
    @Nullable private MyPaWorkspaceController myPaController;

    private String activeTab = TAB_PILGRIM;
    private int pendingProposalsCount = 0;
    private String lastMyPaBadge = "待配对";

    public static void launch(
            @NonNull Context context,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot
    ) {
        launch(context, contextSnapshot, TAB_PILGRIM);
    }

    public static void launchMyPa(@NonNull Context context) {
        launch(context, null, TAB_MY_PA);
    }

    public static void launch(
            @NonNull Context context,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            @NonNull String initialTab
    ) {
        Intent intent = new Intent(context, AgentAssistantActivity.class);
        if (contextSnapshot != null) {
            intent.putExtra(EXTRA_CONTEXT_JSON, contextSnapshot.toJsonString());
        }
        intent.putExtra(EXTRA_INITIAL_TAB, initialTab);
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
        layoutPilgrimWorkspace = findViewById(R.id.layoutAgentWorkspace);
        layoutMyPaWorkspace = findViewById(R.id.layoutMyPaWorkspace);
        tabModePilgrim = findViewById(R.id.tabModePilgrim);
        tabModeMyPa = findViewById(R.id.tabModeMyPa);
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

        if (tabModePilgrim != null) {
            tabModePilgrim.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                selectTab(TAB_PILGRIM);
            });
        }
        if (tabModeMyPa != null) {
            tabModeMyPa.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                selectTab(TAB_MY_PA);
            });
        }

        applyWindowInsets(root);

        String ctxJson = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_CONTEXT_JSON);
        TourAgentModels.AgentContextSnapshot ctx = TourAgentModels.AgentContextSnapshot.fromJsonString(ctxJson);

        controller = new AgentAssistantController(
                this,
                layoutPilgrimWorkspace,
                ctx,
                new AgentAssistantController.HostCallbacks() {
                    @Override
                    public void onPendingCountChanged(int pendingProposals) {
                        pendingProposalsCount = pendingProposals;
                        if (TAB_PILGRIM.equals(activeTab) && tvHeaderBadge != null) {
                            tvHeaderBadge.setText(pendingProposals > 0 ? pendingProposals + " 项待确认" : "就绪");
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

        myPaController = new MyPaWorkspaceController(
                this,
                layoutMyPaWorkspace,
                new MyPaWorkspaceController.HostCallbacks() {
                    @Override
                    public void onHeaderBadgeChanged(@NonNull String badgeText) {
                        lastMyPaBadge = badgeText;
                        if (TAB_MY_PA.equals(activeTab) && tvHeaderBadge != null) {
                            tvHeaderBadge.setText(badgeText);
                        }
                    }

                    @Override
                    public void onOpenAgentSettings() {
                        startActivity(new Intent(AgentAssistantActivity.this, AgentSettingsActivity.class));
                    }
                }
        );

        String requestedTab = getIntent() == null ? TAB_PILGRIM : getIntent().getStringExtra(EXTRA_INITIAL_TAB);
        selectTab(TAB_MY_PA.equals(requestedTab) ? TAB_MY_PA : TAB_PILGRIM);

        ViewCompat.requestApplyInsets(root);
    }

    public void selectTab(@NonNull String tab) {
        activeTab = TAB_MY_PA.equals(tab) ? TAB_MY_PA : TAB_PILGRIM;
        boolean showMyPa = TAB_MY_PA.equals(activeTab);

        if (layoutPilgrimWorkspace != null) {
            layoutPilgrimWorkspace.setVisibility(showMyPa ? View.GONE : View.VISIBLE);
        }
        if (layoutMyPaWorkspace != null) {
            layoutMyPaWorkspace.setVisibility(showMyPa ? View.VISIBLE : View.GONE);
        }

        AppThemeStyler.bindSecondaryHeader(
                this,
                layoutHeader,
                showMyPa ? "我的 PA" : "巡礼助手",
                showMyPa ? "本人桌面 Personal Agent · 进度与交付" : "圣地考据 · 路线编排 · 手帐领航",
                null
        );
        if (tvHeaderBadge != null) {
            if (showMyPa) {
                tvHeaderBadge.setText(lastMyPaBadge);
            } else {
                tvHeaderBadge.setText(pendingProposalsCount > 0 ? pendingProposalsCount + " 项待确认" : "就绪");
            }
        }

        renderTabPills(showMyPa);

        if (myPaController != null) {
            if (showMyPa) {
                myPaController.onVisible();
            } else {
                myPaController.onHidden();
            }
        }
    }

    private void renderTabPills(boolean myPaSelected) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        float radius = 14f * getResources().getDisplayMetrics().density;

        if (tabModePilgrim != null) {
            if (!myPaSelected) {
                GradientDrawable activeBg = new GradientDrawable();
                activeBg.setCornerRadius(radius);
                activeBg.setColor(palette.surface);
                tabModePilgrim.setBackground(activeBg);
                tabModePilgrim.setTextColor(palette.primary);
            } else {
                tabModePilgrim.setBackground(null);
                tabModePilgrim.setTextColor(palette.textSecondary);
            }
        }
        if (tabModeMyPa != null) {
            if (myPaSelected) {
                GradientDrawable activeBg = new GradientDrawable();
                activeBg.setCornerRadius(radius);
                activeBg.setColor(palette.surface);
                tabModeMyPa.setBackground(activeBg);
                tabModeMyPa.setTextColor(palette.primary);
            } else {
                tabModeMyPa.setBackground(null);
                tabModeMyPa.setTextColor(palette.textSecondary);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (controller != null) {
            controller.refreshModelControls();
            controller.refreshLiveAppChannel();
        }
        if (myPaController != null) {
            myPaController.onResume();
        }
    }

    @Override
    protected void onPause() {
        if (myPaController != null) {
            myPaController.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (myPaController != null) {
            myPaController.destroy();
            myPaController = null;
        }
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

        final View myPaScroll = findViewById(R.id.scrollMyPaWorkspace);
        final int myPaStart = myPaScroll == null ? 0 : myPaScroll.getPaddingStart();
        final int myPaTop = myPaScroll == null ? 0 : myPaScroll.getPaddingTop();
        final int myPaEnd = myPaScroll == null ? 0 : myPaScroll.getPaddingEnd();
        final int myPaBottom = myPaScroll == null ? 0 : myPaScroll.getPaddingBottom();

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
            if (myPaScroll != null) {
                myPaScroll.setPaddingRelative(
                        myPaStart + sys.left,
                        myPaTop,
                        myPaEnd + sys.right,
                        myPaBottom + bottom
                );
            }
            return insets;
        });
    }
}
