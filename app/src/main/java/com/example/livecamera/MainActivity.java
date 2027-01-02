package com.example.livecamera;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.transition.ChangeBounds;
import android.transition.Fade;
import android.transition.TransitionManager;
import android.transition.TransitionSet;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.widget.NestedScrollView;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.navigation.NavigationView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final String DEBUG_TAG = "TOUR_DEBUG";
    private static final String STATE_SELECTED_IMAGE_URI = "state_selected_image_uri";
    private static final String STATE_PENDING_CAMERA_URI = "state_pending_camera_uri";
    private static final String PREFS_NAME = "livecamera_settings";
    private static final String PREF_DEFAULT_MODE = "default_identify_mode";
    private static final String PREF_PREVIEW_MODE = "preview_mode";
    private static final String PREF_SAVE_ACTION = "save_action";
    private static final String PREF_COLOR_THEME = "color_theme";
    private static final String PREF_RECOGNITION_DEBUG_INFO = "recognition_debug_info";
    private static final String PREVIEW_FIT = "fit";
    private static final String PREVIEW_FILL = "fill";
    private static final String SAVE_ACTION_STAY = "stay";
    private static final String SAVE_ACTION_OPEN_DIARY = "open_diary";
    private static final String THEME_DEFAULT = "default";
    private static final String THEME_MINT = "mint";
    private static final String THEME_WARM = "warm";
    private static final String THEME_DARK = "dark";
    private static final long MANAGEMENT_COST_WAIT_TIMEOUT_MS = 2500L;
    private static final long MANAGEMENT_COST_VISIBLE_DELAY_MS = 900L;
    private static final long WORK_INFO_FALLBACK_TIMEOUT_MS = 6500L;
    private static final int MAX_WORK_INFO_SEARCH_NAMES = 4;
    private static final String PREF_WORK_INFO_CACHE_PREFIX = "work_info_cache_";
    private static final int WORK_INFO_CACHE_VERSION = 1;
    private static final int WORK_INFO_PRIORITY_EMPTY = 0;
    private static final int WORK_INFO_PRIORITY_UNAVAILABLE = 10;
    private static final int WORK_INFO_PRIORITY_BASIC = 20;
    private static final int WORK_INFO_PRIORITY_LOADING = 30;
    private static final int WORK_INFO_PRIORITY_MANAGEMENT = 45;
    private static final int WORK_INFO_PRIORITY_CACHE = 65;
    private static final int WORK_INFO_PRIORITY_BANGUMI = 90;
    private static final int DOUBAO_LITE_TIER_1_MAX_INPUT_TOKENS = 32_000;
    private static final int DOUBAO_LITE_TIER_2_MAX_INPUT_TOKENS = 128_000;
    private static final double DOUBAO_LITE_TIER_1_INPUT_PRICE_PER_MILLION = 0.6;
    private static final double DOUBAO_LITE_TIER_1_CACHED_INPUT_PRICE_PER_MILLION = 0.12;
    private static final double DOUBAO_LITE_TIER_1_OUTPUT_PRICE_PER_MILLION = 3.6;
    private static final double DOUBAO_LITE_TIER_2_INPUT_PRICE_PER_MILLION = 0.9;
    private static final double DOUBAO_LITE_TIER_2_CACHED_INPUT_PRICE_PER_MILLION = 0.18;
    private static final double DOUBAO_LITE_TIER_2_OUTPUT_PRICE_PER_MILLION = 5.4;
    private static final double DOUBAO_LITE_TIER_3_INPUT_PRICE_PER_MILLION = 1.8;
    private static final double DOUBAO_LITE_TIER_3_CACHED_INPUT_PRICE_PER_MILLION = 0.36;
    private static final double DOUBAO_LITE_TIER_3_OUTPUT_PRICE_PER_MILLION = 10.8;
    private static final String DEFAULT_RESULT_HINT = "请选择一张实景照片，然后点击“开始识别”。";
    private static final String DEFAULT_DESC_HINT = "等待识别结果";

    private ShapeableImageView ivScenePreview;
    private ShapeableImageView ivResultReference;
    private ShapeableImageView ivWorkCover;
    private TextView tvPreviewPlaceholderHint;
    private TextView tvPreviewPlaceholderSub;
    private ImageView ivPreviewIllustration;
    private MaterialCardView cardRecentRecognition;
    private ShapeableImageView ivRecentThumb;
    private TextView tvRecentSummary;
    private TextView tvRecentTime;
    private TextView tvRecentActionPill;

    private RecentRecognitionHelper.Snapshot latestRecentRecognition;
    private MaterialCardView cardRecentScreenshotBanner;
    private ShapeableImageView ivRecentScreenshotThumb;
    private TextView tvRecentScreenshotTitle;
    private TextView tvRecentScreenshotSub;
    private MaterialButton btnLoadRecentScreenshot;
    private TextView btnDismissRecentScreenshot;
    @Nullable
    private RecentScreenshotDetector.ScreenshotCandidate pendingScreenshotCandidate;
    private MaterialCardView cardShareConfirmBanner;
    private TextView tvShareBannerTitle;
    private TextView tvShareBannerSub;
    private MaterialButton btnShareBannerIdentify;
    private TextView btnShareBannerDismiss;
    private MaterialCardView cardPhotoExifBanner;
    private TextView tvPhotoExifTitle;
    private TextView tvPhotoExifSub;
    private MaterialButton btnPhotoExifOpenMap;
    private MaterialButton btnPhotoExifCheckin;
    private TextView btnPhotoExifDismiss;
    @Nullable
    private PhotoExifMetadataHelper.ExifPhotoInfo currentPhotoExifInfo;
    @Nullable
    private PhotoExifMetadataHelper.NearbyStopMatch currentPhotoExifNearbyMatch;
    private MaterialButton btnCropPreviewImage;
    private View layoutHomeQuickTools;
    private MaterialButton btnHomeGhostCamera;
    private MaterialButton btnHomeCompareStudio;
    private MaterialButton btnBatchIdentifyPick;
    @Nullable
    private ActivityResultLauncher<String> compareCustomImagePickerLauncher;
    @Nullable
    private MainCompareDialogController.CustomComparePickerSession activeComparePickerSession;
    @Nullable
    private ActivityResultLauncher<String[]> exifScanPermissionLauncher;
    @Nullable
    private ActivityResultLauncher<String> exifManualPickerLauncher;
    @Nullable
    private Runnable pendingExifScanPermissionCallback;
    @Nullable
    private java.util.function.Consumer<List<Uri>> pendingExifManualPickerCallback;
    private View btnResultGhostCamera;
    private MaterialCardView cardBatchQueueStrip;
    private TextView tvBatchQueueStatus;
    private MaterialButton btnBatchStartAll;
    private TextView btnBatchClear;
    private LinearLayout layoutBatchQueueThumbs;
    private final BatchIdentifyQueueHelper batchQueue = new BatchIdentifyQueueHelper();
    private final Map<String, ParsedResult> batchResultCache = new LinkedHashMap<>();
    private final Map<String, BatchCachedDisplay> batchDisplayCache = new LinkedHashMap<>();
    private boolean batchAutoRunning;
    @Nullable
    private String activeBatchIdentifyItemId;
    private boolean lastRecognitionEndedWithError;
    @Nullable
    private String lastRecognitionErrorMessage;
    private final Runnable batchAdvanceRunnable = this::advanceBatchQueueToNextPending;
    private LinearLayout layoutActionButtons;
    private MaterialButton btnOpenCamera;
    private MaterialButton btnOpenGallery;
    private MaterialButton btnStartMatch;
    private boolean recognitionLoading;
    private long recognitionStartedAt;
    private final android.os.Handler recognitionUiHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable recognitionWaitTick = new Runnable() {
        @Override public void run() {
            if (!recognitionLoading || isFinishing() || isDestroyed()) return;
            long seconds = Math.max(0, (android.os.SystemClock.elapsedRealtime() - recognitionStartedAt) / 1000);
            btnStartMatch.setText((seconds >= 30 ? "仍在处理中 · " : "识别中 · ") + seconds + " 秒");
            updateGlassScanStageText(seconds);
            recognitionUiHandler.postDelayed(this, 1000);
        }
    };
    private GlassScanOverlayView glassScanOverlay;
    private ViewfinderHudView viewfinderHudView;
    private View layoutIdentifyModeShell;
    private View viewModeSlider;
    private boolean modeButtonsStacked;
    private View layoutGlassScanStatus;
    private ImageView ivGlassScanSparkle;
    private TextView tvGlassScanStage;
    private TextView tvGlassScanSub;
    private ValueAnimator previewBlurAnimator;
    private ObjectAnimator sparklePulseAnimator;
    private ObjectAnimator hudPulseAnimator;
    private ObjectAnimator illustrationFloatAnimator;
    private ObjectAnimator badgeBreathAnimator;
    private float currentPreviewBlurRadius;
    private MaterialButton btnDrawerMenu;
    private MaterialButton btnDiary;
    private MaterialButton btnModeAnime;
    private MaterialButton btnModeDomestic;
    private MaterialButton btnModeAuto;
    private EditText etManualAnimeName;
    private EditText etManualLocationName;
    private MaterialButton btnSearchManualAnime;
    private MaterialButton btnSaveRecord;
    private MaterialButton btnConfirmAnimeResult;
    private MaterialButton btnNextOption;
    private MaterialButton btnNavigateSpot;
    private MaterialCardView cardResult;
    private NestedScrollView scrollContent;
    private View layoutResultMeta;
    private LinearLayout layoutOverseasContent;
    private ViewGroup layoutDomesticContent;
    private LinearLayout layoutNextStepHint;
    private LinearLayout layoutWorkInfo;
    private LinearLayout layoutBackendCost;
    private LinearLayout layoutAnimeRematch;
    private View rowAnimeRematchToggle;
    private ImageView ivAnimeRematchChevron;
    private View layoutAnimeRematchBody;
    private Chip chipQuickFillDetectedWork;
    private TextInputLayout tilManualAnimeName;
    private TextInputLayout tilManualLocationName;
    private boolean animeRematchExpanded;
    private LinearLayout layoutAnimeCandidateList;
    private LinearLayout layoutSpotCandidateList;
    private TextView tvResultSummary;
    private TextView tvAnimeTitle;
    private TextView tvLocationName;
    private TextView tvReferenceLabel;
    private View layoutCommentaryHeader;
    private TextView tvCommentaryLabel;
    private ImageView ivCommentaryChevron;
    private View viewCommentaryFadeMask;
    private boolean commentaryExpanded;
    private TextView tvDomesticAddress;
    private MaterialButton btnCopyDomesticAddress;
    private TextView tvDomesticIntro;
    private ObjectAnimator referenceCompareHintAnimator;
    private boolean pendingResultStaggerReveal;
    private TextView tvOverseasBadge;
    private TextView tvDomesticBadge;
    private TextView tvNextStepHint;
    private TextView tvWorkInfo;
    private TextView tvBackendCost;
    private Chip chipResultState;
    private Chip chipConfidence;
    private ProgressBar pbLoading;
    private TextView tvDesc;
    private View scanlineView;
    private DrawerLayout drawerLayout;
    private NavigationView navigationView;
    private SharedPreferences appSettings;
    private String previewMode = PREVIEW_FILL;
    private float loadedPreviewAspectRatio = 4f / 3f;
    private String saveAction = SAVE_ACTION_STAY;
    private String colorTheme = THEME_DEFAULT;
    private boolean showRecognitionDebugInfo;
    private boolean refreshSettingsOnResume;
    private int currentWorkInfoPriority = WORK_INFO_PRIORITY_EMPTY;

    private ActivityResultLauncher<String> galleryLauncher;
    private ActivityResultLauncher<String> multiGalleryLauncher;
    private ActivityResultLauncher<Uri> cameraLauncher;
    private ActivityResultLauncher<String> cameraPermissionLauncher;
    private ActivityResultLauncher<String> mediaLocationPermissionLauncher;
    private boolean requestedMediaLocationThisSession;
    @Nullable
    private Uri lastExternalPhotoSourceUri;
    private ActivityResultLauncher<String[]> locationPermissionLauncher;
    private ActivityResultLauncher<Intent> ghostCameraLauncher;
    @Nullable
    private java.util.function.Consumer<Uri> activeComparePhotoReloader;
    private MainCompareDialogController compareDialogController;
    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService pointMatchExecutor = Executors.newSingleThreadExecutor();
    private Future<?> pointMatchTask;
    private int pointMatchRevision;
    private DoubaoVisionClient doubaoVisionClient;
    private AnitabiApiClient anitabiApiClient;
    private SerpApiClient serpApiClient;
    private DeviceLocationProvider deviceLocationProvider;
    private LocationSearchClient locationSearchClient;
    private TourInfoApiClient tourInfoApiClient;
    private TourAuthSession tourAuthSession;
    private TrialAccessManager trialAccessManager;

    private Uri selectedImageUri;
    private Uri pendingCameraImageUri;
    private File pendingCameraFile;
    private ObjectAnimator scanlineAnimator;
    private boolean hasLoadedPreviewImage;
    private ParsedResult lastParsedResult;
    private String currentAnimeName;
    private String currentLocation;
    private String currentDesc;
    private String currentLocalUri;
    private String currentReferenceUrl;
    @Nullable private SceneReference currentSceneReference;
    private int lastAnitabiReferenceGeneration = -1;
    private int lastAnitabiReferenceSubjectId = -1;
    private String confirmedAnimeName;
    private String confirmedSpotName;
    private String confirmedLocationName;
    private String confirmedDescription;
    private String confirmedReferenceUrl;
    private String confirmedLocalImageUri;
    private boolean hasSavedCurrentRecord;
    private List<String> currentCandidateNames;
    private int currentCandidateIndex = 0;
    private String currentCandidateLocation;
    private String currentCandidateDesc;
    private List<String> currentVisualKeywords;
    private List<String> currentSpotSearchKeywords;
    private Set<Integer> currentTriedSubjectIds;
    private boolean hasSpotCandidateOptions;
    private boolean spotCandidateListExpanded;
    private boolean allowManualAnimeRematch;
    private boolean pendingAnimeResultConfirmation;
    private int currentSpotCandidateCount;
    private int activeSearchGeneration = 0;
    private TourAgentApiClient researchClient;
    private boolean candidateInteractionStarted;
    private int pendingLocationPermissionSearchGeneration = -1;
    private Integer lastManagementRecognitionId;
    private String lastManagementSupplementText;
    private DoubaoVisionClient.UsageStats lastDoubaoUsageStats;
    private String lastDoubaoModelId;
    private String lastDoubaoUsageEventId;
    private String lastVisionModelLabel;
    private boolean lastVisionFallbackUsed;
    private String lastVisionFallbackReason;
    @Nullable private String lastVisionImageFingerprint;
    @NonNull private List<TourAgentModels.VisionWorkCandidate> lastVisionWorkCandidates = Collections.emptyList();
    private final Set<String> currentUsageEventIds = new HashSet<>();
    private String lastManualCorrectedAnimeName;
    private String lastManualCorrectedLocationName;
    private String lastCorrectionSyncStatus;
    @Nullable private String currentImageFingerprint;
    private boolean trialAccessCheckInProgress;
    private boolean bypassTrialGateOnce;
    private List<TourRecognitionAssistCandidate> currentManagementAssistCandidates;
    private ParsedResult currentSpotCandidateParsedResult;
    private AnitabiApiClient.BangumiLiteResponse currentSpotCandidateBangumiLiteResponse;
    private List<AnitabiApiClient.PointDetail> currentSpotCandidatePointDetails;
    private int currentSerpApiSearchCount;
    private int currentTencentLocationCallCount;
    private int currentLocationGatewayCallCount;
    private DeviceLocationSnapshot currentDeviceLocation;
    private LocationNavigationTarget currentNavigationTarget;
    private boolean animeLocationLookupPending;
    private ResultMode currentResultMode = ResultMode.NONE;
    private IdentifyMode currentIdentifyMode = IdentifyMode.AUTO;

    private enum IdentifyMode {
        AUTO,
        DOMESTIC,
        ANIME
    }

    private enum ResultMode {
        NONE,
        OVERSEAS,
        DOMESTIC
    }

    private static final class ParsedResult {
        final List<String> animeNames;
        final List<AnimeCandidateGroups.Work> animeCandidates;
        final String animeTitle;
        final String locationName;
        final String summary;
        final boolean isDomestic;
        final List<String> visualKeywords;
        final List<String> spotSearchKeywords;
        final double confidence;
        final String reason;
        final String personalCorrectionWork;

        ParsedResult(
                List<String> animeNames,
                String animeTitle,
                String locationName,
                String summary,
                boolean isDomestic
        ) {
            this(animeNames, animeTitle, locationName, summary, isDomestic, null, null, -1, "");
        }

        ParsedResult(
                List<String> animeNames,
                String animeTitle,
                String locationName,
                String summary,
                boolean isDomestic,
                List<String> visualKeywords,
                List<String> spotSearchKeywords
        ) {
            this(animeNames, animeTitle, locationName, summary, isDomestic, visualKeywords, spotSearchKeywords, -1, "");
        }

        ParsedResult(
                List<String> animeNames,
                String animeTitle,
                String locationName,
                String summary,
                boolean isDomestic,
                List<String> visualKeywords,
                List<String> spotSearchKeywords,
                double confidence,
                String reason
        ) {
            this(animeNames, animeTitle, locationName, summary, isDomestic, visualKeywords,
                    spotSearchKeywords, confidence, reason, null);
        }

        ParsedResult(List<String> animeNames, String animeTitle, String locationName, String summary,
                     boolean isDomestic, List<String> visualKeywords, List<String> spotSearchKeywords,
                     double confidence, String reason, List<AnimeCandidateGroups.Work> animeCandidates) {
            this(animeNames, animeTitle, locationName, summary, isDomestic, visualKeywords,
                    spotSearchKeywords, confidence, reason, animeCandidates, "");
        }

        ParsedResult(List<String> animeNames, String animeTitle, String locationName, String summary,
                     boolean isDomestic, List<String> visualKeywords, List<String> spotSearchKeywords,
                     double confidence, String reason, List<AnimeCandidateGroups.Work> animeCandidates,
                     String personalCorrectionWork) {
            this.animeNames = animeNames != null ? new ArrayList<>(animeNames) : new ArrayList<>();
            this.animeCandidates = AnimeCandidateGroups.withLegacyNames(animeCandidates, this.animeNames);
            this.animeTitle = animeTitle;
            this.locationName = locationName;
            this.summary = summary;
            this.isDomestic = isDomestic;
            this.visualKeywords = visualKeywords != null ? new ArrayList<>(visualKeywords) : new ArrayList<>();
            this.spotSearchKeywords = spotSearchKeywords != null ? new ArrayList<>(spotSearchKeywords) : new ArrayList<>();
            this.confidence = confidence;
            this.reason = reason;
            this.personalCorrectionWork = personalCorrectionWork;
        }
    }

    private static final class SpotCandidate {
        final AnitabiApiClient.PointDetail pointDetail;
        final int score;
        int sceneScore = -1;
        String reason;
        String displayReason;

        SpotCandidate(AnitabiApiClient.PointDetail pointDetail, int score) {
            this.pointDetail = pointDetail;
            this.score = score;
        }
    }

    private static final int MAX_VISIBLE_SPOT_CANDIDATES = 8;

    private static final class RankedSpots {
        final List<SpotCandidate> candidates;
        final SceneReference scene;

        RankedSpots(List<SpotCandidate> candidates, @Nullable SceneReference scene) {
            this.candidates = candidates;
            this.scene = scene;
        }
    }

    private static final class DoubaoOfficialCost {
        final double totalCostCny;
        final String tierLabel;

        DoubaoOfficialCost(double totalCostCny, String tierLabel) {
            this.totalCostCny = totalCostCny;
            this.tierLabel = tierLabel;
        }
    }

    private static final class DeviceLocationSnapshot {
        final Double latitude;
        final Double longitude;
        final String address;

        DeviceLocationSnapshot(@Nullable Double latitude, @Nullable Double longitude, @Nullable String address) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.address = address;
        }

        boolean hasCoordinates() {
            return latitude != null && longitude != null;
        }
    }

    private static final class LocationNavigationTarget {
        final String displayName;
        final String address;
        final Double latitude;
        final Double longitude;

        LocationNavigationTarget(
                @Nullable String displayName,
                @Nullable String address,
                @Nullable Double latitude,
                @Nullable Double longitude
        ) {
            this.displayName = displayName;
            this.address = address;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        boolean hasCoordinates() {
            return latitude != null && longitude != null;
        }
    }

    private static final class BatchCachedDisplay {
        @NonNull final ResultMode resultMode;
        @NonNull final String chipState;
        @NonNull final String chipConfidence;
        @NonNull final String title;
        @NonNull final String location;
        @NonNull final String summary;
        @NonNull final String domesticAddress;
        @NonNull final String domesticIntro;
        @Nullable final String referenceUrl;
        @Nullable final ParsedResult parsedResult;
        final boolean allowCorrection;
        final boolean showCandidates;
        @Nullable final String fingerprint;

        BatchCachedDisplay(
                @NonNull ResultMode resultMode,
                @NonNull String chipState,
                @NonNull String chipConfidence,
                @NonNull String title,
                @NonNull String location,
                @NonNull String summary,
                @NonNull String domesticAddress,
                @NonNull String domesticIntro,
                @Nullable String referenceUrl,
                @Nullable ParsedResult parsedResult,
                boolean allowCorrection, boolean showCandidates, @Nullable String fingerprint
        ) {
            this.allowCorrection = allowCorrection;
            this.showCandidates = showCandidates;
            this.fingerprint = fingerprint;
            this.resultMode = resultMode;
            this.chipState = chipState;
            this.chipConfidence = chipConfidence;
            this.title = title;
            this.location = location;
            this.summary = summary;
            this.domesticAddress = domesticAddress;
            this.domesticIntro = domesticIntro;
            this.referenceUrl = referenceUrl;
            this.parsedResult = parsedResult;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        // These screens use a light journey background in both system themes.
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                .setAppearanceLightStatusBars(true);
        setContentView(R.layout.activity_main);
        applyWindowInsets();
        bindViews();
        registerBackHandling();
        loadAppSettings();
        initActivityResultLaunchers();
        compareDialogController = createCompareDialogController();
        doubaoVisionClient = new DoubaoVisionClient(this);
        anitabiApiClient = new AnitabiApiClient(this);
        BangumiCatalogWorker.schedule(this);
        serpApiClient = new SerpApiClient(this);
        deviceLocationProvider = new NativeLocationHelper(this);
        locationSearchClient = new LocationSearchClient(this);
        tourInfoApiClient = TourManagementBackendConfig.newClient(this);
        tourAuthSession = new TourAuthSession(this);
        trialAccessManager = new TrialAccessManager(this);
        initViewState();
        initListeners();
        restoreState(savedInstanceState);
        handleAgentTakeoverIntent(getIntent());
        handleIncomingSystemIntent(getIntent());
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleAgentTakeoverIntent(intent);
        handleIncomingSystemIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean settingsChangedByAgent = AppAgentBridge.consumeSettingsDirty();
        if (appSettings != null && (refreshSettingsOnResume || settingsChangedByAgent)) {
            refreshSettingsOnResume = false;
            loadAppSettings();
            applyAppSettingsToUi();
        }
        syncAgentHomeRuntimeState();
        refreshRecentRecognitionStrip();
        checkRecentScreenshotOnResume();
    }

    private void handleAgentTakeoverIntent(@Nullable Intent intent) {
        if (intent == null) return;
        String action = intent.getStringExtra(AppAgentBridge.EXTRA_AGENT_ACTION);
        if (isBlank(action)) return;
        intent.removeExtra(AppAgentBridge.EXTRA_AGENT_ACTION);
        if (AppAgentBridge.ACTION_OPEN_CAMERA.equals(action)) {
            recognitionUiHandler.postDelayed(this::openCamera, 180L);
        } else if (AppAgentBridge.ACTION_OPEN_GALLERY.equals(action)) {
            recognitionUiHandler.postDelayed(() -> galleryLauncher.launch("image/*"), 180L);
        } else if (AppAgentBridge.ACTION_SWITCH_MODE.equals(action)) {
            String modeRaw = intent.getStringExtra(AppAgentBridge.EXTRA_AGENT_IDENTIFY_MODE);
            intent.removeExtra(AppAgentBridge.EXTRA_AGENT_IDENTIFY_MODE);
            IdentifyMode targetMode = readIdentifyModeSetting(modeRaw);
            setIdentifyMode(targetMode);
            showToast("巡礼助手已切换至「" + getIdentifyModeLabel(targetMode) + "」");
        } else if (AppAgentBridge.ACTION_START_MATCH.equals(action)) {
            recognitionUiHandler.postDelayed(this::startIdentifyFlow, 180L);
        }
    }

    private void syncAgentHomeRuntimeState() {
        String animeName = chooseFirstNonBlank(confirmedAnimeName, currentAnimeName);
        String placeName = chooseFirstNonBlank(
                currentNavigationTarget != null ? currentNavigationTarget.displayName : null,
                confirmedSpotName,
                confirmedLocationName,
                lastParsedResult != null ? lastParsedResult.locationName : null,
                currentLocation
        );
        String address = chooseFirstNonBlank(
                currentNavigationTarget != null ? currentNavigationTarget.address : null,
                currentLocation
        );
        Double lat = null;
        Double lng = null;
        if (currentNavigationTarget != null && currentNavigationTarget.hasCoordinates()) {
            lat = currentNavigationTarget.latitude;
            lng = currentNavigationTarget.longitude;
        } else if (currentDeviceLocation != null && currentDeviceLocation.hasCoordinates()) {
            lat = currentDeviceLocation.latitude;
            lng = currentDeviceLocation.longitude;
        }
        int subjectId = lastAnitabiReferenceSubjectId > 0 ? lastAnitabiReferenceSubjectId : 0;
        AppAgentBridge.updateHomeRuntimeState(new AppAgentBridge.RuntimeHomeState(
                animeName,
                subjectId,
                placeName,
                address,
                lat,
                lng,
                selectedImageUri != null
        ));
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (selectedImageUri != null) {
            outState.putString(STATE_SELECTED_IMAGE_URI, selectedImageUri.toString());
        }
        if (pendingCameraImageUri != null) {
            outState.putString(STATE_PENDING_CAMERA_URI, pendingCameraImageUri.toString());
        }
    }

    private void registerBackHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START);
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
                setEnabled(true);
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (researchClient != null) researchClient.cancelAll();
        AppFeedbackBarHelper.dismissActive(this, false);
        super.onDestroy();
        recognitionLoading = false;
        batchAutoRunning = false;
        recognitionUiHandler.removeCallbacks(recognitionWaitTick);
        recognitionUiHandler.removeCallbacks(batchAdvanceRunnable);
        stopScanlineIndicator();
        stopIdleViewfinderAnimations();
        stopReferenceCompareHintPulse();
        backgroundExecutor.shutdownNow();
        cancelPointMatch();
        pointMatchExecutor.shutdownNow();
        if (doubaoVisionClient != null) {
            doubaoVisionClient.cancelAll();
        }
        if (tourInfoApiClient != null) {
            tourInfoApiClient.cancelAll();
        }
        if (deviceLocationProvider != null) {
            deviceLocationProvider.stop();
        }
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private void bindViews() {
        drawerLayout = findOptionalViewByName("drawerLayout");
        navigationView = findOptionalViewByName("navigationView");
        scrollContent = findOptionalViewByName("scrollContent");
        ivScenePreview = findViewById(R.id.iv_preview);
        findViewById(R.id.layoutPreviewContent).addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    if (hasLoadedPreviewImage && right - left != oldRight - oldLeft) {
                        updatePreviewHeight();
                    }
                });
        ivResultReference = findViewById(R.id.iv_result_reference);
        ivWorkCover = findOptionalViewByName("iv_work_cover");
        tvPreviewPlaceholderHint = findViewById(R.id.tvPreviewPlaceholderHint);
        tvPreviewPlaceholderSub = findOptionalViewByName("tvPreviewPlaceholderSub");
        ivPreviewIllustration = findViewById(R.id.ivPreviewIllustration);
        cardRecentRecognition = findOptionalViewByName("cardRecentRecognition");
        ivRecentThumb = findOptionalViewByName("ivRecentThumb");
        tvRecentSummary = findOptionalViewByName("tvRecentSummary");
        tvRecentTime = findOptionalViewByName("tvRecentTime");
        tvRecentActionPill = findOptionalViewByName("tvRecentActionPill");
        if (ivRecentThumb != null) {
            ivRecentThumb.setShapeAppearanceModel(
                    ivRecentThumb.getShapeAppearanceModel().toBuilder()
                            .setAllCornerSizes(dp(12))
                            .build()
            );
        }
        if (cardRecentRecognition != null) {
            UiMotionHelper.attachSpringPress(cardRecentRecognition);
            cardRecentRecognition.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                restoreRecentRecognitionSnapshot();
            });
        }
        cardRecentScreenshotBanner = findOptionalViewByName("cardRecentScreenshotBanner");
        ivRecentScreenshotThumb = findOptionalViewByName("ivRecentScreenshotThumb");
        tvRecentScreenshotTitle = findOptionalViewByName("tvRecentScreenshotTitle");
        tvRecentScreenshotSub = findOptionalViewByName("tvRecentScreenshotSub");
        btnLoadRecentScreenshot = findOptionalViewByName("btnLoadRecentScreenshot");
        btnDismissRecentScreenshot = findOptionalViewByName("btnDismissRecentScreenshot");
        if (ivRecentScreenshotThumb != null) {
            ivRecentScreenshotThumb.setShapeAppearanceModel(
                    ivRecentScreenshotThumb.getShapeAppearanceModel().toBuilder()
                            .setAllCornerSizes(dp(12))
                            .build()
            );
        }
        if (btnLoadRecentScreenshot != null) {
            UiMotionHelper.attachSpringPress(btnLoadRecentScreenshot);
            btnLoadRecentScreenshot.setOnClickListener(view -> {
                UiMotionHelper.confirm(view);
                loadPendingRecentScreenshot();
            });
        }
        if (btnDismissRecentScreenshot != null) {
            btnDismissRecentScreenshot.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                if (pendingScreenshotCandidate != null) {
                    RecentScreenshotDetector.markMediaIdHandled(this, pendingScreenshotCandidate.mediaId);
                }
                hideRecentScreenshotBanner();
            });
        }
        cardShareConfirmBanner = findOptionalViewByName("cardShareConfirmBanner");
        tvShareBannerTitle = findOptionalViewByName("tvShareBannerTitle");
        tvShareBannerSub = findOptionalViewByName("tvShareBannerSub");
        btnShareBannerIdentify = findOptionalViewByName("btnShareBannerIdentify");
        btnShareBannerDismiss = findOptionalViewByName("btnShareBannerDismiss");
        if (btnShareBannerIdentify != null) {
            UiMotionHelper.attachSpringPress(btnShareBannerIdentify);
            btnShareBannerIdentify.setOnClickListener(view -> {
                UiMotionHelper.confirm(view);
                hideShareConfirmBanner();
                startIdentifyFlow();
            });
        }
        if (btnShareBannerDismiss != null) {
            btnShareBannerDismiss.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                hideShareConfirmBanner();
            });
        }
        cardPhotoExifBanner = findOptionalViewByName("cardPhotoExifBanner");
        tvPhotoExifTitle = findOptionalViewByName("tvPhotoExifTitle");
        tvPhotoExifSub = findOptionalViewByName("tvPhotoExifSub");
        btnPhotoExifOpenMap = findOptionalViewByName("btnPhotoExifOpenMap");
        btnPhotoExifCheckin = findOptionalViewByName("btnPhotoExifCheckin");
        btnPhotoExifDismiss = findOptionalViewByName("btnPhotoExifDismiss");
        if (btnPhotoExifOpenMap != null) {
            UiMotionHelper.attachSpringPress(btnPhotoExifOpenMap);
            btnPhotoExifOpenMap.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openPhotoExifLocationOnMap();
            });
        }
        if (btnPhotoExifCheckin != null) {
            UiMotionHelper.attachSpringPress(btnPhotoExifCheckin);
            btnPhotoExifCheckin.setOnClickListener(view -> {
                UiMotionHelper.confirm(view);
                checkinMatchedPhotoExifStop();
            });
        }
        if (btnPhotoExifDismiss != null) {
            btnPhotoExifDismiss.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                hidePhotoExifBanner();
            });
        }
        btnCropPreviewImage = findOptionalViewByName("btnCropPreviewImage");
        if (btnCropPreviewImage != null) {
            UiMotionHelper.attachSpringPress(btnCropPreviewImage);
            btnCropPreviewImage.setOnClickListener(view -> {
                if (selectedImageUri == null || recognitionLoading) {
                    return;
                }
                UiMotionHelper.tick(view);
                openImageCropSheet();
            });
        }
        layoutHomeQuickTools = findOptionalViewByName("layoutHomeQuickTools");
        btnHomeGhostCamera = findOptionalViewByName("btnHomeGhostCamera");
        if (btnHomeGhostCamera != null) {
            UiMotionHelper.attachSpringPress(btnHomeGhostCamera);
            btnHomeGhostCamera.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openGhostCameraFromHome(false);
            });
        }
        btnHomeCompareStudio = findOptionalViewByName("btnHomeCompareStudio");
        if (btnHomeCompareStudio != null) {
            UiMotionHelper.attachSpringPress(btnHomeCompareStudio);
            btnHomeCompareStudio.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openCompareStudioFromHome(view);
            });
        }
        btnResultGhostCamera = findOptionalViewByName("btnResultGhostCamera");
        if (btnResultGhostCamera != null) {
            UiMotionHelper.attachSpringPress(btnResultGhostCamera);
            btnResultGhostCamera.setOnClickListener(view -> {
                UiMotionHelper.confirm(view);
                openGhostCameraFromHome(true);
            });
        }
        btnBatchIdentifyPick = findOptionalViewByName("btnBatchIdentifyPick");
        if (btnBatchIdentifyPick != null) {
            UiMotionHelper.attachSpringPress(btnBatchIdentifyPick);
            btnBatchIdentifyPick.setOnClickListener(view -> {
                if (recognitionLoading) {
                    return;
                }
                UiMotionHelper.tick(view);
                launchMultiGalleryPicker();
            });
        }
        cardBatchQueueStrip = findOptionalViewByName("cardBatchQueueStrip");
        tvBatchQueueStatus = findOptionalViewByName("tvBatchQueueStatus");
        btnBatchStartAll = findOptionalViewByName("btnBatchStartAll");
        btnBatchClear = findOptionalViewByName("btnBatchClear");
        layoutBatchQueueThumbs = findOptionalViewByName("layoutBatchQueueThumbs");
        if (btnBatchStartAll != null) {
            UiMotionHelper.attachSpringPress(btnBatchStartAll);
            btnBatchStartAll.setOnClickListener(view -> {
                UiMotionHelper.confirm(view);
                if (batchAutoRunning) {
                    stopBatchAutoRun(true);
                } else {
                    startBatchAutoRun();
                }
            });
        }
        if (btnBatchClear != null) {
            btnBatchClear.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                List<BatchIdentifyQueueHelper.QueueItem> itemsSnapshot = batchQueue.getItems();
                int activeIdxSnapshot = batchQueue.getActiveIndex();
                Map<String, ParsedResult> resultSnapshot = new HashMap<>(batchResultCache);
                Map<String, BatchCachedDisplay> displaySnapshot = new HashMap<>(batchDisplayCache);
                int clearedCount = batchQueue.size();
                clearBatchQueue(false);
                if (clearedCount > 0) {
                    AppFeedbackBarHelper.showUndo(
                            this,
                            "已清空 " + clearedCount + " 张待识队列",
                            "撤销",
                            AppFeedbackBarHelper.DEFAULT_UNDO_DURATION_MS,
                            () -> {
                                batchQueue.restoreSnapshot(itemsSnapshot, activeIdxSnapshot);
                                batchResultCache.putAll(resultSnapshot);
                                batchDisplayCache.putAll(displaySnapshot);
                                selectBatchQueueItem(Math.max(0, activeIdxSnapshot), true);
                                renderBatchQueueStrip();
                            },
                            null
                    );
                }
            });
        }
        layoutActionButtons = findViewById(R.id.layoutActionButtons);
        btnOpenCamera = findViewById(R.id.btn_camera);
        btnOpenGallery = findViewById(R.id.btn_gallery);
        btnStartMatch = findViewById(R.id.btn_identify);
        btnDrawerMenu = findOptionalViewByName("btnDrawerMenu");
        btnDiary = findOptionalViewByName("btn_diary");
        View btnAgentView = findOptionalViewByName("btn_agent");
        if (btnAgentView != null) {
            UiMotionHelper.attachSpringPress(btnAgentView);
            btnAgentView.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openAgentAssistant(false, "", "");
            });
        }
        View btnAskNearby = findOptionalViewByName("btnResultAskNearby");
        if (btnAskNearby != null) {
            UiMotionHelper.attachSpringPress(btnAskNearby);
            btnAskNearby.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openAgentAssistant(true, "帮我查一下当前位置附近同作品还可以顺便打卡的机位", "nearby_spots");
            });
        }
        View btnPlanRoute = findOptionalViewByName("btnResultPlanRoute");
        if (btnPlanRoute != null) {
            UiMotionHelper.attachSpringPress(btnPlanRoute);
            btnPlanRoute.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openAgentAssistant(true, "把当前机位和附近顺路点位排成一份半日巡礼路线提案", "plan_route");
            });
        }
        btnModeAnime = findViewById(R.id.btnModeAnime);
        btnModeDomestic = findViewById(R.id.btnModeDomestic);
        btnModeAuto = findViewById(R.id.btnModeAuto);
        etManualAnimeName = findViewById(R.id.etManualAnimeName);
        etManualLocationName = findOptionalViewByName("etManualLocationName");
        btnSearchManualAnime = findViewById(R.id.btnSearchManualAnime);
        btnSaveRecord = findOptionalViewByName("btnSaveRecord");
        btnConfirmAnimeResult = findOptionalViewByName("btnConfirmAnimeResult");
        btnNextOption = findOptionalViewByName("btnNextOption");
        btnNavigateSpot = findOptionalViewByName("btnNavigateSpot");
        cardResult = findViewById(R.id.cardResult);
        layoutResultMeta = findOptionalViewByName("layoutResultMeta");
        layoutOverseasContent = findOptionalViewByName("layoutOverseasContent");
        layoutDomesticContent = findOptionalViewByName("layoutDomesticContent");
        layoutNextStepHint = findOptionalViewByName("layoutNextStepHint");
        layoutWorkInfo = findOptionalViewByName("layoutWorkInfo");
        layoutBackendCost = findOptionalViewByName("layoutBackendCost");
        layoutAnimeRematch = findViewById(R.id.layoutAnimeRematch);
        rowAnimeRematchToggle = findOptionalViewByName("rowAnimeRematchToggle");
        ivAnimeRematchChevron = findOptionalViewByName("ivAnimeRematchChevron");
        layoutAnimeRematchBody = findOptionalViewByName("layoutAnimeRematchBody");
        chipQuickFillDetectedWork = findOptionalViewByName("chipQuickFillDetectedWork");
        tilManualAnimeName = findOptionalViewByName("tilManualAnimeName");
        tilManualLocationName = findOptionalViewByName("tilManualLocationName");
        layoutAnimeCandidateList = findViewById(R.id.layoutAnimeCandidateList);
        layoutSpotCandidateList = findViewById(R.id.layoutSpotCandidateList);
        tvResultSummary = findViewById(R.id.tv_result);
        tvAnimeTitle = findViewById(R.id.tvAnimeTitle);
        tvLocationName = findViewById(R.id.tvLocationName);
        tvReferenceLabel = findViewById(R.id.tvReferenceLabel);
        layoutCommentaryHeader = findOptionalViewByName("layoutCommentaryHeader");
        tvCommentaryLabel = findOptionalViewByName("tvCommentaryLabel");
        ivCommentaryChevron = findOptionalViewByName("ivCommentaryChevron");
        viewCommentaryFadeMask = findOptionalViewByName("viewCommentaryFadeMask");
        if (tvCommentaryLabel != null) {
            tvCommentaryLabel.setOnClickListener(view -> toggleCommentaryExpanded());
        }
        if (ivCommentaryChevron != null) {
            ivCommentaryChevron.setOnClickListener(view -> {
                if (tvCommentaryLabel != null) {
                    tvCommentaryLabel.performClick();
                } else {
                    toggleCommentaryExpanded();
                }
            });
        }
        tvDomesticAddress = findOptionalViewByName("tvDomesticAddress");
        btnCopyDomesticAddress = findOptionalViewByName("btnCopyDomesticAddress");
        tvDomesticIntro = findOptionalViewByName("tvDomesticIntro");
        tvOverseasBadge = findOptionalViewByName("tvOverseasBadge");
        tvDomesticBadge = findOptionalViewByName("tvDomesticBadge");
        tvNextStepHint = findOptionalViewByName("tvNextStepHint");
        tvWorkInfo = findOptionalViewByName("tvWorkInfo");
        tvBackendCost = findOptionalViewByName("tvBackendCost");
        chipResultState = findViewById(R.id.chipResultState);
        chipConfidence = findViewById(R.id.chipConfidence);
        pbLoading = findOptionalViewByName("pb_loading");
        tvDesc = findOptionalViewByName("tv_desc");
        scanlineView = findOptionalViewByName("v_scanline");
        glassScanOverlay = findOptionalViewByName("viewGlassScanOverlay");
        View hudView = findOptionalViewByName("ivViewfinderHud");
        viewfinderHudView = hudView instanceof ViewfinderHudView ? (ViewfinderHudView) hudView : null;
        layoutIdentifyModeShell = findOptionalViewByName("layoutIdentifyModeShell");
        viewModeSlider = findOptionalViewByName("viewModeSlider");
        layoutGlassScanStatus = findOptionalViewByName("layoutGlassScanStatus");
        ivGlassScanSparkle = findOptionalViewByName("ivGlassScanSparkle");
        tvGlassScanStage = findOptionalViewByName("tvGlassScanStage");
        tvGlassScanSub = findOptionalViewByName("tvGlassScanSub");
        configureHomeModeLayout();
    }

    private void initViewState() {
        clearResultDisplay();
        updateLoadingState(false);
        updatePreviewUi(false);
        lastParsedResult = null;
        clearCurrentResultSnapshot();
        clearCurrentCandidateState();
        btnStartMatch.setEnabled(selectedImageUri != null);
        if (pbLoading != null) {
            pbLoading.setVisibility(View.GONE);
        }
        if (scanlineView != null) {
            scanlineView.setVisibility(View.GONE);
        }
        tvResultSummary.setText(DEFAULT_RESULT_HINT);
        updateIdentifyModeButtons();
        applyAppSettingsToUi();
        if (tvDesc != null) {
            tvDesc.setText(DEFAULT_DESC_HINT);
        }
        refreshRecentRecognitionStrip();
        updateCropPreviewButtonVisibility();
        updateBatchEntryButtonVisibility();
    }

    private void restoreState(Bundle savedInstanceState) {
        if (savedInstanceState == null) {
            return;
        }
        String selectedUri = savedInstanceState.getString(STATE_SELECTED_IMAGE_URI);
        if (selectedUri != null && !selectedUri.isEmpty()) {
            selectedImageUri = Uri.parse(selectedUri);
            MainMediaBitmapHelper.logUriInfo("Restoring selected image", selectedImageUri);
            renderSelectedImage(selectedImageUri);
        }
        String pendingUri = savedInstanceState.getString(STATE_PENDING_CAMERA_URI);
        if (pendingUri != null && !pendingUri.isEmpty()) {
            pendingCameraImageUri = Uri.parse(pendingUri);
            pendingCameraFile = MainMediaBitmapHelper.resolveCapturedImageFile(
                    this,
                    MainMediaBitmapHelper.extractFileNameFromUri(pendingCameraImageUri)
            );
        }
    }

    private void initListeners() {
        btnOpenGallery.setOnClickListener(view -> galleryLauncher.launch("image/*"));
        btnOpenGallery.setOnLongClickListener(view -> {
            UiMotionHelper.tick(view);
            launchMultiGalleryPicker();
            return true;
        });
        btnOpenCamera.setOnClickListener(view -> openCamera());
        btnStartMatch.setOnClickListener(view -> startIdentifyFlow());
        if (btnDrawerMenu != null) {
            btnDrawerMenu.setOnClickListener(view -> openDrawerMenu());
        }
        if (navigationView != null) {
            navigationView.setNavigationItemSelectedListener(item -> {
                int itemId = item.getItemId();
                if (itemId == R.id.nav_mode_auto) {
                    setIdentifyMode(IdentifyMode.AUTO);
                } else if (itemId == R.id.nav_mode_anime) {
                    setIdentifyMode(IdentifyMode.ANIME);
                } else if (itemId == R.id.nav_mode_domestic) {
                    setIdentifyMode(IdentifyMode.DOMESTIC);
                } else if (itemId == R.id.nav_agent) {
                    openAgentAssistant(false, "", "");
                } else if (itemId == R.id.nav_my_pa) {
                    AgentAssistantActivity.launchMyPa(this);
                    UiMotionHelper.applyForwardTransition(this);
                } else if (itemId == R.id.nav_diary) {
                    openPilgrimDiary();
                } else if (itemId == R.id.nav_ghost_camera) {
                    openGhostCameraFromHome(false);
                } else if (itemId == R.id.nav_compare_studio) {
                    openCompareStudioFromHome(null);
                } else if (itemId == R.id.nav_exif_scanner) {
                    openAlbumExifScannerSheet();
                } else if (itemId == R.id.nav_pick_image) {
                    galleryLauncher.launch("image/*");
                } else if (itemId == R.id.nav_settings) {
                    openSettingsPage();
                } else if (itemId == R.id.nav_account) {
                    openAccountPage();
                } else if (itemId == R.id.nav_travel_plans) {
                    openTravelPlanPage();
                } else if (itemId == R.id.nav_about) {
                    showToast("默认智能识别；可从侧边栏切换动漫巡礼或国内旅行。");
                }
                closeDrawerMenu();
                return true;
            });
        }
        btnModeAnime.setOnClickListener(view -> {
            UiMotionHelper.tick(view);
            setIdentifyMode(IdentifyMode.ANIME);
        });
        btnModeDomestic.setOnClickListener(view -> {
            UiMotionHelper.tick(view);
            setIdentifyMode(IdentifyMode.DOMESTIC);
        });
        btnModeAuto.setOnClickListener(view -> {
            UiMotionHelper.tick(view);
            setIdentifyMode(IdentifyMode.AUTO);
        });
        btnSearchManualAnime.setOnClickListener(view -> startManualAnimeRematch());
        if (rowAnimeRematchToggle != null) {
            rowAnimeRematchToggle.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                setAnimeRematchExpanded(!animeRematchExpanded, true);
            });
        }
        if (chipQuickFillDetectedWork != null) {
            chipQuickFillDetectedWork.setOnClickListener(view -> {
                String detectedWorkName = resolveQuickFillDetectedWorkName();
                if (isBlank(detectedWorkName) || etManualAnimeName == null) {
                    showToast("当前暂无可填入的初判作品名");
                    return;
                }
                UiMotionHelper.tick(view);
                etManualAnimeName.setText(detectedWorkName);
                etManualAnimeName.setSelection(detectedWorkName.length());
            });
        }
        if (btnCopyDomesticAddress != null) {
            btnCopyDomesticAddress.setOnClickListener(this::copyDomesticAddressToClipboard);
        }
        for (View springTarget : new View[] {
                btnOpenCamera, btnOpenGallery, btnStartMatch, btnDrawerMenu, btnDiary,
                btnModeAuto, btnModeAnime, btnModeDomestic, btnSaveRecord,
                btnConfirmAnimeResult, btnNextOption, btnNavigateSpot, btnSearchManualAnime,
                btnCopyDomesticAddress, chipQuickFillDetectedWork
        }) {
            UiMotionHelper.attachSpringPress(springTarget);
        }
        View refFrame = findViewById(R.id.cardReferenceFrame);
        if (refFrame != null) {
            refFrame.setOnClickListener(view -> openFullscreenSceneCompare());
        }
        if (ivResultReference != null) {
            ivResultReference.setOnClickListener(view -> openFullscreenSceneCompare());
        }
        View compareRow = findOptionalViewByName("layoutUserShotCompare");
        if (compareRow != null) {
            compareRow.setOnClickListener(view -> openFullscreenSceneCompare());
        }
        if (btnDiary != null) {
            btnDiary.setOnClickListener(view -> openPilgrimDiary());
        }
        if (btnSaveRecord != null) {
            btnSaveRecord.setOnClickListener(view -> saveCurrentRecord());
        }
        if (btnConfirmAnimeResult != null) {
            btnConfirmAnimeResult.setOnClickListener(view -> confirmCurrentAnimeResult());
        }
        if (btnNavigateSpot != null) {
            btnNavigateSpot.setOnClickListener(view -> navigateCurrentSpot());
        }
        if (btnNextOption != null) {
            btnNextOption.setOnClickListener(v -> {
                if (hasSpotCandidateOptions) {
                    setSpotCandidateListExpanded(!spotCandidateListExpanded);
                    allowManualAnimeRematch = false;
                    updateManualAnimeRematchVisibility();
                    if (spotCandidateListExpanded) {
                        scrollToView(layoutSpotCandidateList);
                    } else {
                        scrollToView(cardResult);
                    }
                    return;
                }
                if (currentCandidateNames != null && currentCandidateIndex + 1 < currentCandidateNames.size()) {
                    currentCandidateIndex++;
                    showProcessingPlaceholder();
                    updateLoadingState(true);
                    int searchGeneration = beginNewSearchGeneration();
                    trySearchNextCandidate(searchGeneration);
                } else {
                    Toast.makeText(
                            this,
                            "大模型没有更多备选结果了，请尝试换一张角度更清晰的照片",
                            Toast.LENGTH_SHORT
                    ).show();
                }
            });
        }
        ivScenePreview.setOnClickListener(view -> {
            if (!hasLoadedPreviewImage) {
                return;
            }
            resetUI();
            showToast("请重新选择图片");
        });
    }

    private void initActivityResultLaunchers() {
        galleryLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                this::handleGalleryResult
        );

        multiGalleryLauncher = registerForActivityResult(
                new ActivityResultContracts.GetMultipleContents(),
                this::handleMultiGalleryResult
        );

        cameraLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(),
                this::handleCameraResult
        );

        cameraPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                this::handleCameraPermissionResult
        );

        mediaLocationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (Boolean.TRUE.equals(granted) && selectedImageUri != null) {
                        inspectPhotoExifAsync(selectedImageUri, lastExternalPhotoSourceUri);
                    }
                }
        );

        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                this::handleLocationPermissionResult
        );

        ghostCameraLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                this::handleGhostCameraResult
        );

        compareCustomImagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri == null || activeComparePickerSession == null) {
                        return;
                    }
                    if (activeComparePickerSession.pickingRef) {
                        activeComparePickerSession.refUri = uri;
                    } else {
                        activeComparePickerSession.realUri = uri;
                    }
                    activeComparePickerSession.syncUi(this);
                }
        );

        exifScanPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    Runnable pending = pendingExifScanPermissionCallback;
                    pendingExifScanPermissionCallback = null;
                    if (pending != null) {
                        pending.run();
                    }
                }
        );

        exifManualPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetMultipleContents(),
                uris -> {
                    java.util.function.Consumer<List<Uri>> pending = pendingExifManualPickerCallback;
                    pendingExifManualPickerCallback = null;
                    if (pending != null && uris != null && !uris.isEmpty()) {
                        pending.accept(uris);
                    }
                }
        );
    }

    private void setIdentifyMode(IdentifyMode identifyMode) {
        IdentifyMode nextIdentifyMode = identifyMode != null ? identifyMode : IdentifyMode.AUTO;
        boolean changed = currentIdentifyMode != nextIdentifyMode;
        if (changed) {
            resetResultsForModeSwitch();
        }
        currentIdentifyMode = nextIdentifyMode;
        updateIdentifyModeButtons(changed);
        switchResultMode(currentResultMode);
        if (changed) {
            UiMotionHelper.softFadeSlideIn(findViewById(R.id.tvHomeTitle), dp(6));
            UiMotionHelper.softFadeSlideIn(findOptionalViewByName("tvHomeSubtitle"), dp(6));
            if (!hasLoadedPreviewImage) {
                UiMotionHelper.softFadeSlideIn(ivPreviewIllustration, dp(8));
            }
        }
        Log.d(DEBUG_TAG, "currentIdentifyMode=" + currentIdentifyMode);
    }

    private void updateIdentifyModeButtons() {
        updateIdentifyModeButtons(false);
    }

    private void updateIdentifyModeButtons(boolean animateSlider) {
        applyIdentifyModeButtonState(btnModeAnime, currentIdentifyMode == IdentifyMode.ANIME);
        applyIdentifyModeButtonState(btnModeDomestic, currentIdentifyMode == IdentifyMode.DOMESTIC);
        applyIdentifyModeButtonState(btnModeAuto, currentIdentifyMode == IdentifyMode.AUTO);
        updateModeSlider(animateSlider);
        updateNavigationModeState();
        updateHomePresentation();
    }

    private void configureHomeModeLayout() {
        ViewCompat.setAccessibilityHeading(findViewById(R.id.tvPageIntro), true);
        ViewCompat.setAccessibilityHeading(findViewById(R.id.tvHomeTitle), true);
        LinearLayout modes = findViewById(R.id.layoutIdentifyMode);
        boolean stacked = getResources().getConfiguration().fontScale >= 1.3f
                || getResources().getConfiguration().screenWidthDp < 360;
        modeButtonsStacked = stacked;
        modes.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        MaterialButton[] buttons = {btnModeAuto, btnModeAnime, btnModeDomestic};
        for (int i = 0; i < buttons.length; i++) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    stacked ? ViewGroup.LayoutParams.MATCH_PARENT : 0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, stacked ? 0 : 1);
            params.setMargins(0, stacked && i > 0 ? dp(4) : 0,
                    !stacked && i < buttons.length - 1 ? dp(4) : 0, 0);
            buttons[i].setLayoutParams(params);
        }
        if (viewModeSlider != null) {
            viewModeSlider.setVisibility(stacked ? View.GONE : View.VISIBLE);
            modes.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (!modeButtonsStacked && (r - l != or - ol || b - t != ob - ot)) {
                    updateModeSlider(false);
                }
            });
        }
    }

    // Presentation only: preserve the existing recognition mode and result state.
    private void updateHomePresentation() {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        int title = R.string.home_title_auto;
        int hint = R.string.home_preview_auto;
        int illustration = R.drawable.illustration_journey_auto;
        int background = palette.isDark ? R.drawable.bg_journey_dark : R.drawable.bg_journey_page;
        String subtitle = "拍下眼前街景与地标，自动识别作品与现实取景地";
        String previewSub = "轻触下方拍照或相册，自动匹配作品与现实取景地";
        if (currentIdentifyMode == IdentifyMode.ANIME) {
            title = R.string.home_title_anime;
            hint = R.string.home_preview_anime;
            illustration = R.drawable.illustration_journey_anime;
            background = palette.isDark ? R.drawable.bg_journey_dark : R.drawable.bg_journey_anime;
            subtitle = "锁定番剧取景地 · 匹配作品线索与原片同框比对";
            previewSub = "上传圣地实景照片，检索作品线索与原片分镜对照";
        } else if (currentIdentifyMode == IdentifyMode.DOMESTIC) {
            title = R.string.home_title_domestic;
            hint = R.string.home_preview_domestic;
            illustration = R.drawable.illustration_journey_domestic;
            background = palette.isDark ? R.drawable.bg_journey_dark : R.drawable.bg_journey_domestic;
            subtitle = "发现城市地标与人文风景 · 一键开启科普导览与寻路";
            previewSub = "拍下眼前地标与风景，解锁导览介绍与路线寻路";
        }
        ((TextView) findViewById(R.id.tvHomeTitle)).setText(title);
        View subView = findOptionalViewByName("tvHomeSubtitle");
        if (subView instanceof TextView) {
            ((TextView) subView).setText(subtitle);
        }
        findViewById(R.id.main).setBackgroundResource(background);
        tvPreviewPlaceholderHint.setText(hint);
        if (tvPreviewPlaceholderSub != null) {
            tvPreviewPlaceholderSub.setText(previewSub);
        }
        ivPreviewIllustration.setImageResource(illustration);
        applyModeMoodVisuals(palette);
        if (navigationView != null && navigationView.getHeaderCount() > 0) {
            View header = navigationView.getHeaderView(0);
            header.setBackgroundResource(palette.isDark
                    ? R.drawable.bg_drawer_passport_dark
                    : R.drawable.bg_drawer_passport);
            ImageView decoration = header.findViewById(R.id.ivDrawerIllustration);
            if (decoration != null) {
                decoration.setImageResource(R.drawable.ic_drawer_passport_emblem);
            }
            TextView drawerTitle = header.findViewById(R.id.tvDrawerTitle);
            if (drawerTitle != null) {
                drawerTitle.setTextColor(palette.textPrimary);
            }
            TextView drawerSub = header.findViewById(R.id.tvDrawerSubtitle);
            if (drawerSub != null) {
                drawerSub.setTextColor(palette.textSecondary);
            }
            View drawerDivider = header.findViewById(R.id.dividerDrawerHeader);
            if (drawerDivider != null) {
                drawerDivider.setBackgroundColor(withAlpha(palette.primary, palette.isDark ? 72 : 46));
            }
        }
    }

    private void applyIdentifyModeButtonState(@Nullable MaterialButton button, boolean selected) {
        if (button == null) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        int modeStart = resolveModeAccentStart(palette);
        int unselectedTextColor = withAlpha(palette.textSecondary, 195);
        int unselectedIconColor = withAlpha(palette.textSecondary, 175);
        button.setSelected(selected);
        button.setTextColor(selected ? Color.WHITE : unselectedTextColor);
        button.setIconTint(ColorStateList.valueOf(selected ? Color.WHITE : unselectedIconColor));
        if (modeButtonsStacked) {
            button.setBackgroundTintList(ColorStateList.valueOf(selected ? modeStart : Color.TRANSPARENT));
        } else {
            button.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        }
        button.setStrokeWidth(0);
    }

    private void updateModeSlider(boolean animate) {
        if (viewModeSlider == null || modeButtonsStacked) {
            return;
        }
        MaterialButton target = currentIdentifyMode == IdentifyMode.ANIME
                ? btnModeAnime
                : currentIdentifyMode == IdentifyMode.DOMESTIC
                        ? btnModeDomestic
                        : btnModeAuto;
        if (target == null) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        viewModeSlider.setBackground(createModeSliderDrawable(palette));
        Runnable applyPosition = () -> {
            if (viewModeSlider == null || modeButtonsStacked) {
                return;
            }
            int targetW = target.getWidth();
            int targetH = target.getHeight();
            if (targetW <= 0 || targetH <= 0) {
                return;
            }
            ViewGroup.LayoutParams lp = viewModeSlider.getLayoutParams();
            if (lp.width != targetW || lp.height != targetH) {
                lp.width = targetW;
                lp.height = targetH;
                viewModeSlider.setLayoutParams(lp);
            }
            float targetX = target.getLeft();
            if (animate) {
                viewModeSlider.animate().cancel();
                viewModeSlider.animate()
                        .translationX(targetX)
                        .setDuration(220L)
                        .setInterpolator(new androidx.interpolator.view.animation.FastOutSlowInInterpolator())
                        .start();
                target.animate().cancel();
                target.setScaleX(0.95f);
                target.setScaleY(0.95f);
                target.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(200L)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.8f))
                        .start();
            } else {
                viewModeSlider.animate().cancel();
                viewModeSlider.setTranslationX(targetX);
            }
        };
        if (target.getWidth() > 0 && target.getHeight() > 0) {
            applyPosition.run();
        } else {
            target.post(applyPosition);
        }
    }

    private int resolveModeAccentStart(@NonNull AppThemeStyler.Palette palette) {
        if (currentIdentifyMode == IdentifyMode.ANIME) {
            return palette.isDark ? Color.parseColor("#F472B6") : Color.parseColor("#EC4899");
        }
        if (currentIdentifyMode == IdentifyMode.DOMESTIC) {
            return palette.isDark ? Color.parseColor("#2DD4BF") : Color.parseColor("#0EA5A4");
        }
        return palette.primary;
    }

    private int resolveModeAccentEnd(@NonNull AppThemeStyler.Palette palette) {
        if (currentIdentifyMode == IdentifyMode.ANIME) {
            return Color.parseColor("#8B5CF6");
        }
        if (currentIdentifyMode == IdentifyMode.DOMESTIC) {
            return Color.parseColor("#18B797");
        }
        if (AppThemeStyler.THEME_MINT.equals(palette.key)) {
            return Color.parseColor("#38BDF8");
        }
        if (AppThemeStyler.THEME_WARM.equals(palette.key)) {
            return Color.parseColor("#F59E0B");
        }
        return Color.parseColor("#8B5CF6");
    }

    private int resolveModeAccentSecondary(@NonNull AppThemeStyler.Palette palette) {
        if (currentIdentifyMode == IdentifyMode.ANIME) {
            return Color.parseColor("#FF6B9D");
        }
        if (currentIdentifyMode == IdentifyMode.DOMESTIC) {
            return Color.parseColor("#18B797");
        }
        return palette.secondaryAccent;
    }

    private void applyModeMoodVisuals(@NonNull AppThemeStyler.Palette palette) {
        int modeStart = resolveModeAccentStart(palette);
        int modeSecondary = resolveModeAccentSecondary(palette);
        if (viewfinderHudView != null) {
            viewfinderHudView.setHudStyle(modeStart, modeSecondary, palette.isDark, hasLoadedPreviewImage);
        }
        updateViewfinderBadgeStyle(palette);
        if (btnStartMatch != null) {
            applyAuroraCtaStyle(palette);
        }
        TextView brandTagline = findOptionalViewByName("tvBrandTagline");
        if (brandTagline != null) {
            brandTagline.setTextColor(withAlpha(modeStart, palette.isDark ? 215 : 195));
        }
    }

    private void updateViewfinderBadgeStyle(@NonNull AppThemeStyler.Palette palette) {
        View hudBadge = findOptionalViewByName("tvViewfinderBadge");
        if (!(hudBadge instanceof TextView)) {
            return;
        }
        TextView badge = (TextView) hudBadge;
        if (hasLoadedPreviewImage) {
            badge.setText("✦ 实景已载入 · 轻触画面重选");
            badge.setBackgroundResource(R.drawable.bg_hud_pill);
            badge.setTextColor(Color.parseColor("#F8FAFF"));
            badge.setAlpha(1f);
            return;
        }
        badge.setText(currentIdentifyMode == IdentifyMode.ANIME
                ? "✦ 圣地取景框 · 待载入"
                : currentIdentifyMode == IdentifyMode.DOMESTIC
                        ? "✦ 风景取景框 · 待载入"
                        : "✦ 智能取景框 · 待载入");
        int modeStart = resolveModeAccentStart(palette);
        int modeSecondary = resolveModeAccentSecondary(palette);
        badge.setBackground(createLightGlassPillDrawable(palette, modeStart, modeSecondary));
        badge.setTextColor(palette.isDark ? Color.parseColor("#F2F5FF") : palette.textPrimary);
    }

    private Drawable createModeSliderDrawable(@NonNull AppThemeStyler.Palette palette) {
        int start = resolveModeAccentStart(palette);
        int end = resolveModeAccentEnd(palette);
        android.graphics.drawable.GradientDrawable base = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[] {start, end}
        );
        base.setCornerRadius(dp(16));
        base.setStroke(dp(1), withAlpha(Color.WHITE, palette.isDark ? 72 : 120));

        android.graphics.drawable.GradientDrawable sheen = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {Color.argb(palette.isDark ? 52 : 76, 255, 255, 255), Color.TRANSPARENT}
        );
        sheen.setCornerRadii(new float[] {dp(15), dp(15), dp(15), dp(15), 0f, 0f, 0f, 0f});

        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new Drawable[] {base, sheen}
        );
        layers.setLayerInset(1, dp(1), dp(1), dp(1), dp(18));
        return layers;
    }

    private Drawable createLightGlassPillDrawable(
            @NonNull AppThemeStyler.Palette palette,
            int accentStart,
            int accentEnd
    ) {
        android.graphics.drawable.GradientDrawable border = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[] {withAlpha(accentStart, palette.isDark ? 128 : 115),
                        withAlpha(accentEnd, palette.isDark ? 112 : 95)}
        );
        border.setCornerRadius(dp(99));

        android.graphics.drawable.GradientDrawable fill = new android.graphics.drawable.GradientDrawable();
        fill.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        fill.setCornerRadius(dp(99));
        fill.setColor(palette.isDark ? Color.parseColor("#CC1B2444") : Color.parseColor("#DDF9FBFF"));

        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new Drawable[] {border, fill}
        );
        layers.setLayerInset(1, dp(1), dp(1), dp(1), dp(1));
        return layers;
    }

    private Drawable createLiquidGlassSurfaceDrawable(
            @NonNull AppThemeStyler.Palette palette,
            int cornerDp,
            int fillColor,
            int strokeStart,
            int strokeEnd
    ) {
        android.graphics.drawable.GradientDrawable border = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[] {strokeStart, strokeEnd}
        );
        border.setCornerRadius(dp(cornerDp));

        android.graphics.drawable.GradientDrawable fill = new android.graphics.drawable.GradientDrawable();
        fill.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        fill.setCornerRadius(dp(Math.max(1, cornerDp - 1)));
        fill.setColor(fillColor);

        android.graphics.drawable.GradientDrawable topSheen = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {Color.argb(palette.isDark ? 48 : 135, 255, 255, 255), Color.TRANSPARENT}
        );
        float r = dp(Math.max(1, cornerDp - 1));
        topSheen.setCornerRadii(new float[] {r, r, r, r, 0f, 0f, 0f, 0f});

        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new Drawable[] {border, fill, topSheen}
        );
        layers.setLayerInset(1, dp(1), dp(1), dp(1), dp(1));
        layers.setLayerInset(2, dp(1), dp(1), dp(1), dp(Math.max(12, cornerDp)));

        android.graphics.drawable.GradientDrawable mask = new android.graphics.drawable.GradientDrawable();
        mask.setCornerRadius(dp(cornerDp));
        mask.setColor(Color.WHITE);
        return new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(withAlpha(palette.primary, 42)),
                layers,
                mask
        );
    }

    private void applyAuroraCtaStyle(@NonNull AppThemeStyler.Palette palette) {
        if (btnStartMatch == null) {
            return;
        }
        int start = resolveModeAccentStart(palette);
        int mid = resolveModeAccentEnd(palette);
        int end = currentIdentifyMode == IdentifyMode.DOMESTIC
                ? Color.parseColor("#38BDF8")
                : Color.parseColor("#EC4899");

        android.graphics.drawable.GradientDrawable enabledGradient = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[] {start, mid, end}
        );
        enabledGradient.setCornerRadius(dp(20));
        enabledGradient.setStroke(dp(1), Color.argb(92, 255, 255, 255));

        android.graphics.drawable.GradientDrawable topHighlight = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {Color.argb(82, 255, 255, 255), Color.TRANSPARENT}
        );
        float r = dp(19);
        topHighlight.setCornerRadii(new float[] {r, r, r, r, 0f, 0f, 0f, 0f});

        android.graphics.drawable.LayerDrawable enabledLayer = new android.graphics.drawable.LayerDrawable(
                new Drawable[] {enabledGradient, topHighlight}
        );
        enabledLayer.setLayerInset(1, dp(1), dp(1), dp(1), dp(26));

        android.graphics.drawable.GradientDrawable disabledBg = new android.graphics.drawable.GradientDrawable();
        disabledBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        disabledBg.setCornerRadius(dp(20));
        disabledBg.setColor(palette.disabledBg);
        disabledBg.setStroke(dp(1), withAlpha(palette.stroke, 180));

        android.graphics.drawable.StateListDrawable stateBg = new android.graphics.drawable.StateListDrawable();
        stateBg.addState(new int[] {-android.R.attr.state_enabled}, disabledBg);
        stateBg.addState(new int[] {}, enabledLayer);

        android.graphics.drawable.GradientDrawable mask = new android.graphics.drawable.GradientDrawable();
        mask.setCornerRadius(dp(20));
        mask.setColor(Color.WHITE);

        android.graphics.drawable.RippleDrawable ripple = new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(Color.argb(66, 255, 255, 255)),
                stateBg,
                mask
        );
        btnStartMatch.setBackgroundTintList(null);
        btnStartMatch.setBackground(ripple);
        btnStartMatch.setElevation(btnStartMatch.isEnabled() ? dp(6) : 0f);
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        ColorStateList foreground = new ColorStateList(states,
                new int[] {palette.disabledText, Color.WHITE});
        btnStartMatch.setTextColor(foreground);
        btnStartMatch.setIconTint(foreground);
    }

    private void startIdleViewfinderAnimations() {
        if (ivPreviewIllustration != null && !hasLoadedPreviewImage) {
            if (illustrationFloatAnimator == null || !illustrationFloatAnimator.isRunning()) {
                illustrationFloatAnimator = ObjectAnimator.ofFloat(
                        ivPreviewIllustration, "translationY", 0f, -dp(4), 0f);
                illustrationFloatAnimator.setDuration(2800L);
                illustrationFloatAnimator.setRepeatCount(ValueAnimator.INFINITE);
                illustrationFloatAnimator.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
                illustrationFloatAnimator.start();
            }
        }
        View hudBadge = findOptionalViewByName("tvViewfinderBadge");
        if (hudBadge != null && !hasLoadedPreviewImage) {
            if (badgeBreathAnimator == null || !badgeBreathAnimator.isRunning()) {
                badgeBreathAnimator = ObjectAnimator.ofFloat(hudBadge, "alpha", 1f, 0.78f, 1f);
                badgeBreathAnimator.setDuration(2400L);
                badgeBreathAnimator.setRepeatCount(ValueAnimator.INFINITE);
                badgeBreathAnimator.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
                badgeBreathAnimator.start();
            }
        }
    }

    private void stopIdleViewfinderAnimations() {
        if (illustrationFloatAnimator != null) {
            illustrationFloatAnimator.cancel();
            illustrationFloatAnimator = null;
        }
        if (ivPreviewIllustration != null) {
            ivPreviewIllustration.setTranslationY(0f);
        }
        if (badgeBreathAnimator != null) {
            badgeBreathAnimator.cancel();
            badgeBreathAnimator = null;
        }
        View hudBadge = findOptionalViewByName("tvViewfinderBadge");
        if (hudBadge != null) {
            hudBadge.setAlpha(1f);
        }
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)),
                Color.red(color), Color.green(color), Color.blue(color));
    }

    private void openDrawerMenu() {
        if (drawerLayout != null) {
            drawerLayout.openDrawer(GravityCompat.START);
        }
    }

    private void closeDrawerMenu() {
        if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START);
        }
    }

    private void updateNavigationModeState() {
        if (navigationView == null) {
            return;
        }
        int checkedId;
        if (currentIdentifyMode == IdentifyMode.ANIME) {
            checkedId = R.id.nav_mode_anime;
        } else if (currentIdentifyMode == IdentifyMode.DOMESTIC) {
            checkedId = R.id.nav_mode_domestic;
        } else {
            checkedId = R.id.nav_mode_auto;
        }
        navigationView.setCheckedItem(checkedId);
    }

    private void openSettingsPanel() {
        showActionBottomSheet(
                "快捷设置说明",
                "这里用于管理默认识别模式、画面预览偏好、主题配色与辅助功能。\n\n当前默认首页为智能识别，也可在侧边栏或设置页随时切换动漫巡礼或国内旅行。",
                "前往设置",
                this::openSettingsPage,
                "知道了"
        );
    }

    private void openSettingsPage() {
        refreshSettingsOnResume = true;
        startActivity(new Intent(this, SettingsActivity.class));
        UiMotionHelper.applyForwardTransition(this);
    }

    private void openAccountPage() {
        startActivity(new Intent(this, AccountActivity.class));
        UiMotionHelper.applyForwardTransition(this);
    }

    private void openTravelPlanPage() {
        Intent intent = new Intent(this, TravelPlanActivity.class);
        String placeName = chooseFirstNonBlank(
                currentNavigationTarget != null ? currentNavigationTarget.displayName : null,
                lastParsedResult != null ? lastParsedResult.locationName : null,
                currentLocation
        );
        if (!isBlank(placeName)) {
            intent.putExtra(TravelPlanActivity.EXTRA_PLACE_NAME, placeName);
        }
        String address = chooseFirstNonBlank(
                currentNavigationTarget != null ? currentNavigationTarget.address : null,
                currentLocation
        );
        if (!isBlank(address)) {
            intent.putExtra(TravelPlanActivity.EXTRA_PLACE_ADDRESS, address);
        }
        String description = chooseFirstNonBlank(
                lastParsedResult != null ? lastParsedResult.summary : null,
                currentDesc
        );
        if (!isBlank(description)) {
            intent.putExtra(TravelPlanActivity.EXTRA_PLACE_DESCRIPTION, description);
        }
        if (currentNavigationTarget != null && currentNavigationTarget.hasCoordinates()) {
            intent.putExtra(TravelPlanActivity.EXTRA_PLACE_LATITUDE, currentNavigationTarget.latitude);
            intent.putExtra(TravelPlanActivity.EXTRA_PLACE_LONGITUDE, currentNavigationTarget.longitude);
        }
        startActivity(intent);
        UiMotionHelper.applyForwardTransition(this);
    }

    private void openAgentAssistant(
            boolean asSheet,
            @NonNull String initialPrompt,
            @NonNull String initialIntent
    ) {
        String animeName = chooseFirstNonBlank(
                confirmedAnimeName,
                currentAnimeName
        );
        String placeName = chooseFirstNonBlank(
                currentNavigationTarget != null ? currentNavigationTarget.displayName : null,
                confirmedSpotName,
                confirmedLocationName,
                lastParsedResult != null ? lastParsedResult.locationName : null,
                currentLocation
        );
        String address = chooseFirstNonBlank(
                currentNavigationTarget != null ? currentNavigationTarget.address : null,
                currentLocation
        );
        Double lat = null;
        Double lng = null;
        if (currentNavigationTarget != null && currentNavigationTarget.hasCoordinates()) {
            lat = currentNavigationTarget.latitude;
            lng = currentNavigationTarget.longitude;
        } else if (currentDeviceLocation != null && currentDeviceLocation.hasCoordinates()) {
            lat = currentDeviceLocation.latitude;
            lng = currentDeviceLocation.longitude;
        }
        int subjectId = lastAnitabiReferenceSubjectId > 0 ? lastAnitabiReferenceSubjectId : 0;
        if (subjectId <= 0 && currentSpotCandidateBangumiLiteResponse != null) {
            try {
                String liteId = currentSpotCandidateBangumiLiteResponse.getId();
                if (liteId != null && !liteId.trim().isEmpty()) {
                    subjectId = Integer.parseInt(liteId.trim());
                }
            } catch (Exception ignored) {
            }
        }
        syncAgentHomeRuntimeState();
        List<PilgrimAssistantStore.WorkCandidate> workCandidates = buildAgentWorkCandidates(placeName, subjectId);
        boolean spotConfirmed = (confirmedSpotName != null && !confirmedSpotName.trim().isEmpty())
                || (currentNavigationTarget != null && currentNavigationTarget.hasCoordinates());
        TourAgentModels.AgentContextSnapshot snapshot = new TourAgentModels.AgentContextSnapshot(
                asSheet ? "home_result" : "home",
                animeName,
                subjectId,
                placeName,
                address,
                lat,
                lng,
                0,
                "",
                null,
                null,
                initialPrompt,
                initialIntent,
                lastVisionModelLabel,
                lastVisionFallbackUsed,
                lastVisionFallbackReason,
                spotConfirmed,
                workCandidates
        ).withImageFingerprint(chooseFirstNonBlank(lastVisionImageFingerprint, currentImageFingerprint))
                .withVerifiedWorkCandidates(lastVisionWorkCandidates);
        if (asSheet) {
            AgentAssistantSheet.show(this, snapshot);
        } else {
            AgentAssistantActivity.launch(this, snapshot);
            UiMotionHelper.applyForwardTransition(this);
        }
    }

    @NonNull
    private List<PilgrimAssistantStore.WorkCandidate> buildAgentWorkCandidates(
            @Nullable String spotName,
            int activeSubjectId
    ) {
        List<PilgrimAssistantStore.WorkCandidate> result = new ArrayList<>();
        Map<String, Integer> indexByKey = new LinkedHashMap<>();
        if (lastParsedResult != null) {
            if (lastParsedResult.animeCandidates != null) {
                for (AnimeCandidateGroups.Work work : lastParsedResult.animeCandidates) {
                    if (work == null) continue;
                    String displayName = work.preferredName();
                    if (isBlank(displayName)) continue;
                    boolean matchesConfirmed = !isBlank(confirmedAnimeName)
                            && (work.matches(confirmedAnimeName)
                            || isSameWorkTitleForCurrentResult(confirmedAnimeName, displayName));
                    int candidateSubjectId = work.bangumiSubjectId > 0
                            ? work.bangumiSubjectId
                            : (matchesConfirmed ? Math.max(0, activeSubjectId) : 0);
                    boolean verified = work.hasLandmarkSceneEvidence();
                    String evidenceNote = chooseFirstNonBlank(work.landmarkEvidenceLabel(),
                            matchesConfirmed ? "已确认当前作品" : "视觉候选待核实");
                    String key = displayName.trim().toLowerCase(Locale.ROOT);
                    PilgrimAssistantStore.WorkCandidate candidate = new PilgrimAssistantStore.WorkCandidate(
                            displayName,
                            candidateSubjectId,
                            spotName,
                            verified,
                            evidenceNote,
                            work.sources.isEmpty() ? "" : work.sources.get(0),
                            "",
                            work.landmarkRelation
                    );
                    Integer existingIdx = indexByKey.get(key);
                    if (existingIdx == null) {
                        indexByKey.put(key, result.size());
                        result.add(candidate);
                    } else if (!result.get(existingIdx).hasVerifiedSpotEvidence && verified) {
                        result.set(existingIdx, candidate);
                    }
                }
            }
            if (lastParsedResult.animeNames != null) {
                for (String rawName : lastParsedResult.animeNames) {
                    if (isBlank(rawName)) continue;
                    String trimmed = rawName.trim();
                    String key = trimmed.toLowerCase(Locale.ROOT);
                    if (indexByKey.containsKey(key)) continue;
                    boolean matchesConfirmed = !isBlank(confirmedAnimeName)
                            && isSameWorkTitleForCurrentResult(confirmedAnimeName, trimmed);
                    int candidateSubjectId = matchesConfirmed ? Math.max(0, activeSubjectId) : 0;
                    boolean verified = candidateSubjectId > 0 || matchesConfirmed;
                    PilgrimAssistantStore.WorkCandidate candidate = new PilgrimAssistantStore.WorkCandidate(
                            trimmed,
                            candidateSubjectId,
                            spotName,
                            verified,
                            matchesConfirmed ? "已确认当前作品" : "视觉候选待核实"
                    );
                    indexByKey.put(key, result.size());
                    result.add(candidate);
                }
            }
        }
        return result;
    }

    private void openSettingsMenu() {
        String[] labels = new String[] {
                "默认识别模式",
                "图片预览方式",
                "保存后动作",
                "颜色主题",
                "识别调试信息"
        };
        String[] descriptions = new String[] {
                "当前：" + getIdentifyModeLabel(currentIdentifyMode),
                "当前：" + getPreviewModeLabel(previewMode),
                "当前：" + getSaveActionLabel(saveAction),
                "当前：" + getColorThemeLabel(colorTheme),
                "当前：" + (showRecognitionDebugInfo ? "开启" : "关闭")
        };
        String[] values = new String[] {"mode", "preview", "save", "theme", "debug"};
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "快捷设置",
                "快速调整首页识别模式、预览与主题偏好",
                labels,
                descriptions,
                values,
                "",
                selected -> {
                    if ("mode".equals(selected)) {
                        openDefaultModeSetting();
                    } else if ("preview".equals(selected)) {
                        openPreviewModeSetting();
                    } else if ("save".equals(selected)) {
                        openSaveActionSetting();
                    } else if ("theme".equals(selected)) {
                        openColorThemeSetting();
                    } else if ("debug".equals(selected)) {
                        toggleRecognitionDebugInfo();
                    }
                }
        );
    }

    private void resetResultsForModeSwitch() {
        clearManualCorrectionContext();
        beginNewSearchGeneration();
        clearLocationRoutingState();
        clearResultDisplay();
        updateLoadingState(false);
        clearCurrentResultSnapshot();
        clearCurrentCandidateState();
        tvResultSummary.setText(DEFAULT_RESULT_HINT);
        if (tvDesc != null) {
            tvDesc.setText(DEFAULT_DESC_HINT);
        }
        updateManualAnimeRematchVisibility();
        updateNextOptionButtonState();
        updateNavigateButtonState();
    }

    private void loadAppSettings() {
        appSettings = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        currentIdentifyMode = readIdentifyModeSetting(
                appSettings.getString(PREF_DEFAULT_MODE, IdentifyMode.AUTO.name())
        );
        previewMode = chooseKnownValue(
                appSettings.getString(PREF_PREVIEW_MODE, PREVIEW_FILL),
                PREVIEW_FILL,
                PREVIEW_FIT,
                PREVIEW_FILL
        );
        saveAction = chooseKnownValue(
                appSettings.getString(PREF_SAVE_ACTION, SAVE_ACTION_STAY),
                SAVE_ACTION_STAY,
                SAVE_ACTION_OPEN_DIARY
        );
        colorTheme = chooseKnownValue(
                appSettings.getString(PREF_COLOR_THEME, THEME_DEFAULT),
                THEME_DEFAULT,
                AppThemeStyler.THEME_SYSTEM,
                THEME_MINT,
                THEME_WARM,
                THEME_DARK
        );
        showRecognitionDebugInfo = appSettings.getBoolean(PREF_RECOGNITION_DEBUG_INFO, false);
    }

    private void openDefaultModeSetting() {
        String[] labels = new String[] {"智能识别", "动漫巡礼", "国内旅行"};
        String[] descriptions = new String[] {
                "自动识别动漫取景地与国内风景地标",
                "优先匹配动画作品线索与原片分镜对照",
                "优先解析国内景点介绍、地址与地图导览"
        };
        String[] values = new String[] {
                IdentifyMode.AUTO.name(),
                IdentifyMode.ANIME.name(),
                IdentifyMode.DOMESTIC.name()
        };
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "默认识别模式",
                "决定打开首页时默认启用的识图策略",
                labels,
                descriptions,
                values,
                currentIdentifyMode.name(),
                selectedValue -> {
                    IdentifyMode selectedMode = readIdentifyModeSetting(selectedValue);
                    appSettings.edit().putString(PREF_DEFAULT_MODE, selectedMode.name()).apply();
                    setIdentifyMode(selectedMode);
                    showToast("默认识别模式已更新");
                }
        );
    }

    private void openPreviewModeSetting() {
        String[] labels = new String[] {"完整显示", "填充裁剪"};
        String[] descriptions = new String[] {
                "完整保留照片原始构图，不裁切边缘",
                "等比铺满取景框，沉浸展示实景画面"
        };
        String[] values = new String[] {PREVIEW_FIT, PREVIEW_FILL};
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "图片预览方式",
                "切换首页取景框展示已选照片的缩放方式",
                labels,
                descriptions,
                values,
                previewMode,
                selectedValue -> {
                    previewMode = PREVIEW_FILL.equals(selectedValue) ? PREVIEW_FILL : PREVIEW_FIT;
                    appSettings.edit().putString(PREF_PREVIEW_MODE, previewMode).apply();
                    applyPreviewMode();
                    showToast("图片预览方式已更新");
                }
        );
    }

    private void openSaveActionSetting() {
        String[] labels = new String[] {"停留当前页", "保存后打开巡礼日记"};
        String[] descriptions = new String[] {
                "记录打卡后留在首页，方便继续识别下一张",
                "记录打卡后自动跳转至巡礼日记查看票根"
        };
        String[] values = new String[] {SAVE_ACTION_STAY, SAVE_ACTION_OPEN_DIARY};
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "保存后动作",
                "决定完成巡礼打卡后的页面跳转行为",
                labels,
                descriptions,
                values,
                saveAction,
                selectedValue -> {
                    saveAction = SAVE_ACTION_OPEN_DIARY.equals(selectedValue)
                            ? SAVE_ACTION_OPEN_DIARY
                            : SAVE_ACTION_STAY;
                    appSettings.edit().putString(PREF_SAVE_ACTION, saveAction).apply();
                    showToast("保存后动作已更新");
                }
        );
    }

    private void openColorThemeSetting() {
        AppThemeStyler.showColorThemeBottomSheet(
                this,
                colorTheme,
                selectedTheme -> {
                    colorTheme = selectedTheme;
                    appSettings.edit().putString(PREF_COLOR_THEME, colorTheme).apply();
                    applyAppSettingsToUi();
                    PilgrimAppWidgetProvider.requestRefresh(this);
                    showToast("颜色主题已更新");
                }
        );
    }

    private void toggleRecognitionDebugInfo() {
        showRecognitionDebugInfo = !showRecognitionDebugInfo;
        if (appSettings != null) {
            appSettings.edit().putBoolean(PREF_RECOGNITION_DEBUG_INFO, showRecognitionDebugInfo).apply();
        }
        showToast(showRecognitionDebugInfo ? "识别调试信息已开启" : "识别调试信息已关闭");
    }

    private void applyAppSettingsToUi() {
        applyPreviewMode();
        applyColorTheme();
        updateIdentifyModeButtons();
    }

    private void applyPreviewMode() {
        if (ivScenePreview == null) {
            return;
        }
        ivScenePreview.setScaleType(PREVIEW_FILL.equals(previewMode)
                ? ImageView.ScaleType.CENTER_CROP
                : ImageView.ScaleType.FIT_CENTER);
    }

    private void applyColorTheme() {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        AppThemeStyler.applyStatusBarMode(this, palette);
        int primaryColor = palette.primary;
        ColorStateList primaryTint = ColorStateList.valueOf(primaryColor);
        applyAuroraCtaStyle(palette);
        if (btnSaveRecord != null) {
            AppThemeStyler.stylePrimaryFilledButton(btnSaveRecord, palette);
        }
        if (btnSearchManualAnime != null) {
            AppThemeStyler.stylePrimaryFilledButton(btnSearchManualAnime, palette);
        }
        if (btnDrawerMenu != null) {
            btnDrawerMenu.setBackgroundTintList(null);
            btnDrawerMenu.setBackground(createLiquidGlassSurfaceDrawable(
                    palette,
                    20,
                    palette.isDark ? Color.parseColor("#BD1C2545") : Color.parseColor("#CCFFFFFF"),
                    withAlpha(Color.WHITE, palette.isDark ? 68 : 220),
                    withAlpha(primaryColor, palette.isDark ? 95 : 72)
            ));
            btnDrawerMenu.setTextColor(primaryColor);
            btnDrawerMenu.setIconTint(primaryTint);
        }
        MaterialButton btnAgentTop = findOptionalViewByName("btn_agent");
        if (btnAgentTop != null) {
            btnAgentTop.setBackgroundTintList(null);
            btnAgentTop.setBackground(createLiquidGlassSurfaceDrawable(
                    palette,
                    20,
                    palette.isDark ? Color.parseColor("#BD1C2545") : Color.parseColor("#CCFFFFFF"),
                    withAlpha(Color.WHITE, palette.isDark ? 68 : 220),
                    withAlpha(primaryColor, palette.isDark ? 95 : 72)
            ));
            btnAgentTop.setIconTint(primaryTint);
        }
        if (btnDiary != null) {
            btnDiary.setBackgroundTintList(null);
            btnDiary.setBackground(createLiquidGlassSurfaceDrawable(
                    palette,
                    20,
                    palette.isDark ? Color.parseColor("#C2232D52") : Color.parseColor("#C9F3F6FF"),
                    withAlpha(primaryColor, palette.isDark ? 110 : 88),
                    withAlpha(palette.secondaryAccent, palette.isDark ? 100 : 82)
            ));
            btnDiary.setTextColor(primaryColor);
            btnDiary.setIconTint(primaryTint);
        }
        MaterialCardView previewCard = findOptionalViewByName("cardPreview");
        if (previewCard != null) {
            previewCard.setCardBackgroundColor(palette.surface);
            previewCard.setStrokeColor(palette.stroke);
        }
        if (ivScenePreview != null) {
            ivScenePreview.setBackgroundColor(palette.placeholderBg);
        }
        if (tvPreviewPlaceholderHint != null) {
            tvPreviewPlaceholderHint.setTextColor(palette.textPrimary);
        }
        if (tvPreviewPlaceholderSub != null) {
            tvPreviewPlaceholderSub.setTextColor(palette.textSecondary);
        }
        applyRecentRecognitionTheme(palette);
        TextView pageIntro = findViewById(R.id.tvPageIntro);
        if (pageIntro != null) {
            pageIntro.setTextColor(palette.textPrimary);
        }
        TextView homeTitle = findViewById(R.id.tvHomeTitle);
        if (homeTitle != null) {
            homeTitle.setTextColor(palette.textPrimary);
        }
        TextView homeSubtitle = findOptionalViewByName("tvHomeSubtitle");
        if (homeSubtitle != null) {
            homeSubtitle.setTextColor(palette.textSecondary);
        }
        View modeTrackShell = layoutIdentifyModeShell != null
                ? layoutIdentifyModeShell
                : findViewById(R.id.layoutIdentifyMode);
        if (modeTrackShell != null) {
            android.graphics.drawable.GradientDrawable trackBg = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    palette.isDark
                            ? new int[] {Color.parseColor("#CC141B34"), Color.parseColor("#CC1C2545")}
                            : new int[] {withAlpha(palette.softPrimaryBg, 224), Color.parseColor("#D6F4F7FF")}
            );
            trackBg.setCornerRadius(dp(20));
            trackBg.setStroke(dp(1), withAlpha(palette.stroke, palette.isDark ? 200 : 220));
            modeTrackShell.setBackground(trackBg);
        }
        if (btnOpenCamera != null) {
            btnOpenCamera.setBackgroundTintList(null);
            btnOpenCamera.setBackground(createLiquidGlassSurfaceDrawable(
                    palette,
                    16,
                    palette.isDark ? Color.parseColor("#D9242E52") : Color.parseColor("#F2FFFFFF"),
                    withAlpha(primaryColor, palette.isDark ? 120 : 105),
                    withAlpha(palette.secondaryAccent, palette.isDark ? 88 : 68)
            ));
            btnOpenCamera.setTextColor(palette.textPrimary);
            btnOpenCamera.setIconTint(primaryTint);
            btnOpenCamera.setElevation(dp(2));
        }
        if (btnOpenGallery != null) {
            btnOpenGallery.setBackgroundTintList(null);
            btnOpenGallery.setBackground(createLiquidGlassSurfaceDrawable(
                    palette,
                    16,
                    palette.isDark ? Color.parseColor("#A81A2240") : withAlpha(palette.softPrimaryBg, 210),
                    withAlpha(palette.stroke, 210),
                    withAlpha(Color.WHITE, palette.isDark ? 40 : 180)
            ));
            btnOpenGallery.setTextColor(palette.textBody);
            btnOpenGallery.setIconTint(ColorStateList.valueOf(withAlpha(primaryColor, 205)));
            btnOpenGallery.setElevation(0f);
        }
        if (navigationView != null) {
            navigationView.setBackgroundColor(palette.surface);
            navigationView.setItemIconTintList(primaryTint);
            navigationView.setItemTextColor(new ColorStateList(
                    new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
                    new int[] {primaryColor, palette.textPrimary}));
        }
        updateHomePresentation();
        applyIdentifyModeButtonState(btnModeAnime, currentIdentifyMode == IdentifyMode.ANIME);
        applyIdentifyModeButtonState(btnModeDomestic, currentIdentifyMode == IdentifyMode.DOMESTIC);
        applyIdentifyModeButtonState(btnModeAuto, currentIdentifyMode == IdentifyMode.AUTO);
        updateModeSlider(false);
        applyResultModeVisualStyle(currentResultMode);
    }

    private IdentifyMode readIdentifyModeSetting(@Nullable String value) {
        if (IdentifyMode.ANIME.name().equals(value)) {
            return IdentifyMode.ANIME;
        }
        if (IdentifyMode.DOMESTIC.name().equals(value)) {
            return IdentifyMode.DOMESTIC;
        }
        return IdentifyMode.AUTO;
    }

    private String chooseKnownValue(String value, String fallback, String... allowed) {
        if (value == null) {
            return fallback;
        }
        if (fallback.equals(value)) {
            return value;
        }
        for (String item : allowed) {
            if (item.equals(value)) {
                return value;
            }
        }
        return fallback;
    }

    private String getIdentifyModeLabel(IdentifyMode identifyMode) {
        if (identifyMode == IdentifyMode.ANIME) {
            return "动漫巡礼";
        }
        if (identifyMode == IdentifyMode.DOMESTIC) {
            return "国内旅行";
        }
        return "智能识别";
    }

    private String getPreviewModeLabel(String value) {
        return PREVIEW_FILL.equals(value) ? "填充裁剪" : "完整显示";
    }

    private String getSaveActionLabel(String value) {
        return SAVE_ACTION_OPEN_DIARY.equals(value) ? "打开巡礼日记" : "停留当前页";
    }

    private String getColorThemeLabel(String value) {
        if (AppThemeStyler.THEME_SYSTEM.equals(value)) {
            return "跟随系统";
        }
        if (THEME_MINT.equals(value)) {
            return "清爽青绿";
        }
        if (THEME_WARM.equals(value)) {
            return "暖色旅行";
        }
        if (THEME_DARK.equals(value)) {
            return "夜巡星空深色";
        }
        return "星穹蓝紫";
    }

    private int getThemePrimaryColor() {
        return AppThemeStyler.paletteForKey(this, colorTheme).primary;
    }

    private void startManualAnimeRematch() {
        String inputAnimeName = etManualAnimeName != null ? etManualAnimeName.getText().toString().trim() : "";
        String inputLocationName = etManualLocationName != null ? etManualLocationName.getText().toString().trim() : "";
        if (isBlank(inputAnimeName) && isBlank(inputLocationName)) {
            showToast("请输入作品名或地点线索");
            return;
        }
        String animeName = chooseFirstNonBlank(
                inputAnimeName,
                confirmedAnimeName,
                currentAnimeName,
                lastParsedResult != null ? lastParsedResult.animeTitle : null
        );
        if (isBlank(animeName)) {
            showToast("只纠正地点时，请先补充作品名");
            return;
        }
        Log.d(DEBUG_TAG, "manualAnimeName = " + inputAnimeName);
        Log.d(DEBUG_TAG, "manualLocationName = " + inputLocationName);
        setManualCorrectionContext(inputAnimeName, inputLocationName, "正在同步后台学习");
        showCorrectionLearningFeedback(true);
        submitManagementCorrection(inputAnimeName, inputLocationName);
        startAnimeRematchWithWork(animeName, false, inputLocationName);
    }

    private void startAnimeRematchWithWork(String animeName, boolean selectedFromAi) {
        startAnimeRematchWithWork(animeName, selectedFromAi, null);
    }

    private void startAnimeRematchWithWork(String animeName, boolean selectedFromAi, @Nullable String userLocationHint) {
        if (isBlank(animeName)) {
            showToast("请输入作品名");
            return;
        }
        if (selectedImageUri == null) {
            renderError("请先从相册选择或拍摄一张图片", null);
            return;
        }
        ensureRecognitionTrialAccess(() -> startAnimeRematchWithWorkAfterTrialGate(animeName, selectedFromAi, userLocationHint));
    }

    private void startAnimeRematchWithWorkAfterTrialGate(String animeName, boolean selectedFromAi, @Nullable String userLocationHint) {
        if (selectedFromAi) {
            Log.d(DEBUG_TAG, "selectedAnimeFromAI = " + animeName);
        }
        Log.d(DEBUG_TAG, "start AI rematch with image and work = " + animeName);
        Log.d(DEBUG_TAG, "start AI rematch with location hint = " + userLocationHint);
        showProcessingPlaceholder();
        updateLoadingState(true);
        lastDoubaoUsageStats = null;
        lastDoubaoModelId = null;
        lastVisionModelLabel = null;
        lastVisionFallbackUsed = false;
        lastVisionFallbackReason = null;
        lastVisionImageFingerprint = null;
        lastVisionWorkCandidates = Collections.emptyList();
        clearCurrentCandidateState();
        clearLocationRoutingState();
        int searchGeneration = beginNewSearchGeneration();
        Uri imageUri = selectedImageUri;
        backgroundExecutor.execute(() -> {
            final String base64Image;
            final double[] gpsLatLng = MainMediaBitmapHelper.getGpsFromUri(this, imageUri);
            try {
                base64Image = MainMediaBitmapHelper.compressImageToBase64(this, imageUri);
            } catch (Exception e) {
                Log.e(TAG, "Failed to convert image to Base64 for anime rematch", e);
                renderError("图片处理失败，请换一张图片后重试", e);
                return;
            }
            doubaoVisionClient.identifyAnimeWithUserWork(base64Image, gpsLatLng, animeName, userLocationHint, new DoubaoVisionClient.Callback() {
                @Override
                public void onSuccess(DoubaoVisionClient.RecognitionResponse response) {
                    cacheDoubaoUsage(response);
                    handleAnimeRematchSuccess(response == null ? "" : response.businessJson, animeName, userLocationHint, searchGeneration);
                }

                @Override
                public void onSuccess(String responseBody) {
                    handleAnimeRematchSuccess(responseBody, animeName, userLocationHint, searchGeneration);
                }

                @Override
                public void onFailure(Exception e) {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    String errorMessage = e != null && e.getMessage() != null ? e.getMessage() : "未知错误";
                    Log.e(DEBUG_TAG, "Anime rematch failed: " + errorMessage, e);
                    renderError("作品重匹配失败: " + errorMessage, e, false);
                }
            });
        });
    }

    private void handleAnimeRematchSuccess(String responseBody, String userAnimeName, @Nullable String userLocationHint, int searchGeneration) {
        final ParsedResult parsedResult;
        try {
            ParsedResult rawResult = parseAssistantReply(responseBody);
            parsedResult = normalizeRematchResult(rawResult, userAnimeName, userLocationHint);
        } catch (IllegalStateException e) {
            Log.e(TAG, "Failed to parse anime rematch response", e);
            renderError("未能从作品重匹配结果中提取地点线索", e);
            return;
        }
        Log.d(DEBUG_TAG, "rematch location_name = " + parsedResult.locationName);
        Log.d(DEBUG_TAG, "rematch user_location_hint = " + userLocationHint);
        Log.d(DEBUG_TAG, "rematch visual_keywords = " + parsedResult.visualKeywords);
        Log.d(DEBUG_TAG, "rematch spot_search_keywords = " + parsedResult.spotSearchKeywords);
        runSafelyOnUiThread(() -> {
            if (isStaleSearch(searchGeneration)) {
                return;
            }
            lastParsedResult = parsedResult;
            prepareAnimeRoute(parsedResult, "ANIME");
            requestManagementRecognitionAssist(parsedResult, searchGeneration);
            showCorrectionLearningFeedback(false);
            if (hasReliableAnimeLocation(parsedResult)) {
                selectAnimeCandidateAsCurrentResult(userAnimeName, parsedResult);
                return;
            }
            currentCandidateNames = new ArrayList<>(parsedResult.animeNames);
            currentCandidateIndex = 0;
            currentCandidateLocation = parsedResult.locationName;
            currentCandidateDesc = parsedResult.summary;
            currentVisualKeywords = new ArrayList<>(parsedResult.visualKeywords);
            currentSpotSearchKeywords = new ArrayList<>(parsedResult.spotSearchKeywords);
            currentTriedSubjectIds = new HashSet<>();
            updateNextOptionButtonState();
            trySearchNextCandidate(searchGeneration);
        });
    }

    private ParsedResult normalizeRematchResult(ParsedResult parsedResult, String userAnimeName, @Nullable String userLocationHint) {
        List<String> animeNames = new ArrayList<>();
        if (!isBlank(userAnimeName)) {
            animeNames.add(userAnimeName.trim());
        }
        if (parsedResult != null && parsedResult.animeNames != null) {
            for (String name : parsedResult.animeNames) {
                if (!isBlank(name) && !animeNames.contains(name)) {
                    animeNames.add(name);
                }
            }
        }
        String parsedLocation = parsedResult != null ? parsedResult.locationName : "";
        String locationName = isUncertainLocationName(parsedLocation)
                ? chooseFirstNonBlank(userLocationHint, parsedLocation)
                : chooseFirstNonBlank(parsedLocation, userLocationHint);
        return new ParsedResult(
                animeNames,
                chooseFirstNonBlank(userAnimeName, parsedResult != null ? parsedResult.animeTitle : ""),
                locationName,
                parsedResult != null ? parsedResult.summary : "",
                false,
                parsedResult != null ? parsedResult.visualKeywords : null,
                parsedResult != null ? parsedResult.spotSearchKeywords : null,
                parsedResult != null ? parsedResult.confidence : -1,
                parsedResult != null ? parsedResult.reason : "",
                parsedResult != null ? parsedResult.animeCandidates : null
        );
    }

    private boolean isUncertainLocationName(@Nullable String locationName) {
        if (isBlank(locationName)) {
            return true;
        }
        String value = locationName.trim();
        return value.contains("待确认")
                || value.contains("未知")
                || value.contains("不确定")
                || value.equalsIgnoreCase("unknown")
                || value.equalsIgnoreCase("unknown location");
    }

    private void handleGalleryResult(Uri uri) {
        if (uri == null) {
            Log.i(TAG, "Gallery selection cancelled");
            showToast("已取消选择图片");
            updateLoadingState(false);
            return;
        }
        clearBatchQueue(false);
        pendingCameraImageUri = null;
        pendingCameraFile = null;
        selectedImageUri = uri;
        MainMediaBitmapHelper.logUriInfo("Gallery image selected", uri);
        resetForNewImageSelection();
        renderSelectedImage(uri);
        inspectPhotoExifAsync(uri);
    }

    private void handleCameraResult(Boolean success) {
        Uri cameraUri = pendingCameraImageUri;
        if (Boolean.TRUE.equals(success) && cameraUri != null) {
            clearBatchQueue(false);
            selectedImageUri = cameraUri;
            MainMediaBitmapHelper.logUriInfo("Camera image captured", cameraUri);
            pendingCameraImageUri = null;
            pendingCameraFile = null;
            resetForNewImageSelection();
            renderSelectedImage(cameraUri);
            inspectPhotoExifAsync(cameraUri);
            return;
        }
        Log.i(TAG, "Camera capture cancelled or failed");
        deletePendingCameraFile();
        showToast("拍照已取消或失败");
        updateLoadingState(false);
    }

    private void openCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            if (cameraPermissionLauncher != null) {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
            } else {
                showToast("需要相机权限才能直接拍照识图，也可先用相册选图");
            }
            return;
        }
        launchCameraCapture();
    }

    private void handleCameraPermissionResult(Boolean granted) {
        if (Boolean.TRUE.equals(granted)
                || ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchCameraCapture();
            return;
        }
        showToast("需要相机权限才能直接拍照识图，也可先用相册选图");
    }

    private void launchCameraCapture() {
        try {
            pendingCameraImageUri = createTempPhotoUri();
            cameraLauncher.launch(pendingCameraImageUri);
        } catch (Exception e) {
            Log.e(TAG, "Unable to launch camera", e);
            deletePendingCameraFile();
            showToast("当前相机功能暂不可用，请先使用相册选图");
        }
    }

    private void openPilgrimDiary() {
        startActivity(new Intent(this, PilgrimDiaryActivity.class));
        UiMotionHelper.applyForwardTransition(this);
    }

    private Uri createTempPhotoUri() throws IOException {
        MainMediaBitmapHelper.TempPhotoCapture capture = MainMediaBitmapHelper.createTempPhotoCapture(this);
        pendingCameraFile = capture.file;
        return capture.uri;
    }

    private void deletePendingCameraFile() {
        MainMediaBitmapHelper.deleteFileQuietly(pendingCameraFile);
        pendingCameraFile = null;
        pendingCameraImageUri = null;
    }

    private void resetForNewImageSelection() {
        clearManualCorrectionContext();
        beginNewSearchGeneration();
        clearLocationRoutingState();
        clearResultDisplay();
        updateLoadingState(false);
        updatePreviewUi(false);
        clearCurrentResultSnapshot();
        clearCurrentCandidateState();
        hideShareConfirmBanner();
        hidePhotoExifBanner();
        hideRecentScreenshotBanner();
        btnStartMatch.setEnabled(true);
        tvResultSummary.setText(DEFAULT_RESULT_HINT);
        if (tvDesc != null) {
            tvDesc.setText(DEFAULT_DESC_HINT);
        }
        refreshRecentRecognitionStrip();
        updateCropPreviewButtonVisibility();
        updateBatchEntryButtonVisibility();
    }

    private void renderSelectedImage(Uri imageUri) {
        if (imageUri == null) {
            Log.w(TAG, "renderSelectedImage called with null uri");
            updatePreviewUi(false);
            btnStartMatch.setEnabled(false);
            return;
        }

        Log.d(TAG, "renderSelectedImage called, uri=" + imageUri);
        Glide.with(this).clear(ivScenePreview);
        ivScenePreview.setImageDrawable(null);
        updatePreviewUi(false);

        if (!MainMediaBitmapHelper.canOpenImageUri(this, imageUri)) {
            Log.e(TAG, "Selected image uri is not readable: " + imageUri);
            selectedImageUri = null;
            btnStartMatch.setEnabled(false);
            showToast("图片读取失败，请重新选择图片");
            return;
        }

        // Preserve the decoded aspect ratio; ImageView performs display-only scaling.
        // A Glide crop here would lock the bitmap to the old placeholder dimensions.
        RequestBuilder<Drawable> previewRequest = Glide.with(this).load(imageUri).dontTransform();
        previewRequest.listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(
                            @Nullable GlideException e,
                            Object model,
                            Target<Drawable> target,
                            boolean isFirstResource
                    ) {
                        Log.e(TAG, "Failed to render selected image preview, model=" + model, e);
                        runSafelyOnUiThread(() -> {
                            updatePreviewUi(false);
                            btnStartMatch.setEnabled(false);
                            showToast("图片预览加载失败，请重新选择");
                        });
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(
                            Drawable resource,
                            Object model,
                            Target<Drawable> target,
                            com.bumptech.glide.load.DataSource dataSource,
                            boolean isFirstResource
                    ) {
                        Log.d(TAG, "Selected image preview rendered successfully, model=" + model
                                + ", dataSource=" + dataSource);
                        runSafelyOnUiThread(() -> {
                            loadedPreviewAspectRatio = resource.getIntrinsicHeight() > 0
                                    ? (float) resource.getIntrinsicWidth() / resource.getIntrinsicHeight()
                                    : 4f / 3f;
                            applyPreviewMode();
                            updatePreviewUi(true);
                            btnStartMatch.setEnabled(!recognitionLoading && !trialAccessCheckInProgress);
                        });
                        return false;
                    }
                })
                .into(ivScenePreview);
    }

    private void startIdentifyFlow() {
        if (recognitionLoading) return;
        if (selectedImageUri != null && shouldGateRecognitionRequest()) {
            ensureRecognitionTrialAccess(() -> {
                bypassTrialGateOnce = true;
                startIdentifyFlow();
            });
            return;
        }
        if (selectedImageUri == null) {
            renderError("请先从相册选择或拍摄一张图片", null);
            return;
        }

        hideShareConfirmBanner();
        hideRecentScreenshotBanner();
        clearManualCorrectionContext();
        lastRecognitionEndedWithError = false;
        lastRecognitionErrorMessage = null;
        showProcessingPlaceholder();
        updateLoadingState(true);
        if (!batchQueue.isEmpty()) {
            BatchIdentifyQueueHelper.QueueItem activeItem = batchQueue.getActiveItem();
            if (activeItem != null && activeItem.imageUri != null && activeItem.imageUri.equals(selectedImageUri)) {
                activeBatchIdentifyItemId = activeItem.id;
                batchQueue.markRunning(batchQueue.getActiveIndex());
                renderBatchQueueStrip();
            } else {
                activeBatchIdentifyItemId = null;
            }
        } else {
            activeBatchIdentifyItemId = null;
        }
        lastParsedResult = null;
        lastDoubaoUsageStats = null;
        lastDoubaoModelId = null;
        lastVisionModelLabel = null;
        lastVisionFallbackUsed = false;
        lastVisionFallbackReason = null;
        lastVisionImageFingerprint = null;
        lastVisionWorkCandidates = Collections.emptyList();
        clearCurrentResultSnapshot();
        clearCurrentCandidateState();
        clearLocationRoutingState();
        int searchGeneration = beginNewSearchGeneration();
        IdentifyMode identifyModeForRequest = currentIdentifyMode;
        // A queue advance invalidates callbacks. Settle each batch item with bounded server research.
        final boolean deferResearch = activeBatchIdentifyItemId == null;
        Log.d(DEBUG_TAG, "currentIdentifyMode=" + identifyModeForRequest);
        Log.d(DEBUG_TAG, "requestDoubaoMode=" + toDoubaoMode(identifyModeForRequest));
        Uri imageUri = selectedImageUri;
        backgroundExecutor.execute(() -> {
            final String base64Image;
            final double[] gpsLatLng = MainMediaBitmapHelper.getGpsFromUri(this, imageUri);
            try {
                base64Image = MainMediaBitmapHelper.compressImageToBase64(this, imageUri);
                Log.d(DEBUG_TAG, "图片转Base64成功，长度: " + base64Image.length());
            } catch (Exception e) {
                Log.e(TAG, "Failed to convert image to Base64", e);
                renderError("图片处理失败，请换一张图片后重试", e);
                return;
            }

            doubaoVisionClient.identifyLocation(
                    base64Image,
                    gpsLatLng,
                    toDoubaoMode(identifyModeForRequest),
                    deferResearch,
                    new DoubaoVisionClient.Callback() {
                @Override
                public void onSuccess(DoubaoVisionClient.RecognitionResponse response) {
                    cacheDoubaoUsage(response);
                    handleDoubaoSuccess(response == null ? "" : response.businessJson, searchGeneration,
                            identifyModeForRequest, response == null ? null : response.imageFingerprint);
                }

                @Override
                public void onSuccess(String responseBody) {
                    handleDoubaoSuccess(responseBody, searchGeneration, identifyModeForRequest, null);
                }

                @Override
                public void onFailure(Exception e) {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    String errorMessage = e != null && e.getMessage() != null
                            ? e.getMessage()
                            : "未知错误";
                    Log.e(DEBUG_TAG, "Doubao identify failed: " + errorMessage, e);
                    runSafelyOnUiThread(() -> Toast.makeText(
                            MainActivity.this,
                            "网络或API错误: " + errorMessage,
                            Toast.LENGTH_LONG
                    ).show());
                    renderError("网络或API错误: " + errorMessage, e, false);
                }
            });
        });
    }

    private void handleDoubaoSuccess(String responseBody, int searchGeneration, IdentifyMode identifyModeForRequest,
                                     @Nullable String imageFingerprint) {
        final ParsedResult parsedResult;
        try {
            parsedResult = parseAssistantReply(responseBody);
        } catch (IllegalStateException e) {
            Log.e(TAG, "Failed to parse Doubao response", e);
            renderError("未能从识别结果中提取有效的作品信息", e);
            return;
        }
        IdentifyMode effectiveMode = identifyModeForRequest != null ? identifyModeForRequest : IdentifyMode.ANIME;
        Log.d(DEBUG_TAG, "currentIdentifyMode=" + effectiveMode);
        Log.d(DEBUG_TAG, "model result isDomestic=" + parsedResult.isDomestic
                + ", locationName=" + parsedResult.locationName
                + ", animeNames=" + parsedResult.animeNames);
        runSafelyOnUiThread(() -> {
            if (isStaleSearch(searchGeneration)) {
                return;
            }
            currentImageFingerprint = imageFingerprint;
            requestManagementThemeMatch(parsedResult, searchGeneration);
            requestManagementRecognitionAssist(parsedResult, searchGeneration);
            if (effectiveMode == IdentifyMode.DOMESTIC) {
                ParsedResult domesticResult = copyParsedResultWithRoute(parsedResult, true);
                lastParsedResult = domesticResult;
                prepareDomesticRoute(domesticResult, searchGeneration, "DOMESTIC");
                requestLocationGateway(domesticResult, searchGeneration);
                return;
            }
            if (effectiveMode == IdentifyMode.ANIME) {
                ParsedResult animeResult = copyParsedResultWithRoute(parsedResult, false);
                lastParsedResult = animeResult;
                prepareAnimeRoute(animeResult, "ANIME");
                supplementCandidates(responseBody, animeResult, searchGeneration, false);
                Log.d(DEBUG_TAG, "anime initial candidates = " + animeResult.animeNames);
                if (animeResult.animeNames == null || animeResult.animeNames.isEmpty()) {
                    renderAnimeModeNoCandidate(animeResult, parsedResult.isDomestic, false);
                    return;
                }
                renderInitialAnimeCandidates(animeResult);
                return;
            }

            lastParsedResult = parsedResult;
            if (parsedResult.isDomestic) {
                prepareDomesticRoute(parsedResult, searchGeneration, "AUTO_DOMESTIC");
                Log.d(DEBUG_TAG, "auto mode started, route=DOMESTIC");
                Log.d(DEBUG_TAG, "finalRoute=AUTO_DOMESTIC");
                requestLocationGateway(parsedResult, searchGeneration);
            } else {
                ParsedResult animeResult = copyParsedResultWithRoute(parsedResult, false);
                lastParsedResult = animeResult;
                prepareAnimeRoute(animeResult, "AUTO_ANIME");
                supplementCandidates(responseBody, animeResult, searchGeneration, true);
                Log.d(DEBUG_TAG, "auto mode started, route=ANIME");
                Log.d(DEBUG_TAG, "auto anime candidates = " + animeResult.animeNames);
                if (animeResult.animeNames == null || animeResult.animeNames.isEmpty()) {
                    renderAnimeModeNoCandidate(animeResult, false, true);
                    return;
                }
                renderInitialAnimeCandidates(animeResult, true);
                return;
            }
        });
    }

    private void prepareDomesticRoute(ParsedResult parsedResult, int searchGeneration, String finalRoute) {
        Log.d(DEBUG_TAG, "finalRoute=" + finalRoute);
        cardResult.setVisibility(View.VISIBLE);
        switchResultMode(ResultMode.DOMESTIC);
        startSingleDeviceLocation(searchGeneration);
        tvAnimeTitle.setText(chooseFirstNonBlank(parsedResult.locationName, "国内景点待确认"));
        tvLocationName.setVisibility(View.GONE);
    }

    private void prepareAnimeRoute(ParsedResult parsedResult, String finalRoute) {
        Log.d(DEBUG_TAG, "finalRoute=" + finalRoute);
        cardResult.setVisibility(View.VISIBLE);
        switchResultMode(ResultMode.OVERSEAS);
        tvAnimeTitle.setText(parsedResult.animeTitle);
        tvLocationName.setVisibility(View.VISIBLE);
        tvLocationName.setText(chooseFirstNonBlank(parsedResult.locationName, "现实地点待进一步确认"));
        bindLocationMapEntry(parsedResult.locationName);
    }

    private void supplementCandidates(String body, ParsedResult initial, int generation, boolean automatic) {
        JsonObject data = extractBusinessResultObject(JsonParser.parseString(body).getAsJsonObject());
        String place = TourAgentModels.optString(data, "research_place");
        if (place.isEmpty()) return; // older server or a private correction
        final String authCredential = getCurrentManagementAuthToken();
        if (researchClient == null) researchClient = new TourAgentApiClient(this);
        researchClient.research(place, TourAgentModels.optString(data, "research_focus"), authCredential,
                new TourAgentApiClient.ApiCallback<JsonObject>() {
            @Override public void onFailure(@NonNull Exception error) {
                // An optional lookup cannot invalidate a successful recognition.
            }
            @Override public void onSuccess(@NonNull JsonObject data) {
                if (!place.equals(TourAgentModels.optString(data,"location_name"))) return;
                List<AnimeCandidateGroups.Work> additions = AnimeCandidateGroups.parse(data);
                if (additions.isEmpty()) return;
                runSafelyOnUiThread(() -> {
                    if (candidateInteractionStarted || isStaleSearch(generation) || lastParsedResult != initial
                            || !authCredential.equals(getCurrentManagementAuthToken())
                            || !isBlank(confirmedAnimeName) || (etManualAnimeName != null && !isBlank(etManualAnimeName.getText().toString()))
                            || (etManualLocationName != null && !isBlank(etManualLocationName.getText().toString()))) return;
                    List<AnimeCandidateGroups.Work> merged = AnimeCandidateGroups.mergeResearch(
                            initial.animeCandidates, additions, initial.personalCorrectionWork);
                    if (merged.equals(initial.animeCandidates)) return;
                    ParsedResult updated = new ParsedResult(AnimeCandidateGroups.preferredNames(merged),
                            initial.animeTitle, initial.locationName, initial.summary, false, initial.visualKeywords,
                            initial.spotSearchKeywords, initial.confidence, initial.reason, merged, initial.personalCorrectionWork);
                    lastParsedResult = updated;
                    // Prefer the current list in buildAgentWorkCandidates, not the pre-search snapshot.
                    lastVisionWorkCandidates = Collections.emptyList();
                    if (initial.animeCandidates.isEmpty()) renderInitialAnimeCandidates(updated, automatic);
                    else renderAnimeCandidateList(updated);
                });
            }
        });
    }

    private ParsedResult copyParsedResultWithRoute(ParsedResult parsedResult, boolean isDomestic) {
        return new ParsedResult(
                parsedResult != null ? parsedResult.animeNames : null,
                parsedResult != null ? parsedResult.animeTitle : "",
                parsedResult != null ? parsedResult.locationName : "",
                parsedResult != null ? parsedResult.summary : "",
                isDomestic,
                parsedResult != null ? parsedResult.visualKeywords : null,
                parsedResult != null ? parsedResult.spotSearchKeywords : null,
                parsedResult != null ? parsedResult.confidence : -1,
                parsedResult != null ? parsedResult.reason : "",
                parsedResult != null ? parsedResult.animeCandidates : null,
                parsedResult != null ? parsedResult.personalCorrectionWork : ""
        );
    }

    private String toDoubaoMode(IdentifyMode identifyMode) {
        if (identifyMode == IdentifyMode.DOMESTIC) {
            return "domestic";
        }
        if (identifyMode == IdentifyMode.ANIME) {
            return "anime";
        }
        return "auto";
    }

    private void handleLocationPermissionResult(Map<String, Boolean> permissionResult) {
        int searchGeneration = pendingLocationPermissionSearchGeneration;
        pendingLocationPermissionSearchGeneration = -1;
        if (searchGeneration < 0 || isStaleSearch(searchGeneration)) {
            return;
        }
        boolean granted = false;
        if (permissionResult != null) {
            for (Boolean value : permissionResult.values()) {
                if (Boolean.TRUE.equals(value)) {
                    granted = true;
                    break;
                }
            }
        }
        if (granted) {
            requestCurrentDeviceLocation(searchGeneration);
            return;
        }
        Log.w(DEBUG_TAG, "定位权限被拒绝，本次仅使用识别地点和后端定位结果");
    }

    private void startSingleDeviceLocation(int searchGeneration) {
        if (deviceLocationProvider == null || isStaleSearch(searchGeneration)) {
            return;
        }
        if (hasLocationPermission()) {
            requestCurrentDeviceLocation(searchGeneration);
            return;
        }
        pendingLocationPermissionSearchGeneration = searchGeneration;
        locationPermissionLauncher.launch(new String[] {
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
    }

    private void requestCurrentDeviceLocation(int searchGeneration) {
        if (deviceLocationProvider == null || isStaleSearch(searchGeneration)) {
            return;
        }
        deviceLocationProvider.startSingleLocation(new DeviceLocationProvider.LocationCallback() {
            @Override
            public void onSuccess(double latitude, double longitude, @Nullable String address) {
                if (isStaleSearch(searchGeneration)) {
                    return;
                }
                currentDeviceLocation = new DeviceLocationSnapshot(latitude, longitude, address);
                Log.d(DEBUG_TAG, "原生定位成功（WGS84）");
            }

            @Override
            public void onFailure(@NonNull String reason) {
                if (isStaleSearch(searchGeneration)) {
                    return;
                }
                Log.w(DEBUG_TAG, "原生定位失败: " + reason);
            }
        });
    }

    private void requestAnimeLocationChoices(String locationName, ParsedResult parsedResult, int searchGeneration) {
        if (animeLocationLookupPending) return;
        animeLocationLookupPending = true;
        showToast("正在核对地图地点");
        locationSearchClient.search(locationName, false, new LocationSearchClient.Callback() {
            @Override
            public void onSuccess(@NonNull LocationSearchClient.LocationResult locationResult) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) return;
                    animeLocationLookupPending = false;
                    captureUsageEventId(locationSearchClient.getLastUsageEventId());
                    List<LocationSearchClient.LocationResult> choices = locationResult.getCandidates();
                    if (choices.isEmpty()) openMap(locationName);
                    else showLocationCandidateBottomSheet(parsedResult, locationResult, locationName, choices);
                });
            }

            @Override
            public void onNotFound() {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) return;
                    animeLocationLookupPending = false;
                    openMap(locationName);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                onNotFound();
            }
        });
    }

    private void requestLocationGateway(ParsedResult parsedResult, int searchGeneration) {
        if (isStaleSearch(searchGeneration)) {
            return;
        }
        if (locationSearchClient == null || isBlank(parsedResult.locationName)) {
            handleGatewayFallback(parsedResult, searchGeneration, null);
            return;
        }

        currentLocationGatewayCallCount++;
        locationSearchClient.search(parsedResult.locationName, parsedResult.isDomestic, new LocationSearchClient.Callback() {
            @Override
            public void onSuccess(@NonNull LocationSearchClient.LocationResult locationResult) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    captureUsageEventId(locationSearchClient.getLastUsageEventId());
                    applyGatewayLocationResult(parsedResult, locationResult);
                    if (parsedResult.isDomestic) {
                        renderDomesticTravelResult(parsedResult, true);
                    } else {
                        continueCandidateFlow(parsedResult, searchGeneration);
                    }
                });
            }

            @Override
            public void onNotFound() {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    Log.w(DEBUG_TAG, "定位网关未命中: " + parsedResult.locationName);
                    handleGatewayFallback(parsedResult, searchGeneration, null);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    Log.e(DEBUG_TAG, "定位网关请求失败", exception);
                    handleGatewayFallback(parsedResult, searchGeneration, exception);
                });
            }
        });
    }

    private void handleGatewayFallback(
            ParsedResult parsedResult,
            int searchGeneration,
            @Nullable Exception exception
    ) {
        if (parsedResult.isDomestic) {
            if (exception != null) {
                Log.w(DEBUG_TAG, "国内景点未拿到后端精确坐标，保留 AI 景点介绍", exception);
            }
            renderDomesticTravelResult(parsedResult, false);
            return;
        }
        continueCandidateFlow(parsedResult, searchGeneration);
    }

    private void applyGatewayLocationResult(
            ParsedResult parsedResult,
            @NonNull LocationSearchClient.LocationResult locationResult
    ) {
        currentNavigationTarget = new LocationNavigationTarget(
                chooseFirstNonBlank(locationResult.getName(), parsedResult.locationName),
                chooseFirstNonBlank(locationResult.getAddress(), parsedResult.locationName),
                locationResult.hasNavigableCoordinates() ? locationResult.getLatitude() : null,
                locationResult.hasNavigableCoordinates() ? locationResult.getLongitude() : null
        );
        if (!locationResult.hasCoordinates()) {
            Log.w(DEBUG_TAG, "定位网关已命中，但缺少精确坐标: " + parsedResult.locationName);
        }
        String displayName = getPreferredLocationDisplayName(parsedResult.locationName);
        if (!parsedResult.isDomestic) {
            bindLocationMapEntry(displayName, displayName + " \uD83D\uDCCD(点击导航)");
        }
        if (!parsedResult.isDomestic && tvDesc != null) {
            String locationHint = chooseFirstNonBlank(
                    locationResult.getAddress(),
                    "地点坐标待确认，可先使用地图名称搜索"
            );
            tvDesc.setVisibility(View.VISIBLE);
            tvDesc.setText("地点查询：" + locationHint);
        }
        List<LocationSearchClient.LocationResult> choices = locationResult.getCandidates();
        if (!choices.isEmpty()) {
            showLocationCandidateBottomSheet(parsedResult, locationResult, displayName, choices);
        }
    }

    private void showLocationCandidateBottomSheet(
            @NonNull ParsedResult parsedResult,
            @NonNull LocationSearchClient.LocationResult locationResult,
            @NonNull String displayName,
            @NonNull List<LocationSearchClient.LocationResult> choices
    ) {
        final int dialogSearchGeneration = activeSearchGeneration;
        MainLocationSheetHelper.showLocationCandidateBottomSheet(
                this,
                parsedResult.isDomestic,
                locationResult,
                displayName,
                choices,
                new MainLocationSheetHelper.CandidateSelectionCallbacks() {
                    @Override
                    public boolean isStaleSearch() {
                        return MainActivity.this.isStaleSearch(dialogSearchGeneration);
                    }

                    @Override
                    public void onCandidateSelected(@NonNull LocationSearchClient.LocationResult chosen) {
                        if (chosen.getGooglePlaceId().isEmpty()) {
                            currentNavigationTarget = new LocationNavigationTarget(
                                    chosen.getName(),
                                    chosen.getAddress(),
                                    chosen.getLatitude(),
                                    chosen.getLongitude()
                            );
                            showToast("已确认目的地：" + chosen.getName());
                            if (parsedResult.isDomestic) {
                                renderDomesticTravelResult(parsedResult, true);
                            }
                        } else {
                            new com.google.android.material.dialog.MaterialAlertDialogBuilder(MainActivity.this)
                                    .setTitle(chosen.getName())
                                    .setMessage(chosen.getAddress() + "\nGoogle Maps")
                                    .setPositiveButton("确认并规划行程", (dialog, which) -> {
                                        if (!MainActivity.this.isStaleSearch(dialogSearchGeneration))
                                            new MapsTripSheet(MainActivity.this, null, null).confirm(chosen, false);
                                    })
                                    .setNeutralButton("步行导航", (dialog, which) -> {
                                        if (!MainActivity.this.isStaleSearch(dialogSearchGeneration)) openGooglePlaceDirections(chosen);
                                    }).setNegativeButton("取消", null).show();
                        }
                    }

                    @Override
                    public void onUseNameSearch(@NonNull String targetDisplayName) {
                        openMap(targetDisplayName, false);
                    }
                }
        );
    }

    private void continueCandidateFlow(ParsedResult parsedResult, int searchGeneration) {
        switchResultMode(ResultMode.OVERSEAS);
        if (parsedResult.animeNames == null || parsedResult.animeNames.isEmpty()) {
            renderError("没有识别到明确的动漫作品名，请换一张更清晰的图片重试", null);
            return;
        }
        currentCandidateNames = new ArrayList<>(parsedResult.animeNames);
        currentCandidateIndex = 0;
        currentCandidateLocation = parsedResult.locationName;
        currentCandidateDesc = parsedResult.summary;
        currentTriedSubjectIds = new HashSet<>();
        updateNextOptionButtonState();
        trySearchNextCandidate(searchGeneration);
    }

    private void renderAnimeModeNoCandidate(ParsedResult parsedResult, boolean modelSuggestedDomestic,
            boolean automatic) {
        runSafelyOnUiThread(() -> {
            updateLoadingState(false, true);
            switchResultMode(ResultMode.OVERSEAS);
            clearAnimeCandidateViews();
            allowManualAnimeRematch = true;
            updateManualAnimeRematchVisibility();
            cardResult.setVisibility(View.VISIBLE);
            chipResultState.setText(automatic ? "作品待确认" : "需要补充作品名");
            chipConfidence.setText(automatic ? "自动判断 · 动漫巡礼"
                    : buildResultQualityLabel(parsedResult, "动漫巡礼模式"));
            tvAnimeTitle.setText("未识别到明确作品");
            String locationDisplayName = chooseFirstNonBlank(parsedResult.locationName, "地点待确认");
            tvLocationName.setVisibility(View.VISIBLE);
            tvLocationName.setText(locationDisplayName);
            bindLocationMapEntry(locationDisplayName);
            String nextStep = automatic
                    ? "已进入动漫巡礼。可补充作品名，继续匹配巡礼地点。"
                    : "未识别到明确作品，可输入作品名或切换自动判断";
            tvResultSummary.setText(nextStep);
            if (tvDesc != null) {
                tvDesc.setVisibility(View.VISIBLE);
                String routeHint = !automatic && modelSuggestedDomestic
                        ? "模型倾向国内景点；当前保持动漫巡礼模式，如需景点识别请切换国内旅行模式。"
                        : "";
                tvDesc.setText(joinLines(
                        parsedResult.summary,
                        routeHint,
                        buildResultGuidance(parsedResult, false, false, automatic)
                ));
            }
            tvReferenceLabel.setVisibility(View.GONE);
            if (ivResultReference != null) {
                setReferenceImageVisibility(View.GONE);
            }
            lastAnitabiReferenceSubjectId = -1;
            updateCurrentResultSnapshot(
                    "未识别到明确作品",
                    locationDisplayName,
                    chooseFirstNonBlank(parsedResult.summary, nextStep),
                    null
            );
            updateNextOptionButtonState();
            updateNavigateButtonState();
            updateQuickFillDetectedWorkChip();
            scheduleResultContentStagger();
        });
    }

    private void renderInitialAnimeCandidates(ParsedResult parsedResult) {
        renderInitialAnimeCandidates(parsedResult, false);
    }

    private void renderInitialAnimeCandidates(ParsedResult parsedResult, boolean automatic) {
        runSafelyOnUiThread(() -> {
            updateLoadingState(false, true);
            switchResultMode(ResultMode.OVERSEAS);
            cardResult.setVisibility(View.VISIBLE);
            allowManualAnimeRematch = true;
            updateManualAnimeRematchVisibility();
            chipResultState.setText("作品候选");
            chipConfidence.setText(automatic ? "自动判断 · 动漫巡礼"
                    : buildResultQualityLabel(parsedResult, "等待确认"));
            tvAnimeTitle.setText("请选择作品后重新匹配图片");
            tvLocationName.setVisibility(View.VISIBLE);
            tvLocationName.setText(chooseFirstNonBlank(parsedResult.locationName, "地点线索待确认"));
            tvResultSummary.setText(chooseFirstNonBlank(
                    parsedResult.summary,
                    "AI 已给出可能作品，请选择一个作品，系统会带着当前图片再次识别巡礼地点。"
            ));
            if (tvDesc != null) {
                tvDesc.setVisibility(View.VISIBLE);
                tvDesc.setText(joinLines(
                        "选择作品后会重新调用 AI，不会只按作品名直接固定地点。",
                        buildResultGuidance(parsedResult, false, false, automatic)
                ));
            }
            tvReferenceLabel.setVisibility(View.GONE);
            if (ivResultReference != null) {
                setReferenceImageVisibility(View.GONE);
            }
            lastAnitabiReferenceSubjectId = -1;
            renderAnimeCandidateList(parsedResult);
            clearSpotCandidateViews();
            updateCurrentResultSnapshot(
                    parsedResult.animeTitle,
                    parsedResult.locationName,
                    parsedResult.summary,
                    null
            );
            updateNextOptionButtonState();
            updateNavigateButtonState();
            updateQuickFillDetectedWorkChip();
            scheduleResultContentStagger();
        });
    }

    private void renderAnimeCandidateList(ParsedResult parsedResult) {
        if (layoutAnimeCandidateList == null) {
            return;
        }
        layoutAnimeCandidateList.removeAllViews();
        if (parsedResult == null || parsedResult.animeCandidates.isEmpty()) return;
        List<String> visibleNames = removeGenericSeriesCandidatesWhenSpecificExists(
                AnimeCandidateGroups.preferredNames(parsedResult.animeCandidates));
        boolean hasPersonalCorrection = !isBlank(parsedResult.personalCorrectionWork);
        boolean hasLandmarkWorks = parsedResult.animeCandidates.stream().anyMatch(work -> work.bangumiSubjectId > 0);
        layoutAnimeCandidateList.addView(createCandidateText(
                hasPersonalCorrection || hasLandmarkWorks ? "作品候选" : "AI 作品候选", 15, true));
        boolean canConfirmDirectly = canDirectConfirmAnimeResult(parsedResult);
        int cardIndex = 1;
        for (AnimeCandidateGroups.Work work : parsedResult.animeCandidates) {
            boolean personal = hasPersonalCorrection && work.preferredName().equals(parsedResult.personalCorrectionWork);
            if (personal || work.bangumiSubjectId > 0 || visibleNames.contains(work.preferredName())) {
                addAnimeCandidateCard(work, parsedResult, canConfirmDirectly, true, true, cardIndex++);
            }
        }
    }

    private void addAnimeCandidateCard(AnimeCandidateGroups.Work work, ParsedResult parsedResult,
                                       boolean showConfirm, boolean showRematch, boolean expandSeries,
                                       int cardIndex) {
        MaterialCardView cardView = createCandidateCard();
        LinearLayout content = createCandidateCardContent();
        String animeName = work.preferredName();
        TextView nameView = createCandidateText(animeName, 15, true);
        List<String> displayNames = work.displayNames();
        final String[] selectedName = {animeName};
        if (displayNames.size() > 1) {
            android.widget.RadioGroup names = new android.widget.RadioGroup(this);
            names.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams groupParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            groupParams.setMarginEnd(dp(42));
            names.setLayoutParams(groupParams);
            for (String displayName : displayNames) {
                android.widget.RadioButton option = new android.widget.RadioButton(this);
                option.setId(View.generateViewId());
                option.setText(displayName);
                option.setTextColor(nameView.getCurrentTextColor());
                option.setTextSize(15);
                option.setButtonTintList(new android.content.res.ColorStateList(
                        new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
                        new int[] {android.graphics.Color.rgb(94, 115, 245), android.graphics.Color.rgb(148, 156, 179)}));
                option.setSingleLine(false);
                option.setMinHeight(dp(48));
                names.addView(option, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                if (displayName.equals(animeName)) names.check(option.getId());
            }
            names.setOnCheckedChangeListener((group, checkedId) -> {
                android.widget.RadioButton selected = group.findViewById(checkedId);
                if (selected != null) {
                    candidateInteractionStarted = true;
                    selectedName[0] = selected.getText().toString();
                }
            });
            content.addView(names);
        } else {
            if (nameView.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) nameView.getLayoutParams()).setMarginEnd(dp(42));
            }
            content.addView(nameView);
        }
        AppThemeStyler.Palette candidatePalette = AppThemeStyler.paletteForKey(this, colorTheme);
        if (animeName.equals(parsedResult.personalCorrectionWork)) {
            content.addView(createCandidateEvidenceBadge("来自你对这张照片的纠正", 1));
        }
        String evidence = work.landmarkEvidenceLabel();
        if (!evidence.isEmpty()) {
            content.addView(PilgrimEvidenceCardHelper.createEvidenceBadgeRow(this, work, candidatePalette));
            if (!work.sources.isEmpty()) {
                content.addView(PilgrimEvidenceCardHelper.createSourcePillButton(this, work.sources, candidatePalette));
            }
        } else if (expandSeries && !animeName.equals(parsedResult.personalCorrectionWork)) {
            content.addView(PilgrimEvidenceCardHelper.createEvidenceBadgeRow(this, work, candidatePalette));
        }
        if (showConfirm) {
            MaterialButton button = createCandidateActionButton("选定此作品", true);
            button.setOnClickListener(view -> {
                String selected = AnimeCandidateGroups.selectionName(work, selectedName[0], parsedResult.animeCandidates);
                if (expandSeries) handleAnimeCandidateDirectConfirm(selected, parsedResult);
                else selectAnimeCandidateAsCurrentResult(selected, parsedResult);
            });
            content.addView(button);
        }
        if (showRematch) {
            MaterialButton button = createCandidateActionButton("使用此作品匹配", !showConfirm);
            button.setOnClickListener(view -> {
                String selected = AnimeCandidateGroups.selectionName(work, selectedName[0], parsedResult.animeCandidates);
                if (expandSeries) handleAnimeCandidateRematchRequest(selected, parsedResult);
                else startAnimeRematchWithWork(selected, true);
            });
            content.addView(button);
        }
        cardView.addView(content);
        attachCandidateIndexBadge(cardView, cardIndex);
        layoutAnimeCandidateList.addView(cardView);
    }

    private void handleAnimeCandidateDirectConfirm(String animeName, ParsedResult parsedResult) {
        if (shouldExpandSeriesCandidate(animeName)) {
            renderSeriesWorkChoiceList(animeName, parsedResult, true);
            return;
        }
        selectAnimeCandidateAsCurrentResult(animeName, parsedResult);
    }

    private void handleAnimeCandidateRematchRequest(String animeName, ParsedResult parsedResult) {
        if (shouldExpandSeriesCandidate(animeName)) {
            renderSeriesWorkChoiceList(animeName, parsedResult, false);
            return;
        }
        startAnimeRematchWithWork(animeName, true);
    }

    private boolean shouldExpandSeriesCandidate(String animeName) {
        if (isBlank(animeName)) {
            return false;
        }
        String normalized = animeName.toLowerCase(Locale.ROOT);
        return animeName.contains("全系列")
                || animeName.contains("系列")
                || normalized.contains("series")
                || normalized.contains("franchise")
                || isBareFranchiseCandidate(animeName);
    }

    private boolean isBareFranchiseCandidate(String animeName) {
        String normalized = normalizeAnimeCandidateKey(animeName);
        return "lovelive".equals(normalized)
                || "fate".equals(normalized)
                || "bangdream".equals(normalized)
                || "bandori".equals(normalized)
                || "idolmaster".equals(normalized)
                || "gundam".equals(normalized)
                || "jojo".equals(normalized);
    }

    private void renderSeriesWorkChoiceList(String groupName, ParsedResult parsedResult, boolean directConfirm) {
        candidateInteractionStarted = true;
        if (layoutAnimeCandidateList == null) {
            return;
        }
        List<String> seriesNames = collectSeriesWorkCandidates(groupName, parsedResult);
        if (seriesNames.isEmpty()) {
            if (directConfirm) {
                selectAnimeCandidateAsCurrentResult(groupName, parsedResult);
            } else {
                startAnimeRematchWithWork(groupName, true);
            }
            return;
        }
        layoutAnimeCandidateList.removeAllViews();
        layoutAnimeCandidateList.addView(createCandidateText("请选择具体作品", 15, true));
        layoutAnimeCandidateList.addView(createCandidateText("该候选包含多部同系列作品，请先选择最准确的一部，再结合当前图片匹配巡礼地点。", 13, false));
        int cardIndex = 1;
        for (String seriesName : seriesNames) {
            addAnimeCandidateCard(AnimeCandidateGroups.find(parsedResult.animeCandidates, seriesName),
                    parsedResult, directConfirm, !directConfirm, false, cardIndex++);
        }
        scrollToView(layoutAnimeCandidateList);
    }

    private List<String> collectSeriesWorkCandidates(String groupName, @Nullable ParsedResult parsedResult) {
        List<String> results = new ArrayList<>();
        String franchiseRoot = getFranchiseRoot(groupName);
        if (parsedResult != null && parsedResult.animeNames != null) {
            for (String candidateName : parsedResult.animeNames) {
                if (!isBlank(candidateName)
                        && !candidateName.equals(groupName)
                        && !shouldExpandSeriesCandidate(candidateName)
                        && isSameFranchiseCandidate(franchiseRoot, candidateName)) {
                    addKeywordIfPresent(results, candidateName);
                }
            }
        }
        addKeywordsIfPresent(results, getKnownSeriesWorks(groupName));
        if (results.isEmpty() && shouldExpandSeriesCandidate(groupName)) {
            addKeywordIfPresent(results, cleanupSeriesName(groupName));
        }
        return limitStrings(buildDisplayAnimeCandidates(results), 8);
    }

    private List<String> buildDisplayAnimeCandidates(@Nullable List<String> rawNames) {
        return removeGenericSeriesCandidatesWhenSpecificExists(AnimeCandidateGroups.preferredNames(
                AnimeCandidateGroups.withLegacyNames(null, rawNames)));
    }

    private List<String> removeGenericSeriesCandidatesWhenSpecificExists(List<String> values) {
        List<String> results = new ArrayList<>();
        if (values == null || values.isEmpty()) {
            return results;
        }
        Set<String> rootsWithSpecificCandidates = new HashSet<>();
        for (String value : values) {
            String root = getFranchiseRoot(value);
            if (!isBlank(root) && !shouldExpandSeriesCandidate(value)) {
                rootsWithSpecificCandidates.add(root);
            }
        }
        for (String value : values) {
            String root = getFranchiseRoot(value);
            if (shouldExpandSeriesCandidate(value)
                    && !isBlank(root)
                    && rootsWithSpecificCandidates.contains(root)) {
                continue;
            }
            addKeywordIfPresent(results, value);
        }
        return results;
    }

    private String normalizeAnimeCandidateKey(String value) {
        if (isBlank(value)) {
            return "";
        }
        String normalized = value.toLowerCase(Locale.ROOT)
                .replace("ラブライブ！", "lovelive")
                .replace("ラブライブ!", "lovelive")
                .replace("love live", "lovelive")
                .replace("lovelive!", "lovelive")
                .replace("學園", "学园")
                .replace("校園", "校园")
                .replace("校园", "学园")
                .replace("同好會", "同好会")
                .replace("虹ヶ咲", "虹咲")
                .replace("虹咲学园校园偶像同好会", "虹咲学园学园偶像同好会")
                .replace("全系列", "")
                .replace("系列作品", "")
                .replace("系列", "")
                .replace("franchise", "")
                .replace("series", "");
        normalized = toSimplifiedChineseTitle(normalized);
        return normalized
                .replaceAll("[\\s\\p{Punct}《》「」『』【】（）()\\[\\]·・!！]+", "")
                .trim();
    }

    private boolean containsCjk(String value) {
        return !isBlank(value) && Pattern.compile("[\\u3400-\\u9FFF\\u3040-\\u30FF]").matcher(value).find();
    }

    private String getFranchiseRoot(String animeName) {
        if (isBlank(animeName)) {
            return "";
        }
        String normalized = normalizeAnimeCandidateKey(animeName);
        if (normalized.contains("lovelive") || normalized.contains("虹咲") || normalized.contains("蓮之空")
                || normalized.contains("莲之空") || normalized.contains("superstar") || normalized.contains("sunshine")) {
            return "lovelive";
        }
        if (normalized.contains("fate") || normalized.contains("命运")) {
            return "fate";
        }
        if (normalized.contains("物语") || normalized.contains("物語")) {
            return "monogatari";
        }
        if (normalized.contains("bangdream") || normalized.contains("bandori")) {
            return "bangdream";
        }
        if (normalized.contains("idolmaster") || normalized.contains("偶像大师") || normalized.contains("偶像大師")) {
            return "idolmaster";
        }
        if (normalized.contains("gundam") || normalized.contains("高达") || normalized.contains("鋼彈")) {
            return "gundam";
        }
        if (normalized.contains("madoka") || normalized.contains("魔法少女小圆") || normalized.contains("魔法少女小圓")) {
            return "madoka";
        }
        if (normalized.contains("evangelion") || normalized.contains("福音战士") || normalized.contains("福音戰士")) {
            return "evangelion";
        }
        if (normalized.contains("jojo")) {
            return "jojo";
        }
        return "";
    }

    private boolean isSameFranchiseCandidate(String franchiseRoot, String candidateName) {
        return !isBlank(franchiseRoot) && franchiseRoot.equals(getFranchiseRoot(candidateName));
    }

    private List<String> buildWorkInfoSearchNames(String animeName) {
        List<String> names = new ArrayList<>();
        addKeywordIfPresent(names, animeName);
        addKeywordsIfPresent(names, AnimeCandidateGroups.find(
                lastParsedResult != null ? lastParsedResult.animeCandidates : null, animeName).searchNames());
        String cleanedSeriesName = cleanupSeriesName(animeName);
        addKeywordIfPresent(names, cleanedSeriesName);
        addKeywordsIfPresent(names, getKnownTitleAliases(animeName));
        if (shouldExpandSeriesCandidate(animeName)) addKeywordsIfPresent(names, getKnownSeriesWorks(animeName));
        addKeywordIfPresent(names, toTraditionalChineseTitle(animeName));
        addKeywordIfPresent(names, toTraditionalChineseTitle(cleanedSeriesName));
        addKeywordIfPresent(names, removeBookTitleMarks(animeName));
        return names;
    }

    private String cleanupSeriesName(String animeName) {
        if (isBlank(animeName)) {
            return "";
        }
        return animeName
                .replace("全系列", "")
                .replace("系列作品", "")
                .replace("系列", "")
                .replace(" franchise", "")
                .replace(" Franchise", "")
                .replace(" series", "")
                .replace(" Series", "")
                .trim();
    }

    private String removeBookTitleMarks(String value) {
        if (isBlank(value)) {
            return "";
        }
        return value.replace("《", "").replace("》", "").trim();
    }

    private List<String> getKnownSeriesWorks(String groupName) {
        List<String> results = new ArrayList<>();
        String normalized = groupName == null ? "" : groupName.toLowerCase(Locale.ROOT);
        if (normalized.contains("lovelive") || normalized.contains("love live") || groupName.contains("虹咲")) {
            addKeywordIfPresent(results, "LoveLive!");
            addKeywordIfPresent(results, "LoveLive! Sunshine!!");
            addKeywordIfPresent(results, "LoveLive! 虹咲学园学园偶像同好会");
            addKeywordIfPresent(results, "LoveLive! 虹咲学园校园偶像同好会");
            addKeywordIfPresent(results, "ラブライブ！虹ヶ咲学園スクールアイドル同好会");
            addKeywordIfPresent(results, "LoveLive! Superstar!!");
            addKeywordIfPresent(results, "LoveLive! 蓮之空女学院スクールアイドルクラブ");
        } else if (normalized.contains("fate") || groupName.contains("命运")) {
            addKeywordIfPresent(results, "Fate/stay night");
            addKeywordIfPresent(results, "Fate/Zero");
            addKeywordIfPresent(results, "Fate/stay night [Unlimited Blade Works]");
            addKeywordIfPresent(results, "Fate/stay night: Heaven's Feel");
            addKeywordIfPresent(results, "Fate/Grand Order");
        } else if (groupName.contains("物语") || groupName.contains("物語")) {
            addKeywordIfPresent(results, "化物語");
            addKeywordIfPresent(results, "偽物語");
            addKeywordIfPresent(results, "猫物語");
            addKeywordIfPresent(results, "囮物語");
            addKeywordIfPresent(results, "終物語");
        } else if (normalized.contains("bang dream") || normalized.contains("bandori") || groupName.contains("邦邦")) {
            addKeywordIfPresent(results, "BanG Dream!");
            addKeywordIfPresent(results, "BanG Dream! It's MyGO!!!!!");
            addKeywordIfPresent(results, "BanG Dream! Ave Mujica");
        } else if (groupName.contains("偶像大师") || groupName.contains("偶像大師") || normalized.contains("idolmaster")) {
            addKeywordIfPresent(results, "THE IDOLM@STER");
            addKeywordIfPresent(results, "アイドルマスター シンデレラガールズ");
            addKeywordIfPresent(results, "アイドルマスター ミリオンライブ！");
            addKeywordIfPresent(results, "アイドルマスター シャイニーカラーズ");
        } else if (groupName.contains("高达") || groupName.contains("鋼彈") || normalized.contains("gundam")) {
            addKeywordIfPresent(results, "機動戦士ガンダム");
            addKeywordIfPresent(results, "機動戦士ガンダムSEED");
            addKeywordIfPresent(results, "機動戦士ガンダム 水星の魔女");
        } else if (groupName.contains("魔法少女小圆") || groupName.contains("魔法少女小圓") || normalized.contains("madoka")) {
            addKeywordIfPresent(results, "魔法少女まどか☆マギカ");
            addKeywordIfPresent(results, "劇場版 魔法少女まどか☆マギカ");
        } else if (normalized.contains("evangelion") || groupName.contains("福音战士") || groupName.contains("福音戰士")) {
            addKeywordIfPresent(results, "新世紀エヴァンゲリオン");
            addKeywordIfPresent(results, "ヱヴァンゲリヲン新劇場版");
        } else if (normalized.contains("jojo") || groupName.contains("乔乔") || groupName.contains("JOJO")) {
            addKeywordIfPresent(results, "ジョジョの奇妙な冒険");
            addKeywordIfPresent(results, "ジョジョの奇妙な冒険 スターダストクルセイダース");
            addKeywordIfPresent(results, "ジョジョの奇妙な冒険 ダイヤモンドは砕けない");
        }
        return results;
    }

    private List<String> getKnownTitleAliases(String animeName) {
        return AnimeCandidateAliases.searchNames(animeName);
    }

    private String toSimplifiedChineseTitle(String value) {
        if (isBlank(value)) {
            return "";
        }
        return value
                .replace("學園", "学园")
                .replace("校園", "校园")
                .replace("同好會", "同好会")
                .replace("養成", "养成")
                .replace("天氣", "天气")
                .replace("孤獨", "孤独")
                .replace("搖滾", "摇滚")
                .replace("莉可麗絲", "莉可丽丝")
                .replace("命運", "命运")
                .replace("物語", "物语")
                .replace("戰士", "战士")
                .trim();
    }

    private String toTraditionalChineseTitle(String value) {
        if (isBlank(value)) {
            return "";
        }
        return value
                .replace("学园", "學園")
                .replace("校园", "校園")
                .replace("偶像", "偶像")
                .replace("同好会", "同好會")
                .replace("女主", "女主")
                .replace("养成", "養成")
                .replace("方法", "方法")
                .replace("天气", "天氣")
                .replace("名字", "名字")
                .replace("孤独", "孤獨")
                .replace("摇滚", "搖滾")
                .replace("莉可丽丝", "莉可麗絲")
                .replace("命运", "命運")
                .replace("物语", "物語")
                .replace("战士", "戰士")
                .trim();
    }

    private boolean canDirectConfirmAnimeResult(@Nullable ParsedResult parsedResult) {
        if (parsedResult == null || parsedResult.animeNames == null || parsedResult.animeNames.isEmpty()) {
            return false;
        }
        return hasReliableAnimeLocation(parsedResult);
    }

    private boolean hasReliableAnimeLocation(@Nullable ParsedResult parsedResult) {
        if (parsedResult == null) {
            return false;
        }
        return !isBlank(parsedResult.locationName)
                && !containsUncertainText(parsedResult.locationName)
                && (parsedResult.confidence < 0 || parsedResult.confidence >= 0.75);
    }

    private void selectAnimeCandidateAsCurrentResult(String animeName, ParsedResult parsedResult) {
        candidateInteractionStarted = true;
        if (isBlank(animeName) || parsedResult == null) {
            showToast("当前候选结果不完整");
            return;
        }
        runSafelyOnUiThread(() -> {
            updateLoadingState(false, true);
            switchResultMode(ResultMode.OVERSEAS);
            cardResult.setVisibility(View.VISIBLE);
            clearAnimeCandidateViews();
            clearSpotCandidateViews();
            clearSpotCandidateContext();
            allowManualAnimeRematch = true;
            updateManualAnimeRematchVisibility();

            String locationDisplayName = chooseFirstNonBlank(parsedResult.locationName, "地点待确认");
            String descriptionText = chooseFirstNonBlank(
                    parsedResult.summary,
                    "AI 已识别出作品和地点线索，请确认当前结果后保存打卡。"
            );
            chipResultState.setText("AI 已识别");
            chipConfidence.setText(buildResultQualityLabel(parsedResult, "待确认"));
            tvAnimeTitle.setText(animeName);
            tvLocationName.setVisibility(View.VISIBLE);
            bindLocationMapEntry(locationDisplayName, locationDisplayName + " \uD83D\uDCCD(点击导航)");
            tvResultSummary.setText(descriptionText);
            if (tvDesc != null) {
                tvDesc.setVisibility(View.VISIBLE);
                tvDesc.setText(joinLines(
                        "你已选定作品；如果当前地点正确，请点击“确定此结果”。",
                        buildResultGuidance(parsedResult, false, false)
                ));
            }
            tvReferenceLabel.setVisibility(View.GONE);
            if (ivResultReference != null) {
                setReferenceImageVisibility(View.GONE);
            }
            lastAnitabiReferenceSubjectId = -1;
            currentCandidateNames = new ArrayList<>();
            currentCandidateNames.add(animeName);
            currentCandidateIndex = 0;
            currentCandidateLocation = locationDisplayName;
            currentCandidateDesc = descriptionText;
            updateCurrentResultSnapshot(animeName, locationDisplayName, descriptionText, null);
            resetWorkInfoDisplayState();
            showWorkInfoSection(buildBasicWorkInfoText(animeName));
            markAnimeResultPendingConfirmation();
            updateNextOptionButtonState();
            updateNavigateButtonState();
            updateQuickFillDetectedWorkChip();
            requestWorkInfoForCurrentResult(animeName, activeSearchGeneration);
            scheduleResultContentStagger();
            scrollToView(cardResult);
        });
    }

    private void requestWorkInfoForCurrentResult(String animeName, int searchGeneration) {
        if (isBlank(animeName) || anitabiApiClient == null) {
            return;
        }
        resetWorkInfoDisplayState();
        List<String> searchNames = limitWorkInfoSearchNames(buildWorkInfoSearchNames(animeName));
        Log.d(DEBUG_TAG, "work info request: displayAnimeName=" + animeName
                + ", searchNames=" + searchNames
                + ", generation=" + searchGeneration);
        runSafelyOnUiThread(() -> {
            if (!isStaleSearch(searchGeneration) && currentResultMode == ResultMode.OVERSEAS) {
                if (!showCachedWorkInfoIfAvailable(
                        animeName,
                        searchGeneration,
                        "资料状态：已使用本地缓存，正在后台刷新 Bangumi。",
                        false
                )) {
                    showWorkInfoSection(
                            buildWorkInfoLoadingText(animeName),
                            WORK_INFO_PRIORITY_LOADING,
                            "bangumi-loading"
                    );
                }
            }
        });
        requestManagementThemeInfoForWork(animeName, searchGeneration);
        requestManagementAssistWorkInfoForWork(animeName, searchGeneration);
        scheduleWorkInfoFallback(animeName, searchGeneration);
        AnimeCandidateGroups.Work work = AnimeCandidateGroups.find(
                lastParsedResult != null ? lastParsedResult.animeCandidates : null, animeName);
        if (work.bangumiSubjectId > 0) {
            AnitabiApiClient.BangumiLiteResponse subject = new AnitabiApiClient.BangumiLiteResponse();
            subject.setId(String.valueOf(work.bangumiSubjectId));
            subject.setTitle(work.nameJa);
            subject.setCn(work.nameCn);
            requestWorkSubjectInfoForCurrentResult(animeName, subject, work.bangumiSubjectId, searchGeneration);
        } else {
            requestWorkInfoBySearchNames(animeName, searchNames, 0, searchGeneration);
        }
    }

    private List<String> limitWorkInfoSearchNames(List<String> searchNames) {
        if (searchNames == null || searchNames.size() <= MAX_WORK_INFO_SEARCH_NAMES) {
            return searchNames;
        }
        return new ArrayList<>(searchNames.subList(0, MAX_WORK_INFO_SEARCH_NAMES));
    }

    private void scheduleWorkInfoFallback(String animeName, int searchGeneration) {
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (isStaleSearch(searchGeneration)
                    || currentResultMode != ResultMode.OVERSEAS
                    || !isWorkInfoStillLoading(animeName)) {
                return;
            }
            Log.d(DEBUG_TAG, "workInfo fallback timeout: displayAnimeName=" + animeName
                    + ", generation=" + searchGeneration);
            if (!showCachedWorkInfoIfAvailable(
                    animeName,
                    searchGeneration,
                    "资料状态：Bangumi 暂不可达，已使用本地缓存。",
                    true
            )) {
                showWorkInfoSection(
                        buildWorkInfoUnavailableText(animeName),
                        WORK_INFO_PRIORITY_UNAVAILABLE,
                        "bangumi-timeout"
                );
                requestFallbackWorkCover(animeName, searchGeneration);
            }
        }, WORK_INFO_FALLBACK_TIMEOUT_MS);
    }

    private boolean isWorkInfoStillLoading(String animeName) {
        if (tvWorkInfo == null || isBlank(animeName)) {
            return false;
        }
        CharSequence text = tvWorkInfo.getText();
        if (text == null) {
            return false;
        }
        String value = text.toString();
        return value.contains(animeName)
                && value.contains("Bangumi")
                && (value.contains("正在") || value.contains("获取"));
    }

    private void requestWorkInfoBySearchNames(
            String originalAnimeName,
            List<String> searchNames,
            int searchIndex,
            int searchGeneration
    ) {
        if (isStaleSearch(searchGeneration) || isBlank(originalAnimeName) || anitabiApiClient == null) {
            return;
        }
        if (searchNames == null || searchIndex >= searchNames.size()) {
            runSafelyOnUiThread(() -> {
                if (!isStaleSearch(searchGeneration)
                        && currentResultMode == ResultMode.OVERSEAS
                        && (isSameWorkTitleForCurrentResult(currentAnimeName, originalAnimeName)
                        || isSameWorkTitleForCurrentResult(confirmedAnimeName, originalAnimeName))) {
                    Log.d(DEBUG_TAG, "workInfo failedReason=all search names exhausted, displayAnimeName=" + originalAnimeName);
                    if (!showCachedWorkInfoIfAvailable(
                            originalAnimeName,
                            searchGeneration,
                            "资料状态：未匹配到新的 Bangumi 结果，已使用本地缓存。",
                            true
                    )) {
                        showWorkInfoSection(
                                buildWorkInfoUnavailableText(originalAnimeName),
                                WORK_INFO_PRIORITY_UNAVAILABLE,
                                "bangumi-exhausted"
                        );
                    }
                }
            });
            requestManagementThemeInfoForWork(originalAnimeName, searchGeneration);
            requestFallbackWorkCover(originalAnimeName, searchGeneration);
            return;
        }
        String searchName = searchNames.get(searchIndex);
        if (isBlank(searchName)) {
            requestWorkInfoBySearchNames(originalAnimeName, searchNames, searchIndex + 1, searchGeneration);
            return;
        }
        Log.d(DEBUG_TAG, "work info search: displayAnimeName=" + originalAnimeName
                + ", searchIndex=" + searchIndex
                + ", searchName=" + searchName
                + ", generation=" + searchGeneration);
        anitabiApiClient.searchBangumiWorkInfoByName(searchName, new AnitabiApiClient.ApiCallback<AnitabiApiClient.BangumiLiteResponse>() {
            @Override
            public void onSuccess(AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse) {
                if (isStaleSearch(searchGeneration) || bangumiLiteResponse == null) {
                    Log.d(DEBUG_TAG, "work info result skipped: displayAnimeName=" + originalAnimeName
                            + ", searchName=" + searchName
                            + ", stale=" + isStaleSearch(searchGeneration));
                    return;
                }
                int subjectId = parseIntSafely(bangumiLiteResponse.getId());
                Log.d(DEBUG_TAG, "workInfo selectedSubjectId=" + subjectId
                        + ", displayAnimeName=" + originalAnimeName
                        + ", searchName=" + searchName
                        + ", selectedName=" + bangumiLiteResponse.getSubjectName()
                        + ", selectedNameCn=" + bangumiLiteResponse.getSubjectNameCn()
                        + ", hasDetailedWorkInfo=" + hasDetailedWorkInfo(bangumiLiteResponse)
                        + ", workImageUrl=" + getBangumiWorkImageUrl(bangumiLiteResponse));
                if (!hasDetailedWorkInfo(bangumiLiteResponse)
                        && tryNextWorkInfoSearch(originalAnimeName, searchNames, searchIndex + 1, searchGeneration)) {
                    return;
                }
                applyWorkInfoToCurrentResult(originalAnimeName, searchName, subjectId, bangumiLiteResponse, searchGeneration);
                if (!hasDetailedWorkInfo(bangumiLiteResponse)) {
                    requestManagementThemeInfoForWork(originalAnimeName, searchGeneration);
                }
            }

            @Override
            public void onFailure(Exception e) {
                Log.d(DEBUG_TAG, "workInfo failedReason=search unavailable, displayAnimeName="
                        + originalAnimeName
                        + ", searchName=" + searchName
                        + ", reason=" + safeMessage(e, "unknown"));
                requestWorkInfoBySearchNames(originalAnimeName, searchNames, searchIndex + 1, searchGeneration);
            }
        });
    }

    private void requestManagementThemeInfoForWork(String animeName, int searchGeneration) {
        if (tourInfoApiClient == null || isBlank(animeName)) {
            return;
        }
        tourInfoApiClient.matchTheme(animeName, getCurrentManagementAuthToken(), new TourInfoApiClient.ApiCallback<List<TourThemeMatchResult>>() {
            @Override
            public void onSuccess(List<TourThemeMatchResult> data) {
                if (isStaleSearch(searchGeneration) || data == null || data.isEmpty()) {
                    return;
                }
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    applyManagementThemeInfoToCurrentResult(data.get(0));
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                Log.d(DEBUG_TAG, "management work info skipped: " + exception.getMessage());
            }
        });
    }

    private void requestManagementAssistWorkInfoForWork(String animeName, int searchGeneration) {
        if (tourInfoApiClient == null || isBlank(animeName)) {
            return;
        }
        tourInfoApiClient.getRecognitionAssist(animeName, getCurrentManagementAppUserId(), getCurrentManagementAuthToken(), new TourInfoApiClient.ApiCallback<TourRecognitionAssistResponse>() {
            @Override
            public void onSuccess(TourRecognitionAssistResponse data) {
                if (isStaleSearch(searchGeneration)
                        || data == null
                        || data.getItems() == null
                        || data.getItems().isEmpty()) {
                    return;
                }
                TourRecognitionAssistCandidate candidate = data.getItems().get(0);
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)
                            || !shouldApplyManagementWorkInfoFallback(animeName)) {
                        return;
                    }
                    String workInfo = buildManagementAssistWorkInfoText(animeName, candidate);
                    if (!isBlank(workInfo)) {
                        Log.d(DEBUG_TAG, "management assist work info applied: displayAnimeName="
                                + animeName
                                + ", themeName=" + candidate.getThemeName()
                                + ", locationName=" + candidate.getLocationName());
                        showWorkInfoSection(workInfo, WORK_INFO_PRIORITY_MANAGEMENT, "management-assist-work-info");
                    }
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                Log.d(DEBUG_TAG, "management assist work info skipped: " + exception.getMessage());
            }
        });
    }

    private void requestWorkSubjectInfoForCurrentResult(
            String animeName,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            int subjectId,
            int searchGeneration
    ) {
        requestWorkSubjectInfoForCurrentResult(
                animeName,
                animeName,
                bangumiLiteResponse,
                subjectId,
                searchGeneration,
                null,
                -1
        );
    }

    private void requestWorkSubjectInfoForCurrentResult(
            String animeName,
            @Nullable String searchName,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            int subjectId,
            int searchGeneration,
            @Nullable List<String> searchNames,
            int nextSearchIndex
    ) {
        anitabiApiClient.getBangumiSubjectInfo(subjectId, new AnitabiApiClient.ApiCallback<AnitabiApiClient.BangumiSubjectInfo>() {
            @Override
            public void onSuccess(AnitabiApiClient.BangumiSubjectInfo subjectInfo) {
                if (isStaleSearch(searchGeneration)) {
                    return;
                }
                bangumiLiteResponse.applySubjectInfo(subjectInfo);
                Log.d(DEBUG_TAG, "work subject info loaded: displayAnimeName=" + animeName
                        + ", searchName=" + searchName
                        + ", subjectId=" + subjectId
                        + ", selectedName=" + bangumiLiteResponse.getSubjectName()
                        + ", selectedNameCn=" + bangumiLiteResponse.getSubjectNameCn()
                        + ", hasDetailedWorkInfo=" + hasDetailedWorkInfo(bangumiLiteResponse)
                        + ", workImageUrl=" + getBangumiWorkImageUrl(bangumiLiteResponse));
                if (!hasDetailedWorkInfo(bangumiLiteResponse)
                        && tryNextWorkInfoSearch(animeName, searchNames, nextSearchIndex, searchGeneration)) {
                    return;
                }
                applyWorkInfoToCurrentResult(animeName, searchName, subjectId, bangumiLiteResponse, searchGeneration);
                if (!hasDetailedWorkInfo(bangumiLiteResponse)) {
                    requestManagementThemeInfoForWork(animeName, searchGeneration);
                }
            }

            @Override
            public void onFailure(Exception e) {
                if (isStaleSearch(searchGeneration)) {
                    return;
                }
                Log.d(DEBUG_TAG, "work subject info unavailable, use lite info: " + safeMessage(e, "unknown"));
                if (!hasDetailedWorkInfo(bangumiLiteResponse)
                        && tryNextWorkInfoSearch(animeName, searchNames, nextSearchIndex, searchGeneration)) {
                    return;
                }
                Log.d(DEBUG_TAG, "work subject info fallback: displayAnimeName=" + animeName
                        + ", searchName=" + searchName
                        + ", subjectId=" + subjectId
                        + ", hasDetailedWorkInfo=" + hasDetailedWorkInfo(bangumiLiteResponse)
                        + ", workImageUrl=" + getBangumiWorkImageUrl(bangumiLiteResponse));
                applyWorkInfoToCurrentResult(animeName, searchName, subjectId, bangumiLiteResponse, searchGeneration);
                if (!hasDetailedWorkInfo(bangumiLiteResponse)) {
                    requestManagementThemeInfoForWork(animeName, searchGeneration);
                }
            }
        });
    }

    private boolean tryNextWorkInfoSearch(
            String originalAnimeName,
            @Nullable List<String> searchNames,
            int nextSearchIndex,
            int searchGeneration
    ) {
        if (searchNames == null || nextSearchIndex < 0 || nextSearchIndex >= searchNames.size()) {
            return false;
        }
        requestWorkInfoBySearchNames(originalAnimeName, searchNames, nextSearchIndex, searchGeneration);
        return true;
    }

    private boolean hasDetailedWorkInfo(@Nullable AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse) {
        if (bangumiLiteResponse == null) {
            return false;
        }
        return !isBlank(bangumiLiteResponse.getSubjectSummary())
                || !isBlank(bangumiLiteResponse.getSubjectName())
                || !isBlank(bangumiLiteResponse.getSubjectNameCn())
                || !isBlank(bangumiLiteResponse.getSubjectDate())
                || (bangumiLiteResponse.getSubjectEps() != null && bangumiLiteResponse.getSubjectEps() > 0)
                || !isBlank(bangumiLiteResponse.getSubjectPlatform())
                || !isBlank(getBangumiWorkImageUrl(bangumiLiteResponse))
                || parseIntSafely(bangumiLiteResponse.getPointsLength()) > 0;
    }

    private void applyWorkInfoToCurrentResult(
            String animeName,
            @Nullable String searchName,
            int subjectId,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            int searchGeneration
    ) {
        runSafelyOnUiThread(() -> {
            String skipReason = getWorkInfoApplySkipReason(animeName, searchGeneration);
            if (!isBlank(skipReason)) {
                Log.d(DEBUG_TAG, "applyWorkInfo skipped: reason=" + skipReason
                        + ", displayAnimeName=" + animeName
                        + ", currentAnimeName=" + currentAnimeName
                        + ", searchName=" + searchName
                        + ", subjectId=" + subjectId
                        + ", generation=" + searchGeneration
                        + ", activeGeneration=" + activeSearchGeneration);
                return;
            }
            String enrichedDescription = appendWorkIntroToDescription(currentDesc, bangumiLiteResponse);
            String workImageUrl = getBangumiWorkImageUrl(bangumiLiteResponse);
            Log.d(DEBUG_TAG, "applyWorkInfo: displayAnimeName=" + animeName
                    + ", currentAnimeName=" + currentAnimeName
                    + ", searchName=" + searchName
                    + ", subjectId=" + subjectId
                    + ", selectedName=" + (bangumiLiteResponse != null ? bangumiLiteResponse.getSubjectName() : null)
                    + ", selectedNameCn=" + (bangumiLiteResponse != null ? bangumiLiteResponse.getSubjectNameCn() : null)
                    + ", hasDetailedWorkInfo=" + hasDetailedWorkInfo(bangumiLiteResponse)
                    + ", workImageUrl=" + workImageUrl);
            cacheWorkInfo(animeName, searchName, bangumiLiteResponse);
            showWorkInfoSection(
                    buildWorkInfoSectionText(animeName, bangumiLiteResponse),
                    WORK_INFO_PRIORITY_BANGUMI,
                    "bangumi-detail"
            );
            boolean showedWorkCover = showWorkCoverImage(workImageUrl);
            if (!isBlank(enrichedDescription) && !enrichedDescription.equals(currentDesc)) {
                currentDesc = enrichedDescription;
                tvResultSummary.setText(enrichedDescription);
                if (!isBlank(confirmedAnimeName) && isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName)) {
                    confirmedDescription = enrichedDescription;
                }
            }
            if (showedWorkCover && canStoreWorkCover()) {
                currentReferenceUrl = workImageUrl;
                if (!isBlank(confirmedAnimeName) && isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName)) {
                    confirmedReferenceUrl = workImageUrl;
                }
            } else if (!showedWorkCover) {
                requestFallbackWorkCover(animeName, searchName, searchGeneration);
            }
            if (subjectId > 0 && currentSceneReference == null && currentResultMode == ResultMode.OVERSEAS) {
                requestAnitabiSceneReferenceForSelectedWork(animeName, subjectId, bangumiLiteResponse, searchGeneration);
            }
        });
    }

    private void requestAnitabiSceneReferenceForSelectedWork(
            String animeName,
            int subjectId,
            @Nullable AnitabiApiClient.BangumiLiteResponse workInfo,
            int searchGeneration
    ) {
        if (anitabiApiClient == null || subjectId <= 0 || isStaleSearch(searchGeneration)) {
            return;
        }
        if (lastAnitabiReferenceGeneration == searchGeneration
                && lastAnitabiReferenceSubjectId == subjectId) {
            return;
        }
        lastAnitabiReferenceGeneration = searchGeneration;
        lastAnitabiReferenceSubjectId = subjectId;
        Log.d(DEBUG_TAG, "requesting Anitabi scene reference for selected work: animeName="
                + animeName + ", subjectId=" + subjectId + ", generation=" + searchGeneration);
        anitabiApiClient.getPointsDetail(subjectId, true, new AnitabiApiClient.ApiCallback<List<AnitabiApiClient.PointDetail>>() {
            @Override
            public void onSuccess(List<AnitabiApiClient.PointDetail> pointDetails) {
                runSafelyOnUiThread(() -> {
                    if (!isCurrentAnitabiWork(animeName, subjectId, searchGeneration)
                            || pointDetails == null || pointDetails.isEmpty()) {
                        return;
                    }
                    AnitabiApiClient.BangumiLiteResponse work = workInfo != null
                            ? workInfo : new AnitabiApiClient.BangumiLiteResponse();
                    if (isBlank(work.getId())) {
                        work.setId(String.valueOf(subjectId));
                    }
                    ParsedResult matchContext = buildCurrentAnitabiMatchContext(animeName);
                    rankSpotCandidates(matchContext, work, pointDetails, searchGeneration, ranked -> {
                        if (isCurrentAnitabiWork(animeName, subjectId, searchGeneration)) {
                            applySelectedWorkPoints(animeName, matchContext, work, pointDetails, ranked);
                        }
                    });
                });
            }

            @Override
            public void onFailure(Exception e) {
                runSafelyOnUiThread(() -> {
                    if (!isCurrentAnitabiWork(animeName, subjectId, searchGeneration)) {
                        return;
                    }
                    String notice = AnitabiApiClient.pointServiceNotice(e);
                    if (notice != null) {
                        showSelectedWorkPointServiceNotice(animeName, subjectId, searchGeneration, notice);
                        return;
                    }
                    requestLiteSceneForSelectedWork(animeName, subjectId, searchGeneration);
                });
            }
        });
    }

    private boolean isCurrentAnitabiWork(String animeName, int subjectId, int searchGeneration) {
        return !isStaleSearch(searchGeneration) && currentResultMode == ResultMode.OVERSEAS
                && lastAnitabiReferenceGeneration == searchGeneration
                && lastAnitabiReferenceSubjectId == subjectId
                && (isSameWorkTitleForCurrentResult(currentAnimeName, animeName)
                || isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName));
    }

    private void applySelectedWorkPoints(
            String animeName, ParsedResult matchContext, AnitabiApiClient.BangumiLiteResponse work,
            List<AnitabiApiClient.PointDetail> points, RankedSpots ranked
    ) {
        SceneReference bestScene = ranked.scene;
        if (bestScene != null && currentSceneReference == null) {
            showSceneReference(bestScene);
            appendSameLocationClueToCommentary(bestScene, ranked.candidates.size());
            currentReferenceUrl = bestScene.imageUrl;
            if (isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName)) {
                confirmedReferenceUrl = bestScene.imageUrl;
            }
        }
        if (!ranked.candidates.isEmpty()) {
            currentSpotCandidateParsedResult = matchContext;
            currentSpotCandidateBangumiLiteResponse = work;
            currentSpotCandidatePointDetails = points;
            hasSpotCandidateOptions = true;
            currentSpotCandidateCount = ranked.candidates.size();
            renderSpotCandidateList(matchContext, work, ranked.candidates, points.size());
            setSpotCandidateListExpanded(false);
        }
    }

    private void requestLiteSceneForSelectedWork(String animeName, int subjectId, int searchGeneration) {
        anitabiApiClient.getBangumiLite(subjectId, new AnitabiApiClient.ApiCallback<AnitabiApiClient.BangumiLiteResponse>() {
            @Override
            public void onSuccess(AnitabiApiClient.BangumiLiteResponse liteResponse) {
                runSafelyOnUiThread(() -> {
                    if (!isCurrentAnitabiWork(animeName, subjectId, searchGeneration)
                            || currentSceneReference != null || liteResponse == null) {
                        return;
                    }
                    String location = buildCurrentAnitabiMatchContext(animeName).locationName;
                    runPointMatch(searchGeneration, () -> findLiteSceneReference(liteResponse, location), scene -> {
                        if (scene == null || currentSceneReference != null
                                || !isCurrentAnitabiWork(animeName, subjectId, searchGeneration)) {
                            return;
                        }
                        showSceneReference(scene);
                        currentReferenceUrl = scene.imageUrl;
                        if (isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName)) {
                            confirmedReferenceUrl = scene.imageUrl;
                        }
                    });
                });
            }

            @Override
            public void onFailure(Exception e) {
                String notice = AnitabiApiClient.pointServiceNotice(e);
                if (notice != null) {
                    showSelectedWorkPointServiceNotice(animeName, subjectId, searchGeneration, notice);
                }
            }
        });
    }

    private void showSelectedWorkPointServiceNotice(String animeName, int subjectId, int searchGeneration, String notice) {
        runSafelyOnUiThread(() -> {
            if (!isCurrentAnitabiWork(animeName, subjectId, searchGeneration)
                    || currentSceneReference != null || tvDesc == null) return;
            String previous = tvDesc.getText().toString();
            if (!previous.contains(notice)) {
                tvDesc.setText(joinLines(previous, notice));
                tvDesc.setVisibility(View.VISIBLE);
            }
        });
    }

    private ParsedResult buildCurrentAnitabiMatchContext(String animeName) {
        if (lastParsedResult != null) {
            return lastParsedResult;
        }
        List<String> names = new ArrayList<>();
        if (!isBlank(animeName)) {
            names.add(animeName);
        }
        return new ParsedResult(
                names,
                animeName,
                chooseFirstNonBlank(currentLocation, currentCandidateLocation, ""),
                chooseFirstNonBlank(currentDesc, currentCandidateDesc, ""),
                false,
                currentVisualKeywords,
                currentSpotSearchKeywords
        );
    }

    private void requestFallbackWorkCover(String animeName, int searchGeneration) {
        requestFallbackWorkCover(animeName, animeName, searchGeneration);
    }

    private void requestFallbackWorkCover(String animeName, @Nullable String searchName, int searchGeneration) {
        if (isBlank(animeName)) {
            return;
        }
        String coverSearchName = chooseFirstNonBlank(searchName, animeName);
        String cachedCoverUrl = getCachedWorkCoverUrl(animeName);
        if (isBlank(cachedCoverUrl) && !isBlank(searchName)) {
            cachedCoverUrl = getCachedWorkCoverUrl(searchName);
        }
        if (!isBlank(cachedCoverUrl)) {
            String finalCachedCoverUrl = cachedCoverUrl;
            runSafelyOnUiThread(() -> {
                if (isStaleSearch(searchGeneration)
                        || currentResultMode != ResultMode.OVERSEAS
                        || (!isSameWorkTitleForCurrentResult(currentAnimeName, animeName)
                        && !isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName))) {
                    Log.d(DEBUG_TAG, "work cover cache skipped: displayAnimeName=" + animeName
                            + ", currentAnimeName=" + currentAnimeName
                            + ", searchName=" + coverSearchName
                            + ", stale=" + isStaleSearch(searchGeneration));
                    return;
                }
                boolean showedWorkCover = showWorkCoverImage(finalCachedCoverUrl);
                Log.d(DEBUG_TAG, "work cover cache applied: displayAnimeName=" + animeName
                        + ", searchName=" + coverSearchName
                        + ", showedWorkCover=" + showedWorkCover);
                if (showedWorkCover && canStoreWorkCover()) {
                    currentReferenceUrl = finalCachedCoverUrl;
                    if (!isBlank(confirmedAnimeName) && isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName)) {
                        confirmedReferenceUrl = finalCachedCoverUrl;
                    }
                }
            });
            return;
        }
        if (serpApiClient == null) {
            return;
        }
        Log.d(DEBUG_TAG, "work cover fallback request: displayAnimeName=" + animeName
                + ", searchName=" + coverSearchName
                + ", generation=" + searchGeneration);
        currentSerpApiSearchCount++;
        serpApiClient.fetchImageByQuery(coverSearchName + " 动画 作品 封面", new SerpApiClient.Callback() {
            @Override
            public void onSuccess(String imageUrl) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)
                            || currentResultMode != ResultMode.OVERSEAS
                            || (!isSameWorkTitleForCurrentResult(currentAnimeName, animeName)
                            && !isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName))) {
                        Log.d(DEBUG_TAG, "work cover fallback skipped: displayAnimeName=" + animeName
                                + ", currentAnimeName=" + currentAnimeName
                                + ", searchName=" + coverSearchName
                                + ", imageUrl=" + imageUrl
                                + ", stale=" + isStaleSearch(searchGeneration));
                        return;
                    }
                    captureUsageEventId(serpApiClient.getLastUsageEventId());
                    boolean showedWorkCover = showWorkCoverImage(imageUrl);
                    Log.d(DEBUG_TAG, "work cover fallback result: displayAnimeName=" + animeName
                            + ", searchName=" + coverSearchName
                            + ", hasImageUrl=" + !isBlank(imageUrl)
                            + ", showedWorkCover=" + showedWorkCover);
                    if (showedWorkCover) {
                        cacheWorkCoverUrl(animeName, coverSearchName, imageUrl);
                        if (canStoreWorkCover()) {
                            currentReferenceUrl = imageUrl;
                            if (!isBlank(confirmedAnimeName) && isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName)) {
                                confirmedReferenceUrl = imageUrl;
                            }
                        }
                    }
                });
            }

            @Override
            public void onFailure(Exception e) {
                Log.d(DEBUG_TAG, "work cover fallback unavailable: displayAnimeName=" + animeName
                        + ", searchName=" + coverSearchName
                        + ", reason=" + safeMessage(e, "unknown"));
            }
        });
    }

    private boolean showCachedWorkInfoIfAvailable(
            String animeName,
            int searchGeneration,
            @Nullable String statusText,
            boolean requestCoverIfMissing
    ) {
        if (isBlank(animeName)
                || isStaleSearch(searchGeneration)
                || currentResultMode != ResultMode.OVERSEAS
                || (!isSameWorkTitleForCurrentResult(currentAnimeName, animeName)
                && !isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName))) {
            return false;
        }
        AnitabiApiClient.BangumiLiteResponse cachedResponse = readCachedWorkInfo(animeName);
        if (cachedResponse == null) {
            return false;
        }
        Log.d(DEBUG_TAG, "workInfo cache applied: displayAnimeName=" + animeName
                + ", hasDetailedWorkInfo=" + hasDetailedWorkInfo(cachedResponse)
                + ", workImageUrl=" + getBangumiWorkImageUrl(cachedResponse));
        showWorkInfoSection(
                buildCachedWorkInfoSectionText(animeName, cachedResponse, statusText),
                WORK_INFO_PRIORITY_CACHE,
                "work-info-cache"
        );
        String workImageUrl = getBangumiWorkImageUrl(cachedResponse);
        boolean showedWorkCover = showWorkCoverImage(workImageUrl);
        if (showedWorkCover && canStoreWorkCover()) {
            currentReferenceUrl = workImageUrl;
            if (!isBlank(confirmedAnimeName) && isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName)) {
                confirmedReferenceUrl = workImageUrl;
            }
        } else if (!showedWorkCover && requestCoverIfMissing) {
            requestFallbackWorkCover(animeName, searchGeneration);
        }
        return true;
    }

    @Nullable
    private AnitabiApiClient.BangumiLiteResponse readCachedWorkInfo(String animeName) {
        JsonObject cacheObject = readCachedWorkInfoObject(animeName);
        if (cacheObject == null) {
            return null;
        }
        AnitabiApiClient.BangumiLiteResponse response = new AnitabiApiClient.BangumiLiteResponse();
        response.setId(getJsonString(cacheObject, "id"));
        response.setCn(getJsonString(cacheObject, "cn"));
        response.setTitle(getJsonString(cacheObject, "title"));
        response.setCover(getJsonString(cacheObject, "cover"));
        response.setPointsLength(getJsonString(cacheObject, "pointsLength"));
        response.setSubjectName(getJsonString(cacheObject, "subjectName"));
        response.setSubjectNameCn(getJsonString(cacheObject, "subjectNameCn"));
        response.setSubjectSummary(getJsonString(cacheObject, "subjectSummary"));
        response.setSubjectDate(getJsonString(cacheObject, "subjectDate"));
        response.setSubjectPlatform(getJsonString(cacheObject, "subjectPlatform"));
        Integer eps = getJsonInteger(cacheObject, "subjectEps");
        if (eps != null) {
            response.setSubjectEps(eps);
        }
        return hasDetailedWorkInfo(response) ? response : null;
    }

    @Nullable
    private JsonObject readCachedWorkInfoObject(String animeName) {
        if (isBlank(animeName)) {
            return null;
        }
        SharedPreferences preferences = getAppSettings();
        if (preferences == null) {
            return null;
        }
        String raw = preferences.getString(getWorkInfoCacheKey(animeName), "");
        if (isBlank(raw)) {
            return null;
        }
        try {
            JsonElement element = JsonParser.parseString(raw);
            return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (Exception exception) {
            Log.d(DEBUG_TAG, "workInfo cache parse failed: displayAnimeName=" + animeName
                    + ", reason=" + safeMessage(exception, "unknown"));
            return null;
        }
    }

    private void cacheWorkInfo(
            String animeName,
            @Nullable String searchName,
            @Nullable AnitabiApiClient.BangumiLiteResponse response
    ) {
        if (response == null || !hasDetailedWorkInfo(response)) {
            return;
        }
        JsonObject cacheObject = new JsonObject();
        cacheObject.addProperty("version", WORK_INFO_CACHE_VERSION);
        cacheObject.addProperty("cachedAt", System.currentTimeMillis());
        addJsonPropertyIfNotBlank(cacheObject, "displayName", animeName);
        addJsonPropertyIfNotBlank(cacheObject, "searchName", searchName);
        addJsonPropertyIfNotBlank(cacheObject, "id", response.getId());
        addJsonPropertyIfNotBlank(cacheObject, "cn", response.getCn());
        addJsonPropertyIfNotBlank(cacheObject, "title", response.getTitle());
        addJsonPropertyIfNotBlank(cacheObject, "cover", getBangumiWorkImageUrl(response));
        addJsonPropertyIfNotBlank(cacheObject, "pointsLength", response.getPointsLength());
        addJsonPropertyIfNotBlank(cacheObject, "subjectName", response.getSubjectName());
        addJsonPropertyIfNotBlank(cacheObject, "subjectNameCn", response.getSubjectNameCn());
        addJsonPropertyIfNotBlank(cacheObject, "subjectSummary", response.getSubjectSummary());
        addJsonPropertyIfNotBlank(cacheObject, "subjectDate", response.getSubjectDate());
        addJsonPropertyIfNotBlank(cacheObject, "subjectPlatform", response.getSubjectPlatform());
        if (response.getSubjectEps() != null && response.getSubjectEps() > 0) {
            cacheObject.addProperty("subjectEps", response.getSubjectEps());
        }
        saveWorkInfoCache(cacheObject.toString(),
                animeName,
                searchName,
                response.getSubjectNameCn(),
                response.getSubjectName(),
                response.getCn(),
                response.getTitle());
    }

    private void cacheWorkCoverUrl(String animeName, @Nullable String searchName, String imageUrl) {
        if (isBlank(animeName) || isBlank(imageUrl)) {
            return;
        }
        JsonObject cacheObject = readCachedWorkInfoObject(animeName);
        if (cacheObject == null) {
            cacheObject = new JsonObject();
            cacheObject.addProperty("version", WORK_INFO_CACHE_VERSION);
            addJsonPropertyIfNotBlank(cacheObject, "displayName", animeName);
            addJsonPropertyIfNotBlank(cacheObject, "searchName", searchName);
            addJsonPropertyIfNotBlank(cacheObject, "subjectNameCn", animeName);
        }
        cacheObject.addProperty("cachedAt", System.currentTimeMillis());
        addJsonPropertyIfNotBlank(cacheObject, "cover", imageUrl);
        saveWorkInfoCache(cacheObject.toString(), animeName, searchName, getJsonString(cacheObject, "subjectNameCn"));
    }

    private void cacheBasicWorkInfoFromManagement(
            String animeName,
            @Nullable String themeType,
            @Nullable String description,
            @Nullable String coverUrl
    ) {
        if (isBlank(animeName)
                || (isBlank(themeType) && isBlank(description) && isBlank(coverUrl))) {
            return;
        }
        AnitabiApiClient.BangumiLiteResponse response = new AnitabiApiClient.BangumiLiteResponse();
        response.setCn(animeName);
        response.setSubjectNameCn(animeName);
        response.setSubjectPlatform(themeType);
        response.setSubjectSummary(description);
        response.setCover(coverUrl);
        cacheWorkInfo(animeName, animeName, response);
    }

    @Nullable
    private String getCachedWorkCoverUrl(String animeName) {
        AnitabiApiClient.BangumiLiteResponse cachedResponse = readCachedWorkInfo(animeName);
        return cachedResponse == null ? null : getBangumiWorkImageUrl(cachedResponse);
    }

    private void saveWorkInfoCache(String json, String... names) {
        if (isBlank(json) || names == null) {
            return;
        }
        SharedPreferences preferences = getAppSettings();
        if (preferences == null) {
            return;
        }
        SharedPreferences.Editor editor = preferences.edit();
        Set<String> savedKeys = new HashSet<>();
        for (String name : names) {
            String key = getWorkInfoCacheKey(name);
            if (!isBlank(key) && savedKeys.add(key)) {
                editor.putString(key, json);
            }
        }
        editor.apply();
    }

    private SharedPreferences getAppSettings() {
        if (appSettings == null) {
            appSettings = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        }
        return appSettings;
    }

    private String getWorkInfoCacheKey(String animeName) {
        String normalized = normalizeWorkTitleForCurrentResult(animeName);
        if (isBlank(normalized) && !isBlank(animeName)) {
            normalized = animeName.trim().toLowerCase(Locale.ROOT);
        }
        return isBlank(normalized) ? "" : PREF_WORK_INFO_CACHE_PREFIX + normalized;
    }

    private void addJsonPropertyIfNotBlank(JsonObject jsonObject, String key, String value) {
        if (jsonObject != null && !isBlank(key) && !isBlank(value)) {
            jsonObject.addProperty(key, value.trim());
        }
    }

    @Nullable
    private Integer getJsonInteger(JsonObject jsonObject, String key) {
        if (jsonObject == null || key == null || !jsonObject.has(key) || jsonObject.get(key).isJsonNull()) {
            return null;
        }
        try {
            return jsonObject.get(key).getAsInt();
        } catch (Exception ignored) {
            int parsed = parseIntSafely(getJsonString(jsonObject, key));
            return parsed > 0 ? parsed : null;
        }
    }

    private String getWorkInfoApplySkipReason(String displayAnimeName, int searchGeneration) {
        if (isStaleSearch(searchGeneration)) {
            return "stale search";
        }
        if (currentResultMode != ResultMode.OVERSEAS) {
            return "result mode is " + currentResultMode;
        }
        if (isBlank(currentAnimeName)) {
            return "current anime name is blank";
        }
        if (!isSameWorkTitleForCurrentResult(currentAnimeName, displayAnimeName)
                && !isSameWorkTitleForCurrentResult(confirmedAnimeName, displayAnimeName)) {
            return "display name no longer current";
        }
        return "";
    }

    private boolean isSameWorkTitleForCurrentResult(@Nullable String currentName, @Nullable String expectedName) {
        if (isBlank(currentName) || isBlank(expectedName)) {
            return false;
        }
        if (currentName.equals(expectedName)) {
            return true;
        }
        String normalizedCurrent = normalizeWorkTitleForCurrentResult(currentName);
        String normalizedExpected = normalizeWorkTitleForCurrentResult(expectedName);
        return !isBlank(normalizedCurrent) && normalizedCurrent.equals(normalizedExpected);
    }

    private String normalizeWorkTitleForCurrentResult(String value) {
        if (value == null) {
            return "";
        }
        return value
                .toLowerCase(Locale.ROOT)
                .replace("學園", "学园")
                .replace("校园", "学园")
                .replace("同好會", "同好会")
                .replace("！", "!")
                .replace("　", "")
                .replaceAll("[\\s\\p{Punct}《》「」『』【】（）()\\[\\]·・]+", "")
                .trim();
    }

    private String safeMessage(Exception exception, String fallback) {
        if (exception == null || isBlank(exception.getMessage())) {
            return fallback;
        }
        return exception.getMessage();
    }

    private void clearAnimeCandidateViews() {
        if (layoutAnimeCandidateList != null) {
            layoutAnimeCandidateList.removeAllViews();
        }
    }

    private void clearSpotCandidateViews() {
        if (layoutSpotCandidateList != null) {
            layoutSpotCandidateList.removeAllViews();
            layoutSpotCandidateList.setVisibility(View.GONE);
        }
        hasSpotCandidateOptions = false;
        spotCandidateListExpanded = false;
        currentSpotCandidateCount = 0;
        updateNextStepHint();
    }

    private void clearSpotCandidateContext() {
        cancelPointMatch();
        currentSpotCandidateParsedResult = null;
        currentSpotCandidateBangumiLiteResponse = null;
        currentSpotCandidatePointDetails = null;
    }

    private void setSpotCandidateListExpanded(boolean expanded) {
        spotCandidateListExpanded = expanded && hasSpotCandidateOptions;
        if (layoutSpotCandidateList != null) {
            layoutSpotCandidateList.setVisibility(spotCandidateListExpanded ? View.VISIBLE : View.GONE);
        }
        Log.d(DEBUG_TAG, "spotCandidateListExpanded=" + spotCandidateListExpanded);
        updateNextOptionButtonState();
        updateNextStepHint();
    }

    private void updateManualAnimeRematchVisibility() {
        if (layoutAnimeRematch == null) {
            return;
        }
        boolean showAnimeRematch = currentResultMode == ResultMode.OVERSEAS
                && allowManualAnimeRematch
                && (currentIdentifyMode == IdentifyMode.ANIME
                || (currentIdentifyMode == IdentifyMode.AUTO
                && lastParsedResult != null
                && !lastParsedResult.isDomestic));
        layoutAnimeRematch.setVisibility(showAnimeRematch ? View.VISIBLE : View.GONE);
        if (!showAnimeRematch) {
            setAnimeRematchExpanded(false, false);
        }
        updateQuickFillDetectedWorkChip();
    }

    private void setAnimeRematchExpanded(boolean expanded, boolean animate) {
        animeRematchExpanded = expanded;
        if (animate && cardResult != null && ValueAnimator.areAnimatorsEnabled() && cardResult.isAttachedToWindow()) {
            ChangeBounds transition = new ChangeBounds();
            transition.setDuration(220L);
            TransitionManager.beginDelayedTransition(cardResult, transition);
        }
        if (layoutAnimeRematchBody != null) {
            layoutAnimeRematchBody.setVisibility(expanded ? View.VISIBLE : View.GONE);
        }
        if (ivAnimeRematchChevron != null) {
            float targetRotation = expanded ? 180f : 0f;
            ivAnimeRematchChevron.animate().cancel();
            if (animate && ValueAnimator.areAnimatorsEnabled() && ivAnimeRematchChevron.isAttachedToWindow()) {
                ivAnimeRematchChevron.animate()
                        .rotation(targetRotation)
                        .setDuration(220L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .start();
            } else {
                ivAnimeRematchChevron.setRotation(targetRotation);
            }
        }
        if (rowAnimeRematchToggle != null) {
            ViewCompat.setStateDescription(rowAnimeRematchToggle, expanded ? "已展开" : "已收起");
        }
        if (expanded) {
            updateQuickFillDetectedWorkChip();
        }
    }

    @Nullable
    private String resolveQuickFillDetectedWorkName() {
        String candidate = chooseFirstNonBlank(
                confirmedAnimeName,
                currentAnimeName,
                lastParsedResult != null ? lastParsedResult.animeTitle : null,
                lastParsedResult != null && !lastParsedResult.animeCandidates.isEmpty()
                        ? lastParsedResult.animeCandidates.get(0).preferredName()
                        : null,
                currentCandidateNames != null && !currentCandidateNames.isEmpty()
                        ? currentCandidateNames.get(0)
                        : null
        );
        if (isBlank(candidate)) {
            return null;
        }
        String trimmed = candidate.trim();
        if ("未识别到明确作品".equals(trimmed)
                || "AI 巡礼匹配结果".equals(trimmed)
                || "请选择作品后重新匹配图片".equals(trimmed)
                || "作品待确认".equals(trimmed)
                || "暂未完成匹配".equals(trimmed)
                || "正在分析图片".equals(trimmed)) {
            return null;
        }
        return trimmed;
    }

    private void updateQuickFillDetectedWorkChip() {
        if (chipQuickFillDetectedWork == null) {
            return;
        }
        String detected = resolveQuickFillDetectedWorkName();
        if (isBlank(detected)) {
            chipQuickFillDetectedWork.setVisibility(View.GONE);
        } else {
            chipQuickFillDetectedWork.setVisibility(View.VISIBLE);
            chipQuickFillDetectedWork.setText("填入当前初判名");
            chipQuickFillDetectedWork.setContentDescription("填入当前初判名：" + detected);
        }
    }

    private void copyDomesticAddressToClipboard(@Nullable View anchor) {
        String address = tvDomesticAddress != null ? tvDomesticAddress.getText().toString().trim() : "";
        if (isBlank(address) || "地址待确认".equals(address)) {
            showToast("暂无可复制的地址");
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("domestic_address", address));
            UiMotionHelper.confirm(anchor != null ? anchor : btnCopyDomesticAddress);
            showToast("已复制地址");
        }
    }

    private void renderDomesticTravelResult(ParsedResult parsedResult, boolean fromGateway) {
        runSafelyOnUiThread(() -> {
            updateLoadingState(false, true);
            switchResultMode(ResultMode.DOMESTIC);
            cardResult.setVisibility(View.VISIBLE);
            chipResultState.setText("风景旅行");
            chipConfidence.setText(buildResultQualityLabel(parsedResult, fromGateway ? "地点查询" : "AI 景点识别"));
            String locationDisplayName = getPreferredLocationDisplayName(parsedResult.locationName);
            tvAnimeTitle.setText(locationDisplayName);
            tvLocationName.setVisibility(View.GONE);
            if (tvDomesticAddress != null) {
                tvDomesticAddress.setText(chooseFirstNonBlank(
                        currentNavigationTarget != null ? currentNavigationTarget.address : null,
                        parsedResult.locationName,
                        "地址待确认"
                ));
            }
            if (tvDomesticIntro != null) {
                tvDomesticIntro.setText(buildDomesticIntroduction(parsedResult, fromGateway));
            }
            tvReferenceLabel.setVisibility(View.GONE);
            setReferenceImageVisibility(View.GONE);
            tvResultSummary.setText(parsedResult.summary != null ? parsedResult.summary : DEFAULT_RESULT_HINT);
            updateCurrentResultSnapshot(
                    locationDisplayName,
                    chooseFirstNonBlank(
                            currentNavigationTarget != null ? currentNavigationTarget.address : null,
                            locationDisplayName
                    ),
                    buildDomesticRecordDescription(parsedResult, locationDisplayName),
                    null
            );
            setConfirmedPilgrimageSelection(
                    locationDisplayName,
                    locationDisplayName,
                    chooseFirstNonBlank(
                            currentNavigationTarget != null ? currentNavigationTarget.address : null,
                            locationDisplayName
                    ),
                    buildDomesticRecordDescription(parsedResult, locationDisplayName),
                    null
            );
            updateNextOptionButtonState();
            updateNavigateButtonState();
            scheduleResultContentStagger();
        });
    }

    private void trySearchNextCandidate(int searchGeneration) {
        if (isStaleSearch(searchGeneration)) {
            return;
        }
        if (currentCandidateNames == null
                || currentCandidateNames.isEmpty()
                || currentCandidateIndex < 0
                || currentCandidateIndex >= currentCandidateNames.size()) {
            requestFallbackImage(
                    lastParsedResult != null ? lastParsedResult.animeTitle : "未知作品",
                    currentCandidateLocation,
                    currentCandidateDesc,
                    searchGeneration,
                    false
            );
            return;
        }
        String currentName = currentCandidateNames.get(currentCandidateIndex);
        anitabiApiClient.searchSubjectIdByName(currentName, new AnitabiApiClient.ApiCallback<Integer>() {
            @Override
            public void onSuccess(Integer subjectId) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    if (currentTriedSubjectIds == null) {
                        currentTriedSubjectIds = new HashSet<>();
                    }
                    if (currentTriedSubjectIds.contains(subjectId)) {
                        if (currentCandidateNames != null && currentCandidateIndex + 1 < currentCandidateNames.size()) {
                            currentCandidateIndex++;
                            updateNextOptionButtonState();
                            trySearchNextCandidate(searchGeneration);
                            return;
                        }
                        if (currentIdentifyMode == IdentifyMode.ANIME) {
                            renderNoSpotCandidates(lastParsedResult != null ? lastParsedResult : new ParsedResult(
                                    currentCandidateNames,
                                    currentName,
                                    currentCandidateLocation,
                                    currentCandidateDesc,
                                    false,
                                    currentVisualKeywords,
                                    currentSpotSearchKeywords
                            ));
                            return;
                        }
                        renderPartialSuccess(currentName, currentCandidateLocation, currentCandidateDesc);
                        return;
                    }
                    currentTriedSubjectIds.add(subjectId);
                    ParsedResult parsedResult = new ParsedResult(
                            currentCandidateNames,
                            currentName,
                            currentCandidateLocation,
                            currentCandidateDesc,
                            lastParsedResult != null && lastParsedResult.isDomestic
                    );
                    requestBangumiLite(parsedResult, subjectId, searchGeneration);
                });
            }

            @Override
            public void onFailure(Exception e) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    if (currentCandidateNames != null && currentCandidateIndex + 1 < currentCandidateNames.size()) {
                        Log.w(
                                DEBUG_TAG,
                                currentName + "搜索失败，尝试下一个:" + currentCandidateNames.get(currentCandidateIndex + 1),
                                e
                        );
                        currentCandidateIndex++;
                        updateNextOptionButtonState();
                        trySearchNextCandidate(searchGeneration);
                        return;
                    }
                    if (currentIdentifyMode == IdentifyMode.ANIME) {
                        updateLoadingState(false, true);
                        renderNoSpotCandidates(lastParsedResult != null ? lastParsedResult : new ParsedResult(
                                currentCandidateNames,
                                currentName,
                                currentCandidateLocation,
                                currentCandidateDesc,
                                false,
                                currentVisualKeywords,
                                currentSpotSearchKeywords
                        ));
                        return;
                    }
                    requestFallbackImage(
                            lastParsedResult != null ? lastParsedResult.animeTitle : currentName,
                            currentCandidateLocation,
                            currentCandidateDesc,
                            searchGeneration,
                            false
                    );
                });
            }
        });
    }

    private void requestBangumiLite(ParsedResult parsedResult, int subjectId, int searchGeneration) {
        anitabiApiClient.getBangumiLite(subjectId, new AnitabiApiClient.ApiCallback<AnitabiApiClient.BangumiLiteResponse>() {
            @Override
            public void onSuccess(AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    requestBangumiSubjectInfo(parsedResult, bangumiLiteResponse, subjectId, searchGeneration);
                });
            }

            @Override
            public void onFailure(Exception e) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    AnitabiApiClient.BangumiLiteResponse fallbackLite = new AnitabiApiClient.BangumiLiteResponse();
                    fallbackLite.setId(String.valueOf(subjectId));
                    fallbackLite.setCn(parsedResult.animeTitle);
                    String notice = AnitabiApiClient.pointServiceNotice(e);
                    if (notice != null) {
                        lastAnitabiReferenceGeneration = searchGeneration;
                        lastAnitabiReferenceSubjectId = subjectId;
                        renderNoSpotCandidates(parsedResult, fallbackLite, notice);
                        return;
                    }
                    Log.w(TAG, "Failed to get bangumi lite, continuing with subject info & points", e);
                    requestBangumiSubjectInfo(parsedResult, fallbackLite, subjectId, searchGeneration);
                });
            }
        });
    }

    private void requestBangumiSubjectInfo(
            ParsedResult parsedResult,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            int subjectId,
            int searchGeneration
    ) {
        anitabiApiClient.getBangumiSubjectInfo(subjectId, new AnitabiApiClient.ApiCallback<AnitabiApiClient.BangumiSubjectInfo>() {
            @Override
            public void onSuccess(AnitabiApiClient.BangumiSubjectInfo subjectInfo) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    bangumiLiteResponse.applySubjectInfo(subjectInfo);
                    Log.d(DEBUG_TAG, "bangumi subject info loaded for subjectId=" + subjectId);
                    requestPointsDetail(parsedResult, bangumiLiteResponse, subjectId, searchGeneration);
                });
            }

            @Override
            public void onFailure(Exception e) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    Log.w(DEBUG_TAG, "Bangumi subject info unavailable, continue with anitabi lite", e);
                    requestPointsDetail(parsedResult, bangumiLiteResponse, subjectId, searchGeneration);
                });
            }
        });
    }

    private void requestPointsDetail(
            ParsedResult parsedResult,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            int subjectId,
            int searchGeneration
    ) {
        anitabiApiClient.getPointsDetail(subjectId, true, new AnitabiApiClient.ApiCallback<List<AnitabiApiClient.PointDetail>>() {
            @Override
            public void onSuccess(List<AnitabiApiClient.PointDetail> pointDetails) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    if (pointDetails == null || pointDetails.isEmpty()) {
                        renderNoSpotCandidates(parsedResult, bangumiLiteResponse);
                        return;
                    }
                    Log.d(DEBUG_TAG, "anitabi points count = " + pointDetails.size());
                    if (currentIdentifyMode == IdentifyMode.ANIME) {
                        renderSpotCandidates(parsedResult, bangumiLiteResponse, pointDetails);
                    } else {
                        String location = chooseFirstNonBlank(parsedResult.locationName, currentCandidateLocation);
                        runPointMatch(searchGeneration, () -> chooseBestPointDetail(pointDetails, location), point -> {
                            if (point == null) {
                                renderNoSpotCandidates(parsedResult, bangumiLiteResponse);
                            } else {
                                renderResult(parsedResult, bangumiLiteResponse, point, pointDetails.size() > 1);
                            }
                        });
                    }
                });
            }

            @Override
            public void onFailure(Exception e) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    Log.e(TAG, "Failed to get points detail", e);
                    String notice = AnitabiApiClient.pointServiceNotice(e);
                    if (notice != null) {
                        lastAnitabiReferenceGeneration = searchGeneration;
                        lastAnitabiReferenceSubjectId = subjectId;
                        renderNoSpotCandidates(parsedResult, bangumiLiteResponse, notice);
                        return;
                    }
                    if (currentIdentifyMode == IdentifyMode.ANIME) {
                        updateLoadingState(false, true);
                        renderNoSpotCandidates(parsedResult, bangumiLiteResponse);
                        return;
                    }
                    String fallbackAnimeName = getCurrentCandidateName(parsedResult.animeTitle);
                    String fallbackLocation = chooseFirstNonBlank(currentCandidateLocation, parsedResult.locationName);
                    String fallbackDescription = chooseFirstNonBlank(currentCandidateDesc, parsedResult.summary);
                    requestFallbackImage(
                            fallbackAnimeName,
                            fallbackLocation,
                            fallbackDescription,
                            searchGeneration,
                            false
                    );
                });
            }
        });
    }

    private void requestFallbackImage(
            String animeName,
            String locationName,
            String description,
            int searchGeneration,
            boolean allowAdvanceToNextCandidate
    ) {
        if (isStaleSearch(searchGeneration)) {
            return;
        }
        if (serpApiClient == null) {
            handleCandidateFallbackFailure(
                    animeName,
                    locationName,
                    description,
                    null,
                    searchGeneration,
                    allowAdvanceToNextCandidate
            );
            return;
        }
        currentSerpApiSearchCount++;
        serpApiClient.fetchFallbackImage(animeName, locationName, new SerpApiClient.Callback() {
            @Override
            public void onSuccess(String imageUrl) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    captureUsageEventId(serpApiClient.getLastUsageEventId());
                    updateLoadingState(false, true);
                    renderWebSearchFallback(animeName, locationName, description, imageUrl);
                });
            }

            @Override
            public void onFailure(Exception e) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    Log.e(DEBUG_TAG, "全网搜图失败，降级为文字地图兜底", e);
                    if (allowAdvanceToNextCandidate && hasNextCandidate()) {
                        handleCandidateFallbackFailure(
                                animeName,
                                locationName,
                                description,
                                e,
                                searchGeneration,
                                true
                        );
                        return;
                    }
                    updateLoadingState(false, true);
                    renderPartialSuccess(animeName, locationName, description);
                });
            }
        });
    }

    private void handleCandidateFallbackFailure(
            String animeName,
            String locationName,
            String description,
            @Nullable Exception exception,
            int searchGeneration,
            boolean allowAdvanceToNextCandidate
    ) {
        runSafelyOnUiThread(() -> {
            if (isStaleSearch(searchGeneration)) {
                return;
            }
            if (allowAdvanceToNextCandidate
                    && currentCandidateNames != null
                    && currentCandidateIndex + 1 < currentCandidateNames.size()) {
                String currentName = currentCandidateNames.get(currentCandidateIndex);
                String nextName = currentCandidateNames.get(currentCandidateIndex + 1);
                Log.w(DEBUG_TAG, currentName + "下游兜底失败，尝试下一个:" + nextName, exception);
                currentCandidateIndex++;
                updateNextOptionButtonState();
                trySearchNextCandidate(searchGeneration);
                return;
            }
            renderPartialSuccess(animeName, locationName, description);
        });
    }

    private void renderWebSearchFallback(
            String animeName,
            String locationName,
            String description,
            String imageUrl
    ) {
        runSafelyOnUiThread(() -> {
            updateLoadingState(false, true);
            switchResultMode(ResultMode.OVERSEAS);
            cardResult.setVisibility(View.VISIBLE);
            chipResultState.setText("AI 识别成功");
            chipConfidence.setText("全网智能检索");
            tvAnimeTitle.setText(animeName != null ? animeName : "未知作品");
            String locationDisplayName = getPreferredLocationDisplayName(locationName);
            tvLocationName.setVisibility(View.VISIBLE);
            bindLocationMapEntry(locationDisplayName, locationDisplayName + " \uD83D\uDCCD(点击导航)");
            tvResultSummary.setText(description != null ? description : DEFAULT_RESULT_HINT);
            showSceneReference(SceneReference.forWebImage(imageUrl, locationDisplayName));
            if (tvDesc != null) {
                tvDesc.setVisibility(View.VISIBLE);
                tvDesc.setText(buildNavigationHint("专业巡礼图库暂无截图，当前展示全网智能检索到的参考图"));
            }
            updateNextOptionButtonState();
            updateNavigateButtonState();
            updateCurrentResultSnapshot(animeName, locationDisplayName, description, imageUrl);
            setConfirmedPilgrimageSelection(
                    animeName,
                    locationDisplayName,
                    locationDisplayName,
                    description,
                    imageUrl
            );
            scheduleResultContentStagger();
        });
    }

    private void renderPartialSuccess(String animeName, String locationName, String description) {
        runSafelyOnUiThread(() -> {
            updateLoadingState(false, true);
            switchResultMode(ResultMode.OVERSEAS);
            cardResult.setVisibility(View.VISIBLE);
            chipResultState.setText("AI 识别成功");
            chipConfidence.setText("暂无原片截图");
            tvAnimeTitle.setText(animeName != null ? animeName : "未知作品");
            String safeLocationName = getPreferredLocationDisplayName(locationName);
            tvLocationName.setVisibility(View.VISIBLE);
            bindLocationMapEntry(safeLocationName, safeLocationName + " \uD83D\uDCCD(点击导航)");
            tvResultSummary.setText(description != null ? description : DEFAULT_RESULT_HINT);
            hideResultReferenceImage();
            showWorkInfoSection(buildBasicWorkInfoText(animeName));
            if (tvDesc != null) {
                tvDesc.setVisibility(View.VISIBLE);
                tvDesc.setText(buildNavigationHint("第三方巡礼数据库暂无截图，当前可直接打开地图前往现场"));
            }
            updateNextOptionButtonState();
            updateNavigateButtonState();
            updateCurrentResultSnapshot(animeName, safeLocationName, description, null);
            requestFallbackWorkCover(animeName, activeSearchGeneration);
            setConfirmedPilgrimageSelection(
                    animeName,
                    safeLocationName,
                    safeLocationName,
                    description,
                    null
            );
            scheduleResultContentStagger();
        });
    }

    private void renderResult(
            ParsedResult parsedResult,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            AnitabiApiClient.PointDetail firstPoint,
            boolean hasMultiplePoints
    ) {
        runSafelyOnUiThread(() -> {
            updateLoadingState(false, true);
            switchResultMode(ResultMode.OVERSEAS);
            cardResult.setVisibility(View.VISIBLE);

            String animeDisplayName = chooseFirstNonBlank(
                    bangumiLiteResponse.getCn(),
                    bangumiLiteResponse.getTitle(),
                    parsedResult.animeTitle,
                    "AI 识别结果"
            );
            String locationDisplayName = chooseFirstNonBlank(
                    getPreferredLocationDisplayName(null),
                    firstPoint.getName(),
                    parsedResult.locationName,
                    bangumiLiteResponse.getCity(),
                    "巡礼地点待进一步确认"
            );
            if (currentIdentifyMode == IdentifyMode.ANIME) {
                animeDisplayName = chooseFirstNonBlank(getUserSelectedAnimeName(parsedResult), animeDisplayName);
            }
            String descriptionText = buildResultText(parsedResult, bangumiLiteResponse, firstPoint, hasMultiplePoints);
            String locationDisplayText = locationDisplayName + " \uD83D\uDCCD(点击导航)";
            SceneReference scene = SceneReference.forPoint(firstPoint, bangumiLiteResponse, false);
            String workImageUrl = getBangumiWorkImageUrl(bangumiLiteResponse);
            String pointImageUrl = scene != null ? scene.imageUrl : workImageUrl;

            chipResultState.setText("AI 识别成功");
            chipConfidence.setText(scene == null ? "已选择点位" : "点位分镜");
            tvAnimeTitle.setText(animeDisplayName);
            tvLocationName.setVisibility(View.VISIBLE);
            bindLocationMapEntry(locationDisplayName, locationDisplayText);
            tvResultSummary.setText(descriptionText);
            showWorkInfoSection(buildWorkInfoSectionText(animeDisplayName, bangumiLiteResponse));
            boolean showedWorkCover = showWorkCoverImage(workImageUrl);
            if (tvDesc != null) {
                tvDesc.setVisibility(View.VISIBLE);
                tvDesc.setText(buildNavigationHint(
                        buildSupplementText(parsedResult, bangumiLiteResponse, firstPoint, hasMultiplePoints)
                ));
            }

            currentCandidateLocation = locationDisplayName;
            currentCandidateDesc = descriptionText;
            updateCurrentResultSnapshot(
                    animeDisplayName,
                    locationDisplayName,
                    descriptionText,
                    pointImageUrl
            );
            setConfirmedPilgrimageSelection(
                    animeDisplayName,
                    chooseFirstNonBlank(firstPoint.getName(), locationDisplayName),
                    locationDisplayName,
                    descriptionText,
                    pointImageUrl
            );
            updateNextOptionButtonState();
            updateNavigateButtonState();

            showSceneReference(scene);
            if (!showedWorkCover && scene == null) {
                requestFallbackWorkCover(animeDisplayName, activeSearchGeneration);
            }
            scheduleResultContentStagger();
        });
    }

    private void renderSpotCandidates(
            ParsedResult parsedResult,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            List<AnitabiApiClient.PointDetail> pointDetails
    ) {
        rankSpotCandidates(parsedResult, bangumiLiteResponse, pointDetails, activeSearchGeneration, ranked -> {
            List<SpotCandidate> sortedCandidates = ranked.candidates;
            if (sortedCandidates.isEmpty()) {
                renderNoSpotCandidates(parsedResult, bangumiLiteResponse);
                return;
            }
            currentSpotCandidateParsedResult = parsedResult;
            currentSpotCandidateBangumiLiteResponse = bangumiLiteResponse;
            currentSpotCandidatePointDetails = pointDetails;
            updateLoadingState(false, true);
            switchResultMode(ResultMode.OVERSEAS);
            cardResult.setVisibility(View.VISIBLE);
            hasSpotCandidateOptions = true;
            currentSpotCandidateCount = sortedCandidates.size();
            spotCandidateListExpanded = false;
            allowManualAnimeRematch = !hasSpotCandidateOptions || isLowConfidenceResult(parsedResult);
            updateManualAnimeRematchVisibility();
            chipResultState.setText("圣地巡礼");
            chipConfidence.setText(buildResultQualityLabel(parsedResult, "AI 已匹配"));
            String animeDisplayName = chooseFirstNonBlank(
                    currentIdentifyMode == IdentifyMode.ANIME ? getUserSelectedAnimeName(parsedResult) : null,
                    bangumiLiteResponse.getCn(),
                    bangumiLiteResponse.getTitle(),
                    parsedResult.animeTitle,
                    "AI 识别结果"
            );
            String locationDisplayName = chooseFirstNonBlank(parsedResult.locationName, "地点线索待确认");
            String descriptionText = chooseFirstNonBlank(
                    parsedResult.summary,
                    "AI 已结合指定作品和当前图片重新提取地点线索，请从下方其他可能的巡礼地点中确认。"
            );
            descriptionText = appendWorkIntroToDescription(descriptionText, bangumiLiteResponse);
            String workImageUrl = getBangumiWorkImageUrl(bangumiLiteResponse);
            tvAnimeTitle.setText(animeDisplayName);
            tvLocationName.setVisibility(View.VISIBLE);
            tvLocationName.setText(locationDisplayName);
            tvResultSummary.setText(descriptionText);
            showWorkInfoSection(buildWorkInfoSectionText(animeDisplayName, bangumiLiteResponse));
            boolean showedWorkCover = showWorkCoverImage(workImageUrl);
            if (tvDesc != null) {
                tvDesc.setVisibility(View.VISIBLE);
                tvDesc.setText(joinLines(
                        "基于当前图片与作品线索生成",
                        buildRematchKeywordSummary(parsedResult),
                        buildResultGuidance(parsedResult, hasSpotCandidateOptions, false)
                ));
            }
            showSceneReference(ranked.scene);
            if (!showedWorkCover) {
                requestFallbackWorkCover(animeDisplayName, activeSearchGeneration);
            }
            updateCurrentResultSnapshot(animeDisplayName, locationDisplayName, descriptionText, workImageUrl);
            setConfirmedPilgrimageSelection(
                    animeDisplayName,
                    locationDisplayName,
                    locationDisplayName,
                    descriptionText,
                    workImageUrl
            );
            appendSameLocationClueToCommentary(ranked.scene, sortedCandidates.size());
            renderSpotCandidateList(parsedResult, bangumiLiteResponse, sortedCandidates, pointDetails.size());
            setSpotCandidateListExpanded(false);
            updateNavigateButtonState();
            updateNextStepHint();
            updateQuickFillDetectedWorkChip();
            scheduleResultContentStagger();
        });
    }

    private void renderNoSpotCandidates(ParsedResult parsedResult) {
        renderNoSpotCandidates(parsedResult, null);
    }

    private void renderNoSpotCandidates(
            ParsedResult parsedResult,
            @Nullable AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse
    ) {
        renderNoSpotCandidates(parsedResult, bangumiLiteResponse, null);
    }

    private void renderNoSpotCandidates(
            ParsedResult parsedResult,
            @Nullable AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            @Nullable String lookupNotice
    ) {
        runSafelyOnUiThread(() -> {
            clearSpotCandidateContext();
            if (bangumiLiteResponse != null && bangumiLiteResponse.getLitePoints() != null
                    && !bangumiLiteResponse.getLitePoints().isEmpty()) {
                runPointMatch(activeSearchGeneration,
                        () -> findLiteSceneReference(bangumiLiteResponse, parsedResult.locationName),
                        scene -> applyNoSpotResult(parsedResult, bangumiLiteResponse, lookupNotice, scene));
                return;
            }
            applyNoSpotResult(parsedResult, bangumiLiteResponse, lookupNotice, null);
        });
    }

    private void applyNoSpotResult(
            ParsedResult parsedResult,
            @Nullable AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            @Nullable String lookupNotice,
            @Nullable SceneReference scene
    ) {
        updateLoadingState(false, true);
        switchResultMode(ResultMode.OVERSEAS);
        cardResult.setVisibility(View.VISIBLE);
        allowManualAnimeRematch = true;
        updateManualAnimeRematchVisibility();
        boolean canConfirmAiResult = hasReliableAnimeLocation(parsedResult)
                || (!isBlank(parsedResult.animeTitle) && !isBlank(parsedResult.locationName));
        chipResultState.setText(canConfirmAiResult ? "AI 已识别，待确认地点" : "需要补充地点线索");
        chipConfidence.setText(buildResultQualityLabel(parsedResult, canConfirmAiResult ? "待确认" : "需要补充作品名"));
        String animeDisplayName = chooseFirstNonBlank(parsedResult.animeTitle, getCurrentCandidateName("作品待确认"));
        String locationDisplayName = chooseFirstNonBlank(parsedResult.locationName, "地点待确认");
        String descriptionText = canConfirmAiResult
                ? chooseFirstNonBlank(parsedResult.summary, "AI 已识别出作品和地点线索，请确认当前结果后保存打卡。")
                : chooseFirstNonBlank(lookupNotice, "该作品暂未找到巡礼地点，可尝试更换作品名或补充更具体地点。");
        descriptionText = appendWorkIntroToDescription(descriptionText, bangumiLiteResponse);
        tvAnimeTitle.setText(animeDisplayName);
        tvLocationName.setVisibility(View.VISIBLE);
        if (canConfirmAiResult) {
            bindLocationMapEntry(locationDisplayName, locationDisplayName + " \uD83D\uDCCD(点击导航)");
        } else {
            tvLocationName.setText(locationDisplayName);
            clearLocationMapEntry();
        }
        tvResultSummary.setText(descriptionText);
        if (tvDesc != null) {
            tvDesc.setVisibility(View.VISIBLE);
            tvDesc.setText(joinLines(
                    lookupNotice != null ? lookupNotice : canConfirmAiResult
                            ? "点位库暂未命中，但 AI 已给出较明确结果；如果页面结果正确，请点击“确定此结果”。"
                            : "",
                    buildRematchKeywordSummary(parsedResult),
                    buildResultGuidance(parsedResult, false, !canConfirmAiResult && lookupNotice == null)
            ));
        }
        clearSpotCandidateViews();
        String workImageUrl = getBangumiWorkImageUrl(bangumiLiteResponse);
        showWorkInfoSection(buildWorkInfoSectionText(animeDisplayName, bangumiLiteResponse));
        boolean showedWorkCover = showWorkCoverImage(workImageUrl);
        showSceneReference(scene);
        updateCurrentResultSnapshot(animeDisplayName, locationDisplayName, descriptionText, workImageUrl);
        if (canConfirmAiResult) {
            requestWorkInfoForCurrentResult(animeDisplayName, activeSearchGeneration);
            if (!showedWorkCover) {
                requestFallbackWorkCover(animeDisplayName, activeSearchGeneration);
            }
            markAnimeResultPendingConfirmation();
        } else {
            clearAnimeResultPendingConfirmation();
        }
        updateNextOptionButtonState();
        updateNavigateButtonState();
        updateNextStepHint();
        updateQuickFillDetectedWorkChip();
        scheduleResultContentStagger();
    }

    private void renderSpotCandidateList(
            ParsedResult parsedResult,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            List<SpotCandidate> spotCandidates,
            int totalPointCount
    ) {
        if (layoutSpotCandidateList == null) {
            return;
        }
        layoutSpotCandidateList.removeAllViews();
        TextView titleView = createCandidateText("其他可能的巡礼地点", 15, true);
        layoutSpotCandidateList.addView(titleView);
        TextView hintView = createCandidateText("如果当前结果不准确，可以从下面选择更匹配的地点。", 13, false);
        layoutSpotCandidateList.addView(hintView);
        if (spotCandidates == null || spotCandidates.isEmpty()) {
            TextView emptyView = createCandidateText("该作品暂未找到巡礼地点，可尝试更换作品名或补充更具体地点。", 14, false);
            layoutSpotCandidateList.addView(emptyView);
            return;
        }
        int maxCount = Math.min(MAX_VISIBLE_SPOT_CANDIDATES, spotCandidates.size());
        int cardIndex = 1;
        for (int i = 0; i < maxCount; i++) {
            SpotCandidate candidate = spotCandidates.get(i);
            AnitabiApiClient.PointDetail point = candidate.pointDetail;
            if (point == null) {
                continue;
            }
            MaterialCardView cardView = createCandidateCard();
            LinearLayout content = createCandidateCardContent();
            TextView matchLabelView = createCandidateText(buildSpotMatchLabel(candidate.score), 13, true);
            if (matchLabelView.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) matchLabelView.getLayoutParams()).setMarginEnd(dp(42));
            }
            content.addView(matchLabelView);
            content.addView(createCandidateText(chooseFirstNonBlank(point.getName(), "地点名称待确认"), 15, true));

            List<String> lines = new ArrayList<>();
            int episode = parseIntSafely(point.getEp());
            if (episode > 0) {
                lines.add("集数/场景：第" + episode + "集");
            } else if (!isBlank(point.getEp())) {
                lines.add("集数/场景：" + point.getEp().trim());
            } else {
                lines.add("集数/场景：同地点待核对");
            }
            if (!isBlank(point.getMark())) {
                lines.add("点位备注：" + point.getMark().trim());
            }
            lines.add("参考图：" + (!isBlank(point.getImage()) ? "有" : "无"));
            lines.add(candidate.displayReason);
            if (showRecognitionDebugInfo) {
                lines.add(buildSpotCandidateDebugReason(candidate));
            }
            content.addView(createCandidateText(joinLines(lines), 13, false));

            MaterialButton actionButton = createCandidateActionButton("选择此地点", true);
            actionButton.setOnClickListener(view -> {
                Log.d(DEBUG_TAG, "selected spot = " + chooseFirstNonBlank(point.getName(), point.getId()));
                Log.d(DEBUG_TAG, "selected spot reason = " + candidate.reason);
                renderSelectedSpotResult(parsedResult, bangumiLiteResponse, point, totalPointCount > 1);
            });
            content.addView(actionButton);
            cardView.addView(content);
            attachCandidateIndexBadge(cardView, cardIndex++);
            layoutSpotCandidateList.addView(cardView);
        }
    }

    private void refreshSpotCandidateListWithManagementAssist(int searchGeneration) {
        // A ranking already in flight will pick up the new recommendations before applying.
        if (isStaleSearch(searchGeneration) || pointMatchTask != null
                || currentSpotCandidateParsedResult == null || currentSpotCandidateBangumiLiteResponse == null
                || currentSpotCandidatePointDetails == null) {
            return;
        }
        ParsedResult result = currentSpotCandidateParsedResult;
        AnitabiApiClient.BangumiLiteResponse work = currentSpotCandidateBangumiLiteResponse;
        List<AnitabiApiClient.PointDetail> points = currentSpotCandidatePointDetails;
        rankSpotCandidates(result, work, points, searchGeneration, ranked -> {
            if (ranked.candidates.isEmpty()) {
                return;
            }
            hasSpotCandidateOptions = true;
            currentSpotCandidateCount = ranked.candidates.size();
            renderSpotCandidateList(result, work, ranked.candidates, points.size());
            setSpotCandidateListExpanded(spotCandidateListExpanded);
        });
    }

    private void rankSpotCandidates(
            ParsedResult result, AnitabiApiClient.BangumiLiteResponse work,
            List<AnitabiApiClient.PointDetail> points, int searchGeneration, Consumer<RankedSpots> apply
    ) {
        List<TourRecognitionAssistCandidate> assist = currentManagementAssistCandidates;
        List<String> visual = currentVisualKeywords;
        List<String> locationKeywords = currentSpotSearchKeywords;
        String correctedLocation = lastManualCorrectedLocationName;
        Uri photo = selectedImageUri;
        runPointMatch(searchGeneration, () -> {
            SpotRanker ranker = new SpotRanker(assist, visual, locationKeywords, correctedLocation, MainMediaBitmapHelper.getGpsFromUri(this, photo));
            SceneMatch match=SceneMatch.forWork(this,work==null?null:work.getId(),result.locationName);
            List<SpotCandidate> candidates = ranker.rank(result, points, match);
            return new RankedSpots(candidates, findMatchingSceneReference(candidates, work, match));
        }, ranked -> {
            if (ranked != null && assist != currentManagementAssistCandidates) {
                rankSpotCandidates(result, work, points, searchGeneration, apply);
                return;
            }
            apply.accept(ranked != null ? ranked : new RankedSpots(Collections.emptyList(), null));
        });
    }

    private <T> void runPointMatch(int searchGeneration, Supplier<T> match, Consumer<T> apply) {
        if (isStaleSearch(searchGeneration) || isFinishing() || isDestroyed()) {
            return;
        }
        cancelPointMatch();
        int revision = pointMatchRevision;
        Uri photo = selectedImageUri;
        pointMatchTask = pointMatchExecutor.submit(() -> {
            T result = null;
            try {
                result = match.get();
            } catch (RuntimeException e) {
                Log.w(TAG, "Could not match pilgrimage points", e);
            }
            T matchResult = result;
            runOnUiThread(() -> {
                if (revision != pointMatchRevision) {
                    return;
                }
                pointMatchTask = null;
                if (!isStaleSearch(searchGeneration) && Objects.equals(photo, selectedImageUri)
                        && !isFinishing() && !isDestroyed()) {
                    apply.accept(matchResult);
                }
            });
        });
    }

    private void cancelPointMatch() {
        pointMatchRevision++;
        if (pointMatchTask != null) {
            pointMatchTask.cancel(true);
            pointMatchTask = null;
        }
    }

    private String getBangumiWorkImageUrl(@Nullable AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse) {
        if (bangumiLiteResponse == null) {
            return "";
        }
        return AnitabiApiClient.getHighResImageUrl(bangumiLiteResponse.getCover());
    }

    private boolean canStoreWorkCover() {
        return currentSceneReference == null || currentSceneReference.candidate;
    }

    @Nullable
    private SceneReference findMatchingSceneReference(
            List<SpotCandidate> candidates, AnitabiApiClient.BangumiLiteResponse work, SceneMatch match) {
        SceneReference best=null;
        int top=0;
        for (SpotCandidate candidate : candidates) {
            if (Thread.currentThread().isInterrupted()) return null;
            AnitabiApiClient.PointDetail point = candidate.pointDetail;
            int score=candidate.sceneScore >= 0 ? candidate.sceneScore : match.score(point.getId(),point.getName(),point.getCn(),point.getMark(),point.getEp());
            if(score<=top)continue;
            SceneReference scene = SceneReference.forPoint(point, work, true);
            if(scene!=null){best=scene;top=score;}
            if(top==2)break;
        }
        return best;
    }

    @Nullable
    private SceneReference findLiteSceneReference(@Nullable AnitabiApiClient.BangumiLiteResponse work, String location) {
        if (work == null || work.getLitePoints() == null) return null;
        SceneMatch match=SceneMatch.forWork(this,work.getId(),location);
        SceneReference best=null;
        int top=0;
        for (AnitabiApiClient.LitePoint point : work.getLitePoints()) {
            if (Thread.currentThread().isInterrupted()) return null;
            if(point==null)continue;
            int score=match.score(point.getId(),point.getName(),point.getCn(),point.getMark(),point.getEp());
            if(score<=top)continue;
            SceneReference scene=SceneReference.forLitePoint(point,work,true);
            if(scene!=null){best=scene;top=score;}
            if(top==2)break;
        }
        return best;
    }

    private void showSceneReference(@Nullable SceneReference scene) {
        if (scene == null) {
            hideResultReferenceImage();
            return;
        }
        currentSceneReference = scene;
        tvReferenceLabel.setText(sceneReferenceLabel(scene));
        tvReferenceLabel.setVisibility(View.VISIBLE);
        TextView frameBadge = findViewById(R.id.tvReferenceFrameBadge);
        frameBadge.setText(scene.pointFrame ? R.string.scene_point_frame : R.string.scene_web_reference);
        TextView details = findViewById(R.id.tvReferencePointDetails);
        String pointDetails = sceneDetails(scene);
        details.setText(pointDetails);
        details.setVisibility(scene.pointFrame && !isBlank(pointDetails) ? View.VISIBLE : View.GONE);
        bindSceneSource(findViewById(R.id.tvReferenceSource), scene);
        setReferenceImageVisibility(View.VISIBLE);
        Glide.with(this)
                .load(scene.imageUrl)
                .fitCenter()
                .into(ivResultReference);
    }

    private int sceneReferenceLabel(SceneReference scene) {
        if (scene.candidate) {
            return R.string.scene_candidate_frame;
        }
        return scene.pointFrame ? R.string.scene_point_frame : R.string.scene_web_reference;
    }

    private String sceneDetails(SceneReference scene) {
        List<String> details = new ArrayList<>();
        if (!isBlank(scene.location)) {
            details.add(scene.location);
        }
        if (parseIntSafely(scene.episode) > 0) {
            details.add(getString(R.string.scene_frame_episode, scene.episode));
        } else if (!isBlank(scene.episode)) {
            details.add(scene.episode.trim());
        }
        int seconds = parseIntSafely(scene.seconds);
        if (seconds > 0) {
            details.add(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60));
        }
        if (!isBlank(scene.note)) {
            details.add(scene.note.trim());
        }
        return joinWithSeparator(details, " · ");
    }

    private void appendSameLocationClueToCommentary(@Nullable SceneReference scene, int totalSpots) {
        if (scene == null || !scene.pointFrame || tvResultSummary == null) {
            return;
        }
        String detailText = sceneDetails(scene);
        if (isBlank(detailText)) {
            return;
        }
        String existing = currentDesc != null ? currentDesc : tvResultSummary.getText().toString();
        if (existing.contains("同地点参考分镜：")) {
            return;
        }
        StringBuilder clue = new StringBuilder();
        clue.append("同地点参考分镜：").append(detailText);
        if (totalSpots > 1) {
            clue.append("（可点“查看其他候选”浏览该作品的其他地点或机位）");
        }
        String merged = isBlank(existing) ? clue.toString() : existing + "\n\n" + clue;
        currentDesc = merged;
        tvResultSummary.setText(merged);
        if (!isBlank(confirmedAnimeName)) {
            confirmedDescription = merged;
        }
    }

    private void bindSceneSource(TextView view, SceneReference scene) {
        view.setVisibility(scene.source != null ? View.VISIBLE : View.GONE);
        view.setText(scene.source != null ? getString(R.string.scene_frame_source, scene.source) : "");
        view.setOnClickListener(scene.sourceUrl == null ? null : clicked -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(scene.sourceUrl)));
            } catch (android.content.ActivityNotFoundException e) {
                showToast(getString(R.string.scene_frame_source_unavailable));
            }
        });
    }

    private void hideResultReferenceImage() {
        if (tvReferenceLabel != null) {
            tvReferenceLabel.setText(getString(R.string.label_reference_frame));
            tvReferenceLabel.setVisibility(View.GONE);
        }
        if (ivResultReference != null) {
            setReferenceImageVisibility(View.GONE);
        }
    }

    private void showWorkInfoSection(String workInfoText) {
        showWorkInfoSection(workInfoText, inferWorkInfoPriority(workInfoText), "auto");
    }

    private void showWorkInfoSection(String workInfoText, int priority, String source) {
        if (layoutWorkInfo == null || tvWorkInfo == null || isBlank(workInfoText)) {
            return;
        }
        int safePriority = Math.max(WORK_INFO_PRIORITY_UNAVAILABLE, priority);
        if (currentWorkInfoPriority > safePriority) {
            Log.d(DEBUG_TAG, "workInfo display skipped: source=" + source
                    + ", incomingPriority=" + safePriority
                    + ", currentPriority=" + currentWorkInfoPriority
                    + ", reason=avoid downgrade");
            return;
        }
        Log.d(DEBUG_TAG, "workInfo display applied: source=" + source
                + ", priority=" + safePriority
                + ", hasCoverVisible=" + (ivWorkCover != null && ivWorkCover.getVisibility() == View.VISIBLE)
                + ", textPreview=" + buildLogPreview(workInfoText));
        currentWorkInfoPriority = safePriority;
        tvWorkInfo.setText(workInfoText);
        layoutWorkInfo.setVisibility(currentResultMode == ResultMode.OVERSEAS ? View.VISIBLE : View.GONE);
    }

    private int inferWorkInfoPriority(String workInfoText) {
        if (isBlank(workInfoText)) {
            return WORK_INFO_PRIORITY_EMPTY;
        }
        if (workInfoText.contains("中文名：")
                || workInfoText.contains("原名：")
                || workInfoText.contains("放送日期：")
                || workInfoText.contains("集数：")) {
            return WORK_INFO_PRIORITY_BANGUMI;
        }
        if (workInfoText.contains("已使用本地缓存")) {
            return WORK_INFO_PRIORITY_CACHE;
        }
        if (workInfoText.contains("后台学习")
                || workInfoText.contains("后台候选")
                || workInfoText.contains("后台辅助")) {
            return WORK_INFO_PRIORITY_MANAGEMENT;
        }
        if (workInfoText.contains("正在从 Bangumi")) {
            return WORK_INFO_PRIORITY_LOADING;
        }
        if (workInfoText.contains("Bangumi 网络不可达")
                || workInfoText.contains("暂未连接到 Bangumi")
                || workInfoText.contains("未匹配到准确作品")) {
            return WORK_INFO_PRIORITY_UNAVAILABLE;
        }
        if (workInfoText.contains("作品名：")) {
            return WORK_INFO_PRIORITY_BASIC;
        }
        return WORK_INFO_PRIORITY_BASIC;
    }

    private String buildLogPreview(String value) {
        if (isBlank(value)) {
            return "";
        }
        String preview = value.replace('\n', ' ').trim();
        return preview.length() > 80 ? preview.substring(0, 80) + "..." : preview;
    }

    private boolean showWorkCoverImage(String imageUrl) {
        if (isBlank(imageUrl) || ivWorkCover == null || layoutWorkInfo == null) {
            Log.d(DEBUG_TAG, "work cover display skipped: imageUrlBlank=" + isBlank(imageUrl)
                    + ", hasCoverView=" + (ivWorkCover != null));
            return false;
        }
        layoutWorkInfo.setVisibility(currentResultMode == ResultMode.OVERSEAS ? View.VISIBLE : View.GONE);
        ivWorkCover.setVisibility(View.VISIBLE);
        Log.d(DEBUG_TAG, "work cover display request: imageUrl=" + imageUrl);
        Glide.with(this)
                .load(imageUrl)
                .centerCrop()
                .transition(DrawableTransitionOptions.withCrossFade(200))
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(
                            @Nullable GlideException e,
                            Object model,
                            Target<Drawable> target,
                            boolean isFirstResource
                    ) {
                        Log.d(DEBUG_TAG, "work cover display failed: imageUrl=" + imageUrl
                                + ", reason=" + (e != null ? e.getMessage() : "unknown"));
                        if (ivWorkCover != null) {
                            ivWorkCover.setVisibility(View.VISIBLE);
                        }
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(
                            Drawable resource,
                            Object model,
                            Target<Drawable> target,
                            com.bumptech.glide.load.DataSource dataSource,
                            boolean isFirstResource
                    ) {
                        Log.d(DEBUG_TAG, "work cover display loaded: imageUrl=" + imageUrl
                                + ", dataSource=" + dataSource);
                        return false;
                    }
                })
                .into(ivWorkCover);
        return true;
    }

    private void hideWorkInfoSection() {
        if (layoutWorkInfo != null) {
            layoutWorkInfo.setVisibility(View.GONE);
        }
        if (tvWorkInfo != null) {
            tvWorkInfo.setText("");
        }
        if (ivWorkCover != null) {
            ivWorkCover.setVisibility(View.GONE);
            ivWorkCover.setImageDrawable(null);
        }
        currentWorkInfoPriority = WORK_INFO_PRIORITY_EMPTY;
    }

    private void resetWorkInfoDisplayState() {
        currentWorkInfoPriority = WORK_INFO_PRIORITY_EMPTY;
    }

    private void showBackendCostSection(String costText) {
        if (layoutBackendCost == null || tvBackendCost == null || isBlank(costText)) {
            Log.d(DEBUG_TAG, "backend cost display skipped: hasLayout=" + (layoutBackendCost != null)
                    + ", hasTextView=" + (tvBackendCost != null)
                    + ", blankText=" + isBlank(costText));
            return;
        }
        Log.d(DEBUG_TAG, "backend cost display applied: " + buildLogPreview(costText));
        tvBackendCost.setText(removeCostTitle(costText));
        layoutBackendCost.setVisibility(View.VISIBLE);
        scrollToView(layoutBackendCost);
    }

    private void hideBackendCostSection() {
        if (layoutBackendCost != null) {
            layoutBackendCost.setVisibility(View.GONE);
        }
        if (tvBackendCost != null) {
            tvBackendCost.setText("");
        }
    }

    private String removeCostTitle(String costText) {
        if (isBlank(costText)) {
            return "";
        }
        String normalized = costText.trim();
        if (normalized.startsWith("本次估算成本")) {
            return normalized.substring("本次估算成本".length()).trim();
        }
        if (normalized.startsWith("本次费用")) {
            return normalized.substring("本次费用".length()).trim();
        }
        return normalized;
    }

    private void renderSelectedSpotResult(
            ParsedResult parsedResult,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            AnitabiApiClient.PointDetail selectedPoint,
            boolean hasMultiplePoints
    ) {
        runSafelyOnUiThread(() -> {
            updateLoadingState(false, true);
            switchResultMode(ResultMode.OVERSEAS);
            clearAnimeCandidateViews();
            allowManualAnimeRematch = false;
            updateManualAnimeRematchVisibility();
            cardResult.setVisibility(View.VISIBLE);

            String animeDisplayName = chooseFirstNonBlank(
                    bangumiLiteResponse.getCn(),
                    bangumiLiteResponse.getTitle(),
                    parsedResult.animeTitle,
                    "AI 识别结果"
            );
            if (currentIdentifyMode == IdentifyMode.ANIME) {
                animeDisplayName = chooseFirstNonBlank(getUserSelectedAnimeName(parsedResult), animeDisplayName);
            }
            String locationDisplayName = chooseFirstNonBlank(
                    selectedPoint.getName(),
                    parsedResult.locationName,
                    bangumiLiteResponse.getCity(),
                    "巡礼地点待进一步确认"
            );
            String descriptionText = buildResultText(parsedResult, bangumiLiteResponse, selectedPoint, hasMultiplePoints);
            SceneReference scene = SceneReference.forPoint(selectedPoint, bangumiLiteResponse, false);
            String workImageUrl = getBangumiWorkImageUrl(bangumiLiteResponse);
            String pointImageUrl = scene != null ? scene.imageUrl : workImageUrl;

            chipResultState.setText("圣地巡礼");
            chipConfidence.setText("已选择地点");
            tvAnimeTitle.setText(animeDisplayName);
            tvLocationName.setVisibility(View.VISIBLE);
            bindLocationMapEntry(locationDisplayName, locationDisplayName + " \uD83D\uDCCD(点击导航)");
            tvResultSummary.setText(descriptionText);
            showWorkInfoSection(buildWorkInfoSectionText(animeDisplayName, bangumiLiteResponse));
            if (tvDesc != null) {
                tvDesc.setVisibility(View.VISIBLE);
                tvDesc.setText(joinLines(
                        "基于当前图片与作品线索生成",
                        buildNavigationHint(buildSupplementText(parsedResult, bangumiLiteResponse, selectedPoint, hasMultiplePoints))
                ));
            }

            currentCandidateLocation = locationDisplayName;
            currentCandidateDesc = descriptionText;
            updateCurrentResultSnapshot(animeDisplayName, locationDisplayName, descriptionText, pointImageUrl);
            setConfirmedPilgrimageSelection(
                    animeDisplayName,
                    chooseFirstNonBlank(selectedPoint.getName(), selectedPoint.getId()),
                    locationDisplayName,
                    descriptionText,
                    pointImageUrl
            );
            updateNextOptionButtonState();
            updateNavigateButtonState();
            updateNextStepHint();
            scrollToView(cardResult);

            showSceneReference(scene);
            if (scene == null && isBlank(workImageUrl)) {
                requestFallbackWorkCover(animeDisplayName, activeSearchGeneration);
            }
            scheduleResultContentStagger();
        });
    }

    private final class SpotRanker {
        private final PointLocationMatcher matcher = new PointLocationMatcher();
        private final List<TourRecognitionAssistCandidate> assistCandidates;
        private final List<String> visualKeywords;
        private final List<String> spotKeywords;
        private final String correctedLocation;
        private final double[] photoGps;

        SpotRanker(List<TourRecognitionAssistCandidate> assistCandidates, List<String> visualKeywords,
                   List<String> spotKeywords, String correctedLocation, @Nullable double[] photoGps) {
            this.assistCandidates = assistCandidates;
            this.visualKeywords = visualKeywords;
            this.spotKeywords = spotKeywords;
            this.correctedLocation = correctedLocation;
            this.photoGps = photoGps;
        }

        List<SpotCandidate> rank(
                ParsedResult parsedResult,
                List<AnitabiApiClient.PointDetail> pointDetails, SceneMatch match
        ) {
            List<SpotCandidate> candidates = new ArrayList<>();
            List<String> keywords = collectSpotMatchKeywords(parsedResult);
            if (pointDetails != null) {
                for (AnitabiApiClient.PointDetail pointDetail : pointDetails) {
                    if (pointDetail == null) {
                        continue;
                    }
                    if (Thread.currentThread().isInterrupted()) {
                        return Collections.emptyList();
                    }
                    int evidence=match.score(pointDetail.getId(),pointDetail.getName(),pointDetail.getCn(),pointDetail.getMark(),pointDetail.getEp());
                    SpotCandidate ranked = new SpotCandidate(pointDetail, scoreSpotCandidate(keywords, pointDetail)+evidence*12);
                    ranked.sceneScore = evidence;
                    candidates.add(ranked);
                }
            }
            addManagementAssistSpotCandidates(keywords, candidates);
            candidates.sort((left, right) -> Integer.compare(right.score, left.score));
            for (int i = 0; i < Math.min(MAX_VISIBLE_SPOT_CANDIDATES, candidates.size()); i++) {
                SpotCandidate candidate = candidates.get(i);
                candidate.reason = buildSpotCandidateReason(parsedResult, candidate.pointDetail);
                candidate.displayReason = buildSpotCandidateDisplayReason(parsedResult, candidate.pointDetail);
            }
            logSortedSpotCandidates(candidates);
            return candidates;
        }

        private int scoreSpotCandidate(List<String> keywords, AnitabiApiClient.PointDetail pointDetail) {
            int score = 0;
            if (matchesManualCorrectedLocation(pointDetail)) {
                score += 80;
            }
            score += scoreManagementAssistMatch(pointDetail);
            for (String keyword : keywords) {
                score += matcher.score(
                        keyword,
                        pointDetail.getName(),
                        pointDetail.getCn(),
                        pointDetail.getMark(),
                        pointDetail.getEp(),
                        pointDetail.getOrigin()
                );
            }
            score += scoreSpotGeoProximity(pointDetail);
            if (!isBlank(pointDetail.getImage())) {
                score += 3;
            }
            return score;
        }

        private int scoreSpotGeoProximity(@Nullable AnitabiApiClient.PointDetail pointDetail) {
            if (pointDetail == null || pointDetail.getGeo() == null || pointDetail.getGeo().size() < 2) {
                return 0;
            }
            if (photoGps == null || photoGps.length < 2) {
                return 0;
            }
            try {
                double lat = Double.parseDouble(pointDetail.getGeo().get(0));
                double lng = Double.parseDouble(pointDetail.getGeo().get(1));
                float[] results = new float[1];
                android.location.Location.distanceBetween(photoGps[0], photoGps[1], lat, lng, results);
                float meters = results[0];
                if (meters <= 350f) {
                    return 120;
                }
                if (meters <= 1200f) {
                    return 60;
                }
                if (meters <= 3000f) {
                    return 25;
                }
            } catch (Exception ignored) {
                return 0;
            }
            return 0;
        }

        private void addManagementAssistSpotCandidates(
                List<String> keywords,
                List<SpotCandidate> candidates
        ) {
            if (candidates == null || assistCandidates == null || assistCandidates.isEmpty()) {
                return;
            }
            for (TourRecognitionAssistCandidate assistCandidate : assistCandidates) {
                if (assistCandidate == null || isBlank(assistCandidate.getLocationName())) {
                    continue;
                }
                if (hasEquivalentSpotCandidate(candidates, assistCandidate)) {
                    continue;
                }
                AnitabiApiClient.PointDetail pointDetail = createPointDetailFromManagementAssist(assistCandidate);
                int score = scoreSpotCandidate(keywords, pointDetail) + 35;
                candidates.add(new SpotCandidate(pointDetail, score));
            }
        }

        private boolean hasEquivalentSpotCandidate(
                List<SpotCandidate> candidates,
                TourRecognitionAssistCandidate assistCandidate
        ) {
            if (candidates == null || assistCandidate == null || isBlank(assistCandidate.getLocationName())) {
                return false;
            }
            for (SpotCandidate candidate : candidates) {
                if (candidate != null && matcher.score(
                        assistCandidate.getLocationName(),
                        candidate.pointDetail != null ? candidate.pointDetail.getName() : null,
                        candidate.pointDetail != null ? candidate.pointDetail.getOrigin() : null
                ) > 0) {
                    return true;
                }
            }
            return false;
        }

        private AnitabiApiClient.PointDetail createPointDetailFromManagementAssist(TourRecognitionAssistCandidate candidate) {
            AnitabiApiClient.PointDetail pointDetail = new AnitabiApiClient.PointDetail();
            pointDetail.setId(chooseFirstNonBlank(
                    candidate.getLocationId() != null ? "management-location-" + candidate.getLocationId() : null,
                    candidate.getLearnedCandidateId() != null ? "management-learned-" + candidate.getLearnedCandidateId() : null,
                    "management-assist"
            ));
            pointDetail.setName(candidate.getLocationName());
            pointDetail.setOrigin(joinWithSeparator(limitStrings(Arrays.asList(
                    candidate.getAddress(),
                    candidate.getCity(),
                    candidate.getCountry(),
                    candidate.getRecommendReason()
            ), 4), " / "));
            pointDetail.setEp("");
            return pointDetail;
        }

        private String buildSpotCandidateReason(ParsedResult parsedResult, AnitabiApiClient.PointDetail pointDetail) {
            List<String> matchedLocationTerms = new ArrayList<>();
            List<String> matchedVisualTerms = new ArrayList<>();
            List<String> learningLabels = buildManagementAssistSpotLabels(pointDetail);
            if (parsedResult != null) {
                addMatchedTerms(matchedLocationTerms, pointDetail, parsedResult.locationName);
                addMatchedTerms(matchedLocationTerms, pointDetail, parsedResult.spotSearchKeywords);
                addMatchedTerms(matchedVisualTerms, pointDetail, parsedResult.visualKeywords);
            }
            addMatchedTerms(matchedVisualTerms, pointDetail, visualKeywords);
            addMatchedTerms(matchedLocationTerms, pointDetail, spotKeywords);

            List<String> lines = new ArrayList<>();
            if (matchesManualCorrectedLocation(pointDetail)) {
                lines.add("命中你的地点纠正：" + correctedLocation);
            }
            if (!learningLabels.isEmpty()) {
                lines.add("后台学习：" + joinWithSeparator(learningLabels, " / "));
            }
            if (!matchedLocationTerms.isEmpty()) {
                lines.add("匹配原因：命中地点线索：" + joinWithSeparator(limitStrings(matchedLocationTerms, 3), " / "));
            }
            if (!matchedVisualTerms.isEmpty()) {
                lines.add("命中视觉关键词：" + joinWithSeparator(limitStrings(matchedVisualTerms, 3), " / "));
            } else if (parsedResult != null && parsedResult.visualKeywords != null && !parsedResult.visualKeywords.isEmpty()) {
                lines.add("参考视觉关键词：" + joinWithSeparator(limitStrings(parsedResult.visualKeywords, 3), " / "));
            }
            lines.add("来源：Anitabi 点位 + AI 图片线索排序");
            if (!isBlank(pointDetail.getImage())) {
                lines.add("参考图：可用于人工核对");
            }
            return joinLines(lines);
        }

        private String buildSpotCandidateDisplayReason(
                ParsedResult parsedResult,
                AnitabiApiClient.PointDetail pointDetail
        ) {
            List<String> tags = new ArrayList<>();
            if (matchesManualCorrectedLocation(pointDetail)) {
                addKeywordIfPresent(tags, "命中你的地点纠正");
            }
            List<String> learningLabels = buildManagementAssistSpotLabels(pointDetail);
            if (!learningLabels.isEmpty()) {
                addKeywordIfPresent(tags, joinWithSeparator(limitStrings(learningLabels, 2), " / "));
            }
            List<String> matchedLocationTerms = new ArrayList<>();
            List<String> matchedVisualTerms = new ArrayList<>();
            if (parsedResult != null) {
                addMatchedTerms(matchedLocationTerms, pointDetail, parsedResult.locationName);
                addMatchedTerms(matchedLocationTerms, pointDetail, parsedResult.spotSearchKeywords);
                addMatchedTerms(matchedVisualTerms, pointDetail, parsedResult.visualKeywords);
            }
            addMatchedTerms(matchedLocationTerms, pointDetail, spotKeywords);
            addMatchedTerms(matchedVisualTerms, pointDetail, visualKeywords);
            if (!matchedLocationTerms.isEmpty()) {
                addKeywordIfPresent(tags, "命中 AI 地点线索：" + joinWithSeparator(limitStrings(matchedLocationTerms, 2), " / "));
            }
            if (!matchedVisualTerms.isEmpty()) {
                addKeywordIfPresent(tags, "命中视觉关键词：" + joinWithSeparator(limitStrings(matchedVisualTerms, 2), " / "));
            }
            if (isManagementAssistPoint(pointDetail)) {
                addKeywordIfPresent(tags, "后台学习候选");
            }
            if (!isBlank(pointDetail != null ? pointDetail.getImage() : null)) {
                addKeywordIfPresent(tags, "有参考图");
            }
            if (tags.isEmpty()) {
                addKeywordIfPresent(tags, "待人工确认");
            }
            return "推荐依据：" + joinWithSeparator(limitStrings(tags, 4), " / ");
        }

        private boolean matchesManualCorrectedLocation(@Nullable AnitabiApiClient.PointDetail pointDetail) {
            return pointDetail != null
                    && !isBlank(correctedLocation)
                    && matcher.score(correctedLocation, pointDetail.getName(), pointDetail.getOrigin()) > 0;
        }

        private int scoreManagementAssistMatch(@Nullable AnitabiApiClient.PointDetail pointDetail) {
            if (pointDetail == null || assistCandidates == null || assistCandidates.isEmpty()) {
                return 0;
            }
            int score = 0;
            for (TourRecognitionAssistCandidate candidate : assistCandidates) {
                if (!matchesManagementAssistCandidate(pointDetail, candidate)) {
                    continue;
                }
                int candidateScore = 12;
                if (isUserCorrectionCandidate(candidate)) {
                    candidateScore += 40;
                }
                if (isLearnedCandidate(candidate)) {
                    candidateScore += 28;
                }
                if (candidate != null && candidate.getGlobalCorrectionCount() > 0) {
                    candidateScore += Math.min(candidate.getGlobalCorrectionCount() * 8, 32);
                }
                if (candidate != null && candidate.getUserConfirmedCount() > 0) {
                    candidateScore += Math.min(candidate.getUserConfirmedCount() * 10, 30);
                }
                score = Math.max(score, candidateScore);
            }
            return score;
        }

        private List<String> buildManagementAssistSpotLabels(@Nullable AnitabiApiClient.PointDetail pointDetail) {
            List<String> labels = new ArrayList<>();
            if (pointDetail == null || assistCandidates == null) {
                return labels;
            }
            for (TourRecognitionAssistCandidate candidate : assistCandidates) {
                if (!matchesManagementAssistCandidate(pointDetail, candidate)) {
                    continue;
                }
                if (isUserCorrectionCandidate(candidate)) {
                    addKeywordIfPresent(labels, "我的纠正");
                }
                if (isLearnedCandidate(candidate)) {
                    addKeywordIfPresent(labels, "后台学习推荐");
                }
                if (candidate != null && candidate.getGlobalCorrectionCount() > 0) {
                    addKeywordIfPresent(labels, "全局纠正参考");
                }
                if (candidate != null && !isBlank(candidate.getLocationName())) {
                    addKeywordIfPresent(labels, candidate.getLocationName());
                }
            }
            return labels;
        }

        private boolean matchesManagementAssistCandidate(
                @Nullable AnitabiApiClient.PointDetail pointDetail,
                @Nullable TourRecognitionAssistCandidate candidate
        ) {
            if (pointDetail == null || candidate == null) {
                return false;
            }
            return matcher.score(candidate.getLocationName(), pointDetail.getName(), pointDetail.getOrigin()) > 0
                    || matcher.score(candidate.getAddress(), pointDetail.getName(), pointDetail.getOrigin()) > 0;
        }

        private boolean isUserCorrectionCandidate(@Nullable TourRecognitionAssistCandidate candidate) {
            return candidate != null && candidate.getUserCorrectionCount() > 0;
        }

        private boolean isLearnedCandidate(@Nullable TourRecognitionAssistCandidate candidate) {
            return candidate != null && "learned".equalsIgnoreCase(chooseFirstNonBlank(candidate.getCandidateSource(), ""));
        }

        private void addMatchedTerms(List<String> target, AnitabiApiClient.PointDetail pointDetail, String keyword) {
            if (target == null || pointDetail == null || isBlank(keyword)) {
                return;
            }
            if (matcher.score(keyword, pointDetail.getName(), pointDetail.getOrigin()) > 0) {
                addKeywordIfPresent(target, keyword);
            }
        }

        private void addMatchedTerms(List<String> target, AnitabiApiClient.PointDetail pointDetail, List<String> keywords) {
            if (target == null || pointDetail == null || keywords == null) {
                return;
            }
            for (String keyword : keywords) {
                if (target.size() >= 3) {
                    return;
                }
                addMatchedTerms(target, pointDetail, keyword);
            }
        }

        private List<String> collectSpotMatchKeywords(ParsedResult parsedResult) {
            List<String> keywords = new ArrayList<>();
            addKeywordIfPresent(keywords, correctedLocation);
            if (parsedResult != null) {
                addKeywordIfPresent(keywords, parsedResult.locationName);
                addKeywordsIfPresent(keywords, parsedResult.visualKeywords);
                addKeywordsIfPresent(keywords, parsedResult.spotSearchKeywords);
            }
            addKeywordsIfPresent(keywords, visualKeywords);
            addKeywordsIfPresent(keywords, spotKeywords);
            addManagementAssistKeywords(keywords);
            return keywords;
        }

        private void addManagementAssistKeywords(List<String> keywords) {
            if (keywords == null || assistCandidates == null) {
                return;
            }
            for (TourRecognitionAssistCandidate candidate : assistCandidates) {
                if (candidate == null) {
                    continue;
                }
                addKeywordIfPresent(keywords, candidate.getLocationName());
                addKeywordIfPresent(keywords, candidate.getAddress());
            }
        }
    }

    private String buildSpotCandidateDebugReason(SpotCandidate candidate) {
        if (candidate == null || candidate.pointDetail == null) {
            return "";
        }
        AnitabiApiClient.PointDetail pointDetail = candidate.pointDetail;
        return joinLines(
                "调试信息",
                "score=" + candidate.score
                        + ", id=" + chooseFirstNonBlank(pointDetail.getId(), "")
                        + ", source=" + (isManagementAssistPoint(pointDetail) ? "management-assist" : "anitabi"),
                candidate.reason
        );
    }

    private boolean isManagementAssistPoint(@Nullable AnitabiApiClient.PointDetail pointDetail) {
        return pointDetail != null
                && !isBlank(pointDetail.getId())
                && pointDetail.getId().startsWith("management-");
    }

    private void logSortedSpotCandidates(@Nullable List<SpotCandidate> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            Log.d(DEBUG_TAG, "spot candidate ranking empty");
            return;
        }
        int maxCount = Math.min(5, candidates.size());
        for (int i = 0; i < maxCount; i++) {
            SpotCandidate candidate = candidates.get(i);
            if (candidate == null || candidate.pointDetail == null) {
                continue;
            }
            Log.d(DEBUG_TAG, "spot candidate rank " + (i + 1)
                    + ": name=" + chooseFirstNonBlank(candidate.pointDetail.getName(), candidate.pointDetail.getId())
                    + ", score=" + candidate.score
                    + ", source=" + (isManagementAssistPoint(candidate.pointDetail) ? "management-assist" : "anitabi")
                    + ", reason=" + candidate.reason);
        }
    }

    private List<String> limitStrings(List<String> values, int maxCount) {
        List<String> limited = new ArrayList<>();
        if (values == null || maxCount <= 0) {
            return limited;
        }
        for (String value : values) {
            if (limited.size() >= maxCount) {
                break;
            }
            addKeywordIfPresent(limited, value);
        }
        return limited;
    }

    private void addKeywordsIfPresent(List<String> target, @Nullable List<String> values) {
        if (target == null || values == null) {
            return;
        }
        for (String value : values) {
            addKeywordIfPresent(target, value);
        }
    }

    private void addKeywordIfPresent(List<String> target, String value) {
        if (target == null || isBlank(value)) {
            return;
        }
        String trimmed = value.trim();
        if (!target.contains(trimmed)) {
            target.add(trimmed);
        }
    }

    private String buildSpotMatchLabel(int score) {
        if (score >= 12) {
            return "匹配强";
        }
        if (score >= 4) {
            return "匹配中";
        }
        return "待人工确认";
    }

    private String buildRematchKeywordSummary(ParsedResult parsedResult) {
        List<String> lines = new ArrayList<>();
        if (parsedResult != null && parsedResult.visualKeywords != null && !parsedResult.visualKeywords.isEmpty()) {
            lines.add("视觉关键词：" + joinWithSeparator(parsedResult.visualKeywords, " / "));
        }
        if (parsedResult != null && parsedResult.spotSearchKeywords != null && !parsedResult.spotSearchKeywords.isEmpty()) {
            lines.add("搜索关键词：" + joinWithSeparator(parsedResult.spotSearchKeywords, " / "));
        }
        if (lines.isEmpty()) {
            lines.add("已基于指定作品和当前图片重新提取巡礼地点线索。");
        }
        return joinLines(lines);
    }

    private MaterialCardView createCandidateCard() {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        MaterialCardView cardView = new MaterialCardView(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = dp(10);
        cardView.setLayoutParams(params);
        if (palette.isDark) {
            cardView.setCardBackgroundColor(palette.surfaceElevated);
            cardView.setStrokeColor(palette.stroke);
        } else if (currentResultMode == ResultMode.OVERSEAS) {
            cardView.setCardBackgroundColor(Color.parseColor("#F6F8FF"));
            cardView.setStrokeColor(Color.parseColor("#D4DDFF"));
        } else if (currentResultMode == ResultMode.DOMESTIC) {
            cardView.setCardBackgroundColor(Color.parseColor("#FFFDF8"));
            cardView.setStrokeColor(Color.parseColor("#E8DDCC"));
        } else {
            cardView.setCardBackgroundColor(palette.surface);
            cardView.setStrokeColor(palette.stroke);
        }
        cardView.setStrokeWidth(dp(1));
        cardView.setRadius(dp(16));
        cardView.setCardElevation(0f);
        UiMotionHelper.attachSpringPress(cardView);
        return cardView;
    }

    private void attachCandidateIndexBadge(MaterialCardView cardView, int index) {
        if (cardView == null || index <= 0) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        TextView badge = new TextView(this);
        badge.setText(String.format(Locale.ROOT, "%02d", index));
        badge.setTextSize(11f);
        badge.setIncludeFontPadding(false);
        badge.setTypeface(badge.getTypeface(), android.graphics.Typeface.BOLD);
        badge.setTextColor(palette.primary);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        badge.setClickable(false);
        badge.setFocusable(false);
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(99));
        bg.setColor(palette.isDark
                ? withAlpha(palette.primary, 46)
                : palette.softPrimaryBg);
        bg.setStroke(dp(1), withAlpha(palette.primary, palette.isDark ? 120 : 84));
        badge.setBackground(bg);

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END
        );
        params.topMargin = dp(10);
        params.setMarginEnd(dp(10));
        cardView.addView(badge, params);
    }

    private LinearLayout createCandidateCardContent() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(14), dp(14), dp(14));
        return content;
    }

    private TextView createCandidateText(String text, int textSizeSp, boolean bold) {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        TextView textView = new TextView(this);
        textView.setText(text);
        textView.setTextColor(bold ? palette.textPrimary : palette.textSecondary);
        textView.setTextSize(textSizeSp);
        textView.setIncludeFontPadding(false);
        textView.setLineSpacing(dp(2), 1.0f);
        if (bold) {
            textView.setTypeface(textView.getTypeface(), android.graphics.Typeface.BOLD);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = bold ? dp(2) : dp(8);
        textView.setLayoutParams(params);
        return textView;
    }

    /**
     * Semantic evidence pill for candidate cards while preserving the single TextView child contract.
     * tier: 2 = verified scene (emerald), 1 = official collab/personal (primary), 0 = unverified/AI clue (amber).
     */
    private TextView createCandidateEvidenceBadge(String text, int tier) {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        TextView badge = new TextView(this);
        badge.setText(text);
        badge.setTextSize(12.5f);
        badge.setIncludeFontPadding(false);
        badge.setLineSpacing(dp(2), 1.0f);
        badge.setTypeface(badge.getTypeface(), android.graphics.Typeface.BOLD);
        badge.setPadding(dp(10), dp(5), dp(10), dp(5));

        int bgColor;
        int fgColor;
        int strokeColor;
        if (tier == 2) {
            bgColor = palette.isDark ? android.graphics.Color.parseColor("#16372C") : android.graphics.Color.parseColor("#EAF8F1");
            fgColor = palette.isDark ? android.graphics.Color.parseColor("#6EE7B7") : android.graphics.Color.parseColor("#0F7B58");
            strokeColor = palette.isDark ? android.graphics.Color.parseColor("#245B49") : android.graphics.Color.parseColor("#BEEAD3");
        } else if (tier == 1) {
            bgColor = palette.softPrimaryBg;
            fgColor = palette.primary;
            strokeColor = palette.stroke;
        } else {
            bgColor = palette.isDark ? android.graphics.Color.parseColor("#3B2C17") : android.graphics.Color.parseColor("#FFF7E6");
            fgColor = palette.isDark ? android.graphics.Color.parseColor("#FCD34D") : android.graphics.Color.parseColor("#9A5400");
            strokeColor = palette.isDark ? android.graphics.Color.parseColor("#6B4B1E") : android.graphics.Color.parseColor("#F4D49C");
        }
        badge.setTextColor(fgColor);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        bg.setColor(bgColor);
        bg.setStroke(Math.max(1, dp(1)), strokeColor);
        badge.setBackground(bg);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.topMargin = dp(8);
        badge.setLayoutParams(params);
        return badge;
    }

    private MaterialButton createCandidateActionButton(String text) {
        return createCandidateActionButton(text, true);
    }

    private MaterialButton createCandidateActionButton(String text, boolean primaryStyle) {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        MaterialButton button = new MaterialButton(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(44)
        );
        params.topMargin = dp(10);
        button.setLayoutParams(params);
        button.setText(text);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setTypeface(button.getTypeface(), android.graphics.Typeface.BOLD);
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setCornerRadius(dp(16));
        int primaryColor = getResultModePrimaryColor();
        if (primaryStyle) {
            button.setTextColor(ContextCompat.getColor(this, android.R.color.white));
            button.setBackgroundTintList(ColorStateList.valueOf(primaryColor));
            button.setStrokeWidth(0);
        } else {
            button.setTextColor(primaryColor);
            button.setBackgroundTintList(ColorStateList.valueOf(
                    palette.isDark ? withAlpha(primaryColor, 36) : palette.softPrimaryBg));
            button.setStrokeWidth(dp(1));
            button.setStrokeColor(ColorStateList.valueOf(withAlpha(primaryColor, palette.isDark ? 150 : 120)));
        }
        UiMotionHelper.attachSpringPress(button);
        return button;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void renderResultWithLiteFallback(
            ParsedResult parsedResult,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse
    ) {
        runSafelyOnUiThread(() -> {
            updateLoadingState(false, true);
            clearResultDisplay();
            switchResultMode(ResultMode.OVERSEAS);
            cardResult.setVisibility(View.VISIBLE);

            AnitabiApiClient.LitePoint firstLitePoint = chooseBestLitePoint(
                    bangumiLiteResponse.getLitePoints(),
                    chooseFirstNonBlank(parsedResult.locationName, currentCandidateLocation)
            );
            String animeDisplayName = chooseFirstNonBlank(
                    bangumiLiteResponse.getCn(),
                    bangumiLiteResponse.getTitle(),
                    parsedResult.animeTitle,
                    "AI 识别结果"
            );
            if (currentIdentifyMode == IdentifyMode.ANIME) {
                animeDisplayName = chooseFirstNonBlank(getUserSelectedAnimeName(parsedResult), animeDisplayName);
            }
            String locationDisplayName = chooseFirstNonBlank(
                    getPreferredLocationDisplayName(null),
                    firstLitePoint.getCn(),
                    firstLitePoint.getName(),
                    parsedResult.locationName,
                    bangumiLiteResponse.getCity(),
                    "巡礼地点待进一步确认"
            );

            chipResultState.setText("部分匹配");
            chipConfidence.setText("Bangumi #" + chooseFirstNonBlank(bangumiLiteResponse.getId(), "?"));
            tvAnimeTitle.setText(animeDisplayName);
            tvLocationName.setVisibility(View.VISIBLE);
            bindLocationMapEntry(locationDisplayName, locationDisplayName + " \uD83D\uDCCD(点击导航)");

            StringBuilder builder = new StringBuilder();
            builder.append("识别作品：").append(animeDisplayName);
            if (!isBlank(bangumiLiteResponse.getTitle())
                    && !bangumiLiteResponse.getTitle().equals(animeDisplayName)) {
                builder.append("\n原名：").append(bangumiLiteResponse.getTitle());
            }
            builder.append("\n匹配巡礼地标：").append(locationDisplayName);
            int liteEpisode = parseIntSafely(firstLitePoint.getEp());
            if (liteEpisode > 0) {
                builder.append("\n对应集数：第").append(liteEpisode).append("集");
            }
            builder.append("\n\nAnitabi 暂未返回详细巡礼点，当前先展示最接近识别地点的一条基础地标信息。");
            if (!isBlank(parsedResult.summary)) {
                builder.append("\n\n场景分析：").append(parsedResult.summary);
            }
            String workIntroText = buildWorkIntroText(bangumiLiteResponse);
            if (!isBlank(workIntroText)) {
                builder.append("\n\n作品介绍\n").append(workIntroText);
            }
            tvResultSummary.setText(builder.toString());
            if (tvDesc != null) {
                tvDesc.setVisibility(View.VISIBLE);
                tvDesc.setText(buildNavigationHint("已匹配到作品，但详细巡礼点尚未返回，当前展示第一条基础地标。"));
            }

            SceneReference scene = SceneReference.forLitePoint(firstLitePoint, true);
            String liteImageUrl = scene != null ? scene.imageUrl : getBangumiWorkImageUrl(bangumiLiteResponse);
            showSceneReference(scene);

            updateCurrentResultSnapshot(
                    animeDisplayName,
                    locationDisplayName,
                    builder.toString(),
                    liteImageUrl
            );
            setConfirmedPilgrimageSelection(
                    animeDisplayName,
                    locationDisplayName,
                    locationDisplayName,
                    builder.toString(),
                    liteImageUrl
            );
            updateNextOptionButtonState();
            updateNavigateButtonState();
            scheduleResultContentStagger();
        });
    }

    private void renderError(String message, Exception exception) {
        renderError(message, exception, true);
    }

    private void renderError(String message, Exception exception, boolean showToast) {
        if (exception != null) {
            Log.e(TAG, message, exception);
        }
        runSafelyOnUiThread(() -> {
            lastRecognitionEndedWithError = true;
            lastRecognitionErrorMessage = message;
            updateLoadingState(false, true);
            if (showToast) {
                showToast(message);
            }
            cardResult.setVisibility(View.VISIBLE);
            boolean hasModelFallback = lastParsedResult != null
                    && (!isBlank(lastParsedResult.animeTitle) || !isBlank(lastParsedResult.locationName));
            boolean isDomesticResult = hasModelFallback && lastParsedResult != null && lastParsedResult.isDomestic;
            switchResultMode(isDomesticResult ? ResultMode.DOMESTIC : ResultMode.OVERSEAS);
            chipResultState.setText(hasModelFallback ? "仅模型识别" : "识别失败");
            chipConfidence.setText(hasModelFallback
                    ? (isDomesticResult ? "景点可导航" : "地图可用")
                    : "请重试");
            tvAnimeTitle.setText(hasModelFallback
                    ? (isDomesticResult
                    ? getPreferredLocationDisplayName(lastParsedResult.locationName)
                    : lastParsedResult.animeTitle)
                    : "暂未完成匹配");
            String locationText = hasModelFallback
                    ? getPreferredLocationDisplayName(lastParsedResult.locationName)
                    : "可保留当前图片，稍后再次识别";
            tvLocationName.setVisibility(isDomesticResult ? View.GONE : View.VISIBLE);
            tvLocationName.setText(locationText);
            boolean canOpenResolvedMap = currentNavigationTarget != null
                    && (!isBlank(currentNavigationTarget.displayName) || currentNavigationTarget.hasCoordinates());
            if (!isDomesticResult && hasModelFallback && (!isBlank(lastParsedResult.locationName) || canOpenResolvedMap)) {
                bindLocationMapEntry(locationText, locationText + " \uD83D\uDCCD(点击导航)");
            } else {
                clearLocationMapEntry();
            }
            if (isDomesticResult) {
                if (tvDomesticAddress != null) {
                    tvDomesticAddress.setText(chooseFirstNonBlank(
                            currentNavigationTarget != null ? currentNavigationTarget.address : null,
                            lastParsedResult.locationName,
                            "地址待确认"
                    ));
                }
                if (tvDomesticIntro != null) {
                    tvDomesticIntro.setText(chooseFirstNonBlank(lastParsedResult.summary, message));
                }
            } else {
                tvResultSummary.setText(message);
                commentaryExpanded = true;
                updateCommentaryDisclosure();
                if (tvDesc != null) {
                    tvDesc.setVisibility(View.VISIBLE);
                    tvDesc.setText(hasModelFallback
                            ? buildNavigationHint("第三方巡礼数据库未命中，当前保留 AI 识别地点，可点击地点名称打开地图")
                            : DEFAULT_DESC_HINT);
                }
            }
            tvReferenceLabel.setVisibility(View.GONE);
            setReferenceImageVisibility(View.GONE);
            updateNavigateButtonState();
            updateNextStepHint();
            UiMotionHelper.shakeError(cardResult);
            UiMotionHelper.flashAmberBorder(cardResult);
        });
    }

    private void clearResultDisplay() {
        switchResultMode(ResultMode.NONE);
        cardResult.setVisibility(View.GONE);
        chipResultState.setText("等待识别");
        chipConfidence.setText("等待结果");
        tvAnimeTitle.setText("AI 巡礼匹配结果");
        tvLocationName.setVisibility(View.VISIBLE);
        tvLocationName.setText("等待识别");
        clearLocationMapEntry();
        tvResultSummary.setText(DEFAULT_RESULT_HINT);
        tvReferenceLabel.setVisibility(View.GONE);
        setReferenceImageVisibility(View.GONE);
        if (tvDesc != null) {
            tvDesc.setText(DEFAULT_DESC_HINT);
            tvDesc.setVisibility(View.GONE);
        }
        if (tvDomesticAddress != null) {
            tvDomesticAddress.setText("");
        }
        if (tvDomesticIntro != null) {
            tvDomesticIntro.setText("");
        }
        setAnimeRematchExpanded(false, false);
        hideWorkInfoSection();
        hideBackendCostSection();
        clearAnimeCandidateViews();
        clearSpotCandidateViews();
        clearAnimeResultPendingConfirmation();
        updateSaveRecordButtonState();
        updateNavigateButtonState();
        updateNextStepHint();
        refreshRecentRecognitionStrip();
        updateBatchEntryButtonVisibility();
    }

    private void showProcessingPlaceholder() {
        switchResultMode(ResultMode.NONE);
        cardResult.setVisibility(View.VISIBLE);
        updateBatchEntryButtonVisibility();
        hideRecentRecognitionStrip();
        chipResultState.setText("识别中");
        chipConfidence.setText("请稍候");
        tvAnimeTitle.setText("正在分析图片");
        tvLocationName.setVisibility(View.GONE);
        tvLocationName.setText("");
        clearLocationMapEntry();
        tvResultSummary.setText("图片已保留，结果返回后会自动显示");
        tvReferenceLabel.setVisibility(View.GONE);
        setReferenceImageVisibility(View.GONE);
        if (tvDesc != null) {
            tvDesc.setVisibility(View.GONE);
            tvDesc.setText("正在识别图片并准备匹配地点信息，请稍候...");
        }
        if (tvDomesticAddress != null) {
            tvDomesticAddress.setText("");
        }
        if (tvDomesticIntro != null) {
            tvDomesticIntro.setText("");
        }
        setAnimeRematchExpanded(false, false);
        hideWorkInfoSection();
        hideBackendCostSection();
        clearAnimeCandidateViews();
        clearSpotCandidateViews();
        clearAnimeResultPendingConfirmation();
        hideNextStepHint();
    }

    private void updateLoadingState(boolean loading) {
        updateLoadingState(loading, false);
    }

    private void updateLoadingState(boolean loading, boolean smoothExit) {
        boolean wasLoading = recognitionLoading;
        if (loading && !recognitionLoading) recognitionStartedAt = android.os.SystemClock.elapsedRealtime();
        recognitionLoading = loading;
        recognitionUiHandler.removeCallbacks(recognitionWaitTick);
        if (loading) recognitionUiHandler.post(recognitionWaitTick);
        btnStartMatch.setEnabled(!loading && !trialAccessCheckInProgress && selectedImageUri != null);
        btnStartMatch.setText(loading ? "识别中..." : getString(R.string.action_identify));
        if (pbLoading != null) {
            pbLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        }
        if (loading) {
            startScanlineIndicator();
        } else {
            stopScanlineIndicator(smoothExit);
            if (wasLoading) {
                animateResultCardReveal();
                if (activeBatchIdentifyItemId != null) {
                    recognitionUiHandler.post(this::onBatchItemRecognitionSettled);
                }
            }
        }
        updateCropPreviewButtonVisibility();
        updateBatchEntryButtonVisibility();
    }

    private void updateGlassScanStageText(long seconds) {
        if (tvGlassScanStage == null || tvGlassScanSub == null) {
            return;
        }
        String stage;
        String detail;
        if (seconds < 3) {
            stage = "正在解析画面光影与轮廓";
            detail = "AI 视觉特征提取中 · " + seconds + "s";
        } else if (seconds < 6) {
            stage = currentIdentifyMode == IdentifyMode.DOMESTIC
                    ? "正在检索国内地标与城市线索"
                    : "正在匹配动漫作品与取景线索";
            detail = "多模态语义推理中 · " + seconds + "s";
        } else if (seconds < 10) {
            stage = currentIdentifyMode == IdentifyMode.DOMESTIC
                    ? "正在整理景点导览与坐标信息"
                    : "正在检索圣地坐标与参考分镜";
            detail = "数据库联合比对中 · " + seconds + "s";
        } else {
            stage = "正在精校候选地点与巡礼解说";
            detail = "深度核验结果中 · " + seconds + "s";
        }
        tvGlassScanStage.setText(stage);
        tvGlassScanSub.setText(detail);
    }

    private void animatePreviewGlassBlur(float targetRadius) {
        if (ivScenePreview == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
            return;
        }
        if (previewBlurAnimator != null) {
            previewBlurAnimator.cancel();
            previewBlurAnimator = null;
        }
        if (isFinishing() || isDestroyed()) {
            applyPreviewBlurRadius(targetRadius);
            return;
        }
        float startRadius = currentPreviewBlurRadius;
        if (Math.abs(targetRadius - startRadius) < 0.2f) {
            applyPreviewBlurRadius(targetRadius);
            return;
        }
        previewBlurAnimator = ValueAnimator.ofFloat(startRadius, targetRadius);
        previewBlurAnimator.setDuration(targetRadius > startRadius ? 360L : 280L);
        previewBlurAnimator.setInterpolator(new android.view.animation.DecelerateInterpolator());
        previewBlurAnimator.addUpdateListener(anim -> {
            float radius = (float) anim.getAnimatedValue();
            applyPreviewBlurRadius(radius);
        });
        previewBlurAnimator.start();
    }

    private void applyPreviewBlurRadius(float radius) {
        currentPreviewBlurRadius = Math.max(0f, radius);
        if (ivScenePreview == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
            return;
        }
        if (currentPreviewBlurRadius <= 0.5f) {
            ivScenePreview.setRenderEffect(null);
        } else {
            ivScenePreview.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                    currentPreviewBlurRadius,
                    currentPreviewBlurRadius,
                    android.graphics.Shader.TileMode.CLAMP
            ));
        }
    }

    private void animateResultCardReveal() {
        if (cardResult == null || cardResult.getVisibility() != View.VISIBLE) {
            return;
        }
        cardResult.animate().cancel();
        cardResult.setAlpha(0.72f);
        cardResult.setTranslationY(dp(14));
        cardResult.setScaleX(0.985f);
        cardResult.setScaleY(0.985f);
        cardResult.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(300L)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .start();
        scheduleResultContentStagger();
        if (scrollContent != null) {
            cardResult.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed() && cardResult.getVisibility() == View.VISIBLE) {
                    scrollContent.smoothScrollTo(0, Math.max(0, cardResult.getTop() - dp(12)));
                }
            }, 140L);
        }
    }

    private void scheduleResultContentStagger() {
        if (cardResult == null || pendingResultStaggerReveal) {
            return;
        }
        pendingResultStaggerReveal = true;
        cardResult.post(() -> {
            pendingResultStaggerReveal = false;
            if (isFinishing() || isDestroyed() || cardResult.getVisibility() != View.VISIBLE) {
                return;
            }
            UiMotionHelper.staggerFadeSlideIn(
                    45L,
                    layoutResultMeta,
                    tvAnimeTitle,
                    layoutOverseasContent,
                    layoutDomesticContent,
                    layoutWorkInfo
            );
        });
    }

    private void handleGhostCameraResult(androidx.activity.result.ActivityResult result) {
        if (result == null || result.getResultCode() != RESULT_OK || result.getData() == null) {
            return;
        }
        String uriString = result.getData().getStringExtra(GhostOverlayCameraActivity.EXTRA_CAPTURED_URI);
        if (isBlank(uriString)) {
            return;
        }
        Uri capturedUri = Uri.parse(uriString);
        pendingCameraImageUri = null;
        pendingCameraFile = null;
        selectedImageUri = capturedUri;
        MainMediaBitmapHelper.logUriInfo("Ghost overlay camera image captured", capturedUri);
        renderSelectedImage(capturedUri);
        if (activeComparePhotoReloader != null) {
            activeComparePhotoReloader.accept(capturedUri);
        } else if (currentSceneReference != null) {
            openFullscreenSceneCompare();
        }
        showToast("已载入叠图实拍照片，可直接对照或导出");
    }

    private MainCompareDialogController createCompareDialogController() {
        return new MainCompareDialogController(new MainCompareDialogController.Host() {
            @NonNull
            @Override
            public AppCompatActivity getActivity() {
                return MainActivity.this;
            }

            @NonNull
            @Override
            public String getColorTheme() {
                return colorTheme;
            }

            @NonNull
            @Override
            public ExecutorService getBackgroundExecutor() {
                return backgroundExecutor;
            }

            @Nullable
            @Override
            public ActivityResultLauncher<Intent> getGhostCameraLauncher() {
                return ghostCameraLauncher;
            }

            @Nullable
            @Override
            public SceneReference getCurrentSceneReference() {
                return currentSceneReference;
            }

            @Nullable
            @Override
            public Uri getSelectedImageUri() {
                return selectedImageUri;
            }

            @NonNull
            @Override
            public String resolveCompareTitle() {
                return chooseFirstNonBlank(
                        currentAnimeName,
                        confirmedAnimeName,
                        tvAnimeTitle != null ? tvAnimeTitle.getText().toString() : null,
                        "圣地同框对照台"
                );
            }

            @NonNull
            @Override
            public String resolveCompareSubtitle(@NonNull SceneReference scene) {
                return chooseFirstNonBlank(sceneDetails(scene), getString(sceneReferenceLabel(scene)));
            }

            @NonNull
            @Override
            public String resolveSceneReferenceLabel(@NonNull SceneReference scene) {
                return getString(sceneReferenceLabel(scene));
            }

            @Override
            public void bindSceneSource(@NonNull TextView view, @NonNull SceneReference scene) {
                MainActivity.this.bindSceneSource(view, scene);
            }

            @Override
            public void setActiveComparePhotoReloader(@Nullable Consumer<Uri> reloader) {
                activeComparePhotoReloader = reloader;
            }

            @Override
            public void runSafelyOnUiThread(@NonNull Runnable action) {
                MainActivity.this.runSafelyOnUiThread(action);
            }

            @Override
            public void showToast(@NonNull String message) {
                MainActivity.this.showToast(message);
            }
        });
    }

    private void openFullscreenSceneCompare() {
        if (compareDialogController == null) {
            compareDialogController = createCompareDialogController();
        }
        compareDialogController.openFullscreenSceneCompare(ivResultReference);
    }

    private void startScanlineIndicator() {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        if (glassScanOverlay != null) {
            glassScanOverlay.setAccentColors(palette.primary, palette.secondaryAccent);
            glassScanOverlay.startGlassAnimation();
        }
        animatePreviewGlassBlur(12f);

        if (layoutGlassScanStatus != null) {
            updateGlassScanStageText(0);
            layoutGlassScanStatus.setVisibility(View.VISIBLE);
            layoutGlassScanStatus.animate().cancel();
            layoutGlassScanStatus.setAlpha(0f);
            layoutGlassScanStatus.setTranslationY(dp(12));
            layoutGlassScanStatus.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(280L)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
        }

        if (ivGlassScanSparkle != null) {
            if (sparklePulseAnimator != null) {
                sparklePulseAnimator.cancel();
            }
            sparklePulseAnimator = ObjectAnimator.ofFloat(ivGlassScanSparkle, "rotation", 0f, 360f);
            sparklePulseAnimator.setDuration(3200L);
            sparklePulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            sparklePulseAnimator.setInterpolator(new LinearInterpolator());
            sparklePulseAnimator.start();
        }

        View viewfinderHud = findOptionalViewByName("ivViewfinderHud");
        if (viewfinderHud != null) {
            if (hudPulseAnimator != null) {
                hudPulseAnimator.cancel();
            }
            hudPulseAnimator = ObjectAnimator.ofFloat(viewfinderHud, "alpha", 1f, 0.45f, 1f);
            hudPulseAnimator.setDuration(1400L);
            hudPulseAnimator.setRepeatCount(ValueAnimator.INFINITE);
            hudPulseAnimator.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
            hudPulseAnimator.start();
        }

        // Fallback for any layout without GlassScanOverlayView
        if (glassScanOverlay != null || scanlineView == null) {
            return;
        }
        scanlineView.setVisibility(View.VISIBLE);
        scanlineView.post(() -> {
            if (scanlineView == null || ivScenePreview == null) {
                return;
            }
            float travelDistance = Math.max(0f, ivScenePreview.getHeight() - scanlineView.getHeight());
            if (travelDistance <= 0f) {
                scanlineView.setTranslationY(0f);
                return;
            }
            stopScanlineIndicator();
            scanlineView.setVisibility(View.VISIBLE);
            scanlineAnimator = ObjectAnimator.ofFloat(scanlineView, "translationY", 0f, travelDistance);
            scanlineAnimator.setInterpolator(new LinearInterpolator());
            scanlineAnimator.setDuration(1200L);
            scanlineAnimator.setRepeatCount(ValueAnimator.INFINITE);
            scanlineAnimator.setRepeatMode(ValueAnimator.REVERSE);
            scanlineAnimator.start();
        });
    }

    private void stopScanlineIndicator() {
        stopScanlineIndicator(false);
    }

    private void stopScanlineIndicator(boolean smoothExit) {
        if (glassScanOverlay != null) {
            if (smoothExit) {
                glassScanOverlay.stopGlassAnimationSmooth(null);
            } else {
                glassScanOverlay.stopGlassAnimation();
            }
        }
        animatePreviewGlassBlur(0f);
        if (sparklePulseAnimator != null) {
            sparklePulseAnimator.cancel();
            sparklePulseAnimator = null;
        }
        if (ivGlassScanSparkle != null) {
            ivGlassScanSparkle.setRotation(0f);
        }
        if (hudPulseAnimator != null) {
            hudPulseAnimator.cancel();
            hudPulseAnimator = null;
        }
        View viewfinderHud = findOptionalViewByName("ivViewfinderHud");
        if (viewfinderHud != null) {
            viewfinderHud.setAlpha(1f);
        }
        if (layoutGlassScanStatus != null) {
            layoutGlassScanStatus.animate().cancel();
            if (smoothExit
                    && layoutGlassScanStatus.getVisibility() == View.VISIBLE
                    && ValueAnimator.areAnimatorsEnabled()
                    && layoutGlassScanStatus.isAttachedToWindow()) {
                layoutGlassScanStatus.animate()
                        .alpha(0f)
                        .translationY(dp(6))
                        .setDuration(220L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .withEndAction(() -> {
                            if (!recognitionLoading && layoutGlassScanStatus != null) {
                                layoutGlassScanStatus.setAlpha(0f);
                                layoutGlassScanStatus.setTranslationY(0f);
                                layoutGlassScanStatus.setVisibility(View.GONE);
                            }
                        })
                        .start();
            } else {
                layoutGlassScanStatus.setAlpha(0f);
                layoutGlassScanStatus.setTranslationY(0f);
                layoutGlassScanStatus.setVisibility(View.GONE);
            }
        }
        if (scanlineAnimator != null) {
            scanlineAnimator.cancel();
            scanlineAnimator = null;
        }
        if (scanlineView != null) {
            scanlineView.setTranslationY(0f);
            scanlineView.setVisibility(View.GONE);
        }
    }

    private void resetUI() {
        stopBatchAutoRun(false);
        activeBatchIdentifyItemId = null;
        beginNewSearchGeneration();
        if (doubaoVisionClient != null) {
            doubaoVisionClient.cancelAll();
        }
        if (deviceLocationProvider != null) {
            deviceLocationProvider.stop();
        }
        lastParsedResult = null;
        clearCurrentResultSnapshot();
        clearCurrentCandidateState();
        clearLocationRoutingState();
        selectedImageUri = null;
        pendingCameraImageUri = null;
        pendingCameraFile = null;
        Glide.with(this).clear(ivScenePreview);
        ivScenePreview.setImageDrawable(null);
        updatePreviewUi(false);
        clearResultDisplay();
        updateLoadingState(false);
        btnStartMatch.setText(getString(R.string.action_identify));
        btnStartMatch.setEnabled(false);
    }

    private void updatePreviewHeight() {
        View container = findViewById(R.id.layoutPreviewContent);
        int width = container.getWidth() > 0 ? container.getWidth()
                : dp(Math.max(1, getResources().getConfiguration().screenWidthDp - 40));
        int maxHeight = dp(Math.max(200, Math.min(480,
                Math.round(getResources().getConfiguration().screenHeightDp * 0.55f))));
        float ratio = loadedPreviewAspectRatio > 0 ? loadedPreviewAspectRatio : 4f / 3f;
        int height = hasLoadedPreviewImage
                ? Math.max(dp(200), Math.min(maxHeight, Math.round(width / ratio)))
                : ViewGroup.LayoutParams.WRAP_CONTENT;
        ViewGroup.LayoutParams params = container.getLayoutParams();
        if (params.height != height) {
            params.height = height;
            container.setLayoutParams(params);
        }
    }

    private void updatePreviewUi(boolean hasLoadedImage) {
        hasLoadedPreviewImage = hasLoadedImage;
        tvPreviewPlaceholderHint.setVisibility(hasLoadedImage ? View.GONE : View.VISIBLE);
        if (tvPreviewPlaceholderSub != null) {
            tvPreviewPlaceholderSub.setVisibility(hasLoadedImage ? View.GONE : View.VISIBLE);
        }
        ivPreviewIllustration.setVisibility(hasLoadedImage ? View.GONE : View.VISIBLE);
        View hudBadge = findOptionalViewByName("tvViewfinderBadge");
        if (hudBadge instanceof TextView) {
            ((TextView) hudBadge).setText(hasLoadedImage
                    ? "✦ 实景已载入 · 轻触画面重选"
                    : "✦ 圣地取景框 · 待载入");
        }
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        applyModeMoodVisuals(palette);
        if (hasLoadedImage) {
            stopIdleViewfinderAnimations();
            if (btnStartMatch != null) {
                btnStartMatch.setElevation(dp(6));
            }
        } else {
            startIdleViewfinderAnimations();
            if (btnStartMatch != null) {
                btnStartMatch.setElevation(0f);
            }
        }
        layoutActionButtons.setVisibility(View.VISIBLE);
        updatePreviewHeight();
        btnOpenCamera.setVisibility(View.VISIBLE);
        btnOpenGallery.setVisibility(View.VISIBLE);
        refreshRecentRecognitionStrip();
        updateCropPreviewButtonVisibility();
        updateBatchEntryButtonVisibility();
        Log.d(TAG, "Preview UI state updated, hasLoadedImage=" + hasLoadedImage
                + ", actionButtonsVisibility=" + layoutActionButtons.getVisibility());
    }

    private ParsedResult parseAssistantReply(String responseBody) {
        try {
            JsonObject rootObject = JsonParser.parseString(responseBody).getAsJsonObject();
            if (rootObject.has("error") && rootObject.get("error").isJsonObject()) {
                JsonObject errorObject = rootObject.getAsJsonObject("error");
                if (errorObject.has("message") && !errorObject.get("message").isJsonNull()) {
                    throw new IllegalStateException(errorObject.get("message").getAsString());
                }
            }
            JsonObject businessObject = extractBusinessResultObject(rootObject);
            return parseStructuredResult(businessObject);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("模型返回解析失败，请稍后再试", e);
        }
    }

    private JsonObject extractBusinessResultObject(JsonObject rootObject) {
        if (rootObject == null) {
            throw new IllegalStateException("模型返回为空");
        }
        if (looksLikeBusinessResult(rootObject)) {
            return rootObject;
        }
        if (!rootObject.has("choices") || !rootObject.get("choices").isJsonArray()) {
            throw new IllegalStateException("响应中没有 choices");
        }
        JsonArray choices = rootObject.getAsJsonArray("choices");
        if (choices.size() == 0 || !choices.get(0).isJsonObject()) {
            throw new IllegalStateException("响应格式不正确");
        }

        JsonObject firstChoice = choices.get(0).getAsJsonObject();
        if (!firstChoice.has("message") || !firstChoice.get("message").isJsonObject()) {
            throw new IllegalStateException("响应中缺少 message");
        }

        JsonObject messageObject = firstChoice.getAsJsonObject("message");
        if (!messageObject.has("content")) {
            throw new IllegalStateException("模型回复为空");
        }

        String reply = extractReplyText(messageObject.get("content"));
        if (reply.trim().isEmpty()) {
            throw new IllegalStateException("模型回复为空");
        }
        return parseBusinessJson(reply.trim());
    }

    private String extractReplyText(JsonElement content) {
        if (content == null || content.isJsonNull()) {
            return "";
        }
        if (content.isJsonPrimitive()) {
            return content.getAsString();
        }
        if (content.isJsonArray()) {
            StringBuilder builder = new StringBuilder();
            JsonArray contentArray = content.getAsJsonArray();
            for (JsonElement item : contentArray) {
                if (item == null || item.isJsonNull()) {
                    continue;
                }
                if (item.isJsonPrimitive()) {
                    appendReplyPart(builder, item.getAsString());
                    continue;
                }
                if (item.isJsonObject()) {
                    JsonObject itemObject = item.getAsJsonObject();
                    if (itemObject.has("text") && !itemObject.get("text").isJsonNull()) {
                        appendReplyPart(builder, itemObject.get("text").getAsString());
                    }
                    if (itemObject.has("content") && !itemObject.get("content").isJsonNull()) {
                        appendReplyPart(builder, itemObject.get("content").getAsString());
                    }
                }
            }
            return builder.toString();
        }
        return "";
    }

    private void appendReplyPart(StringBuilder builder, String text) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        if (builder.length() > 0) {
            builder.append("\n\n");
        }
        builder.append(text.trim());
    }

    private ParsedResult parseStructuredResult(JsonObject businessObject) {
        List<AnimeCandidateGroups.Work> animeCandidates = AnimeCandidateGroups.parse(businessObject);
        List<String> animeNames = AnimeCandidateGroups.preferredNames(animeCandidates);
        String locationName = getJsonString(businessObject, "location_name");
        String description = getJsonString(businessObject, "description");
        boolean isDomestic = getJsonBoolean(businessObject, "is_domestic");
        List<String> visualKeywords = getJsonStringList(businessObject, "visual_keywords");
        List<String> spotSearchKeywords = getJsonStringList(businessObject, "spot_search_keywords");
        double confidence = getJsonDouble(businessObject, "confidence", -1);
        String reason = getJsonString(businessObject, "reason");
        String displayAnimeTitle = animeNames.isEmpty()
                ? "AI 待确认作品"
                : chooseFirstNonBlank(animeNames.toArray(new String[0]));
        return new ParsedResult(
                animeNames,
                displayAnimeTitle,
                locationName,
                description,
                isDomestic,
                visualKeywords,
                spotSearchKeywords,
                confidence,
                reason,
                animeCandidates,
                getJsonString(businessObject, "personal_correction_work")
        );
    }

    private JsonObject parseBusinessJson(String rawReply) {
        String normalizedReply = stripMarkdownCodeFence(rawReply).trim();
        try {
            JsonObject businessObject = JsonParser.parseString(normalizedReply).getAsJsonObject();
            if (!looksLikeBusinessResult(businessObject)) {
                throw new IllegalStateException("模型返回缺少 anime_names 等关键字段");
            }
            return businessObject;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("模型返回的业务 JSON 解析失败", e);
        }
    }

    private String stripMarkdownCodeFence(String rawReply) {
        String normalized = rawReply.replace("\r\n", "\n").trim();
        if (normalized.startsWith("```")) {
            normalized = normalized.replaceFirst("^```(?:json)?\\s*", "");
            normalized = normalized.replaceFirst("\\s*```$", "");
        }
        return normalized.trim();
    }

    private boolean looksLikeBusinessResult(JsonObject jsonObject) {
        return jsonObject.has("anime_names")
                || jsonObject.has("anime_candidates")
                || jsonObject.has("location_name")
                || jsonObject.has("description")
                || jsonObject.has("is_domestic");
    }

    private String getJsonString(JsonObject jsonObject, String key) {
        if (jsonObject == null || key == null || !jsonObject.has(key) || jsonObject.get(key).isJsonNull()) {
            return "";
        }
        try {
            return jsonObject.get(key).getAsString().trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    private List<String> getJsonStringList(JsonObject jsonObject, String key) {
        List<String> results = new ArrayList<>();
        if (jsonObject == null || key == null || !jsonObject.has(key) || jsonObject.get(key).isJsonNull()) {
            return results;
        }
        try {
            JsonArray jsonArray = jsonObject.getAsJsonArray(key);
            for (JsonElement jsonElement : jsonArray) {
                if (jsonElement == null || jsonElement.isJsonNull()) {
                    continue;
                }
                String name = normalizeAnimeKeyword(jsonElement.getAsString());
                if (isBlank(name) || results.contains(name)) {
                    continue;
                }
                results.add(name);
            }
        } catch (Exception ignored) {
            return results;
        }
        return results;
    }

    private boolean getJsonBoolean(JsonObject jsonObject, String key) {
        if (jsonObject == null || key == null || !jsonObject.has(key) || jsonObject.get(key).isJsonNull()) {
            return false;
        }
        try {
            JsonElement jsonElement = jsonObject.get(key);
            if (jsonElement.isJsonPrimitive() && jsonElement.getAsJsonPrimitive().isBoolean()) {
                return jsonElement.getAsBoolean();
            }
            return Boolean.parseBoolean(jsonElement.getAsString().trim());
        } catch (Exception ignored) {
            return false;
        }
    }

    private double getJsonDouble(JsonObject jsonObject, String key, double fallback) {
        if (jsonObject == null || key == null || !jsonObject.has(key) || jsonObject.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return jsonObject.get(key).getAsDouble();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private void bindLocationMapEntry(String locationName) {
        bindLocationMapEntry(locationName, locationName);
    }

    private void bindLocationMapEntry(String locationName, String displayText) {
        if (isBlank(locationName)) {
            clearLocationMapEntry();
            return;
        }
        tvLocationName.setText(chooseFirstNonBlank(displayText, locationName));
        tvLocationName.setTextColor(getResultModePrimaryColor());
        tvLocationName.setPaintFlags(tvLocationName.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        tvLocationName.setClickable(true);
        tvLocationName.setOnClickListener(view -> {
            if (locationSearchClient != null && lastParsedResult != null && !lastParsedResult.isDomestic
                    && locationName.equals(lastParsedResult.locationName) && currentNavigationTarget == null) {
                requestAnimeLocationChoices(locationName, lastParsedResult, activeSearchGeneration);
            } else {
                openMap(locationName);
            }
        });
    }

    private void clearLocationMapEntry() {
        tvLocationName.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        tvLocationName.setPaintFlags(tvLocationName.getPaintFlags() & ~Paint.UNDERLINE_TEXT_FLAG);
        tvLocationName.setClickable(false);
        tvLocationName.setOnClickListener(null);
    }

    private void clearLocationRoutingState() {
        pendingLocationPermissionSearchGeneration = -1;
        currentDeviceLocation = null;
        currentNavigationTarget = null;
        animeLocationLookupPending = false;
    }

    private void applyResultModeVisualStyle(ResultMode resultMode) {
        if (resultMode == ResultMode.DOMESTIC) {
            applyDomesticResultVisualStyle();
        } else if (resultMode == ResultMode.OVERSEAS) {
            applyAnimeResultVisualStyle();
        } else {
            applyNeutralResultVisualStyle();
        }
    }

    private void applyAnimeResultVisualStyle() {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        int primary = palette.primary;
        int title = palette.textPrimary;
        if (cardResult != null) {
            cardResult.setCardBackgroundColor(palette.isDark ? palette.surface : Color.parseColor("#F8FAFF"));
            cardResult.setStrokeColor(palette.isDark ? palette.stroke : Color.parseColor("#CAD5FF"));
            cardResult.setStrokeWidth(dp(1));
        }
        if (chipResultState != null) {
            applyChipStyle(
                    chipResultState,
                    palette.isDark ? Color.parseColor("#1D3836") : Color.parseColor("#E3F9F3"),
                    palette.isDark ? Color.parseColor("#4ADE80") : Color.parseColor("#149E80")
            );
        }
        if (chipConfidence != null) {
            applyChipStyle(
                    chipConfidence,
                    palette.isDark ? Color.parseColor("#34243E") : Color.parseColor("#FFF0F6"),
                    palette.isDark ? Color.parseColor("#FF80B5") : Color.parseColor("#DB2777")
            );
        }
        if (tvAnimeTitle != null) {
            tvAnimeTitle.setTextColor(title);
            tvAnimeTitle.setTextSize(22);
        }
        if (tvLocationName != null) {
            tvLocationName.setTextColor(primary);
        }
        if (layoutNextStepHint != null) {
            if (palette.isDark) {
                android.graphics.drawable.GradientDrawable hintBg = new android.graphics.drawable.GradientDrawable();
                hintBg.setCornerRadius(dp(16));
                hintBg.setColor(palette.surfaceElevated);
                hintBg.setStroke(dp(1), palette.stroke);
                layoutNextStepHint.setBackground(hintBg);
            } else {
                layoutNextStepHint.setBackgroundResource(R.drawable.bg_next_step_anime);
            }
        }
        if (tvNextStepHint != null) {
            tvNextStepHint.setTextColor(palette.isDark ? palette.textBody : Color.parseColor("#34406B"));
        }
        if (tvOverseasBadge != null) {
            tvOverseasBadge.setText("圣地巡礼");
        }
        applySubPanelTheme(palette);
        styleResultActionButtons(
                palette.primaryButtonBg,
                palette.primaryButtonFg,
                palette.softPrimaryBg,
                primary
        );
    }

    private void applyDomesticResultVisualStyle() {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        int domesticPrimary = palette.isDark ? Color.parseColor("#4ADE80") : Color.parseColor("#2F7D56");
        int domesticButton = Color.parseColor("#2F7D56");
        int domesticTitle = palette.isDark ? palette.textPrimary : Color.parseColor("#254B35");
        int domesticAccent = palette.isDark ? Color.parseColor("#FBBF24") : Color.parseColor("#E07A3F");
        if (cardResult != null) {
            cardResult.setCardBackgroundColor(palette.isDark ? palette.surface : Color.parseColor("#FFFDF8"));
            cardResult.setStrokeColor(palette.isDark ? palette.stroke : Color.parseColor("#E8DDCC"));
            cardResult.setStrokeWidth(dp(1));
        }
        if (chipResultState != null) {
            applyChipStyle(
                    chipResultState,
                    palette.isDark ? Color.parseColor("#1D382B") : Color.parseColor("#EAF6EE"),
                    domesticPrimary
            );
        }
        if (chipConfidence != null) {
            applyChipStyle(
                    chipConfidence,
                    palette.isDark ? Color.parseColor("#3A2B1D") : Color.parseColor("#FFF1E6"),
                    domesticAccent
            );
        }
        if (tvAnimeTitle != null) {
            tvAnimeTitle.setTextColor(domesticTitle);
            tvAnimeTitle.setTextSize(23);
        }
        if (tvLocationName != null) {
            tvLocationName.setTextColor(domesticPrimary);
        }
        if (layoutNextStepHint != null) {
            if (palette.isDark) {
                android.graphics.drawable.GradientDrawable hintBg = new android.graphics.drawable.GradientDrawable();
                hintBg.setCornerRadius(dp(16));
                hintBg.setColor(Color.parseColor("#2B2317"));
                hintBg.setStroke(dp(1), Color.parseColor("#574429"));
                layoutNextStepHint.setBackground(hintBg);
            } else {
                layoutNextStepHint.setBackgroundResource(R.drawable.bg_next_step_domestic);
            }
        }
        if (tvNextStepHint != null) {
            tvNextStepHint.setTextColor(palette.isDark ? Color.parseColor("#FDE68A") : Color.parseColor("#6B4A25"));
        }
        if (tvDomesticBadge != null) {
            tvDomesticBadge.setText("国内旅行");
        }
        applySubPanelTheme(palette);
        styleResultActionButtons(
                domesticButton,
                Color.WHITE,
                palette.isDark ? Color.parseColor("#1D382B") : Color.parseColor("#EAF6EE"),
                domesticPrimary
        );
    }

    private void applyNeutralResultVisualStyle() {
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        int primary = palette.primary;
        if (cardResult != null) {
            cardResult.setCardBackgroundColor(palette.surface);
            cardResult.setStrokeColor(palette.stroke);
            cardResult.setStrokeWidth(dp(1));
        }
        if (chipResultState != null) {
            applyChipStyle(
                    chipResultState,
                    palette.isDark ? Color.parseColor("#1D3836") : ContextCompat.getColor(this, R.color.chip_match_background),
                    palette.isDark ? Color.parseColor("#4ADE80") : ContextCompat.getColor(this, R.color.accent_match)
            );
        }
        if (chipConfidence != null) {
            applyChipStyle(
                    chipConfidence,
                    palette.softPrimaryBg,
                    primary
            );
        }
        if (tvAnimeTitle != null) {
            tvAnimeTitle.setTextColor(palette.textPrimary);
            tvAnimeTitle.setTextSize(22);
        }
        if (tvLocationName != null) {
            tvLocationName.setTextColor(palette.textSecondary);
        }
        if (layoutNextStepHint != null) {
            if (palette.isDark) {
                android.graphics.drawable.GradientDrawable hintBg = new android.graphics.drawable.GradientDrawable();
                hintBg.setCornerRadius(dp(16));
                hintBg.setColor(palette.surfaceElevated);
                hintBg.setStroke(dp(1), palette.stroke);
                layoutNextStepHint.setBackground(hintBg);
            } else {
                layoutNextStepHint.setBackgroundResource(R.drawable.bg_next_step_neutral);
            }
        }
        if (tvNextStepHint != null) {
            tvNextStepHint.setTextColor(palette.textBody);
        }
        applySubPanelTheme(palette);
        styleResultActionButtons(
                palette.primaryButtonBg,
                palette.primaryButtonFg,
                palette.softPrimaryBg,
                primary
        );
    }

    private void applySubPanelTheme(AppThemeStyler.Palette palette) {
        if (layoutWorkInfo != null) {
            android.graphics.drawable.GradientDrawable workBg = new android.graphics.drawable.GradientDrawable();
            workBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            workBg.setCornerRadius(dp(18));
            workBg.setColor(palette.isDark ? palette.surfaceElevated : Color.parseColor("#F3F5FF"));
            workBg.setStroke(dp(1), palette.isDark ? palette.stroke : Color.parseColor("#D6DFFF"));
            layoutWorkInfo.setBackground(workBg);
            if (tvWorkInfo != null) {
                tvWorkInfo.setTextColor(palette.textBody);
            }
            TextView workTitle = findOptionalViewByName("tvWorkInfoTitle");
            if (workTitle != null) {
                workTitle.setTextColor(palette.primary);
            }
        }
        if (layoutAnimeRematch != null) {
            android.graphics.drawable.GradientDrawable rematchBg = new android.graphics.drawable.GradientDrawable();
            rematchBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            rematchBg.setCornerRadius(dp(20));
            rematchBg.setColor(palette.isDark ? palette.surfaceElevated : Color.parseColor("#F6F8FF"));
            rematchBg.setStroke(dp(1), palette.stroke);
            layoutAnimeRematch.setBackground(rematchBg);
            TextView hintTitle = findOptionalViewByName("tvManualAnimeHint");
            if (hintTitle != null) {
                hintTitle.setTextColor(palette.textPrimary);
            }
            TextView hintDesc = findOptionalViewByName("tvManualAnimeDescription");
            if (hintDesc != null) {
                hintDesc.setTextColor(palette.textSecondary);
            }
            if (ivAnimeRematchChevron != null) {
                ivAnimeRematchChevron.setImageTintList(ColorStateList.valueOf(palette.primary));
            }
            if (chipQuickFillDetectedWork != null) {
                chipQuickFillDetectedWork.setChipBackgroundColor(ColorStateList.valueOf(palette.softPrimaryBg));
                chipQuickFillDetectedWork.setTextColor(palette.primary);
                chipQuickFillDetectedWork.setChipStrokeColor(ColorStateList.valueOf(palette.stroke));
            }
            ColorStateList boxStrokeStates = new ColorStateList(
                    new int[][] {
                            new int[] {android.R.attr.state_focused},
                            new int[] {}
                    },
                    new int[] {palette.primary, palette.stroke}
            );
            for (TextInputLayout inputLayout : new TextInputLayout[] {tilManualAnimeName, tilManualLocationName}) {
                if (inputLayout != null) {
                    inputLayout.setBoxBackgroundColor(palette.surface);
                    inputLayout.setBoxStrokeColorStateList(boxStrokeStates);
                    inputLayout.setDefaultHintTextColor(ColorStateList.valueOf(palette.textSecondary));
                    inputLayout.setHintTextColor(ColorStateList.valueOf(palette.primary));
                    inputLayout.setEndIconTintList(ColorStateList.valueOf(palette.textSecondary));
                }
            }
            for (EditText input : new EditText[] {etManualAnimeName, etManualLocationName}) {
                if (input != null) {
                    input.setTextColor(palette.textPrimary);
                    input.setHintTextColor(palette.textSecondary);
                }
            }
        }
        if (btnCopyDomesticAddress != null) {
            int copyFg = palette.isDark ? Color.parseColor("#4ADE80") : Color.parseColor("#35684A");
            int copyBg = palette.isDark ? Color.parseColor("#1D382B") : Color.parseColor("#EAF6EE");
            int copyStroke = palette.isDark ? Color.parseColor("#2E5C45") : Color.parseColor("#C6E2CF");
            btnCopyDomesticAddress.setTextColor(copyFg);
            btnCopyDomesticAddress.setIconTint(ColorStateList.valueOf(copyFg));
            btnCopyDomesticAddress.setBackgroundTintList(ColorStateList.valueOf(copyBg));
            btnCopyDomesticAddress.setStrokeColor(ColorStateList.valueOf(copyStroke));
        }
    }

    private void applyChipStyle(Chip chip, int backgroundColor, int textColor) {
        chip.setChipBackgroundColor(ColorStateList.valueOf(backgroundColor));
        chip.setTextColor(textColor);
    }

    private void styleResultActionButtons(
            int primaryBgColor,
            int primaryFgColor,
            int subtleBackgroundColor,
            int subtleTextColor
    ) {
        if (btnSaveRecord != null) {
            btnSaveRecord.setBackgroundTintList(ColorStateList.valueOf(primaryBgColor));
            btnSaveRecord.setTextColor(primaryFgColor);
            btnSaveRecord.setIconTint(ColorStateList.valueOf(primaryFgColor));
        }
        if (btnConfirmAnimeResult != null) {
            btnConfirmAnimeResult.setBackgroundTintList(ColorStateList.valueOf(primaryBgColor));
            btnConfirmAnimeResult.setTextColor(primaryFgColor);
            btnConfirmAnimeResult.setIconTint(ColorStateList.valueOf(primaryFgColor));
        }
        if (btnNextOption != null) {
            btnNextOption.setTextColor(subtleTextColor);
            btnNextOption.setIconTint(ColorStateList.valueOf(subtleTextColor));
            btnNextOption.setBackgroundTintList(ColorStateList.valueOf(subtleBackgroundColor));
            btnNextOption.setStrokeColor(ColorStateList.valueOf(Color.argb(
                    80,
                    Color.red(primaryBgColor),
                    Color.green(primaryBgColor),
                    Color.blue(primaryBgColor)
            )));
        }
    }

    private int getResultModePrimaryColor() {
        if (currentResultMode == ResultMode.DOMESTIC) {
            return Color.parseColor("#2F7D56");
        }
        if (currentResultMode == ResultMode.OVERSEAS) {
            return getThemePrimaryColor();
        }
        return getThemePrimaryColor();
    }

    private void setReferenceImageVisibility(int visibility) {
        if (visibility != View.VISIBLE) {
            currentSceneReference = null;
            Glide.with(this).clear(ivResultReference);
        }
        ivResultReference.setVisibility(visibility);
        View frame = findViewById(R.id.cardReferenceFrame);
        if (frame != null) {
            frame.setVisibility(visibility);
        }
        View compareRow = findOptionalViewByName("layoutUserShotCompare");
        ImageView compareShot = findOptionalViewByName("ivUserShotCompare");
        if (compareRow != null && compareShot != null) {
            if (visibility == View.VISIBLE && selectedImageUri != null) {
                compareRow.setVisibility(View.VISIBLE);
                Glide.with(this)
                        .load(selectedImageUri)
                        .centerCrop()
                        .into(compareShot);
            } else {
                Glide.with(this).clear(compareShot);
                compareRow.setVisibility(View.GONE);
            }
        }
        if (visibility == View.VISIBLE) {
            startReferenceCompareHintPulse();
        } else {
            stopReferenceCompareHintPulse();
        }
    }

    private void startReferenceCompareHintPulse() {
        View hintBadge = findOptionalViewByName("tvReferenceCompareHint");
        if (hintBadge == null || !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        if (referenceCompareHintAnimator != null && referenceCompareHintAnimator.isRunning()) {
            return;
        }
        referenceCompareHintAnimator = ObjectAnimator.ofFloat(hintBadge, "alpha", 1f, 0.72f, 1f);
        referenceCompareHintAnimator.setDuration(2200L);
        referenceCompareHintAnimator.setRepeatCount(ValueAnimator.INFINITE);
        referenceCompareHintAnimator.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        referenceCompareHintAnimator.start();
    }

    private void stopReferenceCompareHintPulse() {
        if (referenceCompareHintAnimator != null) {
            referenceCompareHintAnimator.cancel();
            referenceCompareHintAnimator = null;
        }
        View hintBadge = findOptionalViewByName("tvReferenceCompareHint");
        if (hintBadge != null) {
            hintBadge.setAlpha(1f);
        }
    }

    private void toggleCommentaryExpanded() {
        commentaryExpanded = !commentaryExpanded;
        if (cardResult != null && ValueAnimator.areAnimatorsEnabled() && cardResult.isAttachedToWindow()) {
            TransitionSet transition = new TransitionSet()
                    .setOrdering(TransitionSet.ORDERING_TOGETHER)
                    .addTransition(new ChangeBounds())
                    .addTransition(new Fade())
                    .setDuration(220L);
            TransitionManager.beginDelayedTransition(cardResult, transition);
        }
        updateCommentaryDisclosure(true);
    }

    private void updateCommentaryDisclosure() {
        updateCommentaryDisclosure(false);
    }

    private void updateCommentaryDisclosure(boolean animateChevron) {
        boolean collapsible = currentResultMode == ResultMode.OVERSEAS;
        boolean collapsed = collapsible && !commentaryExpanded;
        tvResultSummary.setMaxLines(collapsed ? 3 : Integer.MAX_VALUE);
        tvResultSummary.setEllipsize(collapsed ? android.text.TextUtils.TruncateAt.END : null);
        if (tvCommentaryLabel != null) {
            tvCommentaryLabel.setText(commentaryExpanded ? "AI 解说 · 收起" : "AI 解说 · 展开");
            ViewCompat.setStateDescription(tvCommentaryLabel, commentaryExpanded ? "已展开" : "已收起");
        }
        if (viewCommentaryFadeMask != null) {
            viewCommentaryFadeMask.setVisibility(collapsed ? View.VISIBLE : View.GONE);
        }
        if (ivCommentaryChevron != null) {
            float targetRotation = commentaryExpanded ? 180f : 0f;
            ivCommentaryChevron.animate().cancel();
            if (animateChevron && ValueAnimator.areAnimatorsEnabled() && ivCommentaryChevron.isAttachedToWindow()) {
                ivCommentaryChevron.animate()
                        .rotation(targetRotation)
                        .setDuration(220L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .start();
            } else {
                ivCommentaryChevron.setRotation(targetRotation);
            }
        }
    }

    private void switchResultMode(ResultMode resultMode) {
        commentaryExpanded = false;
        currentResultMode = resultMode;
        updateCommentaryDisclosure(false);
        applyResultModeVisualStyle(resultMode);
        if (layoutOverseasContent != null) {
            layoutOverseasContent.setVisibility(resultMode == ResultMode.DOMESTIC ? View.GONE : View.VISIBLE);
        }
        if (layoutDomesticContent != null) {
            layoutDomesticContent.setVisibility(resultMode == ResultMode.DOMESTIC ? View.VISIBLE : View.GONE);
        }
        if (layoutWorkInfo != null && resultMode != ResultMode.OVERSEAS) {
            layoutWorkInfo.setVisibility(View.GONE);
        }
        int commentaryVisibility = resultMode == ResultMode.OVERSEAS ? View.VISIBLE : View.GONE;
        if (tvCommentaryLabel != null) {
            tvCommentaryLabel.setVisibility(commentaryVisibility);
        }
        if (layoutCommentaryHeader != null) {
            layoutCommentaryHeader.setVisibility(commentaryVisibility);
        }
        if (ivCommentaryChevron != null) {
            ivCommentaryChevron.setVisibility(commentaryVisibility);
        }
        if (tvDesc != null) {
            tvDesc.setVisibility(resultMode == ResultMode.OVERSEAS && !isBlank(tvDesc.getText().toString())
                    ? View.VISIBLE
                    : View.GONE);
        }
        updateManualAnimeRematchVisibility();
        updateConfirmAnimeResultButtonState();
        updateNavigateButtonState();
        updateNextOptionButtonState();
        if (resultMode != ResultMode.NONE) {
            hideRecentRecognitionStrip();
        }
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private String getPreferredLocationDisplayName(String fallbackName) {
        if (currentNavigationTarget != null) {
            return chooseFirstNonBlank(
                    currentNavigationTarget.displayName,
                    currentNavigationTarget.address,
                    fallbackName,
                    "地点待确认"
            );
        }
        return chooseFirstNonBlank(fallbackName, "地点待确认");
    }

    private String buildNavigationHint(String baseHint) {
        List<String> lines = new ArrayList<>();
        if (!isBlank(baseHint)) {
            lines.add(baseHint);
        }
        if (currentNavigationTarget != null && !isBlank(currentNavigationTarget.address)) {
            lines.add("定位地址：" + currentNavigationTarget.address);
        }
        if (currentDeviceLocation != null && currentDeviceLocation.hasCoordinates()) {
            lines.add("已获取当前设备位置，可直接规划路线导航。");
        }
        return joinLines(lines);
    }

    private String buildDomesticIntroduction(ParsedResult parsedResult, boolean fromGateway) {
        List<String> lines = new ArrayList<>();
        if (!isBlank(parsedResult.summary)) {
            lines.add(parsedResult.summary);
        } else {
            lines.add("AI 已识别出该景点，但暂未生成更详细的旅行介绍。");
        }
        if (fromGateway && currentNavigationTarget != null && !isBlank(currentNavigationTarget.address)) {
            lines.add("推荐地址：" + currentNavigationTarget.address);
        }
        if (currentDeviceLocation != null && currentDeviceLocation.hasCoordinates()) {
            lines.add("已获取你的当前位置，可直接点击下方按钮进行导航。");
        }
        return joinLines(lines);
    }

    private String buildDomesticRecordDescription(ParsedResult parsedResult, String locationDisplayName) {
        List<String> lines = new ArrayList<>();
        lines.add("景点名称：" + locationDisplayName);
        if (currentNavigationTarget != null && !isBlank(currentNavigationTarget.address)) {
            lines.add("景点地址：" + currentNavigationTarget.address);
        }
        if (!isBlank(parsedResult.summary)) {
            lines.add("");
            lines.add("旅行介绍：" + parsedResult.summary);
        }
        return joinLines(lines);
    }

    private void navigateCurrentSpot() {
        String locationName = getPreferredLocationDisplayName(
                lastParsedResult != null ? lastParsedResult.locationName : currentLocation
        );
        openMap(locationName);
        syncManagementFavoriteRoute(locationName);
    }

    private void syncManagementFavoriteRoute(@Nullable String fallbackLocationName) {
        if (tourInfoApiClient == null) {
            return;
        }
        String routeLocationName = chooseFirstNonBlank(
                currentNavigationTarget != null ? currentNavigationTarget.displayName : null,
                fallbackLocationName,
                currentLocation,
                lastParsedResult != null ? lastParsedResult.locationName : null
        );
        if (isBlank(routeLocationName)) {
            return;
        }
        String routeSummary = chooseFirstNonBlank(
                currentNavigationTarget != null ? currentNavigationTarget.address : null,
                lastParsedResult != null ? lastParsedResult.summary : null,
                "APP 地图导航触发的路线收藏"
        );
        TourInfoApiClient.RouteFavoritePayload payload = new TourInfoApiClient.RouteFavoritePayload()
                .put("app_user_id", getCurrentManagementAppUserId())
                .put("route_name", routeLocationName + " 导航路线")
                .put("route_summary", routeSummary)
                .put("location_ids", "")
                .put("total_distance", 0)
                .put("estimated_minutes", 0);
        tourInfoApiClient.favoriteRoute(payload, getCurrentManagementAuthToken(), new TourInfoApiClient.ApiCallback<TourFavoriteRouteResult>() {
            @Override
            public void onSuccess(TourFavoriteRouteResult data) {
                Log.d(DEBUG_TAG, "management route favorite synced");
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                Log.d(DEBUG_TAG, "management route favorite skipped: " + exception.getMessage());
            }
        });
    }

    private void openMap(String locationName) {
        openMap(locationName, true);
    }

    private void openMap(String locationName, boolean useSelectedDestination) {
        if (locationName == null || locationName.trim().isEmpty()) {
            return;
        }
        try {
            if (useSelectedDestination && currentNavigationTarget != null && currentNavigationTarget.hasCoordinates()) {
                openPreciseMap(locationName);
                return;
            }
            String query = Uri.encode(locationName);
            Uri gmmIntentUri = Uri.parse("geo:0,0?q=" + query);
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, gmmIntentUri);
            if (mapIntent.resolveActivity(getPackageManager()) != null) {
                startActivity(mapIntent);
                return;
            }
            Intent webIntent = new Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/search/?api=1&query=" + query)
            );
            startActivity(webIntent);
        } catch (Exception e) {
            Log.e(DEBUG_TAG, "打开地图失败: " + locationName, e);
            showToast("打开地图失败，请稍后重试");
        }
    }

    private void openGooglePlaceDirections(LocationSearchClient.LocationResult place) {
        Uri uri = Uri.parse("https://www.google.com/maps/dir/").buildUpon()
                .appendQueryParameter("api", "1")
                .appendQueryParameter("destination", place.getName())
                .appendQueryParameter("destination_place_id", place.getGooglePlaceId())
                .appendQueryParameter("travelmode", "walking")
                .build();
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (android.content.ActivityNotFoundException exception) {
            showToast("无法打开 Google Maps，请稍后重试");
        }
    }

    private void openPreciseMap(String fallbackLocationName) {
        String locationLabel = Uri.encode(getPreferredLocationDisplayName(fallbackLocationName));
        double latitude = currentNavigationTarget.latitude;
        double longitude = currentNavigationTarget.longitude;
        // A generic geo: intent doesn't state WGS84/GCJ-02. For domestic points
        // delegate by verified name/address until a vendor conversion is ready.
        if (lastParsedResult != null && lastParsedResult.isDomestic) {
            String query = Uri.encode(chooseFirstNonBlank(currentNavigationTarget.address,
                    currentNavigationTarget.displayName, fallbackLocationName));
            Intent search = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + query));
            if (search.resolveActivity(getPackageManager()) != null) startActivity(search);
            else startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + query)));
            return;
        }
        StringBuilder directionsUrl = new StringBuilder("https://www.google.com/maps/dir/?api=1");
        if (currentDeviceLocation != null && currentDeviceLocation.hasCoordinates()) {
            directionsUrl.append("&origin=")
                    .append(currentDeviceLocation.latitude)
                    .append(",")
                    .append(currentDeviceLocation.longitude);
        }
        directionsUrl.append("&destination=")
                .append(latitude)
                .append(",")
                .append(longitude)
                .append("&travelmode=driving");
        Intent webIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(directionsUrl.toString()));
        startActivity(webIntent);
    }

    private String buildResultQualityLabel(@Nullable ParsedResult parsedResult, String normalLabel) {
        if (parsedResult == null) {
            return normalLabel;
        }
        if (isLowConfidenceResult(parsedResult)) {
            return "低置信度，建议确认";
        }
        if (parsedResult.confidence >= 0) {
            return normalLabel + " " + Math.round(parsedResult.confidence * 100) + "%";
        }
        return normalLabel;
    }

    private String buildResultGuidance(
            @Nullable ParsedResult parsedResult,
            boolean hasCandidateSpots,
            boolean noSpotCandidates
    ) {
        return buildResultGuidance(parsedResult, hasCandidateSpots, noSpotCandidates, false);
    }

    private String buildResultGuidance(
            @Nullable ParsedResult parsedResult,
            boolean hasCandidateSpots,
            boolean noSpotCandidates,
            boolean automaticAnimeRoute
    ) {
        if (parsedResult == null) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        // The auto prompt can explain why it ruled out the other route. Show the chosen
        // route in the result badge and keep the photo description as the evidence here.
        if (!automaticAnimeRoute && !isBlank(parsedResult.reason)) {
            lines.add("判断依据：" + parsedResult.reason);
        }
        if (noSpotCandidates) {
            lines.add("未找到可靠巡礼点：可以更换作品名，或补充更具体的地点线索后重新匹配。");
        } else if (isLowConfidenceResult(parsedResult)) {
            if (currentResultMode == ResultMode.OVERSEAS) {
                lines.add(hasCandidateSpots
                        ? "低置信度：建议先点“换一个结果”核对其他候选；没有合适结果时再输入作品名重新匹配。"
                        : "低置信度：建议输入正确作品名，让 AI 结合当前图片重新匹配巡礼地点。");
            } else if (currentIdentifyMode == IdentifyMode.AUTO) {
                lines.add("低置信度：可从侧边栏切换到动漫巡礼或国内旅行后再识别。");
            } else {
                lines.add("低置信度：建议重新上传更清晰图片，或切换更合适的识别模式。");
            }
        }
        return joinLines(lines);
    }

    private boolean isLowConfidenceResult(@Nullable ParsedResult parsedResult) {
        if (parsedResult == null) {
            return false;
        }
        if (parsedResult.confidence >= 0.75) {
            return false;
        }
        if (parsedResult.confidence >= 0 && parsedResult.confidence < 0.55) {
            return true;
        }
        return containsUncertainText(parsedResult.locationName)
                || containsUncertainText(parsedResult.summary)
                || containsUncertainText(parsedResult.reason);
    }

    private boolean containsUncertainText(String value) {
        if (isBlank(value)) {
            return false;
        }
        String normalized = value.trim();
        return normalized.contains("待确认")
                || normalized.contains("无法确认")
                || normalized.contains("不确定")
                || normalized.equals("地点待确认")
                || normalized.equals("地点线索待确认");
    }

    private void scrollToView(@Nullable View targetView) {
        if (scrollContent == null || targetView == null) {
            return;
        }
        scrollContent.post(() -> {
            Rect rect = new Rect();
            targetView.getDrawingRect(rect);
            scrollContent.offsetDescendantRectToMyCoords(targetView, rect);
            scrollContent.smoothScrollTo(0, Math.max(0, rect.top - dp(12)));
        });
    }

    private void updateCurrentResultSnapshot(
            String animeName,
            String locationName,
            String description,
            String referenceImageUrl
    ) {
        currentAnimeName = animeName;
        currentLocation = locationName;
        currentDesc = description;
        currentLocalUri = selectedImageUri != null ? selectedImageUri.toString() : null;
        currentReferenceUrl = referenceImageUrl;
        hasSavedCurrentRecord = false;
        updateSaveRecordButtonState();
        appendManagementSupplementToDescription(lastManagementSupplementText);
        persistRecentRecognitionSnapshot(animeName, locationName, description);
    }

    private void persistRecentRecognitionSnapshot(
            @Nullable String animeName,
            @Nullable String locationName,
            @Nullable String description
    ) {
        if (selectedImageUri == null) {
            return;
        }
        if (isBlank(animeName) && isBlank(locationName)) {
            return;
        }
        String modeName = currentResultMode == ResultMode.DOMESTIC
                ? IdentifyMode.DOMESTIC.name()
                : currentResultMode == ResultMode.OVERSEAS
                        ? IdentifyMode.ANIME.name()
                        : currentIdentifyMode.name();
        RecentRecognitionHelper.Snapshot snapshot = new RecentRecognitionHelper.Snapshot(
                selectedImageUri.toString(),
                animeName,
                locationName,
                description,
                modeName,
                System.currentTimeMillis()
        );
        if (RecentRecognitionHelper.save(this, snapshot)) {
            latestRecentRecognition = snapshot;
            PilgrimAppWidgetProvider.requestRefresh(this);
        }
    }

    private void hideRecentRecognitionStrip() {
        if (cardRecentRecognition != null) {
            cardRecentRecognition.setVisibility(View.GONE);
        }
    }

    private void refreshRecentRecognitionStrip() {
        if (cardRecentRecognition == null) {
            return;
        }
        boolean resultVisible = cardResult != null && cardResult.getVisibility() == View.VISIBLE;
        if (resultVisible || hasLoadedPreviewImage || selectedImageUri != null) {
            cardRecentRecognition.setVisibility(View.GONE);
            return;
        }
        RecentRecognitionHelper.Snapshot snapshot = RecentRecognitionHelper.load(this);

        if (snapshot == null || !snapshot.hasDisplayContent()) {
            cardRecentRecognition.setVisibility(View.GONE);
            return;
        }
        if (tvRecentSummary != null) {
            tvRecentSummary.setText(RecentRecognitionHelper.buildDisplaySummary(snapshot));
        }
        if (tvRecentTime != null) {
            String relativeTime = RecentRecognitionHelper.formatRelativeTime(
                    snapshot.timestampMs,
                    System.currentTimeMillis()
            );
            tvRecentTime.setText(relativeTime.isEmpty()
                    ? "最近识别"
                    : "最近识别 · " + relativeTime);
        }
        if (ivRecentThumb != null) {
            Uri thumbUri = snapshot.photoUri.isEmpty() ? null : Uri.parse(snapshot.photoUri);
            if (thumbUri != null && MainMediaBitmapHelper.canOpenImageUri(this, thumbUri)) {
                ivRecentThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                ivRecentThumb.setImageTintList(null);
                ivRecentThumb.setPadding(0, 0, 0, 0);
                Glide.with(this)
                        .load(thumbUri)
                        .centerCrop()
                        .into(ivRecentThumb);
            } else {
                Glide.with(this).clear(ivRecentThumb);
                ivRecentThumb.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                int pad = dp(10);
                ivRecentThumb.setPadding(pad, pad, pad, pad);
                ivRecentThumb.setImageResource(R.drawable.ic_gallery_photo);
                AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
                ivRecentThumb.setImageTintList(ColorStateList.valueOf(palette.primary));
            }
        }
        applyRecentRecognitionTheme(AppThemeStyler.paletteForKey(this, colorTheme));
        cardRecentRecognition.setVisibility(View.VISIBLE);
    }

    private void applyRecentRecognitionTheme(@NonNull AppThemeStyler.Palette palette) {
        if (cardRecentRecognition != null) {
            cardRecentRecognition.setCardBackgroundColor(palette.surfaceElevated);
            cardRecentRecognition.setStrokeColor(withAlpha(palette.stroke, palette.isDark ? 190 : 215));
            cardRecentRecognition.setStrokeWidth(dp(1));
            cardRecentRecognition.setCardElevation(0f);
        }
        if (ivRecentThumb != null) {
            ivRecentThumb.setBackgroundColor(palette.placeholderBg);
        }
        if (tvRecentSummary != null) {
            tvRecentSummary.setTextColor(palette.textPrimary);
        }
        if (tvRecentTime != null) {
            tvRecentTime.setTextColor(palette.textSecondary);
        }
        if (tvRecentActionPill != null) {
            android.graphics.drawable.GradientDrawable pillBg = new android.graphics.drawable.GradientDrawable();
            pillBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            pillBg.setCornerRadius(dp(999));
            pillBg.setColor(palette.softPrimaryBg);
            pillBg.setStroke(dp(1), withAlpha(palette.primary, palette.isDark ? 96 : 64));
            tvRecentActionPill.setBackground(pillBg);
            tvRecentActionPill.setTextColor(palette.primary);
        }
        applyMobileIntegrationBannerThemes(palette);
    }

    private void applyMobileIntegrationBannerThemes(@NonNull AppThemeStyler.Palette palette) {
        int borderColor = withAlpha(palette.stroke, palette.isDark ? 190 : 215);
        if (cardRecentScreenshotBanner != null) {
            cardRecentScreenshotBanner.setCardBackgroundColor(palette.surfaceElevated);
            cardRecentScreenshotBanner.setStrokeColor(borderColor);
            cardRecentScreenshotBanner.setStrokeWidth(dp(1));
            cardRecentScreenshotBanner.setCardElevation(0f);
        }
        if (ivRecentScreenshotThumb != null) {
            ivRecentScreenshotThumb.setBackgroundColor(palette.placeholderBg);
        }
        if (tvRecentScreenshotTitle != null) {
            tvRecentScreenshotTitle.setTextColor(palette.textPrimary);
        }
        if (tvRecentScreenshotSub != null) {
            tvRecentScreenshotSub.setTextColor(palette.textSecondary);
        }
        if (btnLoadRecentScreenshot != null) {
            AppThemeStyler.stylePrimaryFilledButton(btnLoadRecentScreenshot, palette);
        }
        if (btnDismissRecentScreenshot != null) {
            btnDismissRecentScreenshot.setTextColor(palette.textSecondary);
        }
        if (cardShareConfirmBanner != null) {
            cardShareConfirmBanner.setCardBackgroundColor(palette.surfaceElevated);
            cardShareConfirmBanner.setStrokeColor(withAlpha(palette.primary, palette.isDark ? 120 : 88));
            cardShareConfirmBanner.setStrokeWidth(dp(1));
            cardShareConfirmBanner.setCardElevation(0f);
        }
        if (tvShareBannerTitle != null) {
            tvShareBannerTitle.setTextColor(palette.textPrimary);
        }
        if (tvShareBannerSub != null) {
            tvShareBannerSub.setTextColor(palette.textSecondary);
        }
        if (btnShareBannerIdentify != null) {
            AppThemeStyler.stylePrimaryFilledButton(btnShareBannerIdentify, palette);
        }
        if (btnShareBannerDismiss != null) {
            btnShareBannerDismiss.setTextColor(palette.textSecondary);
        }
        if (cardPhotoExifBanner != null) {
            cardPhotoExifBanner.setCardBackgroundColor(palette.surfaceElevated);
            cardPhotoExifBanner.setStrokeColor(withAlpha(palette.primary, palette.isDark ? 120 : 88));
            cardPhotoExifBanner.setStrokeWidth(dp(1));
            cardPhotoExifBanner.setCardElevation(0f);
        }
        if (tvPhotoExifTitle != null) {
            tvPhotoExifTitle.setTextColor(palette.textPrimary);
        }
        if (tvPhotoExifSub != null) {
            tvPhotoExifSub.setTextColor(palette.textSecondary);
        }
        if (btnPhotoExifOpenMap != null) {
            btnPhotoExifOpenMap.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btnPhotoExifOpenMap.setStrokeColor(ColorStateList.valueOf(withAlpha(palette.primary, palette.isDark ? 120 : 88)));
            btnPhotoExifOpenMap.setStrokeWidth(dp(1));
            int mapBtnFg = palette.isDark ? palette.textPrimary : palette.primaryButtonBg;
            btnPhotoExifOpenMap.setTextColor(mapBtnFg);
            btnPhotoExifOpenMap.setIconTint(ColorStateList.valueOf(mapBtnFg));
        }
        if (btnPhotoExifCheckin != null) {
            AppThemeStyler.stylePrimaryFilledButton(btnPhotoExifCheckin, palette);
        }
        if (btnPhotoExifDismiss != null) {
            btnPhotoExifDismiss.setTextColor(palette.textSecondary);
        }
        if (btnCropPreviewImage != null) {
            btnCropPreviewImage.setBackgroundTintList(null);
            btnCropPreviewImage.setBackground(createLiquidGlassSurfaceDrawable(
                    palette,
                    999,
                    palette.isDark ? Color.parseColor("#CC141B30") : Color.parseColor("#E8FFFFFF"),
                    withAlpha(palette.primary, palette.isDark ? 150 : 110),
                    withAlpha(Color.WHITE, palette.isDark ? 65 : 220)
            ));
            btnCropPreviewImage.setTextColor(palette.isDark ? Color.WHITE : palette.textPrimary);
        }
        if (btnHomeGhostCamera != null) {
            btnHomeGhostCamera.setBackgroundTintList(null);
            btnHomeGhostCamera.setBackground(createLiquidGlassSurfaceDrawable(
                    palette,
                    14,
                    palette.isDark ? Color.parseColor("#B01A2240") : withAlpha(palette.surfaceElevated, 235),
                    withAlpha(palette.stroke, palette.isDark ? 190 : 215),
                    withAlpha(Color.WHITE, palette.isDark ? 45 : 190)
            ));
            btnHomeGhostCamera.setTextColor(palette.textBody);
            btnHomeGhostCamera.setIconTint(ColorStateList.valueOf(palette.primary));
        }
        if (btnHomeCompareStudio != null) {
            btnHomeCompareStudio.setBackgroundTintList(null);
            btnHomeCompareStudio.setBackground(createLiquidGlassSurfaceDrawable(
                    palette,
                    14,
                    palette.isDark ? Color.parseColor("#B01A2240") : withAlpha(palette.surfaceElevated, 235),
                    withAlpha(palette.stroke, palette.isDark ? 190 : 215),
                    withAlpha(Color.WHITE, palette.isDark ? 45 : 190)
            ));
            btnHomeCompareStudio.setTextColor(palette.textBody);
            btnHomeCompareStudio.setIconTint(ColorStateList.valueOf(palette.primary));
        }
        if (btnBatchIdentifyPick != null) {
            btnBatchIdentifyPick.setBackgroundTintList(null);
            btnBatchIdentifyPick.setBackground(createLiquidGlassSurfaceDrawable(
                    palette,
                    14,
                    palette.isDark ? Color.parseColor("#B01A2240") : withAlpha(palette.surfaceElevated, 235),
                    withAlpha(palette.stroke, palette.isDark ? 190 : 215),
                    withAlpha(Color.WHITE, palette.isDark ? 45 : 190)
            ));
            btnBatchIdentifyPick.setTextColor(palette.textBody);
            btnBatchIdentifyPick.setIconTint(ColorStateList.valueOf(palette.primary));
        }
        if (cardBatchQueueStrip != null) {
            cardBatchQueueStrip.setCardBackgroundColor(palette.surfaceElevated);
            cardBatchQueueStrip.setStrokeColor(withAlpha(palette.primary, palette.isDark ? 120 : 88));
            cardBatchQueueStrip.setStrokeWidth(dp(1));
            cardBatchQueueStrip.setCardElevation(0f);
        }
        if (tvBatchQueueStatus != null) {
            tvBatchQueueStatus.setTextColor(palette.textPrimary);
        }
        if (btnBatchStartAll != null) {
            AppThemeStyler.stylePrimaryFilledButton(btnBatchStartAll, palette);
        }
        if (btnBatchClear != null) {
            btnBatchClear.setTextColor(palette.textSecondary);
        }
    }

    private void handleIncomingSystemIntent(@Nullable Intent intent) {
        ShareIntentHelper.ParsedIncomingIntent parsed = ShareIntentHelper.parseIncomingIntent(intent);
        if (parsed.kind == ShareIntentHelper.ParsedIncomingIntent.Kind.NONE) {
            return;
        }
        String solarSpotName = intent != null
                ? intent.getStringExtra(ShareIntentHelper.EXTRA_SOLAR_SPOT_NAME)
                : "";
        double solarTargetLat = intent != null
                ? intent.getDoubleExtra(ShareIntentHelper.EXTRA_SOLAR_TARGET_LAT, Double.NaN)
                : Double.NaN;
        double solarTargetLng = intent != null
                ? intent.getDoubleExtra(ShareIntentHelper.EXTRA_SOLAR_TARGET_LNG, Double.NaN)
                : Double.NaN;
        ShareIntentHelper.clearHandledIntentExtras(intent);
        if (parsed.kind == ShareIntentHelper.ParsedIncomingIntent.Kind.QUICK_LAUNCH) {
            if (ShareIntentHelper.TARGET_CAMERA.equals(parsed.quickLaunchTarget)) {
                recognitionUiHandler.postDelayed(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        openCamera();
                    }
                }, 180L);
            } else if (ShareIntentHelper.TARGET_DIARY.equals(parsed.quickLaunchTarget)) {
                openPilgrimDiary();
            } else if (ShareIntentHelper.TARGET_AGENT.equals(parsed.quickLaunchTarget)) {
                openAgentAssistant(false, "", "");
            } else if (ShareIntentHelper.TARGET_TRAVEL_PLAN.equals(parsed.quickLaunchTarget)) {
                Intent travelIntent = new Intent(this, TravelPlanActivity.class);
                if (parsed.travelPlanId > 0) {
                    travelIntent.putExtra(TravelPlanActivity.EXTRA_PLAN_ID, parsed.travelPlanId);
                }
                startActivity(travelIntent);
                UiMotionHelper.applyForwardTransition(this);
            } else if (ShareIntentHelper.TARGET_SOLAR_CAMERA.equals(parsed.quickLaunchTarget)) {
                openSolarGhostCameraFromWidget(solarSpotName, solarTargetLat, solarTargetLng);
            }
            return;
        }

        if (parsed.kind == ShareIntentHelper.ParsedIncomingIntent.Kind.SHARED_TEXT) {
            if (!parsed.sharedTextPrompt.isEmpty()) {
                AgentAssistantActivity.launchWithPrefillPrompt(this, null, parsed.sharedTextPrompt);
                UiMotionHelper.applyForwardTransition(this);
            }
            return;
        }

        if (parsed.kind == ShareIntentHelper.ParsedIncomingIntent.Kind.SHARED_IMAGE_BATCH
                && !parsed.sharedImageUris.isEmpty()) {
            loadBatchImageUris(
                    parsed.sharedImageUris,
                    true,
                    ShareIntentHelper.isAutoIdentifyOnShareEnabled(this)
            );
            return;
        }

        if (parsed.kind == ShareIntentHelper.ParsedIncomingIntent.Kind.SHARED_IMAGE
                && parsed.sharedImageUri != null) {
            handleSharedImageUri(parsed.sharedImageUri);
        }
    }

    private void handleSharedImageUri(@NonNull Uri sharedUri) {
        final Context appContext = getApplicationContext();
        final boolean autoIdentify = ShareIntentHelper.isAutoIdentifyOnShareEnabled(this);
        backgroundExecutor.execute(() -> {
            Uri materializedUri = ShareIntentHelper.copySharedImageToPrivateCache(appContext, sharedUri);
            Uri effectiveUri = materializedUri != null ? materializedUri : sharedUri;
            boolean readable = MainMediaBitmapHelper.canOpenImageUri(appContext, effectiveUri);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (!readable) {
                    showToast("无法读取分享的图片，请重试或从相册选择");
                    return;
                }
                clearBatchQueue(false);
                pendingCameraImageUri = null;
                pendingCameraFile = null;
                selectedImageUri = effectiveUri;
                MainMediaBitmapHelper.logUriInfo("System shared image loaded", effectiveUri);
                resetForNewImageSelection();
                renderSelectedImage(effectiveUri);
                lastExternalPhotoSourceUri = sharedUri;
                inspectPhotoExifAsync(effectiveUri, sharedUri);
                if (autoIdentify) {
                    hideShareConfirmBanner();
                    recognitionUiHandler.postDelayed(() -> {
                        if (!isFinishing() && !isDestroyed() && selectedImageUri != null) {
                            startIdentifyFlow();
                        }
                    }, 180L);
                } else {
                    showShareConfirmBanner("已从系统分享载入图片");
                }
            });
        });
    }

    private void updateCropPreviewButtonVisibility() {
        if (btnCropPreviewImage == null) {
            return;
        }
        boolean visible = hasLoadedPreviewImage && !recognitionLoading && selectedImageUri != null;
        btnCropPreviewImage.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void updateBatchEntryButtonVisibility() {
        boolean resultVisible = cardResult != null && cardResult.getVisibility() == View.VISIBLE;
        boolean visible = batchQueue.isEmpty() && !recognitionLoading && !resultVisible;
        if (layoutHomeQuickTools != null) {
            layoutHomeQuickTools.setVisibility(visible ? View.VISIBLE : View.GONE);
        } else if (btnBatchIdentifyPick != null) {
            btnBatchIdentifyPick.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    private void openCompareStudioFromHome(@Nullable View hapticAnchor) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (currentSceneReference != null && selectedImageUri != null && compareDialogController != null) {
            compareDialogController.openFullscreenSceneCompare(hapticAnchor);
            return;
        }
        String defaultTitle = chooseFirstNonBlank(currentAnimeName, confirmedAnimeName, "圣地同框对照");
        String defaultSub = chooseFirstNonBlank(currentLocation, "双图拉帘对照 · 实时同步率");
        activeComparePickerSession = MainCompareDialogController.showCustomComparePickerSheet(
                this,
                colorTheme,
                backgroundExecutor,
                selectedImageUri,
                defaultTitle,
                defaultSub,
                () -> {
                    if (compareCustomImagePickerLauncher != null) {
                        compareCustomImagePickerLauncher.launch("image/*");
                    }
                },
                this::showToast
        );
    }

    private void openAlbumExifScannerSheet() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        AlbumExifScannerSheet.show(this, new AlbumExifScannerSheet.Callback() {
            @Override
            public void onSendToBatchIdentify(@NonNull List<Uri> photoUris, @NonNull String regionLabel) {
                if (photoUris.isEmpty()) {
                    return;
                }
                loadBatchImageUris(photoUris, false, false);
                AppFeedbackBarHelper.show(
                        MainActivity.this,
                        "已载入「" + regionLabel + "」" + photoUris.size() + " 张照片到批量队列",
                        AppFeedbackBarHelper.Tone.SUCCESS
                );
            }

            @Override
            public void onImportedToDiary(int importedCount, @NonNull String regionLabel) {
                AppFeedbackBarHelper.show(
                        MainActivity.this,
                        "已导入 " + importedCount + " 条「" + regionLabel + "」巡礼足迹到手帐",
                        AppFeedbackBarHelper.Tone.SUCCESS
                );
            }

            @Override
            public void onRequestScanPermission(@NonNull Runnable onPermissionResult) {
                if (exifScanPermissionLauncher == null) {
                    onPermissionResult.run();
                    return;
                }
                pendingExifScanPermissionCallback = onPermissionResult;
                List<String> perms = new ArrayList<>();
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    perms.add(Manifest.permission.READ_MEDIA_IMAGES);
                } else {
                    perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    perms.add(Manifest.permission.ACCESS_MEDIA_LOCATION);
                }
                exifScanPermissionLauncher.launch(perms.toArray(new String[0]));
            }

            @Override
            public void onPickManualPhotos(@NonNull java.util.function.Consumer<List<Uri>> onUrisPicked) {
                if (exifManualPickerLauncher == null) {
                    return;
                }
                pendingExifManualPickerCallback = onUrisPicked;
                exifManualPickerLauncher.launch("image/*");
            }
        });
    }

    private void openSolarGhostCameraFromWidget(
            @Nullable String spotName,
            double targetLat,
            double targetLng
    ) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Intent intent = new Intent(this, GhostOverlayCameraActivity.class);
        String resolvedTitle = isBlank(spotName) ? "黄金追光叠影相机" : spotName.trim();
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_TITLE, resolvedTitle);
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_SUBTITLE, "离线太阳方位 · 黄金追光模式");
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_OPEN_IN_HOME_ON_CAPTURE, true);
        if (PhotoExifMetadataHelper.isValidCoordinate(targetLat, targetLng)) {
            intent.putExtra(GhostOverlayCameraActivity.EXTRA_TARGET_LATITUDE, targetLat);
            intent.putExtra(GhostOverlayCameraActivity.EXTRA_TARGET_LONGITUDE, targetLng);
        }
        if (ghostCameraLauncher != null) {
            ghostCameraLauncher.launch(intent);
        } else {
            startActivity(intent);
        }
        UiMotionHelper.applyForwardTransition(this);
    }

    private void openGhostCameraFromHome(boolean preferCurrentReference) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Intent intent = new Intent(this, GhostOverlayCameraActivity.class);
        String refUrl = preferCurrentReference
                ? chooseFirstNonBlank(currentReferenceUrl, confirmedReferenceUrl)
                : "";
        if (!isBlank(refUrl)) {
            intent.putExtra(GhostOverlayCameraActivity.EXTRA_REFERENCE_URL, refUrl);
        }
        String spotTitle = preferCurrentReference
                ? chooseFirstNonBlank(
                        confirmedSpotName,
                        confirmedLocationName,
                        lastParsedResult != null ? lastParsedResult.locationName : null,
                        "叠影实拍取景"
                )
                : "水平仪巡礼相机";
        String spotSub = preferCurrentReference
                ? chooseFirstNonBlank(confirmedAnimeName, currentAnimeName, "端平水平仪 · 按音量键快门")
                : "端平水平仪 · 实时罗盘 · 按音量键快门";
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_TITLE, spotTitle);
        intent.putExtra(GhostOverlayCameraActivity.EXTRA_SPOT_SUBTITLE, spotSub);
        if (preferCurrentReference && ghostCameraLauncher != null && selectedImageUri != null) {
            ghostCameraLauncher.launch(intent);
        } else {
            intent.putExtra(GhostOverlayCameraActivity.EXTRA_OPEN_IN_HOME_ON_CAPTURE, true);
            startActivity(intent);
        }
    }

    private void openImageCropSheet() {
        if (selectedImageUri == null || isFinishing() || isDestroyed()) {
            return;
        }
        ImageCropBottomSheet.show(this, selectedImageUri, croppedUri -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            selectedImageUri = croppedUri;
            if (!batchQueue.isEmpty()) {
                int activeIdx = batchQueue.getActiveIndex();
                BatchIdentifyQueueHelper.QueueItem activeItem = batchQueue.getActiveItem();
                if (activeItem != null) {
                    batchResultCache.remove(activeItem.id);
                    batchDisplayCache.remove(activeItem.id);
                    batchQueue.replaceItemUri(activeIdx, croppedUri);
                    renderBatchQueueStrip();
                }
            }
            resetForNewImageSelectionKeepBatch();
            renderSelectedImage(croppedUri);
            showToast("已应用裁剪，可直接开始识别");
        });
    }

    private void launchMultiGalleryPicker() {
        if (multiGalleryLauncher == null) {
            return;
        }
        showToast("请选择最多 " + BatchIdentifyQueueHelper.MAX_BATCH_SIZE + " 张图片加入连识队列");
        multiGalleryLauncher.launch("image/*");
    }

    private void handleMultiGalleryResult(@Nullable List<Uri> uris) {
        if (uris == null || uris.isEmpty()) {
            showToast("已取消多图选择");
            return;
        }
        if (uris.size() == 1) {
            handleGalleryResult(uris.get(0));
            return;
        }
        loadBatchImageUris(uris, false, false);
    }

    private void loadBatchImageUris(
            @NonNull List<Uri> sourceUris,
            boolean fromSystemShare,
            boolean autoStartBatch
    ) {
        final Context appContext = getApplicationContext();
        final boolean truncated = sourceUris.size() > BatchIdentifyQueueHelper.MAX_BATCH_SIZE;
        final List<Uri> cappedSources = new ArrayList<>();
        for (Uri uri : sourceUris) {
            if (uri != null && cappedSources.size() < BatchIdentifyQueueHelper.MAX_BATCH_SIZE) {
                cappedSources.add(uri);
            }
        }
        if (cappedSources.isEmpty()) {
            showToast("未读取到可用图片");
            return;
        }
        backgroundExecutor.execute(() -> {
            List<Uri> materialized = new ArrayList<>();
            for (Uri uri : cappedSources) {
                Uri copied = ShareIntentHelper.copySharedImageToPrivateCache(appContext, uri);
                Uri effective = copied != null ? copied : uri;
                if (MainMediaBitmapHelper.canOpenImageUri(appContext, effective)) {
                    materialized.add(effective);
                }
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (materialized.isEmpty()) {
                    showToast("无法读取所选图片，请重试");
                    return;
                }
                if (materialized.size() == 1) {
                    clearBatchQueue(false);
                    selectedImageUri = materialized.get(0);
                    resetForNewImageSelection();
                    renderSelectedImage(selectedImageUri);
                    inspectPhotoExifAsync(selectedImageUri);
                    if (fromSystemShare) {
                        showShareConfirmBanner("已从系统分享载入图片");
                    }
                    return;
                }
                stopBatchAutoRun(false);
                activeBatchIdentifyItemId = null;
                batchResultCache.clear();
                batchDisplayCache.clear();
                int added = batchQueue.setBatch(materialized);
                if (added <= 0) {
                    showToast("未读取到可用图片");
                    return;
                }
                selectBatchQueueItem(0, false);
                renderBatchQueueStrip();
                String prefix = fromSystemShare ? "已从系统分享加入 " : "已加入 ";
                String suffix = truncated
                        ? " 张图片（最多保留 " + BatchIdentifyQueueHelper.MAX_BATCH_SIZE + " 张）"
                        : " 张图片到连识队列";
                showToast(prefix + added + suffix);
                if (autoStartBatch) {
                    recognitionUiHandler.postDelayed(() -> {
                        if (!isFinishing() && !isDestroyed() && !batchQueue.isEmpty()) {
                            startBatchAutoRun();
                        }
                    }, 260L);
                }
            });
        });
    }

    private void resetForNewImageSelectionKeepBatch() {
        clearManualCorrectionContext();
        beginNewSearchGeneration();
        clearLocationRoutingState();
        clearResultDisplay();
        updateLoadingState(false);
        updatePreviewUi(false);
        clearCurrentResultSnapshot();
        clearCurrentCandidateState();
        hideShareConfirmBanner();
        hidePhotoExifBanner();
        hideRecentScreenshotBanner();
        btnStartMatch.setEnabled(true);
        tvResultSummary.setText(DEFAULT_RESULT_HINT);
        if (tvDesc != null) {
            tvDesc.setText(DEFAULT_DESC_HINT);
        }
        refreshRecentRecognitionStrip();
    }

    private void startBatchAutoRun() {
        if (batchQueue.isEmpty()) {
            return;
        }
        if (recognitionLoading) {
            batchAutoRunning = true;
            renderBatchQueueStrip();
            return;
        }
        BatchIdentifyQueueHelper.QueueItem activeItem = batchQueue.getActiveItem();
        if (activeItem == null || activeItem.status != BatchIdentifyQueueHelper.ItemStatus.PENDING) {
            int nextIndex = batchQueue.findNextPendingIndex();
            if (nextIndex < 0) {
                showToast("队列中的图片已全部识别完成");
                renderBatchQueueStrip();
                return;
            }
            selectBatchQueueItem(nextIndex, false);
        }
        batchAutoRunning = true;
        renderBatchQueueStrip();
        startIdentifyFlow();
    }

    private void stopBatchAutoRun(boolean showFeedback) {
        boolean wasRunning = batchAutoRunning;
        batchAutoRunning = false;
        recognitionUiHandler.removeCallbacks(batchAdvanceRunnable);
        renderBatchQueueStrip();
        if (showFeedback && wasRunning) {
            showToast("已停止连续识别队列");
        }
    }

    private void clearBatchQueue(boolean resetPreview) {
        batchAutoRunning = false;
        activeBatchIdentifyItemId = null;
        recognitionUiHandler.removeCallbacks(batchAdvanceRunnable);
        batchQueue.clear();
        batchResultCache.clear();
        batchDisplayCache.clear();
        renderBatchQueueStrip();
        if (resetPreview) {
            resetUI();
        }
    }

    private void selectBatchQueueItem(int index, boolean restoreCachedResult) {
        if (!batchQueue.selectIndex(index)) {
            return;
        }
        BatchIdentifyQueueHelper.QueueItem item = batchQueue.getActiveItem();
        if (item == null || item.imageUri == null) {
            return;
        }
        pendingCameraImageUri = null;
        pendingCameraFile = null;
        selectedImageUri = item.imageUri;
        resetForNewImageSelectionKeepBatch();
        renderSelectedImage(item.imageUri);
        inspectPhotoExifAsync(item.imageUri);
        if (restoreCachedResult && item.status == BatchIdentifyQueueHelper.ItemStatus.DONE) {
            restoreBatchCachedDisplay(item);
        }
        renderBatchQueueStrip();
    }

    private void onBatchThumbnailClicked(int index) {
        if (recognitionLoading) {
            showToast("当前图片正在识别中，请稍候");
            return;
        }
        if (batchAutoRunning) {
            stopBatchAutoRun(false);
        }
        selectBatchQueueItem(index, true);
    }

    private void onBatchItemRecognitionSettled() {
        String settledId = activeBatchIdentifyItemId;
        activeBatchIdentifyItemId = null;
        if (settledId == null || batchQueue.isEmpty()) {
            batchAutoRunning = false;
            renderBatchQueueStrip();
            return;
        }
        int itemIndex = batchQueue.findIndexById(settledId);
        if (itemIndex < 0) {
            batchAutoRunning = false;
            renderBatchQueueStrip();
            return;
        }
        if (lastRecognitionEndedWithError) {
            batchQueue.markFailed(
                    itemIndex,
                    chooseFirstNonBlank(lastRecognitionErrorMessage, "识别失败")
            );
        } else {
            String title = chooseFirstNonBlank(
                    currentAnimeName,
                    tvAnimeTitle != null && tvAnimeTitle.getText() != null ? tvAnimeTitle.getText().toString() : null,
                    lastParsedResult != null ? lastParsedResult.animeTitle : null,
                    "已识别"
            );
            String location = chooseFirstNonBlank(
                    currentLocation,
                    tvLocationName != null && tvLocationName.getText() != null ? tvLocationName.getText().toString() : null,
                    lastParsedResult != null ? lastParsedResult.locationName : null
            );
            batchQueue.markDone(itemIndex, title, location);
            if (lastParsedResult != null) {
                batchResultCache.put(settledId, lastParsedResult);
            }
            batchDisplayCache.put(settledId, captureCurrentBatchDisplay());
        }
        renderBatchQueueStrip();
        if (batchAutoRunning && !isFinishing() && !isDestroyed()) {
            if (batchQueue.hasPending()) {
                recognitionUiHandler.removeCallbacks(batchAdvanceRunnable);
                recognitionUiHandler.postDelayed(batchAdvanceRunnable, 450L);
            } else {
                batchAutoRunning = false;
                renderBatchQueueStrip();
                showToast("多图队列识别已完成（" + batchQueue.countCompleted() + "/" + batchQueue.size() + "）");
            }
        }
    }

    private void advanceBatchQueueToNextPending() {
        if (!batchAutoRunning || isFinishing() || isDestroyed() || recognitionLoading) {
            return;
        }
        int nextIndex = batchQueue.findNextPendingIndex();
        if (nextIndex < 0) {
            batchAutoRunning = false;
            renderBatchQueueStrip();
            return;
        }
        selectBatchQueueItem(nextIndex, false);
        startIdentifyFlow();
    }

    @NonNull
    private BatchCachedDisplay captureCurrentBatchDisplay() {
        String chipStateText = chipResultState != null && chipResultState.getText() != null
                ? chipResultState.getText().toString()
                : "识别完成";
        String chipConfText = chipConfidence != null && chipConfidence.getText() != null
                ? chipConfidence.getText().toString()
                : "队列结果";
        String titleText = chooseFirstNonBlank(
                tvAnimeTitle != null && tvAnimeTitle.getText() != null ? tvAnimeTitle.getText().toString() : null,
                currentAnimeName,
                "识别结果"
        );
        String locText = chooseFirstNonBlank(
                tvLocationName != null && tvLocationName.getText() != null ? tvLocationName.getText().toString() : null,
                currentLocation
        );
        String summaryText = chooseFirstNonBlank(
                tvResultSummary != null && tvResultSummary.getText() != null ? tvResultSummary.getText().toString() : null,
                currentDesc
        );
        String domAddr = tvDomesticAddress != null && tvDomesticAddress.getText() != null
                ? tvDomesticAddress.getText().toString()
                : "";
        String domIntro = tvDomesticIntro != null && tvDomesticIntro.getText() != null
                ? tvDomesticIntro.getText().toString()
                : "";
        ResultMode mode = currentResultMode != ResultMode.NONE
                ? currentResultMode
                : (lastParsedResult != null && lastParsedResult.isDomestic ? ResultMode.DOMESTIC : ResultMode.OVERSEAS);
        return new BatchCachedDisplay(
                mode,
                chipStateText,
                chipConfText,
                titleText,
                locText,
                summaryText,
                domAddr,
                domIntro,
                currentReferenceUrl,
                lastParsedResult, allowManualAnimeRematch,
                layoutAnimeCandidateList != null && layoutAnimeCandidateList.getChildCount() > 0,
                lastVisionImageFingerprint
        );
    }

    private void restoreBatchCachedDisplay(@NonNull BatchIdentifyQueueHelper.QueueItem item) {
        BatchCachedDisplay cached = batchDisplayCache.get(item.id);
        ParsedResult parsed = batchResultCache.get(item.id);
        if (cached == null && parsed == null && isBlank(item.summaryTitle)) {
            return;
        }
        lastParsedResult = cached != null && cached.parsedResult != null ? cached.parsedResult : parsed;
        ResultMode mode = cached != null
                ? cached.resultMode
                : (parsed != null && parsed.isDomestic ? ResultMode.DOMESTIC : ResultMode.OVERSEAS);
        switchResultMode(mode);
        cardResult.setVisibility(View.VISIBLE);
        chipResultState.setText(cached != null && !isBlank(cached.chipState) ? cached.chipState : "队列结果");
        chipConfidence.setText(cached != null && !isBlank(cached.chipConfidence) ? cached.chipConfidence : "已完成");
        String title = cached != null
                ? cached.title
                : chooseFirstNonBlank(item.summaryTitle, parsed != null ? parsed.animeTitle : null, "已识别");
        String location = cached != null
                ? cached.location
                : chooseFirstNonBlank(item.summaryLocation, parsed != null ? parsed.locationName : null);
        String summary = cached != null
                ? cached.summary
                : chooseFirstNonBlank(parsed != null ? parsed.summary : null, DEFAULT_RESULT_HINT);
        tvAnimeTitle.setText(title);
        if (mode == ResultMode.DOMESTIC) {
            tvLocationName.setVisibility(View.GONE);
            if (tvDomesticAddress != null) {
                tvDomesticAddress.setText(chooseFirstNonBlank(
                        cached != null ? cached.domesticAddress : null,
                        location,
                        "地址待确认"
                ));
            }
            if (tvDomesticIntro != null) {
                tvDomesticIntro.setText(chooseFirstNonBlank(
                        cached != null ? cached.domesticIntro : null,
                        summary
                ));
            }
        } else {
            tvLocationName.setVisibility(isBlank(location) ? View.GONE : View.VISIBLE);
            tvLocationName.setText(location);
            tvResultSummary.setText(summary);
        }
        String refUrl = cached != null ? cached.referenceUrl : null;
        lastVisionWorkCandidates = Collections.emptyList();
        lastVisionImageFingerprint = cached == null ? null : cached.fingerprint;
        allowManualAnimeRematch = cached != null && cached.allowCorrection;
        updateManualAnimeRematchVisibility();
        if (mode == ResultMode.OVERSEAS && lastParsedResult != null) {
            bindLocationMapEntry(lastParsedResult.locationName);
            if (cached != null && cached.showCandidates) renderAnimeCandidateList(lastParsedResult);
        }
        updateCurrentResultSnapshot(title, location, summary, refUrl);
        updateBatchEntryButtonVisibility();
    }

    private void renderBatchQueueStrip() {
        if (cardBatchQueueStrip == null) {
            return;
        }
        if (batchQueue.isEmpty()) {
            cardBatchQueueStrip.setVisibility(View.GONE);
            if (layoutBatchQueueThumbs != null) {
                layoutBatchQueueThumbs.removeAllViews();
            }
            updateBatchEntryButtonVisibility();
            return;
        }
        cardBatchQueueStrip.setVisibility(View.VISIBLE);
        updateBatchEntryButtonVisibility();
        if (tvBatchQueueStatus != null) {
            tvBatchQueueStatus.setText(batchQueue.formatProgressLabel());
        }
        if (btnBatchStartAll != null) {
            btnBatchStartAll.setText(batchAutoRunning ? "停止队列" : "连续识别");
            btnBatchStartAll.setEnabled(batchAutoRunning || batchQueue.hasPending());
        }
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        applyMobileIntegrationBannerThemes(palette);
        if (layoutBatchQueueThumbs == null) {
            return;
        }
        layoutBatchQueueThumbs.removeAllViews();
        List<BatchIdentifyQueueHelper.QueueItem> queueItems = batchQueue.getItems();
        int activeIdx = batchQueue.getActiveIndex();
        int thumbSize = dp(56);
        int gapPx = dp(8);
        int cornerPx = dp(12);
        for (int i = 0; i < queueItems.size(); i++) {
            final int position = i;
            BatchIdentifyQueueHelper.QueueItem item = queueItems.get(i);
            boolean isActive = (i == activeIdx);

            FrameLayout slot = new FrameLayout(this);
            LinearLayout.LayoutParams slotLp = new LinearLayout.LayoutParams(thumbSize, thumbSize);
            if (i < queueItems.size() - 1) {
                slotLp.setMarginEnd(gapPx);
            }
            slot.setLayoutParams(slotLp);
            int padPx = dp(2);
            slot.setPadding(padPx, padPx, padPx, padPx);

            android.graphics.drawable.GradientDrawable borderBg = new android.graphics.drawable.GradientDrawable();
            borderBg.setCornerRadius(cornerPx);
            borderBg.setColor(palette.placeholderBg);
            borderBg.setStroke(
                    dp(isActive ? 2 : 1),
                    isActive ? palette.primary : withAlpha(palette.stroke, palette.isDark ? 190 : 210)
            );
            slot.setBackground(borderBg);

            ShapeableImageView thumb = new ShapeableImageView(this);
            thumb.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setShapeAppearanceModel(
                    thumb.getShapeAppearanceModel().toBuilder()
                            .setAllCornerSizes(dp(10))
                            .build()
            );
            if (item.imageUri != null) {
                Glide.with(this)
                        .load(item.imageUri)
                        .override(128, 128)
                        .centerCrop()
                        .into(thumb);
            }
            slot.addView(thumb);

            TextView badge = new TextView(this);
            FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
            );
            badgeLp.bottomMargin = dp(3);
            badge.setLayoutParams(badgeLp);
            badge.setIncludeFontPadding(false);
            badge.setTextSize(9.5f);
            badge.setTextColor(Color.WHITE);
            badge.setPadding(dp(5), dp(1), dp(5), dp(1));

            android.graphics.drawable.GradientDrawable badgeBg = new android.graphics.drawable.GradientDrawable();
            badgeBg.setCornerRadius(dp(999));
            if (item.status == BatchIdentifyQueueHelper.ItemStatus.DONE) {
                badge.setText("✓");
                badgeBg.setColor(Color.parseColor("#D910B981"));
            } else if (item.status == BatchIdentifyQueueHelper.ItemStatus.FAILED) {
                badge.setText("!");
                badgeBg.setColor(Color.parseColor("#D9EF4444"));
            } else if (item.status == BatchIdentifyQueueHelper.ItemStatus.RUNNING) {
                badge.setText("识别中");
                badgeBg.setColor(withAlpha(palette.primaryButtonBg, 230));
            } else {
                badge.setText("待识");
                badgeBg.setColor(Color.parseColor("#B30F172A"));
            }
            badge.setBackground(badgeBg);
            slot.addView(badge);

            UiMotionHelper.attachSpringPress(slot);
            slot.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                onBatchThumbnailClicked(position);
            });
            layoutBatchQueueThumbs.addView(slot);
        }
    }

    private void showShareConfirmBanner(@NonNull String title) {
        if (cardShareConfirmBanner == null) {
            return;
        }
        if (tvShareBannerTitle != null) {
            tvShareBannerTitle.setText(title);
        }
        applyMobileIntegrationBannerThemes(AppThemeStyler.paletteForKey(this, colorTheme));
        cardShareConfirmBanner.setVisibility(View.VISIBLE);
    }

    private void hideShareConfirmBanner() {
        if (cardShareConfirmBanner != null) {
            cardShareConfirmBanner.setVisibility(View.GONE);
        }
    }

    private void inspectPhotoExifAsync(@Nullable Uri uri) {
        lastExternalPhotoSourceUri = uri;
        inspectPhotoExifAsync(uri, null);
    }

    private void inspectPhotoExifAsync(@Nullable Uri uri, @Nullable Uri originalSourceUri) {
        if (uri == null || cardPhotoExifBanner == null) {
            hidePhotoExifBanner();
            return;
        }
        final Context appContext = getApplicationContext();
        final Uri targetUri = uri;
        final Uri sourceForFallback = originalSourceUri;
        backgroundExecutor.execute(() -> {
            PhotoExifMetadataHelper.ExifPhotoInfo exifInfo =
                    PhotoExifMetadataHelper.extractFromUri(appContext, targetUri, sourceForFallback);
            PhotoExifMetadataHelper.NearbyStopMatch nearbyMatch = null;
            if (exifInfo != null && exifInfo.hasLocation && exifInfo.isValid()) {
                nearbyMatch = PhotoExifMetadataHelper.findNearestUncheckedStopForActivePlan(
                        appContext,
                        exifInfo.latitude,
                        exifInfo.longitude,
                        PhotoExifMetadataHelper.DEFAULT_NEARBY_RADIUS_METERS
                );
            }
            final PhotoExifMetadataHelper.NearbyStopMatch resolvedMatch = nearbyMatch;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (!targetUri.equals(selectedImageUri)) {
                    return;
                }
                if (exifInfo == null || !exifInfo.hasLocation || !exifInfo.isValid()) {
                    hidePhotoExifBanner();
                    maybeRequestMediaLocationPermissionForExif(sourceForFallback != null ? sourceForFallback : targetUri);
                    return;
                }
                showPhotoExifBanner(exifInfo, resolvedMatch);
            });
        });
    }

    private void maybeRequestMediaLocationPermissionForExif(@Nullable Uri uri) {
        if (uri == null || requestedMediaLocationThisSession || mediaLocationPermissionLauncher == null) {
            return;
        }
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            return;
        }
        if (PhotoExifMetadataHelper.hasMediaLocationPermission(this)) {
            return;
        }
        if (!"content".equalsIgnoreCase(uri.getScheme())) {
            return;
        }
        String authority = uri.getAuthority();
        if (authority != null && authority.startsWith(getPackageName())) {
            return;
        }
        requestedMediaLocationThisSession = true;
        mediaLocationPermissionLauncher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION);
    }

    private void showPhotoExifBanner(
            @NonNull PhotoExifMetadataHelper.ExifPhotoInfo exifInfo,
            @Nullable PhotoExifMetadataHelper.NearbyStopMatch nearbyMatch
    ) {
        if (cardPhotoExifBanner == null) {
            return;
        }
        currentPhotoExifInfo = exifInfo;
        currentPhotoExifNearbyMatch = nearbyMatch;
        if (tvPhotoExifTitle != null) {
            if (nearbyMatch != null && !isBlank(nearbyMatch.stopName)) {
                tvPhotoExifTitle.setText("距离「" + nearbyMatch.stopName + "」约 " + nearbyMatch.distanceMeters + "m");
            } else {
                tvPhotoExifTitle.setText("照片自带拍摄坐标");
            }
        }
        if (tvPhotoExifSub != null) {
            tvPhotoExifSub.setText(PhotoExifMetadataHelper.formatCoordinateSubtitle(
                    exifInfo.latitude,
                    exifInfo.longitude,
                    exifInfo.capturedTimeDisplay
            ));
        }
        if (btnPhotoExifCheckin != null) {
            btnPhotoExifCheckin.setVisibility(nearbyMatch != null ? View.VISIBLE : View.GONE);
        }
        applyMobileIntegrationBannerThemes(AppThemeStyler.paletteForKey(this, colorTheme));
        cardPhotoExifBanner.setVisibility(View.VISIBLE);
    }

    private void hidePhotoExifBanner() {
        currentPhotoExifInfo = null;
        currentPhotoExifNearbyMatch = null;
        if (btnPhotoExifCheckin != null) {
            btnPhotoExifCheckin.setVisibility(View.GONE);
        }
        if (cardPhotoExifBanner != null) {
            cardPhotoExifBanner.setVisibility(View.GONE);
        }
    }

    private void openPhotoExifLocationOnMap() {
        PhotoExifMetadataHelper.ExifPhotoInfo info = currentPhotoExifInfo;
        if (info == null || !info.isValid()) {
            return;
        }
        String label = (currentPhotoExifNearbyMatch != null && !isBlank(currentPhotoExifNearbyMatch.stopName))
                ? currentPhotoExifNearbyMatch.stopName
                : "照片拍摄位置";
        Uri geoUri = PhotoExifMetadataHelper.buildGeoUri(info.latitude, info.longitude, label);
        Intent mapIntent = new Intent(Intent.ACTION_VIEW, geoUri);
        try {
            startActivity(mapIntent);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "No map app available to open geo uri: " + geoUri, e);
            showToast("未检测到可用的地图应用，照片坐标：" + String.format(Locale.US, "%.4f, %.4f", info.latitude, info.longitude));
        }
    }

    private void checkinMatchedPhotoExifStop() {
        PhotoExifMetadataHelper.NearbyStopMatch match = currentPhotoExifNearbyMatch;
        if (match == null || match.planId <= 0 || isBlank(match.stopKey)) {
            if (btnPhotoExifCheckin != null) {
                btnPhotoExifCheckin.setVisibility(View.GONE);
            }
            return;
        }
        boolean checked = DepartureNotificationHelper.markStopCheckedAndSync(
                this,
                match.planId,
                match.stopKey
        );
        if (checked) {
            currentPhotoExifNearbyMatch = null;
            if (btnPhotoExifCheckin != null) {
                btnPhotoExifCheckin.setVisibility(View.GONE);
            }
            if (tvPhotoExifTitle != null) {
                tvPhotoExifTitle.setText("已完成「" + match.stopName + "」巡礼打卡");
            }
            showToast("已为「" + match.stopName + "」完成巡礼打卡");
        } else {
            showToast("打卡同步失败，请稍后在行程页面重试");
        }
    }

    private void checkRecentScreenshotOnResume() {
        if (cardRecentScreenshotBanner == null || recognitionLoading) {
            return;
        }
        if (!ShareIntentHelper.isRecentScreenshotBannerEnabled(this)
                || !RecentScreenshotDetector.hasReadMediaPermission(this)) {
            hideRecentScreenshotBanner();
            return;
        }
        final Context appContext = getApplicationContext();
        final long nowMs = System.currentTimeMillis();
        backgroundExecutor.execute(() -> {
            RecentScreenshotDetector.ScreenshotCandidate candidate =
                    RecentScreenshotDetector.findLatestRecentScreenshot(
                            appContext,
                            nowMs,
                            RecentScreenshotDetector.DEFAULT_WINDOW_MS
                    );
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || recognitionLoading) {
                    return;
                }
                if (candidate == null) {
                    hideRecentScreenshotBanner();
                    return;
                }
                showRecentScreenshotBanner(candidate, nowMs);
            });
        });
    }

    private void showRecentScreenshotBanner(
            @NonNull RecentScreenshotDetector.ScreenshotCandidate candidate,
            long nowMs
    ) {
        if (cardRecentScreenshotBanner == null) {
            return;
        }
        pendingScreenshotCandidate = candidate;
        if (tvRecentScreenshotSub != null) {
            tvRecentScreenshotSub.setText(RecentScreenshotDetector.formatRelativeAgeText(
                    candidate.capturedAtMs,
                    nowMs
            ));
        }
        if (ivRecentScreenshotThumb != null) {
            Glide.with(this)
                    .load(candidate.contentUri)
                    .override(128, 128)
                    .centerCrop()
                    .into(ivRecentScreenshotThumb);
        }
        applyMobileIntegrationBannerThemes(AppThemeStyler.paletteForKey(this, colorTheme));
        cardRecentScreenshotBanner.setVisibility(View.VISIBLE);
    }

    private void hideRecentScreenshotBanner() {
        pendingScreenshotCandidate = null;
        if (cardRecentScreenshotBanner != null) {
            cardRecentScreenshotBanner.setVisibility(View.GONE);
        }
    }

    private void loadPendingRecentScreenshot() {
        RecentScreenshotDetector.ScreenshotCandidate candidate = pendingScreenshotCandidate;
        if (candidate == null) {
            hideRecentScreenshotBanner();
            return;
        }
        RecentScreenshotDetector.markMediaIdHandled(this, candidate.mediaId);
        hideRecentScreenshotBanner();
        final Context appContext = getApplicationContext();
        final Uri sourceUri = candidate.contentUri;
        backgroundExecutor.execute(() -> {
            Uri copied = ShareIntentHelper.copySharedImageToPrivateCache(appContext, sourceUri);
            Uri effectiveUri = copied != null ? copied : sourceUri;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                clearBatchQueue(false);
                pendingCameraImageUri = null;
                pendingCameraFile = null;
                selectedImageUri = effectiveUri;
                resetForNewImageSelection();
                renderSelectedImage(effectiveUri);
                lastExternalPhotoSourceUri = sourceUri;
                inspectPhotoExifAsync(effectiveUri, sourceUri);
                showShareConfirmBanner("已载入最近截屏");
            });
        });
    }

    private void restoreRecentRecognitionSnapshot() {
        RecentRecognitionHelper.Snapshot snapshot = RecentRecognitionHelper.load(this);
        if (snapshot == null || !snapshot.hasDisplayContent()) {
            hideRecentRecognitionStrip();
            return;
        }
        hideRecentRecognitionStrip();
        clearBatchQueue(false);
        boolean photoRestored = false;
        if (!snapshot.photoUri.isEmpty()) {
            try {
                Uri restoredUri = Uri.parse(snapshot.photoUri);
                if (MainMediaBitmapHelper.canOpenImageUri(this, restoredUri)) {
                    selectedImageUri = restoredUri;
                    renderSelectedImage(restoredUri);
                    photoRestored = true;
                }
            } catch (RuntimeException ignored) {
                photoRestored = false;
            }
        }
        if (!photoRestored && !snapshot.photoUri.isEmpty()) {
            showToast("原照片已不可读取，已为你恢复上次识别摘要");
        }

        boolean isDomestic = IdentifyMode.DOMESTIC.name().equals(snapshot.identifyMode);
        switchResultMode(isDomestic ? ResultMode.DOMESTIC : ResultMode.OVERSEAS);
        cardResult.setVisibility(View.VISIBLE);
        chipResultState.setText("最近回看");
        String relativeTime = RecentRecognitionHelper.formatRelativeTime(
                snapshot.timestampMs,
                System.currentTimeMillis()
        );
        String modeLabel = RecentRecognitionHelper.formatModeLabel(snapshot.identifyMode);
        chipConfidence.setText(relativeTime.isEmpty() ? modeLabel : (modeLabel + " · " + relativeTime));

        String safeSummary = chooseFirstNonBlank(
                snapshot.commentarySummary,
                "已恢复上次识别摘要，点击「开始识别」可重新深度匹配。"
        );
        if (isDomestic) {
            String domesticTitle = chooseFirstNonBlank(snapshot.title, snapshot.locationName, "最近识别地点");
            tvAnimeTitle.setText(domesticTitle);
            tvLocationName.setVisibility(View.GONE);
            if (tvDomesticAddress != null) {
                tvDomesticAddress.setText(chooseFirstNonBlank(snapshot.locationName, domesticTitle));
            }
            if (tvDomesticIntro != null) {
                tvDomesticIntro.setText(safeSummary);
            }
        } else {
            tvAnimeTitle.setText(chooseFirstNonBlank(snapshot.title, "最近巡礼识别"));
            tvLocationName.setVisibility(View.VISIBLE);
            String locationDisplay = chooseFirstNonBlank(snapshot.locationName, "现实地点待进一步确认");
            bindLocationMapEntry(locationDisplay);
        }
        tvResultSummary.setText(safeSummary);
        if (tvDesc != null) {
            tvDesc.setVisibility(View.GONE);
            tvDesc.setText("");
        }
        tvReferenceLabel.setVisibility(View.GONE);
        setReferenceImageVisibility(View.GONE);
        hideWorkInfoSection();
        hideBackendCostSection();
        clearAnimeCandidateViews();
        clearSpotCandidateViews();
        currentAnimeName = snapshot.title;
        currentLocation = snapshot.locationName;
        currentDesc = safeSummary;
        currentLocalUri = selectedImageUri != null ? selectedImageUri.toString() : null;
        currentReferenceUrl = null;
        hasSavedCurrentRecord = false;
        updateSaveRecordButtonState();
        updateNavigateButtonState();
        updateNextStepHint();
        animateResultCardReveal();
    }

    private void markAnimeResultPendingConfirmation() {
        pendingAnimeResultConfirmation = true;
        updateConfirmAnimeResultButtonState();
        updateSaveRecordButtonState();
        updateNextStepHint();
    }

    private void clearAnimeResultPendingConfirmation() {
        pendingAnimeResultConfirmation = false;
        updateConfirmAnimeResultButtonState();
        updateNextStepHint();
    }

    private void confirmCurrentAnimeResult() {
        String animeName = chooseFirstNonBlank(currentAnimeName, confirmedAnimeName);
        String locationName = chooseFirstNonBlank(currentLocation, confirmedLocationName, confirmedSpotName);
        String description = chooseFirstNonBlank(currentDesc, confirmedDescription, "AI 已识别当前巡礼结果。");
        String referenceUrl = chooseFirstNonBlank(currentReferenceUrl, confirmedReferenceUrl);
        if (isBlank(animeName) && isBlank(locationName)) {
            showToast("当前没有可确认的巡礼结果");
            return;
        }
        setConfirmedPilgrimageSelection(
                animeName,
                locationName,
                locationName,
                description,
                referenceUrl
        );
        chipResultState.setText("已确认结果");
        chipConfidence.setText("可以保存打卡");
        updateNextStepHint();
        showToast("已确认当前结果，可以保存打卡");
    }

    private void setConfirmedPilgrimageSelection(
            String animeName,
            String spotName,
            String locationName,
            String description,
            String referenceImageUrl
    ) {
        confirmedAnimeName = animeName;
        confirmedSpotName = spotName;
        confirmedLocationName = locationName;
        confirmedDescription = description;
        confirmedReferenceUrl = referenceImageUrl;
        confirmedLocalImageUri = selectedImageUri != null ? selectedImageUri.toString() : null;
        hasSavedCurrentRecord = false;
        pendingAnimeResultConfirmation = false;
        Log.d(DEBUG_TAG, "confirmedAnimeName=" + confirmedAnimeName);
        Log.d(DEBUG_TAG, "confirmedSpotName=" + confirmedSpotName);
        updateConfirmAnimeResultButtonState();
        updateSaveRecordButtonState();
    }

    private void clearConfirmedPilgrimageSelection() {
        confirmedAnimeName = null;
        confirmedSpotName = null;
        confirmedLocationName = null;
        confirmedDescription = null;
        confirmedReferenceUrl = null;
        confirmedLocalImageUri = null;
        pendingAnimeResultConfirmation = false;
        updateConfirmAnimeResultButtonState();
        updateSaveRecordButtonState();
    }

    private void clearCurrentResultSnapshot() {
        currentAnimeName = null;
        currentLocation = null;
        currentDesc = null;
        currentLocalUri = null;
        currentReferenceUrl = null;
        lastManagementRecognitionId = null;
        lastManagementSupplementText = null;
        clearConfirmedPilgrimageSelection();
        hasSavedCurrentRecord = false;
        updateSaveRecordButtonState();
    }

    private void clearCurrentCandidateState() {
        currentCandidateNames = null;
        currentCandidateIndex = 0;
        currentCandidateLocation = null;
        currentCandidateDesc = null;
        currentVisualKeywords = null;
        currentSpotSearchKeywords = null;
        currentTriedSubjectIds = null;
        currentManagementAssistCandidates = null;
        clearSpotCandidateContext();
        allowManualAnimeRematch = false;
        clearConfirmedPilgrimageSelection();
        clearAnimeCandidateViews();
        clearSpotCandidateViews();
        updateManualAnimeRematchVisibility();
        updateNextOptionButtonState();
    }

    private void updateNextOptionButtonState() {
        if (btnNextOption == null) {
            return;
        }
        boolean canRevealSpotCandidates = currentResultMode == ResultMode.OVERSEAS
                && hasSpotCandidateOptions
                && !spotCandidateListExpanded;
        boolean canHideSpotCandidates = currentResultMode == ResultMode.OVERSEAS
                && hasSpotCandidateOptions
                && spotCandidateListExpanded;
        boolean hasNextCandidate = currentResultMode == ResultMode.OVERSEAS
                && !hasSpotCandidateOptions
                && currentCandidateNames != null
                && currentCandidateIndex >= 0
                && currentCandidateIndex + 1 < currentCandidateNames.size();
        boolean canShowNextAction = canRevealSpotCandidates || canHideSpotCandidates || hasNextCandidate;
        btnNextOption.setVisibility(canShowNextAction ? View.VISIBLE : View.GONE);
        btnNextOption.setEnabled(canShowNextAction);
        if (canHideSpotCandidates) {
            btnNextOption.setText("收起候选");
        } else if (canRevealSpotCandidates) {
            btnNextOption.setText(currentSpotCandidateCount > 0
                    ? "查看其他候选(" + Math.min(currentSpotCandidateCount, MAX_VISIBLE_SPOT_CANDIDATES) + ")"
                    : "查看其他候选");
        } else if (hasNextCandidate) {
            btnNextOption.setText("换一个作品候选");
        } else {
            btnNextOption.setText("换一个结果");
        }
        syncSecondaryActionSpacing();
        updateNextStepHint();
    }

    private void updateConfirmAnimeResultButtonState() {
        if (btnConfirmAnimeResult == null) {
            return;
        }
        boolean canConfirm = currentResultMode == ResultMode.OVERSEAS
                && pendingAnimeResultConfirmation
                && (!isBlank(currentAnimeName) || !isBlank(currentLocation));
        btnConfirmAnimeResult.setVisibility(canConfirm ? View.VISIBLE : View.GONE);
        btnConfirmAnimeResult.setEnabled(canConfirm);
    }

    private void updateNavigateButtonState() {
        if (btnNavigateSpot == null) {
            return;
        }
        boolean canNavigate = currentResultMode == ResultMode.DOMESTIC
                && (currentNavigationTarget != null
                || (lastParsedResult != null && !isBlank(lastParsedResult.locationName)));
        btnNavigateSpot.setVisibility(canNavigate ? View.VISIBLE : View.GONE);
        btnNavigateSpot.setEnabled(canNavigate);
        syncSecondaryActionSpacing();
    }

    private void syncSecondaryActionSpacing() {
        boolean nextVisible = btnNextOption != null && btnNextOption.getVisibility() == View.VISIBLE;
        boolean navVisible = btnNavigateSpot != null && btnNavigateSpot.getVisibility() == View.VISIBLE;
        boolean bothVisible = nextVisible && navVisible;
        if (btnNextOption != null && btnNextOption.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) btnNextOption.getLayoutParams();
            lp.setMarginEnd(bothVisible ? dp(6) : 0);
            btnNextOption.setLayoutParams(lp);
        }
        if (btnNavigateSpot != null && btnNavigateSpot.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) btnNavigateSpot.getLayoutParams();
            lp.setMarginStart(bothVisible ? dp(6) : 0);
            btnNavigateSpot.setLayoutParams(lp);
        }
    }

    private void updateNextStepHint() {
        if (layoutNextStepHint == null || tvNextStepHint == null || cardResult == null
                || cardResult.getVisibility() != View.VISIBLE) {
            return;
        }
        if (!isLowConfidenceResult(lastParsedResult)) {
            hideNextStepHint();
            return;
        }
        String hint = buildNextStepHint();
        if (isBlank(hint)) {
            hideNextStepHint();
            return;
        }
        tvNextStepHint.setText("下一步：" + hint);
        layoutNextStepHint.setVisibility(View.VISIBLE);
    }

    private void hideNextStepHint() {
        if (layoutNextStepHint != null) {
            layoutNextStepHint.setVisibility(View.GONE);
        }
        if (tvNextStepHint != null) {
            tvNextStepHint.setText("");
        }
    }

    private String buildNextStepHint() {
        if (currentResultMode == ResultMode.NONE) {
            return "";
        }
        ParsedResult parsedResult = lastParsedResult;
        boolean lowConfidence = isLowConfidenceResult(parsedResult);
        if (currentResultMode == ResultMode.DOMESTIC) {
            if (lowConfidence) {
                return currentIdentifyMode == IdentifyMode.AUTO
                        ? "结果不够确定，可从侧边栏切换到国内旅行或动漫巡礼后再识别。"
                        : "结果不够确定，建议重新上传更清晰图片或切换识别模式。";
            }
            return "结果较明确，可以保存打卡；需要路线时可点击导航。";
        }
        if (!isBlank(confirmedAnimeName) || !isBlank(confirmedLocationName) || !isBlank(confirmedSpotName)) {
            return "已确认当前结果，可以保存打卡。";
        }
        if (pendingAnimeResultConfirmation) {
            return "AI 已识别当前作品和地点；如果结果正确，请点击“确定此结果”。";
        }
        if (spotCandidateListExpanded) {
            return "从候选中选择更匹配的地点，或收起候选回到当前主结果。";
        }
        if (hasSpotCandidateOptions) {
            return lowConfidence
                    ? "建议先查看其他候选；没有合适结果时再输入作品名或地点线索重新匹配。"
                    : "结果较明确，可以保存打卡；不确定时可查看其他候选。";
        }
        if (allowManualAnimeRematch || lowConfidence) {
            return "建议输入作品名或地点线索重新匹配。";
        }
        if (currentCandidateNames != null
                && currentCandidateIndex >= 0
                && currentCandidateIndex + 1 < currentCandidateNames.size()) {
            return "可以换一个作品候选继续匹配。";
        }
        if (!isBlank(confirmedAnimeName) || !isBlank(currentAnimeName)) {
            return "结果较明确，可以保存打卡。";
        }
        return "";
    }

    private void updateSaveRecordButtonState() {
        if (btnSaveRecord == null) {
            return;
        }
        boolean hasConfirmedRecord = !isBlank(confirmedAnimeName)
                || !isBlank(confirmedLocationName)
                || !isBlank(confirmedSpotName);
        boolean hasCurrentDomesticRecord = currentResultMode == ResultMode.DOMESTIC
                && (!isBlank(currentAnimeName) || !isBlank(currentLocation));
        boolean hasRecordData = hasConfirmedRecord || hasCurrentDomesticRecord;
        btnSaveRecord.setVisibility(hasRecordData ? View.VISIBLE : View.GONE);
        btnSaveRecord.setEnabled(hasRecordData && !hasSavedCurrentRecord);
        btnSaveRecord.setText(hasSavedCurrentRecord ? "已保存到日记" : "保存到巡礼日记");
    }

    private void saveCurrentRecord() {
        String animeNameToSave = chooseFirstNonBlank(confirmedAnimeName, currentAnimeName);
        String locationToSave = chooseFirstNonBlank(confirmedLocationName, confirmedSpotName, currentLocation);
        String descToSave = chooseFirstNonBlank(confirmedDescription, currentDesc);
        String localImageUriToSave = chooseFirstNonBlank(confirmedLocalImageUri, currentLocalUri);
        String referenceImageUrlToSave = chooseFirstNonBlank(confirmedReferenceUrl, currentReferenceUrl);

        Log.d(DEBUG_TAG, "confirmedAnimeName=" + confirmedAnimeName);
        Log.d(DEBUG_TAG, "confirmedSpotName=" + confirmedSpotName);
        Log.d(DEBUG_TAG, "save animeName=" + animeNameToSave);
        Log.d(DEBUG_TAG, "save location=" + locationToSave);

        if (isBlank(animeNameToSave) && isBlank(locationToSave)) {
            showToast("当前没有可记录的巡礼结果");
            return;
        }
        if (hasSavedCurrentRecord) {
            showToast("这条巡礼记录已经保存过了");
            return;
        }

        IdentifyMode recognitionModeToSave = currentIdentifyMode;
        boolean isDomesticRecord = currentResultMode == ResultMode.DOMESTIC;
        long recordTimestamp = System.currentTimeMillis();

        backgroundExecutor.execute(() -> {
            try {
                String persistentLocalImageUri = MainMediaBitmapHelper.createPersistentDiaryImageCopy(
                        this,
                        localImageUriToSave,
                        recordTimestamp
                );
                PilgrimRecord record = new PilgrimRecord();
                record.animeName = animeNameToSave;
                record.locationName = locationToSave;
                record.description = descToSave;
                record.localImageUri = persistentLocalImageUri;
                record.referenceImageUrl = referenceImageUrlToSave;
                record.timestamp = recordTimestamp;
                AppDatabase.getInstance(MainActivity.this).pilgrimDao().insert(record);
                try {
                    List<PilgrimRecord> allRecords = AppDatabase.getInstance(MainActivity.this)
                            .pilgrimDao()
                            .getAllRecordsByNewest();
                    PilgrimPassportHelper.PassportStats diaryStats = PilgrimPassportHelper.computeStats(allRecords);
                    PilgrimRecord latestDiaryRecord = (allRecords != null && !allRecords.isEmpty())
                            ? allRecords.get(0)
                            : record;
                    PilgrimWidgetStateHelper.saveDiarySummarySnapshot(
                            MainActivity.this,
                            diaryStats.totalCheckIns,
                            diaryStats.uniqueWorksCount,
                            diaryStats.latestTitle,
                            latestDiaryRecord == null ? "" : latestDiaryRecord.locationName,
                            latestDiaryRecord == null ? "" : latestDiaryRecord.localImageUri,
                            diaryStats.latestTimestamp
                    );
                    PilgrimPolaroidWidgetHelper.savePolaroidEntries(MainActivity.this, allRecords);
                } catch (Exception ignored) {
                    // Never block diary save on widget snapshot sync
                }
                PilgrimAppWidgetProvider.requestRefresh(MainActivity.this);
                boolean openDiaryAfterSave = SAVE_ACTION_OPEN_DIARY.equals(saveAction);
                submitManagementRecognitionRecord(
                        animeNameToSave,
                        locationToSave,
                        descToSave,
                        persistentLocalImageUri,
                        recognitionModeToSave,
                        isDomesticRecord,
                        openDiaryAfterSave ? this::openPilgrimDiary : null
                );
                runSafelyOnUiThread(() -> {
                    hasSavedCurrentRecord = true;
                    updateSaveRecordButtonState();
                    UiMotionHelper.playStampCelebration(findOptionalViewByName("tvStampCelebration"));
                    showToast(openDiaryAfterSave
                            ? "打卡成功！正在同步后台计费"
                            : "打卡成功！已收录至巡礼日记");
                });
            } catch (Exception e) {
                Log.e(DEBUG_TAG, "保存巡礼记录失败", e);
                runSafelyOnUiThread(() -> showToast("打卡保存失败，请稍后重试"));
            }
        });
    }

    private void requestManagementThemeMatch(ParsedResult parsedResult, int searchGeneration) {
        if (tourInfoApiClient == null || parsedResult == null) {
            return;
        }
        String keyword = chooseFirstNonBlank(
                lastManualCorrectedLocationName,
                parsedResult.locationName,
                lastManualCorrectedAnimeName,
                parsedResult.animeTitle,
                parsedResult.animeNames != null && !parsedResult.animeNames.isEmpty()
                        ? parsedResult.animeNames.get(0)
                        : null,
                currentLocation
        );
        if (isBlank(keyword)) {
            return;
        }
        tourInfoApiClient.matchTheme(keyword, getCurrentManagementAuthToken(), new TourInfoApiClient.ApiCallback<List<TourThemeMatchResult>>() {
            @Override
            public void onSuccess(List<TourThemeMatchResult> data) {
                if (isStaleSearch(searchGeneration) || data == null || data.isEmpty()) {
                    return;
                }
                TourThemeMatchResult theme = data.get(0);
                String supplement = buildManagementThemeSupplement(theme);
                if (isBlank(supplement)) {
                    return;
                }
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    setManagementSupplement(supplement);
                    applyManagementThemeInfoToCurrentResult(theme);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                Log.d(DEBUG_TAG, "management theme match skipped: " + exception.getMessage());
            }
        });
    }

    private void requestManagementRecognitionAssist(ParsedResult parsedResult, int searchGeneration) {
        if (tourInfoApiClient == null || parsedResult == null) {
            return;
        }
        String keyword = chooseFirstNonBlank(
                lastManualCorrectedLocationName,
                parsedResult.locationName,
                lastManualCorrectedAnimeName,
                parsedResult.animeTitle,
                parsedResult.animeNames != null && !parsedResult.animeNames.isEmpty()
                        ? parsedResult.animeNames.get(0)
                        : null,
                currentLocation
        );
        if (isBlank(keyword)) {
            return;
        }
        tourInfoApiClient.getRecognitionAssist(keyword, getCurrentManagementAppUserId(), getCurrentManagementAuthToken(), new TourInfoApiClient.ApiCallback<TourRecognitionAssistResponse>() {
            @Override
            public void onSuccess(TourRecognitionAssistResponse data) {
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration) || data == null
                            || data.getItems() == null || data.getItems().isEmpty()) {
                        return;
                    }
                    currentManagementAssistCandidates = new ArrayList<>(data.getItems());
                    TourRecognitionAssistCandidate candidate = currentManagementAssistCandidates.get(0);
                    if (candidate != null) {
                        String supplement = buildManagementAssistSupplement(candidate);
                        requestManagementLocationDetail(candidate, searchGeneration);
                        if (!isBlank(supplement)) {
                            addManagementSupplementSection(supplement);
                        }
                    }
                    showCorrectionLearningFeedback(false);
                    refreshSpotCandidateListWithManagementAssist(searchGeneration);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                Log.d(DEBUG_TAG, "management recognition assist skipped: " + exception.getMessage());
            }
        });
    }

    private void requestManagementLocationDetail(
            @Nullable TourRecognitionAssistCandidate candidate,
            int searchGeneration
    ) {
        if (tourInfoApiClient == null || candidate == null
                || candidate.getLocationId() == null || candidate.getLocationId() <= 0) {
            return;
        }
        tourInfoApiClient.getLocationDetail(candidate.getLocationId(), getCurrentManagementAuthToken(), new TourInfoApiClient.ApiCallback<TourLocationDetailResult>() {
            @Override
            public void onSuccess(TourLocationDetailResult data) {
                if (isStaleSearch(searchGeneration) || data == null) {
                    return;
                }
                String detailText = buildManagementLocationDetailSupplement(data);
                if (isBlank(detailText)) {
                    return;
                }
                runSafelyOnUiThread(() -> {
                    if (isStaleSearch(searchGeneration)) {
                        return;
                    }
                    addManagementSupplementSection(detailText);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                Log.d(DEBUG_TAG, "management location detail skipped: " + exception.getMessage());
            }
        });
    }

    private void submitManagementRecognitionRecord(
            String animeName,
            String locationName,
            String description,
            String imageUri,
            IdentifyMode recognitionMode,
            boolean isDomesticRecord,
            @Nullable Runnable afterCostSettled
    ) {
        if (tourInfoApiClient == null) {
            Log.d(DEBUG_TAG, "management record create skipped: client missing");
            runSafelyOnUiThread(() -> showBackendCostSection(buildManagementCostUnavailableText(
                    "后台客户端未初始化，已跳过计费同步。"
            )));
            finishAfterManagementCostWait(afterCostSettled);
            return;
        }
        runSafelyOnUiThread(() -> showBackendCostSection(buildManagementCostSyncingText()));
        AtomicBoolean costWaitSettled = new AtomicBoolean(false);
        Runnable finishAfterCost = () -> {
            if (afterCostSettled != null && costWaitSettled.compareAndSet(false, true)) {
                runSafelyOnUiThread(afterCostSettled);
            }
        };
        if (afterCostSettled != null) {
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if (costWaitSettled.compareAndSet(false, true)) {
                    Log.d(DEBUG_TAG, "management cost wait timeout; continue save action");
                    runSafelyOnUiThread(afterCostSettled);
                }
            }, MANAGEMENT_COST_WAIT_TIMEOUT_MS);
        }
        TourInfoApiClient.RecognitionRecordPayload payload = new TourInfoApiClient.RecognitionRecordPayload()
                .put("app_user_id", getCurrentManagementAppUserId())
                .put("image_uri", imageUri)
                .put("recognition_mode", recognitionMode != null
                        ? recognitionMode.name().toLowerCase(Locale.ROOT)
                        : "auto")
                .put("ai_model", chooseFirstNonBlank(lastDoubaoModelId, BuildConfig.DOUBAO_MODEL_ID, "doubao"))
                .put("recognized_theme", chooseFirstNonBlank(
                        animeName,
                        lastParsedResult != null ? lastParsedResult.animeTitle : null
                ))
                .put("recognized_location", chooseFirstNonBlank(
                        locationName,
                        lastParsedResult != null ? lastParsedResult.locationName : null
                ))
                .put("is_domestic", isDomesticRecord)
                .put("confidence", 0)
                .put("description", description)
                .put("user_confirmed", true)
                .put("status", "saved");
        addUsageEventIds(payload);
        addDoubaoUsagePayload(payload);
        Log.d(DEBUG_TAG, "management record create start: anime=" + animeName
                + ", location=" + locationName
                + ", mode=" + (recognitionMode != null ? recognitionMode.name() : "null")
                + ", domestic=" + isDomesticRecord
                + ", hasDoubaoUsage=" + (lastDoubaoUsageStats != null && lastDoubaoUsageStats.hasUsage())
                + ", serpApiCount=" + currentSerpApiSearchCount
                + ", tencentLocationCount=" + currentTencentLocationCallCount
                + ", locationGatewayCount=" + currentLocationGatewayCallCount);
        tourInfoApiClient.createRecognitionRecord(payload, getCurrentManagementAuthToken(), new TourInfoApiClient.ApiCallback<TourRecognitionRecordResult>() {
            @Override
            public void onSuccess(TourRecognitionRecordResult data) {
                if (data == null || data.getId() <= 0) {
                    Log.d(DEBUG_TAG, "management record create returned empty id");
                    runSafelyOnUiThread(() -> showBackendCostSection(buildManagementCostUnavailableText(
                            "后台记录已请求，但没有返回有效记录 ID，暂时无法计算费用。"
                    )));
                    finishAfterCost.run();
                    return;
                }
                lastManagementRecognitionId = data.getId();
                Log.d(DEBUG_TAG, "management record id=" + data.getId());
                requestManagementRecognitionCost(data.getId(), () -> {
                    if (afterCostSettled == null) {
                        return;
                    }
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                            finishAfterCost,
                            MANAGEMENT_COST_VISIBLE_DELAY_MS
                    );
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                Log.d(DEBUG_TAG, "management record create failed: " + exception.getMessage());
                runSafelyOnUiThread(() -> showBackendCostSection(buildManagementCostUnavailableText(
                        "后台记录创建失败：" + chooseFirstNonBlank(exception.getMessage(), "无法连接后台")
                )));
                finishAfterCost.run();
            }
        });
    }

    private void submitManagementCorrection(@Nullable String correctedAnimeName, @Nullable String correctedLocationName) {
        if (tourInfoApiClient == null || (isBlank(correctedAnimeName) && isBlank(correctedLocationName))) {
            lastCorrectionSyncStatus = "后台学习暂未同步但已继续匹配";
            Log.d(DEBUG_TAG, "management correction unavailable: client missing or empty correction");
            showCorrectionLearningFeedback(true);
            return;
        }
        String originalTheme = chooseFirstNonBlank(
                confirmedAnimeName,
                currentAnimeName,
                lastParsedResult != null ? lastParsedResult.animeTitle : null
        );
        String originalLocation = chooseFirstNonBlank(
                confirmedLocationName,
                confirmedSpotName,
                currentLocation,
                lastParsedResult != null ? lastParsedResult.locationName : null
        );
        String imageFingerprint = isBlank(correctedAnimeName) ? null : currentImageFingerprint;
        Uri correctedImage = selectedImageUri;
        TourInfoApiClient.CorrectionPayload payload = new TourInfoApiClient.CorrectionPayload()
                .put("recognition_id", lastManagementRecognitionId)
                .put("app_user_id", getCurrentManagementAppUserId())
                .put("original_theme", originalTheme)
                .put("corrected_theme", chooseFirstNonBlank(correctedAnimeName, originalTheme))
                .put("original_location", originalLocation)
                .put("corrected_location", chooseFirstNonBlank(correctedLocationName, originalLocation))
                .put("image_fingerprint", imageFingerprint)
                .put("correction_reason", buildCorrectionReason(correctedAnimeName, correctedLocationName));
        tourInfoApiClient.submitCorrection(payload, getCurrentManagementAuthToken(), new TourInfoApiClient.ApiCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                Log.d(DEBUG_TAG, "management correction submitted: anime=" + correctedAnimeName
                        + ", location=" + correctedLocationName);
                runSafelyOnUiThread(() -> {
                    if (!java.util.Objects.equals(selectedImageUri, correctedImage)) return;
                    lastCorrectionSyncStatus = isBlank(imageFingerprint)
                            ? buildCorrectionSubmittedStatus(correctedAnimeName, correctedLocationName)
                            : "已记录，同一张照片再次识别时会优先带出这部作品";
                    showCorrectionLearningFeedback(true);
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                Log.d(DEBUG_TAG, "management correction skipped: " + exception.getMessage());
                runSafelyOnUiThread(() -> {
                    if (!java.util.Objects.equals(selectedImageUri, correctedImage)) return;
                    lastCorrectionSyncStatus = "后台学习暂未同步但已继续匹配";
                    showCorrectionLearningFeedback(true);
                });
            }
        });
    }

    private void setManualCorrectionContext(
            @Nullable String correctedAnimeName,
            @Nullable String correctedLocationName,
            @Nullable String syncStatus
    ) {
        lastManualCorrectedAnimeName = normalizeOptionalText(correctedAnimeName);
        lastManualCorrectedLocationName = normalizeOptionalText(correctedLocationName);
        lastCorrectionSyncStatus = chooseFirstNonBlank(syncStatus, "");
        currentManagementAssistCandidates = null;
    }

    private void clearManualCorrectionContext() {
        currentImageFingerprint = null;
        lastManualCorrectedAnimeName = null;
        lastManualCorrectedLocationName = null;
        lastCorrectionSyncStatus = null;
        currentManagementAssistCandidates = null;
    }

    private String normalizeOptionalText(@Nullable String value) {
        return isBlank(value) ? null : value.trim();
    }

    private String buildCorrectionSubmittedStatus(@Nullable String correctedAnimeName, @Nullable String correctedLocationName) {
        boolean hasAnime = !isBlank(correctedAnimeName);
        boolean hasLocation = !isBlank(correctedLocationName);
        if (hasAnime && hasLocation) {
            return "作品纠正和地点纠正已提交";
        }
        if (hasLocation) {
            return "地点纠正已提交";
        }
        return "作品纠正已提交";
    }

    private void showCorrectionLearningFeedback(boolean showToast) {
        String feedbackText = buildCorrectionLearningFeedbackText();
        if (isBlank(feedbackText)) {
            return;
        }
        addOrReplaceManagementSupplementSection("纠正学习反馈", feedbackText);
        if (showToast && !isBlank(lastCorrectionSyncStatus)) {
            showToast(lastCorrectionSyncStatus);
        }
    }

    private String buildCorrectionLearningFeedbackText() {
        if (isBlank(lastManualCorrectedAnimeName)
                && isBlank(lastManualCorrectedLocationName)
                && isBlank(lastCorrectionSyncStatus)) {
            return "";
        }
        return joinLines(
                "纠正学习反馈",
                isBlank(lastManualCorrectedAnimeName) ? "" : "作品纠正：" + lastManualCorrectedAnimeName,
                isBlank(lastManualCorrectedLocationName) ? "" : "地点纠正：" + lastManualCorrectedLocationName,
                isBlank(lastManualCorrectedLocationName) ? "" : "本次地点纠正已参与当前候选排序",
                currentManagementAssistCandidates == null || currentManagementAssistCandidates.isEmpty()
                        ? "" : "后台学习候选：" + currentManagementAssistCandidates.size() + " 个",
                isBlank(lastCorrectionSyncStatus) ? "" : "状态：" + lastCorrectionSyncStatus
        );
    }

    private String buildCorrectionReason(@Nullable String correctedAnimeName, @Nullable String correctedLocationName) {
        boolean hasAnime = !isBlank(correctedAnimeName);
        boolean hasLocation = !isBlank(correctedLocationName);
        if (hasAnime && hasLocation) {
            return "用户手动纠正作品名和地点后重新匹配";
        }
        if (hasLocation) {
            return "用户手动纠正地点后重新匹配";
        }
        return "用户手动纠正作品名后重新匹配";
    }

    private void requestManagementRecognitionCost(int recognitionId) {
        requestManagementRecognitionCost(recognitionId, null);
    }

    private void requestManagementRecognitionCost(int recognitionId, @Nullable Runnable afterCostSettled) {
        if (tourInfoApiClient == null) {
            runSafelyOnUiThread(() -> showBackendCostSection(buildManagementCostUnavailableText(
                    "后台客户端未初始化，已跳过计费同步。"
            )));
            finishAfterManagementCostWait(afterCostSettled);
            return;
        }
        Log.d(DEBUG_TAG, "cost request start: recognitionId=" + recognitionId);
        tourInfoApiClient.getRecognitionCost(recognitionId, getCurrentManagementAuthToken(), new TourInfoApiClient.ApiCallback<TourRecognitionCostResult>() {
            @Override
            public void onSuccess(TourRecognitionCostResult data) {
                if (data == null) {
                    Log.d(DEBUG_TAG, "cost loaded empty: recognitionId=" + recognitionId);
                    runSafelyOnUiThread(() -> showBackendCostSection(buildManagementCostUnavailableText(
                            "后台已创建记录，但计费接口没有返回费用数据。"
                    )));
                    finishAfterManagementCostWait(afterCostSettled);
                    return;
                }
                String costText = buildManagementCostSupplement(data);
                runSafelyOnUiThread(() -> {
                    showBackendCostSection(costText);
                    Log.d(DEBUG_TAG, "cost loaded: recognitionId=" + recognitionId
                            + ", aiModel=" + data.getAiModelCost()
                            + ", map=" + data.getMapServiceCost()
                            + ", other=" + data.getOtherApiCost()
                            + ", total=" + data.getTotalCost()
                            + ", currency=" + data.getCurrency());
                });
                finishAfterManagementCostWait(afterCostSettled);
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                Log.d(DEBUG_TAG, "cost failed: recognitionId=" + recognitionId
                        + ", reason=" + exception.getMessage());
                runSafelyOnUiThread(() -> showBackendCostSection(buildManagementCostUnavailableText(
                        "计费接口请求失败：" + chooseFirstNonBlank(exception.getMessage(), "无法连接后台")
                )));
                finishAfterManagementCostWait(afterCostSettled);
            }
        });
    }

    private void finishAfterManagementCostWait(@Nullable Runnable afterCostSettled) {
        if (afterCostSettled != null) {
            runSafelyOnUiThread(afterCostSettled);
        }
    }

    private boolean shouldGateRecognitionRequest() {
        if (bypassTrialGateOnce) {
            bypassTrialGateOnce = false;
            return false;
        }
        return tourAuthSession == null || !tourAuthSession.isLoggedIn();
    }

    private void ensureRecognitionTrialAccess(@NonNull Runnable onAllowed) {
        if (tourAuthSession != null && tourAuthSession.isLoggedIn()) {
            onAllowed.run();
            return;
        }
        if (trialAccessCheckInProgress) {
            showToast("正在校验免费试用额度，请稍候");
            return;
        }
        if (trialAccessManager == null) {
            trialAccessManager = new TrialAccessManager(this);
        }
        if (tourInfoApiClient == null) {
            showToast("试用额度暂时无法校验，请登录或稍后重试");
            return;
        }
        trialAccessCheckInProgress = true;
        if (btnStartMatch != null) {
            btnStartMatch.setEnabled(false);
        }
        showToast("正在校验免费试用额度");
        String deviceId = trialAccessManager.getDeviceId();
        tourInfoApiClient.getTrialStatus(
                deviceId,
                TrialAccessManager.FEATURE_RECOGNITION,
                getCurrentManagementAuthToken(),
                new TourInfoApiClient.ApiCallback<TourTrialAccessResult>() {
                    @Override
                    public void onSuccess(TourTrialAccessResult data) {
                        runSafelyOnUiThread(() -> {
                            finishTrialAccessCheck();
                            if (data == null || !data.isAllowed()) {
                                showTrialLimitDialog();
                                return;
                            }
                            if (data.getRemaining() != null && data.getRemaining() > 0) {
                                showToast("今日免费试用剩余 " + data.getRemaining() + " 次");
                            }
                            onAllowed.run();
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception exception) {
                        Log.d(DEBUG_TAG, "trial consume failed: " + exception.getMessage(), exception);
                        runSafelyOnUiThread(() -> {
                            finishTrialAccessCheck();
                            showToast("试用额度暂时无法校验，请登录或稍后重试");
                        });
                    }
                }
        );
    }

    private void finishTrialAccessCheck() {
        trialAccessCheckInProgress = false;
        if (btnStartMatch != null && !recognitionLoading) {
            btnStartMatch.setEnabled(selectedImageUri != null);
        }
    }

    private void showTrialLimitDialog() {
        showActionBottomSheet(
                "今日免费试用已用完",
                "注册/登录后可继续使用识别、作品重匹配和后台学习功能。",
                "登录/注册",
                this::openAccountPage,
                "稍后再说"
        );
    }

    private void showActionBottomSheet(
            @NonNull String title,
            @NonNull String message,
            @NonNull String primaryLabel,
            @Nullable Runnable onPrimaryClick,
            @NonNull String secondaryLabel
    ) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.paletteForKey(this, colorTheme);
        BottomSheetDialog dialog = new BottomSheetDialog(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(28));

        View handle = new View(this);
        android.graphics.drawable.GradientDrawable handleBg = new android.graphics.drawable.GradientDrawable();
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(18);
        root.addView(handle, handleLp);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextSize(19f);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        root.addView(tvTitle);

        TextView tvMessage = new TextView(this);
        tvMessage.setText(message);
        tvMessage.setTextSize(14.5f);
        tvMessage.setLineSpacing(dp(4), 1f);
        tvMessage.setTextColor(palette.textBody);
        LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        msgLp.topMargin = dp(10);
        msgLp.bottomMargin = dp(22);
        root.addView(tvMessage, msgLp);

        MaterialButton btnPrimary = new MaterialButton(this);
        btnPrimary.setText(primaryLabel);
        btnPrimary.setAllCaps(false);
        btnPrimary.setTextSize(14.5f);
        btnPrimary.setTypeface(btnPrimary.getTypeface(), android.graphics.Typeface.BOLD);
        btnPrimary.setCornerRadius(dp(16));
        btnPrimary.setInsetTop(0);
        btnPrimary.setInsetBottom(0);
        btnPrimary.setMinHeight(dp(44));
        btnPrimary.setMinimumHeight(dp(44));
        btnPrimary.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        AppThemeStyler.stylePrimaryFilledButton(btnPrimary, palette);
        UiMotionHelper.attachSpringPress(btnPrimary);
        btnPrimary.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            if (onPrimaryClick != null) {
                onPrimaryClick.run();
            }
        });
        root.addView(btnPrimary, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        MaterialButton btnSecondary = new MaterialButton(this);
        btnSecondary.setText(secondaryLabel);
        btnSecondary.setAllCaps(false);
        btnSecondary.setTextSize(14f);
        btnSecondary.setTypeface(btnSecondary.getTypeface(), android.graphics.Typeface.BOLD);
        btnSecondary.setCornerRadius(dp(16));
        btnSecondary.setInsetTop(0);
        btnSecondary.setInsetBottom(0);
        btnSecondary.setMinHeight(dp(44));
        btnSecondary.setMinimumHeight(dp(44));
        btnSecondary.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnSecondary.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        btnSecondary.setStrokeWidth(dp(1));
        btnSecondary.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnSecondary.setTextColor(palette.textPrimary);
        btnSecondary.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));
        UiMotionHelper.attachSpringPress(btnSecondary);
        btnSecondary.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        LinearLayout.LayoutParams secondaryLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        secondaryLp.topMargin = dp(10);
        root.addView(btnSecondary, secondaryLp);

        AppThemeStyler.applyToBottomSheet(this, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private String getCurrentManagementAppUserId() {
        if (tourAuthSession == null) {
            return TourAuthSession.LOCAL_APP_USER_ID;
        }
        return chooseFirstNonBlank(tourAuthSession.getCurrentAppUserId(), TourAuthSession.LOCAL_APP_USER_ID);
    }

    private String getCurrentManagementAuthToken() {
        if (tourAuthSession == null || !tourAuthSession.isLoggedIn()) {
            return "";
        }
        return chooseFirstNonBlank(tourAuthSession.getToken(), "");
    }

    private void cacheDoubaoUsage(@Nullable DoubaoVisionClient.RecognitionResponse response) {
        lastDoubaoModelId = response == null ? null : response.modelName;
        lastVisionModelLabel = response == null
                ? null
                : chooseFirstNonBlank(response.actualModelLabel, response.modelName);
        lastVisionFallbackUsed = response != null && response.fallbackUsed;
        lastVisionFallbackReason = response == null ? null : response.fallbackReason;
        lastVisionImageFingerprint = response == null ? null : response.getImageFingerprint();
        lastVisionWorkCandidates = response == null ? Collections.emptyList() : response.getWorkCandidates();
        lastDoubaoUsageStats = response == null ? null : response.usageStats;
        lastDoubaoUsageEventId = response == null ? null : response.usageEventId;
        captureUsageEventId(lastDoubaoUsageEventId);
        if (response != null
                && (tourAuthSession == null || !tourAuthSession.isLoggedIn())
                && trialAccessManager != null) {
            TrialAccessManager.TrialSnapshot snapshot = trialAccessManager.markRecognitionConsumed();
            Log.d(DEBUG_TAG, "anonymous trial mirrored locally, remaining=" + snapshot.getRemaining());
        }
        if (lastDoubaoUsageStats == null || !lastDoubaoUsageStats.hasUsage()) {
            Log.d(DEBUG_TAG, "doubao usage missing in response");
            return;
        }
        Log.d(DEBUG_TAG, "doubao usage: inputTokens=" + lastDoubaoUsageStats.inputTokens
                + ", cachedInputTokens=" + lastDoubaoUsageStats.cachedInputTokens
                + ", outputTokens=" + lastDoubaoUsageStats.outputTokens
                + ", totalTokens=" + lastDoubaoUsageStats.totalTokens);
    }

    private void addDoubaoUsagePayload(TourInfoApiClient.RecognitionRecordPayload payload) {
        if (payload == null) {
            return;
        }
        if (!isBlank(lastDoubaoUsageEventId)) {
            payload.put("usage_available", true);
            Log.d(DEBUG_TAG, "management usage linked by Sites usage event");
            return;
        }
        boolean hasProviderUsage = lastDoubaoUsageStats != null && lastDoubaoUsageStats.hasUsage();
        if (!hasProviderUsage) {
            payload.put("usage_available", false);
            Log.d(DEBUG_TAG, "management usage payload skipped: provider usage missing");
            return;
        }
        payload.put("service_provider", "doubao")
                .put("service_type", "vision_recognition")
                .put("endpoint", TourManagementBackendConfig.resolveBaseUrl(this) + "/api/app/vision/identify")
                .put("model_id", chooseFirstNonBlank(lastDoubaoModelId, BuildConfig.DOUBAO_MODEL_ID, "doubao"))
                .put("input_tokens", lastDoubaoUsageStats.inputTokens)
                .put("output_tokens", lastDoubaoUsageStats.outputTokens)
                .put("total_tokens", lastDoubaoUsageStats.totalTokens)
                .put("cached_input_tokens", lastDoubaoUsageStats.cachedInputTokens)
                .put("request_count", 1)
                .put("usage_available", true)
                .put("usage_estimated", false);
        Log.d(DEBUG_TAG, "management usage payload: providerUsage=true"
                + ", inputTokens=" + lastDoubaoUsageStats.inputTokens
                + ", cachedInputTokens=" + lastDoubaoUsageStats.cachedInputTokens
                + ", outputTokens=" + lastDoubaoUsageStats.outputTokens
                + ", totalTokens=" + lastDoubaoUsageStats.totalTokens);
    }

    private void addUsageEventIds(@Nullable TourInfoApiClient.RecognitionRecordPayload payload) {
        if (payload == null || currentUsageEventIds.isEmpty()) {
            return;
        }
        payload.put("usage_event_ids", new ArrayList<>(currentUsageEventIds));
        Log.d(DEBUG_TAG, "linking Sites usage events, count=" + currentUsageEventIds.size());
    }

    private void captureUsageEventId(@Nullable String usageEventId) {
        if (!isBlank(usageEventId)) {
            currentUsageEventIds.add(usageEventId.trim());
        }
    }

    private void addExternalApiUsagePayload(TourInfoApiClient.RecognitionRecordPayload payload) {
        if (payload == null) {
            return;
        }
        payload.put("serpapi_search_count", currentSerpApiSearchCount)
                .put("tencent_location_call_count", currentTencentLocationCallCount)
                .put("location_gateway_call_count", currentLocationGatewayCallCount)
                .put("external_usage_available", true);
        Log.d(DEBUG_TAG, "external usage payload: serpApi=" + currentSerpApiSearchCount
                + ", tencentLocation=" + currentTencentLocationCallCount
                + ", locationGateway=" + currentLocationGatewayCallCount);
    }

    private String buildManagementThemeSupplement(TourThemeMatchResult theme) {
        if (theme == null) {
            return "";
        }
        return joinLines(
                "后台辅助信息",
                "匹配主题：" + chooseFirstNonBlank(theme.getThemeName(), "未命名主题"),
                "主题类型：" + chooseFirstNonBlank(theme.getThemeType(), "未配置"),
                isBlank(theme.getDescription()) ? "" : "作品介绍：" + theme.getDescription()
        );
    }

    private void applyManagementThemeInfoToCurrentResult(@Nullable TourThemeMatchResult theme) {
        if (theme == null || currentResultMode != ResultMode.OVERSEAS) {
            return;
        }
        String workInfo = buildManagementWorkInfoText(theme);
        if (!isBlank(workInfo)) {
            showWorkInfoSection(workInfo);
        }
        String coverUrl = theme.getCoverUrl();
        cacheBasicWorkInfoFromManagement(
                chooseFirstNonBlank(theme.getThemeName(), currentAnimeName, confirmedAnimeName),
                theme.getThemeType(),
                theme.getDescription(),
                coverUrl
        );
        if (showWorkCoverImage(coverUrl) && canStoreWorkCover()) {
            currentReferenceUrl = coverUrl;
            if (!isBlank(confirmedAnimeName)) {
                confirmedReferenceUrl = coverUrl;
            }
        }
    }

    private String buildManagementWorkInfoText(TourThemeMatchResult theme) {
        if (theme == null) {
            return "";
        }
        return joinLines(
                isBlank(theme.getThemeName()) ? "" : "作品名：" + theme.getThemeName(),
                isBlank(theme.getThemeType()) ? "" : "类型：" + theme.getThemeType(),
                isBlank(theme.getDescription()) ? "" : "简介：" + theme.getDescription()
        );
    }

    private boolean shouldApplyManagementWorkInfoFallback(String animeName) {
        if (currentResultMode != ResultMode.OVERSEAS || isBlank(animeName)) {
            return false;
        }
        if (!isSameWorkTitleForCurrentResult(currentAnimeName, animeName)
                && !isSameWorkTitleForCurrentResult(confirmedAnimeName, animeName)) {
            return false;
        }
        if (tvWorkInfo == null || tvWorkInfo.getText() == null) {
            return true;
        }
        String value = tvWorkInfo.getText().toString();
        if (isBlank(value)) {
            return true;
        }
        return value.contains("Bangumi")
                || value.contains("正在")
                || value.contains("暂未")
                || value.contains("后台学习资料");
    }

    private String buildManagementAssistWorkInfoText(
            String animeName,
            @Nullable TourRecognitionAssistCandidate candidate
    ) {
        if (candidate == null) {
            return "";
        }
        String themeName = chooseFirstNonBlank(candidate.getThemeName(), animeName);
        String sourceText = "learned".equals(candidate.getCandidateSource())
                ? "后台学习记录"
                : "后台候选记录";
        return joinLines(
                isBlank(themeName) ? "" : "作品名：" + themeName,
                "资料来源：" + sourceText,
                isBlank(candidate.getLocationName()) ? "" : "关联地点：" + candidate.getLocationName(),
                "匹配分：" + formatCostAmount(candidate.getScore()),
                candidate.getUserConfirmedCount() > 0
                        ? "你已确认过：" + candidate.getUserConfirmedCount() + " 次"
                        : "",
                candidate.getGlobalConfirmedCount() > 0
                        ? "全局确认：" + candidate.getGlobalConfirmedCount() + " 次"
                        : "",
                isBlank(candidate.getRecommendReason()) ? "" : "依据：" + candidate.getRecommendReason(),
                "Bangumi 暂不可达时，已先使用后台学习记录作为作品资料兜底。"
        );
    }

    private String buildManagementAssistSupplement(TourRecognitionAssistCandidate candidate) {
        if (candidate == null || isBlank(candidate.getLocationName())) {
            return "";
        }
        String sourceText = "learned".equals(candidate.getCandidateSource())
                ? "用户学习候选"
                : "正式地点库";
        return joinLines(
                "识别学习辅助",
                "候选地点：" + candidate.getLocationName(),
                isBlank(candidate.getThemeName()) ? "" : "关联主题：" + candidate.getThemeName(),
                "候选来源：" + sourceText,
                "综合评分：" + formatCostAmount(candidate.getScore()),
                isBlank(candidate.getAddress()) ? "" : "地址：" + candidate.getAddress(),
                isBlank(candidate.getRecommendReason()) ? "" : "推荐依据：" + candidate.getRecommendReason()
        );
    }

    private String buildManagementLocationDetailSupplement(TourLocationDetailResult detail) {
        if (detail == null || isBlank(detail.getLocationName())) {
            return "";
        }
        return joinLines(
                "后台地点详情补充",
                "地点：" + detail.getLocationName(),
                isBlank(detail.getLocationType()) ? "" : "类型：" + detail.getLocationType(),
                isBlank(detail.getAddress()) ? "" : "地址：" + detail.getAddress(),
                isBlank(detail.getCity()) ? "" : "城市：" + detail.getCity(),
                isBlank(detail.getCountry()) ? "" : "国家：" + detail.getCountry(),
                isBlank(detail.getDescription()) ? "" : "说明：" + detail.getDescription()
        );
    }

    private String buildManagementCostSyncingText() {
        return joinLines(
                "本次费用",
                "状态：正在同步后台计费，请稍候。"
        );
    }

    private String buildManagementCostUnavailableText(String reason) {
        return joinLines(
                "本次费用",
                "状态：" + chooseFirstNonBlank(reason, "后台暂时没有返回计费结果。"),
                buildLocalUsageCostText(true)
        );
    }

    private String buildManagementCostSupplement(TourRecognitionCostResult cost) {
        if (cost == null) {
            return "";
        }
        String currency = chooseFirstNonBlank(cost.getCurrency(), "CNY");
        boolean allZero = cost.getAiModelCost() <= 0
                && cost.getMapServiceCost() <= 0
                && cost.getOtherApiCost() <= 0
                && cost.getTotalCost() <= 0;
        String statusLine = allZero
                ? "状态：后台已同步，本次后台返回费用为 0。"
                : "状态：后台已返回本次费用。";
        return joinLines(
                "本次费用",
                statusLine,
                buildLocalUsageCostText(allZero),
                "后台 AI 模型：" + formatCostAmount(cost.getAiModelCost()) + " " + currency,
                "后台地图服务：" + formatCostAmount(cost.getMapServiceCost()) + " " + currency,
                "后台其他接口：" + formatCostAmount(cost.getOtherApiCost()) + " " + currency,
                "后台合计：" + formatCostAmount(cost.getTotalCost()) + " " + currency
        );
    }

    private String buildLocalUsageCostText(boolean shouldShowLocalFallback) {
        boolean hasDoubaoUsage = lastDoubaoUsageStats != null && lastDoubaoUsageStats.hasUsage();
        boolean hasExternalUsage = currentSerpApiSearchCount > 0
                || currentTencentLocationCallCount > 0
                || currentLocationGatewayCallCount > 0;
        if (!shouldShowLocalFallback && !hasDoubaoUsage && !hasExternalUsage) {
            return "";
        }

        double externalCostCny = calculateConfiguredExternalApiCostCny();
        String externalCostLine = externalCostCny > 0
                ? "外部接口折算：" + formatCostAmount(externalCostCny) + " CNY"
                : "外部接口折算：等待后台账单或本地单次价格配置。";
        if (!hasDoubaoUsage) {
            return joinLines(
                    "AI 模型用量：本次未返回 token usage，无法本地折算。",
                    buildExternalApiUsageText(),
                    externalCostLine
            );
        }

        DoubaoOfficialCost cost = calculateDoubaoOfficialCost(lastDoubaoUsageStats);
        return joinLines(
                "AI 模型用量：输入 " + lastDoubaoUsageStats.inputTokens
                        + " token，缓存命中 " + lastDoubaoUsageStats.cachedInputTokens
                        + " token，输出 " + lastDoubaoUsageStats.outputTokens
                        + " token，总计 " + lastDoubaoUsageStats.totalTokens + " token",
                "AI 模型折算：" + formatCostAmount(cost.totalCostCny) + " CNY",
                buildExternalApiUsageText(),
                externalCostLine,
                "本地折算合计：" + formatCostAmount(cost.totalCostCny + externalCostCny) + " CNY"
        );
    }

    private String buildExternalApiUsageText() {
        if (currentSerpApiSearchCount <= 0
                && currentTencentLocationCallCount <= 0
                && currentLocationGatewayCallCount <= 0) {
            return "外部接口调用：本次未触发额外付费接口。";
        }
        return joinLines(
                currentSerpApiSearchCount > 0 ? "SerpApi 搜图：" + currentSerpApiSearchCount + " 次" : "",
                currentTencentLocationCallCount > 0 ? "腾讯定位：" + currentTencentLocationCallCount + " 次" : "",
                currentLocationGatewayCallCount > 0 ? "地点网关：" + currentLocationGatewayCallCount + " 次" : ""
        );
    }

    private double calculateConfiguredExternalApiCostCny() {
        return 0d;
    }
    private DoubaoOfficialCost calculateDoubaoOfficialCost(DoubaoVisionClient.UsageStats usageStats) {
        int inputTokens = Math.max(0, usageStats.inputTokens);
        int cachedInputTokens = Math.max(0, Math.min(usageStats.cachedInputTokens, inputTokens));
        int billableInputTokens = Math.max(0, inputTokens - cachedInputTokens);
        int outputTokens = Math.max(0, usageStats.outputTokens);

        double inputPrice = DOUBAO_LITE_TIER_1_INPUT_PRICE_PER_MILLION;
        double cachedInputPrice = DOUBAO_LITE_TIER_1_CACHED_INPUT_PRICE_PER_MILLION;
        double outputPrice = DOUBAO_LITE_TIER_1_OUTPUT_PRICE_PER_MILLION;
        String tierLabel = "输入长度 <= 32K";

        String effectiveModel = chooseFirstNonBlank(lastDoubaoModelId, BuildConfig.DOUBAO_MODEL_ID, "");
        if (effectiveModel.startsWith("doubao-seed-2-1-lite")) {
            inputPrice = 0.8d;
            cachedInputPrice = 0.16d;
            outputPrice = 2.7d;
            tierLabel = "Seed 2.1 Lite 官方估算";
        } else if (effectiveModel.startsWith("doubao-seed-evolving") || "doubao-seed-2-1-pro-260915".equals(effectiveModel)) {
            inputPrice = 6d;
            cachedInputPrice = 1.2d;
            outputPrice = 30d;
            tierLabel = "Seed Evolving / Pro 官方估算";
        } else if (inputTokens > DOUBAO_LITE_TIER_2_MAX_INPUT_TOKENS) {
            inputPrice = DOUBAO_LITE_TIER_3_INPUT_PRICE_PER_MILLION;
            cachedInputPrice = DOUBAO_LITE_TIER_3_CACHED_INPUT_PRICE_PER_MILLION;
            outputPrice = DOUBAO_LITE_TIER_3_OUTPUT_PRICE_PER_MILLION;
            tierLabel = "输入长度 128K-256K";
        } else if (inputTokens > DOUBAO_LITE_TIER_1_MAX_INPUT_TOKENS) {
            inputPrice = DOUBAO_LITE_TIER_2_INPUT_PRICE_PER_MILLION;
            cachedInputPrice = DOUBAO_LITE_TIER_2_CACHED_INPUT_PRICE_PER_MILLION;
            outputPrice = DOUBAO_LITE_TIER_2_OUTPUT_PRICE_PER_MILLION;
            tierLabel = "输入长度 32K-128K";
        }

        double totalCostCny = (billableInputTokens * inputPrice
                + cachedInputTokens * cachedInputPrice
                + outputTokens * outputPrice) / 1_000_000d;
        return new DoubaoOfficialCost(totalCostCny, tierLabel);
    }

    private String formatCostAmount(double amount) {
        return String.format(Locale.CHINA, "%.4f", amount);
    }

    private void setManagementSupplement(String supplementText) {
        lastManagementSupplementText = supplementText;
        appendManagementSupplementToDescription(lastManagementSupplementText);
    }

    private void addManagementSupplementSection(String sectionText) {
        if (isBlank(sectionText)) {
            return;
        }
        if (isBlank(lastManagementSupplementText)) {
            lastManagementSupplementText = sectionText;
        } else if (!lastManagementSupplementText.contains(sectionText)) {
            lastManagementSupplementText = joinLines(lastManagementSupplementText, "", sectionText);
        }
        appendManagementSupplementToDescription(lastManagementSupplementText);
    }

    private void addOrReplaceManagementSupplementSection(String sectionTitle, String sectionText) {
        if (isBlank(sectionTitle) || isBlank(sectionText)) {
            return;
        }
        lastManagementSupplementText = removeManagementSupplementSection(lastManagementSupplementText, sectionTitle);
        addManagementSupplementSection(sectionText);
    }

    private String removeManagementSupplementSection(@Nullable String text, String sectionTitle) {
        if (isBlank(text) || isBlank(sectionTitle)) {
            return "";
        }
        String[] sections = text.trim().split("\\n\\s*\\n");
        List<String> keptSections = new ArrayList<>();
        for (String section : sections) {
            if (isBlank(section)) {
                continue;
            }
            String trimmed = section.trim();
            if (!trimmed.startsWith(sectionTitle)) {
                keptSections.add(trimmed);
            }
        }
        return joinWithSeparator(keptSections, "\n\n");
    }

    private void appendManagementSupplementToDescription(@Nullable String supplementText) {
        if (isBlank(supplementText)) {
            return;
        }
        TextView target = currentResultMode == ResultMode.DOMESTIC && tvDomesticIntro != null
                ? tvDomesticIntro
                : tvDesc;
        if (target == null) {
            return;
        }
        String currentText = target.getText() != null ? target.getText().toString() : "";
        int markerIndex = currentText.indexOf("后台辅助信息");
        if (markerIndex < 0) {
            markerIndex = currentText.indexOf("本次估算成本");
        }
        if (markerIndex < 0) {
            markerIndex = currentText.indexOf("识别学习辅助");
        }
        if (markerIndex < 0) {
            markerIndex = currentText.indexOf("后台辅助信息");
        }
        if (markerIndex < 0) {
            markerIndex = currentText.indexOf("本次估算成本");
        }
        if (markerIndex < 0) {
            markerIndex = currentText.indexOf("纠正学习反馈");
        }
        String baseText = markerIndex >= 0
                ? currentText.substring(0, markerIndex).trim()
                : currentText.trim();
        target.setVisibility(View.VISIBLE);
        target.setText(joinLines(baseText, "", supplementText));
    }

    private String extractLabeledValue(String text, String... labels) {
        String[] lines = text.split("\\n");
        for (String rawLine : lines) {
            String line = sanitizeLine(rawLine);
            if (line.isEmpty()) {
                continue;
            }
            for (String label : labels) {
                String value = tryExtractAfterLabel(line, label);
                if (!value.isEmpty()) {
                    return value;
                }
            }
        }

        for (String label : labels) {
            Pattern pattern = Pattern.compile(Pattern.quote(label) + "\\s*[：:]\\s*([^\\n]+)");
            Matcher matcher = pattern.matcher(text);
            if (matcher.find()) {
                String value = cleanExtractedValue(matcher.group(1));
                if (!value.isEmpty()) {
                    return value;
                }
            }
        }
        return "";
    }

    private String tryExtractAfterLabel(String line, String label) {
        String normalizedLine = line
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .trim();
        String[] candidates = new String[] {
                label + "：",
                label + ":",
                "【" + label + "】",
                "[" + label + "]",
                label
        };
        for (String candidate : candidates) {
            if (normalizedLine.startsWith(candidate)) {
                String value = normalizedLine.substring(candidate.length()).trim();
                return cleanExtractedValue(value);
            }
        }
        return "";
    }

    private String sanitizeLine(String line) {
        return line
                .replace('\u3000', ' ')
                .replaceAll("^\\s*[-*+>#\\d.()]+\\s*", "")
                .trim();
    }

    private String cleanExtractedValue(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value
                .replaceAll("^[：:：\\-\\s]+", "")
                .replaceAll("[*_`#]+", "")
                .trim();
        cleaned = cleaned.replaceAll("\\s{2,}", " ");
        return cleaned;
    }

    private String extractAnimeTitleFallback(String text) {
        Matcher matcher = Pattern.compile("《[^》]{1,40}》").matcher(text);
        if (matcher.find()) {
            return matcher.group();
        }

        for (String rawLine : text.split("\\n")) {
            String line = sanitizeLine(rawLine);
            if (line.isEmpty()) {
                continue;
            }
            if (line.length() <= 30 && !line.contains("地点") && !line.contains("剧情")) {
                return line;
            }
        }
        return "";
    }

    private String extractLocationFallback(String text) {
        String[] lines = text.split("\\n");
        for (String rawLine : lines) {
            String line = sanitizeLine(rawLine);
            if (line.isEmpty()) {
                continue;
            }
            if (line.contains("站") || line.contains("桥") || line.contains("神社")
                    || line.contains("街") || line.contains("海岸") || line.contains("学校")
                    || line.contains("坡") || line.contains("路口") || line.contains("公园")
                    || line.contains("车站") || line.contains("码头") || line.contains("寺")
                    || line.contains("湖") || line.contains("岛")) {
                if (!line.contains("剧情") && !line.contains("动漫") && !line.contains("作品")) {
                    return line;
                }
            }
        }
        return "";
    }

    private String buildSummary(String fullReply, String animeTitle, String locationName) {
        List<String> summaryLines = new ArrayList<>();
        for (String rawLine : fullReply.split("\\n")) {
            String sanitized = sanitizeLine(rawLine);
            if (sanitized.isEmpty()) {
                continue;
            }
            if (containsAnyLabel(sanitized,
                    "动漫名称", "动画名称", "作品名称", "番剧名称",
                    "现实地点", "取景地", "巡礼地点", "原型地", "对应地点")) {
                continue;
            }
            if (!animeTitle.isEmpty() && sanitized.equals(animeTitle)) {
                continue;
            }
            if (!locationName.isEmpty() && sanitized.equals(locationName)) {
                continue;
            }
            summaryLines.add(sanitized);
        }

        String summary = String.join("\n\n", summaryLines).trim();
        if (!summary.isEmpty()) {
            return summary;
        }

        String fallback = fullReply;
        if (!animeTitle.isEmpty()) {
            fallback = fallback.replace(animeTitle, "").trim();
        }
        if (!locationName.isEmpty()) {
            fallback = fallback.replace(locationName, "").trim();
        }
        return fallback.trim();
    }

    private boolean containsAnyLabel(String text, String... labels) {
        for (String label : labels) {
            if (text.startsWith(label + "：")
                    || text.startsWith(label + ":")
                    || text.equals(label)
                    || text.startsWith("【" + label + "】")
                    || text.startsWith("[" + label + "]")) {
                return true;
            }
        }
        return false;
    }

    private String normalizeAnimeKeyword(String animeTitle) {
        if (animeTitle == null) {
            return "";
        }
        String keyword = animeTitle.trim();
        if (keyword.startsWith("《") && keyword.endsWith("》") && keyword.length() > 2) {
            keyword = keyword.substring(1, keyword.length() - 1);
        }
        keyword = keyword.replaceAll("^(动漫名称|动画名称|作品名称|番剧名称)\\s*[：:]\\s*", "");
        keyword = keyword.replaceAll("\\s+", " ").trim();
        if ("AI 待确认作品".equals(keyword)) {
            return "";
        }
        return keyword;
    }

    private String chooseFirstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (!isBlank(value)) {
                return value.trim();
            }
        }
        return "";
    }

    private boolean hasNextCandidate() {
        return currentCandidateNames != null
                && currentCandidateIndex >= 0
                && currentCandidateIndex + 1 < currentCandidateNames.size();
    }

    private String getCurrentCandidateName(String fallbackName) {
        if (currentCandidateNames != null
                && currentCandidateIndex >= 0
                && currentCandidateIndex < currentCandidateNames.size()) {
            return currentCandidateNames.get(currentCandidateIndex);
        }
        return fallbackName;
    }

    private String getUserSelectedAnimeName(@Nullable ParsedResult parsedResult) {
        if (parsedResult != null) {
            String firstCandidate = parsedResult.animeNames != null && !parsedResult.animeNames.isEmpty()
                    ? parsedResult.animeNames.get(0)
                    : null;
            return chooseFirstNonBlank(firstCandidate, parsedResult.animeTitle, getCurrentCandidateName(""));
        }
        return getCurrentCandidateName("");
    }

    private int beginNewSearchGeneration() {
        activeSearchGeneration++;
        candidateInteractionStarted = false;
        if (researchClient != null) researchClient.cancelAll();
        clearSpotCandidateContext();
        resetCurrentUsageCounters();
        clearConfirmedPilgrimageSelection();
        return activeSearchGeneration;
    }

    private void resetCurrentUsageCounters() {
        currentSerpApiSearchCount = 0;
        currentTencentLocationCallCount = 0;
        currentLocationGatewayCallCount = 0;
        lastDoubaoUsageStats = null;
        lastDoubaoModelId = null;
        lastDoubaoUsageEventId = null;
        lastVisionModelLabel = null;
        lastVisionFallbackUsed = false;
        lastVisionFallbackReason = null;
        lastVisionImageFingerprint = null;
        lastVisionWorkCandidates = Collections.emptyList();
        currentUsageEventIds.clear();
    }

    private boolean isStaleSearch(int searchGeneration) {
        return searchGeneration != activeSearchGeneration;
    }

    private int parseIntSafely(String value) {
        if (isBlank(value)) {
            return 0;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception ignored) {
            return 0;
        }
    }

    private String buildResultText(
            ParsedResult parsedResult,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            AnitabiApiClient.PointDetail firstPoint,
            boolean hasMultiplePoints
    ) {
        String animeDisplayName = chooseFirstNonBlank(
                bangumiLiteResponse.getCn(),
                bangumiLiteResponse.getTitle(),
                parsedResult.animeTitle,
                "AI 识别结果"
        );
        if (currentIdentifyMode == IdentifyMode.ANIME) {
            animeDisplayName = chooseFirstNonBlank(getUserSelectedAnimeName(parsedResult), animeDisplayName);
        }
        String locationDisplayName = chooseFirstNonBlank(
                firstPoint.getName(),
                parsedResult.locationName,
                bangumiLiteResponse.getCity(),
                "巡礼地点待进一步确认"
        );

        List<String> lines = new ArrayList<>();
        lines.add("识别作品：" + animeDisplayName);
        if (!isBlank(bangumiLiteResponse.getTitle())
                && !bangumiLiteResponse.getTitle().equals(animeDisplayName)) {
            lines.add("原名：" + bangumiLiteResponse.getTitle());
        }
        lines.add("巡礼地点：" + locationDisplayName);
        if (!isBlank(bangumiLiteResponse.getCity())) {
            lines.add("所在城市：" + bangumiLiteResponse.getCity());
        }
        int pointEpisode = parseIntSafely(firstPoint.getEp());
        if (pointEpisode > 0) {
            lines.add("关联集数：第" + pointEpisode + "集");
        } else if (!isBlank(firstPoint.getEp())) {
            lines.add("关联集数：" + firstPoint.getEp().trim());
        }
        if (!isBlank(firstPoint.getMark())) {
            lines.add("同地点巡礼备注：" + firstPoint.getMark().trim());
        }
        if (!isBlank(firstPoint.getOrigin())) {
            lines.add("图片来源：" + firstPoint.getOrigin());
        }
        if (hasMultiplePoints) {
            lines.add("找到多个地点，当前展示最接近识别地点的一条。");
        }
        if (!isBlank(parsedResult.summary)) {
            lines.add("");
            lines.add("场景解读：" + parsedResult.summary);
        }
        return joinLines(lines);
    }

    private String appendWorkIntroToDescription(
            String description,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse
    ) {
        return description;
    }

    private String buildWorkInfoSectionText(
            String selectedAnimeName,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse
    ) {
        String workIntroText = buildWorkIntroText(bangumiLiteResponse);
        if (!isBlank(workIntroText)) {
            return workIntroText;
        }
        return buildBasicWorkInfoText(selectedAnimeName);
    }

    private String buildCachedWorkInfoSectionText(
            String selectedAnimeName,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            @Nullable String statusText
    ) {
        String workInfoText = buildWorkInfoSectionText(selectedAnimeName, bangumiLiteResponse);
        if (isBlank(statusText)) {
            return workInfoText;
        }
        return joinLines(workInfoText, "", statusText);
    }

    private String buildBasicWorkInfoText(String animeName) {
        if (isBlank(animeName)) {
            return "";
        }
        return joinLines(
                "作品名：" + animeName,
                "资料状态：已使用基础作品名兜底。",
                "暂未拿到完整作品资料；已先使用该作品名作为当前巡礼匹配约束。"
        );
    }

    private String buildWorkInfoLoadingText(String animeName) {
        if (isBlank(animeName)) {
            return "";
        }
        return joinLines(
                "作品名：" + animeName,
                "资料状态：正在从 Bangumi 获取作品资料与封面。"
        );
    }

    private String buildWorkInfoUnavailableText(String animeName) {
        if (isBlank(animeName)) {
            return "";
        }
        return joinLines(
                "作品名：" + animeName,
                "资料状态：Bangumi 网络不可达或未匹配到准确作品。",
                "已保留当前作品名和巡礼地点结果，并会尝试使用后台学习或图片搜索补充封面。",
                "如需加载 Bangumi 简介和封面，请在真机开启可访问 Bangumi 的网络或 VPN 后重新识别。"
        );
    }

    private String buildWorkIntroText(AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse) {
        if (bangumiLiteResponse == null) {
            return "";
        }
        List<String> lines = new ArrayList<>();
        String cnName = chooseFirstNonBlank(
                bangumiLiteResponse.getSubjectNameCn(),
                bangumiLiteResponse.getCn()
        );
        String originalName = chooseFirstNonBlank(
                bangumiLiteResponse.getSubjectName(),
                bangumiLiteResponse.getTitle()
        );
        if (!isBlank(cnName)) {
            lines.add("中文名：" + cnName);
        }
        if (!isBlank(originalName) && !originalName.equals(cnName)) {
            lines.add("原名：" + originalName);
        }
        if (!isBlank(bangumiLiteResponse.getSubjectDate())) {
            lines.add("放送日期：" + bangumiLiteResponse.getSubjectDate());
        }
        Integer eps = bangumiLiteResponse.getSubjectEps();
        if (eps != null && eps > 0) {
            lines.add("集数：" + eps);
        }
        if (!isBlank(bangumiLiteResponse.getSubjectPlatform())) {
            lines.add("类型：" + bangumiLiteResponse.getSubjectPlatform());
        }
        int pointsLength = parseIntSafely(bangumiLiteResponse.getPointsLength());
        if (pointsLength > 0) {
            lines.add("Anitabi 收录巡礼点：" + pointsLength);
        }
        if (!isBlank(bangumiLiteResponse.getSubjectSummary())) {
            lines.add("简介：" + bangumiLiteResponse.getSubjectSummary());
        }
        return joinLines(lines);
    }

    private String buildSupplementText(
            ParsedResult parsedResult,
            AnitabiApiClient.BangumiLiteResponse bangumiLiteResponse,
            AnitabiApiClient.PointDetail firstPoint,
            boolean hasMultiplePoints
    ) {
        List<String> lines = new ArrayList<>();
        if (!isBlank(parsedResult.locationName) && !parsedResult.locationName.equals(firstPoint.getName())) {
            lines.add("大模型推测场景：" + parsedResult.locationName);
        }
        int screenshotSecond = parseIntSafely(firstPoint.getS());
        if (screenshotSecond > 0) {
            lines.add("截图时间点：" + screenshotSecond + " 秒");
        }
        int pointsLength = parseIntSafely(bangumiLiteResponse.getPointsLength());
        if (pointsLength > 0) {
            lines.add("Anitabi 收录地标数：" + pointsLength);
        }
        if (hasMultiplePoints) {
            lines.add("如需更完整巡礼路线，可继续扩展列表展示逻辑。");
        }
        return joinLines(lines);
    }

    @Nullable
    private AnitabiApiClient.PointDetail chooseBestPointDetail(
            List<AnitabiApiClient.PointDetail> pointDetails, String expectedLocation
    ) {
        PointLocationMatcher matcher = new PointLocationMatcher();
        AnitabiApiClient.PointDetail bestPoint = null;
        int bestScore = -1;
        for (AnitabiApiClient.PointDetail point : pointDetails) {
            if (Thread.currentThread().isInterrupted()) {
                return null;
            }
            if (point == null) {
                continue;
            }
            int score = matcher.score(expectedLocation, point.getName(), point.getOrigin());
            if (score > bestScore) {
                bestScore = score;
                bestPoint = point;
            }
        }
        return bestPoint;
    }

    private AnitabiApiClient.LitePoint chooseBestLitePoint(
            List<AnitabiApiClient.LitePoint> litePoints,
            String expectedLocation
    ) {
        if (litePoints == null || litePoints.isEmpty()) {
            throw new IllegalArgumentException("litePoints 不能为空");
        }
        if (isBlank(expectedLocation)) {
            return litePoints.get(0);
        }
        AnitabiApiClient.LitePoint bestPoint = litePoints.get(0);
        PointLocationMatcher matcher = new PointLocationMatcher();
        int bestScore = matcher.score(expectedLocation, bestPoint.getCn(), bestPoint.getName());
        for (AnitabiApiClient.LitePoint litePoint : litePoints) {
            if (litePoint == null) {
                continue;
            }
            int score = matcher.score(expectedLocation, litePoint.getCn(), litePoint.getName());
            if (score > bestScore) {
                bestScore = score;
                bestPoint = litePoint;
            }
        }
        return bestPoint;
    }

    private static final class PointLocationMatcher {
        private static final Pattern LOCATION_PUNCTUATION = Pattern.compile("[\\s\\p{Punct}【】「」『』（）()·・、，。:：-]");
        private static final String[][] NORMALIZED_ALIASES = normalizedAliases();
        private final Map<String, String> normalizedValues = new LinkedHashMap<>();
        private final Map<String, List<String>> expectedTerms = new LinkedHashMap<>();

        private static String[][] normalizedAliases() {
            String[][] source = {
                    {"東京国際展示場", "国際展示場", "tokyobigsight", "bigsight", "東京ビッグサイト", "ビッグサイト", "会議棟", "西展示棟", "東展示棟", "有明"},
                    {"divercity", "台場購物廣場", "台場购物广场", "独角兽高达", "ユニコーンガンダム", "gundam", "ダイバーシティ", "フェスティバル広場", "お台場", "台場"},
                    {"彩虹大橋", "rainbowbridge", "レインボーブリッジ", "レインボープロムナード", "お台場海浜公園", "自由の女神像"},
                    {"台場", "odaiba", "お台場", "デックス", "アクアシティ", "潮風公園", "ヴィーナスフォート", "有明"},
                    {"秋葉原", "akihabara", "神田明神", "ラジオ会館", "udx"},
                    {"渋谷", "shibuya", "スクランブル", "ハチ公", "センター街"},
                    {"新宿", "shinjuku", "歌舞伎町", "都庁", "須賀神社"},
                    {"鎌倉", "kamakura", "江ノ島", "江の島", "enoshima", "鎌倉高校前", "七里ヶ浜"},
                    {"晴空塔", "skytree", "スカイツリー", "押上", "ソラマチ"},
                    {"東京塔", "tokyotower", "東京タワー", "芝公園"},
                    {"浅草", "asakusa", "雷門", "仲見世"},
                    {"下北沢", "shimokitazawa", "shelter", "スターリー"},
                    {"宇治", "uji", "宇治橋", "大吉山", "平等院"},
                    {"沼津", "numazu", "内浦", "三津", "淡島"},
                    {"大洗", "oarai", "磯前神社", "まいわい市場"}
            };
            for (String[] group : source) {
                for (int i = 0; i < group.length; i++) {
                    group[i] = normalizeText(group[i]);
                }
            }
            return source;
        }

        int score(String expectedLocation, String... candidates) {
            List<String> expandedExpected = expectedTerms.computeIfAbsent(expectedLocation, this::expandSameLocationTerms);
            if (expandedExpected.isEmpty()) {
                return 0;
            }
            int bestScore = 0;
            for (String candidate : candidates) {
                String normalizedCandidate = normalize(candidate);
                if (normalizedCandidate.isEmpty()) {
                    continue;
                }
                for (String expectedTerm : expandedExpected) {
                    int score = 0;
                    if (expectedTerm.equals(normalizedCandidate)) {
                        score += 100;
                    }
                    if (expectedTerm.length() >= 2 && normalizedCandidate.length() >= 2
                            && (expectedTerm.contains(normalizedCandidate) || normalizedCandidate.contains(expectedTerm))) {
                        score += 55;
                    }
                    score += countSharedCharacters(expectedTerm, normalizedCandidate) * 2;
                    if (score > bestScore) {
                        bestScore = score;
                    }
                }
            }
            return bestScore;
        }

        private List<String> expandSameLocationTerms(String value) {
            String normalizedLocation = normalize(value);
            if (normalizedLocation.isEmpty()) {
                return Collections.emptyList();
            }
            List<String> terms = new ArrayList<>();
            terms.add(normalizedLocation);
            for (String[] group : NORMALIZED_ALIASES) {
                boolean matched = false;
                for (String normalizedAlias : group) {
                    if (normalizedAlias.length() >= 2 && normalizedLocation.contains(normalizedAlias)) {
                        matched = true;
                        break;
                    }
                }
                if (matched) {
                    for (String normalizedAlias : group) {
                        if (!normalizedAlias.isEmpty() && !terms.contains(normalizedAlias)) {
                            terms.add(normalizedAlias);
                        }
                    }
                }
            }
            return terms;
        }

        private String normalize(String value) {
            return normalizedValues.computeIfAbsent(value, PointLocationMatcher::normalizeText);
        }

        private static String normalizeText(String value) {
            if (value == null || value.trim().isEmpty()) {
                return "";
            }
            String converted = value
                    .replace('东', '東')
                    .replace('广', '広')
                    .replace('场', '場')
                    .replace('馆', '館')
                    .replace('站', '駅')
                    .replace('桥', '橋')
                    .replace('滨', '浜')
                    .replace('园', '園')
                    .replace('栋', '棟')
                    .replace('议', '議')
                    .replace('涩', '渋')
                    .replace('泽', '沢')
                    .replace('镰', '鎌')
                    .replace('仓', '倉')
                    .replace('岛', '島')
                    .replace('叶', '葉')
                    .replace('铁', '鉄')
                    .replace('线', '線')
                    .replace('门', '門')
                    .replace('际', '際')
                    .replace('阶', '階')
                    .replace('国', '国')
                    .replace('國', '国')
                    .replace('學', '学')
                    .replace('會', '会');
            return LOCATION_PUNCTUATION.matcher(converted).replaceAll("").toLowerCase(Locale.ROOT);
        }

        private int countSharedCharacters(String left, String right) {
            int shared = 0;
            for (int i = 0; i < left.length(); i++) {
                char current = left.charAt(i);
                if (right.indexOf(current) >= 0) {
                    shared++;
                }
            }
            return shared;
        }
    }

    private String joinLines(List<String> lines) {
        StringBuilder builder = new StringBuilder();
        for (String line : lines) {
            if (isBlank(line)) {
                if (builder.length() > 0 && builder.charAt(builder.length() - 1) != '\n') {
                    builder.append("\n");
                }
                continue;
            }
            if (builder.length() > 0) {
                builder.append("\n");
            }
            builder.append(line);
        }
        return builder.toString().trim();
    }

    private String joinLines(String... lines) {
        List<String> lineList = new ArrayList<>();
        if (lines != null) {
            for (String line : lines) {
                lineList.add(line);
            }
        }
        return joinLines(lineList);
    }

    private String joinWithSeparator(List<String> values, String separator) {
        if (values == null || values.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (isBlank(value)) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(separator);
            }
            builder.append(value.trim());
        }
        return builder.toString();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void runSafelyOnUiThread(Runnable action) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        runOnUiThread(action);
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @SuppressWarnings("unchecked")
    private <T extends View> T findOptionalViewByName(String idName) {
        int viewId = getResources().getIdentifier(idName, "id", getPackageName());
        if (viewId == 0) {
            return null;
        }
        return (T) findViewById(viewId);
    }
}
