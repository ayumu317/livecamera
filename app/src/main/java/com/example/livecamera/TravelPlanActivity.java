package com.example.livecamera;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TravelPlanActivity extends AppCompatActivity {

    static final String EXTRA_CREATE_PLAN = "extra_create_plan";
    private int activeListRequestId;
    private int managementRequestId;
    private static int planRevision;
    private int displayedRevision;

    static void notifyPlansChanged(android.app.Activity host) {
        planRevision++;
        if (host instanceof TravelPlanActivity) {
            TravelPlanActivity plans = (TravelPlanActivity) host;
            plans.displayedRevision = planRevision;
            plans.loadTravelPlans();
        }
    }

    public static final String EXTRA_PLACE_NAME = "extra_place_name";
    public static final String EXTRA_PLACE_ADDRESS = "extra_place_address";
    public static final String EXTRA_PLACE_DESCRIPTION = "extra_place_description";
    public static final String EXTRA_PLACE_LATITUDE = "extra_place_latitude";
    public static final String EXTRA_PLACE_LONGITUDE = "extra_place_longitude";
    public static final String EXTRA_PLAN_ID = "extra_plan_id";
    private static final long ONSITE_RADAR_REFRESH_INTERVAL_MS = 25_000L;
    private static final long RADAR_ALIGN_HAPTIC_COOLDOWN_MS = 3_000L;
    private static final long RADAR_SOLAR_CACHE_TTL_MS = 60_000L;

    private enum EmptyMode {
        LOGGED_OUT,
        EMPTY_PLANS,
        SYNC_FAILED
    }

    private TourAuthSession authSession;
    private TourInfoApiClient tourInfoApiClient;
    private TravelDepartureHelper departureHelper;
    private NativeLocationHelper nativeLocationHelper;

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

    private LinearLayout layoutTravelPlanListHeaderRow;
    private TextView tvTravelPlanListHeader;
    private MaterialButton btnTravelPlanCreate;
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
    private LinearLayout layoutDepartureProgressBlock;
    private TextView tvDepartureProgressLabel;
    private TextView tvDepartureProgressPill;
    private ProgressBar pbDepartureProgress;
    private LinearLayout layoutDepartureRouteTools;
    private MaterialButton btnSortByNearest;
    private MaterialButton btnResetStopOrder;
    private MaterialButton btnTogglePlanTopology;
    private MaterialButton btnExportPlanLongImage;
    private MaterialButton btnPinPlanShortcut;
    private MaterialButton btnToggleCompanionNotification;
    private MaterialButton btnToggleOnsiteRadar;
    private MaterialButton btnExportSystemCalendar;
    private MaterialButton btnMapsTrip;
    private MaterialButton btnTravelOfflinePack;
    private MaterialButton btnTravelChecklist;
    private MaterialButton btnTravelGpxKml;
    private LinearLayout layoutTravelTopologyPanel;
    private RouteTopologyCanvasView viewTravelTopologyCanvas;
    private TextView tvTravelTopologyHint;
    private MaterialCardView cardTravelSolarLightStrip;
    private TextView tvTravelSolarSummary;
    private TextView tvTravelSolarAction;
    private MaterialCardView cardTravelOnsiteRadar;
    private TextView tvOnsiteRadarTitle;
    private TextView tvOnsiteRadarSubtitle;
    private MaterialButton btnOnsiteRadarRefresh;
    private LinearLayout layoutOnsiteRadarCompassRow;
    private PilgrimBearingDialView viewOnsiteRadarCompassDial;
    private TextView tvOnsiteRadarDirection;
    private TextView tvOnsiteRadarSunHint;
    private LinearLayout layoutOnsiteRadarActions;
    private MaterialButton btnOnsiteRadarTaxiCard;
    private MaterialButton btnOnsiteRadarShoot;
    private MaterialButton btnOnsiteRadarCheckIn;
    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    private volatile boolean offlinePackTaskRunning = false;
    private boolean travelTopologyExpanded = false;
    private boolean onsiteRadarActive = false;
    private boolean onsiteRadarLocating = false;
    private boolean activityResumed = false;
    private final Handler onsiteRadarHandler = new Handler(Looper.getMainLooper());
    private final GhostCameraSensorHelper.SensorListener radarCompassSensor =
            new GhostCameraSensorHelper.SensorListener();
    private boolean radarCompassSensorRunning = false;
    private boolean radarCompassHasFix = false;
    private float lastRadarCompassAzimuth = 0f;
    private boolean radarCompassWasAligned = false;
    private long lastRadarAlignHapticUptimeMs = 0L;
    @Nullable
    private String lastRadarCompassStopKey;
    @Nullable
    private String lastCompassRowThemeKey;
    private boolean lastCompassRowHasArrival = false;
    private boolean lastCompassRowAligned = false;
    @Nullable
    private PilgrimSolarHelper.SolarSchedule cachedRadarSolarSchedule;
    private double cachedRadarSolarLat = Double.NaN;
    private double cachedRadarSolarLng = Double.NaN;
    private long cachedRadarSolarComputedAtMs = 0L;
    @Nullable
    private TourTravelAttractionResult activeSolarFocusStop;
    @Nullable
    private PilgrimSolarHelper.SolarSchedule activeSolarSchedule;
    @Nullable
    private AppThemeStyler.Palette cachedPalette;
    @Nullable
    private TravelOnsiteRadarHelper.RadarSnapshot currentRadarSnapshot;
    @Nullable
    private String onsiteRadarStatusMessage;
    private final Runnable onsiteRadarRefreshRunnable = () -> {
        if (onsiteRadarActive && activityResumed && !isFinishing() && !isDestroyed()) {
            requestOnsiteRadarLocationFix(false);
        }
    };
    @Nullable
    private RouteTopologyHelper.TopologyModel activeTravelTopologyModel;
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
    @NonNull
    private List<TourTravelAttractionResult> currentServerStops = new ArrayList<>();
    @NonNull
    private List<TourTravelAttractionResult> currentDisplayedStops = new ArrayList<>();
    @Nullable
    private ObjectAnimator progressBarAnimator;

    private String currentPlaceName;
    private String currentPlaceAddress;
    private String currentPlaceDescription;
    private double currentPlaceLatitude;
    private double currentPlaceLongitude;
    private boolean hasCurrentPlaceLatitude;
    private boolean hasCurrentPlaceLongitude;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (Boolean.TRUE.equals(granted)) {
                    activateCompanionNotificationForCurrentPlan();
                } else {
                    showToast("未开启通知权限，无法在通知栏显示行中伴随进度");
                }
            });

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), grantMap -> {
                boolean fineGranted = grantMap != null
                        && Boolean.TRUE.equals(grantMap.get(Manifest.permission.ACCESS_FINE_LOCATION));
                boolean coarseGranted = grantMap != null
                        && Boolean.TRUE.equals(grantMap.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (fineGranted || coarseGranted || hasForegroundLocationPermission()) {
                    startOnsiteRadar();
                } else {
                    showToast("未授予定位权限，无法开启现场近点雷达");
                }
            });

    private final ActivityResultLauncher<String> createGpxLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.CreateDocument(PilgrimGpxKmlHelper.MIME_GPX),
                    uri -> {
                        if (uri != null) {
                            performTravelGpxKmlExport(uri, false);
                        }
                    }
            );

    private final ActivityResultLauncher<String> createKmlLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.CreateDocument(PilgrimGpxKmlHelper.MIME_KML),
                    uri -> {
                        if (uri != null) {
                            performTravelGpxKmlExport(uri, true);
                        }
                    }
            );

    private final ActivityResultLauncher<String[]> openGpxKmlLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.OpenDocument(),
                    uri -> {
                        if (uri != null) {
                            performTravelGpxKmlImport(uri);
                        }
                    }
            );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_travel_plan);
        authSession = new TourAuthSession(this);
        tourInfoApiClient = TourManagementBackendConfig.newClient(this);
        departureHelper = new TravelDepartureHelper(this);
        nativeLocationHelper = new NativeLocationHelper(this);
        readCurrentPlaceExtras();
        bindViews();
        applyWindowInsets();
        applyThemeStyling();
        ViewCompat.requestApplyInsets(findViewById(R.id.mainTravelPlans));
        lastLoggedInState = authSession.isLoggedIn();
        lastUserId = authSession.getCurrentAppUserId();
        lastThemeKey = AppThemeStyler.getSavedThemeKey(this);
        displayedRevision = planRevision;
        if (savedInstanceState == null && getIntent().hasExtra(EXTRA_CREATE_PLAN)) {
            showCreateTravelPlanSheet();
            getIntent().removeExtra(EXTRA_CREATE_PLAN);
        }
        loadTravelPlans();
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        String activeThemeKey = AppThemeStyler.getSavedThemeKey(this);
        boolean themeChanged = false;
        if (!activeThemeKey.equals(lastThemeKey)) {
            lastThemeKey = activeThemeKey;
            themeChanged = true;
            applyThemeStyling();
            updatePlanSelectionHighlight();
            if (currentOverview != null) {
                renderPlanOverview(currentOverview);
            }
        }
        boolean currentLoggedIn = authSession != null && authSession.isLoggedIn();
        String currentUserId = authSession == null ? "" : authSession.getCurrentAppUserId();
        if (currentLoggedIn != lastLoggedInState || !currentUserId.equals(lastUserId)
                || displayedRevision != planRevision) {
            displayedRevision = planRevision;
            lastLoggedInState = currentLoggedIn;
            lastUserId = currentUserId;
            loadTravelPlans();
        } else if (!themeChanged && currentOverview != null) {
            reevaluateRadarSnapshotForCurrentPlan();
            renderStopTimeline(currentDisplayedStops, AppThemeStyler.resolvePalette(this));
        }
        if (onsiteRadarActive) {
            if (hasForegroundLocationPermission()) {
                startRadarCompassSensorIfEligible();
                requestOnsiteRadarLocationFix(false);
            } else {
                stopOnsiteRadar(false);
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        activityResumed = false;
        onsiteRadarHandler.removeCallbacks(onsiteRadarRefreshRunnable);
        onsiteRadarLocating = false;
        stopRadarCompassSensor();
        if (nativeLocationHelper != null) {
            nativeLocationHelper.stop();
        }
    }

    @Override
    protected void onDestroy() {
        AppFeedbackBarHelper.dismissActive(this, false);
        super.onDestroy();
        onsiteRadarHandler.removeCallbacksAndMessages(null);
        stopRadarCompassSensor();
        if (nativeLocationHelper != null) {
            nativeLocationHelper.stop();
        }
        if (progressBarAnimator != null) {
            progressBarAnimator.cancel();
            progressBarAnimator = null;
        }
        if (tourInfoApiClient != null) {
            tourInfoApiClient.cancelAll();
        }
        backgroundExecutor.shutdown();
    }

    @Override
    public void finish() {
        super.finish();
        UiMotionHelper.applyBackTransition(this);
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

        layoutTravelPlanListHeaderRow = findViewById(R.id.layoutTravelPlanListHeaderRow);
        tvTravelPlanListHeader = findViewById(R.id.tvTravelPlanListHeader);
        btnMapsTrip = findViewById(R.id.btnMapsTrip);
        if (btnMapsTrip != null) {
            UiMotionHelper.attachSpringPress(btnMapsTrip);
            btnMapsTrip.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                TourTravelPlanOverviewResult plan = currentOverview != null && currentOverview.getPlan() != null
                        && currentOverview.getPlan().getId() == selectedPlanId ? currentOverview : null;
                new MapsTripSheet(this, plan, this::loadTravelPlans).show();
            });
        }
        btnTravelPlanCreate = findViewById(R.id.btnTravelPlanCreate);
        layoutTravelPlanList = findViewById(R.id.layoutTravelPlanList);

        if (btnTravelPlanCreate != null) {
            UiMotionHelper.attachSpringPress(btnTravelPlanCreate);
            btnTravelPlanCreate.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                showCreateTravelPlanSheet();
            });
        }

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
        layoutDepartureProgressBlock = findViewById(R.id.layoutDepartureProgressBlock);
        tvDepartureProgressLabel = findViewById(R.id.tvDepartureProgressLabel);
        tvDepartureProgressPill = findViewById(R.id.tvDepartureProgressPill);
        pbDepartureProgress = findViewById(R.id.pbDepartureProgress);
        layoutDepartureRouteTools = findViewById(R.id.layoutDepartureRouteTools);
        btnSortByNearest = findViewById(R.id.btnSortByNearest);
        btnResetStopOrder = findViewById(R.id.btnResetStopOrder);
        btnTogglePlanTopology = findViewById(R.id.btnTogglePlanTopology);
        btnExportPlanLongImage = findViewById(R.id.btnExportPlanLongImage);
        btnPinPlanShortcut = findViewById(R.id.btnPinPlanShortcut);
        btnToggleCompanionNotification = findViewById(R.id.btnToggleCompanionNotification);
        btnToggleOnsiteRadar = findViewById(R.id.btnToggleOnsiteRadar);
        btnExportSystemCalendar = findViewById(R.id.btnExportSystemCalendar);
        btnTravelOfflinePack = findViewById(R.id.btnTravelOfflinePack);
        btnTravelChecklist = findViewById(R.id.btnTravelChecklist);
        btnTravelGpxKml = findViewById(R.id.btnTravelGpxKml);
        layoutTravelTopologyPanel = findViewById(R.id.layoutTravelTopologyPanel);
        viewTravelTopologyCanvas = findViewById(R.id.viewTravelTopologyCanvas);
        tvTravelTopologyHint = findViewById(R.id.tvTravelTopologyHint);
        cardTravelSolarLightStrip = findViewById(R.id.cardTravelSolarLightStrip);
        tvTravelSolarSummary = findViewById(R.id.tvTravelSolarSummary);
        tvTravelSolarAction = findViewById(R.id.tvTravelSolarAction);
        cardTravelOnsiteRadar = findViewById(R.id.cardTravelOnsiteRadar);
        tvOnsiteRadarTitle = findViewById(R.id.tvOnsiteRadarTitle);
        tvOnsiteRadarSubtitle = findViewById(R.id.tvOnsiteRadarSubtitle);
        btnOnsiteRadarRefresh = findViewById(R.id.btnOnsiteRadarRefresh);
        layoutOnsiteRadarCompassRow = findViewById(R.id.layoutOnsiteRadarCompassRow);
        viewOnsiteRadarCompassDial = findViewById(R.id.viewOnsiteRadarCompassDial);
        tvOnsiteRadarDirection = findViewById(R.id.tvOnsiteRadarDirection);
        tvOnsiteRadarSunHint = findViewById(R.id.tvOnsiteRadarSunHint);
        layoutOnsiteRadarActions = findViewById(R.id.layoutOnsiteRadarActions);
        btnOnsiteRadarTaxiCard = findViewById(R.id.btnOnsiteRadarTaxiCard);
        btnOnsiteRadarShoot = findViewById(R.id.btnOnsiteRadarShoot);
        btnOnsiteRadarCheckIn = findViewById(R.id.btnOnsiteRadarCheckIn);
        layoutTravelTimeline = findViewById(R.id.layoutTravelTimeline);
        layoutTravelTimelineEmpty = findViewById(R.id.layoutTravelTimelineEmpty);
        ivTimelineEmptyPin = findViewById(R.id.ivTimelineEmptyPin);
        tvTravelTimelineEmpty = findViewById(R.id.tvTravelTimelineEmpty);

        findViewById(R.id.btnTravelPlanManage).setOnClickListener(view -> {
            int planId = selectedPlanId;
            int request = ++managementRequestId;
            new TravelPlanActions(this, authSession, tourInfoApiClient,
                    () -> request == managementRequestId && selectedPlanId == planId,
                    this::showToast, this::loadTravelPlans).inspect(planId, TravelPlanCommand.MANAGE);
        });
        if (cardTravelSolarLightStrip != null) {
            UiMotionHelper.attachSpringPress(cardTravelSolarLightStrip);
            cardTravelSolarLightStrip.setOnClickListener(view -> {
                if (activeSolarFocusStop == null
                        || !TravelDepartureHelper.hasValidCoordinates(activeSolarFocusStop)
                        || activeSolarFocusStop.getLatitude() == null
                        || activeSolarFocusStop.getLongitude() == null) {
                    return;
                }
                UiMotionHelper.tick(view);
                PilgrimSolarHelper.SolarSchedule freshSchedule = PilgrimSolarHelper.compute(
                        activeSolarFocusStop.getLatitude().doubleValue(),
                        activeSolarFocusStop.getLongitude().doubleValue(),
                        System.currentTimeMillis()
                );
                activeSolarSchedule = freshSchedule;
                applySolarLightStripStyle(activeSolarFocusStop, freshSchedule, AppThemeStyler.resolvePalette(this));
                showSolarLightScheduleSheet(activeSolarFocusStop, freshSchedule);
            });
        }

        if (btnSortByNearest != null) {
            UiMotionHelper.attachSpringPress(btnSortByNearest);
            btnSortByNearest.setOnClickListener(view -> {
                UiMotionHelper.confirm(view);
                sortCurrentStopsByNearestDistance();
            });
        }
        if (btnResetStopOrder != null) {
            UiMotionHelper.attachSpringPress(btnResetStopOrder);
            btnResetStopOrder.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                resetCurrentStopsOrder();
            });
        }
        if (btnTogglePlanTopology != null) {
            UiMotionHelper.attachSpringPress(btnTogglePlanTopology);
            btnTogglePlanTopology.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                toggleTravelTopologyPanel();
            });
        }
        if (btnExportPlanLongImage != null) {
            UiMotionHelper.attachSpringPress(btnExportPlanLongImage);
            btnExportPlanLongImage.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openTravelPlanLongImageSheet();
            });
        }
        if (viewTravelTopologyCanvas != null) {
            viewTravelTopologyCanvas.setOnNodeSelectedListener((nodeIndex, stop) -> {
                if (tvTravelTopologyHint == null || stop == null) {
                    return;
                }
                int displayNum = (activeTravelTopologyModel != null
                        && activeTravelTopologyModel.nodes != null
                        && nodeIndex >= 0
                        && nodeIndex < activeTravelTopologyModel.nodes.size())
                        ? activeTravelTopologyModel.nodes.get(nodeIndex).displayNumber
                        : (nodeIndex + 1);
                String statusLabel = stop.completed ? "✓ 已打卡" : "待打卡";
                String hint = !isBlank(stop.sublabel)
                        ? ("#" + displayNum + " · " + stop.label + " · " + statusLabel + " · " + stop.sublabel)
                        : ("#" + displayNum + " · " + stop.label + " · " + statusLabel);
                tvTravelTopologyHint.setText(hint);
            });
        }
        if (btnPinPlanShortcut != null) {
            UiMotionHelper.attachSpringPress(btnPinPlanShortcut);
            btnPinPlanShortcut.setOnClickListener(view -> {
                UiMotionHelper.confirm(view);
                pinCurrentPlanToHomeScreen();
            });
        }
        if (btnToggleCompanionNotification != null) {
            UiMotionHelper.attachSpringPress(btnToggleCompanionNotification);
            btnToggleCompanionNotification.setOnClickListener(view -> {
                UiMotionHelper.confirm(view);
                handleCompanionNotificationToggle();
            });
        }
        if (btnToggleOnsiteRadar != null) {
            UiMotionHelper.attachSpringPress(btnToggleOnsiteRadar);
            btnToggleOnsiteRadar.setOnClickListener(view -> {
                UiMotionHelper.confirm(view);
                handleOnsiteRadarToggle();
            });
        }
        if (btnOnsiteRadarRefresh != null) {
            UiMotionHelper.attachSpringPress(btnOnsiteRadarRefresh);
            btnOnsiteRadarRefresh.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                requestOnsiteRadarLocationFix(true);
            });
        }
        if (btnOnsiteRadarTaxiCard != null) {
            UiMotionHelper.attachSpringPress(btnOnsiteRadarTaxiCard);
            btnOnsiteRadarTaxiCard.setOnClickListener(view -> {
                if (currentRadarSnapshot != null) {
                    TourTravelAttractionResult target = currentRadarSnapshot.nearestUncheckedStop != null
                            ? currentRadarSnapshot.nearestUncheckedStop
                            : currentRadarSnapshot.nearestAnyStop;
                    if (target != null) {
                        UiMotionHelper.tick(view);
                        openTaxiCardForStop(target);
                    }
                }
            });
        }
        if (btnOnsiteRadarShoot != null) {
            UiMotionHelper.attachSpringPress(btnOnsiteRadarShoot);
            btnOnsiteRadarShoot.setOnClickListener(view -> {
                if (currentRadarSnapshot != null && currentRadarSnapshot.nearestUncheckedStop != null) {
                    UiMotionHelper.tick(view);
                    openGhostCameraForStop(currentRadarSnapshot.nearestUncheckedStop);
                }
            });
        }
        if (btnOnsiteRadarCheckIn != null) {
            UiMotionHelper.attachSpringPress(btnOnsiteRadarCheckIn);
            btnOnsiteRadarCheckIn.setOnClickListener(this::handleOnsiteRadarArrivalCheckIn);
        }
        if (btnExportSystemCalendar != null) {
            UiMotionHelper.attachSpringPress(btnExportSystemCalendar);
            btnExportSystemCalendar.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                exportCurrentPlanToSystemCalendar();
            });
        }
        if (btnTravelOfflinePack != null) {
            UiMotionHelper.attachSpringPress(btnTravelOfflinePack);
            btnTravelOfflinePack.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                showOfflinePackSheet();
            });
        }
        if (btnTravelChecklist != null) {
            UiMotionHelper.attachSpringPress(btnTravelChecklist);
            btnTravelChecklist.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openPlanChecklistSheet();
            });
        }
        if (btnTravelGpxKml != null) {
            UiMotionHelper.attachSpringPress(btnTravelGpxKml);
            btnTravelGpxKml.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                showGpxKmlActionSheet();
            });
        }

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
        AgentAssistantSheet.show(this, buildAgentContextSnapshot(null));
    }

    private void openAgentForStop(@NonNull TourTravelAttractionResult stop) {
        AgentAssistantActivity.launch(this, buildAgentContextSnapshot(stop));
    }

    @NonNull
    private TourAgentModels.AgentContextSnapshot buildAgentContextSnapshot(
            @Nullable TourTravelAttractionResult focusedStop
    ) {
        String planTitle = "";
        List<TourAgentModels.AgentStopItem> stops = new ArrayList<>();
        if (currentOverview != null && currentOverview.getPlan() != null
                && currentOverview.getPlan().getPlanName() != null) {
            planTitle = currentOverview.getPlan().getPlanName();
        }
        List<TourTravelAttractionResult> sourceStops = !currentDisplayedStops.isEmpty()
                ? currentDisplayedStops
                : (currentOverview == null ? null : currentOverview.getAttractions());
        if (sourceStops != null) {
            for (TourTravelAttractionResult a : sourceStops) {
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

        if (focusedStop != null) {
            String stopName = valueOrDefault(focusedStop.getAttractionName(), valueOrDefault(currentPlaceName, "当前站点"));
            String stopAddress = !isBlank(focusedStop.getAddress())
                    ? focusedStop.getAddress().trim()
                    : currentPlaceAddress;
            Double stopLat = TravelDepartureHelper.hasValidCoordinates(focusedStop)
                    ? focusedStop.getLatitude()
                    : (hasCurrentPlaceLatitude ? currentPlaceLatitude : null);
            Double stopLng = TravelDepartureHelper.hasValidCoordinates(focusedStop)
                    ? focusedStop.getLongitude()
                    : (hasCurrentPlaceLongitude ? currentPlaceLongitude : null);
            String prompt = isBlank(planTitle)
                    ? String.format(Locale.CHINA, "我现在在「%s」，请介绍这里的巡礼机位、拍照角度建议和附近顺路打卡点", stopName)
                    : String.format(Locale.CHINA, "我现在在「%s」（所属计划：%s），请介绍这里的巡礼机位、拍照角度建议和附近顺路打卡点", stopName, planTitle.trim());
            return new TourAgentModels.AgentContextSnapshot(
                    "travel_plan",
                    "",
                    0,
                    stopName,
                    stopAddress,
                    stopLat,
                    stopLng,
                    selectedPlanId,
                    planTitle,
                    stops,
                    null,
                    prompt,
                    "ask_scene"
            );
        }

        return new TourAgentModels.AgentContextSnapshot(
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
    }

    private void applyThemeStyling() {
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainTravelPlans));
        updateHeaderBadge(currentHeaderBadge);

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        cachedPalette = palette;
        stylePrimaryActionButton(btnTravelEmptyAction, palette);
        if (btnMapsTrip != null) {
            AppThemeStyler.stylePrimaryFilledButton(btnMapsTrip, palette);
            btnMapsTrip.setIconTint(ColorStateList.valueOf(palette.primaryButtonFg));
        }
        if (btnTravelPlanCreate != null) {
            styleCreatePlanPillButton(btnTravelPlanCreate, palette);
        }
        styleMetricPill(tvMetricAttractions, palette);
        styleMetricPill(tvMetricRoutes, palette);
        styleMetricPill(tvMetricHotels, palette);
        styleInsetContainer(layoutDetailSummaryBlock, palette);
        styleInsetContainer(layoutTravelTimelineEmpty, palette);
        if (layoutDepartureProgressBlock != null) {
            styleInsetContainer(layoutDepartureProgressBlock, palette);
        }
        if (tvDepartureProgressLabel != null) {
            tvDepartureProgressLabel.setTextColor(palette.textPrimary);
        }
        if (btnSortByNearest != null) {
            styleCreatePlanPillButton(btnSortByNearest, palette);
        }
        if (btnResetStopOrder != null) {
            styleOutlinePillButton(btnResetStopOrder, palette);
        }
        if (btnTogglePlanTopology != null) {
            updateToggleTopologyButtonStyle(palette);
        }
        if (btnExportPlanLongImage != null) {
            styleOutlinePillButton(btnExportPlanLongImage, palette);
        }
        if (btnPinPlanShortcut != null) {
            styleOutlinePillButton(btnPinPlanShortcut, palette);
        }
        if (btnToggleCompanionNotification != null) {
            updateCompanionNotificationButton(palette);
        }
        if (btnToggleOnsiteRadar != null) {
            updateOnsiteRadarButton(palette);
        }
        if (viewOnsiteRadarCompassDial != null) {
            viewOnsiteRadarCompassDial.setThemeColors(
                    palette.primary,
                    emeraldSolidColor(palette),
                    palette.surfaceElevated,
                    withAlpha(palette.stroke, palette.isDark ? 210 : 225)
            );
        }
        if (cardTravelSolarLightStrip != null) {
            updateSolarLightStrip(currentDisplayedStops, palette);
        }
        if (cardTravelOnsiteRadar != null) {
            renderOnsiteRadarCard(palette);
        }
        if (btnExportSystemCalendar != null) {
            styleOutlinePillButton(btnExportSystemCalendar, palette);
        }
        if (btnTravelOfflinePack != null) {
            updateOfflinePackButton(palette);
        }
        if (btnTravelChecklist != null) {
            updateChecklistButton(palette);
        }
        if (btnTravelGpxKml != null) {
            styleOutlinePillButton(btnTravelGpxKml, palette);
        }
        if (tvTravelTopologyHint != null) {
            tvTravelTopologyHint.setTextColor(palette.textSecondary);
        }
        if (viewTravelTopologyCanvas != null && activeTravelTopologyModel != null) {
            viewTravelTopologyCanvas.setTopologyModel(activeTravelTopologyModel, palette);
        }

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
        int requestedPlanId = getIntent().getIntExtra(EXTRA_PLAN_ID, 0);
        if (requestedPlanId > 0) {
            selectedPlanId = requestedPlanId;
        }
    }

    private void loadTravelPlans() {
        int request = ++activeListRequestId;
        selectedPlanId = authSession.getCurrentAppUserId().equals(lastUserId) ? selectedPlanId : 0;
        activeOverviewRequestId++;
        managementRequestId++;
        currentOverview = null;
        updateAddPlaceButton();
        findViewById(R.id.btnTravelPlanManage).setVisibility(View.GONE);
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

        String sessionCredential = authSession.getToken();
        tourInfoApiClient.listPendingPlans(authSession, new TourInfoApiClient.ApiCallback<List<TourTravelPlanResult>>() {
            @Override
            public void onSuccess(List<TourTravelPlanResult> data) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (request != activeListRequestId || !sessionCredential.equals(authSession.getToken())) return;
                    renderPlanList(data);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                if (!sessionCredential.equals(authSession.getToken()) || request != activeListRequestId) return;
                if (handleAuthFailureIfNeeded(exception)) {
                    return;
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (request != activeListRequestId || !sessionCredential.equals(authSession.getToken())) return;
                    showEmptyState(EmptyMode.SYNC_FAILED);
                });
            }
        });
    }

    private void renderPlanList(@NonNull List<TourTravelPlanResult> plans) {
        pbTravelSync.setVisibility(View.GONE);
        layoutTravelPlanList.removeAllViews();

        if (plans.isEmpty()) {
            showEmptyState(EmptyMode.EMPTY_PLANS);
            return;
        }

        int totalCount = plans.size();
        updateHeaderBadge(String.format(Locale.CHINA, "已同步 %d 个", totalCount));
        cardTravelEmpty.setVisibility(View.GONE);
        cardTravelPlanStatus.setVisibility(View.VISIBLE);
        if (layoutTravelPlanListHeaderRow != null) {
            layoutTravelPlanListHeaderRow.setVisibility(View.VISIBLE);
        }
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
                pillBg.setColor(selected ? palette.primaryButtonBg : palette.softPrimaryBg);
                iconPill.setBackground(pillBg);
            }
            if (ivIcon != null) {
                ivIcon.setImageTintList(ColorStateList.valueOf(selected ? palette.primaryButtonFg : palette.primary));
            }
            if (tvSelectedBadge != null) {
                if (selected) {
                    GradientDrawable badgeBg = new GradientDrawable();
                    badgeBg.setShape(GradientDrawable.RECTANGLE);
                    badgeBg.setCornerRadius(dp(999));
                    badgeBg.setColor(palette.primaryButtonBg);
                    tvSelectedBadge.setBackground(badgeBg);
                    tvSelectedBadge.setTextColor(palette.primaryButtonFg);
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
        currentOverview = null;
        findViewById(R.id.btnTravelPlanManage).setVisibility(View.GONE);
        final int requestId = ++activeOverviewRequestId;
        String sessionCredential = authSession.getToken();
        updatePlanSelectionHighlight();
        updateAddPlaceButton();
        showDetailLoadingState();

        tourInfoApiClient.getTravelPlanOverview(planId, sessionCredential, new TourInfoApiClient.ApiCallback<TourTravelPlanOverviewResult>() {
            @Override
            public void onSuccess(TourTravelPlanOverviewResult data) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || requestId != activeOverviewRequestId) {
                        return;
                    }
                    if (!sessionCredential.equals(authSession.getToken())) return;
                    currentOverview = data;
                    renderPlanOverview(data);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                if (!sessionCredential.equals(authSession.getToken()) || requestId != activeOverviewRequestId) return;
                if (handleAuthFailureIfNeeded(exception)) {
                    return;
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || requestId != activeOverviewRequestId) {
                        return;
                    }
                    TourTravelPlanOverviewResult cached =
                            TravelOfflinePackHelper.loadCachedOverview(TravelPlanActivity.this, planId);
                    if (cached != null && cached.getPlan() != null) {
                        currentOverview = cached;
                        updateHeaderBadge("离线模式");
                        cardTravelPlanStatus.setVisibility(View.VISIBLE);
                        pbTravelSync.setVisibility(View.GONE);
                        tvTravelPlanStatus.setText("已载入离线巡礼急救包（无网/飞行模式可用）");
                        renderPlanOverview(cached);
                        AppFeedbackBarHelper.show(
                                TravelPlanActivity.this,
                                "已载入离线巡礼急救包（无网/飞行模式可用）",
                                AppFeedbackBarHelper.Tone.SUCCESS
                        );
                        return;
                    }
                    currentOverview = null;
                    showDetailFallbackText("计划详情暂时无法同步，请稍后重试。");
                });
            }
        });
    }

    private void showDetailLoadingState() {
        currentServerStops = new ArrayList<>();
        currentDisplayedStops = new ArrayList<>();
        activeTravelTopologyModel = null;
        travelTopologyExpanded = false;
        if (layoutTravelTopologyPanel != null) {
            layoutTravelTopologyPanel.setVisibility(View.GONE);
        }
        clearSolarLightStrip();
        if (cardTravelOnsiteRadar != null) {
            cardTravelOnsiteRadar.setVisibility(View.GONE);
        }
        tvDetailPlanStatus.setVisibility(View.GONE);
        layoutDetailOverviewHeader.setVisibility(View.GONE);
        layoutTimelineHeader.setVisibility(View.GONE);
        if (layoutDepartureProgressBlock != null) {
            layoutDepartureProgressBlock.setVisibility(View.GONE);
        }
        layoutTravelTimeline.setVisibility(View.GONE);
        layoutTravelTimelineEmpty.setVisibility(View.GONE);
        tvTravelPlanDetail.setVisibility(View.VISIBLE);
        tvTravelPlanDetail.setText("正在加载计划详情...");
    }

    private void showDetailFallbackText(@NonNull String message) {
        currentServerStops = new ArrayList<>();
        currentDisplayedStops = new ArrayList<>();
        activeTravelTopologyModel = null;
        travelTopologyExpanded = false;
        if (layoutTravelTopologyPanel != null) {
            layoutTravelTopologyPanel.setVisibility(View.GONE);
        }
        clearSolarLightStrip();
        if (cardTravelOnsiteRadar != null) {
            cardTravelOnsiteRadar.setVisibility(View.GONE);
        }
        tvDetailPlanStatus.setVisibility(View.GONE);
        layoutDetailOverviewHeader.setVisibility(View.GONE);
        layoutTimelineHeader.setVisibility(View.GONE);
        if (layoutDepartureProgressBlock != null) {
            layoutDepartureProgressBlock.setVisibility(View.GONE);
        }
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
        boolean editable = authSession.ownsTravelPlan(plan) && plan.getId() == selectedPlanId
                && TourAgentApiClient.isTravelPlanWritableStatus(plan.getTravelStatus());
        findViewById(R.id.btnTravelPlanManage).setVisibility(editable ? View.VISIBLE : View.GONE);
        updateAddPlaceButton();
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
        currentServerStops = new ArrayList<>(attractions);
        currentDisplayedStops = departureHelper != null
                ? departureHelper.applySavedOrder(selectedPlanId, currentServerStops)
                : new ArrayList<>(currentServerStops);
        int attractionCount = currentDisplayedStops.size();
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

        reevaluateRadarSnapshotForCurrentPlan();
        renderStopTimeline(currentDisplayedStops, palette);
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
            activeTravelTopologyModel = null;
            if (layoutTravelTopologyPanel != null) {
                layoutTravelTopologyPanel.setVisibility(View.GONE);
            }
            clearSolarLightStrip();
            if (cardTravelOnsiteRadar != null) {
                cardTravelOnsiteRadar.setVisibility(View.GONE);
            }
            if (layoutDepartureProgressBlock != null) {
                layoutDepartureProgressBlock.setVisibility(View.GONE);
            }
            if (selectedPlanId > 0 && currentOverview != null && currentOverview.getPlan() != null) {
                DepartureNotificationHelper.savePlanStopsSnapshot(
                        this,
                        selectedPlanId,
                        valueOrDefault(currentOverview.getPlan().getPlanName(), "巡礼行程"),
                        new ArrayList<>()
                );
            }
            layoutTravelTimeline.setVisibility(View.GONE);
            layoutTravelTimelineEmpty.setVisibility(View.VISIBLE);
            styleInsetContainer(layoutTravelTimelineEmpty, palette);
            ivTimelineEmptyPin.setImageTintList(ColorStateList.valueOf(palette.primary));
            tvTravelTimelineEmpty.setTextColor(palette.textSecondary);
            return;
        }

        layoutTravelTimelineEmpty.setVisibility(View.GONE);
        layoutTravelTimeline.setVisibility(View.VISIBLE);
        if (layoutDepartureProgressBlock != null) {
            layoutDepartureProgressBlock.setVisibility(View.VISIBLE);
            styleInsetContainer(layoutDepartureProgressBlock, palette);
            updateDepartureProgressSection(attractions, palette, false);
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        int railColor = withAlpha(palette.primary, palette.isDark ? 96 : 68);
        int insetStrokeColor = withAlpha(palette.stroke, palette.isDark ? 185 : 210);
        int count = attractions.size();

        for (int i = 0; i < count; i++) {
            final int stopIndex = i;
            final TourTravelAttractionResult attraction = attractions.get(i);
            final boolean isChecked = departureHelper != null
                    && departureHelper.isStopChecked(selectedPlanId, attraction);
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
            TextView tvStopCheckInPill = nodeView.findViewById(R.id.tvStopCheckInPill);
            LinearLayout layoutStopReorderGroup = nodeView.findViewById(R.id.layoutStopReorderGroup);
            TextView btnStopMoveUp = nodeView.findViewById(R.id.btnStopMoveUp);
            TextView btnStopMoveDown = nodeView.findViewById(R.id.btnStopMoveDown);
            View viewStopActionDivider = nodeView.findViewById(R.id.viewStopActionDivider);
            LinearLayout layoutStopQuickActions = nodeView.findViewById(R.id.layoutStopQuickActions);
            TextView btnStopActionNavigate = nodeView.findViewById(R.id.btnStopActionNavigate);
            TextView btnStopActionRecognize = nodeView.findViewById(R.id.btnStopActionRecognize);
            TextView btnStopActionGhostCamera = nodeView.findViewById(R.id.btnStopActionGhostCamera);
            TextView btnStopActionAskAgent = nodeView.findViewById(R.id.btnStopActionAskAgent);

            topLine.setBackgroundColor(railColor);
            bottomLine.setBackgroundColor(railColor);
            topLine.setVisibility(i == 0 ? View.INVISIBLE : View.VISIBLE);
            bottomLine.setVisibility(i == count - 1 ? View.INVISIBLE : View.VISIBLE);

            cardStop.setCardBackgroundColor(palette.surfaceElevated);
            cardStop.setStrokeWidth(Math.max(1, dp(1)));
            cardStop.setCardElevation(0f);
            if (i == count - 1 && cardStop.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) cardStop.getLayoutParams();
                lp.bottomMargin = 0;
                cardStop.setLayoutParams(lp);
            }

            applyStopCheckedVisuals(
                    tvStopNumber,
                    cardStop,
                    tvStopCheckInPill,
                    stopIndex,
                    isChecked,
                    insetStrokeColor,
                    palette
            );

            tvStopName.setText(valueOrDefault(attraction.getAttractionName(), "未命名地点"));
            tvStopName.setTextColor(palette.textPrimary);

            boolean hasCoordinates = TravelDepartureHelper.hasValidCoordinates(attraction);
            TravelOnsiteRadarHelper.StopDistance liveDistance = (onsiteRadarActive && currentRadarSnapshot != null)
                    ? currentRadarSnapshot.distancesByKey.get(TravelDepartureHelper.buildStopKey(attraction))
                    : null;
            if (liveDistance != null) {
                tvStopBadge.setVisibility(View.GONE);
                if (tvStopName.getParent() instanceof LinearLayout) {
                    LinearLayout headerRow = (LinearLayout) tvStopName.getParent();
                    TextView tvDistancePill = new TextView(this);
                    tvDistancePill.setText(liveDistance.formattedBadge);
                    tvDistancePill.setTextSize(10.5f);
                    tvDistancePill.setTypeface(null, Typeface.BOLD);
                    tvDistancePill.setIncludeFontPadding(false);
                    tvDistancePill.setMaxLines(1);
                    tvDistancePill.setEllipsize(TextUtils.TruncateAt.END);
                    tvDistancePill.setPadding(dp(8), dp(3), dp(8), dp(3));
                    styleOnsiteRadarDistanceBadge(tvDistancePill, liveDistance.withinArrivalRadius, palette);
                    LinearLayout.LayoutParams distLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    );
                    distLp.setMarginStart(dp(8));
                    headerRow.addView(tvDistancePill, distLp);
                }
            } else {
                tvStopBadge.setVisibility(View.VISIBLE);
                tvStopBadge.setText(hasCoordinates ? "含坐标" : "待前往");
                styleStopBadge(tvStopBadge, hasCoordinates, palette);
            }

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

            if (tvStopCheckInPill != null) {
                UiMotionHelper.attachSpringPress(tvStopCheckInPill);
                tvStopCheckInPill.setOnClickListener(view -> {
                    if (departureHelper == null || selectedPlanId <= 0) {
                        return;
                    }
                    boolean nowChecked = departureHelper.toggleStopChecked(selectedPlanId, attraction);
                    AppThemeStyler.Palette activePalette = AppThemeStyler.resolvePalette(this);
                    int activeInsetStroke = withAlpha(activePalette.stroke, activePalette.isDark ? 185 : 210);
                    applyStopCheckedVisuals(
                            tvStopNumber,
                            cardStop,
                            tvStopCheckInPill,
                            stopIndex,
                            nowChecked,
                            activeInsetStroke,
                            activePalette
                    );
                    if (nowChecked) {
                        UiMotionHelper.confirm(tvStopCheckInPill);
                        UiMotionHelper.pulseMorph(tvStopCheckInPill);
                        UiMotionHelper.pulseMorph(tvStopNumber);
                    } else {
                        UiMotionHelper.tick(tvStopCheckInPill);
                        UiMotionHelper.pulseMorph(tvStopCheckInPill);
                    }
                    if (onsiteRadarActive && currentRadarSnapshot != null) {
                        reevaluateRadarSnapshotForCurrentPlan();
                    }
                    TravelDepartureHelper.ProgressSummary summary =
                            updateDepartureProgressSection(currentDisplayedStops, activePalette, true);
                    if (nowChecked && summary != null && summary.isAllCompleted) {
                        UiMotionHelper.pulseMorph(tvDepartureProgressPill);
                    }
                    String stopKey = TravelDepartureHelper.buildStopKey(attraction);
                    String stopName = valueOrDefault(attraction.getAttractionName(), "当前站点");
                    showStopCheckInUndoBar(selectedPlanId, stopKey, stopName, nowChecked);
                });
            }

            if (layoutStopReorderGroup != null) {
                if (count > 1) {
                    layoutStopReorderGroup.setVisibility(View.VISIBLE);
                    boolean canMoveUp = stopIndex > 0;
                    boolean canMoveDown = stopIndex < count - 1;
                    if (btnStopMoveUp != null) {
                        styleReorderControlPill(btnStopMoveUp, canMoveUp, palette);
                        btnStopMoveUp.setEnabled(canMoveUp);
                        if (canMoveUp) {
                            UiMotionHelper.attachSpringPress(btnStopMoveUp);
                            btnStopMoveUp.setOnClickListener(view -> {
                                UiMotionHelper.tick(view);
                                moveDisplayedStop(stopIndex, -1);
                            });
                        } else {
                            btnStopMoveUp.setOnClickListener(null);
                        }
                    }
                    if (btnStopMoveDown != null) {
                        styleReorderControlPill(btnStopMoveDown, canMoveDown, palette);
                        btnStopMoveDown.setEnabled(canMoveDown);
                        if (canMoveDown) {
                            UiMotionHelper.attachSpringPress(btnStopMoveDown);
                            btnStopMoveDown.setOnClickListener(view -> {
                                UiMotionHelper.tick(view);
                                moveDisplayedStop(stopIndex, 1);
                            });
                        } else {
                            btnStopMoveDown.setOnClickListener(null);
                        }
                    }
                } else {
                    layoutStopReorderGroup.setVisibility(View.GONE);
                }
            }

            if (viewStopActionDivider != null) {
                viewStopActionDivider.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 115 : 145));
            }

            if (btnStopActionNavigate != null) {
                btnStopActionNavigate.setText("导航");
                btnStopActionNavigate.setTextSize(11f);
                btnStopActionNavigate.setPadding(dp(3), dp(6), dp(3), dp(6));
                styleStopQuickActionPill(btnStopActionNavigate, true, palette);
                UiMotionHelper.attachSpringPress(btnStopActionNavigate);
                btnStopActionNavigate.setOnClickListener(view -> {
                    UiMotionHelper.tick(view);
                    openStopMapNavigation(attraction);
                });
            }
            if (btnStopActionRecognize != null) {
                btnStopActionRecognize.setText("识图");
                btnStopActionRecognize.setTextSize(11f);
                btnStopActionRecognize.setPadding(dp(3), dp(6), dp(3), dp(6));
                styleStopQuickActionPill(btnStopActionRecognize, false, palette);
                UiMotionHelper.attachSpringPress(btnStopActionRecognize);
                btnStopActionRecognize.setOnClickListener(view -> {
                    UiMotionHelper.tick(view);
                    openOnSiteRecognition();
                });
            }
            if (btnStopActionGhostCamera != null) {
                btnStopActionGhostCamera.setTextSize(11f);
                btnStopActionGhostCamera.setPadding(dp(3), dp(6), dp(3), dp(6));
                styleStopQuickActionPill(btnStopActionGhostCamera, false, palette);
                UiMotionHelper.attachSpringPress(btnStopActionGhostCamera);
                btnStopActionGhostCamera.setOnClickListener(view -> {
                    UiMotionHelper.tick(view);
                    openGhostCameraForStop(attraction);
                });
            }
            if (layoutStopQuickActions != null) {
                TextView btnStopActionTaxiCard = new TextView(this);
                btnStopActionTaxiCard.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                btnStopActionTaxiCard.setText("问路卡");
                btnStopActionTaxiCard.setTextSize(11f);
                btnStopActionTaxiCard.setTypeface(null, Typeface.BOLD);
                btnStopActionTaxiCard.setIncludeFontPadding(false);
                btnStopActionTaxiCard.setGravity(Gravity.CENTER);
                btnStopActionTaxiCard.setMaxLines(1);
                btnStopActionTaxiCard.setEllipsize(TextUtils.TruncateAt.END);
                btnStopActionTaxiCard.setMinWidth(0);
                btnStopActionTaxiCard.setMinHeight(dp(32));
                btnStopActionTaxiCard.setPadding(dp(3), dp(6), dp(3), dp(6));
                btnStopActionTaxiCard.setClickable(true);
                btnStopActionTaxiCard.setFocusable(true);
                styleStopQuickActionPill(btnStopActionTaxiCard, false, palette);
                UiMotionHelper.attachSpringPress(btnStopActionTaxiCard);
                btnStopActionTaxiCard.setOnClickListener(view -> {
                    UiMotionHelper.tick(view);
                    openTaxiCardForStop(attraction);
                });
                LinearLayout.LayoutParams taxiLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                );
                taxiLp.setMarginEnd(dp(4));
                int insertIndex = btnStopActionAskAgent != null
                        ? layoutStopQuickActions.indexOfChild(btnStopActionAskAgent)
                        : -1;
                if (insertIndex >= 0) {
                    layoutStopQuickActions.addView(btnStopActionTaxiCard, insertIndex, taxiLp);
                } else {
                    layoutStopQuickActions.addView(btnStopActionTaxiCard, taxiLp);
                }
            }
            if (btnStopActionAskAgent != null) {
                btnStopActionAskAgent.setTextSize(11f);
                btnStopActionAskAgent.setPadding(dp(3), dp(6), dp(3), dp(6));
                styleStopQuickActionPill(btnStopActionAskAgent, false, palette);
                UiMotionHelper.attachSpringPress(btnStopActionAskAgent);
                btnStopActionAskAgent.setOnClickListener(view -> {
                    UiMotionHelper.tick(view);
                    openAgentForStop(attraction);
                });
            }

            layoutTravelTimeline.addView(nodeView);
        }
    }

    @Nullable
    private TravelDepartureHelper.ProgressSummary updateDepartureProgressSection(
            @NonNull List<TourTravelAttractionResult> stops,
            @NonNull AppThemeStyler.Palette palette,
            boolean animateProgress
    ) {
        if (departureHelper == null || layoutDepartureProgressBlock == null) {
            return null;
        }
        TravelDepartureHelper.ProgressSummary summary =
                departureHelper.calculateProgress(selectedPlanId, stops);

        if (tvDepartureProgressLabel != null) {
            tvDepartureProgressLabel.setText(summary.isAllCompleted ? "出发打卡进度 · 已全部完成" : "出发打卡进度");
            tvDepartureProgressLabel.setTextColor(palette.textPrimary);
        }

        if (tvDepartureProgressPill != null) {
            String pillText = summary.isAllCompleted
                    ? String.format(Locale.CHINA, "✓ 已打卡 %d / %d 站", summary.completedCount, summary.totalCount)
                    : String.format(Locale.CHINA, "已打卡 %d / %d 站", summary.completedCount, summary.totalCount);
            tvDepartureProgressPill.setText(pillText);
            styleDepartureProgressPill(tvDepartureProgressPill, summary.completedCount > 0, palette);
        }

        if (pbDepartureProgress != null) {
            applyDepartureProgressBarDrawable(pbDepartureProgress, summary.completedCount > 0, palette);
            if (animateProgress && ValueAnimator.areAnimatorsEnabled()) {
                if (progressBarAnimator != null) {
                    progressBarAnimator.cancel();
                }
                int fromProgress = pbDepartureProgress.getProgress();
                progressBarAnimator = ObjectAnimator.ofInt(
                        pbDepartureProgress,
                        "progress",
                        fromProgress,
                        summary.progressPercent
                );
                progressBarAnimator.setDuration(220L);
                progressBarAnimator.setInterpolator(new DecelerateInterpolator());
                progressBarAnimator.start();
            } else {
                pbDepartureProgress.setProgress(summary.progressPercent);
            }
        }

        boolean canSortByNearest = TravelDepartureHelper.countStopsWithCoordinates(stops) >= 2;
        boolean hasCustomOrder = departureHelper.hasCustomOrder(selectedPlanId);
        boolean hasSelectedPlan = selectedPlanId > 0
                && currentOverview != null
                && currentOverview.getPlan() != null;
        boolean canShowTopologyTools = !stops.isEmpty();
        boolean canPinShortcut = hasSelectedPlan
                && PilgrimShortcutHelper.isPinShortcutSupported(this);
        boolean canToggleCompanion = hasSelectedPlan && !stops.isEmpty();
        boolean canShowOnsiteRadar = !stops.isEmpty();
        boolean canExportCalendar = hasSelectedPlan;
        boolean canShowOfflinePack = hasSelectedPlan;
        boolean canShowGpxKml = hasSelectedPlan || !stops.isEmpty();

        syncCurrentPlanShortcut(stops, summary);
        refreshTravelTopologyView(stops, palette);
        updateSolarLightStrip(stops, palette);
        renderOnsiteRadarCard(palette);

        if (btnSortByNearest != null) {
            btnSortByNearest.setVisibility(canSortByNearest ? View.VISIBLE : View.GONE);
            if (canSortByNearest) {
                styleCreatePlanPillButton(btnSortByNearest, palette);
            }
        }
        if (btnResetStopOrder != null) {
            btnResetStopOrder.setVisibility(hasCustomOrder ? View.VISIBLE : View.GONE);
            if (hasCustomOrder) {
                styleOutlinePillButton(btnResetStopOrder, palette);
            }
        }
        if (btnTogglePlanTopology != null) {
            btnTogglePlanTopology.setVisibility(canShowTopologyTools ? View.VISIBLE : View.GONE);
            if (canShowTopologyTools) {
                updateToggleTopologyButtonStyle(palette);
            }
        }
        if (btnExportPlanLongImage != null) {
            btnExportPlanLongImage.setVisibility(canShowTopologyTools ? View.VISIBLE : View.GONE);
            if (canShowTopologyTools) {
                styleOutlinePillButton(btnExportPlanLongImage, palette);
            }
        }
        if (btnPinPlanShortcut != null) {
            btnPinPlanShortcut.setVisibility(canPinShortcut ? View.VISIBLE : View.GONE);
            if (canPinShortcut) {
                styleOutlinePillButton(btnPinPlanShortcut, palette);
            }
        }
        if (btnToggleCompanionNotification != null) {
            btnToggleCompanionNotification.setVisibility(canToggleCompanion ? View.VISIBLE : View.GONE);
            if (canToggleCompanion) {
                updateCompanionNotificationButton(palette);
            }
        }
        if (btnToggleOnsiteRadar != null) {
            btnToggleOnsiteRadar.setVisibility(canShowOnsiteRadar ? View.VISIBLE : View.GONE);
            if (canShowOnsiteRadar) {
                updateOnsiteRadarButton(palette);
            }
        }
        if (btnExportSystemCalendar != null) {
            btnExportSystemCalendar.setVisibility(canExportCalendar ? View.VISIBLE : View.GONE);
            if (canExportCalendar) {
                styleOutlinePillButton(btnExportSystemCalendar, palette);
            }
        }
        if (btnTravelOfflinePack != null) {
            btnTravelOfflinePack.setVisibility(canShowOfflinePack ? View.VISIBLE : View.GONE);
            if (canShowOfflinePack) {
                updateOfflinePackButton(palette);
            }
        }
        boolean canShowChecklist = selectedPlanId > 0;
        if (btnTravelChecklist != null) {
            btnTravelChecklist.setVisibility(canShowChecklist ? View.VISIBLE : View.GONE);
            if (canShowChecklist) {
                updateChecklistButton(palette);
            }
        }
        if (btnTravelGpxKml != null) {
            btnTravelGpxKml.setVisibility(canShowGpxKml ? View.VISIBLE : View.GONE);
            if (canShowGpxKml) {
                styleOutlinePillButton(btnTravelGpxKml, palette);
            }
        }
        if (layoutDepartureRouteTools != null) {
            layoutDepartureRouteTools.setVisibility(
                    (canSortByNearest
                            || hasCustomOrder
                            || canShowTopologyTools
                            || canPinShortcut
                            || canToggleCompanion
                            || canShowOnsiteRadar
                            || canExportCalendar
                            || canShowOfflinePack
                            || canShowChecklist
                            || canShowGpxKml)
                            ? View.VISIBLE
                            : View.GONE
            );
        }
        return summary;
    }

    private void toggleTravelTopologyPanel() {
        if (currentDisplayedStops.isEmpty()) {
            return;
        }
        travelTopologyExpanded = !travelTopologyExpanded;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        updateToggleTopologyButtonStyle(palette);
        if (layoutTravelTopologyPanel != null) {
            layoutTravelTopologyPanel.animate().cancel();
            if (travelTopologyExpanded) {
                refreshTravelTopologyView(currentDisplayedStops, palette);
                layoutTravelTopologyPanel.setVisibility(View.VISIBLE);
                UiMotionHelper.softFadeSlideIn(layoutTravelTopologyPanel, dp(6));
            } else {
                layoutTravelTopologyPanel.setVisibility(View.GONE);
            }
        }
    }

    private void updateToggleTopologyButtonStyle(@NonNull AppThemeStyler.Palette palette) {
        if (btnTogglePlanTopology == null) {
            return;
        }
        btnTogglePlanTopology.setText(travelTopologyExpanded ? "收起拓扑" : "路线拓扑");
        if (travelTopologyExpanded) {
            styleCreatePlanPillButton(btnTogglePlanTopology, palette);
        } else {
            styleOutlinePillButton(btnTogglePlanTopology, palette);
        }
    }

    private void refreshTravelTopologyView(
            @NonNull List<TourTravelAttractionResult> stops,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (stops.isEmpty()) {
            activeTravelTopologyModel = null;
            if (layoutTravelTopologyPanel != null) {
                layoutTravelTopologyPanel.setVisibility(View.GONE);
            }
            return;
        }
        List<RouteTopologyHelper.TopologyStop> topologyStops = buildTravelTopologyStops(stops);
        activeTravelTopologyModel = RouteTopologyHelper.buildModel(topologyStops);
        if (viewTravelTopologyCanvas != null) {
            viewTravelTopologyCanvas.setTopologyModel(activeTravelTopologyModel, palette);
            viewTravelTopologyCanvas.setSelectedNodeIndex(-1);
        }
        if (tvTravelTopologyHint != null) {
            tvTravelTopologyHint.setTextColor(palette.textSecondary);
            if (activeTravelTopologyModel != null && !activeTravelTopologyModel.isEmpty()) {
                tvTravelTopologyHint.setText(
                        activeTravelTopologyModel.modeBadgeText
                                + " · "
                                + activeTravelTopologyModel.spanBadgeText
                                + " · 轻触拓扑节点查看站点详情"
                );
            } else {
                tvTravelTopologyHint.setText("轻触拓扑节点查看站点顺序与打卡状态");
            }
        }
        if (layoutTravelTopologyPanel != null) {
            layoutTravelTopologyPanel.setVisibility(travelTopologyExpanded ? View.VISIBLE : View.GONE);
        }
    }

    @NonNull
    private List<RouteTopologyHelper.TopologyStop> buildTravelTopologyStops(
            @NonNull List<TourTravelAttractionResult> stops
    ) {
        List<RouteTopologyHelper.TopologyStop> result = new ArrayList<>(stops.size());
        for (int i = 0; i < stops.size(); i++) {
            TourTravelAttractionResult stop = stops.get(i);
            if (stop == null) {
                continue;
            }
            String id = TravelDepartureHelper.buildStopKey(stop);
            String label = valueOrDefault(stop.getAttractionName(), "未命名站点");
            String sublabel = !isBlank(stop.getAddress())
                    ? stop.getAddress().trim()
                    : trimOrEmpty(stop.getDescription());
            boolean hasCoords = TravelDepartureHelper.hasValidCoordinates(stop);
            double lat = (hasCoords && stop.getLatitude() != null) ? stop.getLatitude() : Double.NaN;
            double lng = (hasCoords && stop.getLongitude() != null) ? stop.getLongitude() : Double.NaN;
            boolean checked = departureHelper != null
                    && selectedPlanId > 0
                    && departureHelper.isStopChecked(selectedPlanId, stop);
            result.add(new RouteTopologyHelper.TopologyStop(
                    id,
                    label,
                    sublabel,
                    lat,
                    lng,
                    hasCoords,
                    checked,
                    0L
            ));
        }
        return result;
    }

    private void openTravelPlanLongImageSheet() {
        if (currentDisplayedStops.isEmpty()) {
            showToast("当前计划暂无站点可生成路书长图");
            return;
        }
        String planTitle = "巡礼出行计划";
        String planMeta = "共 " + currentDisplayedStops.size() + " 站";
        if (currentOverview != null && currentOverview.getPlan() != null) {
            TourTravelPlanResult plan = currentOverview.getPlan();
            planTitle = valueOrDefault(plan.getPlanName(), "巡礼出行计划");
            String dest = formatDetailDestination(plan);
            String dates = formatDetailDates(plan);
            planMeta = dest + " · " + dates;
        }
        List<RouteTopologyHelper.TopologyStop> topologyStops = buildTravelTopologyStops(currentDisplayedStops);
        RouteTopologyHelper.TopologyModel model = RouteTopologyHelper.buildModel(topologyStops);
        PilgrimLongImageSheet.showForTravelPlan(this, planTitle, planMeta, topologyStops, model);
    }

    private void syncCurrentPlanShortcut(
            @NonNull List<TourTravelAttractionResult> stops,
            @NonNull TravelDepartureHelper.ProgressSummary summary
    ) {
        if (selectedPlanId <= 0 || currentOverview == null || currentOverview.getPlan() == null) {
            return;
        }
        String planName = valueOrDefault(currentOverview.getPlan().getPlanName(), "巡礼行程");
        String nextStopName = "";
        TourTravelAttractionResult nextCoordStop = null;
        TourTravelAttractionResult firstCoordStop = null;
        for (TourTravelAttractionResult stop : stops) {
            if (stop == null) {
                continue;
            }
            boolean hasCoords = TravelDepartureHelper.hasValidCoordinates(stop);
            if (hasCoords && firstCoordStop == null) {
                firstCoordStop = stop;
            }
            if (departureHelper != null && !departureHelper.isStopChecked(selectedPlanId, stop)) {
                if (nextStopName.isEmpty()) {
                    nextStopName = valueOrDefault(stop.getAttractionName(), "");
                }
                if (hasCoords && nextCoordStop == null) {
                    nextCoordStop = stop;
                }
            }
        }
        TourTravelAttractionResult solarStop = nextCoordStop != null ? nextCoordStop : firstCoordStop;
        if (solarStop != null && solarStop.getLatitude() != null && solarStop.getLongitude() != null) {
            PilgrimSolarWidgetHelper.saveActivePlanTarget(
                    this,
                    selectedPlanId,
                    planName,
                    valueOrDefault(solarStop.getAttractionName(), planName),
                    solarStop.getLatitude(),
                    solarStop.getLongitude()
            );
        }
        List<DepartureNotificationHelper.StopEntry> stopEntries =
                DepartureNotificationHelper.fromAttractions(stops);
        DepartureNotificationHelper.savePlanStopsSnapshot(this, selectedPlanId, planName, stopEntries);
        if (DepartureNotificationHelper.isCompanionActiveForPlan(this, selectedPlanId)) {
            DepartureNotificationHelper.showOrUpdateNotification(this, selectedPlanId, planName, stopEntries);
        }
        PilgrimShortcutHelper.syncActiveTravelPlanShortcut(
                this,
                selectedPlanId,
                planName,
                nextStopName,
                summary.completedCount,
                summary.totalCount
        );
        PilgrimAppWidgetProvider.requestRefresh(this);
    }

    private void updateCompanionNotificationButton(@NonNull AppThemeStyler.Palette palette) {
        if (btnToggleCompanionNotification == null) {
            return;
        }
        boolean active = selectedPlanId > 0
                && DepartureNotificationHelper.isCompanionActiveForPlan(this, selectedPlanId);
        btnToggleCompanionNotification.setText(active ? "关闭行中通知" : "行中通知");
        if (active) {
            styleCreatePlanPillButton(btnToggleCompanionNotification, palette);
        } else {
            styleOutlinePillButton(btnToggleCompanionNotification, palette);
        }
    }

    private boolean hasForegroundLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void handleOnsiteRadarToggle() {
        if (onsiteRadarActive) {
            stopOnsiteRadar(true);
            return;
        }
        if (currentDisplayedStops.isEmpty()) {
            showToast("当前计划暂无站点");
            return;
        }
        if (!hasForegroundLocationPermission()) {
            locationPermissionLauncher.launch(new String[] {
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }
        startOnsiteRadar();
    }

    private void startOnsiteRadar() {
        onsiteRadarActive = true;
        onsiteRadarStatusMessage = null;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        cachedPalette = palette;
        updateOnsiteRadarButton(palette);
        renderOnsiteRadarCard(palette);
        if (cardTravelOnsiteRadar != null) {
            UiMotionHelper.softFadeSlideIn(cardTravelOnsiteRadar, dp(6));
        }
        startRadarCompassSensorIfEligible();
        requestOnsiteRadarLocationFix(true);
    }

    private void stopOnsiteRadar(boolean showFeedbackToast) {
        boolean wasActive = onsiteRadarActive || currentRadarSnapshot != null;
        onsiteRadarActive = false;
        onsiteRadarLocating = false;
        onsiteRadarStatusMessage = null;
        currentRadarSnapshot = null;
        cachedRadarSolarSchedule = null;
        lastRadarCompassStopKey = null;
        lastCompassRowThemeKey = null;
        onsiteRadarHandler.removeCallbacks(onsiteRadarRefreshRunnable);
        stopRadarCompassSensor();
        if (nativeLocationHelper != null) {
            nativeLocationHelper.stop();
        }
        if (layoutOnsiteRadarCompassRow != null) {
            layoutOnsiteRadarCompassRow.setVisibility(View.GONE);
        }
        if (cardTravelOnsiteRadar != null) {
            cardTravelOnsiteRadar.setVisibility(View.GONE);
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        cachedPalette = palette;
        updateOnsiteRadarButton(palette);
        if (wasActive && !currentDisplayedStops.isEmpty()) {
            renderStopTimeline(currentDisplayedStops, palette);
        }
        if (showFeedbackToast) {
            showToast("已关闭现场近点雷达");
        }
    }

    private void startRadarCompassSensorIfEligible() {
        if (!onsiteRadarActive || !activityResumed || isFinishing() || isDestroyed()) {
            return;
        }
        if (radarCompassSensorRunning) {
            return;
        }
        radarCompassSensorRunning = true;
        radarCompassSensor.start(this, (rollDegrees, azimuthDegrees, hasCompass) -> {
            if (!onsiteRadarActive || !activityResumed || isFinishing() || isDestroyed()) {
                return;
            }
            if (!hasCompass) {
                radarCompassHasFix = false;
                radarCompassWasAligned = false;
                if (layoutOnsiteRadarCompassRow != null) {
                    layoutOnsiteRadarCompassRow.setVisibility(View.GONE);
                }
                return;
            }
            radarCompassHasFix = true;
            lastRadarCompassAzimuth = azimuthDegrees;
            AppThemeStyler.Palette palette = cachedPalette != null
                    ? cachedPalette
                    : AppThemeStyler.resolvePalette(TravelPlanActivity.this);
            updateOnsiteRadarCompassUi(palette, true);
        });
    }

    private void stopRadarCompassSensor() {
        radarCompassSensor.stop();
        radarCompassSensorRunning = false;
        radarCompassHasFix = false;
        radarCompassWasAligned = false;
    }

    @NonNull
    private PilgrimSolarHelper.SolarSchedule getOrComputeRadarSolarSchedule(double lat, double lng) {
        long nowMs = System.currentTimeMillis();
        if (cachedRadarSolarSchedule != null
                && Math.abs(cachedRadarSolarLat - lat) < 1e-5
                && Math.abs(cachedRadarSolarLng - lng) < 1e-5
                && nowMs - cachedRadarSolarComputedAtMs < RADAR_SOLAR_CACHE_TTL_MS) {
            return cachedRadarSolarSchedule;
        }
        PilgrimSolarHelper.SolarSchedule computed = PilgrimSolarHelper.compute(lat, lng, nowMs);
        cachedRadarSolarSchedule = computed;
        cachedRadarSolarLat = lat;
        cachedRadarSolarLng = lng;
        cachedRadarSolarComputedAtMs = nowMs;
        return computed;
    }

    private void updateOnsiteRadarCompassUi(
            @NonNull AppThemeStyler.Palette palette,
            boolean allowHaptic
    ) {
        if (layoutOnsiteRadarCompassRow == null
                || viewOnsiteRadarCompassDial == null
                || tvOnsiteRadarDirection == null
                || tvOnsiteRadarSunHint == null) {
            return;
        }
        if (!onsiteRadarActive || !radarCompassHasFix || currentRadarSnapshot == null) {
            layoutOnsiteRadarCompassRow.setVisibility(View.GONE);
            radarCompassWasAligned = false;
            return;
        }
        TourTravelAttractionResult targetStop = currentRadarSnapshot.nearestUncheckedStop != null
                ? currentRadarSnapshot.nearestUncheckedStop
                : currentRadarSnapshot.nearestAnyStop;
        double targetDistanceMeters = currentRadarSnapshot.nearestUncheckedStop != null
                ? currentRadarSnapshot.nearestUncheckedMeters
                : currentRadarSnapshot.nearestAnyMeters;
        if (targetStop == null
                || !TravelDepartureHelper.hasValidCoordinates(targetStop)
                || targetStop.getLatitude() == null
                || targetStop.getLongitude() == null
                || !TravelDepartureHelper.isValidCoordinatePair(
                        currentRadarSnapshot.userLatitude,
                        currentRadarSnapshot.userLongitude)) {
            layoutOnsiteRadarCompassRow.setVisibility(View.GONE);
            radarCompassWasAligned = false;
            return;
        }

        String stopKey = TravelDepartureHelper.buildStopKey(targetStop);
        if (!stopKey.equals(lastRadarCompassStopKey)) {
            lastRadarCompassStopKey = stopKey;
            radarCompassWasAligned = false;
        }

        double targetLat = targetStop.getLatitude().doubleValue();
        double targetLng = targetStop.getLongitude().doubleValue();
        double targetBearing = PilgrimSolarHelper.computeInitialBearingDegrees(
                currentRadarSnapshot.userLatitude,
                currentRadarSnapshot.userLongitude,
                targetLat,
                targetLng
        );
        float relTurn = PilgrimSolarHelper.computeRelativeTurnDegrees(lastRadarCompassAzimuth, targetBearing);
        boolean aligned = PilgrimSolarHelper.isAlignedWithTarget(relTurn);

        PilgrimSolarHelper.SolarSchedule solar = getOrComputeRadarSolarSchedule(targetLat, targetLng);
        float sunRelative = PilgrimSolarHelper.computeRelativeTurnDegrees(
                lastRadarCompassAzimuth,
                solar.currentAzimuthDegrees
        );
        boolean sunVisible = solar.currentElevationDegrees > -6.0;
        String lightRelation = PilgrimSolarHelper.formatLightingRelativeToTarget(
                solar.currentAzimuthDegrees,
                targetBearing,
                solar.currentElevationDegrees
        );
        String sunDirection = GhostCameraSensorHelper.formatCompassDirection((float) solar.currentAzimuthDegrees);
        String sunHintText = solar.currentElevationDegrees > 0.0
                ? ("☀ " + lightRelation + " · " + sunDirection)
                : ("☾ " + lightRelation + " · " + valueOrDefault(solar.currentPhaseLabel, sunDirection));

        boolean hasArrival = currentRadarSnapshot.hasArrivalMatch;
        boolean styleChanged = !palette.key.equals(lastCompassRowThemeKey)
                || lastCompassRowHasArrival != hasArrival
                || lastCompassRowAligned != aligned
                || layoutOnsiteRadarCompassRow.getBackground() == null;
        if (styleChanged) {
            lastCompassRowThemeKey = palette.key;
            lastCompassRowHasArrival = hasArrival;
            lastCompassRowAligned = aligned;

            int dialSurface = hasArrival ? palette.surfaceElevated : palette.surface;
            int dialStroke = aligned
                    ? emeraldStrokeColor(palette)
                    : withAlpha(palette.stroke, palette.isDark ? 210 : 225);
            viewOnsiteRadarCompassDial.setThemeColors(
                    palette.primary,
                    emeraldSolidColor(palette),
                    dialSurface,
                    dialStroke
            );

            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setShape(GradientDrawable.RECTANGLE);
            rowBg.setCornerRadius(dp(12));
            if (hasArrival) {
                rowBg.setColor(palette.surface);
                rowBg.setStroke(
                        Math.max(1, dp(1)),
                        aligned ? emeraldSolidColor(palette) : emeraldStrokeColor(palette)
                );
            } else if (aligned) {
                rowBg.setColor(emeraldSoftBgColor(palette));
                rowBg.setStroke(Math.max(1, dp(1)), emeraldStrokeColor(palette));
            } else {
                rowBg.setColor(palette.surfaceElevated);
                rowBg.setStroke(Math.max(1, dp(1)), withAlpha(palette.stroke, palette.isDark ? 185 : 210));
            }
            layoutOnsiteRadarCompassRow.setBackground(rowBg);
            tvOnsiteRadarDirection.setTextColor(aligned ? emeraldTextColor(palette) : palette.textPrimary);
            tvOnsiteRadarSunHint.setTextColor(palette.textSecondary);
        }

        viewOnsiteRadarCompassDial.setTargetState(relTurn, aligned);
        viewOnsiteRadarCompassDial.setSunRelativeAngle(sunRelative, sunVisible);
        tvOnsiteRadarDirection.setText(PilgrimSolarHelper.formatTurnGuidance(relTurn, targetDistanceMeters));
        tvOnsiteRadarSunHint.setText(sunHintText);
        layoutOnsiteRadarCompassRow.setVisibility(View.VISIBLE);

        if (allowHaptic && aligned && !radarCompassWasAligned) {
            long nowUptime = SystemClock.uptimeMillis();
            if (lastRadarAlignHapticUptimeMs == 0L
                    || nowUptime - lastRadarAlignHapticUptimeMs >= RADAR_ALIGN_HAPTIC_COOLDOWN_MS) {
                lastRadarAlignHapticUptimeMs = nowUptime;
                UiMotionHelper.confirm(viewOnsiteRadarCompassDial);
            }
        }
        radarCompassWasAligned = aligned;
    }

    private void requestOnsiteRadarLocationFix(boolean showSearchingState) {
        if (!onsiteRadarActive || isFinishing() || isDestroyed() || nativeLocationHelper == null) {
            return;
        }
        onsiteRadarHandler.removeCallbacks(onsiteRadarRefreshRunnable);
        if (!hasForegroundLocationPermission()) {
            stopOnsiteRadar(false);
            return;
        }
        onsiteRadarLocating = true;
        if (showSearchingState && currentRadarSnapshot == null) {
            onsiteRadarStatusMessage = null;
        }
        AppThemeStyler.Palette startPalette = AppThemeStyler.resolvePalette(this);
        renderOnsiteRadarCard(startPalette);

        nativeLocationHelper.startSingleLocation(new DeviceLocationProvider.LocationCallback() {
            @Override
            public void onSuccess(double latitude, double longitude, @Nullable String address) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !onsiteRadarActive) {
                        return;
                    }
                    onsiteRadarLocating = false;
                    onsiteRadarStatusMessage = null;
                    java.util.Set<String> checkedKeys = departureHelper != null && selectedPlanId > 0
                            ? departureHelper.getCheckedStopKeys(selectedPlanId)
                            : java.util.Collections.emptySet();
                    currentRadarSnapshot = TravelOnsiteRadarHelper.evaluate(
                            latitude,
                            longitude,
                            currentDisplayedStops,
                            checkedKeys,
                            System.currentTimeMillis()
                    );
                    AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(TravelPlanActivity.this);
                    if (!currentDisplayedStops.isEmpty()) {
                        renderStopTimeline(currentDisplayedStops, palette);
                    } else {
                        renderOnsiteRadarCard(palette);
                        updateOnsiteRadarButton(palette);
                    }
                    scheduleNextOnsiteRadarRefresh();
                });
            }

            @Override
            public void onFailure(@NonNull String reason) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !onsiteRadarActive) {
                        return;
                    }
                    onsiteRadarLocating = false;
                    onsiteRadarStatusMessage = reason;
                    renderOnsiteRadarCard(AppThemeStyler.resolvePalette(TravelPlanActivity.this));
                    scheduleNextOnsiteRadarRefresh();
                });
            }
        });
    }

    private void scheduleNextOnsiteRadarRefresh() {
        onsiteRadarHandler.removeCallbacks(onsiteRadarRefreshRunnable);
        if (onsiteRadarActive && activityResumed && !isFinishing() && !isDestroyed()) {
            onsiteRadarHandler.postDelayed(onsiteRadarRefreshRunnable, ONSITE_RADAR_REFRESH_INTERVAL_MS);
        }
    }

    private void reevaluateRadarSnapshotForCurrentPlan() {
        if (!onsiteRadarActive || currentRadarSnapshot == null) {
            return;
        }
        java.util.Set<String> checkedKeys = departureHelper != null && selectedPlanId > 0
                ? departureHelper.getCheckedStopKeys(selectedPlanId)
                : java.util.Collections.emptySet();
        currentRadarSnapshot = TravelOnsiteRadarHelper.evaluate(
                currentRadarSnapshot.userLatitude,
                currentRadarSnapshot.userLongitude,
                currentDisplayedStops,
                checkedKeys,
                currentRadarSnapshot.capturedAtMs
        );
    }

    private void handleOnsiteRadarArrivalCheckIn(@NonNull View anchorView) {
        if (currentRadarSnapshot == null
                || !currentRadarSnapshot.hasArrivalMatch
                || currentRadarSnapshot.nearestUncheckedStop == null
                || departureHelper == null
                || selectedPlanId <= 0) {
            return;
        }
        TourTravelAttractionResult targetStop = currentRadarSnapshot.nearestUncheckedStop;
        String stopKey = TravelDepartureHelper.buildStopKey(targetStop);
        if (isBlank(stopKey)) {
            return;
        }
        departureHelper.setStopChecked(selectedPlanId, stopKey, true);
        UiMotionHelper.confirm(anchorView);
        reevaluateRadarSnapshotForCurrentPlan();

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        renderStopTimeline(currentDisplayedStops, palette);
        TravelDepartureHelper.ProgressSummary summary =
                departureHelper.calculateProgress(selectedPlanId, currentDisplayedStops);
        if (summary.isAllCompleted && tvDepartureProgressPill != null) {
            UiMotionHelper.pulseMorph(tvDepartureProgressPill);
        }
        String stopName = valueOrDefault(targetStop.getAttractionName(), "当前站点");
        showStopCheckInUndoBar(selectedPlanId, stopKey, stopName, true);
    }

    private void showStopCheckInUndoBar(
            int planId,
            @NonNull String stopKey,
            @NonNull String stopName,
            boolean checked
    ) {
        final boolean previousChecked = !checked;
        AppFeedbackBarHelper.showUndo(
                this,
                checked ? "✓ 已打卡「" + stopName + "」" : "已取消打卡「" + stopName + "」",
                "撤销",
                AppFeedbackBarHelper.DEFAULT_UNDO_DURATION_MS,
                () -> {
                    if (departureHelper == null || planId <= 0 || isBlank(stopKey)) {
                        return;
                    }
                    departureHelper.setStopChecked(planId, stopKey, previousChecked);
                    if (selectedPlanId == planId) {
                        AppThemeStyler.Palette revertPalette = AppThemeStyler.resolvePalette(this);
                        if (onsiteRadarActive && currentRadarSnapshot != null) {
                            reevaluateRadarSnapshotForCurrentPlan();
                        }
                        renderStopTimeline(currentDisplayedStops, revertPalette);
                        if (onsiteRadarActive && currentRadarSnapshot != null) {
                            renderOnsiteRadarCard(revertPalette);
                            updateOnsiteRadarButton(revertPalette);
                        }
                    } else {
                        PilgrimAppWidgetProvider.requestRefresh(this);
                    }
                },
                null
        );
    }

    private void updateOnsiteRadarButton(@NonNull AppThemeStyler.Palette palette) {
        if (btnToggleOnsiteRadar == null) {
            return;
        }
        btnToggleOnsiteRadar.setText(onsiteRadarActive ? "关闭雷达" : "近点雷达");
        if (onsiteRadarActive && currentRadarSnapshot != null && currentRadarSnapshot.hasArrivalMatch) {
            int emeraldText = emeraldTextColor(palette);
            btnToggleOnsiteRadar.setBackgroundTintList(ColorStateList.valueOf(emeraldSoftBgColor(palette)));
            btnToggleOnsiteRadar.setTextColor(emeraldText);
            btnToggleOnsiteRadar.setIconTint(ColorStateList.valueOf(emeraldText));
            btnToggleOnsiteRadar.setStrokeWidth(Math.max(1, dp(1)));
            btnToggleOnsiteRadar.setStrokeColor(ColorStateList.valueOf(emeraldStrokeColor(palette)));
            btnToggleOnsiteRadar.setRippleColor(ColorStateList.valueOf(withAlpha(emeraldSolidColor(palette), 42)));
        } else if (onsiteRadarActive) {
            styleCreatePlanPillButton(btnToggleOnsiteRadar, palette);
        } else {
            styleOutlinePillButton(btnToggleOnsiteRadar, palette);
        }
    }

    private void renderOnsiteRadarCard(@NonNull AppThemeStyler.Palette palette) {
        if (cardTravelOnsiteRadar == null) {
            return;
        }
        if (!onsiteRadarActive || currentDisplayedStops.isEmpty()) {
            cardTravelOnsiteRadar.setVisibility(View.GONE);
            if (layoutOnsiteRadarCompassRow != null) {
                layoutOnsiteRadarCompassRow.setVisibility(View.GONE);
            }
            return;
        }
        cachedPalette = palette;
        cardTravelOnsiteRadar.setVisibility(View.VISIBLE);

        boolean hasArrival = currentRadarSnapshot != null && currentRadarSnapshot.hasArrivalMatch;
        if (hasArrival) {
            cardTravelOnsiteRadar.setCardBackgroundColor(emeraldSoftBgColor(palette));
            cardTravelOnsiteRadar.setStrokeColor(emeraldStrokeColor(palette));
            cardTravelOnsiteRadar.setStrokeWidth(Math.max(2, dpFloat(1.5f)));
        } else {
            cardTravelOnsiteRadar.setCardBackgroundColor(palette.surface);
            cardTravelOnsiteRadar.setStrokeColor(withAlpha(palette.stroke, palette.isDark ? 190 : 215));
            cardTravelOnsiteRadar.setStrokeWidth(Math.max(1, dp(1)));
        }

        if (tvOnsiteRadarTitle != null && tvOnsiteRadarSubtitle != null) {
            if (currentRadarSnapshot != null) {
                tvOnsiteRadarTitle.setText(TravelOnsiteRadarHelper.buildBannerTitle(currentRadarSnapshot));
                tvOnsiteRadarSubtitle.setText(TravelOnsiteRadarHelper.buildBannerSubtitle(currentRadarSnapshot));
            } else if (!isBlank(onsiteRadarStatusMessage)) {
                tvOnsiteRadarTitle.setText("近点雷达定位暂不可用");
                tvOnsiteRadarSubtitle.setText(onsiteRadarStatusMessage.trim());
            } else {
                tvOnsiteRadarTitle.setText("近点雷达定位中...");
                tvOnsiteRadarSubtitle.setText("正在前台获取当前位置，计算各站点实时距离");
            }
            tvOnsiteRadarTitle.setTextColor(hasArrival ? emeraldTextColor(palette) : palette.textPrimary);
            tvOnsiteRadarSubtitle.setTextColor(hasArrival ? palette.textPrimary : palette.textSecondary);
        }

        if (btnOnsiteRadarRefresh != null) {
            btnOnsiteRadarRefresh.setText(onsiteRadarLocating ? "定位中" : "刷新");
            btnOnsiteRadarRefresh.setEnabled(!onsiteRadarLocating);
            btnOnsiteRadarRefresh.setAlpha(onsiteRadarLocating ? 0.65f : 1f);
            if (hasArrival) {
                int emeraldText = emeraldTextColor(palette);
                btnOnsiteRadarRefresh.setBackgroundTintList(ColorStateList.valueOf(palette.surface));
                btnOnsiteRadarRefresh.setTextColor(emeraldText);
                btnOnsiteRadarRefresh.setStrokeWidth(Math.max(1, dp(1)));
                btnOnsiteRadarRefresh.setStrokeColor(ColorStateList.valueOf(emeraldStrokeColor(palette)));
            } else {
                styleCreatePlanPillButton(btnOnsiteRadarRefresh, palette);
            }
        }

        if (layoutOnsiteRadarActions != null) {
            layoutOnsiteRadarActions.setVisibility(hasArrival ? View.VISIBLE : View.GONE);
        }
        if (hasArrival) {
            int emeraldText = emeraldTextColor(palette);
            if (btnOnsiteRadarTaxiCard != null) {
                btnOnsiteRadarTaxiCard.setBackgroundTintList(ColorStateList.valueOf(palette.surface));
                btnOnsiteRadarTaxiCard.setTextColor(emeraldText);
                btnOnsiteRadarTaxiCard.setStrokeWidth(Math.max(1, dp(1)));
                btnOnsiteRadarTaxiCard.setStrokeColor(ColorStateList.valueOf(emeraldStrokeColor(palette)));
                btnOnsiteRadarTaxiCard.setRippleColor(ColorStateList.valueOf(withAlpha(emeraldSolidColor(palette), 38)));
            }
            if (btnOnsiteRadarShoot != null) {
                btnOnsiteRadarShoot.setBackgroundTintList(ColorStateList.valueOf(palette.surface));
                btnOnsiteRadarShoot.setTextColor(emeraldText);
                btnOnsiteRadarShoot.setStrokeWidth(Math.max(1, dp(1)));
                btnOnsiteRadarShoot.setStrokeColor(ColorStateList.valueOf(emeraldStrokeColor(palette)));
                btnOnsiteRadarShoot.setRippleColor(ColorStateList.valueOf(withAlpha(emeraldSolidColor(palette), 38)));
            }
            if (btnOnsiteRadarCheckIn != null) {
                btnOnsiteRadarCheckIn.setBackgroundTintList(ColorStateList.valueOf(emeraldSolidColor(palette)));
                btnOnsiteRadarCheckIn.setTextColor(emeraldSolidFgColor(palette));
                btnOnsiteRadarCheckIn.setStrokeWidth(0);
                btnOnsiteRadarCheckIn.setRippleColor(ColorStateList.valueOf(withAlpha(emeraldSolidFgColor(palette), 44)));
            }
        }

        updateOnsiteRadarCompassUi(palette, false);
    }

    private void clearSolarLightStrip() {
        activeSolarFocusStop = null;
        activeSolarSchedule = null;
        if (cardTravelSolarLightStrip != null) {
            cardTravelSolarLightStrip.setVisibility(View.GONE);
        }
    }

    @Nullable
    private TourTravelAttractionResult resolveSolarFocusStop(@NonNull List<TourTravelAttractionResult> stops) {
        if (onsiteRadarActive
                && currentRadarSnapshot != null
                && currentRadarSnapshot.nearestUncheckedStop != null
                && TravelDepartureHelper.hasValidCoordinates(currentRadarSnapshot.nearestUncheckedStop)) {
            return currentRadarSnapshot.nearestUncheckedStop;
        }
        TourTravelAttractionResult firstWithCoords = null;
        for (TourTravelAttractionResult stop : stops) {
            if (stop == null || !TravelDepartureHelper.hasValidCoordinates(stop)) {
                continue;
            }
            if (firstWithCoords == null) {
                firstWithCoords = stop;
            }
            boolean checked = departureHelper != null
                    && selectedPlanId > 0
                    && departureHelper.isStopChecked(selectedPlanId, stop);
            if (!checked) {
                return stop;
            }
        }
        return firstWithCoords;
    }

    private void updateSolarLightStrip(
            @NonNull List<TourTravelAttractionResult> stops,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (cardTravelSolarLightStrip == null || tvTravelSolarSummary == null || tvTravelSolarAction == null) {
            return;
        }
        TourTravelAttractionResult focusStop = resolveSolarFocusStop(stops);
        if (focusStop == null
                || focusStop.getLatitude() == null
                || focusStop.getLongitude() == null) {
            clearSolarLightStrip();
            return;
        }
        PilgrimSolarHelper.SolarSchedule schedule = PilgrimSolarHelper.compute(
                focusStop.getLatitude().doubleValue(),
                focusStop.getLongitude().doubleValue(),
                System.currentTimeMillis()
        );
        activeSolarFocusStop = focusStop;
        activeSolarSchedule = schedule;
        applySolarLightStripStyle(focusStop, schedule, palette);
        cardTravelSolarLightStrip.setVisibility(View.VISIBLE);
    }

    private void applySolarLightStripStyle(
            @NonNull TourTravelAttractionResult stop,
            @NonNull PilgrimSolarHelper.SolarSchedule schedule,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (cardTravelSolarLightStrip == null || tvTravelSolarSummary == null || tvTravelSolarAction == null) {
            return;
        }
        tvTravelSolarSummary.setText(buildSolarStripSummaryText(stop, schedule));
        tvTravelSolarAction.setText("追光表 ›");

        if (schedule.isGoldenOrBlueHour) {
            cardTravelSolarLightStrip.setCardBackgroundColor(solarWarmBgColor(palette));
            cardTravelSolarLightStrip.setStrokeColor(solarWarmStrokeColor(palette));
            cardTravelSolarLightStrip.setStrokeWidth(Math.max(1, dpFloat(1.25f)));
            tvTravelSolarSummary.setTextColor(solarWarmTextColor(palette));
            tvTravelSolarAction.setTextColor(solarWarmActionColor(palette));
        } else {
            cardTravelSolarLightStrip.setCardBackgroundColor(palette.surface);
            cardTravelSolarLightStrip.setStrokeColor(withAlpha(palette.primary, palette.isDark ? 96 : 68));
            cardTravelSolarLightStrip.setStrokeWidth(Math.max(1, dp(1)));
            tvTravelSolarSummary.setTextColor(palette.textPrimary);
            tvTravelSolarAction.setTextColor(softAccentTextColor(palette));
        }
    }

    @NonNull
    private String buildSolarStripSummaryText(
            @NonNull TourTravelAttractionResult stop,
            @NonNull PilgrimSolarHelper.SolarSchedule schedule
    ) {
        String rawStopName = valueOrDefault(stop.getAttractionName(), "当前机位");
        String displayStopName = rawStopName.length() > 12
                ? rawStopName.substring(0, 11) + "…"
                : rawStopName;
        String badge = trimOrEmpty(schedule.compactBadgeText);
        if (!badge.isEmpty()) {
            String[] prefixes = {"☀ ", "✦ ", "☾ ", "☽ ", "🌙 "};
            for (String prefix : prefixes) {
                if (badge.startsWith(prefix)) {
                    String rest = badge.substring(prefix.length()).trim();
                    if (!rest.isEmpty()) {
                        return prefix + displayStopName + " · " + rest;
                    }
                }
            }
            return "☀ " + displayStopName + " · " + badge;
        }
        String sunDir = GhostCameraSensorHelper.formatCompassDirection((float) schedule.currentAzimuthDegrees);
        return "☀ " + displayStopName
                + " · 黄金时刻 " + formatSolarWindow(schedule.eveningGoldenStartLabel, schedule.sunsetLabel)
                + " · " + sunDir;
    }

    void showSolarLightScheduleSheet(
            @NonNull TourTravelAttractionResult stop,
            @NonNull PilgrimSolarHelper.SolarSchedule schedule
    ) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        BottomSheetDialog dialog = new BottomSheetDialog(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));

        View handle = new View(this);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setShape(GradientDrawable.RECTANGLE);
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        root.addView(handle, handleLp);

        // Header eyebrow + timezone badge
        LinearLayout eyebrowRow = new LinearLayout(this);
        eyebrowRow.setOrientation(LinearLayout.HORIZONTAL);
        eyebrowRow.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(eyebrowRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tvEyebrow = new TextView(this);
        tvEyebrow.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvEyebrow.setText("✦ 追光时刻表 · 黄金时刻");
        tvEyebrow.setTextColor(palette.primary);
        tvEyebrow.setTextSize(12f);
        tvEyebrow.setTypeface(null, Typeface.BOLD);
        eyebrowRow.addView(tvEyebrow, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTimeZoneBadge = new TextView(this);
        tvTimeZoneBadge.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTimeZoneBadge.setText(formatSolarTimeZoneBadge(schedule.timeZoneId));
        tvTimeZoneBadge.setTextColor(softAccentTextColor(palette));
        tvTimeZoneBadge.setTextSize(11f);
        tvTimeZoneBadge.setTypeface(null, Typeface.BOLD);
        tvTimeZoneBadge.setIncludeFontPadding(false);
        tvTimeZoneBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable tzBg = new GradientDrawable();
        tzBg.setShape(GradientDrawable.RECTANGLE);
        tzBg.setCornerRadius(dp(999));
        tzBg.setColor(palette.softPrimaryBg);
        tzBg.setStroke(Math.max(1, dp(1)), withAlpha(palette.primary, palette.isDark ? 96 : 64));
        tvTimeZoneBadge.setBackground(tzBg);
        eyebrowRow.addView(tvTimeZoneBadge);

        // Stop title & optional address
        TextView tvStopTitle = new TextView(this);
        tvStopTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvStopTitle.setText(valueOrDefault(stop.getAttractionName(), "当前巡礼机位"));
        tvStopTitle.setTextColor(palette.textPrimary);
        tvStopTitle.setTextSize(18.5f);
        tvStopTitle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(6);
        root.addView(tvStopTitle, titleLp);

        if (!isBlank(stop.getAddress())) {
            TextView tvStopAddr = new TextView(this);
            tvStopAddr.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvStopAddr.setText(stop.getAddress().trim());
            tvStopAddr.setTextColor(palette.textSecondary);
            tvStopAddr.setTextSize(12.5f);
            tvStopAddr.setMaxLines(1);
            tvStopAddr.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams addrLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            addrLp.topMargin = dp(3);
            root.addView(tvStopAddr, addrLp);
        }

        LinearLayout contentContainer = AppThemeStyler.createSheetScrollContainer(this, root);
        contentContainer.setPadding(0, dp(12), 0, dp(4));

        // Current phase & solar advice banner
        LinearLayout adviceCard = new LinearLayout(this);
        adviceCard.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        adviceCard.setOrientation(LinearLayout.VERTICAL);
        adviceCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable adviceBg = new GradientDrawable();
        adviceBg.setShape(GradientDrawable.RECTANGLE);
        adviceBg.setCornerRadius(dp(16));
        if (schedule.isGoldenOrBlueHour) {
            adviceBg.setColor(solarWarmBgColor(palette));
            adviceBg.setStroke(Math.max(1, dp(1)), solarWarmStrokeColor(palette));
        } else {
            adviceBg.setColor(palette.softPrimaryBg);
            adviceBg.setStroke(Math.max(1, dp(1)), withAlpha(palette.primary, palette.isDark ? 96 : 64));
        }
        adviceCard.setBackground(adviceBg);
        contentContainer.addView(adviceCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout phaseRow = new LinearLayout(this);
        phaseRow.setOrientation(LinearLayout.HORIZONTAL);
        phaseRow.setGravity(Gravity.CENTER_VERTICAL);
        adviceCard.addView(phaseRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tvPhasePill = new TextView(this);
        tvPhasePill.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvPhasePill.setText(valueOrDefault(schedule.currentPhaseLabel, "日间光照"));
        tvPhasePill.setTextSize(11.5f);
        tvPhasePill.setTypeface(null, Typeface.BOLD);
        tvPhasePill.setIncludeFontPadding(false);
        tvPhasePill.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable phasePillBg = new GradientDrawable();
        phasePillBg.setShape(GradientDrawable.RECTANGLE);
        phasePillBg.setCornerRadius(dp(999));
        if (schedule.isGoldenOrBlueHour) {
            phasePillBg.setColor(solarWarmPillBgColor(palette));
            tvPhasePill.setTextColor(solarWarmTextColor(palette));
        } else {
            phasePillBg.setColor(palette.surface);
            phasePillBg.setStroke(Math.max(1, dp(1)), palette.stroke);
            tvPhasePill.setTextColor(softAccentTextColor(palette));
        }
        tvPhasePill.setBackground(phasePillBg);
        phaseRow.addView(tvPhasePill);

        String sunMetricsText = GhostCameraSensorHelper.formatCompassDirection((float) schedule.currentAzimuthDegrees)
                + " · 仰角 " + Math.round(schedule.currentElevationDegrees) + "°";
        TextView tvSunMetrics = new TextView(this);
        tvSunMetrics.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSunMetrics.setText(sunMetricsText);
        tvSunMetrics.setTextColor(schedule.isGoldenOrBlueHour ? solarWarmActionColor(palette) : palette.textSecondary);
        tvSunMetrics.setTextSize(12f);
        tvSunMetrics.setTypeface(null, Typeface.BOLD);
        tvSunMetrics.setGravity(Gravity.END);
        LinearLayout.LayoutParams metricsLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        metricsLp.setMarginStart(dp(8));
        phaseRow.addView(tvSunMetrics, metricsLp);

        TextView tvLightingAdvice = new TextView(this);
        tvLightingAdvice.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvLightingAdvice.setText(valueOrDefault(schedule.lightingAdvice, "☀ 结合太阳方位角选择合适的顺光或剪影机位"));
        tvLightingAdvice.setTextColor(schedule.isGoldenOrBlueHour ? solarWarmTextColor(palette) : palette.textPrimary);
        tvLightingAdvice.setTextSize(13.5f);
        tvLightingAdvice.setTypeface(null, Typeface.BOLD);
        tvLightingAdvice.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams adviceTextLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        adviceTextLp.topMargin = dp(8);
        adviceCard.addView(tvLightingAdvice, adviceTextLp);

        // 5-row offline solar schedule table
        LinearLayout tableCard = new LinearLayout(this);
        tableCard.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tableCard.setOrientation(LinearLayout.VERTICAL);
        tableCard.setPadding(dp(14), dp(4), dp(14), dp(4));
        GradientDrawable tableBg = new GradientDrawable();
        tableBg.setShape(GradientDrawable.RECTANGLE);
        tableBg.setCornerRadius(dp(16));
        tableBg.setColor(palette.surfaceElevated);
        tableBg.setStroke(Math.max(1, dp(1)), withAlpha(palette.stroke, palette.isDark ? 185 : 210));
        tableCard.setBackground(tableBg);
        LinearLayout.LayoutParams tableLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tableLp.topMargin = dp(12);
        contentContainer.addView(tableCard, tableLp);

        int goldenDotColor = palette.isDark ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706");
        int goldenTimeColor = palette.isDark ? Color.parseColor("#FBBF24") : Color.parseColor("#B45309");
        int twilightColor = softAccentTextColor(palette);

        addSolarScheduleRow(
                tableCard,
                "日出",
                formatSolarClock(schedule.sunriseLabel),
                palette.primary,
                palette.textPrimary,
                false,
                palette,
                false
        );
        addSolarScheduleRow(
                tableCard,
                "晨间黄金时刻",
                formatSolarWindow(schedule.sunriseLabel, schedule.morningGoldenEndLabel),
                goldenDotColor,
                goldenTimeColor,
                true,
                palette,
                true
        );
        addSolarScheduleRow(
                tableCard,
                "傍晚黄金时刻",
                formatSolarWindow(schedule.eveningGoldenStartLabel, schedule.sunsetLabel),
                goldenDotColor,
                goldenTimeColor,
                true,
                palette,
                true
        );
        addSolarScheduleRow(
                tableCard,
                "日落",
                formatSolarClock(schedule.sunsetLabel),
                palette.secondaryAccent,
                palette.textPrimary,
                false,
                palette,
                true
        );
        addSolarScheduleRow(
                tableCard,
                "蓝调时刻结束",
                formatSolarClock(schedule.blueHourEndLabel),
                twilightColor,
                twilightColor,
                false,
                palette,
                true
        );

        TextView tvFootnote = new TextView(this);
        tvFootnote.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvFootnote.setText("纯离线天文算法推算（无网络依赖），实际拍摄光线受天气与建筑遮挡影响。");
        tvFootnote.setTextColor(palette.textSecondary);
        tvFootnote.setTextSize(11.5f);
        tvFootnote.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footLp.topMargin = dp(10);
        contentContainer.addView(tvFootnote, footLp);

        // Primary CTA button launching GhostOverlayCameraActivity with target stop coordinates
        MaterialButton btnOpenCamera = new MaterialButton(this);
        btnOpenCamera.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnOpenCamera.setText("◎ 打开追光叠影相机");
        btnOpenCamera.setAllCaps(false);
        btnOpenCamera.setTextSize(15f);
        btnOpenCamera.setTypeface(null, Typeface.BOLD);
        btnOpenCamera.setInsetTop(0);
        btnOpenCamera.setInsetBottom(0);
        btnOpenCamera.setMinHeight(dp(48));
        btnOpenCamera.setCornerRadius(dp(16));
        AppThemeStyler.stylePrimaryFilledButton(btnOpenCamera, palette);
        UiMotionHelper.attachSpringPress(btnOpenCamera);
        btnOpenCamera.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            openGhostCameraForStop(stop);
        });
        LinearLayout.LayoutParams ctaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctaLp.topMargin = dp(14);
        root.addView(btnOpenCamera, ctaLp);

        AppThemeStyler.applyToBottomSheet(this, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void addSolarScheduleRow(
            @NonNull LinearLayout container,
            @NonNull String label,
            @NonNull String timeValue,
            int dotColor,
            int valueColor,
            boolean emphasizeRow,
            @NonNull AppThemeStyler.Palette palette,
            boolean includeTopDivider
    ) {
        if (includeTopDivider) {
            View divider = new View(this);
            divider.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            divider.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 115 : 145));
            container.addView(divider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));

        View dot = new View(this);
        dot.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(dotColor);
        dot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(8), dp(8));
        dotLp.setMarginEnd(dp(10));
        row.addView(dot, dotLp);

        TextView tvLabel = new TextView(this);
        tvLabel.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvLabel.setText(label);
        tvLabel.setTextColor(palette.textPrimary);
        tvLabel.setTextSize(13.5f);
        if (emphasizeRow) {
            tvLabel.setTypeface(null, Typeface.BOLD);
        }
        row.addView(tvLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvValue = new TextView(this);
        tvValue.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvValue.setText(timeValue);
        tvValue.setTextColor(valueColor);
        tvValue.setTextSize(14f);
        tvValue.setTypeface(null, Typeface.BOLD);
        row.addView(tvValue);

        container.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    @NonNull
    private String formatSolarTimeZoneBadge(@Nullable String timeZoneId) {
        String id = trimOrEmpty(timeZoneId);
        if ("Asia/Tokyo".equals(id)) {
            return "日本时间 JST";
        }
        if ("Asia/Shanghai".equals(id)) {
            return "北京时间 CST";
        }
        if (id.startsWith("GMT")) {
            String offset = id.substring(3);
            return offset.isEmpty() ? "UTC+0" : ("UTC" + offset);
        }
        if (id.startsWith("UTC")) {
            return id;
        }
        return id.isEmpty() ? "UTC+0" : id;
    }

    @NonNull
    private String formatSolarClock(@Nullable String clockLabel) {
        String cleaned = trimOrEmpty(clockLabel);
        return cleaned.isEmpty() ? "--:--" : cleaned;
    }

    @NonNull
    private String formatSolarWindow(@Nullable String startLabel, @Nullable String endLabel) {
        String start = formatSolarClock(startLabel);
        String end = formatSolarClock(endLabel);
        if ("--:--".equals(start) && "--:--".equals(end)) {
            return "--:--";
        }
        if ("--:--".equals(start)) {
            return end;
        }
        if ("--:--".equals(end)) {
            return start;
        }
        return start + " - " + end;
    }

    private int solarWarmBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#2C2416") : Color.parseColor("#FFF7E6");
    }

    private int solarWarmStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#7A5724") : Color.parseColor("#F3CF8A");
    }

    private int solarWarmPillBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#4A3516") : Color.parseColor("#FDE68A");
    }

    private int solarWarmTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#FDE68A") : Color.parseColor("#6B3B00");
    }

    private int solarWarmActionColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#FBBF24") : Color.parseColor("#B45309");
    }

    private void styleOnsiteRadarDistanceBadge(
            @NonNull TextView badge,
            boolean withinArrivalRadius,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        if (withinArrivalRadius) {
            bg.setColor(emeraldSoftBgColor(palette));
            bg.setStroke(Math.max(1, dp(1)), emeraldStrokeColor(palette));
            badge.setTextColor(emeraldTextColor(palette));
        } else {
            bg.setColor(palette.softPrimaryBg);
            bg.setStroke(Math.max(1, dp(1)), withAlpha(palette.primary, palette.isDark ? 96 : 64));
            badge.setTextColor(softAccentTextColor(palette));
        }
        badge.setBackground(bg);
    }

    private void handleCompanionNotificationToggle() {
        if (selectedPlanId <= 0 || currentOverview == null || currentOverview.getPlan() == null) {
            showToast("请先选择一条待出行路线");
            return;
        }
        if (DepartureNotificationHelper.isCompanionActiveForPlan(this, selectedPlanId)) {
            DepartureNotificationHelper.stopCompanion(this);
            updateCompanionNotificationButton(AppThemeStyler.resolvePalette(this));
            showToast("已关闭行中伴随通知");
            return;
        }
        if (!DepartureNotificationHelper.hasNotificationPermission(this)
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            return;
        }
        activateCompanionNotificationForCurrentPlan();
    }

    private void activateCompanionNotificationForCurrentPlan() {
        if (selectedPlanId <= 0 || currentOverview == null || currentOverview.getPlan() == null) {
            return;
        }
        String planName = valueOrDefault(currentOverview.getPlan().getPlanName(), "巡礼行程");
        List<DepartureNotificationHelper.StopEntry> stopEntries =
                DepartureNotificationHelper.fromAttractions(currentDisplayedStops);
        boolean posted = DepartureNotificationHelper.showOrUpdateNotification(
                this,
                selectedPlanId,
                planName,
                stopEntries
        );
        updateCompanionNotificationButton(AppThemeStyler.resolvePalette(this));
        if (!posted) {
            showToast("未开启通知权限，无法在通知栏显示行中伴随进度");
        } else if (DepartureNotificationHelper.isCompanionActiveForPlan(this, selectedPlanId)) {
            showToast("已开启行中伴随通知，可在通知栏快捷打卡");
        } else {
            showToast("本路线已全部打卡完成");
        }
    }

    private void exportCurrentPlanToSystemCalendar() {
        if (selectedPlanId <= 0 || currentOverview == null || currentOverview.getPlan() == null) {
            showToast("请先选择一条待出行路线");
            return;
        }
        TourTravelPlanResult plan = currentOverview.getPlan();
        List<DepartureNotificationHelper.StopEntry> stopEntries =
                DepartureNotificationHelper.fromAttractions(currentDisplayedStops);
        String summaryText = !isBlank(plan.getDestinationSummary())
                ? plan.getDestinationSummary()
                : plan.getDescription();
        Intent calendarIntent = TravelCalendarExportHelper.buildInsertEventIntent(
                plan.getPlanName(),
                resolveCalendarExportDestination(plan),
                plan.getStartDate(),
                plan.getEndDate(),
                summaryText,
                stopEntries
        );
        try {
            startActivity(calendarIntent);
        } catch (ActivityNotFoundException e) {
            showToast("未检测到系统日历应用");
        }
    }

    private void openTaxiCardForStop(@NonNull TourTravelAttractionResult stop) {
        String planName = (currentOverview != null && currentOverview.getPlan() != null)
                ? trimOrEmpty(currentOverview.getPlan().getPlanName())
                : "";
        PilgrimTaxiCardHelper.TaxiCardPayload payload = PilgrimTaxiCardHelper.buildPayload(
                stop.getAttractionName(),
                stop.getAddress(),
                planName,
                stop.getLatitude(),
                stop.getLongitude()
        );
        PilgrimTaxiCardHelper.show(this, payload);
    }

    private void updateOfflinePackButton(@NonNull AppThemeStyler.Palette palette) {
        if (btnTravelOfflinePack == null) {
            return;
        }
        TravelOfflinePackHelper.OfflinePackSummary summary = selectedPlanId > 0
                ? TravelOfflinePackHelper.readPackSummary(this, selectedPlanId)
                : null;
        if (summary != null) {
            btnTravelOfflinePack.setText("✓ 已备离线包");
            int emeraldText = emeraldTextColor(palette);
            btnTravelOfflinePack.setBackgroundTintList(ColorStateList.valueOf(emeraldSoftBgColor(palette)));
            btnTravelOfflinePack.setTextColor(emeraldText);
            btnTravelOfflinePack.setIconTint(ColorStateList.valueOf(emeraldText));
            btnTravelOfflinePack.setStrokeWidth(Math.max(1, dp(1)));
            btnTravelOfflinePack.setStrokeColor(ColorStateList.valueOf(emeraldStrokeColor(palette)));
            btnTravelOfflinePack.setRippleColor(ColorStateList.valueOf(withAlpha(emeraldSolidColor(palette), 42)));
        } else {
            btnTravelOfflinePack.setText("离线急救包");
            styleOutlinePillButton(btnTravelOfflinePack, palette);
        }
    }

    private void updateChecklistButton(@NonNull AppThemeStyler.Palette palette) {
        if (btnTravelChecklist == null) {
            return;
        }
        TravelChecklistHelper.ChecklistProgress progress = selectedPlanId > 0
                ? TravelChecklistHelper.loadSavedProgressIfExists(this, selectedPlanId)
                : null;
        btnTravelChecklist.setText(TravelChecklistHelper.formatToolbarBadgeText(progress));
        if (progress != null && progress.isAllDone()) {
            int emeraldText = emeraldTextColor(palette);
            btnTravelChecklist.setBackgroundTintList(ColorStateList.valueOf(emeraldSoftBgColor(palette)));
            btnTravelChecklist.setTextColor(emeraldText);
            btnTravelChecklist.setIconTint(ColorStateList.valueOf(emeraldText));
            btnTravelChecklist.setStrokeWidth(Math.max(1, dp(1)));
            btnTravelChecklist.setStrokeColor(ColorStateList.valueOf(emeraldStrokeColor(palette)));
            btnTravelChecklist.setRippleColor(ColorStateList.valueOf(withAlpha(emeraldSolidColor(palette), 42)));
        } else {
            styleOutlinePillButton(btnTravelChecklist, palette);
        }
    }

    void openPlanChecklistSheet() {
        if (isFinishing() || isDestroyed() || selectedPlanId <= 0) {
            return;
        }
        String planName = (currentOverview != null && currentOverview.getPlan() != null)
                ? valueOrDefault(currentOverview.getPlan().getPlanName(), "巡礼行程")
                : "巡礼行程";
        List<DepartureNotificationHelper.StopEntry> stopEntries =
                DepartureNotificationHelper.fromAttractions(currentDisplayedStops);
        TravelChecklistSheet.show(this, selectedPlanId, planName, stopEntries, progress -> {
            AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(TravelPlanActivity.this);
            updateChecklistButton(palette);
        });
    }

    void showOfflinePackSheet() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (selectedPlanId <= 0 || currentOverview == null || currentOverview.getPlan() == null) {
            AppFeedbackBarHelper.show(this, "请先选择一条待出行路线", AppFeedbackBarHelper.Tone.WARNING);
            return;
        }
        final int planId = selectedPlanId;
        final TourTravelPlanOverviewResult overviewSnapshot = currentOverview;
        final String planName = valueOrDefault(overviewSnapshot.getPlan().getPlanName(), "巡礼计划");
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        final BottomSheetDialog dialog = new BottomSheetDialog(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));

        View handle = new View(this);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setShape(GradientDrawable.RECTANGLE);
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        root.addView(handle, handleLp);

        TextView tvEyebrow = new TextView(this);
        tvEyebrow.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvEyebrow.setText("✦ 行前离线急救包 · 无网 / 飞行模式可用");
        tvEyebrow.setTextColor(palette.primary);
        tvEyebrow.setTextSize(12f);
        tvEyebrow.setTypeface(null, Typeface.BOLD);
        root.addView(tvEyebrow);

        TextView tvTitle = new TextView(this);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText(planName);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(6);
        root.addView(tvTitle, titleLp);

        // Status inset card
        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        styleInsetContainer(statusCard, palette);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(14);
        root.addView(statusCard, statusLp);

        final TextView tvStatusBadge = new TextView(this);
        tvStatusBadge.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvStatusBadge.setTextSize(13.5f);
        tvStatusBadge.setTypeface(null, Typeface.BOLD);
        statusCard.addView(tvStatusBadge);

        final TextView tvStatusDetail = new TextView(this);
        tvStatusDetail.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvStatusDetail.setTextColor(palette.textSecondary);
        tvStatusDetail.setTextSize(12.5f);
        tvStatusDetail.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        detailLp.topMargin = dp(6);
        statusCard.addView(tvStatusDetail, detailLp);

        // Inline progress block (visible while building offline pack)
        final LinearLayout layoutProgress = new LinearLayout(this);
        layoutProgress.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        layoutProgress.setOrientation(LinearLayout.VERTICAL);
        layoutProgress.setVisibility(View.GONE);
        LinearLayout.LayoutParams progBlockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        progBlockLp.topMargin = dp(14);
        root.addView(layoutProgress, progBlockLp);

        final TextView tvProgressLabel = new TextView(this);
        tvProgressLabel.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvProgressLabel.setText("正在准备离线急救包…");
        tvProgressLabel.setTextColor(palette.textPrimary);
        tvProgressLabel.setTextSize(12.5f);
        tvProgressLabel.setTypeface(null, Typeface.BOLD);
        layoutProgress.addView(tvProgressLabel);

        final ProgressBar pbPack = new ProgressBar(
                this,
                null,
                android.R.attr.progressBarStyleHorizontal
        );
        pbPack.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        pbPack.setMax(100);
        pbPack.setProgress(0);
        applyDepartureProgressBarDrawable(pbPack, false, palette);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(7));
        pbLp.topMargin = dp(8);
        layoutProgress.addView(pbPack, pbLp);

        // Primary build CTA
        final MaterialButton btnBuildPack = new MaterialButton(this);
        btnBuildPack.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnBuildPack.setAllCaps(false);
        btnBuildPack.setTextSize(15f);
        btnBuildPack.setTypeface(null, Typeface.BOLD);
        btnBuildPack.setInsetTop(0);
        btnBuildPack.setInsetBottom(0);
        btnBuildPack.setMinHeight(dp(48));
        btnBuildPack.setCornerRadius(dp(16));
        AppThemeStyler.stylePrimaryFilledButton(btnBuildPack, palette);
        UiMotionHelper.attachSpringPress(btnBuildPack);
        LinearLayout.LayoutParams buildLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buildLp.topMargin = dp(16);
        root.addView(btnBuildPack, buildLp);

        // Outlined clear CTA (shown only when cached)
        final MaterialButton btnClearPack = new MaterialButton(this);
        btnClearPack.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnClearPack.setText("清除离线缓存");
        btnClearPack.setAllCaps(false);
        btnClearPack.setTextSize(14f);
        btnClearPack.setTypeface(null, Typeface.BOLD);
        btnClearPack.setInsetTop(0);
        btnClearPack.setInsetBottom(0);
        btnClearPack.setMinHeight(dp(44));
        btnClearPack.setCornerRadius(dp(16));
        btnClearPack.setBackgroundTintList(ColorStateList.valueOf(dangerBgColor(palette)));
        btnClearPack.setTextColor(dangerTextColor(palette));
        btnClearPack.setStrokeWidth(Math.max(1, dp(1)));
        btnClearPack.setStrokeColor(ColorStateList.valueOf(dangerStrokeColor(palette)));
        btnClearPack.setRippleColor(ColorStateList.valueOf(withAlpha(dangerStrokeColor(palette), 38)));
        UiMotionHelper.attachSpringPress(btnClearPack);
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clearLp.topMargin = dp(10);
        root.addView(btnClearPack, clearLp);

        final Runnable refreshPackUi = () -> {
            TravelOfflinePackHelper.OfflinePackSummary summary =
                    TravelOfflinePackHelper.readPackSummary(TravelPlanActivity.this, planId);
            if (summary != null) {
                tvStatusBadge.setText("✓ " + summary.formatStatusLabel());
                tvStatusBadge.setTextColor(emeraldTextColor(palette));
                String savedAt = summary.savedAtMs > 0L
                        ? new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                .format(new Date(summary.savedAtMs))
                        : "刚刚";
                tvStatusDetail.setText(String.format(
                        Locale.CHINA,
                        "已缓存 %d 个站点、%d 组拓扑底图与 %d 张参考图 · 更新于 %s。\n在信号薄弱或飞行模式下选择本路线将自动载入此离线急救包。",
                        summary.stopCount,
                        summary.cachedMapTiles,
                        summary.cachedImages,
                        savedAt
                ));
                btnBuildPack.setText("一键备好离线急救包");
                btnClearPack.setVisibility(View.VISIBLE);
            } else {
                tvStatusBadge.setText("尚未备好离线急救包");
                tvStatusBadge.setTextColor(palette.textPrimary);
                tvStatusDetail.setText(String.format(
                        Locale.CHINA,
                        "将一键离线保存本计划全部 %d 个站点坐标、简介，并预热明/暗双主题路线拓扑底图，海外漫游或无网飞行模式也可顺畅查看。",
                        currentDisplayedStops.size()
                ));
                btnBuildPack.setText("一键备好离线急救包");
                btnClearPack.setVisibility(View.GONE);
            }
            updateOfflinePackButton(palette);
        };
        refreshPackUi.run();

        btnBuildPack.setOnClickListener(view -> {
            if (offlinePackTaskRunning) {
                return;
            }
            UiMotionHelper.confirm(view);
            offlinePackTaskRunning = true;
            btnBuildPack.setEnabled(false);
            btnClearPack.setEnabled(false);
            layoutProgress.setVisibility(View.VISIBLE);
            pbPack.setProgress(8);
            tvProgressLabel.setText("正在保存行程数据与预热离线底图…");

            final Context appContext = getApplicationContext();
            backgroundExecutor.execute(() -> {
                try {
                    TravelOfflinePackHelper.OfflinePackSummary savedSummary =
                            TravelOfflinePackHelper.buildAndCacheOfflinePack(
                                    appContext,
                                    overviewSnapshot,
                                    (percent, stepLabel) -> runOnUiThread(() -> {
                                        if (isFinishing() || isDestroyed() || !dialog.isShowing()) {
                                            return;
                                        }
                                        int clamped = Math.max(0, Math.min(100, percent));
                                        pbPack.setProgress(clamped);
                                        if (!isBlank(stepLabel)) {
                                            tvProgressLabel.setText(stepLabel + " (" + clamped + "%)");
                                        }
                                    })
                            );
                    runOnUiThread(() -> {
                        offlinePackTaskRunning = false;
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (dialog.isShowing()) {
                            pbPack.setProgress(100);
                            applyDepartureProgressBarDrawable(pbPack, true, palette);
                            tvProgressLabel.setText("✓ 离线急救包已备好");
                            btnBuildPack.setEnabled(true);
                            btnClearPack.setEnabled(true);
                            refreshPackUi.run();
                        } else {
                            updateOfflinePackButton(AppThemeStyler.resolvePalette(TravelPlanActivity.this));
                        }
                        AppFeedbackBarHelper.show(
                                TravelPlanActivity.this,
                                "离线急救包已就绪：" + savedSummary.formatStatusLabel(),
                                AppFeedbackBarHelper.Tone.SUCCESS
                        );
                    });
                } catch (Exception e) {
                    String err = isBlank(e.getMessage()) ? "离线缓存准备失败，请稍后重试" : e.getMessage().trim();
                    runOnUiThread(() -> {
                        offlinePackTaskRunning = false;
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (dialog.isShowing()) {
                            layoutProgress.setVisibility(View.GONE);
                            btnBuildPack.setEnabled(true);
                            btnClearPack.setEnabled(true);
                        }
                        AppFeedbackBarHelper.show(
                                TravelPlanActivity.this,
                                err,
                                AppFeedbackBarHelper.Tone.ERROR
                        );
                    });
                }
            });
        });

        btnClearPack.setOnClickListener(view -> {
            if (offlinePackTaskRunning) {
                return;
            }
            UiMotionHelper.tick(view);
            boolean deleted = TravelOfflinePackHelper.deletePack(TravelPlanActivity.this, planId);
            layoutProgress.setVisibility(View.GONE);
            refreshPackUi.run();
            AppFeedbackBarHelper.show(
                    TravelPlanActivity.this,
                    deleted ? "已清除本路线离线急救包缓存" : "未找到可清除的离线缓存",
                    AppFeedbackBarHelper.Tone.NEUTRAL
            );
        });

        AppThemeStyler.applyToBottomSheet(this, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    void showGpxKmlActionSheet() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        String planName = (currentOverview != null && currentOverview.getPlan() != null)
                ? valueOrDefault(currentOverview.getPlan().getPlanName(), "pilgrim_route")
                : "pilgrim_route";
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "GPX / KML 轨迹互通",
                "免存储权限导出标准户外轨迹文件，或导入本地 GPX / KML 轨迹预览",
                new String[] {
                        "导出 GPX 1.1 轨迹 (.gpx)",
                        "导出 KML 路线 (.kml)",
                        "导入 GPX / KML 轨迹预览"
                },
                new String[] {
                        "兼容主流 GPS / 户外地图与轨迹记录工具",
                        "兼容 Google Earth 与谷歌我的地图路线图层",
                        "解析本地轨迹文件，预览路线拓扑并一键出示问路卡或导航"
                },
                new String[] {"export_gpx", "export_kml", "import_track"},
                "",
                selected -> {
                    if ("export_gpx".equals(selected)) {
                        if (PilgrimGpxKmlHelper.fromTravelStops(currentDisplayedStops).isEmpty()) {
                            AppFeedbackBarHelper.show(
                                    this,
                                    "当前计划暂无含坐标的站点，无法导出 GPX 轨迹",
                                    AppFeedbackBarHelper.Tone.WARNING
                            );
                            return;
                        }
                        try {
                            createGpxLauncher.launch(PilgrimGpxKmlHelper.buildExportFileName(
                                    planName, "gpx", System.currentTimeMillis()));
                        } catch (Exception e) {
                            AppFeedbackBarHelper.show(this, "未找到可用的系统文件保存器", AppFeedbackBarHelper.Tone.ERROR);
                        }
                    } else if ("export_kml".equals(selected)) {
                        if (PilgrimGpxKmlHelper.fromTravelStops(currentDisplayedStops).isEmpty()) {
                            AppFeedbackBarHelper.show(
                                    this,
                                    "当前计划暂无含坐标的站点，无法导出 KML 路线",
                                    AppFeedbackBarHelper.Tone.WARNING
                            );
                            return;
                        }
                        try {
                            createKmlLauncher.launch(PilgrimGpxKmlHelper.buildExportFileName(
                                    planName, "kml", System.currentTimeMillis()));
                        } catch (Exception e) {
                            AppFeedbackBarHelper.show(this, "未找到可用的系统文件保存器", AppFeedbackBarHelper.Tone.ERROR);
                        }
                    } else if ("import_track".equals(selected)) {
                        try {
                            openGpxKmlLauncher.launch(new String[] {"*/*"});
                        } catch (Exception e) {
                            AppFeedbackBarHelper.show(this, "未找到可用的系统文件选择器", AppFeedbackBarHelper.Tone.ERROR);
                        }
                    }
                }
        );
    }

    private void performTravelGpxKmlExport(@NonNull Uri targetUri, boolean asKml) {
        final List<TourTravelAttractionResult> stopsSnapshot = new ArrayList<>(currentDisplayedStops);
        final String planName = (currentOverview != null && currentOverview.getPlan() != null)
                ? valueOrDefault(currentOverview.getPlan().getPlanName(), "巡礼行程")
                : "巡礼行程";
        backgroundExecutor.execute(() -> {
            try {
                List<PilgrimGpxKmlHelper.TrackWaypoint> waypoints =
                        PilgrimGpxKmlHelper.fromTravelStops(stopsSnapshot);
                if (waypoints.isEmpty()) {
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            AppFeedbackBarHelper.show(
                                    TravelPlanActivity.this,
                                    "当前行程暂无有效坐标站点",
                                    AppFeedbackBarHelper.Tone.WARNING
                            );
                        }
                    });
                    return;
                }
                String xml = asKml
                        ? PilgrimGpxKmlHelper.exportToKml(planName, waypoints)
                        : PilgrimGpxKmlHelper.exportToGpx(planName, waypoints, System.currentTimeMillis());
                try (OutputStream out = getContentResolver().openOutputStream(targetUri)) {
                    if (out == null) {
                        throw new IOException("无法打开目标文件进行写入");
                    }
                    out.write(xml.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
                final int pointCount = waypoints.size();
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        AppFeedbackBarHelper.show(
                                TravelPlanActivity.this,
                                "已导出 " + (asKml ? "KML" : "GPX") + " 路线文件（" + pointCount + " 个坐标点）",
                                AppFeedbackBarHelper.Tone.SUCCESS
                        );
                    }
                });
            } catch (Exception e) {
                String msg = isBlank(e.getMessage()) ? "导出轨迹文件失败，请稍后重试" : e.getMessage().trim();
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        AppFeedbackBarHelper.show(
                                TravelPlanActivity.this,
                                msg,
                                AppFeedbackBarHelper.Tone.ERROR
                        );
                    }
                });
            }
        });
    }

    private void performTravelGpxKmlImport(@NonNull Uri sourceUri) {
        final String fileNameHint = resolveDisplayName(sourceUri);
        AppFeedbackBarHelper.show(this, "正在解析轨迹文件…", AppFeedbackBarHelper.Tone.NEUTRAL);
        backgroundExecutor.execute(() -> {
            try (InputStream inputStream = getContentResolver().openInputStream(sourceUri)) {
                if (inputStream == null) {
                    throw new IOException("无法读取所选轨迹文件");
                }
                PilgrimGpxKmlHelper.ParsedTrack parsedTrack =
                        PilgrimGpxKmlHelper.parseFromStream(inputStream, fileNameHint);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        showImportedTrackPreviewSheet(parsedTrack);
                    }
                });
            } catch (Exception e) {
                String msg = isBlank(e.getMessage())
                        ? "解析轨迹失败，请确认文件为有效的 GPX 或 KML 格式"
                        : e.getMessage().trim();
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        AppFeedbackBarHelper.show(
                                TravelPlanActivity.this,
                                msg,
                                AppFeedbackBarHelper.Tone.ERROR
                        );
                    }
                });
            }
        });
    }

    void showImportedTrackPreviewSheet(@NonNull PilgrimGpxKmlHelper.ParsedTrack parsedTrack) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        BottomSheetDialog dialog = new BottomSheetDialog(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));

        View handle = new View(this);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setShape(GradientDrawable.RECTANGLE);
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        root.addView(handle, handleLp);

        String formatTag = isBlank(parsedTrack.sourceFormat) ? "GPX" : parsedTrack.sourceFormat.trim();
        String trackTitle = valueOrDefault(parsedTrack.trackName, "导入轨迹路线");
        List<PilgrimGpxKmlHelper.TrackWaypoint> waypoints = parsedTrack.waypoints != null
                ? parsedTrack.waypoints
                : Collections.emptyList();

        TextView tvEyebrow = new TextView(this);
        tvEyebrow.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvEyebrow.setText("✦ 导入轨迹预览 · " + formatTag);
        tvEyebrow.setTextColor(palette.primary);
        tvEyebrow.setTextSize(12f);
        tvEyebrow.setTypeface(null, Typeface.BOLD);
        root.addView(tvEyebrow);

        TextView tvTitle = new TextView(this);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText(trackTitle);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(6);
        root.addView(tvTitle, titleLp);

        List<TourTravelAttractionResult> previewAttractions =
                PilgrimGpxKmlHelper.toTravelAttractions(waypoints);
        List<RouteTopologyHelper.TopologyStop> previewStops = new ArrayList<>(previewAttractions.size());
        for (int i = 0; i < previewAttractions.size(); i++) {
            TourTravelAttractionResult stop = previewAttractions.get(i);
            if (stop == null) {
                continue;
            }
            boolean hasCoords = TravelDepartureHelper.hasValidCoordinates(stop);
            double lat = (hasCoords && stop.getLatitude() != null) ? stop.getLatitude() : Double.NaN;
            double lng = (hasCoords && stop.getLongitude() != null) ? stop.getLongitude() : Double.NaN;
            previewStops.add(new RouteTopologyHelper.TopologyStop(
                    "import_" + i,
                    valueOrDefault(stop.getAttractionName(), "路点 #" + (i + 1)),
                    trimOrEmpty(stop.getDescription()),
                    lat,
                    lng,
                    hasCoords,
                    false,
                    0L
            ));
        }
        RouteTopologyHelper.TopologyModel previewModel = RouteTopologyHelper.buildModel(previewStops);

        TextView tvSubtitle = new TextView(this);
        tvSubtitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSubtitle.setText(String.format(
                Locale.CHINA,
                "共解析 %d 个有效坐标点 · %s · %s",
                waypoints.size(),
                previewModel.modeBadgeText,
                previewModel.spanBadgeText
        ));
        tvSubtitle.setTextColor(palette.textSecondary);
        tvSubtitle.setTextSize(12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        root.addView(tvSubtitle, subLp);

        LinearLayout contentContainer = AppThemeStyler.createSheetScrollContainer(this, root);
        contentContainer.setPadding(0, dp(12), 0, dp(4));

        // Live RouteTopologyCanvasView preview
        RouteTopologyCanvasView previewCanvas = new RouteTopologyCanvasView(this);
        previewCanvas.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        previewCanvas.setTopologyModel(previewModel, palette);
        LinearLayout.LayoutParams canvasLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(184));
        contentContainer.addView(previewCanvas, canvasLp);

        final TextView tvNodeHint = new TextView(this);
        tvNodeHint.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvNodeHint.setText("轻触拓扑节点或下方站点一键出示问路卡 / 地图导航");
        tvNodeHint.setTextColor(palette.textSecondary);
        tvNodeHint.setTextSize(11.5f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(6);
        hintLp.bottomMargin = dp(10);
        contentContainer.addView(tvNodeHint, hintLp);

        previewCanvas.setOnNodeSelectedListener((nodeIndex, stop) -> {
            if (stop != null) {
                int num = (nodeIndex >= 0 && nodeIndex < previewModel.nodes.size())
                        ? previewModel.nodes.get(nodeIndex).displayNumber
                        : (nodeIndex + 1);
                tvNodeHint.setText("#" + num + " · " + stop.label);
            }
        });

        // Compact list of imported waypoints with 1-tap Taxi Card & Navigate buttons
        int maxRows = Math.min(waypoints.size(), 50);
        for (int i = 0; i < maxRows; i++) {
            final PilgrimGpxKmlHelper.TrackWaypoint wp = waypoints.get(i);
            if (wp == null) {
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            styleInsetContainer(row, palette);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(8);

            TextView tvIndex = new TextView(this);
            tvIndex.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvIndex.setText(String.format(Locale.US, "%02d", i + 1));
            tvIndex.setTextSize(11f);
            tvIndex.setTypeface(null, Typeface.BOLD);
            tvIndex.setGravity(Gravity.CENTER);
            tvIndex.setTextColor(palette.primaryButtonFg);
            GradientDrawable numBg = new GradientDrawable();
            numBg.setShape(GradientDrawable.OVAL);
            numBg.setColor(palette.primaryButtonBg);
            tvIndex.setBackground(numBg);
            LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(dp(24), dp(24));
            numLp.setMarginEnd(dp(10));
            row.addView(tvIndex, numLp);

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            infoLp.setMarginEnd(dp(8));

            TextView tvWpName = new TextView(this);
            tvWpName.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvWpName.setText(valueOrDefault(wp.name, "路点 #" + (i + 1)));
            tvWpName.setTextColor(palette.textPrimary);
            tvWpName.setTextSize(13.5f);
            tvWpName.setTypeface(null, Typeface.BOLD);
            tvWpName.setMaxLines(1);
            tvWpName.setEllipsize(TextUtils.TruncateAt.END);
            infoCol.addView(tvWpName);

            String coordText = String.format(Locale.US, "%.4f, %.4f", wp.latitude, wp.longitude);
            TextView tvWpMeta = new TextView(this);
            tvWpMeta.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvWpMeta.setText(isBlank(wp.description) ? coordText : wp.description.trim());
            tvWpMeta.setTextColor(palette.textSecondary);
            tvWpMeta.setTextSize(11.5f);
            tvWpMeta.setMaxLines(1);
            tvWpMeta.setEllipsize(TextUtils.TruncateAt.END);
            infoCol.addView(tvWpMeta);
            row.addView(infoCol, infoLp);

            TextView btnWpTaxi = new TextView(this);
            btnWpTaxi.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            btnWpTaxi.setText("问路卡");
            btnWpTaxi.setTextSize(11.5f);
            btnWpTaxi.setTypeface(null, Typeface.BOLD);
            btnWpTaxi.setGravity(Gravity.CENTER);
            btnWpTaxi.setPadding(dp(9), dp(6), dp(9), dp(6));
            btnWpTaxi.setClickable(true);
            btnWpTaxi.setFocusable(true);
            styleStopQuickActionPill(btnWpTaxi, false, palette);
            UiMotionHelper.attachSpringPress(btnWpTaxi);
            btnWpTaxi.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                PilgrimTaxiCardHelper.TaxiCardPayload payload = PilgrimTaxiCardHelper.buildPayload(
                        wp.name,
                        wp.description,
                        trackTitle,
                        wp.latitude,
                        wp.longitude
                );
                PilgrimTaxiCardHelper.show(TravelPlanActivity.this, payload);
            });
            LinearLayout.LayoutParams wpTaxiLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wpTaxiLp.setMarginEnd(dp(6));
            row.addView(btnWpTaxi, wpTaxiLp);

            TextView btnWpNav = new TextView(this);
            btnWpNav.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            btnWpNav.setText("导航");
            btnWpNav.setTextSize(11.5f);
            btnWpNav.setTypeface(null, Typeface.BOLD);
            btnWpNav.setGravity(Gravity.CENTER);
            btnWpNav.setPadding(dp(9), dp(6), dp(9), dp(6));
            btnWpNav.setClickable(true);
            btnWpNav.setFocusable(true);
            styleStopQuickActionPill(btnWpNav, true, palette);
            UiMotionHelper.attachSpringPress(btnWpNav);
            btnWpNav.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                openCoordinateMapNavigation(wp.latitude, wp.longitude, wp.name);
            });
            row.addView(btnWpNav);

            contentContainer.addView(row, rowLp);
        }

        if (waypoints.size() > maxRows) {
            TextView tvMore = new TextView(this);
            tvMore.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvMore.setText(String.format(Locale.CHINA, "已展示前 %d 个路点（共 %d 个）", maxRows, waypoints.size()));
            tvMore.setTextColor(palette.textSecondary);
            tvMore.setTextSize(11.5f);
            tvMore.setGravity(Gravity.CENTER_HORIZONTAL);
            tvMore.setPadding(0, dp(4), 0, dp(6));
            contentContainer.addView(tvMore);
        }

        MaterialButton btnClose = new MaterialButton(this);
        btnClose.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnClose.setText("关闭预览");
        btnClose.setAllCaps(false);
        btnClose.setTextSize(14.5f);
        btnClose.setTypeface(null, Typeface.BOLD);
        btnClose.setInsetTop(0);
        btnClose.setInsetBottom(0);
        btnClose.setMinHeight(dp(46));
        btnClose.setCornerRadius(dp(16));
        AppThemeStyler.stylePrimaryFilledButton(btnClose, palette);
        UiMotionHelper.attachSpringPress(btnClose);
        btnClose.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = dp(12);
        root.addView(btnClose, closeLp);

        AppThemeStyler.applyToBottomSheet(this, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void openCoordinateMapNavigation(double latitude, double longitude, @Nullable String label) {
        String safeLabel = valueOrDefault(label, "目的地");
        String geoUri = String.format(
                Locale.US,
                "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                latitude,
                longitude,
                latitude,
                longitude,
                Uri.encode(safeLabel)
        );
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(geoUri)));
        } catch (Exception primaryError) {
            try {
                String webFallback = String.format(
                        Locale.US,
                        "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f",
                        latitude,
                        longitude
                );
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webFallback)));
            } catch (Exception fallbackError) {
                showToast("未找到可用的地图导航应用");
            }
        }
    }

    @Nullable
    private String resolveDisplayName(@NonNull Uri uri) {
        try (Cursor cursor = getContentResolver().query(
                uri,
                new String[] {OpenableColumns.DISPLAY_NAME},
                null,
                null,
                null
        )) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (!isBlank(name)) {
                        return name.trim();
                    }
                }
            }
        } catch (Exception ignored) {
            // Fall back to URI segment
        }
        return uri.getLastPathSegment();
    }

    @NonNull
    private String resolveCalendarExportDestination(@NonNull TourTravelPlanResult plan) {
        String formatted = formatDetailDestination(plan);
        return "目的地待定".equals(formatted) ? "" : formatted;
    }

    private void pinCurrentPlanToHomeScreen() {
        if (selectedPlanId <= 0 || currentOverview == null || currentOverview.getPlan() == null) {
            Toast.makeText(this, "请先选择一条待出行路线", Toast.LENGTH_SHORT).show();
            return;
        }
        String planName = valueOrDefault(currentOverview.getPlan().getPlanName(), "巡礼行程");
        boolean requested = PilgrimShortcutHelper.requestPinTravelPlanShortcut(this, selectedPlanId, planName);
        if (requested) {
            Toast.makeText(this, "已请求在桌面添加「" + planName + "」快捷方式", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "当前系统桌面暂不支持固定快捷方式", Toast.LENGTH_SHORT).show();
        }
    }

    private void moveDisplayedStop(int index, int delta) {
        if (departureHelper == null || selectedPlanId <= 0 || currentDisplayedStops.size() <= 1) {
            return;
        }
        List<TourTravelAttractionResult> updated = delta < 0
                ? departureHelper.moveStopUp(selectedPlanId, currentDisplayedStops, index)
                : departureHelper.moveStopDown(selectedPlanId, currentDisplayedStops, index);
        currentDisplayedStops = updated;
        renderStopTimeline(currentDisplayedStops, AppThemeStyler.resolvePalette(this));
    }

    private void sortCurrentStopsByNearestDistance() {
        if (departureHelper == null || selectedPlanId <= 0
                || TravelDepartureHelper.countStopsWithCoordinates(currentDisplayedStops) < 2) {
            return;
        }
        currentDisplayedStops = departureHelper.sortAndSaveNearestOrder(selectedPlanId, currentDisplayedStops);
        renderStopTimeline(currentDisplayedStops, AppThemeStyler.resolvePalette(this));
        showToast("已按站点距离顺路排序");
    }

    private void resetCurrentStopsOrder() {
        if (departureHelper == null || selectedPlanId <= 0) {
            return;
        }
        departureHelper.resetStopOrder(selectedPlanId);
        currentDisplayedStops = new ArrayList<>(currentServerStops);
        renderStopTimeline(currentDisplayedStops, AppThemeStyler.resolvePalette(this));
        showToast("已恢复原始站点顺序");
    }

    private void openStopMapNavigation(@NonNull TourTravelAttractionResult stop) {
        String stopName = trimOrEmpty(stop.getAttractionName());
        String stopAddress = trimOrEmpty(stop.getAddress());
        boolean hasCoords = TravelDepartureHelper.hasValidCoordinates(stop);
        String label = !stopName.isEmpty() ? stopName : (!stopAddress.isEmpty() ? stopAddress : "目的地");
        String queryText = (stopName + (stopAddress.isEmpty() ? "" : " " + stopAddress)).trim();
        if (!hasCoords && queryText.isEmpty() && currentOverview != null && currentOverview.getPlan() != null) {
            queryText = trimOrEmpty(currentOverview.getPlan().getDestinationName());
        }
        if (!hasCoords && queryText.isEmpty()) {
            showToast("该站点暂无可导航的位置信息");
            return;
        }

        String geoUri = hasCoords
                ? String.format(
                Locale.US,
                "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                stop.getLatitude(),
                stop.getLongitude(),
                stop.getLatitude(),
                stop.getLongitude(),
                Uri.encode(label)
        )
                : "geo:0,0?q=" + Uri.encode(queryText);

        try {
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(geoUri));
            startActivity(mapIntent);
        } catch (Exception primaryError) {
            try {
                String webFallback = hasCoords
                        ? String.format(
                        Locale.US,
                        "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f",
                        stop.getLatitude(),
                        stop.getLongitude()
                )
                        : "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(queryText);
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webFallback)));
            } catch (Exception fallbackError) {
                showToast("未找到可用的地图导航应用");
            }
        }
    }

    private void openOnSiteRecognition() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
    }

    private void openGhostCameraForStop(@NonNull TourTravelAttractionResult stop) {
        String stopTitle = valueOrDefault(stop.getAttractionName(), "巡礼机位拍摄");
        String address = trimOrEmpty(stop.getAddress());
        String planName = (currentOverview != null && currentOverview.getPlan() != null)
                ? trimOrEmpty(currentOverview.getPlan().getPlanName())
                : "";
        String subtitle;
        if (!address.isEmpty() && !planName.isEmpty()) {
            subtitle = address + " · " + planName;
        } else if (!address.isEmpty()) {
            subtitle = address;
        } else {
            subtitle = planName;
        }
        Intent cameraIntent = new Intent(this, GhostOverlayCameraActivity.class);
        cameraIntent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_TITLE, stopTitle);
        if (!subtitle.isEmpty()) {
            cameraIntent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_SUBTITLE, subtitle);
        }
        if (TravelDepartureHelper.hasValidCoordinates(stop)
                && stop.getLatitude() != null
                && stop.getLongitude() != null) {
            cameraIntent.putExtra(
                    GhostOverlayCameraActivity.EXTRA_TARGET_LATITUDE,
                    stop.getLatitude().doubleValue()
            );
            cameraIntent.putExtra(
                    GhostOverlayCameraActivity.EXTRA_TARGET_LONGITUDE,
                    stop.getLongitude().doubleValue()
            );
        }
        cameraIntent.putExtra(GhostOverlayCameraActivity.EXTRA_OPEN_IN_HOME_ON_CAPTURE, true);
        startActivity(cameraIntent);
    }

    private void applyStopCheckedVisuals(
            @NonNull TextView tvStopNumber,
            @NonNull MaterialCardView cardStop,
            @Nullable TextView tvStopCheckInPill,
            int stopIndex,
            boolean isChecked,
            int defaultInsetStrokeColor,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable circleBg = new GradientDrawable();
        circleBg.setShape(GradientDrawable.OVAL);
        if (isChecked) {
            tvStopNumber.setText("✓");
            circleBg.setColor(emeraldSolidColor(palette));
            circleBg.setStroke(dp(2), emeraldSoftBgColor(palette));
            tvStopNumber.setTextColor(emeraldSolidFgColor(palette));
            cardStop.setStrokeColor(emeraldStrokeColor(palette));
        } else {
            tvStopNumber.setText(String.format(Locale.US, "%02d", stopIndex + 1));
            circleBg.setColor(palette.primaryButtonBg);
            circleBg.setStroke(dp(2), palette.softPrimaryBg);
            tvStopNumber.setTextColor(palette.primaryButtonFg);
            cardStop.setStrokeColor(defaultInsetStrokeColor);
        }
        tvStopNumber.setBackground(circleBg);

        if (tvStopCheckInPill != null) {
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setShape(GradientDrawable.RECTANGLE);
            pillBg.setCornerRadius(dp(999));
            if (isChecked) {
                tvStopCheckInPill.setText("✓ 已打卡");
                pillBg.setColor(emeraldSoftBgColor(palette));
                pillBg.setStroke(Math.max(1, dp(1)), emeraldStrokeColor(palette));
                tvStopCheckInPill.setTextColor(emeraldTextColor(palette));
            } else {
                tvStopCheckInPill.setText("打卡");
                pillBg.setColor(palette.softPrimaryBg);
                pillBg.setStroke(Math.max(1, dp(1)), withAlpha(palette.primary, palette.isDark ? 96 : 64));
                tvStopCheckInPill.setTextColor(softAccentTextColor(palette));
            }
            tvStopCheckInPill.setBackground(pillBg);
        }
    }

    private void styleDepartureProgressPill(
            @NonNull TextView pill,
            boolean hasProgress,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        if (hasProgress) {
            bg.setColor(emeraldSoftBgColor(palette));
            bg.setStroke(Math.max(1, dp(1)), emeraldStrokeColor(palette));
            pill.setTextColor(emeraldTextColor(palette));
        } else {
            bg.setColor(palette.softPrimaryBg);
            bg.setStroke(Math.max(1, dp(1)), withAlpha(palette.primary, palette.isDark ? 96 : 64));
            pill.setTextColor(softAccentTextColor(palette));
        }
        pill.setBackground(bg);
    }

    private void applyDepartureProgressBarDrawable(
            @NonNull ProgressBar progressBar,
            boolean hasProgress,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int radius = dp(999);
        GradientDrawable track = new GradientDrawable();
        track.setShape(GradientDrawable.RECTANGLE);
        track.setCornerRadius(radius);
        track.setColor(palette.isDark ? withAlpha(palette.stroke, 150) : palette.disabledBg);

        GradientDrawable fill = new GradientDrawable();
        fill.setShape(GradientDrawable.RECTANGLE);
        fill.setCornerRadius(radius);
        fill.setColor(hasProgress ? emeraldSolidColor(palette) : palette.primary);

        ClipDrawable progressClip = new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable layerDrawable = new LayerDrawable(new Drawable[] {track, progressClip});
        layerDrawable.setId(0, android.R.id.background);
        layerDrawable.setId(1, android.R.id.progress);
        int currentProgress = progressBar.getProgress();
        progressBar.setProgressDrawable(layerDrawable);
        progressBar.setProgress(0);
        progressBar.setProgress(currentProgress);
    }

    private void styleOutlinePillButton(
            @NonNull MaterialButton button,
            @NonNull AppThemeStyler.Palette palette
    ) {
        button.setBackgroundTintList(ColorStateList.valueOf(palette.surface));
        button.setTextColor(palette.textSecondary);
        button.setIconTint(ColorStateList.valueOf(palette.textSecondary));
        button.setStrokeWidth(Math.max(1, dp(1)));
        button.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        button.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));
    }

    private void styleReorderControlPill(
            @NonNull TextView button,
            boolean enabled,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        if (enabled) {
            bg.setColor(palette.surface);
            bg.setStroke(Math.max(1, dp(1)), palette.stroke);
            button.setTextColor(palette.textPrimary);
            button.setAlpha(1f);
        } else {
            bg.setColor(palette.disabledBg);
            bg.setStroke(Math.max(1, dp(1)), withAlpha(palette.stroke, 110));
            button.setTextColor(palette.disabledText);
            button.setAlpha(0.6f);
        }
        button.setBackground(bg);
    }

    private void styleStopQuickActionPill(
            @NonNull TextView button,
            boolean emphasizedSecondary,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(12));
        if (emphasizedSecondary) {
            bg.setColor(palette.softPrimaryBg);
            bg.setStroke(Math.max(1, dp(1)), withAlpha(palette.primary, palette.isDark ? 96 : 64));
            button.setTextColor(softAccentTextColor(palette));
        } else {
            bg.setColor(palette.surface);
            bg.setStroke(Math.max(1, dp(1)), palette.stroke);
            button.setTextColor(palette.textPrimary);
        }
        button.setBackground(bg);
    }

    private int emeraldTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#4ADE80") : Color.parseColor("#0F7B58");
    }

    private int emeraldSoftBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#143A30") : Color.parseColor("#E3F9F3");
    }

    private int emeraldStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#256B56") : Color.parseColor("#86EFAC");
    }

    private int emeraldSolidColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#34D399") : Color.parseColor("#0F7B58");
    }

    private int emeraldSolidFgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#0B1024") : Color.WHITE;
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
        currentServerStops = new ArrayList<>();
        currentDisplayedStops = new ArrayList<>();
        stopOnsiteRadar(false);
        clearSolarLightStrip();
        layoutTravelPlanList.removeAllViews();
        layoutTravelTimeline.removeAllViews();
        if (layoutDepartureProgressBlock != null) {
            layoutDepartureProgressBlock.setVisibility(View.GONE);
        }

        pbTravelSync.setVisibility(View.GONE);
        cardTravelPlanStatus.setVisibility(View.GONE);
        if (layoutTravelPlanListHeaderRow != null) {
            layoutTravelPlanListHeaderRow.setVisibility(View.GONE);
        }
        tvTravelPlanListHeader.setVisibility(View.GONE);
        layoutTravelPlanList.setVisibility(View.GONE);
        cardTravelPlanDetail.setVisibility(View.GONE);
        cardTravelEmpty.setVisibility(View.VISIBLE);
        updateAddPlaceButton();

        switch (mode) {
            case LOGGED_OUT:
                updateHeaderBadge("未登录");
                tvTravelPlanStatus.setText("登录后即可同步待出行路线");
                tvTravelEmptyBadge.setText("✦ 路线档案");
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
                tvTravelEmptyBadge.setText("✦ 暂无行程");
                tvTravelEmptyBadge.setBackgroundResource(R.drawable.bg_travel_badge_empty);
                ivTravelEmptyIllustration.setImageResource(R.drawable.illustration_journey_domestic);
                tvTravelEmptyTitle.setText("还没有待出行计划");
                if (!isBlank(currentPlaceName)) {
                    tvTravelEmptyMessage.setText(String.format(
                            Locale.CHINA,
                            "先创建一个待出行计划，创建后即可把「%s」直接收入行程清单。",
                            currentPlaceName.trim()
                    ));
                } else {
                    tvTravelEmptyMessage.setText("现在就可以在 APP 内新建待出行计划，随时收录识图地点或接收巡礼助手的行程提案。");
                }
                btnTravelEmptyAction.setText("＋ 新建待出行计划");
                btnTravelEmptyAction.setIconResource(R.drawable.ic_route_plan);
                btnTravelEmptyAction.setOnClickListener(view -> {
                    UiMotionHelper.tick(view);
                    showCreateTravelPlanSheet();
                });
                break;

            case SYNC_FAILED:
                updateHeaderBadge("同步受限");
                tvTravelPlanStatus.setText("暂时无法同步云端计划");
                tvTravelEmptyBadge.setText("✦ 同步暂缓");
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

    private void showCreateTravelPlanSheet() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (authSession == null || !authSession.isLoggedIn()) {
            showToast("请先登录后再新建待出行计划");
            showLoggedOutState();
            return;
        }

        String sessionCredential = authSession.getToken();
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        final BottomSheetDialog dialog = new BottomSheetDialog(this);
        configureSoftInputResize(dialog);

        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));
        int sheetRadius = dp(28);
        GradientDrawable rootBg = new GradientDrawable();
        rootBg.setShape(GradientDrawable.RECTANGLE);
        rootBg.setCornerRadii(new float[] {sheetRadius, sheetRadius, sheetRadius, sheetRadius, 0, 0, 0, 0});
        rootBg.setColor(palette.surface);
        root.setBackground(rootBg);

        View handle = new View(this);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setShape(GradientDrawable.RECTANGLE);
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(16);
        root.addView(handle, handleLp);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("新建待出行计划");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        root.addView(tvTitle);

        TextView tvSubtitle = new TextView(this);
        tvSubtitle.setText("创建后即可在 APP 内直接添加识图地点或接收助手行程提案");
        tvSubtitle.setTextColor(palette.textSecondary);
        tvSubtitle.setTextSize(12.5f);
        tvSubtitle.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(14);
        root.addView(tvSubtitle, subLp);

        LinearLayout formContainer = AppThemeStyler.createSheetScrollContainer(this, root);
        formContainer.setPadding(0, 0, 0, dp(4));

        String suggestedDestination = suggestDestinationFromExtras();
        String suggestedPlanName = getIntent().getStringExtra(EXTRA_CREATE_PLAN);
        if (isBlank(suggestedPlanName)) suggestedPlanName = suggestPlanNameFromExtras(suggestedDestination);

        // Field 1: 计划名称 *
        formContainer.addView(createFormFieldLabel("计划名称 *", palette, 0));
        final EditText etPlanName = createFormInput(
                palette,
                "例如：镰仓江之电三日巡礼",
                suggestedPlanName,
                60,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                EditorInfo.IME_ACTION_NEXT,
                false
        );
        LinearLayout.LayoutParams inputLp1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp1.topMargin = dp(6);
        formContainer.addView(etPlanName, inputLp1);

        final TextView tvPlanNameError = createInlineErrorText(palette);
        formContainer.addView(tvPlanNameError);

        // Field 2: 目的地 *
        formContainer.addView(createFormFieldLabel("目的地 *", palette, dp(14)));
        final EditText etDestination = createFormInput(
                palette,
                "例如：日本镰仓 / 东京秋叶原",
                suggestedDestination,
                60,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
                EditorInfo.IME_ACTION_NEXT,
                false
        );
        LinearLayout.LayoutParams inputLp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp2.topMargin = dp(6);
        formContainer.addView(etDestination, inputLp2);

        final TextView tvDestinationError = createInlineErrorText(palette);
        formContainer.addView(tvDestinationError);

        // Field 3: 预计天数（选填）
        formContainer.addView(createFormFieldLabel("预计天数（选填）", palette, dp(14)));
        final int[] quickDayOptions = {1, 2, 3, 5};
        final TextView[] dayChips = new TextView[quickDayOptions.length];
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams chipRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipRowLp.topMargin = dp(6);
        formContainer.addView(chipRow, chipRowLp);

        final EditText etTravelDays = createFormInput(
                palette,
                "留空或输入其他天数（1–90）",
                "",
                2,
                InputType.TYPE_CLASS_NUMBER,
                EditorInfo.IME_ACTION_NEXT,
                false
        );
        LinearLayout.LayoutParams inputLp3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp3.topMargin = dp(8);
        formContainer.addView(etTravelDays, inputLp3);

        final TextView tvDaysError = createInlineErrorText(palette);
        formContainer.addView(tvDaysError);

        final int[] selectedQuickDay = {0};
        final boolean[] syncingDays = {false};
        final Runnable renderDayChips = () -> {
            for (int i = 0; i < dayChips.length; i++) {
                boolean selected = selectedQuickDay[0] == quickDayOptions[i];
                styleQuickDayChip(dayChips[i], selected, palette);
            }
        };

        for (int i = 0; i < quickDayOptions.length; i++) {
            final int days = quickDayOptions[i];
            TextView chip = new TextView(this);
            chip.setText(String.format(Locale.CHINA, "%d天", days));
            chip.setGravity(Gravity.CENTER);
            chip.setMinHeight(dp(34));
            chip.setTextSize(13f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setPadding(dp(8), dp(6), dp(8), dp(6));
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < quickDayOptions.length - 1) {
                chipLp.setMarginEnd(dp(8));
            }
            UiMotionHelper.attachSpringPress(chip);
            chip.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                syncingDays[0] = true;
                if (selectedQuickDay[0] == days) {
                    selectedQuickDay[0] = 0;
                    etTravelDays.setText("");
                } else {
                    selectedQuickDay[0] = days;
                    String text = String.valueOf(days);
                    etTravelDays.setText(text);
                    etTravelDays.setSelection(text.length());
                }
                syncingDays[0] = false;
                tvDaysError.setVisibility(View.GONE);
                applyFormInputBackground(etTravelDays, palette, false);
                renderDayChips.run();
            });
            dayChips[i] = chip;
            chipRow.addView(chip, chipLp);
        }
        renderDayChips.run();

        // Field 4: 行程备注（选填）
        formContainer.addView(createFormFieldLabel("行程备注（选填）", palette, dp(14)));
        final EditText etNote = createFormInput(
                palette,
                "例如：沿江之电拍日落机位、预留半天自由活动",
                "",
                300,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                EditorInfo.IME_ACTION_DONE,
                true
        );
        LinearLayout.LayoutParams inputLp4 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inputLp4.topMargin = dp(6);
        inputLp4.bottomMargin = dp(8);
        formContainer.addView(etNote, inputLp4);

        // Inline submit error banner (anchored above primary CTA)
        final TextView tvSubmitError = new TextView(this);
        tvSubmitError.setTextColor(dangerTextColor(palette));
        tvSubmitError.setTextSize(12.5f);
        tvSubmitError.setTypeface(null, Typeface.BOLD);
        tvSubmitError.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable submitErrBg = new GradientDrawable();
        submitErrBg.setShape(GradientDrawable.RECTANGLE);
        submitErrBg.setCornerRadius(dp(12));
        submitErrBg.setColor(dangerBgColor(palette));
        submitErrBg.setStroke(Math.max(1, dp(1)), dangerStrokeColor(palette));
        tvSubmitError.setBackground(submitErrBg);
        tvSubmitError.setVisibility(View.GONE);
        LinearLayout.LayoutParams submitErrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        submitErrLp.topMargin = dp(10);
        root.addView(tvSubmitError, submitErrLp);

        // Auto-clear inline errors when user edits inputs
        attachErrorClearWatcher(etPlanName, tvPlanNameError, tvSubmitError, palette);
        attachErrorClearWatcher(etDestination, tvDestinationError, tvSubmitError, palette);
        etTravelDays.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                tvDaysError.setVisibility(View.GONE);
                tvSubmitError.setVisibility(View.GONE);
                applyFormInputBackground(etTravelDays, palette, false);
                if (syncingDays[0]) {
                    return;
                }
                int parsed = parsePositiveIntOrZero(s == null ? "" : s.toString());
                int matched = 0;
                for (int option : quickDayOptions) {
                    if (option == parsed) {
                        matched = option;
                        break;
                    }
                }
                selectedQuickDay[0] = matched;
                renderDayChips.run();
            }
        });
        etNote.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                tvSubmitError.setVisibility(View.GONE);
            }
        });

        // Sole solid primary CTA
        final MaterialButton btnSubmit = new MaterialButton(this);
        btnSubmit.setText("创建待出行计划");
        btnSubmit.setAllCaps(false);
        btnSubmit.setTextSize(15f);
        btnSubmit.setTypeface(null, Typeface.BOLD);
        btnSubmit.setInsetTop(0);
        btnSubmit.setInsetBottom(0);
        btnSubmit.setMinHeight(dp(48));
        btnSubmit.setCornerRadius(dp(16));
        AppThemeStyler.stylePrimaryFilledButton(btnSubmit, palette);
        UiMotionHelper.attachSpringPress(btnSubmit);
        LinearLayout.LayoutParams submitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        submitLp.topMargin = dp(12);
        root.addView(btnSubmit, submitLp);

        final boolean[] submitting = {false};
        btnSubmit.setOnClickListener(view -> {
            if (!authSession.isLoggedIn() || !sessionCredential.equals(authSession.getToken())) {
                dialog.dismiss();
                showToast("登录账号已变化，请重新新建计划");
                loadTravelPlans();
                return;
            }
            if (submitting[0]) {
                return;
            }
            tvPlanNameError.setVisibility(View.GONE);
            tvDestinationError.setVisibility(View.GONE);
            tvDaysError.setVisibility(View.GONE);
            tvSubmitError.setVisibility(View.GONE);
            applyFormInputBackground(etPlanName, palette, false);
            applyFormInputBackground(etDestination, palette, false);
            applyFormInputBackground(etTravelDays, palette, false);

            String planName = readTrimmed(etPlanName);
            String destinationName = readTrimmed(etDestination);
            String daysRaw = readTrimmed(etTravelDays);
            String note = readTrimmed(etNote);

            View firstInvalid = null;
            if (planName.isEmpty()) {
                tvPlanNameError.setText("请输入计划名称");
                tvPlanNameError.setVisibility(View.VISIBLE);
                applyFormInputBackground(etPlanName, palette, true);
                UiMotionHelper.shakeError(etPlanName);
                firstInvalid = etPlanName;
            }
            if (destinationName.isEmpty()) {
                tvDestinationError.setText("请输入目的地");
                tvDestinationError.setVisibility(View.VISIBLE);
                applyFormInputBackground(etDestination, palette, true);
                UiMotionHelper.shakeError(etDestination);
                if (firstInvalid == null) {
                    firstInvalid = etDestination;
                }
            }
            int travelDays = 0;
            if (!daysRaw.isEmpty()) {
                travelDays = parsePositiveIntOrZero(daysRaw);
                if (travelDays <= 0 || travelDays > 90) {
                    tvDaysError.setText("预计天数请填写 1–90 的整数，或留空");
                    tvDaysError.setVisibility(View.VISIBLE);
                    applyFormInputBackground(etTravelDays, palette, true);
                    UiMotionHelper.shakeError(etTravelDays);
                    if (firstInvalid == null) {
                        firstInvalid = etTravelDays;
                    }
                }
            }
            if (firstInvalid != null) {
                firstInvalid.requestFocus();
                return;
            }

            if (authSession == null || !authSession.isLoggedIn()) {
                dialog.dismiss();
                showLoggedOutState();
                return;
            }

            submitting[0] = true;
            setCreateSheetSubmitting(dialog, btnSubmit, etPlanName, etDestination, etTravelDays, etNote, dayChips, true);

            TourInfoApiClient.TravelPlanCreatePayload payload = new TourInfoApiClient.TravelPlanCreatePayload()
                    .planName(planName)
                    .destinationName(destinationName)
                    .travelStatus("pending");
            if (travelDays > 0) {
                payload.travelDays(travelDays);
            }
            if (!note.isEmpty()) {
                payload.destinationSummary(note).description(note);
            }

            tourInfoApiClient.createTravelPlan(payload, sessionCredential, new TourInfoApiClient.ApiCallback<TourTravelPlanResult>() {
                @Override
                public void onSuccess(TourTravelPlanResult created) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (!sessionCredential.equals(authSession.getToken())) return;
                        displayedRevision = ++planRevision;
                        UiMotionHelper.confirm(btnSubmit);
                        if (dialog.isShowing()) {
                            dialog.dismiss();
                        }
                        String createdName = (created != null && !isBlank(created.getPlanName()))
                                ? created.getPlanName().trim()
                                : planName;
                        showToast("已创建待出行计划「" + createdName + "」");
                        if (created != null && created.getId() > 0) {
                            selectedPlanId = created.getId();
                        }
                        loadTravelPlans();
                    });
                }

                @Override
                public void onFailure(@NonNull Exception exception) {
                    if (handleAuthFailureIfNeeded(exception)) {
                        runOnUiThread(() -> {
                            if (dialog.isShowing()) {
                                dialog.dismiss();
                            }
                        });
                        return;
                    }
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        submitting[0] = false;
                        setCreateSheetSubmitting(dialog, btnSubmit, etPlanName, etDestination, etTravelDays, etNote, dayChips, false);
                        tvSubmitError.setText(formatCreatePlanError(exception));
                        tvSubmitError.setVisibility(View.VISIBLE);
                        UiMotionHelper.shakeError(tvSubmitError);
                    });
                }
            });
        });

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void setCreateSheetSubmitting(
            @NonNull BottomSheetDialog dialog,
            @NonNull MaterialButton btnSubmit,
            @NonNull EditText etPlanName,
            @NonNull EditText etDestination,
            @NonNull EditText etTravelDays,
            @NonNull EditText etNote,
            @NonNull TextView[] dayChips,
            boolean loading
    ) {
        dialog.setCancelable(!loading);
        btnSubmit.setEnabled(!loading);
        btnSubmit.setText(loading ? "正在创建待出行计划..." : "创建待出行计划");
        etPlanName.setEnabled(!loading);
        etDestination.setEnabled(!loading);
        etTravelDays.setEnabled(!loading);
        etNote.setEnabled(!loading);
        for (TextView chip : dayChips) {
            chip.setEnabled(!loading);
            chip.setAlpha(loading ? 0.55f : 1f);
        }
    }

    @NonNull
    private TextView createFormFieldLabel(
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette,
            int topMarginPx
    ) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(palette.textPrimary);
        label.setTextSize(13f);
        label.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMarginPx;
        label.setLayoutParams(lp);
        return label;
    }

    @NonNull
    private EditText createFormInput(
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String hint,
            @NonNull String initialValue,
            int maxLength,
            int inputType,
            int imeOptions,
            boolean multiline
    ) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setText(initialValue);
        if (!initialValue.isEmpty()) {
            editText.setSelection(initialValue.length());
        }
        editText.setTextColor(palette.textPrimary);
        editText.setHintTextColor(palette.textSecondary);
        editText.setTextSize(14.5f);
        editText.setFilters(new InputFilter[] {new InputFilter.LengthFilter(maxLength)});
        if (multiline) {
            editText.setSingleLine(false);
            editText.setMinLines(2);
            editText.setMaxLines(4);
            editText.setMinHeight(dp(76));
            editText.setGravity(Gravity.TOP | Gravity.START);
            editText.setPadding(dp(14), dp(12), dp(14), dp(12));
        } else {
            editText.setSingleLine(true);
            editText.setMinHeight(dp(44));
            editText.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            editText.setPadding(dp(14), dp(10), dp(14), dp(10));
        }
        editText.setInputType(inputType);
        editText.setImeOptions(imeOptions);
        applyFormInputBackground(editText, palette, false);
        return editText;
    }

    private void applyFormInputBackground(
            @NonNull EditText editText,
            @NonNull AppThemeStyler.Palette palette,
            boolean hasError
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(16));
        bg.setColor(palette.surfaceElevated);
        int strokeColor = hasError ? dangerStrokeColor(palette) : palette.stroke;
        int strokeWidth = hasError ? Math.max(2, dpFloat(1.5f)) : Math.max(1, dp(1));
        bg.setStroke(strokeWidth, strokeColor);
        editText.setBackground(bg);
    }

    @NonNull
    private TextView createInlineErrorText(@NonNull AppThemeStyler.Palette palette) {
        TextView tv = new TextView(this);
        tv.setTextColor(dangerTextColor(palette));
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(5);
        lp.setMarginStart(dp(4));
        tv.setLayoutParams(lp);
        return tv;
    }

    private void attachErrorClearWatcher(
            @NonNull EditText editText,
            @NonNull TextView fieldError,
            @NonNull TextView submitError,
            @NonNull AppThemeStyler.Palette palette
    ) {
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (fieldError.getVisibility() == View.VISIBLE) {
                    fieldError.setVisibility(View.GONE);
                    applyFormInputBackground(editText, palette, false);
                }
                if (submitError.getVisibility() == View.VISIBLE) {
                    submitError.setVisibility(View.GONE);
                }
            }
        });
    }

    private void styleQuickDayChip(
            @NonNull TextView chip,
            boolean selected,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(12));
        if (selected) {
            bg.setColor(palette.softPrimaryBg);
            bg.setStroke(Math.max(2, dpFloat(1.5f)), palette.primary);
            chip.setTextColor(softAccentTextColor(palette));
        } else {
            bg.setColor(palette.surfaceElevated);
            bg.setStroke(Math.max(1, dp(1)), palette.stroke);
            chip.setTextColor(palette.textPrimary);
        }
        chip.setBackground(bg);
    }

    private void styleCreatePlanPillButton(
            @NonNull MaterialButton button,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int textColor = softAccentTextColor(palette);
        button.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        button.setTextColor(textColor);
        button.setIconTint(ColorStateList.valueOf(textColor));
        button.setStrokeWidth(Math.max(1, dp(1)));
        button.setStrokeColor(ColorStateList.valueOf(withAlpha(palette.primary, palette.isDark ? 96 : 64)));
        button.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 42)));
    }

    private int softAccentTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#A5B4FF") : palette.primaryButtonBg;
    }

    private int dangerTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#FCA5A5") : Color.parseColor("#C62828");
    }

    private int dangerBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#331B1E") : Color.parseColor("#FFF1F0");
    }

    private int dangerStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#F87171") : Color.parseColor("#D92D20");
    }

    private void configureSoftInputResize(@NonNull BottomSheetDialog dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    @NonNull
    private String suggestDestinationFromExtras() {
        String address = trimOrEmpty(currentPlaceAddress);
        if (!address.isEmpty()) {
            String[] parts = address.split("[,，·/|]+");
            for (String raw : parts) {
                String segment = raw == null ? "" : raw.trim();
                if (segment.length() >= 2 && segment.length() <= 24) {
                    return segment;
                }
            }
            return address.length() <= 24 ? address : address.substring(0, 24).trim();
        }
        String place = trimOrEmpty(currentPlaceName);
        return place.length() <= 24 ? place : place.substring(0, 24).trim();
    }

    @NonNull
    private String suggestPlanNameFromExtras(@NonNull String suggestedDestination) {
        String place = trimOrEmpty(currentPlaceName);
        if (!place.isEmpty()) {
            String base = place.length() > 16 ? place.substring(0, 16).trim() : place;
            return base + " 巡礼计划";
        }
        if (!suggestedDestination.isEmpty()) {
            String base = suggestedDestination.length() > 16
                    ? suggestedDestination.substring(0, 16).trim()
                    : suggestedDestination;
            return base + " 巡礼计划";
        }
        return "";
    }

    @NonNull
    private String formatCreatePlanError(@NonNull Exception exception) {
        String message = exception.getMessage();
        if (isBlank(message)) {
            return "创建失败，请检查网络后重试";
        }
        String trimmed = message.trim();
        if (trimmed.contains("安全网关")) {
            return trimmed;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.contains("timeout")
                || lower.contains("unable to resolve")
                || lower.contains("failed to connect")
                || lower.contains("network")
                || trimmed.startsWith("HTTP 5")) {
            return "网络连接不稳定，请稍后重试";
        }
        if (trimmed.startsWith("HTTP ")) {
            return "创建计划失败（" + trimmed + "），请稍后重试";
        }
        return trimmed;
    }

    @NonNull
    private String readTrimmed(@NonNull EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private int parsePositiveIntOrZero(@Nullable String raw) {
        if (isBlank(raw)) {
            return 0;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private boolean handleAuthFailureIfNeeded(@NonNull Exception exception) {
        if (exception instanceof TourInfoApiClient.Unauthenticated) {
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
        boolean canAdd = currentOverview != null && authSession.ownsTravelPlan(currentOverview.getPlan())
                  && currentOverview.getPlan().getId() == selectedPlanId
                  && TourAgentApiClient.isTravelPlanWritableStatus(currentOverview.getPlan().getTravelStatus())
                  && !isBlank(currentPlaceName)
                && authSession != null && authSession.isLoggedIn();
        btnTravelPlanAddPlace.setVisibility(canAdd ? View.VISIBLE : View.GONE);
        btnTravelPlanAddPlace.setEnabled(canAdd);
        if (canAdd) {
            btnTravelPlanAddPlace.setText("加入当前识别地点：" + currentPlaceName.trim());
        }
    }

    private void stylePrimaryActionButton(@NonNull MaterialButton button, @NonNull AppThemeStyler.Palette palette) {
        AppThemeStyler.stylePrimaryFilledButton(button, palette);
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
        bg.setCornerRadius(dp(16));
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
