package com.example.livecamera;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TravelPlanActivity extends AppCompatActivity {

    public static final String EXTRA_PLACE_NAME = "extra_place_name";
    public static final String EXTRA_PLACE_ADDRESS = "extra_place_address";
    public static final String EXTRA_PLACE_DESCRIPTION = "extra_place_description";
    public static final String EXTRA_PLACE_LATITUDE = "extra_place_latitude";
    public static final String EXTRA_PLACE_LONGITUDE = "extra_place_longitude";

    private enum EmptyMode {
        LOGGED_OUT,
        EMPTY_PLANS,
        SYNC_FAILED
    }

    private TourAuthSession authSession;
    private TourInfoApiClient tourInfoApiClient;

    private View layoutTravelPlanHeader;
    private View scrollTravelPlanContent;
    private MaterialCardView cardTravelPlanStatus;
    private ProgressBar pbTravelSync;
    private TextView tvTravelPlanStatus;

    private MaterialCardView cardTravelEmpty;
    private TextView tvTravelEmptyBadge;
    private ImageView ivTravelEmptyIllustration;
    private TextView tvTravelEmptyTitle;
    private TextView tvTravelEmptyMessage;
    private MaterialButton btnTravelEmptyAction;

    private TextView tvTravelPlanListHeader;
    private LinearLayout layoutTravelPlanList;

    private MaterialCardView cardTravelPlanDetail;
    private TextView tvDetailEyebrow;
    private TextView tvDetailPlanStatus;
    private LinearLayout layoutDetailOverviewHeader;
    private TextView tvDetailPlanTitle;
    private ImageView ivDetailDestPin;
    private TextView tvDetailPlanDestination;
    private ImageView ivDetailRouteIcon;
    private TextView tvDetailPlanDates;
    private TextView tvMetricAttractions;
    private TextView tvMetricRoutes;
    private TextView tvMetricHotels;
    private LinearLayout layoutDetailSummaryBlock;
    private TextView tvDetailSummaryLabel;
    private TextView tvDetailSummaryText;
    private TextView tvTravelPlanDetail;
    private LinearLayout layoutTimelineHeader;
    private TextView tvTimelineTitle;
    private TextView tvTimelineStopCount;
    private LinearLayout layoutTravelTimeline;
    private LinearLayout layoutTravelTimelineEmpty;
    private ImageView ivTimelineEmptyPin;
    private TextView tvTravelTimelineEmpty;

    private MaterialButton btnTravelPlanAddPlace;

    private int selectedPlanId;
    private int activeOverviewRequestId;
    private String currentHeaderBadge;
    private boolean lastLoggedInState;
    private String lastUserId = "";
    private String lastThemeKey = "";
    @Nullable
    private TourTravelPlanOverviewResult currentOverview;

    private String currentPlaceName;
    private String currentPlaceAddress;
    private String currentPlaceDescription;
    private double currentPlaceLatitude;
    private double currentPlaceLongitude;
    private boolean hasCurrentPlaceLatitude;
    private boolean hasCurrentPlaceLongitude;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_travel_plan);
        authSession = new TourAuthSession(this);
        tourInfoApiClient = TourManagementBackendConfig.newClient(this);
        readCurrentPlaceExtras();
        bindViews();
        applyWindowInsets();
        applyThemeStyling();
        ViewCompat.requestApplyInsets(findViewById(R.id.mainTravelPlans));
        lastLoggedInState = authSession.isLoggedIn();
        lastUserId = authSession.getCurrentAppUserId();
        lastThemeKey = AppThemeStyler.getSavedThemeKey(this);
        loadTravelPlans();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String activeThemeKey = AppThemeStyler.getSavedThemeKey(this);
        if (!activeThemeKey.equals(lastThemeKey)) {
            lastThemeKey = activeThemeKey;
            applyThemeStyling();
            updatePlanSelectionHighlight();
            if (currentOverview != null) {
                renderPlanOverview(currentOverview);
            }
        }
        boolean currentLoggedIn = authSession != null && authSession.isLoggedIn();
        String currentUserId = authSession == null ? "" : authSession.getCurrentAppUserId();
        if (currentLoggedIn != lastLoggedInState || !currentUserId.equals(lastUserId)) {
            lastLoggedInState = currentLoggedIn;
            lastUserId = currentUserId;
            loadTravelPlans();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (tourInfoApiClient != null) {
            tourInfoApiClient.cancelAll();
        }
    }

    private void applyWindowInsets() {
        final int headerStart = layoutTravelPlanHeader.getPaddingStart();
        final int headerTop = layoutTravelPlanHeader.getPaddingTop();
        final int headerEnd = layoutTravelPlanHeader.getPaddingEnd();
        final int headerBottom = layoutTravelPlanHeader.getPaddingBottom();

        final int scrollStart = scrollTravelPlanContent.getPaddingStart();
        final int scrollTop = scrollTravelPlanContent.getPaddingTop();
        final int scrollEnd = scrollTravelPlanContent.getPaddingEnd();
        final int scrollBottom = scrollTravelPlanContent.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainTravelPlans), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            layoutTravelPlanHeader.setPaddingRelative(
                    headerStart + systemBars.left,
                    headerTop + systemBars.top,
                    headerEnd + systemBars.right,
                    headerBottom
            );
            scrollTravelPlanContent.setPaddingRelative(
                    scrollStart + systemBars.left,
                    scrollTop,
                    scrollEnd + systemBars.right,
                    scrollBottom + systemBars.bottom
            );
            return insets;
        });
    }

    private void bindViews() {
        layoutTravelPlanHeader = findViewById(R.id.layoutTravelPlanHeader);
        scrollTravelPlanContent = findViewById(R.id.scrollTravelPlanContent);
        cardTravelPlanStatus = findViewById(R.id.cardTravelPlanStatus);
        pbTravelSync = findViewById(R.id.pbTravelSync);
        tvTravelPlanStatus = findViewById(R.id.tvTravelPlanStatus);

        cardTravelEmpty = findViewById(R.id.cardTravelEmpty);
        tvTravelEmptyBadge = findViewById(R.id.tvTravelEmptyBadge);
        ivTravelEmptyIllustration = findViewById(R.id.ivTravelEmptyIllustration);
        tvTravelEmptyTitle = findViewById(R.id.tvTravelEmptyTitle);
        tvTravelEmptyMessage = findViewById(R.id.tvTravelEmptyMessage);
        btnTravelEmptyAction = findViewById(R.id.btnTravelEmptyAction);

        tvTravelPlanListHeader = findViewById(R.id.tvTravelPlanListHeader);
        layoutTravelPlanList = findViewById(R.id.layoutTravelPlanList);

        cardTravelPlanDetail = findViewById(R.id.cardTravelPlanDetail);
        tvDetailEyebrow = findViewById(R.id.tvDetailEyebrow);
        tvDetailPlanStatus = findViewById(R.id.tvDetailPlanStatus);
        layoutDetailOverviewHeader = findViewById(R.id.layoutDetailOverviewHeader);
        tvDetailPlanTitle = findViewById(R.id.tvDetailPlanTitle);
        ivDetailDestPin = findViewById(R.id.ivDetailDestPin);
        tvDetailPlanDestination = findViewById(R.id.tvDetailPlanDestination);
        ivDetailRouteIcon = findViewById(R.id.ivDetailRouteIcon);
        tvDetailPlanDates = findViewById(R.id.tvDetailPlanDates);
        tvMetricAttractions = findViewById(R.id.tvMetricAttractions);
        tvMetricRoutes = findViewById(R.id.tvMetricRoutes);
        tvMetricHotels = findViewById(R.id.tvMetricHotels);
        layoutDetailSummaryBlock = findViewById(R.id.layoutDetailSummaryBlock);
        tvDetailSummaryLabel = findViewById(R.id.tvDetailSummaryLabel);
        tvDetailSummaryText = findViewById(R.id.tvDetailSummaryText);
        tvTravelPlanDetail = findViewById(R.id.tvTravelPlanDetail);
        layoutTimelineHeader = findViewById(R.id.layoutTimelineHeader);
        tvTimelineTitle = findViewById(R.id.tvTimelineTitle);
        tvTimelineStopCount = findViewById(R.id.tvTimelineStopCount);
        layoutTravelTimeline = findViewById(R.id.layoutTravelTimeline);
        layoutTravelTimelineEmpty = findViewById(R.id.layoutTravelTimelineEmpty);
        ivTimelineEmptyPin = findViewById(R.id.ivTimelineEmptyPin);
        tvTravelTimelineEmpty = findViewById(R.id.tvTravelTimelineEmpty);

        btnTravelPlanAddPlace = findViewById(R.id.btnTravelPlanAddPlace);
        btnTravelPlanAddPlace.setOnClickListener(view -> {
            UiMotionHelper.tick(view);
            addCurrentPlaceToSelectedPlan();
        });

        MaterialButton btnTravelPlanAgent = findViewById(R.id.btnTravelPlanAgent);
        if (btnTravelPlanAgent != null) {
            UiMotionHelper.attachSpringPress(btnTravelPlanAgent);
            btnTravelPlanAgent.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openAgentForCurrentPlan();
            });
        }

        UiMotionHelper.attachSpringPress(btnTravelEmptyAction);
        UiMotionHelper.attachSpringPress(btnTravelPlanAddPlace);
        updateHeaderBadge(authSession != null && authSession.isLoggedIn() ? "同步中" : "未登录");
        updateAddPlaceButton();
    }

    private void openAgentForCurrentPlan() {
        String planTitle = "";
        List<TourAgentModels.AgentStopItem> stops = new ArrayList<>();
        if (currentOverview != null) {
            if (currentOverview.getPlan() != null && currentOverview.getPlan().getPlanName() != null) {
                planTitle = currentOverview.getPlan().getPlanName();
            }
            if (currentOverview.getAttractions() != null) {
                for (TourTravelAttractionResult a : currentOverview.getAttractions()) {
                    if (a == null || a.getAttractionName() == null || a.getAttractionName().trim().isEmpty()) {
                        continue;
                    }
                    stops.add(new TourAgentModels.AgentStopItem(
                            a.getAttractionName(),
                            a.getAddress(),
                            a.getDescription(),
                            a.getLatitude(),
                            a.getLongitude(),
                            "",
                            "",
                            null,
                            null,
                            "existing"
                    ));
                }
            }
        }
        TourAgentModels.AgentContextSnapshot ctx = new TourAgentModels.AgentContextSnapshot(
                "travel_plan",
                "",
                0,
                currentPlaceName,
                currentPlaceAddress,
                hasCurrentPlaceLatitude ? currentPlaceLatitude : null,
                hasCurrentPlaceLongitude ? currentPlaceLongitude : null,
                selectedPlanId,
                planTitle,
                stops,
                null,
                "帮我优化当前待出行计划的顺路顺序，并看看要不要补充周边机位",
                "plan_route"
        );
        AgentAssistantSheet.show(this, ctx);
    }

    private void applyThemeStyling() {
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainTravelPlans));
        updateHeaderBadge(currentHeaderBadge);

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        stylePrimaryActionButton(btnTravelEmptyAction, palette);
        styleMetricPill(tvMetricAttractions, palette);
        styleMetricPill(tvMetricRoutes, palette);
        styleMetricPill(tvMetricHotels, palette);
        styleInsetContainer(layoutDetailSummaryBlock, palette);
        styleInsetContainer(layoutTravelTimelineEmpty, palette);

        tvDetailSummaryLabel.setTextColor(palette.primary);
        ivDetailDestPin.setImageTintList(ColorStateList.valueOf(palette.primary));
        ivDetailRouteIcon.setImageTintList(ColorStateList.valueOf(palette.textSecondary));
        ivTimelineEmptyPin.setImageTintList(ColorStateList.valueOf(palette.primary));
        tvDetailEyebrow.setTextColor(palette.textPrimary);
        tvDetailPlanTitle.setTextColor(palette.textPrimary);
        tvDetailPlanDestination.setTextColor(palette.textSecondary);
        tvDetailPlanDates.setTextColor(palette.textSecondary);
        tvDetailSummaryText.setTextColor(palette.textBody);
        tvTimelineTitle.setTextColor(palette.textPrimary);
        tvTimelineStopCount.setTextColor(palette.textSecondary);
        tvTravelTimelineEmpty.setTextColor(palette.textSecondary);
        tvTravelPlanListHeader.setTextColor(palette.textSecondary);
        tvTravelPlanDetail.setTextColor(palette.textBody);
    }

    private void updateHeaderBadge(@Nullable String badgeText) {
        currentHeaderBadge = badgeText;
        if (layoutTravelPlanHeader == null) {
            return;
        }
        AppThemeStyler.bindSecondaryHeader(
                this,
                layoutTravelPlanHeader,
                "待出行计划",
                "云端行程路线与巡礼清单",
                badgeText
        );
    }

    private void readCurrentPlaceExtras() {
        currentPlaceName = getIntent().getStringExtra(EXTRA_PLACE_NAME);
        currentPlaceAddress = getIntent().getStringExtra(EXTRA_PLACE_ADDRESS);
        currentPlaceDescription = getIntent().getStringExtra(EXTRA_PLACE_DESCRIPTION);
        hasCurrentPlaceLatitude = getIntent().hasExtra(EXTRA_PLACE_LATITUDE);
        hasCurrentPlaceLongitude = getIntent().hasExtra(EXTRA_PLACE_LONGITUDE);
        currentPlaceLatitude = getIntent().getDoubleExtra(EXTRA_PLACE_LATITUDE, 0);
        currentPlaceLongitude = getIntent().getDoubleExtra(EXTRA_PLACE_LONGITUDE, 0);
    }

    private void loadTravelPlans() {
        if (authSession == null || !authSession.isLoggedIn()) {
            showLoggedOutState();
            return;
        }
        lastLoggedInState = true;
        lastUserId = authSession.getCurrentAppUserId();

        updateHeaderBadge("同步中");
        cardTravelEmpty.setVisibility(View.GONE);
        cardTravelPlanStatus.setVisibility(View.VISIBLE);
        pbTravelSync.setVisibility(View.VISIBLE);
        tvTravelPlanStatus.setText("正在同步云端待出行计划...");

        tourInfoApiClient.listTravelPlans(1, 20, authSession.getToken(), new TourInfoApiClient.ApiCallback<TourTravelPlanPageResult>() {
            @Override
            public void onSuccess(TourTravelPlanPageResult data) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    renderPlanList(data);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                if (handleAuthFailureIfNeeded(exception)) {
                    return;
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    showEmptyState(EmptyMode.SYNC_FAILED);
                });
            }
        });
    }

    private void renderPlanList(@Nullable TourTravelPlanPageResult pageResult) {
        pbTravelSync.setVisibility(View.GONE);
        layoutTravelPlanList.removeAllViews();
        List<TourTravelPlanResult> plans = pageResult == null ? null : pageResult.getItems();
        if (plans == null || plans.isEmpty()) {
            showEmptyState(EmptyMode.EMPTY_PLANS);
            return;
        }

        int totalCount = pageResult.getTotal() > 0 ? pageResult.getTotal() : plans.size();
        updateHeaderBadge(String.format(Locale.CHINA, "已同步 %d 个", totalCount));
        cardTravelEmpty.setVisibility(View.GONE);
        cardTravelPlanStatus.setVisibility(View.VISIBLE);
        tvTravelPlanListHeader.setVisibility(View.VISIBLE);
        layoutTravelPlanList.setVisibility(View.VISIBLE);
        cardTravelPlanDetail.setVisibility(View.VISIBLE);

        if (!isBlank(currentPlaceName)) {
            tvTravelPlanStatus.setText(String.format(
                    Locale.CHINA,
                    "已同步 %d 个待出行路线 · 选择路线收录「%s」",
                    totalCount,
                    currentPlaceName.trim()
            ));
        } else {
            tvTravelPlanStatus.setText(String.format(
                    Locale.CHINA,
                    "已同步 %d 个待出行路线 · 轻点卡片查看行程时间线",
                    totalCount
            ));
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        int targetPlanId = plans.get(0).getId();

        for (TourTravelPlanResult plan : plans) {
            if (plan == null) {
                continue;
            }
            if (plan.getId() == selectedPlanId) {
                targetPlanId = plan.getId();
            }
            MaterialCardView card = (MaterialCardView) inflater.inflate(
                    R.layout.item_travel_plan_card,
                    layoutTravelPlanList,
                    false
            );
            card.setTag(R.id.cardTravelPlanItem, plan.getId());
            bindPlanSelectorCard(card, plan, palette);
            UiMotionHelper.attachSpringPress(card);
            final int planId = plan.getId();
            card.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                selectPlan(planId);
            });
            layoutTravelPlanList.addView(card);
        }

        selectPlan(targetPlanId);
    }

    private void bindPlanSelectorCard(
            @NonNull MaterialCardView card,
            @NonNull TourTravelPlanResult plan,
            @NonNull AppThemeStyler.Palette palette
    ) {
        TextView tvName = card.findViewById(R.id.tvPlanCardName);
        TextView tvDest = card.findViewById(R.id.tvPlanCardDestination);
        TextView tvDates = card.findViewById(R.id.tvPlanCardDates);
        TextView tvStatus = card.findViewById(R.id.tvPlanCardStatus);
        ImageView ivDestPin = card.findViewById(R.id.ivPlanDestPin);

        tvName.setText(valueOrDefault(plan.getPlanName(), "未命名计划"));
        tvName.setTextColor(palette.textPrimary);

        tvDest.setText(formatPlanDestination(plan));
        tvDest.setTextColor(palette.textSecondary);
        ivDestPin.setImageTintList(ColorStateList.valueOf(palette.textSecondary));

        tvDates.setText(formatPlanDateRange(plan));
        tvDates.setTextColor(palette.textSecondary);

        String friendlyStatus = mapFriendlyStatus(plan.getTravelStatus());
        tvStatus.setText(friendlyStatus);
        styleStatusPill(tvStatus, plan.getTravelStatus(), palette);
    }

    private void updatePlanSelectionHighlight() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        int selectedStrokeWidth = Math.max(2, dpFloat(1.5f));
        int defaultStrokeWidth = Math.max(1, dp(1));
        int defaultStrokeColor = withAlpha(palette.stroke, palette.isDark ? 200 : 215);

        for (int i = 0; i < layoutTravelPlanList.getChildCount(); i++) {
            View child = layoutTravelPlanList.getChildAt(i);
            if (!(child instanceof MaterialCardView)) {
                continue;
            }
            MaterialCardView card = (MaterialCardView) child;
            Object idTag = card.getTag(R.id.cardTravelPlanItem);
            boolean selected = idTag instanceof Integer && ((Integer) idTag) == selectedPlanId;

            card.setCardBackgroundColor(selected ? palette.softPrimaryBg : palette.surface);
            card.setStrokeColor(selected ? palette.primary : defaultStrokeColor);
            card.setStrokeWidth(selected ? selectedStrokeWidth : defaultStrokeWidth);
            card.setCardElevation(0f);

            View iconPill = card.findViewById(R.id.layoutPlanIconPill);
            ImageView ivIcon = card.findViewById(R.id.ivPlanIcon);
            TextView tvSelectedBadge = card.findViewById(R.id.tvPlanSelectedBadge);
            TextView tvName = card.findViewById(R.id.tvPlanCardName);
            TextView tvDest = card.findViewById(R.id.tvPlanCardDestination);
            TextView tvDates = card.findViewById(R.id.tvPlanCardDates);
            ImageView ivDestPin = card.findViewById(R.id.ivPlanDestPin);

            if (iconPill != null) {
                GradientDrawable pillBg = new GradientDrawable();
                pillBg.setShape(GradientDrawable.RECTANGLE);
                pillBg.setCornerRadius(dp(14));
                pillBg.setColor(selected ? palette.primary : palette.softPrimaryBg);
                iconPill.setBackground(pillBg);
            }
            if (ivIcon != null) {
                ivIcon.setImageTintList(ColorStateList.valueOf(selected ? Color.WHITE : palette.primary));
            }
            if (tvSelectedBadge != null) {
                if (selected) {
                    GradientDrawable badgeBg = new GradientDrawable();
                    badgeBg.setShape(GradientDrawable.RECTANGLE);
                    badgeBg.setCornerRadius(dp(999));
                    badgeBg.setColor(palette.primary);
                    tvSelectedBadge.setBackground(badgeBg);
                    tvSelectedBadge.setTextColor(Color.WHITE);
                    tvSelectedBadge.setVisibility(View.VISIBLE);
                } else {
                    tvSelectedBadge.setVisibility(View.GONE);
                }
            }
            if (tvName != null) {
                tvName.setTextColor(selected ? palette.primary : palette.textPrimary);
            }
            if (tvDest != null) {
                tvDest.setTextColor(palette.textSecondary);
            }
            if (tvDates != null) {
                tvDates.setTextColor(palette.textSecondary);
            }
            if (ivDestPin != null) {
                ivDestPin.setImageTintList(ColorStateList.valueOf(selected ? palette.primary : palette.textSecondary));
            }
        }
    }

    private void selectPlan(int planId) {
        selectedPlanId = planId;
        final int requestId = ++activeOverviewRequestId;
        updatePlanSelectionHighlight();
        updateAddPlaceButton();
        showDetailLoadingState();

        tourInfoApiClient.getTravelPlanOverview(planId, authSession.getToken(), new TourInfoApiClient.ApiCallback<TourTravelPlanOverviewResult>() {
            @Override
            public void onSuccess(TourTravelPlanOverviewResult data) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || requestId != activeOverviewRequestId) {
                        return;
                    }
                    currentOverview = data;
                    renderPlanOverview(data);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                if (handleAuthFailureIfNeeded(exception)) {
                    return;
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || requestId != activeOverviewRequestId) {
                        return;
                    }
                    currentOverview = null;
                    showDetailFallbackText("计划详情暂时无法同步，请稍后重试。");
                });
            }
        });
    }

    private void showDetailLoadingState() {
        tvDetailPlanStatus.setVisibility(View.GONE);
        layoutDetailOverviewHeader.setVisibility(View.GONE);
        layoutTimelineHeader.setVisibility(View.GONE);
        layoutTravelTimeline.setVisibility(View.GONE);
        layoutTravelTimelineEmpty.setVisibility(View.GONE);
        tvTravelPlanDetail.setVisibility(View.VISIBLE);
        tvTravelPlanDetail.setText("正在加载计划详情...");
    }

    private void showDetailFallbackText(@NonNull String message) {
        tvDetailPlanStatus.setVisibility(View.GONE);
        layoutDetailOverviewHeader.setVisibility(View.GONE);
        layoutTimelineHeader.setVisibility(View.GONE);
        layoutTravelTimeline.setVisibility(View.GONE);
        layoutTravelTimelineEmpty.setVisibility(View.GONE);
        tvTravelPlanDetail.setVisibility(View.VISIBLE);
        tvTravelPlanDetail.setText(message);
    }

    private void renderPlanOverview(@Nullable TourTravelPlanOverviewResult overview) {
        if (overview == null || overview.getPlan() == null) {
            showDetailFallbackText("暂无该路线的详细信息。");
            return;
        }

        TourTravelPlanResult plan = overview.getPlan();
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);

        tvTravelPlanDetail.setVisibility(View.GONE);
        layoutDetailOverviewHeader.setVisibility(View.VISIBLE);
        layoutTimelineHeader.setVisibility(View.VISIBLE);

        String statusLabel = mapFriendlyStatus(plan.getTravelStatus());
        tvDetailPlanStatus.setText(statusLabel);
        styleStatusPill(tvDetailPlanStatus, plan.getTravelStatus(), palette);
        tvDetailPlanStatus.setVisibility(View.VISIBLE);

        tvDetailPlanTitle.setText(valueOrDefault(plan.getPlanName(), "未命名计划"));
        tvDetailPlanTitle.setTextColor(palette.textPrimary);

        tvDetailPlanDestination.setText(formatDetailDestination(plan));
        tvDetailPlanDestination.setTextColor(palette.textSecondary);
        ivDetailDestPin.setImageTintList(ColorStateList.valueOf(palette.primary));

        tvDetailPlanDates.setText(formatDetailDates(plan));
        tvDetailPlanDates.setTextColor(palette.textSecondary);
        ivDetailRouteIcon.setImageTintList(ColorStateList.valueOf(palette.textSecondary));

        List<TourTravelAttractionResult> attractions = filterNonNullAttractions(overview.getAttractions());
        int attractionCount = attractions.size();
        int routeCount = safeSize(overview.getRoutes());
        int hotelCount = safeSize(overview.getHotels());

        tvMetricAttractions.setText(String.format(Locale.CHINA, "%d 景点", attractionCount));
        tvMetricRoutes.setText(String.format(Locale.CHINA, "%d 路线", routeCount));
        tvMetricHotels.setText(String.format(Locale.CHINA, "%d 酒店", hotelCount));
        styleMetricPill(tvMetricAttractions, palette);
        styleMetricPill(tvMetricRoutes, palette);
        styleMetricPill(tvMetricHotels, palette);

        if (!isBlank(plan.getDestinationSummary())) {
            layoutDetailSummaryBlock.setVisibility(View.VISIBLE);
            styleInsetContainer(layoutDetailSummaryBlock, palette);
            tvDetailSummaryLabel.setTextColor(palette.primary);
            tvDetailSummaryText.setText(plan.getDestinationSummary().trim());
            tvDetailSummaryText.setTextColor(palette.textBody);
        } else {
            layoutDetailSummaryBlock.setVisibility(View.GONE);
        }

        renderStopTimeline(attractions, palette);
        UiMotionHelper.softFadeSlideIn(layoutDetailOverviewHeader, dp(8));
    }

    private void renderStopTimeline(
            @NonNull List<TourTravelAttractionResult> attractions,
            @NonNull AppThemeStyler.Palette palette
    ) {
        layoutTravelTimeline.removeAllViews();
        tvTimelineStopCount.setText(String.format(Locale.CHINA, "共 %d 站", attractions.size()));
        tvTimelineStopCount.setTextColor(palette.textSecondary);

        if (attractions.isEmpty()) {
            layoutTravelTimeline.setVisibility(View.GONE);
            layoutTravelTimelineEmpty.setVisibility(View.VISIBLE);
            styleInsetContainer(layoutTravelTimelineEmpty, palette);
            ivTimelineEmptyPin.setImageTintList(ColorStateList.valueOf(palette.primary));
            tvTravelTimelineEmpty.setTextColor(palette.textSecondary);
            return;
        }

        layoutTravelTimelineEmpty.setVisibility(View.GONE);
        layoutTravelTimeline.setVisibility(View.VISIBLE);

        LayoutInflater inflater = LayoutInflater.from(this);
        int railColor = withAlpha(palette.primary, palette.isDark ? 96 : 68);
        int insetStrokeColor = withAlpha(palette.stroke, palette.isDark ? 185 : 210);
        int count = attractions.size();

        for (int i = 0; i < count; i++) {
            TourTravelAttractionResult attraction = attractions.get(i);
            View nodeView = inflater.inflate(R.layout.item_travel_stop_node, layoutTravelTimeline, false);

            View topLine = nodeView.findViewById(R.id.viewStopLineTop);
            View bottomLine = nodeView.findViewById(R.id.viewStopLineBottom);
            TextView tvStopNumber = nodeView.findViewById(R.id.tvStopNumber);
            MaterialCardView cardStop = nodeView.findViewById(R.id.cardStopItem);
            TextView tvStopName = nodeView.findViewById(R.id.tvStopName);
            TextView tvStopBadge = nodeView.findViewById(R.id.tvStopBadge);
            LinearLayout layoutStopAddress = nodeView.findViewById(R.id.layoutStopAddress);
            ImageView ivStopPin = nodeView.findViewById(R.id.ivStopPin);
            TextView tvStopAddress = nodeView.findViewById(R.id.tvStopAddress);
            TextView tvStopDescription = nodeView.findViewById(R.id.tvStopDescription);

            topLine.setBackgroundColor(railColor);
            bottomLine.setBackgroundColor(railColor);
            topLine.setVisibility(i == 0 ? View.INVISIBLE : View.VISIBLE);
            bottomLine.setVisibility(i == count - 1 ? View.INVISIBLE : View.VISIBLE);

            tvStopNumber.setText(String.format(Locale.US, "%02d", i + 1));
            GradientDrawable circleBg = new GradientDrawable();
            circleBg.setShape(GradientDrawable.OVAL);
            circleBg.setColor(palette.primary);
            circleBg.setStroke(dp(2), palette.softPrimaryBg);
            tvStopNumber.setBackground(circleBg);
            tvStopNumber.setTextColor(Color.WHITE);

            cardStop.setCardBackgroundColor(palette.surfaceElevated);
            cardStop.setStrokeColor(insetStrokeColor);
            cardStop.setStrokeWidth(Math.max(1, dp(1)));
            cardStop.setCardElevation(0f);
            if (i == count - 1 && cardStop.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) cardStop.getLayoutParams();
                lp.bottomMargin = 0;
                cardStop.setLayoutParams(lp);
            }

            tvStopName.setText(valueOrDefault(attraction.getAttractionName(), "未命名地点"));
            tvStopName.setTextColor(palette.textPrimary);

            boolean hasCoordinates = attraction.getLatitude() != null && attraction.getLongitude() != null;
            tvStopBadge.setText(hasCoordinates ? "含坐标" : "待前往");
            styleStopBadge(tvStopBadge, hasCoordinates, palette);

            if (!isBlank(attraction.getAddress())) {
                layoutStopAddress.setVisibility(View.VISIBLE);
                ivStopPin.setImageTintList(ColorStateList.valueOf(palette.primary));
                tvStopAddress.setText(attraction.getAddress().trim());
                tvStopAddress.setTextColor(palette.textSecondary);
            } else {
                layoutStopAddress.setVisibility(View.GONE);
            }

            if (!isBlank(attraction.getDescription())) {
                tvStopDescription.setVisibility(View.VISIBLE);
                tvStopDescription.setText(attraction.getDescription().trim());
                tvStopDescription.setTextColor(palette.textBody);
            } else {
                tvStopDescription.setVisibility(View.GONE);
            }

            layoutTravelTimeline.addView(nodeView);
        }
    }

    private void addCurrentPlaceToSelectedPlan() {
        if (selectedPlanId <= 0 || isBlank(currentPlaceName) || authSession == null || !authSession.isLoggedIn()) {
            return;
        }
        btnTravelPlanAddPlace.setEnabled(false);
        TourInfoApiClient.TravelPlacePayload payload = new TourInfoApiClient.TravelPlacePayload()
                .put("title", currentPlaceName)
                .put("address", currentPlaceAddress)
                .put("description", currentPlaceDescription);
        if (hasCurrentPlaceLatitude) {
            payload.put("latitude", currentPlaceLatitude);
        }
        if (hasCurrentPlaceLongitude) {
            payload.put("longitude", currentPlaceLongitude);
        }
        tourInfoApiClient.addPlaceToTravelPlan(selectedPlanId, payload, authSession.getToken(), new TourInfoApiClient.ApiCallback<TourTravelAttractionResult>() {
            @Override
            public void onSuccess(TourTravelAttractionResult data) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    btnTravelPlanAddPlace.setEnabled(true);
                    UiMotionHelper.confirm(btnTravelPlanAddPlace);
                    showToast("已加入待出行计划");
                    selectPlan(selectedPlanId);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                if (handleAuthFailureIfNeeded(exception)) {
                    return;
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    btnTravelPlanAddPlace.setEnabled(true);
                    showToast("暂时无法加入计划，请稍后重试");
                });
            }
        });
    }

    private void showLoggedOutState() {
        lastLoggedInState = false;
        lastUserId = authSession == null ? "" : authSession.getCurrentAppUserId();
        showEmptyState(EmptyMode.LOGGED_OUT);
    }

    private void showEmptyState(@NonNull EmptyMode mode) {
        selectedPlanId = 0;
        currentOverview = null;
        layoutTravelPlanList.removeAllViews();
        layoutTravelTimeline.removeAllViews();

        pbTravelSync.setVisibility(View.GONE);
        cardTravelPlanStatus.setVisibility(View.GONE);
        tvTravelPlanListHeader.setVisibility(View.GONE);
        layoutTravelPlanList.setVisibility(View.GONE);
        cardTravelPlanDetail.setVisibility(View.GONE);
        cardTravelEmpty.setVisibility(View.VISIBLE);
        updateAddPlaceButton();

        switch (mode) {
            case LOGGED_OUT:
                updateHeaderBadge("未登录");
                tvTravelPlanStatus.setText("登录后即可同步待出行路线");
                tvTravelEmptyBadge.setText("✦ ROUTE PASS");
                tvTravelEmptyBadge.setBackgroundResource(R.drawable.bg_overseas_badge);
                ivTravelEmptyIllustration.setImageResource(R.drawable.illustration_journey_anime);
                tvTravelEmptyTitle.setText("登录后同步云端待出行计划");
                tvTravelEmptyMessage.setText("登录后即可同步你的待出行路线，并将识别到的地点一键收录进清单。未登录时，拍照识图、地图导航与本地手帐仍可完整使用。");
                btnTravelEmptyAction.setText("前往账号中心登录");
                btnTravelEmptyAction.setIconResource(R.drawable.ic_account_user);
                btnTravelEmptyAction.setOnClickListener(view -> {
                    UiMotionHelper.tick(view);
                    startActivity(new Intent(this, AccountActivity.class));
                });
                break;

            case EMPTY_PLANS:
                updateHeaderBadge("已同步 0 个");
                tvTravelPlanStatus.setText("当前账号暂无待出行路线");
                tvTravelEmptyBadge.setText("✦ EMPTY ROUTE");
                tvTravelEmptyBadge.setBackgroundResource(R.drawable.bg_travel_badge_empty);
                ivTravelEmptyIllustration.setImageResource(R.drawable.illustration_journey_domestic);
                tvTravelEmptyTitle.setText("还没有待出行路线");
                tvTravelEmptyMessage.setText("当前账号还没有待出行路线；你也可以先返回首页识图打卡，随时记录想去的地方。");
                btnTravelEmptyAction.setText("返回首页探索地点");
                btnTravelEmptyAction.setIconResource(R.drawable.ic_sparkles_auto);
                btnTravelEmptyAction.setOnClickListener(view -> {
                    UiMotionHelper.tick(view);
                    navigateBackToHome();
                });
                break;

            case SYNC_FAILED:
                updateHeaderBadge("同步受限");
                tvTravelPlanStatus.setText("暂时无法同步云端计划");
                tvTravelEmptyBadge.setText("✦ SYNC PAUSED");
                tvTravelEmptyBadge.setBackgroundResource(R.drawable.bg_travel_badge_paused);
                ivTravelEmptyIllustration.setImageResource(R.drawable.illustration_journey_domestic);
                tvTravelEmptyTitle.setText("云端计划暂时无法同步");
                tvTravelEmptyMessage.setText("暂时无法同步云端计划，识图、导航与本地手帐不受影响，可稍后重试。");
                btnTravelEmptyAction.setText("重新同步计划");
                btnTravelEmptyAction.setIconResource(R.drawable.ic_route_plan);
                btnTravelEmptyAction.setOnClickListener(view -> {
                    UiMotionHelper.tick(view);
                    loadTravelPlans();
                });
                break;
        }

        stylePrimaryActionButton(btnTravelEmptyAction, AppThemeStyler.resolvePalette(this));
        UiMotionHelper.softFadeSlideIn(cardTravelEmpty, dp(12));
    }

    private void navigateBackToHome() {
        if (isTaskRoot()) {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
        }
        finish();
    }

    private boolean handleAuthFailureIfNeeded(@NonNull Exception exception) {
        String message = exception.getMessage();
        if (message != null && (message.contains("401") || message.contains("403"))) {
            authSession.clear();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                showLoggedOutState();
            });
            return true;
        }
        return false;
    }

    private void updateAddPlaceButton() {
        boolean canAdd = selectedPlanId > 0 && !isBlank(currentPlaceName)
                && authSession != null && authSession.isLoggedIn();
        btnTravelPlanAddPlace.setVisibility(canAdd ? View.VISIBLE : View.GONE);
        btnTravelPlanAddPlace.setEnabled(canAdd);
        if (canAdd) {
            btnTravelPlanAddPlace.setText("加入当前识别地点：" + currentPlaceName.trim());
        }
    }

    private void stylePrimaryActionButton(@NonNull MaterialButton button, @NonNull AppThemeStyler.Palette palette) {
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        button.setBackgroundTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, palette.primary}
        ));
        ColorStateList fg = new ColorStateList(
                states,
                new int[] {palette.disabledText, Color.WHITE}
        );
        button.setTextColor(fg);
        button.setIconTint(fg);
    }

    private void styleMetricPill(@NonNull TextView pill, @NonNull AppThemeStyler.Palette palette) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(14));
        bg.setColor(palette.softPrimaryBg);
        bg.setStroke(Math.max(1, dp(1)), withAlpha(palette.primary, palette.isDark ? 90 : 54));
        pill.setBackground(bg);
        pill.setTextColor(palette.primary);
    }

    private void styleInsetContainer(@NonNull View container, @NonNull AppThemeStyler.Palette palette) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(14));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(1)), withAlpha(palette.stroke, palette.isDark ? 185 : 210));
        container.setBackground(bg);
    }

    private void styleStatusPill(
            @NonNull TextView pill,
            @Nullable String rawStatus,
            @NonNull AppThemeStyler.Palette palette
    ) {
        String label = mapFriendlyStatus(rawStatus);
        int bgColor;
        int textColor;
        int strokeColor;
        if ("已完成".equals(label)) {
            bgColor = palette.isDark ? Color.parseColor("#183D37") : Color.parseColor("#E3F9F3");
            textColor = palette.isDark ? Color.parseColor("#4ADE80") : Color.parseColor("#0F8C74");
            strokeColor = palette.isDark ? Color.parseColor("#2A6055") : Color.parseColor("#B6EAD9");
        } else if ("进行中".equals(label)) {
            bgColor = palette.isDark ? Color.parseColor("#3B2E1A") : Color.parseColor("#FFF5E0");
            textColor = palette.isDark ? Color.parseColor("#FBBF24") : Color.parseColor("#B86B00");
            strokeColor = palette.isDark ? Color.parseColor("#614B24") : Color.parseColor("#F5D9A6");
        } else {
            bgColor = palette.softPrimaryBg;
            textColor = palette.primary;
            strokeColor = withAlpha(palette.primary, palette.isDark ? 88 : 54);
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(1)), strokeColor);
        pill.setBackground(bg);
        pill.setTextColor(textColor);
    }

    private void styleStopBadge(
            @NonNull TextView badge,
            boolean hasCoordinates,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int bgColor;
        int textColor;
        int strokeColor;
        if (hasCoordinates) {
            bgColor = palette.isDark ? Color.parseColor("#183D37") : Color.parseColor("#E3F9F3");
            textColor = palette.isDark ? Color.parseColor("#4ADE80") : Color.parseColor("#0F8C74");
            strokeColor = palette.isDark ? Color.parseColor("#2A6055") : Color.parseColor("#B6EAD9");
        } else {
            bgColor = palette.softPrimaryBg;
            textColor = palette.primary;
            strokeColor = withAlpha(palette.primary, palette.isDark ? 88 : 54);
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(1)), strokeColor);
        badge.setBackground(bg);
        badge.setTextColor(textColor);
    }

    @NonNull
    private String mapFriendlyStatus(@Nullable String rawStatus) {
        if (isBlank(rawStatus)) {
            return "待出发";
        }
        String normalized = rawStatus.trim().toLowerCase(Locale.ROOT);
        if (normalized.contains("complete")
                || normalized.contains("done")
                || normalized.contains("finish")
                || normalized.contains("已完成")
                || normalized.contains("结束")) {
            return "已完成";
        }
        if (normalized.contains("ongoing")
                || normalized.contains("progress")
                || normalized.contains("active")
                || normalized.contains("travel")
                || normalized.contains("进行中")
                || normalized.contains("出行中")) {
            return "进行中";
        }
        return "待出发";
    }

    @NonNull
    private String formatPlanDestination(@NonNull TourTravelPlanResult plan) {
        String city = trimOrEmpty(plan.getDestinationCity());
        String country = trimOrEmpty(plan.getDestinationCountry());
        String destName = trimOrEmpty(plan.getDestinationName());
        if (!city.isEmpty() && !country.isEmpty()) {
            return city.equals(country) ? city : city + " · " + country;
        }
        if (!destName.isEmpty()) {
            return destName;
        }
        if (!city.isEmpty()) {
            return city;
        }
        if (!country.isEmpty()) {
            return country;
        }
        return "目的地待定";
    }

    @NonNull
    private String formatDetailDestination(@NonNull TourTravelPlanResult plan) {
        String destName = trimOrEmpty(plan.getDestinationName());
        String city = trimOrEmpty(plan.getDestinationCity());
        String country = trimOrEmpty(plan.getDestinationCountry());
        String region = "";
        if (!city.isEmpty() && !country.isEmpty()) {
            region = city.equals(country) ? city : city + " · " + country;
        } else if (!city.isEmpty()) {
            region = city;
        } else if (!country.isEmpty()) {
            region = country;
        }
        if (!destName.isEmpty() && !region.isEmpty() && !region.contains(destName) && !destName.contains(region)) {
            return destName + "（" + region + "）";
        }
        if (!destName.isEmpty()) {
            return destName;
        }
        if (!region.isEmpty()) {
            return region;
        }
        return "目的地待定";
    }

    @NonNull
    private String formatPlanDateRange(@NonNull TourTravelPlanResult plan) {
        String start = trimOrEmpty(plan.getStartDate());
        String end = trimOrEmpty(plan.getEndDate());
        if (!start.isEmpty() && !end.isEmpty()) {
            return start + " ~ " + end;
        }
        if (!start.isEmpty()) {
            return start + " 出发";
        }
        if (!end.isEmpty()) {
            return "截至 " + end;
        }
        return "出发日期待定";
    }

    @NonNull
    private String formatDetailDates(@NonNull TourTravelPlanResult plan) {
        String range = formatPlanDateRange(plan);
        if (plan.getTravelDays() > 0) {
            return String.format(Locale.CHINA, "%s · 共 %d 天", range, plan.getTravelDays());
        }
        return range;
    }

    @NonNull
    private List<TourTravelAttractionResult> filterNonNullAttractions(
            @Nullable List<TourTravelAttractionResult> attractions
    ) {
        List<TourTravelAttractionResult> result = new ArrayList<>();
        if (attractions != null) {
            for (TourTravelAttractionResult item : attractions) {
                if (item != null) {
                    result.add(item);
                }
            }
        }
        return result;
    }

    private int safeSize(@Nullable List<?> items) {
        return items == null ? 0 : items.size();
    }

    private String valueOrDefault(@Nullable String value, @NonNull String fallback) {
        return isBlank(value) ? fallback : value.trim();
    }

    @NonNull
    private String trimOrEmpty(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    private boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    private int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int dpFloat(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
