package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.IBinder;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.ImageViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Codex-inspired spacious, calm left sidebar drawer controller for the Pilgrimage Assistant.
 * Manages custom pilgrimage projects as a collapsible folder tree, recent/unassigned sessions,
 * live search, filter cycling, pilgrimage quick tools with live badges, and footer navigation.
 */
public final class AgentSidebarController {

    public interface SidebarCallbacks {
        void onNewChat(@NonNull String projectId);

        void onSelectSession(@NonNull AgentSessionStore.SavedSession session);

        void onActiveSessionMutated(@Nullable AgentSessionStore.SavedSession updatedOrNull);

        void onOpenWorkCandidates();

        void onOpenLayeredGuide();

        void onOpenRouteDrafts();

        void onOpenInTripAlerts();

        void onSwitchToMyPa();

        void onOpenSettings();

        void onRequestCloseDrawer();
    }

    public static final class ToolBadges {
        @NonNull public final String workLabel;
        @NonNull public final String guideLabel;
        @NonNull public final String draftsBadge;
        public final boolean draftsHighlighted;
        @NonNull public final String inTripBadge;
        public final boolean inTripActive;

        public ToolBadges(
                @Nullable String workLabel,
                @Nullable String guideLabel,
                @Nullable String draftsBadge,
                boolean draftsHighlighted,
                @Nullable String inTripBadge,
                boolean inTripActive
        ) {
            this.workLabel = safeText(workLabel);
            this.guideLabel = safeText(guideLabel);
            this.draftsBadge = safeText(draftsBadge);
            this.draftsHighlighted = draftsHighlighted;
            this.inTripBadge = safeText(inTripBadge);
            this.inTripActive = inTripActive;
        }

        @NonNull
        public static ToolBadges empty() {
            return new ToolBadges("", "", "", false, "", false);
        }
    }

    private enum FilterMode {
        ALL,
        PINNED,
        UNASSIGNED
    }

    private interface ProjectCreatedCallback {
        void onProjectCreated(@NonNull AgentSessionStore.AgentProject project);
    }

    private final Activity activity;
    private final View sidebarRoot;
    private final AgentSessionStore sessionStore;
    private final TourAuthSession authSession;
    private final SidebarCallbacks callbacks;

    // Header & search
    private final View layoutSidebarHeader;
    private final TextView tvSidebarBrand;
    private final ImageView btnSidebarFilter;
    private final ImageView btnSidebarSearch;
    private final View layoutSidebarSearchWrap;
    private final ImageView ivSidebarSearchIcon;
    private final EditText etSidebarSearch;
    private final TextView btnSidebarSearchClear;

    // Primary new chat row
    private final View btnSidebarNewChat;
    private final ImageView ivSidebarNewChatIcon;
    private final TextView tvSidebarNewChatLabel;

    // Projects & unassigned sections
    private final View layoutSidebarProjectsHeader;
    private final TextView tvSidebarProjectsHeader;
    private final TextView btnSidebarCreateProject;
    private final LinearLayout layoutSidebarProjectsTree;
    private final TextView tvSidebarUnassignedHeader;
    private final LinearLayout layoutSidebarUnassignedList;
    private final TextView tvSidebarEmptyHint;

    // Pilgrimage tools section
    private final View viewSidebarToolsDivider;
    private final TextView tvSidebarToolsHeader;
    private final View rowSidebarWorkCandidates;
    private final ImageView ivSidebarWorkIcon;
    private final TextView tvSidebarWorkTitle;
    private final TextView tvSidebarWorkBadge;
    private final View rowSidebarLayeredGuide;
    private final ImageView ivSidebarGuideIcon;
    private final TextView tvSidebarGuideTitle;
    private final TextView tvSidebarGuideBadge;
    private final View rowSidebarRouteDrafts;
    private final ImageView ivSidebarDraftsIcon;
    private final TextView tvSidebarDraftsTitle;
    private final TextView tvSidebarDraftsBadge;
    private final View rowSidebarInTripMode;
    private final ImageView ivSidebarInTripIcon;
    private final TextView tvSidebarInTripTitle;
    private final TextView tvSidebarInTripBadge;

    // Footer bar
    private final View layoutSidebarFooter;
    private final View viewSidebarFooterDivider;
    @Nullable private final View layoutSidebarModelRow;
    @Nullable private final TextView tvSidebarModelDot;
    @Nullable private final TextView tvSidebarActiveModel;
    @Nullable private final TextView tvSidebarModelSwitchHint;
    private final TextView btnSidebarSwitchMyPa;
    private final TextView btnSidebarSettings;
    private final AgentModelSettings modelSettings;

    // Dynamic UI state
    private final Set<String> collapsedProjectIds = new HashSet<>();
    private FilterMode filterMode = FilterMode.ALL;
    @NonNull private String searchQuery = "";
    @NonNull private String activeSessionId = "";
    @NonNull private ToolBadges latestBadges = ToolBadges.empty();
    private int lastTopInset = 0;
    private int lastBottomInset = 0;
    @NonNull private AppThemeStyler.Palette palette;

    public AgentSidebarController(
            @NonNull Activity activity,
            @NonNull View sidebarRoot,
            @NonNull AgentSessionStore sessionStore,
            @NonNull TourAuthSession authSession,
            @NonNull SidebarCallbacks callbacks
    ) {
        this.activity = activity;
        this.sidebarRoot = sidebarRoot;
        this.sessionStore = sessionStore;
        this.authSession = authSession;
        this.callbacks = callbacks;
        this.palette = AppThemeStyler.resolvePalette(activity);

        this.layoutSidebarHeader = sidebarRoot.findViewById(R.id.layoutSidebarHeader);
        this.tvSidebarBrand = sidebarRoot.findViewById(R.id.tvSidebarBrand);
        this.btnSidebarFilter = sidebarRoot.findViewById(R.id.btnSidebarFilter);
        this.btnSidebarSearch = sidebarRoot.findViewById(R.id.btnSidebarSearch);
        this.layoutSidebarSearchWrap = sidebarRoot.findViewById(R.id.layoutSidebarSearchWrap);
        this.ivSidebarSearchIcon = sidebarRoot.findViewById(R.id.ivSidebarSearchIcon);
        this.etSidebarSearch = sidebarRoot.findViewById(R.id.etSidebarSearch);
        this.btnSidebarSearchClear = sidebarRoot.findViewById(R.id.btnSidebarSearchClear);

        this.btnSidebarNewChat = sidebarRoot.findViewById(R.id.btnSidebarNewChat);
        this.ivSidebarNewChatIcon = sidebarRoot.findViewById(R.id.ivSidebarNewChatIcon);
        this.tvSidebarNewChatLabel = sidebarRoot.findViewById(R.id.tvSidebarNewChatLabel);

        this.layoutSidebarProjectsHeader = sidebarRoot.findViewById(R.id.layoutSidebarProjectsHeader);
        this.tvSidebarProjectsHeader = sidebarRoot.findViewById(R.id.tvSidebarProjectsHeader);
        this.btnSidebarCreateProject = sidebarRoot.findViewById(R.id.btnSidebarCreateProject);
        this.layoutSidebarProjectsTree = sidebarRoot.findViewById(R.id.layoutSidebarProjectsTree);
        this.tvSidebarUnassignedHeader = sidebarRoot.findViewById(R.id.tvSidebarUnassignedHeader);
        this.layoutSidebarUnassignedList = sidebarRoot.findViewById(R.id.layoutSidebarUnassignedList);
        this.tvSidebarEmptyHint = sidebarRoot.findViewById(R.id.tvSidebarEmptyHint);

        this.viewSidebarToolsDivider = sidebarRoot.findViewById(R.id.viewSidebarToolsDivider);
        this.tvSidebarToolsHeader = sidebarRoot.findViewById(R.id.tvSidebarToolsHeader);
        this.rowSidebarWorkCandidates = sidebarRoot.findViewById(R.id.rowSidebarWorkCandidates);
        this.ivSidebarWorkIcon = sidebarRoot.findViewById(R.id.ivSidebarWorkIcon);
        this.tvSidebarWorkTitle = sidebarRoot.findViewById(R.id.tvSidebarWorkTitle);
        this.tvSidebarWorkBadge = sidebarRoot.findViewById(R.id.tvSidebarWorkBadge);
        this.rowSidebarLayeredGuide = sidebarRoot.findViewById(R.id.rowSidebarLayeredGuide);
        this.ivSidebarGuideIcon = sidebarRoot.findViewById(R.id.ivSidebarGuideIcon);
        this.tvSidebarGuideTitle = sidebarRoot.findViewById(R.id.tvSidebarGuideTitle);
        this.tvSidebarGuideBadge = sidebarRoot.findViewById(R.id.tvSidebarGuideBadge);
        this.rowSidebarRouteDrafts = sidebarRoot.findViewById(R.id.rowSidebarRouteDrafts);
        this.ivSidebarDraftsIcon = sidebarRoot.findViewById(R.id.ivSidebarDraftsIcon);
        this.tvSidebarDraftsTitle = sidebarRoot.findViewById(R.id.tvSidebarDraftsTitle);
        this.tvSidebarDraftsBadge = sidebarRoot.findViewById(R.id.tvSidebarDraftsBadge);
        this.rowSidebarInTripMode = sidebarRoot.findViewById(R.id.rowSidebarInTripMode);
        this.ivSidebarInTripIcon = sidebarRoot.findViewById(R.id.ivSidebarInTripIcon);
        this.tvSidebarInTripTitle = sidebarRoot.findViewById(R.id.tvSidebarInTripTitle);
        this.tvSidebarInTripBadge = sidebarRoot.findViewById(R.id.tvSidebarInTripBadge);

        this.layoutSidebarFooter = sidebarRoot.findViewById(R.id.layoutSidebarFooter);
        this.viewSidebarFooterDivider = sidebarRoot.findViewById(R.id.viewSidebarFooterDivider);
        this.layoutSidebarModelRow = sidebarRoot.findViewById(R.id.layoutSidebarModelRow);
        this.tvSidebarModelDot = sidebarRoot.findViewById(R.id.tvSidebarModelDot);
        this.tvSidebarActiveModel = sidebarRoot.findViewById(R.id.tvSidebarActiveModel);
        this.tvSidebarModelSwitchHint = sidebarRoot.findViewById(R.id.tvSidebarModelSwitchHint);
        this.btnSidebarSwitchMyPa = sidebarRoot.findViewById(R.id.btnSidebarSwitchMyPa);
        this.btnSidebarSettings = sidebarRoot.findViewById(R.id.btnSidebarSettings);
        this.modelSettings = new AgentModelSettings(activity);

        bindStaticListeners();
        applyThemeAndInsets(0, 0);
    }

    public void applyThemeAndInsets(int topInset, int bottomInset) {
        this.lastTopInset = Math.max(0, topInset);
        this.lastBottomInset = Math.max(0, bottomInset);
        this.palette = AppThemeStyler.resolvePalette(activity);

        sidebarRoot.setBackgroundColor(palette.surface);

        layoutSidebarHeader.setPadding(
                dp(16),
                this.lastTopInset + dp(12),
                dp(10),
                dp(8)
        );
        layoutSidebarFooter.setPadding(
                0,
                0,
                0,
                this.lastBottomInset + dp(12)
        );

        tvSidebarBrand.setTextColor(palette.textPrimary);
        styleHeaderButtons();

        // Search box styling
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setShape(GradientDrawable.RECTANGLE);
        searchBg.setCornerRadius(dp(12));
        searchBg.setColor(palette.surfaceElevated);
        searchBg.setStroke(Math.max(1, dp(1)), palette.stroke);
        layoutSidebarSearchWrap.setBackground(searchBg);
        tintImage(ivSidebarSearchIcon, palette.textSecondary);
        etSidebarSearch.setTextColor(palette.textPrimary);
        etSidebarSearch.setHintTextColor(palette.textSecondary);
        btnSidebarSearchClear.setTextColor(palette.textSecondary);

        // New chat row
        tintImage(ivSidebarNewChatIcon, palette.textPrimary);
        tvSidebarNewChatLabel.setTextColor(palette.textPrimary);

        // Section headers & empty hint
        tvSidebarProjectsHeader.setTextColor(palette.textSecondary);
        btnSidebarCreateProject.setTextColor(palette.primary);
        tvSidebarUnassignedHeader.setTextColor(palette.textSecondary);
        tvSidebarEmptyHint.setTextColor(palette.textSecondary);

        // Dividers
        int hairlineColor = withAlpha(palette.stroke, palette.isDark ? 125 : 155);
        viewSidebarToolsDivider.setBackgroundColor(hairlineColor);
        viewSidebarFooterDivider.setBackgroundColor(hairlineColor);

        // Tools section
        tvSidebarToolsHeader.setTextColor(palette.textSecondary);
        tintImage(ivSidebarWorkIcon, palette.textSecondary);
        tvSidebarWorkTitle.setTextColor(palette.textPrimary);
        tintImage(ivSidebarGuideIcon, palette.textSecondary);
        tvSidebarGuideTitle.setTextColor(palette.textPrimary);
        tintImage(ivSidebarDraftsIcon, palette.textSecondary);
        tvSidebarDraftsTitle.setTextColor(palette.textPrimary);
        tintImage(ivSidebarInTripIcon, palette.textSecondary);
        tvSidebarInTripTitle.setTextColor(palette.textPrimary);

        // Footer compact buttons (de-emphasize duplicate My PA tab, highlight Settings)
        styleFooterButton(btnSidebarSwitchMyPa, false);
        styleFooterButton(btnSidebarSettings, true);
        renderFooterModelSummary();

        renderToolBadges();
        renderSessionTree();
    }

    public void refresh(@Nullable String activeSessionId, @NonNull ToolBadges badges) {
        this.activeSessionId = safeText(activeSessionId);
        this.latestBadges = badges;
        this.palette = AppThemeStyler.resolvePalette(activity);
        styleHeaderButtons();
        renderFooterModelSummary();
        renderToolBadges();
        renderSessionTree();
    }

    private void renderFooterModelSummary() {
        if (layoutSidebarModelRow == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(11));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(1)), palette.stroke);
        layoutSidebarModelRow.setBackground(bg);
        if (tvSidebarModelDot != null) {
            tvSidebarModelDot.setTextColor(palette.primary);
        }
        if (tvSidebarModelSwitchHint != null) {
            tvSidebarModelSwitchHint.setTextColor(palette.textSecondary);
        }
        if (tvSidebarActiveModel != null) {
            AgentModelSettings.ResolvedEndpoint ep = modelSettings.resolveEffectiveDirectEndpoint();
            String modelName = ep == null ? "巡礼服务端" : ep.displayLabel;
            String effort = AgentModelSettings.effortLabelForIndex(modelSettings.getReasoningEffortIndex());
            tvSidebarActiveModel.setText(modelName + " · " + effort);
            tvSidebarActiveModel.setTextColor(palette.textPrimary);
        }
    }

    // =========================================================================
    // Static Listener Wiring
    // =========================================================================

    private void bindStaticListeners() {
        btnSidebarFilter.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            cycleFilterMode();
        });

        btnSidebarSearch.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            toggleSearchBar();
        });

        btnSidebarSearchClear.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            etSidebarSearch.setText("");
        });

        etSidebarSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                searchQuery = s == null ? "" : s.toString().trim();
                btnSidebarSearchClear.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                renderSessionTree();
            }
        });

        btnSidebarNewChat.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            hideKeyboard();
            callbacks.onRequestCloseDrawer();
            callbacks.onNewChat("");
        });

        btnSidebarCreateProject.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            showCreateProjectSheet(false, created -> {
                collapsedProjectIds.remove(created.id);
                renderSessionTree();
                Toast.makeText(activity, "已新建项目：「" + created.name + "」", Toast.LENGTH_SHORT).show();
            });
        });

        rowSidebarWorkCandidates.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            hideKeyboard();
            callbacks.onRequestCloseDrawer();
            callbacks.onOpenWorkCandidates();
        });

        rowSidebarLayeredGuide.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            hideKeyboard();
            callbacks.onRequestCloseDrawer();
            callbacks.onOpenLayeredGuide();
        });

        rowSidebarRouteDrafts.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            hideKeyboard();
            callbacks.onRequestCloseDrawer();
            callbacks.onOpenRouteDrafts();
        });

        rowSidebarInTripMode.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            hideKeyboard();
            callbacks.onRequestCloseDrawer();
            callbacks.onOpenInTripAlerts();
        });

        if (layoutSidebarModelRow != null) {
            UiMotionHelper.attachSpringPress(layoutSidebarModelRow);
            layoutSidebarModelRow.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideKeyboard();
                callbacks.onRequestCloseDrawer();
                if (activity instanceof AppCompatActivity) {
                    AgentModelPickerSheet.showQuickModelSwitcher((AppCompatActivity) activity, modelSettings, () -> {
                        renderFooterModelSummary();
                        if (activity instanceof AgentAssistantActivity) {
                            AgentAssistantController c = ((AgentAssistantActivity) activity).getAgentController();
                            if (c != null) {
                                c.refreshModelControls();
                            }
                        }
                    });
                } else {
                    callbacks.onOpenSettings();
                }
            });
        }

        UiMotionHelper.attachSpringPress(btnSidebarSwitchMyPa);
        btnSidebarSwitchMyPa.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            hideKeyboard();
            callbacks.onRequestCloseDrawer();
            callbacks.onSwitchToMyPa();
        });

        UiMotionHelper.attachSpringPress(btnSidebarSettings);
        btnSidebarSettings.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            hideKeyboard();
            callbacks.onRequestCloseDrawer();
            callbacks.onOpenSettings();
        });
    }

    private void cycleFilterMode() {
        if (filterMode == FilterMode.ALL) {
            filterMode = FilterMode.PINNED;
            Toast.makeText(activity, "筛选：仅看已置顶对话", Toast.LENGTH_SHORT).show();
        } else if (filterMode == FilterMode.PINNED) {
            filterMode = FilterMode.UNASSIGNED;
            Toast.makeText(activity, "筛选：仅看未归类对话", Toast.LENGTH_SHORT).show();
        } else {
            filterMode = FilterMode.ALL;
            Toast.makeText(activity, "筛选：全部对话", Toast.LENGTH_SHORT).show();
        }
        styleHeaderButtons();
        renderSessionTree();
    }

    private void toggleSearchBar() {
        boolean opening = layoutSidebarSearchWrap.getVisibility() != View.VISIBLE;
        if (opening) {
            layoutSidebarSearchWrap.setVisibility(View.VISIBLE);
            etSidebarSearch.requestFocus();
            showKeyboard(etSidebarSearch);
        } else {
            hideKeyboard();
            if (!searchQuery.isEmpty()) {
                etSidebarSearch.setText("");
            }
            layoutSidebarSearchWrap.setVisibility(View.GONE);
        }
        styleHeaderButtons();
    }

    // =========================================================================
    // Header, Footer & Tool Badge Styling
    // =========================================================================

    private void styleHeaderButtons() {
        boolean filterActive = filterMode != FilterMode.ALL;
        tintImage(btnSidebarFilter, filterActive ? palette.primary : palette.textSecondary);
        if (filterActive) {
            btnSidebarFilter.setBackground(createRoundedRipple(palette.softPrimaryBg, dp(10)));
        } else {
            btnSidebarFilter.setBackground(createRoundedRipple(Color.TRANSPARENT, dp(10)));
        }

        boolean searchOpen = layoutSidebarSearchWrap.getVisibility() == View.VISIBLE;
        tintImage(btnSidebarSearch, searchOpen ? palette.primary : palette.textSecondary);
        if (searchOpen) {
            btnSidebarSearch.setBackground(createRoundedRipple(palette.softPrimaryBg, dp(10)));
        } else {
            btnSidebarSearch.setBackground(createRoundedRipple(Color.TRANSPARENT, dp(10)));
        }
    }

    private void styleFooterButton(@NonNull TextView btn, boolean accentStyle) {
        int fill = accentStyle ? palette.softPrimaryBg : palette.surfaceElevated;
        int stroke = accentStyle
                ? withAlpha(palette.primary, palette.isDark ? 95 : 58)
                : palette.stroke;
        int textColor = accentStyle ? palette.primary : palette.textPrimary;

        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(dp(11));
        shape.setColor(fill);
        shape.setStroke(Math.max(1, dp(1)), stroke);

        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(dp(11));
        mask.setColor(Color.WHITE);

        int rippleColor = withAlpha(palette.primary, palette.isDark ? 55 : 32);
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleColor), shape, mask));
        btn.setTextColor(textColor);
    }

    private void renderToolBadges() {
        applyToolBadge(
                tvSidebarWorkBadge,
                latestBadges.workLabel,
                palette.surfaceElevated,
                palette.stroke,
                palette.textSecondary
        );
        applyToolBadge(
                tvSidebarGuideBadge,
                latestBadges.guideLabel,
                palette.surfaceElevated,
                palette.stroke,
                palette.textSecondary
        );

        if (latestBadges.draftsHighlighted) {
            applyToolBadge(
                    tvSidebarDraftsBadge,
                    latestBadges.draftsBadge,
                    palette.softPrimaryBg,
                    withAlpha(palette.primary, palette.isDark ? 105 : 70),
                    palette.primary
            );
        } else {
            applyToolBadge(
                    tvSidebarDraftsBadge,
                    latestBadges.draftsBadge,
                    palette.surfaceElevated,
                    palette.stroke,
                    palette.textSecondary
            );
        }

        if (latestBadges.inTripActive) {
            int activeBg = palette.isDark ? 0xFF143127 : 0xFFE3F9F0;
            int activeStroke = palette.isDark ? 0xFF1F634D : 0xFFA7F3D0;
            int activeFg = palette.isDark ? 0xFF34D399 : 0xFF047857;
            applyToolBadge(tvSidebarInTripBadge, latestBadges.inTripBadge, activeBg, activeStroke, activeFg);
            tintImage(ivSidebarInTripIcon, activeFg);
        } else {
            applyToolBadge(
                    tvSidebarInTripBadge,
                    latestBadges.inTripBadge,
                    palette.surfaceElevated,
                    palette.stroke,
                    palette.textSecondary
            );
            tintImage(ivSidebarInTripIcon, palette.textSecondary);
        }
    }

    private void applyToolBadge(
            @NonNull TextView badgeView,
            @NonNull String label,
            int bgColor,
            int strokeColor,
            int textColor
    ) {
        if (label.isEmpty()) {
            badgeView.setVisibility(View.GONE);
            return;
        }
        badgeView.setVisibility(View.VISIBLE);
        badgeView.setText(label);
        badgeView.setTextColor(textColor);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(1)), strokeColor);
        badgeView.setBackground(bg);
    }

    // =========================================================================
    // Codex-Style Folder Tree & Unassigned Sessions Renderer
    // =========================================================================

    private void renderSessionTree() {
        if (isActivityUnavailable()) {
            return;
        }
        String appUserId = currentAppUserId();
        List<AgentSessionStore.AgentProject> projects = sessionStore.listProjects(appUserId);
        List<AgentSessionStore.SavedSession> matchingSessions =
                sessionStore.filterSessions(appUserId, null, searchQuery);

        Map<String, AgentSessionStore.AgentProject> projectById = new HashMap<>();
        for (AgentSessionStore.AgentProject p : projects) {
            projectById.put(p.id, p);
        }

        // Group sessions according to active FilterMode
        Map<String, List<AgentSessionStore.SavedSession>> sessionsByProject = new HashMap<>();
        List<AgentSessionStore.SavedSession> unassignedSessions = new ArrayList<>();
        for (AgentSessionStore.SavedSession session : matchingSessions) {
            if (filterMode == FilterMode.PINNED && !session.pinned) {
                continue;
            }
            boolean belongsToKnownProject = !session.projectId.isEmpty()
                    && projectById.containsKey(session.projectId);
            if (filterMode == FilterMode.UNASSIGNED && belongsToKnownProject) {
                continue;
            }
            if (belongsToKnownProject) {
                List<AgentSessionStore.SavedSession> bucket = sessionsByProject.get(session.projectId);
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    sessionsByProject.put(session.projectId, bucket);
                }
                bucket.add(session);
            } else {
                unassignedSessions.add(session);
            }
        }

        boolean hasSearch = !searchQuery.isEmpty();
        String normQuery = searchQuery.toLowerCase(Locale.ROOT);
        String todayPrefix = new SimpleDateFormat("MM-dd", Locale.getDefault()).format(new Date());

        // ---- Section 1: Projects Tree ----
        layoutSidebarProjectsTree.removeAllViews();
        int renderedProjectCount = 0;
        int renderedProjectSessionCount = 0;

        if (filterMode == FilterMode.UNASSIGNED) {
            layoutSidebarProjectsHeader.setVisibility(View.GONE);
            layoutSidebarProjectsTree.setVisibility(View.GONE);
        } else {
            layoutSidebarProjectsHeader.setVisibility(View.VISIBLE);
            layoutSidebarProjectsTree.setVisibility(View.VISIBLE);

            for (AgentSessionStore.AgentProject project : projects) {
                List<AgentSessionStore.SavedSession> projectSessions = sessionsByProject.get(project.id);
                if (projectSessions == null) {
                    projectSessions = new ArrayList<>();
                }
                boolean nameMatchesSearch = hasSearch
                        && project.name.toLowerCase(Locale.ROOT).contains(normQuery);

                // While searching or viewing pinned-only, hide unrelated empty projects to keep results crisp
                if (hasSearch && projectSessions.isEmpty() && !nameMatchesSearch) {
                    continue;
                }
                if (filterMode == FilterMode.PINNED && projectSessions.isEmpty()) {
                    continue;
                }

                renderedProjectCount++;
                boolean expanded = hasSearch || !collapsedProjectIds.contains(project.id);
                View folderRow = buildProjectFolderRow(project, projectSessions.size(), expanded);
                layoutSidebarProjectsTree.addView(folderRow);

                if (expanded) {
                    if (projectSessions.isEmpty()) {
                        layoutSidebarProjectsTree.addView(buildEmptyProjectChildHint(project));
                    } else {
                        for (AgentSessionStore.SavedSession session : projectSessions) {
                            renderedProjectSessionCount++;
                            layoutSidebarProjectsTree.addView(
                                    buildSessionRow(session, project, true, todayPrefix)
                            );
                        }
                    }
                }
            }

            if (renderedProjectCount == 0 && !hasSearch && filterMode == FilterMode.ALL) {
                TextView hint = new TextView(activity);
                hint.setText("按作品或行程归类对话");
                hint.setTextColor(withAlpha(palette.textSecondary, 185));
                hint.setTextSize(12.5f);
                hint.setPadding(dp(8), dp(4), dp(8), dp(6));
                layoutSidebarProjectsTree.addView(hint);
            }
        }

        // ---- Section 2: Unassigned / Recent Conversations ----
        layoutSidebarUnassignedList.removeAllViews();
        if (filterMode == FilterMode.PINNED) {
            tvSidebarUnassignedHeader.setText(renderedProjectCount > 0 ? "未归类对话 · 已置顶" : "已置顶对话");
        } else if (filterMode == FilterMode.UNASSIGNED) {
            tvSidebarUnassignedHeader.setText("未归类对话");
        } else {
            tvSidebarUnassignedHeader.setText(projects.isEmpty() ? "近期对话" : "未归类对话");
        }

        for (AgentSessionStore.SavedSession session : unassignedSessions) {
            layoutSidebarUnassignedList.addView(
                    buildSessionRow(session, null, false, todayPrefix)
            );
        }

        // Empty hint handling
        int totalVisibleSessions = renderedProjectSessionCount + unassignedSessions.size();
        if (totalVisibleSessions == 0 && renderedProjectCount == 0) {
            tvSidebarEmptyHint.setVisibility(View.VISIBLE);
            if (hasSearch) {
                tvSidebarEmptyHint.setText("没有找到匹配的历史对话或项目，换个关键词试试。");
            } else if (filterMode == FilterMode.PINNED) {
                tvSidebarEmptyHint.setText("还没有置顶对话，长按任意对话即可设为置顶。");
            } else if (filterMode == FilterMode.UNASSIGNED) {
                tvSidebarEmptyHint.setText("当前所有历史对话都已归入项目。");
            } else {
                tvSidebarEmptyHint.setText("还没有保存的历史对话，发送第一条消息后会自动记录在这里。");
            }
        } else if (unassignedSessions.isEmpty() && filterMode == FilterMode.UNASSIGNED) {
            tvSidebarEmptyHint.setVisibility(View.VISIBLE);
            tvSidebarEmptyHint.setText(hasSearch ? "未归类对话中没有匹配项。" : "暂无未归类对话。");
        } else if (unassignedSessions.isEmpty() && renderedProjectCount > 0 && !hasSearch) {
            tvSidebarEmptyHint.setVisibility(View.VISIBLE);
            tvSidebarEmptyHint.setText("暂无未归类对话");
        } else {
            tvSidebarEmptyHint.setVisibility(View.GONE);
        }
    }

    @NonNull
    private View buildProjectFolderRow(
            @NonNull AgentSessionStore.AgentProject project,
            int sessionCount,
            boolean expanded
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(dp(40));
        row.setPadding(dp(8), dp(6), dp(2), dp(6));
        row.setBackground(createRoundedRipple(Color.TRANSPARENT, dp(10)));

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(2);
        row.setLayoutParams(rowLp);

        // Expand/collapse chevron
        ImageView ivChevron = new ImageView(activity);
        ivChevron.setImageResource(R.drawable.ic_chevron_down);
        ivChevron.setRotation(expanded ? 0f : -90f);
        tintImage(ivChevron, withAlpha(palette.textSecondary, 185));
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(14), dp(14));
        chevLp.setMarginEnd(dp(4));
        row.addView(ivChevron, chevLp);

        // Outlined folder icon tinted with project color
        ImageView ivFolder = new ImageView(activity);
        ivFolder.setImageResource(R.drawable.ic_folder_outline);
        tintImage(ivFolder, resolveProjectDisplayColor(project.colorHex, palette));
        LinearLayout.LayoutParams folderLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        folderLp.setMarginEnd(dp(8));
        row.addView(ivFolder, folderLp);

        // Project name (14.5sp)
        TextView tvName = new TextView(activity);
        tvName.setText(project.name);
        tvName.setTextColor(palette.textPrimary);
        tvName.setTextSize(14.5f);
        tvName.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvName.setSingleLine(true);
        tvName.setEllipsize(TextUtils.TruncateAt.END);
        tvName.setIncludeFontPadding(false);
        row.addView(tvName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Subtle session count
        TextView tvCount = new TextView(activity);
        tvCount.setText(String.valueOf(sessionCount));
        tvCount.setTextColor(withAlpha(palette.textSecondary, 180));
        tvCount.setTextSize(12f);
        tvCount.setIncludeFontPadding(false);
        LinearLayout.LayoutParams countLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        countLp.setMarginStart(dp(6));
        countLp.setMarginEnd(dp(2));
        row.addView(tvCount, countLp);

        // Trailing ··· menu trigger
        TextView btnMore = createMoreActionTrigger("管理项目 " + project.name);
        btnMore.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            showProjectActionSheet(project);
        });
        row.addView(btnMore);

        row.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            if (collapsedProjectIds.contains(project.id)) {
                collapsedProjectIds.remove(project.id);
            } else {
                collapsedProjectIds.add(project.id);
            }
            renderSessionTree();
        });
        row.setOnLongClickListener(v -> {
            UiMotionHelper.tick(v);
            showProjectActionSheet(project);
            return true;
        });

        return row;
    }

    @NonNull
    private View buildEmptyProjectChildHint(@NonNull AgentSessionStore.AgentProject project) {
        TextView tv = new TextView(activity);
        tv.setText("暂无对话 · 点此新建");
        tv.setTextColor(withAlpha(palette.textSecondary, 170));
        tv.setTextSize(12.5f);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setPadding(dp(30), dp(7), dp(10), dp(7));
        tv.setBackground(createRoundedRipple(Color.TRANSPARENT, dp(10)));
        tv.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            hideKeyboard();
            callbacks.onRequestCloseDrawer();
            callbacks.onNewChat(project.id);
        });
        return tv;
    }

    @NonNull
    private View buildSessionRow(
            @NonNull AgentSessionStore.SavedSession session,
            @Nullable AgentSessionStore.AgentProject parentProject,
            boolean indentedUnderProject,
            @NonNull String todayPrefix
    ) {
        boolean isActive = !activeSessionId.isEmpty() && activeSessionId.equals(session.sessionId);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(dp(40));
        row.setPadding(
                indentedUnderProject ? (isActive ? dp(24) : dp(30)) : (isActive ? dp(6) : dp(10)),
                dp(6),
                dp(2),
                dp(6)
        );
        if (isActive) {
            GradientDrawable activeShape = new GradientDrawable();
            activeShape.setShape(GradientDrawable.RECTANGLE);
            activeShape.setCornerRadius(dp(12));
            activeShape.setColor(palette.softPrimaryBg);
            activeShape.setStroke(Math.max(1, dp(1)), withAlpha(palette.primary, palette.isDark ? 95 : 52));
            GradientDrawable mask = new GradientDrawable();
            mask.setShape(GradientDrawable.RECTANGLE);
            mask.setCornerRadius(dp(12));
            mask.setColor(Color.WHITE);
            row.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(withAlpha(palette.primary, palette.isDark ? 55 : 30)),
                    activeShape,
                    mask
            ));
        } else {
            row.setBackground(createRoundedRipple(Color.TRANSPARENT, dp(12)));
        }

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(2);
        row.setLayoutParams(rowLp);

        // Crisp brand-color left accent pill on active session
        if (isActive) {
            View accentBar = new View(activity);
            GradientDrawable barBg = new GradientDrawable();
            barBg.setShape(GradientDrawable.RECTANGLE);
            barBg.setCornerRadius(dp(2));
            barBg.setColor(palette.primary);
            accentBar.setBackground(barBg);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(dp(3), dp(18));
            barLp.setMarginEnd(dp(7));
            row.addView(accentBar, barLp);
        }

        // Subtle pin dot when pinned
        if (session.pinned) {
            View pinDot = new View(activity);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(amberAccentColor(palette));
            pinDot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(6), dp(6));
            dotLp.setMarginEnd(dp(7));
            row.addView(pinDot, dotLp);
        }

        // Single-line ellipsized title (14sp)
        TextView tvTitle = new TextView(activity);
        String displayTitle = session.title.isEmpty()
                ? AgentSessionStore.DEFAULT_SESSION_TITLE
                : session.title;
        tvTitle.setText(displayTitle);
        tvTitle.setTextColor(isActive ? palette.primary : palette.textBody);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(isActive
                ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                : Typeface.DEFAULT);
        tvTitle.setSingleLine(true);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        tvTitle.setIncludeFontPadding(false);
        row.addView(tvTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Subtle trailing clock + compact time
        String compactTime = formatCompactSessionTime(session.updatedAtIso, todayPrefix);
        if (!compactTime.isEmpty()) {
            ImageView ivClock = new ImageView(activity);
            ivClock.setImageResource(R.drawable.ic_clock_mini);
            tintImage(ivClock, withAlpha(isActive ? palette.primary : palette.textSecondary, 165));
            LinearLayout.LayoutParams clockLp = new LinearLayout.LayoutParams(dp(12), dp(12));
            clockLp.setMarginStart(dp(6));
            clockLp.setMarginEnd(dp(3));
            row.addView(ivClock, clockLp);

            TextView tvTime = new TextView(activity);
            tvTime.setText(compactTime);
            tvTime.setTextColor(withAlpha(isActive ? palette.primary : palette.textSecondary, 185));
            tvTime.setTextSize(11f);
            tvTime.setSingleLine(true);
            tvTime.setIncludeFontPadding(false);
            row.addView(tvTime);
        }

        // Trailing ··· menu button
        TextView btnMore = createMoreActionTrigger("对话选项 " + displayTitle);
        btnMore.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            showSessionActionSheet(session, parentProject);
        });
        row.addView(btnMore);

        row.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            hideKeyboard();
            AgentSessionStore.SavedSession fresh = sessionStore.getSession(currentAppUserId(), session.sessionId);
            callbacks.onRequestCloseDrawer();
            callbacks.onSelectSession(fresh != null ? fresh : session);
        });
        row.setOnLongClickListener(v -> {
            UiMotionHelper.tick(v);
            showSessionActionSheet(session, parentProject);
            return true;
        });

        return row;
    }

    @NonNull
    private TextView createMoreActionTrigger(@NonNull String contentDesc) {
        TextView tv = new TextView(activity);
        tv.setText("···");
        tv.setTextColor(withAlpha(palette.textSecondary, 195));
        tv.setTextSize(13.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setContentDescription(contentDesc);
        tv.setIncludeFontPadding(false);
        tv.setBackground(createRoundedRipple(Color.TRANSPARENT, dp(8)));
        tv.setLayoutParams(new LinearLayout.LayoutParams(dp(30), dp(30)));
        return tv;
    }

    // =========================================================================
    // Project Sheets: Action Menu, Create, Rename, Delete
    // =========================================================================

    private void showProjectActionSheet(@NonNull AgentSessionStore.AgentProject project) {
        if (isActivityUnavailable()) {
            return;
        }
        final AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSheetRoot(
                activePalette,
                project.name,
                "管理这个巡礼项目或直接开启新对话"
        );

        root.addView(createMenuActionRow(
                activePalette,
                "在此项目新建聊天",
                "新对话会自动归入「" + project.name + "」",
                activePalette.primary,
                false,
                v -> {
                    UiMotionHelper.confirm(v);
                    dialog.dismiss();
                    hideKeyboard();
                    callbacks.onRequestCloseDrawer();
                    callbacks.onNewChat(project.id);
                }
        ));

        root.addView(createMenuActionRow(
                activePalette,
                "重命名项目",
                "修改文件夹显示名称",
                activePalette.textPrimary,
                false,
                v -> {
                    UiMotionHelper.tick(v);
                    dialog.dismiss();
                    showRenameProjectSheet(project);
                }
        ));

        root.addView(createMenuActionRow(
                activePalette,
                "删除项目",
                "项目内历史对话将安全移回「未归类对话」，不会被删除",
                dangerTextColor(activePalette),
                true,
                v -> {
                    UiMotionHelper.tick(v);
                    dialog.dismiss();
                    showDeleteProjectConfirmSheet(project);
                }
        ));

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void showCreateProjectSheet(
            boolean forImmediateAssign,
            @NonNull ProjectCreatedCallback callback
    ) {
        if (isActivityUnavailable()) {
            return;
        }
        final AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSheetRoot(
                activePalette,
                forImmediateAssign ? "新建项目并归入对话" : "新建巡礼项目",
                "按作品、目的地城市或出行计划整理对话"
        );

        root.addView(createFieldLabel(activePalette, "项目名称"));
        final EditText etName = createStyledInput(
                activePalette,
                "例如：京都吹响圣地、秋叶原一日巡礼",
                "",
                AgentSessionStore.MAX_PROJECT_NAME_LENGTH
        );
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = dp(6);
        nameLp.bottomMargin = dp(6);
        root.addView(etName, nameLp);

        final TextView tvNameError = createInlineErrorText(activePalette, dp(10));
        root.addView(tvNameError);
        attachClearErrorWatcher(etName, tvNameError);

        root.addView(createFieldLabel(activePalette, "文件夹标识色"));
        final String[] selectedColorHex = {AgentSessionStore.PROJECT_COLOR_PALETTE.get(0)};
        final LinearLayout colorRow = new LinearLayout(activity);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams colorRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        colorRowLp.topMargin = dp(8);
        colorRowLp.bottomMargin = dp(18);
        colorRow.setLayoutParams(colorRowLp);

        final Runnable[] renderSwatches = new Runnable[1];
        renderSwatches[0] = () -> {
            colorRow.removeAllViews();
            List<String> hexPalette = AgentSessionStore.PROJECT_COLOR_PALETTE;
            for (int i = 0; i < hexPalette.size(); i++) {
                final String hex = hexPalette.get(i);
                boolean chosen = hex.equalsIgnoreCase(selectedColorHex[0]);
                int colorInt = parseColorHex(hex, activePalette.primary);

                TextView swatch = new TextView(activity);
                swatch.setGravity(Gravity.CENTER);
                swatch.setText(chosen ? "✓" : "");
                swatch.setTextColor(Color.WHITE);
                swatch.setTextSize(14f);
                swatch.setTypeface(null, Typeface.BOLD);

                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(colorInt);
                if (chosen) {
                    circle.setStroke(dp(3), activePalette.textPrimary);
                } else {
                    circle.setStroke(Math.max(1, dp(1)), withAlpha(activePalette.stroke, 180));
                }
                swatch.setBackground(circle);

                LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(38), dp(38));
                if (i < hexPalette.size() - 1) {
                    swLp.setMarginEnd(dp(12));
                }
                UiMotionHelper.attachSpringPress(swatch);
                swatch.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    selectedColorHex[0] = hex;
                    renderSwatches[0].run();
                });
                colorRow.addView(swatch, swLp);
            }
        };
        renderSwatches[0].run();
        root.addView(colorRow);

        LinearLayout btnRow = createButtonsRow();
        MaterialButton btnCancel = createSecondarySheetButton(activePalette, "取消");
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        MaterialButton btnConfirm = createPrimarySheetButton(
                activePalette,
                forImmediateAssign ? "创建并归入" : "创建项目"
        );
        btnConfirm.setOnClickListener(v -> {
            String name = readTrimmed(etName);
            if (name.isEmpty()) {
                tvNameError.setText("请输入项目名称");
                tvNameError.setVisibility(View.VISIBLE);
                UiMotionHelper.shakeError(etName);
                return;
            }
            UiMotionHelper.confirm(v);
            AgentSessionStore.AgentProject created =
                    sessionStore.createProject(currentAppUserId(), name, selectedColorHex[0]);
            dialog.dismiss();
            callback.onProjectCreated(created);
        });
        addDialogButtonsPair(btnRow, btnCancel, btnConfirm);
        root.addView(btnRow);

        configureSoftInputResize(dialog);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void showRenameProjectSheet(@NonNull AgentSessionStore.AgentProject project) {
        if (isActivityUnavailable()) {
            return;
        }
        final AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSheetRoot(
                activePalette,
                "重命名项目",
                "为「" + project.name + "」设置新的名称"
        );

        final EditText etRename = createStyledInput(
                activePalette,
                "输入新的项目名称",
                project.name,
                AgentSessionStore.MAX_PROJECT_NAME_LENGTH
        );
        etRename.setSelection(etRename.getText().length());
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etLp.bottomMargin = dp(6);
        root.addView(etRename, etLp);

        final TextView tvRenameError = createInlineErrorText(activePalette, dp(12));
        root.addView(tvRenameError);
        attachClearErrorWatcher(etRename, tvRenameError);

        LinearLayout btnRow = createButtonsRow();
        MaterialButton btnCancel = createSecondarySheetButton(activePalette, "取消");
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        MaterialButton btnSave = createPrimarySheetButton(activePalette, "保存名称");
        btnSave.setOnClickListener(v -> {
            String newName = readTrimmed(etRename);
            if (newName.isEmpty()) {
                tvRenameError.setText("项目名称不能为空");
                tvRenameError.setVisibility(View.VISIBLE);
                UiMotionHelper.shakeError(etRename);
                return;
            }
            boolean ok = sessionStore.renameProject(currentAppUserId(), project.id, newName);
            if (!ok) {
                tvRenameError.setText("已存在同名项目，请换一个名称");
                tvRenameError.setVisibility(View.VISIBLE);
                UiMotionHelper.shakeError(etRename);
                return;
            }
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            notifyActiveSessionIfPresent();
            renderSessionTree();
            Toast.makeText(activity, "项目已重命名为「" + newName + "」", Toast.LENGTH_SHORT).show();
        });
        addDialogButtonsPair(btnRow, btnCancel, btnSave);
        root.addView(btnRow);

        configureSoftInputResize(dialog);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void showDeleteProjectConfirmSheet(@NonNull AgentSessionStore.AgentProject project) {
        if (isActivityUnavailable()) {
            return;
        }
        final AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSheetRoot(
                activePalette,
                "删除项目「" + project.name + "」？",
                "删除项目后，里面的历史对话会安全移回「未归类对话」，不会被删除。"
        );

        LinearLayout btnRow = createButtonsRow();
        MaterialButton btnCancel = createSecondarySheetButton(activePalette, "取消");
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        MaterialButton btnDelete = createDangerFilledSheetButton("确认删除项目");
        btnDelete.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            boolean removed = sessionStore.deleteProject(currentAppUserId(), project.id);
            dialog.dismiss();
            if (removed) {
                collapsedProjectIds.remove(project.id);
                notifyActiveSessionIfPresent();
                renderSessionTree();
                Toast.makeText(activity, "已删除项目，原对话已移回「未归类对话」", Toast.LENGTH_SHORT).show();
            }
        });
        addDialogButtonsPair(btnRow, btnCancel, btnDelete);
        root.addView(btnRow);

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    // =========================================================================
    // Session Sheets: Action Menu, Assign Project, Rename, Delete
    // =========================================================================

    private void showSessionActionSheet(
            @NonNull AgentSessionStore.SavedSession session,
            @Nullable AgentSessionStore.AgentProject currentProject
    ) {
        if (isActivityUnavailable()) {
            return;
        }
        final AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);

        String displayTitle = session.title.isEmpty()
                ? AgentSessionStore.DEFAULT_SESSION_TITLE
                : session.title;
        String timeStr = PaMobileModels.formatDisplayTime(session.updatedAtIso);
        String projStr = currentProject != null ? ("项目：" + currentProject.name) : "未归类对话";
        String subtitle = timeStr.isEmpty() ? projStr : (projStr + " · 最近更新 " + timeStr);

        final LinearLayout root = createSheetRoot(activePalette, displayTitle, subtitle);
        final boolean isCurrent = !activeSessionId.isEmpty() && activeSessionId.equals(session.sessionId);

        root.addView(createMenuActionRow(
                activePalette,
                "归入 / 移动项目",
                currentProject != null ? ("当前位于「" + currentProject.name + "」") : "整理到专属作品或行程项目",
                activePalette.primary,
                false,
                v -> {
                    UiMotionHelper.tick(v);
                    dialog.dismiss();
                    showAssignProjectSheet(session, isCurrent);
                }
        ));

        root.addView(createMenuActionRow(
                activePalette,
                "重命名",
                "自定义更好记的对话标题",
                activePalette.textPrimary,
                false,
                v -> {
                    UiMotionHelper.tick(v);
                    dialog.dismiss();
                    showRenameSessionSheet(session, isCurrent);
                }
        ));

        root.addView(createMenuActionRow(
                activePalette,
                session.pinned ? "取消置顶" : "置顶对话",
                session.pinned ? "恢复按最近时间排序" : "固定在分组顶部，随时打开",
                session.pinned ? amberAccentColor(activePalette) : activePalette.textPrimary,
                false,
                v -> {
                    UiMotionHelper.confirm(v);
                    dialog.dismiss();
                    String userId = currentAppUserId();
                    if (sessionStore.toggleSessionPinned(userId, session.sessionId)) {
                        if (isCurrent) {
                            AgentSessionStore.SavedSession updated =
                                    sessionStore.getSession(userId, session.sessionId);
                            if (updated != null) {
                                callbacks.onActiveSessionMutated(updated);
                            }
                        }
                        renderSessionTree();
                        Toast.makeText(
                                activity,
                                session.pinned ? "已取消置顶" : "已置顶该对话",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
        ));

        root.addView(createMenuActionRow(
                activePalette,
                "删除对话",
                isCurrent ? "删除后将为你开启新的空白对话" : "永久移除这条历史对话记录",
                dangerTextColor(activePalette),
                true,
                v -> {
                    UiMotionHelper.tick(v);
                    dialog.dismiss();
                    showDeleteSessionConfirmSheet(session, isCurrent);
                }
        ));

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void showAssignProjectSheet(
            @NonNull AgentSessionStore.SavedSession session,
            boolean isCurrentSession
    ) {
        if (isActivityUnavailable()) {
            return;
        }
        final AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSheetRoot(
                activePalette,
                "归入巡礼项目",
                "为「" + session.title + "」选择所属项目文件夹"
        );
        final LinearLayout options = AppThemeStyler.createSheetScrollContainer(activity, root);

        String userId = currentAppUserId();
        List<AgentSessionStore.AgentProject> projects = sessionStore.listProjects(userId);
        for (AgentSessionStore.AgentProject proj : projects) {
            boolean selected = proj.id.equals(session.projectId);
            int projColor = parseColorHex(proj.colorHex, activePalette.primary);
            options.addView(createAssignOptionCard(
                    activePalette,
                    proj.name,
                    selected ? "当前所在项目" : "点击归入此项目",
                    projColor,
                    selected,
                    v -> {
                        UiMotionHelper.confirm(v);
                        sessionStore.assignSessionToProject(userId, session.sessionId, proj.id);
                        collapsedProjectIds.remove(proj.id);
                        dialog.dismiss();
                        if (isCurrentSession) {
                            AgentSessionStore.SavedSession updated =
                                    sessionStore.getSession(userId, session.sessionId);
                            if (updated != null) {
                                callbacks.onActiveSessionMutated(updated);
                            }
                        }
                        renderSessionTree();
                        Toast.makeText(activity, "已归入项目：「" + proj.name + "」", Toast.LENGTH_SHORT).show();
                    }
            ));
        }

        // Move out to unassigned
        boolean isUnassigned = session.projectId.isEmpty();
        options.addView(createAssignOptionCard(
                activePalette,
                "移出项目（未归类）",
                isUnassigned ? "当前为未归类状态" : "保留对话记录，仅移除项目归属",
                null,
                isUnassigned,
                v -> {
                    UiMotionHelper.confirm(v);
                    sessionStore.assignSessionToProject(userId, session.sessionId, "");
                    dialog.dismiss();
                    if (isCurrentSession) {
                        AgentSessionStore.SavedSession updated =
                                sessionStore.getSession(userId, session.sessionId);
                        if (updated != null) {
                            callbacks.onActiveSessionMutated(updated);
                        }
                    }
                    renderSessionTree();
                    Toast.makeText(activity, "已移回「未归类对话」", Toast.LENGTH_SHORT).show();
                }
        ));

        // Create new project and assign immediately
        MaterialButton btnNewAndAssign = createPrimarySheetButton(activePalette, "＋ 新建项目并归入");
        LinearLayout.LayoutParams newLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        newLp.topMargin = dp(8);
        btnNewAndAssign.setLayoutParams(newLp);
        btnNewAndAssign.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
            showCreateProjectSheet(true, created -> {
                sessionStore.assignSessionToProject(userId, session.sessionId, created.id);
                collapsedProjectIds.remove(created.id);
                if (isCurrentSession) {
                    AgentSessionStore.SavedSession updated =
                            sessionStore.getSession(userId, session.sessionId);
                    if (updated != null) {
                        callbacks.onActiveSessionMutated(updated);
                    }
                }
                renderSessionTree();
                Toast.makeText(activity, "已归入新项目：「" + created.name + "」", Toast.LENGTH_SHORT).show();
            });
        });
        root.addView(btnNewAndAssign);

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void showRenameSessionSheet(
            @NonNull AgentSessionStore.SavedSession session,
            boolean isCurrentSession
    ) {
        if (isActivityUnavailable()) {
            return;
        }
        final AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createSheetRoot(
                activePalette,
                "重命名对话",
                "自定义更好记的巡礼会话标题"
        );

        final EditText etTitle = createStyledInput(
                activePalette,
                "输入对话标题",
                session.title,
                AgentSessionStore.MAX_SESSION_TITLE_LENGTH
        );
        etTitle.setSelection(etTitle.getText().length());
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etLp.bottomMargin = dp(6);
        root.addView(etTitle, etLp);

        final TextView tvTitleError = createInlineErrorText(activePalette, dp(12));
        root.addView(tvTitleError);
        attachClearErrorWatcher(etTitle, tvTitleError);

        LinearLayout btnRow = createButtonsRow();
        MaterialButton btnCancel = createSecondarySheetButton(activePalette, "取消");
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        MaterialButton btnSave = createPrimarySheetButton(activePalette, "保存标题");
        btnSave.setOnClickListener(v -> {
            String newTitle = readTrimmed(etTitle);
            if (newTitle.isEmpty()) {
                tvTitleError.setText("请输入对话标题");
                tvTitleError.setVisibility(View.VISIBLE);
                UiMotionHelper.shakeError(etTitle);
                return;
            }
            String userId = currentAppUserId();
            boolean ok = sessionStore.renameSession(userId, session.sessionId, newTitle);
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            if (ok) {
                if (isCurrentSession) {
                    AgentSessionStore.SavedSession updated =
                            sessionStore.getSession(userId, session.sessionId);
                    if (updated != null) {
                        callbacks.onActiveSessionMutated(updated);
                    }
                }
                renderSessionTree();
            }
        });
        addDialogButtonsPair(btnRow, btnCancel, btnSave);
        root.addView(btnRow);

        configureSoftInputResize(dialog);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void showDeleteSessionConfirmSheet(
            @NonNull AgentSessionStore.SavedSession session,
            boolean isCurrentSession
    ) {
        if (isActivityUnavailable()) {
            return;
        }
        final AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        String subtitle = isCurrentSession
                ? "「" + session.title + "」是当前正在查看的对话，删除后将自动开启空白新对话。"
                : "确定要删除「" + session.title + "」吗？删除后无法恢复。";
        final LinearLayout root = createSheetRoot(activePalette, "删除这条历史对话？", subtitle);

        LinearLayout btnRow = createButtonsRow();
        MaterialButton btnCancel = createSecondarySheetButton(activePalette, "取消");
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        MaterialButton btnDelete = createDangerFilledSheetButton("确认删除");
        btnDelete.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            boolean deleted = sessionStore.deleteSession(currentAppUserId(), session.sessionId);
            dialog.dismiss();
            if (deleted) {
                if (isCurrentSession) {
                    activeSessionId = "";
                    callbacks.onActiveSessionMutated(null);
                }
                renderSessionTree();
                Toast.makeText(activity, "已删除对话", Toast.LENGTH_SHORT).show();
            }
        });
        addDialogButtonsPair(btnRow, btnCancel, btnDelete);
        root.addView(btnRow);

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    // =========================================================================
    // BottomSheet Visual Building Blocks
    // =========================================================================

    @NonNull
    private LinearLayout createSheetRoot(
            @NonNull AppThemeStyler.Palette activePalette,
            @NonNull String title,
            @NonNull String subtitle
    ) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));
        AppThemeStyler.applyToBottomSheet(activity, root);

        View handle = new View(activity);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(activePalette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(14);
        root.addView(handle, hLp);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextColor(activePalette.textPrimary);
        tvTitle.setTextSize(17.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setMaxLines(2);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        root.addView(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setText(subtitle);
        tvSub.setTextColor(activePalette.textSecondary);
        tvSub.setTextSize(12.5f);
        tvSub.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(14);
        root.addView(tvSub, subLp);

        return root;
    }

    @NonNull
    private View createMenuActionRow(
            @NonNull AppThemeStyler.Palette activePalette,
            @NonNull String title,
            @NonNull String desc,
            int titleColor,
            boolean isDanger,
            @NonNull View.OnClickListener onClick
    ) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        card.setRadius(dp(14));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(isDanger ? dangerBgColor(activePalette) : activePalette.surfaceElevated);
        card.setStrokeColor(isDanger ? dangerStrokeColor(activePalette) : activePalette.stroke);
        card.setStrokeWidth(Math.max(1, dp(1)));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(12), dp(14), dp(12));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextColor(titleColor);
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        inner.addView(tvTitle);

        if (!desc.isEmpty()) {
            TextView tvDesc = new TextView(activity);
            tvDesc.setText(desc);
            tvDesc.setTextColor(activePalette.textSecondary);
            tvDesc.setTextSize(12f);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.topMargin = dp(2);
            inner.addView(tvDesc, dLp);
        }

        card.addView(inner);
        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(onClick);
        return card;
    }

    @NonNull
    private View createAssignOptionCard(
            @NonNull AppThemeStyler.Palette activePalette,
            @NonNull String label,
            @NonNull String desc,
            @Nullable Integer colorDot,
            boolean selected,
            @NonNull View.OnClickListener onClick
    ) {
        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        card.setRadius(dp(14));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(selected ? activePalette.softPrimaryBg : activePalette.surfaceElevated);
        card.setStrokeColor(selected ? activePalette.primary : activePalette.stroke);
        card.setStrokeWidth(dp(selected ? 2 : 1));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(12), dp(14), dp(12));

        if (colorDot != null) {
            View dot = new View(activity);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(colorDot);
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(11), dp(11));
            dotLp.setMarginEnd(dp(10));
            row.addView(dot, dotLp);
        }

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);

        TextView tvLabel = new TextView(activity);
        tvLabel.setText(label);
        tvLabel.setTextColor(selected ? activePalette.primary : activePalette.textPrimary);
        tvLabel.setTextSize(14.5f);
        tvLabel.setTypeface(null, Typeface.BOLD);
        texts.addView(tvLabel);

        TextView tvDesc = new TextView(activity);
        tvDesc.setText(desc);
        tvDesc.setTextColor(activePalette.textSecondary);
        tvDesc.setTextSize(12f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(2);
        texts.addView(tvDesc, dLp);

        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(activity);
        badge.setText(selected ? "当前" : "选择");
        badge.setTextColor(selected ? activePalette.primaryButtonFg : activePalette.primary);
        badge.setTextSize(11.5f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(999));
        badgeBg.setColor(selected ? activePalette.primaryButtonBg : activePalette.softPrimaryBg);
        badge.setBackground(badgeBg);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.setMarginStart(dp(8));
        row.addView(badge, bLp);

        card.addView(row);
        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(onClick);
        return card;
    }

    @NonNull
    private TextView createFieldLabel(
            @NonNull AppThemeStyler.Palette activePalette,
            @NonNull String text
    ) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextColor(activePalette.textSecondary);
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    @NonNull
    private TextView createInlineErrorText(
            @NonNull AppThemeStyler.Palette activePalette,
            int bottomMarginPx
    ) {
        TextView tv = new TextView(activity);
        tv.setTextColor(dangerTextColor(activePalette));
        tv.setTextSize(12f);
        tv.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = bottomMarginPx;
        tv.setLayoutParams(lp);
        return tv;
    }

    private static void attachClearErrorWatcher(
            @NonNull EditText editText,
            @NonNull TextView errorView
    ) {
        editText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (errorView.getVisibility() == View.VISIBLE) {
                    errorView.setVisibility(View.GONE);
                }
            }
        });
    }

    @NonNull
    private EditText createStyledInput(
            @NonNull AppThemeStyler.Palette activePalette,
            @NonNull String hint,
            @Nullable String initialValue,
            int maxLength
    ) {
        EditText et = new EditText(activity);
        et.setHint(hint);
        et.setText(initialValue == null ? "" : initialValue);
        et.setTextColor(activePalette.textPrimary);
        et.setHintTextColor(activePalette.textSecondary);
        et.setTextSize(14.5f);
        et.setSingleLine(true);
        et.setMinHeight(dp(44));
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        if (maxLength > 0) {
            et.setFilters(new InputFilter[] {new InputFilter.LengthFilter(maxLength)});
        }
        et.setPadding(dp(13), dp(11), dp(13), dp(11));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(16));
        bg.setColor(activePalette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(1)), activePalette.stroke);
        et.setBackground(bg);
        return et;
    }

    @NonNull
    private LinearLayout createButtonsRow() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private void addDialogButtonsPair(
            @NonNull LinearLayout row,
            @NonNull MaterialButton leftBtn,
            @NonNull MaterialButton rightBtn
    ) {
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftLp.setMarginEnd(dp(10));
        row.addView(leftBtn, leftLp);
        row.addView(rightBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    @NonNull
    private MaterialButton createPrimarySheetButton(
            @NonNull AppThemeStyler.Palette activePalette,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(activity);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(16));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(44));
        AppThemeStyler.stylePrimaryFilledButton(btn, activePalette);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private MaterialButton createSecondarySheetButton(
            @NonNull AppThemeStyler.Palette activePalette,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(activity);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(16));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(44));
        btn.setBackgroundTintList(ColorStateList.valueOf(activePalette.surfaceElevated));
        btn.setTextColor(activePalette.textSecondary);
        btn.setStrokeWidth(Math.max(1, dp(1)));
        btn.setStrokeColor(ColorStateList.valueOf(activePalette.stroke));
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private MaterialButton createDangerFilledSheetButton(@NonNull String label) {
        MaterialButton btn = new MaterialButton(activity);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(16));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(44));
        btn.setBackgroundTintList(ColorStateList.valueOf(0xFFDC2626));
        btn.setTextColor(Color.WHITE);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    // =========================================================================
    // Internal Helpers
    // =========================================================================

    private void notifyActiveSessionIfPresent() {
        if (activeSessionId.isEmpty()) {
            return;
        }
        AgentSessionStore.SavedSession updated =
                sessionStore.getSession(currentAppUserId(), activeSessionId);
        if (updated != null) {
            callbacks.onActiveSessionMutated(updated);
        }
    }

    @NonNull
    private String currentAppUserId() {
        String userId = authSession.getCurrentAppUserId();
        return userId == null || userId.trim().isEmpty()
                ? TourAuthSession.LOCAL_APP_USER_ID
                : userId.trim();
    }

    @NonNull
    private Drawable createRoundedRipple(int fillColor, int cornerRadiusPx) {
        GradientDrawable content = null;
        if (fillColor != Color.TRANSPARENT) {
            content = new GradientDrawable();
            content.setShape(GradientDrawable.RECTANGLE);
            content.setCornerRadius(cornerRadiusPx);
            content.setColor(fillColor);
        }
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(cornerRadiusPx);
        mask.setColor(Color.WHITE);
        int rippleColor = withAlpha(palette.primary, palette.isDark ? 55 : 28);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    private void showKeyboard(@NonNull View target) {
        target.post(() -> {
            if (isActivityUnavailable()) return;
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            IBinder windowBinder = sidebarRoot.getWindowToken();
            if (windowBinder != null) {
                imm.hideSoftInputFromWindow(windowBinder, 0);
            }
        }
    }

    private static void tintImage(@Nullable ImageView imageView, int color) {
        if (imageView != null) {
            ImageViewCompat.setImageTintList(imageView, ColorStateList.valueOf(color));
        }
    }

    @NonNull
    private static String formatCompactSessionTime(
            @Nullable String iso,
            @NonNull String todayPrefix
    ) {
        String full = PaMobileModels.formatDisplayTime(iso);
        if (full.isEmpty()) {
            return "";
        }
        int spaceIdx = full.indexOf(' ');
        if (spaceIdx > 0 && spaceIdx < full.length() - 1) {
            String datePart = full.substring(0, spaceIdx);
            String timePart = full.substring(spaceIdx + 1);
            return todayPrefix.equals(datePart) ? timePart : datePart;
        }
        return full;
    }

    private static int resolveProjectDisplayColor(
            @Nullable String colorHex,
            @NonNull AppThemeStyler.Palette activePalette
    ) {
        int parsed = parseColorHex(colorHex, activePalette.primary);
        return activePalette.isDark ? lightenForDarkMode(parsed) : parsed;
    }

    private static int parseColorHex(@Nullable String colorHex, int fallback) {
        if (colorHex == null || colorHex.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Color.parseColor(colorHex.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static int lightenForDarkMode(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        return Color.rgb(
                Math.min(255, r + (255 - r) * 34 / 100),
                Math.min(255, g + (255 - g) * 34 / 100),
                Math.min(255, b + (255 - b) * 34 / 100)
        );
    }

    private static int amberAccentColor(@NonNull AppThemeStyler.Palette activePalette) {
        return activePalette.isDark ? 0xFFFBBF24 : 0xFFD97706;
    }

    private static int dangerBgColor(@NonNull AppThemeStyler.Palette activePalette) {
        return activePalette.isDark ? 0xFF331B1E : 0xFFFEF2F2;
    }

    private static int dangerStrokeColor(@NonNull AppThemeStyler.Palette activePalette) {
        return activePalette.isDark ? 0xFF991B1B : 0xFFFECACA;
    }

    private static int dangerTextColor(@NonNull AppThemeStyler.Palette activePalette) {
        return activePalette.isDark ? 0xFFF87171 : 0xFFDC2626;
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static void configureSoftInputResize(@NonNull BottomSheetDialog dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    @NonNull
    private static String readTrimmed(@NonNull EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    @NonNull
    private static String safeText(@Nullable String raw) {
        return raw == null ? "" : raw.trim();
    }

    private boolean isActivityUnavailable() {
        return activity.isFinishing() || activity.isDestroyed();
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
