package com.example.livecamera;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;

/**
 * Unified full-screen host for both:
 * 1) 「巡礼助手」 (Pilgrimage Navigator for all APP users)
 * 2) 「我的 PA」 (Personal Agent Stage C read-only bridge for paired desktop PA users)
 *
 * Hosts the Codex-inspired left DrawerLayout sidebar for projects, session history, and tools,
 * sharing the secondary glass header and AppThemeStyler 5-theme palette system.
 */
public class AgentAssistantActivity extends AppCompatActivity {

    public static final String EXTRA_CONTEXT_JSON = "extra_agent_context_json";
    public static final String EXTRA_INITIAL_TAB = "extra_agent_initial_tab";
    public static final String TAB_PILGRIM = "pilgrim";
    public static final String TAB_MY_PA = "my_pa";

    @Nullable private DrawerLayout drawerLayout;
    @Nullable private View layoutSidebar;
    private View layoutHeader;
    private View layoutComposer;
    private View layoutPilgrimWorkspace;
    private View layoutMyPaWorkspace;
    private TextView tabModePilgrim;
    private TextView tabModeMyPa;
    @Nullable private TextView tvHeaderBadge;
    @Nullable private AgentAssistantController controller;
    @Nullable private AgentSidebarController sidebarController;
    @Nullable private MyPaWorkspaceController myPaController;

    @Nullable
    AgentAssistantController getAgentController() {
        return controller;
    }
    @Nullable private OnBackPressedCallback drawerBackCallback;

    private String activeTab = TAB_PILGRIM;
    private int pendingProposalsCount = 0;
    private String lastMyPaBadge = "待配对";
    private int lastSysTop = 0;
    private int lastSysBottom = 0;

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

        drawerLayout = findViewById(R.id.drawerAgentAssistant);
        layoutSidebar = findViewById(R.id.layoutAgentSidebar);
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
        reserveHeaderActionClearance();

        drawerBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout != null && (drawerLayout.isDrawerOpen(GravityCompat.START)
                        || drawerLayout.isDrawerVisible(GravityCompat.START))) {
                    closeDrawer();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, drawerBackCallback);

        if (drawerLayout != null) {
            drawerLayout.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
                @Override
                public void onDrawerSlide(@NonNull View drawerView, float slideOffset) {
                    if (drawerBackCallback != null && slideOffset > 0f) {
                        drawerBackCallback.setEnabled(true);
                    }
                }

                @Override
                public void onDrawerOpened(@NonNull View drawerView) {
                    if (drawerBackCallback != null) {
                        drawerBackCallback.setEnabled(true);
                    }
                    refreshSidebar();
                }

                @Override
                public void onDrawerClosed(@NonNull View drawerView) {
                    if (drawerBackCallback != null) {
                        drawerBackCallback.setEnabled(false);
                    }
                }

                @Override
                public void onDrawerStateChanged(int newState) {
                    if (newState == DrawerLayout.STATE_IDLE && drawerBackCallback != null && drawerLayout != null) {
                        drawerBackCallback.setEnabled(drawerLayout.isDrawerOpen(GravityCompat.START));
                    }
                }
            });
        }

        View btnSidebar = findViewById(R.id.btnAgentSidebar);
        if (btnSidebar != null) {
            UiMotionHelper.attachSpringPress(btnSidebar);
            btnSidebar.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                openDrawer();
            });
        }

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

                    @Override
                    public void onSidebarStateChanged() {
                        refreshSidebar();
                    }
                }
        );

        if (layoutSidebar != null) {
            sidebarController = new AgentSidebarController(
                    this,
                    layoutSidebar,
                    controller.getSessionStore(),
                    new TourAuthSession(this),
                    new AgentSidebarController.SidebarCallbacks() {
                        @Override
                        public void onNewChat(@NonNull String projectId) {
                            selectTab(TAB_PILGRIM);
                            if (controller != null) {
                                controller.startNewChatFromSidebar(projectId);
                            }
                            closeDrawer();
                        }

                        @Override
                        public void onSelectSession(@NonNull AgentSessionStore.SavedSession session) {
                            selectTab(TAB_PILGRIM);
                            if (controller != null) {
                                controller.restoreSessionFromSidebar(session);
                            }
                            closeDrawer();
                        }

                        @Override
                        public void onActiveSessionMutated(@Nullable AgentSessionStore.SavedSession updatedOrNull) {
                            if (controller != null) {
                                controller.handleActiveSessionMutatedFromSidebar(updatedOrNull);
                            }
                            refreshSidebar();
                        }

                        @Override
                        public void onOpenWorkCandidates() {
                            closeDrawer();
                            selectTab(TAB_PILGRIM);
                            if (controller != null) {
                                controller.openWorkCandidatesSheet();
                            }
                        }

                        @Override
                        public void onOpenLayeredGuide() {
                            closeDrawer();
                            selectTab(TAB_PILGRIM);
                            if (controller != null) {
                                controller.openLayeredGuideSheet();
                            }
                        }

                        @Override
                        public void onOpenRouteDrafts() {
                            closeDrawer();
                            selectTab(TAB_PILGRIM);
                            if (controller != null) {
                                controller.openRouteDraftsSheet();
                            }
                        }

                        @Override
                        public void onOpenInTripAlerts() {
                            closeDrawer();
                            selectTab(TAB_PILGRIM);
                            if (controller != null) {
                                controller.openInTripAlertsSheet();
                            }
                        }

                        @Override
                        public void onSwitchToMyPa() {
                            closeDrawer();
                            selectTab(TAB_MY_PA);
                        }

                        @Override
                        public void onOpenSettings() {
                            closeDrawer();
                            startActivity(new Intent(AgentAssistantActivity.this, AgentSettingsActivity.class));
                        }

                        @Override
                        public void onRequestCloseDrawer() {
                            closeDrawer();
                        }
                    }
            );
        }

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

        View insetsTarget = drawerLayout != null ? drawerLayout : root;
        applyWindowInsets(insetsTarget);

        String requestedTab = getIntent() == null ? TAB_PILGRIM : getIntent().getStringExtra(EXTRA_INITIAL_TAB);
        selectTab(TAB_MY_PA.equals(requestedTab) ? TAB_MY_PA : TAB_PILGRIM);
        refreshSidebar();

        ViewCompat.requestApplyInsets(insetsTarget);
    }

    private void reserveHeaderActionClearance() {
        int endReservePx = Math.round(88f * getResources().getDisplayMetrics().density);
        View titleView = layoutHeader.findViewById(R.id.tvSecondaryHeaderTitle);
        if (titleView != null) {
            titleView.setPaddingRelative(
                    titleView.getPaddingStart(),
                    titleView.getPaddingTop(),
                    endReservePx,
                    titleView.getPaddingBottom()
            );
        }
        View subView = layoutHeader.findViewById(R.id.tvSecondaryHeaderSubtitle);
        if (subView != null) {
            subView.setPaddingRelative(
                    subView.getPaddingStart(),
                    subView.getPaddingTop(),
                    endReservePx,
                    subView.getPaddingBottom()
            );
        }
    }

    public void openDrawer() {
        refreshSidebar();
        if (drawerLayout == null) {
            return;
        }
        if (drawerBackCallback != null) {
            drawerBackCallback.setEnabled(true);
        }
        if (!ValueAnimator.areAnimatorsEnabled()) {
            drawerLayout.openDrawer(GravityCompat.START, false);
        } else {
            drawerLayout.openDrawer(GravityCompat.START);
        }
    }

    public void closeDrawer() {
        if (drawerLayout == null) {
            return;
        }
        if (!drawerLayout.isDrawerOpen(GravityCompat.START)
                && !drawerLayout.isDrawerVisible(GravityCompat.START)) {
            if (drawerBackCallback != null) {
                drawerBackCallback.setEnabled(false);
            }
            return;
        }
        if (!ValueAnimator.areAnimatorsEnabled()) {
            drawerLayout.closeDrawer(GravityCompat.START, false);
            if (drawerBackCallback != null) {
                drawerBackCallback.setEnabled(false);
            }
        } else {
            drawerLayout.closeDrawer(GravityCompat.START);
        }
    }

    public void refreshSidebar() {
        if (sidebarController == null || controller == null) {
            return;
        }
        sidebarController.refresh(
                controller.getActiveSessionId(),
                controller.buildSidebarToolBadges()
        );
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
        reserveHeaderActionClearance();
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
        if (sidebarController != null) {
            sidebarController.applyThemeAndInsets(lastSysTop, lastSysBottom);
        }
        refreshSidebar();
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
        sidebarController = null;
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
            lastSysTop = sys.top;
            lastSysBottom = sys.bottom;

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
            if (sidebarController != null) {
                sidebarController.applyThemeAndInsets(sys.top, sys.bottom);
            }
            return insets;
        });
    }
}
