package com.example.livecamera;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.MeteringRectangle;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.Log;
import android.util.Range;
import android.util.Rational;
import android.util.Size;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;
import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Translucent anime-reference overlay camera powered by lightweight Android Camera2 + TextureView.
 * Supports Stage 3 framing tools (adjustable reference opacity, horizon level, composition grid,
 * mirror flip, hide/show toggle, volume-key shutter) and Stage 5B 3.0 upgrades (offline golden-hour
 * & bearing HUD, smooth pinch/tap zoom, tap-to-focus reticle + EV compensation, and self-timer).
 */
public class GhostOverlayCameraActivity extends AppCompatActivity {

    private static final String TAG = "GhostOverlayCamera";

    public static final String EXTRA_REFERENCE_URL = "extra_reference_url";
    public static final String EXTRA_REFERENCE_PATH = "extra_reference_path";
    public static final String EXTRA_SPOT_TITLE = "extra_spot_title";
    public static final String EXTRA_SPOT_SUBTITLE = "extra_spot_subtitle";
    public static final String EXTRA_CAPTURED_URI = "extra_captured_uri";
    public static final String EXTRA_OPEN_IN_HOME_ON_CAPTURE = "extra_open_in_home_on_capture";
    public static final String EXTRA_TARGET_LATITUDE = "extra_target_latitude";
    public static final String EXTRA_TARGET_LONGITUDE = "extra_target_longitude";

    public static final int MIN_OPACITY_PERCENT = 15;
    public static final int MAX_OPACITY_PERCENT = 85;
    public static final int DEFAULT_OPACITY_PERCENT = 45;

    private static final float MAX_ZOOM_CAP = 6.0f;
    private static final long LOCATION_REFRESH_INTERVAL_MS = 12_000L;
    private static final long TARGET_ALIGNED_HAPTIC_COOLDOWN_MS = 2_500L;
    private static final long EXPOSURE_AUTO_HIDE_MS = 3_500L;
    private static final long FOCUS_RETICLE_HIDE_MS = 1_400L;
    private static final long AF_CONTINUOUS_RESTORE_MS = 4_500L;

    private static final String PRIVATE_CAPTURE_DIR_NAME = "livecamera_captures";
    private static final String CACHE_CAPTURE_DIR_NAME = "images";

    private TextureView textureView;
    private ImageView ivReferenceOverlay;
    private View gridOverlayView;
    private GhostHorizonLevelView horizonLevelView;
    private View focusReticleView;
    private TextView tvCountdown;
    private PilgrimBearingDialView bearingDialView;
    private TextView tvCompassBadge;
    private TextView tvSolarBadge;
    private View shutterFlashView;
    private View topBar;
    private View bottomDock;
    private View layoutOpacityRow;
    private View layoutExposureRow;
    private SeekBar seekExposure;
    private TextView tvExposureValue;
    private View btnShutter;
    private View shutterRingView;
    private View shutterCoreView;
    private MaterialButton btnZoom;
    private MaterialButton btnTimer;
    private MaterialButton btnClose;
    private MaterialButton btnLevel;
    private MaterialButton btnGrid;
    private MaterialButton btnFlip;
    private MaterialButton btnToggleRef;
    private SeekBar seekOpacity;
    private TextView tvOpacityPercent;
    private TextView tvTitle;
    private TextView tvSubtitle;
    private TextView tvHint;

    private View layoutFallback;
    private TextView tvFallbackTitle;
    private TextView tvFallbackMessage;
    private MaterialButton btnFallbackAction;
    private MaterialButton btnFallbackClose;

    private AppThemeStyler.Palette activePalette;
    private boolean horizonVisible = true;
    private boolean gridVisible = false;
    private boolean referenceFlipped = false;
    private boolean referenceHidden = false;
    private boolean hasReferenceImage = false;
    private boolean openInHomeOnCapture = false;
    private int opacityPercent = DEFAULT_OPACITY_PERCENT;
    private String defaultHintText = "拍摄后自动返回圣地同框对照台";

    private boolean hasTargetCoordinates = false;
    private double targetLatitude = Double.NaN;
    private double targetLongitude = Double.NaN;
    private boolean hasLiveTargetBearing = false;
    private double targetBearingDegrees = 0.0;
    private double targetDistanceMeters = 0.0;
    @Nullable
    private PilgrimSolarHelper.SolarSchedule solarSchedule;
    private boolean lastHasCompass = false;
    private float lastAzimuthDegrees = 0f;
    private boolean wasTargetAligned = false;
    private long lastTargetAlignedHapticMs = 0L;
    private boolean isResumedState = false;

    @Nullable
    private NativeLocationHelper locationHelper;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable locationRefreshRunnable = this::requestForegroundLocationOnce;
    private final Runnable hideExposureRowRunnable = this::hideExposureRowAnimated;
    private final Runnable hideFocusReticleRunnable = this::hideFocusReticleAnimated;
    private final Runnable restoreContinuousAfRunnable = this::restoreContinuousAfMode;

    private final GhostCameraSensorHelper.SensorListener sensorListener =
            new GhostCameraSensorHelper.SensorListener();

    @Nullable
    private ScaleGestureDetector scaleGestureDetector;
    @Nullable
    private GestureDetector tapGestureDetector;
    private boolean isScalingGesture = false;

    private volatile float minZoomRatio = 1.0f;
    private volatile float maxZoomRatio = 1.0f;
    private volatile float currentZoomRatio = 1.0f;
    private volatile boolean supportsZoomRatioApi = false;
    @Nullable
    private volatile Rect sensorActiveArraySize;
    private volatile int maxAfRegions = 0;
    private volatile int maxAeRegions = 0;
    private volatile boolean supportsExposureCompensation = false;
    private volatile int aeCompMin = 0;
    private volatile int aeCompMax = 0;
    private volatile float aeCompStep = 1f / 3f;
    private volatile int currentAeCompIndex = 0;
    @Nullable
    private volatile MeteringRectangle activeAeRegion;

    private int timerSeconds = 0;
    private int countdownRemainingSeconds = 0;
    private boolean isCountdownActive = false;
    @Nullable
    private Runnable countdownTickRunnable;

    @Nullable
    private String cameraId;
    private int sensorOrientation = 90;
    private int lensFacing = CameraCharacteristics.LENS_FACING_BACK;
    @Nullable
    private Size previewSize;
    @Nullable
    private Size captureSize;
    @Nullable
    private CameraDevice cameraDevice;
    @Nullable
    private CameraCaptureSession captureSession;
    @Nullable
    private volatile CaptureRequest.Builder previewRequestBuilder;
    @Nullable
    private ImageReader imageReader;
    @Nullable
    private HandlerThread backgroundThread;
    @Nullable
    private Handler backgroundHandler;
    private final Semaphore cameraOpenCloseLock = new Semaphore(1);
    private volatile boolean isCapturing = false;
    private boolean permissionRequestedOnce = false;

    private ActivityResultLauncher<String> cameraPermissionLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_ghost_overlay_camera);

        activePalette = AppThemeStyler.resolvePalette(this);
        WindowInsetsControllerCompat insetsController =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        insetsController.setAppearanceLightStatusBars(false);
        insetsController.setAppearanceLightNavigationBars(false);

        bindViews();
        applyInsets();
        applyThemeStyling();
        setupControls();
        loadReferenceOverlay();

        cameraPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (Boolean.TRUE.equals(granted)) {
                        hideFallback();
                        startCameraIfReady();
                    } else {
                        showFallback(
                                "需要相机权限",
                                "开启相机权限后即可在实时取景中叠加动漫参考分镜进行精准巡礼实拍。",
                                true
                        );
                    }
                }
        );
    }

    private void bindViews() {
        textureView = findViewById(R.id.tvGhostCameraPreview);
        ivReferenceOverlay = findViewById(R.id.ivGhostReferenceOverlay);
        gridOverlayView = findViewById(R.id.viewGhostGridOverlay);
        horizonLevelView = findViewById(R.id.viewGhostHorizonLevel);
        focusReticleView = findViewById(R.id.viewGhostFocusReticle);
        tvCountdown = findViewById(R.id.tvGhostCountdown);
        bearingDialView = findViewById(R.id.viewGhostBearingDial);
        tvCompassBadge = findViewById(R.id.tvGhostCompassBadge);
        tvSolarBadge = findViewById(R.id.tvGhostSolarBadge);
        shutterFlashView = findViewById(R.id.viewGhostShutterFlash);
        topBar = findViewById(R.id.layoutGhostTopBar);
        bottomDock = findViewById(R.id.layoutGhostBottomDock);
        layoutOpacityRow = findViewById(R.id.layoutGhostOpacityRow);
        layoutExposureRow = findViewById(R.id.layoutGhostExposureRow);
        seekExposure = findViewById(R.id.seekGhostExposure);
        tvExposureValue = findViewById(R.id.tvGhostExposureValue);
        btnShutter = findViewById(R.id.btnGhostShutter);
        shutterRingView = findViewById(R.id.viewGhostShutterRing);
        shutterCoreView = findViewById(R.id.viewGhostShutterCore);
        btnZoom = findViewById(R.id.btnGhostZoom);
        btnTimer = findViewById(R.id.btnGhostTimer);
        btnClose = findViewById(R.id.btnGhostClose);
        btnLevel = findViewById(R.id.btnGhostLevel);
        btnGrid = findViewById(R.id.btnGhostGrid);
        btnFlip = findViewById(R.id.btnGhostFlip);
        btnToggleRef = findViewById(R.id.btnGhostToggleRef);
        seekOpacity = findViewById(R.id.seekGhostOpacity);
        tvOpacityPercent = findViewById(R.id.tvGhostOpacityPercent);
        tvTitle = findViewById(R.id.tvGhostTitle);
        tvSubtitle = findViewById(R.id.tvGhostSubtitle);
        tvHint = findViewById(R.id.tvGhostHint);

        layoutFallback = findViewById(R.id.layoutGhostFallback);
        tvFallbackTitle = findViewById(R.id.tvGhostFallbackTitle);
        tvFallbackMessage = findViewById(R.id.tvGhostFallbackMessage);
        btnFallbackAction = findViewById(R.id.btnGhostFallbackAction);
        btnFallbackClose = findViewById(R.id.btnGhostFallbackClose);

        openInHomeOnCapture = getIntent().getBooleanExtra(EXTRA_OPEN_IN_HOME_ON_CAPTURE, false);
        String localPath = getIntent().getStringExtra(EXTRA_REFERENCE_PATH);
        String url = getIntent().getStringExtra(EXTRA_REFERENCE_URL);
        boolean hasLocalPath = localPath != null && !localPath.trim().isEmpty();
        boolean hasUrl = url != null && !url.trim().isEmpty();
        hasReferenceImage = hasLocalPath || hasUrl;

        double rawTargetLat = readDoubleExtra(getIntent(), EXTRA_TARGET_LATITUDE);
        double rawTargetLng = readDoubleExtra(getIntent(), EXTRA_TARGET_LONGITUDE);
        if (TravelDepartureHelper.isValidCoordinatePair(rawTargetLat, rawTargetLng)) {
            hasTargetCoordinates = true;
            targetLatitude = rawTargetLat;
            targetLongitude = rawTargetLng;
            solarSchedule = PilgrimSolarHelper.compute(
                    targetLatitude,
                    targetLongitude,
                    System.currentTimeMillis()
            );
        }

        String spotTitle = getIntent().getStringExtra(EXTRA_SPOT_TITLE);
        String spotSubtitle = getIntent().getStringExtra(EXTRA_SPOT_SUBTITLE);
        if (spotTitle != null && !spotTitle.trim().isEmpty()) {
            tvTitle.setText(spotTitle.trim());
        } else if (!hasReferenceImage) {
            tvTitle.setText("实景水平仪拍摄");
        }
        if (spotSubtitle != null && !spotSubtitle.trim().isEmpty()) {
            tvSubtitle.setText(spotSubtitle.trim());
        } else if (!hasReferenceImage) {
            tvSubtitle.setText("对齐电子水平仪后按快门或音量键拍摄");
        }

        if (!hasReferenceImage) {
            ivReferenceOverlay.setVisibility(View.GONE);
            if (layoutOpacityRow != null) {
                layoutOpacityRow.setVisibility(View.GONE);
            }
            btnFlip.setVisibility(View.GONE);
            btnToggleRef.setVisibility(View.GONE);
            defaultHintText = openInHomeOnCapture
                    ? "实景水平仪拍摄模式 · 拍后保存相册并直达首页识图"
                    : "实景水平仪拍摄模式";
            tvHint.setText(defaultHintText);
        } else if (openInHomeOnCapture) {
            defaultHintText = "拍摄后保存至相册并直达首页识图";
            tvHint.setText(defaultHintText);
        } else {
            defaultHintText = "拍摄后自动返回圣地同框对照台";
            tvHint.setText(defaultHintText);
        }

        renderSolarBadge();
    }

    private void applyInsets() {
        final int topBase = topBar.getPaddingTop();
        final int bottomBase = bottomDock.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.layoutGhostCameraRoot), (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            topBar.setPadding(
                    topBar.getPaddingLeft(),
                    topBase + bars.top,
                    topBar.getPaddingRight(),
                    topBar.getPaddingBottom()
            );
            bottomDock.setPadding(
                    bottomDock.getPaddingLeft(),
                    bottomDock.getPaddingTop(),
                    bottomDock.getPaddingRight(),
                    bottomBase + bars.bottom
            );
            return windowInsets;
        });
    }

    private void applyThemeStyling() {
        seekOpacity.setProgressTintList(ColorStateList.valueOf(activePalette.primary));

        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.parseColor("#26FFFFFF"));
        ring.setStroke(dp(3), Color.WHITE);
        shutterRingView.setBackground(ring);

        GradientDrawable core = new GradientDrawable();
        core.setShape(GradientDrawable.OVAL);
        core.setColor(Color.WHITE);
        core.setStroke(dp(2), activePalette.primary);
        shutterCoreView.setBackground(core);

        if (focusReticleView != null) {
            GradientDrawable reticleBg = new GradientDrawable();
            reticleBg.setShape(GradientDrawable.RECTANGLE);
            reticleBg.setCornerRadius(dp(12));
            reticleBg.setColor(Color.parseColor("#1AFCD34D"));
            reticleBg.setStroke(dp(2), Color.parseColor("#FCD34D"));
            focusReticleView.setBackground(reticleBg);
        }

        if (bearingDialView != null) {
            bearingDialView.setThemeColors(
                    activePalette.primary,
                    Color.parseColor("#10B981"),
                    Color.parseColor("#B3131830"),
                    Color.parseColor("#6693A5FF")
            );
        }

        applySolarBadgeBackground(solarSchedule != null && solarSchedule.isGoldenOrBlueHour);

        AppThemeStyler.stylePrimaryFilledButton(btnFallbackAction, activePalette);
        updateToggleStyles();
        updateZoomUi();
        updateTimerButtonUi();
    }

    private void applySolarBadgeBackground(boolean highlightGolden) {
        if (tvSolarBadge == null) {
            return;
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(999));
        bg.setColor(Color.parseColor(highlightGolden ? "#CC2A1B08" : "#B31B1610"));
        bg.setStroke(
                Math.max(1, dp(1)),
                Color.parseColor(highlightGolden ? "#CCF59E0B" : "#73F59E0B")
        );
        tvSolarBadge.setBackground(bg);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupControls() {
        btnClose.setOnClickListener(v -> finish());
        btnFallbackClose.setOnClickListener(v -> finish());
        btnFallbackAction.setOnClickListener(v -> requestCameraPermission());

        UiMotionHelper.attachSpringPress(btnClose);
        UiMotionHelper.attachSpringPress(btnLevel);
        UiMotionHelper.attachSpringPress(btnGrid);
        UiMotionHelper.attachSpringPress(btnFlip);
        UiMotionHelper.attachSpringPress(btnToggleRef);
        UiMotionHelper.attachSpringPress(btnShutter);
        UiMotionHelper.attachSpringPress(btnZoom);
        UiMotionHelper.attachSpringPress(btnTimer);
        UiMotionHelper.attachSpringPress(btnFallbackClose);
        UiMotionHelper.attachSpringPress(btnFallbackAction);

        btnLevel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            horizonVisible = !horizonVisible;
            if (horizonLevelView != null) {
                horizonLevelView.setVisibility(horizonVisible ? View.VISIBLE : View.GONE);
            }
            updateToggleStyles();
        });

        btnGrid.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            gridVisible = !gridVisible;
            gridOverlayView.setVisibility(gridVisible ? View.VISIBLE : View.GONE);
            updateToggleStyles();
        });

        btnFlip.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            referenceFlipped = !referenceFlipped;
            ivReferenceOverlay.setScaleX(referenceFlipped ? -1f : 1f);
            updateToggleStyles();
        });

        btnToggleRef.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            referenceHidden = !referenceHidden;
            ivReferenceOverlay.setVisibility(referenceHidden ? View.INVISIBLE : View.VISIBLE);
            btnToggleRef.setText(referenceHidden ? "显示参考" : "隐藏参考");
            updateToggleStyles();
        });

        seekOpacity.setMax(MAX_OPACITY_PERCENT - MIN_OPACITY_PERCENT);
        seekOpacity.setProgress(DEFAULT_OPACITY_PERCENT - MIN_OPACITY_PERCENT);
        applyOverlayOpacity(DEFAULT_OPACITY_PERCENT);
        seekOpacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int percent = MIN_OPACITY_PERCENT + progress;
                applyOverlayOpacity(percent);
                if (fromUser && referenceHidden) {
                    referenceHidden = false;
                    ivReferenceOverlay.setVisibility(View.VISIBLE);
                    btnToggleRef.setText("隐藏参考");
                    updateToggleStyles();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });

        if (seekExposure != null) {
            seekExposure.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (!supportsExposureCompensation) {
                        return;
                    }
                    int nextIndex = Math.max(aeCompMin, Math.min(aeCompMax, aeCompMin + progress));
                    currentAeCompIndex = nextIndex;
                    updateExposureLabel();
                    if (fromUser) {
                        updatePreviewRepeatingRequest();
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar bar) {
                    mainHandler.removeCallbacks(hideExposureRowRunnable);
                }

                @Override
                public void onStopTrackingTouch(SeekBar bar) {
                    scheduleExposureRowAutoHide();
                }
            });
        }

        if (btnZoom != null) {
            btnZoom.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                float nextZoom = nextCycleZoomRatio(currentZoomRatio, minZoomRatio, maxZoomRatio);
                currentZoomRatio = clampZoomRatio(nextZoom, minZoomRatio, maxZoomRatio);
                updateZoomUi();
                updatePreviewRepeatingRequest();
            });
        }

        if (btnTimer != null) {
            btnTimer.setOnClickListener(v -> {
                if (isCountdownActive) {
                    cancelCountdown(true);
                }
                UiMotionHelper.tick(v);
                timerSeconds = nextTimerSeconds(timerSeconds);
                updateTimerButtonUi();
            });
        }

        btnShutter.setOnClickListener(v -> handleShutterTriggered());

        setupPreviewTouchGestures();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupPreviewTouchGestures() {
        scaleGestureDetector = new ScaleGestureDetector(
                this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScaleBegin(@NonNull ScaleGestureDetector detector) {
                        isScalingGesture = true;
                        return true;
                    }

                    @Override
                    public boolean onScale(@NonNull ScaleGestureDetector detector) {
                        float factor = detector.getScaleFactor();
                        if (Float.isFinite(factor)
                                && factor > 0f
                                && maxZoomRatio > minZoomRatio + 0.01f) {
                            float nextZoom = clampZoomRatio(
                                    currentZoomRatio * factor,
                                    minZoomRatio,
                                    maxZoomRatio
                            );
                            if (Math.abs(nextZoom - currentZoomRatio) >= 0.01f) {
                                currentZoomRatio = nextZoom;
                                updateZoomUi();
                                updatePreviewRepeatingRequest();
                            }
                        }
                        return true;
                    }
                }
        );

        tapGestureDetector = new GestureDetector(
                this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(@NonNull MotionEvent e) {
                        return true;
                    }

                    @Override
                    public boolean onSingleTapUp(@NonNull MotionEvent e) {
                        if (isScalingGesture) {
                            return false;
                        }
                        handleTapToFocus(e.getX(), e.getY());
                        return true;
                    }
                }
        );

        textureView.setOnTouchListener((v, event) -> {
            if (layoutFallback != null && layoutFallback.getVisibility() == View.VISIBLE) {
                return false;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                isScalingGesture = false;
            }
            if (scaleGestureDetector != null) {
                scaleGestureDetector.onTouchEvent(event);
            }
            boolean scalingInProgress = scaleGestureDetector != null && scaleGestureDetector.isInProgress();
            if (!scalingInProgress && !isScalingGesture && event.getPointerCount() == 1 && tapGestureDetector != null) {
                tapGestureDetector.onTouchEvent(event);
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                isScalingGesture = false;
            }
            return true;
        });
    }

    private void updateZoomUi() {
        if (btnZoom == null) {
            return;
        }
        float clamped = clampZoomRatio(currentZoomRatio, minZoomRatio, maxZoomRatio);
        btnZoom.setText(formatZoomLabel(clamped));
        styleTogglePill(btnZoom, Math.abs(clamped - 1.0f) > 0.05f);
    }

    private void updateTimerButtonUi() {
        if (btnTimer == null) {
            return;
        }
        if (timerSeconds > 0) {
            btnTimer.setText(timerSeconds + "s");
            styleTogglePill(btnTimer, true);
        } else {
            btnTimer.setText("定时关");
            styleTogglePill(btnTimer, false);
        }
    }

    private void updateExposureLabel() {
        if (tvExposureValue == null) {
            return;
        }
        float ev = currentAeCompIndex * aeCompStep;
        if (Math.abs(ev) < 0.05f) {
            tvExposureValue.setText("0.0 EV");
        } else {
            tvExposureValue.setText(String.format(Locale.US, "%+.1f EV", ev));
        }
    }

    private void configureExposureSeekBarOnUi() {
        if (seekExposure == null) {
            return;
        }
        if (!supportsExposureCompensation || aeCompMax <= aeCompMin) {
            if (layoutExposureRow != null) {
                layoutExposureRow.setVisibility(View.GONE);
            }
            return;
        }
        int span = aeCompMax - aeCompMin;
        int clampedIndex = Math.max(aeCompMin, Math.min(aeCompMax, currentAeCompIndex));
        currentAeCompIndex = clampedIndex;
        seekExposure.setMax(span);
        seekExposure.setProgress(clampedIndex - aeCompMin);
        updateExposureLabel();
    }

    private void showExposureRowIfSupported() {
        if (!supportsExposureCompensation || layoutExposureRow == null) {
            return;
        }
        mainHandler.removeCallbacks(hideExposureRowRunnable);
        layoutExposureRow.animate().cancel();
        if (layoutExposureRow.getVisibility() != View.VISIBLE) {
            layoutExposureRow.setAlpha(0f);
            layoutExposureRow.setVisibility(View.VISIBLE);
            layoutExposureRow.animate().alpha(1f).setDuration(180L).start();
        } else {
            layoutExposureRow.setAlpha(1f);
        }
        scheduleExposureRowAutoHide();
    }

    private void scheduleExposureRowAutoHide() {
        mainHandler.removeCallbacks(hideExposureRowRunnable);
        mainHandler.postDelayed(hideExposureRowRunnable, EXPOSURE_AUTO_HIDE_MS);
    }

    private void hideExposureRowAnimated() {
        if (layoutExposureRow == null || layoutExposureRow.getVisibility() != View.VISIBLE) {
            return;
        }
        layoutExposureRow.animate().cancel();
        layoutExposureRow.animate()
                .alpha(0f)
                .setDuration(200L)
                .withEndAction(() -> {
                    if (layoutExposureRow != null) {
                        layoutExposureRow.setVisibility(View.GONE);
                        layoutExposureRow.setAlpha(1f);
                    }
                })
                .start();
    }

    private void hideFocusReticleAnimated() {
        if (focusReticleView == null || focusReticleView.getVisibility() != View.VISIBLE) {
            return;
        }
        focusReticleView.animate().cancel();
        focusReticleView.animate()
                .alpha(0f)
                .setDuration(220L)
                .withEndAction(() -> {
                    if (focusReticleView != null) {
                        focusReticleView.setVisibility(View.GONE);
                        focusReticleView.setAlpha(1f);
                    }
                })
                .start();
    }

    private void handleTapToFocus(float touchX, float touchY) {
        if (cameraDevice == null || captureSession == null || textureView == null) {
            return;
        }
        int viewW = textureView.getWidth();
        int viewH = textureView.getHeight();
        if (viewW <= 0 || viewH <= 0) {
            return;
        }
        showFocusReticleAt(touchX, touchY, viewW, viewH);
        showExposureRowIfSupported();
        triggerCameraTapFocus(touchX, touchY, viewW, viewH);
    }

    private void showFocusReticleAt(float touchX, float touchY, int viewW, int viewH) {
        if (focusReticleView == null) {
            return;
        }
        mainHandler.removeCallbacks(hideFocusReticleRunnable);
        int size = focusReticleView.getWidth() > 0 ? focusReticleView.getWidth() : dp(56);
        float maxTx = Math.max(0f, viewW - size);
        float maxTy = Math.max(0f, viewH - size);
        float tx = Math.max(0f, Math.min(maxTx, touchX - size * 0.5f));
        float ty = Math.max(0f, Math.min(maxTy, touchY - size * 0.5f));

        focusReticleView.animate().cancel();
        focusReticleView.setTranslationX(tx);
        focusReticleView.setTranslationY(ty);
        focusReticleView.setVisibility(View.VISIBLE);
        focusReticleView.setAlpha(0.96f);
        focusReticleView.setScaleX(1.38f);
        focusReticleView.setScaleY(1.38f);
        UiMotionHelper.tick(focusReticleView);
        focusReticleView.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(220L)
                .setInterpolator(new OvershootInterpolator(1.6f))
                .start();
        mainHandler.postDelayed(hideFocusReticleRunnable, FOCUS_RETICLE_HIDE_MS);
    }

    private void triggerCameraTapFocus(float touchX, float touchY, int viewW, int viewH) {
        Rect activeArray = sensorActiveArraySize;
        if (activeArray == null || (maxAfRegions <= 0 && maxAeRegions <= 0)) {
            return;
        }
        MeteringRectangle meteringRect = buildMeteringRectangle(
                touchX,
                touchY,
                viewW,
                viewH,
                activeArray
        );
        if (meteringRect == null) {
            return;
        }
        mainHandler.removeCallbacks(restoreContinuousAfRunnable);
        Handler bg = backgroundHandler;
        if (bg == null) {
            return;
        }
        bg.post(() -> {
            CameraCaptureSession session = captureSession;
            CaptureRequest.Builder builder = previewRequestBuilder;
            if (session == null || builder == null || cameraDevice == null) {
                return;
            }
            try {
                applyZoomAndExposureToBuilder(builder);
                if (maxAfRegions > 0) {
                    builder.set(
                            CaptureRequest.CONTROL_AF_REGIONS,
                            new MeteringRectangle[] { meteringRect }
                    );
                    builder.set(
                            CaptureRequest.CONTROL_AF_MODE,
                            CaptureRequest.CONTROL_AF_MODE_AUTO
                    );
                    builder.set(
                            CaptureRequest.CONTROL_AF_TRIGGER,
                            CameraMetadata.CONTROL_AF_TRIGGER_START
                    );
                }
                if (maxAeRegions > 0) {
                    activeAeRegion = meteringRect;
                    builder.set(
                            CaptureRequest.CONTROL_AE_REGIONS,
                            new MeteringRectangle[] { meteringRect }
                    );
                }
                session.capture(builder.build(), null, backgroundHandler);
                builder.set(
                        CaptureRequest.CONTROL_AF_TRIGGER,
                        CameraMetadata.CONTROL_AF_TRIGGER_IDLE
                );
                session.setRepeatingRequest(builder.build(), null, backgroundHandler);
                mainHandler.postDelayed(restoreContinuousAfRunnable, AF_CONTINUOUS_RESTORE_MS);
            } catch (CameraAccessException | IllegalStateException | IllegalArgumentException | SecurityException e) {
                Log.w(TAG, "Tap-to-focus metering skipped", e);
            }
        });
    }

    private void restoreContinuousAfMode() {
        Handler bg = backgroundHandler;
        if (bg == null) {
            return;
        }
        bg.post(() -> {
            CameraCaptureSession session = captureSession;
            CaptureRequest.Builder builder = previewRequestBuilder;
            if (session == null || builder == null || cameraDevice == null) {
                return;
            }
            try {
                builder.set(
                        CaptureRequest.CONTROL_AF_MODE,
                        CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                );
                builder.set(
                        CaptureRequest.CONTROL_AF_TRIGGER,
                        CameraMetadata.CONTROL_AF_TRIGGER_IDLE
                );
                applyZoomAndExposureToBuilder(builder);
                session.setRepeatingRequest(builder.build(), null, backgroundHandler);
            } catch (CameraAccessException | IllegalStateException | SecurityException e) {
                Log.w(TAG, "Unable to restore continuous AF mode", e);
            }
        });
    }

    @Nullable
    private MeteringRectangle buildMeteringRectangle(
            float touchX,
            float touchY,
            int viewW,
            int viewH,
            @NonNull Rect activeArray
    ) {
        if (viewW <= 0 || viewH <= 0 || activeArray.width() <= 0 || activeArray.height() <= 0) {
            return null;
        }
        float nx = Math.max(0f, Math.min(1f, touchX / viewW));
        float ny = Math.max(0f, Math.min(1f, touchY / viewH));
        if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            nx = 1f - nx;
        }

        int relativeDegrees = computeJpegOrientation();
        float sensorNormX;
        float sensorNormY;
        switch (relativeDegrees) {
            case 90:
                sensorNormX = ny;
                sensorNormY = 1f - nx;
                break;
            case 180:
                sensorNormX = 1f - nx;
                sensorNormY = 1f - ny;
                break;
            case 270:
                sensorNormX = 1f - ny;
                sensorNormY = nx;
                break;
            case 0:
            default:
                sensorNormX = nx;
                sensorNormY = ny;
                break;
        }

        Rect meteringBounds = (!supportsZoomRatioApi && currentZoomRatio > 1.001f)
                ? computeCropRegionForZoom(activeArray, currentZoomRatio)
                : activeArray;

        int centerX = meteringBounds.left + Math.round(sensorNormX * meteringBounds.width());
        int centerY = meteringBounds.top + Math.round(sensorNormY * meteringBounds.height());
        int halfSide = Math.max(40, Math.min(meteringBounds.width(), meteringBounds.height()) / 10);

        int left = Math.max(activeArray.left, centerX - halfSide);
        int top = Math.max(activeArray.top, centerY - halfSide);
        int right = Math.min(activeArray.right, centerX + halfSide);
        int bottom = Math.min(activeArray.bottom, centerY + halfSide);
        if (right <= left) {
            right = Math.min(activeArray.right, left + 2);
        }
        if (bottom <= top) {
            bottom = Math.min(activeArray.bottom, top + 2);
        }
        if (right <= left || bottom <= top) {
            return null;
        }
        return new MeteringRectangle(
                new Rect(left, top, right, bottom),
                MeteringRectangle.METERING_WEIGHT_MAX - 1
        );
    }

    private void handleShutterTriggered() {
        if (isCapturing) {
            return;
        }
        if (cameraDevice == null || captureSession == null || imageReader == null) {
            if (cameraDevice == null) {
                Toast.makeText(this, "相机尚未就绪，请稍候", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (isCountdownActive) {
            UiMotionHelper.tick(btnShutter);
            cancelCountdown(true);
            return;
        }
        if (timerSeconds > 0) {
            startCountdown(timerSeconds);
            return;
        }
        UiMotionHelper.confirm(btnShutter);
        captureStillPicture();
    }

    private void startCountdown(int seconds) {
        cancelCountdown(false);
        isCountdownActive = true;
        countdownRemainingSeconds = seconds;
        if (tvHint != null) {
            tvHint.setText("倒计时中 · 再次点击快门可取消");
        }
        displayCountdownStep(countdownRemainingSeconds);

        countdownTickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isCountdownActive || isFinishing() || isDestroyed()) {
                    return;
                }
                countdownRemainingSeconds--;
                if (countdownRemainingSeconds > 0) {
                    displayCountdownStep(countdownRemainingSeconds);
                    mainHandler.postDelayed(this, 1000L);
                } else {
                    isCountdownActive = false;
                    countdownTickRunnable = null;
                    if (tvCountdown != null) {
                        tvCountdown.animate().cancel();
                        tvCountdown.setVisibility(View.GONE);
                    }
                    UiMotionHelper.confirm(btnShutter);
                    captureStillPicture();
                }
            }
        };
        mainHandler.postDelayed(countdownTickRunnable, 1000L);
    }

    private void displayCountdownStep(int number) {
        if (tvCountdown == null) {
            return;
        }
        UiMotionHelper.tick(tvCountdown);
        tvCountdown.animate().cancel();
        tvCountdown.setText(String.valueOf(number));
        tvCountdown.setVisibility(View.VISIBLE);
        tvCountdown.setAlpha(0f);
        tvCountdown.setScaleX(1.55f);
        tvCountdown.setScaleY(1.55f);
        tvCountdown.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(new OvershootInterpolator(1.5f))
                .start();
    }

    private void cancelCountdown(boolean restoreHint) {
        isCountdownActive = false;
        countdownRemainingSeconds = 0;
        if (countdownTickRunnable != null) {
            mainHandler.removeCallbacks(countdownTickRunnable);
            countdownTickRunnable = null;
        }
        if (tvCountdown != null) {
            tvCountdown.animate().cancel();
            tvCountdown.setVisibility(View.GONE);
        }
        if (restoreHint && tvHint != null) {
            tvHint.setText(defaultHintText);
        }
    }

    static int nextTimerSeconds(int currentSeconds) {
        if (currentSeconds <= 0) {
            return 3;
        }
        if (currentSeconds <= 3) {
            return 5;
        }
        return 0;
    }

    static float clampZoomRatio(float requested, float minZoom, float maxZoom) {
        float safeMin = (Float.isNaN(minZoom) || Float.isInfinite(minZoom) || minZoom <= 0f)
                ? 1.0f
                : minZoom;
        float safeMax = (Float.isNaN(maxZoom) || Float.isInfinite(maxZoom) || maxZoom < safeMin)
                ? safeMin
                : maxZoom;
        if (Float.isNaN(requested) || Float.isInfinite(requested)) {
            return safeMin;
        }
        return Math.max(safeMin, Math.min(safeMax, requested));
    }

    @NonNull
    static String formatZoomLabel(float zoomRatio) {
        float safe = (Float.isNaN(zoomRatio) || Float.isInfinite(zoomRatio) || zoomRatio <= 0f)
                ? 1.0f
                : zoomRatio;
        return String.format(Locale.US, "%.1fx", safe);
    }

    static float nextCycleZoomRatio(float currentZoom, float minZoom, float maxZoom) {
        float baseZoom = clampZoomRatio(1.0f, minZoom, maxZoom);
        float step2 = clampZoomRatio(2.0f, minZoom, maxZoom);
        float step3 = clampZoomRatio(3.0f, minZoom, maxZoom);
        if (currentZoom < baseZoom - 0.05f) {
            return baseZoom;
        }
        if (currentZoom < step2 - 0.05f && step2 > baseZoom + 0.05f) {
            return step2;
        }
        if (currentZoom < step3 - 0.05f && step3 > step2 + 0.05f) {
            return step3;
        }
        return baseZoom;
    }

    @SuppressWarnings("deprecation")
    private static double readDoubleExtra(@Nullable Intent intent, @NonNull String key) {
        if (intent == null || !intent.hasExtra(key)) {
            return Double.NaN;
        }
        Bundle extras = intent.getExtras();
        if (extras != null) {
            Object raw = extras.get(key);
            if (raw instanceof Number) {
                return ((Number) raw).doubleValue();
            }
            if (raw instanceof String) {
                try {
                    return Double.parseDouble(((String) raw).trim());
                } catch (NumberFormatException ignored) {
                    return Double.NaN;
                }
            }
        }
        return intent.getDoubleExtra(key, Double.NaN);
    }

    private void applyOverlayOpacity(int percent) {
        opacityPercent = Math.max(MIN_OPACITY_PERCENT, Math.min(MAX_OPACITY_PERCENT, percent));
        ivReferenceOverlay.setAlpha(opacityPercent / 100f);
        tvOpacityPercent.setText(opacityPercent + "%");
    }

    private void updateToggleStyles() {
        if (btnLevel != null) {
            styleTogglePill(btnLevel, horizonVisible);
        }
        styleTogglePill(btnGrid, gridVisible);
        styleTogglePill(btnFlip, referenceFlipped);
        styleTogglePill(btnToggleRef, referenceHidden);
    }

    private void styleTogglePill(@NonNull MaterialButton button, boolean active) {
        if (active) {
            button.setBackgroundTintList(ColorStateList.valueOf(activePalette.primaryButtonBg));
            button.setTextColor(activePalette.primaryButtonFg);
            button.setStrokeColor(ColorStateList.valueOf(activePalette.primary));
        } else {
            button.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#24FFFFFF")));
            button.setTextColor(Color.parseColor("#E2ECFF"));
            button.setStrokeColor(ColorStateList.valueOf(Color.parseColor("#3DFFFFFF")));
        }
    }

    private void loadReferenceOverlay() {
        if (!hasReferenceImage) {
            return;
        }
        String localPath = getIntent().getStringExtra(EXTRA_REFERENCE_PATH);
        if (localPath != null && !localPath.trim().isEmpty()) {
            File file = new File(localPath);
            if (file.isFile() && file.canRead()) {
                Bitmap localBitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
                if (localBitmap != null) {
                    ivReferenceOverlay.setImageBitmap(localBitmap);
                    return;
                }
            }
        }
        String url = getIntent().getStringExtra(EXTRA_REFERENCE_URL);
        if (url != null && !url.trim().isEmpty()) {
            Glide.with(this)
                    .asBitmap()
                    .load(url)
                    .dontTransform()
                    .into(new CustomTarget<Bitmap>(1280, 1280) {
                        @Override
                        public void onResourceReady(
                                @NonNull Bitmap resource,
                                @Nullable Transition<? super Bitmap> transition
                        ) {
                            if (!isFinishing() && !isDestroyed()) {
                                ivReferenceOverlay.setImageBitmap(resource);
                            }
                        }

                        @Override
                        public void onLoadCleared(@Nullable Drawable placeholder) {
                        }
                    });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        isResumedState = true;
        if (hasTargetCoordinates) {
            solarSchedule = PilgrimSolarHelper.compute(
                    targetLatitude,
                    targetLongitude,
                    System.currentTimeMillis()
            );
            renderSolarBadge();
        }
        if (hasLocationPermission()) {
            requestForegroundLocationOnce();
        }
        sensorListener.start(this, (rollDegrees, azimuthDegrees, hasCompass) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (horizonLevelView != null) {
                horizonLevelView.updateRollDegrees(rollDegrees);
            }
            lastHasCompass = hasCompass;
            lastAzimuthDegrees = azimuthDegrees;
            updateDirectionalAndSolarHud(azimuthDegrees, hasCompass);
        });
        startBackgroundThread();
        if (hasCameraPermission()) {
            hideFallback();
            startCameraIfReady();
        } else if (!permissionRequestedOnce) {
            permissionRequestedOnce = true;
            requestCameraPermission();
        } else {
            showFallback(
                    "需要相机权限",
                    "开启相机权限后即可在实时取景中叠加动漫参考分镜进行精准巡礼实拍。",
                    true
            );
        }
    }

    @Override
    protected void onPause() {
        isResumedState = false;
        wasTargetAligned = false;
        cancelCountdown(true);
        mainHandler.removeCallbacks(locationRefreshRunnable);
        mainHandler.removeCallbacks(hideExposureRowRunnable);
        mainHandler.removeCallbacks(hideFocusReticleRunnable);
        mainHandler.removeCallbacks(restoreContinuousAfRunnable);
        if (focusReticleView != null) {
            focusReticleView.animate().cancel();
            focusReticleView.setVisibility(View.GONE);
        }
        if (layoutExposureRow != null) {
            layoutExposureRow.animate().cancel();
            layoutExposureRow.setVisibility(View.GONE);
        }
        if (locationHelper != null) {
            locationHelper.stop();
        }
        sensorListener.stop();
        closeCamera();
        stopBackgroundThread();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        if (locationHelper != null) {
            locationHelper.stop();
        }
        super.onDestroy();
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestForegroundLocationOnce() {
        if (!isResumedState || isFinishing() || isDestroyed() || !hasLocationPermission()) {
            return;
        }
        mainHandler.removeCallbacks(locationRefreshRunnable);
        if (locationHelper == null) {
            locationHelper = new NativeLocationHelper(this);
        }
        locationHelper.startSingleLocation(new DeviceLocationProvider.LocationCallback() {
            @Override
            public void onSuccess(double latitude, double longitude, @Nullable String address) {
                if (!isResumedState || isFinishing() || isDestroyed()) {
                    return;
                }
                if (TravelDepartureHelper.isValidCoordinatePair(latitude, longitude)) {
                    if (hasTargetCoordinates) {
                        targetBearingDegrees = PilgrimSolarHelper.computeInitialBearingDegrees(
                                latitude,
                                longitude,
                                targetLatitude,
                                targetLongitude
                        );
                        targetDistanceMeters = TravelDepartureHelper.haversineMeters(
                                latitude,
                                longitude,
                                targetLatitude,
                                targetLongitude
                        );
                        hasLiveTargetBearing = true;
                        solarSchedule = PilgrimSolarHelper.compute(
                                targetLatitude,
                                targetLongitude,
                                System.currentTimeMillis()
                        );
                    } else {
                        solarSchedule = PilgrimSolarHelper.compute(
                                latitude,
                                longitude,
                                System.currentTimeMillis()
                        );
                    }
                    updateDirectionalAndSolarHud(lastAzimuthDegrees, lastHasCompass);
                }
                if (isResumedState && hasTargetCoordinates) {
                    mainHandler.removeCallbacks(locationRefreshRunnable);
                    mainHandler.postDelayed(locationRefreshRunnable, LOCATION_REFRESH_INTERVAL_MS);
                }
            }

            @Override
            public void onFailure(@NonNull String reason) {
                if (!isResumedState || isFinishing() || isDestroyed()) {
                    return;
                }
                if (hasTargetCoordinates) {
                    mainHandler.removeCallbacks(locationRefreshRunnable);
                    mainHandler.postDelayed(locationRefreshRunnable, LOCATION_REFRESH_INTERVAL_MS);
                }
            }
        });
    }

    private void updateDirectionalAndSolarHud(float azimuthDegrees, boolean hasCompass) {
        if (hasTargetCoordinates && hasLiveTargetBearing && hasCompass) {
            float relTurn = PilgrimSolarHelper.computeRelativeTurnDegrees(
                    azimuthDegrees,
                    targetBearingDegrees
            );
            boolean aligned = PilgrimSolarHelper.isAlignedWithTarget(relTurn);
            if (bearingDialView != null) {
                if (bearingDialView.getVisibility() != View.VISIBLE) {
                    bearingDialView.setVisibility(View.VISIBLE);
                }
                bearingDialView.setTargetState(relTurn, aligned);
                if (solarSchedule != null) {
                    float sunRel = PilgrimSolarHelper.computeRelativeTurnDegrees(
                            azimuthDegrees,
                            solarSchedule.currentAzimuthDegrees
                    );
                    bearingDialView.setSunRelativeAngle(
                            sunRel,
                            solarSchedule.currentElevationDegrees > -6.0
                    );
                } else {
                    bearingDialView.setSunRelativeAngle(0f, false);
                }
            }
            if (tvCompassBadge != null) {
                tvCompassBadge.setText(
                        PilgrimSolarHelper.formatTurnGuidance(relTurn, targetDistanceMeters)
                );
                tvCompassBadge.setTextColor(
                        Color.parseColor(aligned ? "#D1FAE5" : "#F1F5F9")
                );
            }
            if (!wasTargetAligned && aligned) {
                long now = SystemClock.uptimeMillis();
                if (now - lastTargetAlignedHapticMs >= TARGET_ALIGNED_HAPTIC_COOLDOWN_MS) {
                    lastTargetAlignedHapticMs = now;
                    UiMotionHelper.confirm(tvCompassBadge);
                }
            }
            wasTargetAligned = aligned;
        } else {
            wasTargetAligned = false;
            if (bearingDialView != null && bearingDialView.getVisibility() != View.GONE) {
                bearingDialView.setVisibility(View.GONE);
            }
            if (tvCompassBadge != null) {
                tvCompassBadge.setTextColor(Color.parseColor("#F1F5F9"));
                if (hasCompass) {
                    tvCompassBadge.setText(
                            GhostCameraSensorHelper.formatCompassDirection(azimuthDegrees) + " · 音量键快门"
                    );
                } else {
                    tvCompassBadge.setText("水平仪 · 音量键快门");
                }
            }
        }
        renderSolarBadge();
    }

    private void renderSolarBadge() {
        if (tvSolarBadge == null) {
            return;
        }
        PilgrimSolarHelper.SolarSchedule schedule = solarSchedule;
        if (schedule == null) {
            tvSolarBadge.setVisibility(View.GONE);
            return;
        }
        String baseText = schedule.compactBadgeText != null ? schedule.compactBadgeText.trim() : "";
        String finalText = baseText;
        if (hasTargetCoordinates && hasLiveTargetBearing) {
            String lightingHint = PilgrimSolarHelper.formatLightingRelativeToTarget(
                    schedule.currentAzimuthDegrees,
                    targetBearingDegrees,
                    schedule.currentElevationDegrees
            );
            String cleanedHint = lightingHint.trim();
            if (!cleanedHint.isEmpty()) {
                finalText = baseText.isEmpty() ? cleanedHint : (baseText + " · " + cleanedHint);
            }
        }
        if (finalText.isEmpty()) {
            tvSolarBadge.setVisibility(View.GONE);
            return;
        }
        applySolarBadgeBackground(schedule.isGoldenOrBlueHour);
        tvSolarBadge.setText(finalText);
        tvSolarBadge.setVisibility(View.VISIBLE);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            boolean cameraReady = cameraDevice != null
                    && captureSession != null
                    && (layoutFallback == null || layoutFallback.getVisibility() != View.VISIBLE);
            if (cameraReady) {
                if (event != null && event.getRepeatCount() == 0 && !isCapturing) {
                    handleShutterTriggered();
                }
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void requestCameraPermission() {
        if (cameraPermissionLauncher != null) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void startCameraIfReady() {
        if (textureView.isAvailable()) {
            openCamera(textureView.getWidth(), textureView.getHeight());
        } else {
            textureView.setSurfaceTextureListener(surfaceTextureListener);
        }
    }

    private final TextureView.SurfaceTextureListener surfaceTextureListener =
            new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surface, int width, int height) {
                    if (hasCameraPermission()) {
                        openCamera(width, height);
                    }
                }

                @Override
                public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surface, int width, int height) {
                    configureTransform(width, height);
                }

                @Override
                public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surface) {
                    return true;
                }

                @Override
                public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surface) {
                }
            };

    private void openCamera(int viewWidth, int viewHeight) {
        if (!hasCameraPermission() || isFinishing() || isDestroyed()) {
            return;
        }
        if (!setUpCameraOutputs(viewWidth, viewHeight)) {
            showFallback(
                    "相机暂不可用",
                    "当前设备未能初始化后置相机，请返回使用系统相机或从相册选择照片。",
                    false
            );
            return;
        }
        configureTransform(viewWidth, viewHeight);
        CameraManager manager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        if (manager == null || cameraId == null) {
            showFallback("相机暂不可用", "未检测到可用的相机硬件。", false);
            return;
        }
        try {
            if (!cameraOpenCloseLock.tryAcquire(2500, TimeUnit.MILLISECONDS)) {
                showFallback("相机响应超时", "相机正忙，请稍后重试。", false);
                return;
            }
            manager.openCamera(cameraId, stateCallback, backgroundHandler);
        } catch (SecurityException e) {
            cameraOpenCloseLock.release();
            showFallback("需要相机权限", "请授予相机权限以继续叠图实拍。", true);
        } catch (CameraAccessException | InterruptedException | RuntimeException e) {
            cameraOpenCloseLock.release();
            Log.e(TAG, "Unable to open camera", e);
            showFallback("相机暂不可用", "打开相机时发生异常，请返回使用系统相机或相册选图。", false);
        }
    }

    private boolean setUpCameraOutputs(int viewWidth, int viewHeight) {
        CameraManager manager = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
        if (manager == null) {
            return false;
        }
        try {
            String fallbackId = null;
            CameraCharacteristics selectedChars = null;
            String selectedId = null;
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics chars = manager.getCameraCharacteristics(id);
                Integer facing = chars.get(CameraCharacteristics.LENS_FACING);
                StreamConfigurationMap map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                if (map == null) {
                    continue;
                }
                if (fallbackId == null) {
                    fallbackId = id;
                }
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    selectedId = id;
                    selectedChars = chars;
                    break;
                }
            }
            if (selectedId == null && fallbackId != null) {
                selectedId = fallbackId;
                selectedChars = manager.getCameraCharacteristics(fallbackId);
            }
            if (selectedId == null || selectedChars == null) {
                return false;
            }
            StreamConfigurationMap map = selectedChars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                return false;
            }
            Integer orientation = selectedChars.get(CameraCharacteristics.SENSOR_ORIENTATION);
            Integer facing = selectedChars.get(CameraCharacteristics.LENS_FACING);
            sensorOrientation = orientation != null ? orientation : 90;
            lensFacing = facing != null ? facing : CameraCharacteristics.LENS_FACING_BACK;

            inspectCameraProCapabilities(selectedChars);

            Size[] jpegSizes = map.getOutputSizes(ImageFormat.JPEG);
            Size[] previewSizes = map.getOutputSizes(SurfaceTexture.class);
            if (jpegSizes == null || jpegSizes.length == 0 || previewSizes == null || previewSizes.length == 0) {
                return false;
            }

            float targetAspect = (viewWidth > 0 && viewHeight > 0)
                    ? (Math.max(viewWidth, viewHeight) / (float) Math.min(viewWidth, viewHeight))
                    : (4f / 3f);

            captureSize = chooseBestSize(jpegSizes, targetAspect, 4032, 3024);
            float captureAspect = captureSize.getWidth() / (float) Math.max(1, captureSize.getHeight());
            previewSize = chooseBestSize(previewSizes, captureAspect, 1920, 1440);

            if (imageReader != null) {
                imageReader.close();
            }
            imageReader = ImageReader.newInstance(
                    captureSize.getWidth(),
                    captureSize.getHeight(),
                    ImageFormat.JPEG,
                    2
            );
            imageReader.setOnImageAvailableListener(onImageAvailableListener, backgroundHandler);
            cameraId = selectedId;
            return true;
        } catch (CameraAccessException | RuntimeException e) {
            Log.e(TAG, "Failed to inspect camera outputs", e);
            return false;
        }
    }

    private void inspectCameraProCapabilities(@NonNull CameraCharacteristics chars) {
        sensorActiveArraySize = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        Integer afRegions = chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF);
        Integer aeRegions = chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE);
        maxAfRegions = afRegions != null ? afRegions : 0;
        maxAeRegions = aeRegions != null ? aeRegions : 0;

        float resolvedMinZoom = 1.0f;
        float resolvedMaxZoom = 1.0f;
        boolean resolvedZoomRatioApi = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Range<Float> zoomRange = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
            if (zoomRange != null && zoomRange.getLower() != null && zoomRange.getUpper() != null) {
                float lower = zoomRange.getLower();
                float upper = zoomRange.getUpper();
                if (Float.isFinite(lower) && Float.isFinite(upper) && lower > 0f && upper >= lower) {
                    resolvedMinZoom = Math.max(0.5f, lower);
                    resolvedMaxZoom = Math.max(resolvedMinZoom, Math.min(upper, MAX_ZOOM_CAP));
                    resolvedZoomRatioApi = true;
                }
            }
        }
        if (!resolvedZoomRatioApi) {
            Float hwMaxDigital = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
            float hwMax = (hwMaxDigital != null && Float.isFinite(hwMaxDigital) && hwMaxDigital >= 1.0f)
                    ? hwMaxDigital
                    : 1.0f;
            resolvedMinZoom = 1.0f;
            resolvedMaxZoom = (sensorActiveArraySize != null
                    && sensorActiveArraySize.width() > 0
                    && sensorActiveArraySize.height() > 0)
                    ? Math.max(1.0f, Math.min(hwMax, MAX_ZOOM_CAP))
                    : 1.0f;
        }
        minZoomRatio = resolvedMinZoom;
        maxZoomRatio = resolvedMaxZoom;
        supportsZoomRatioApi = resolvedZoomRatioApi;
        currentZoomRatio = clampZoomRatio(currentZoomRatio, minZoomRatio, maxZoomRatio);

        Range<Integer> aeRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
        Rational aeStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
        if (aeRange != null
                && aeRange.getLower() != null
                && aeRange.getUpper() != null
                && aeRange.getUpper() > aeRange.getLower()) {
            aeCompMin = aeRange.getLower();
            aeCompMax = aeRange.getUpper();
            aeCompStep = (aeStep != null && aeStep.getDenominator() != 0)
                    ? aeStep.floatValue()
                    : (1f / 3f);
            supportsExposureCompensation = true;
            currentAeCompIndex = Math.max(aeCompMin, Math.min(aeCompMax, currentAeCompIndex));
        } else {
            aeCompMin = 0;
            aeCompMax = 0;
            aeCompStep = 0f;
            supportsExposureCompensation = false;
            currentAeCompIndex = 0;
        }

        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) {
                updateZoomUi();
                configureExposureSeekBarOnUi();
            }
        });
    }

    private void applyZoomAndExposureToBuilder(@NonNull CaptureRequest.Builder builder) {
        float clampedZoom = clampZoomRatio(currentZoomRatio, minZoomRatio, maxZoomRatio);
        if (supportsZoomRatioApi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, clampedZoom);
        } else if (sensorActiveArraySize != null
                && sensorActiveArraySize.width() > 0
                && sensorActiveArraySize.height() > 0) {
            Rect cropRegion = computeCropRegionForZoom(sensorActiveArraySize, Math.max(1.0f, clampedZoom));
            builder.set(CaptureRequest.SCALER_CROP_REGION, cropRegion);
        }

        if (supportsExposureCompensation) {
            int clampedEv = Math.max(aeCompMin, Math.min(aeCompMax, currentAeCompIndex));
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, clampedEv);
        }
    }

    @NonNull
    private static Rect computeCropRegionForZoom(@NonNull Rect activeArray, float zoomRatio) {
        float safeZoom = Math.max(1.0f, zoomRatio);
        if (safeZoom <= 1.001f) {
            return new Rect(activeArray);
        }
        int fullW = activeArray.width();
        int fullH = activeArray.height();
        int cropW = Math.max(2, Math.round(fullW / safeZoom));
        int cropH = Math.max(2, Math.round(fullH / safeZoom));
        int left = activeArray.left + (fullW - cropW) / 2;
        int top = activeArray.top + (fullH - cropH) / 2;
        return new Rect(left, top, left + cropW, top + cropH);
    }

    private void updatePreviewRepeatingRequest() {
        Handler bg = backgroundHandler;
        if (bg == null) {
            return;
        }
        bg.post(() -> {
            CameraCaptureSession session = captureSession;
            CaptureRequest.Builder builder = previewRequestBuilder;
            if (session == null || builder == null || cameraDevice == null) {
                return;
            }
            try {
                applyZoomAndExposureToBuilder(builder);
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE);
                session.setRepeatingRequest(builder.build(), null, backgroundHandler);
            } catch (CameraAccessException | IllegalStateException | SecurityException e) {
                Log.w(TAG, "Failed to update preview request", e);
            }
        });
    }

    @NonNull
    private static Size chooseBestSize(
            @NonNull Size[] choices,
            float targetAspect,
            int maxWidth,
            int maxHeight
    ) {
        Size best = choices[0];
        double bestScore = Double.MAX_VALUE;
        for (Size option : choices) {
            int w = option.getWidth();
            int h = option.getHeight();
            if (w <= 0 || h <= 0) {
                continue;
            }
            boolean withinMax = w <= maxWidth && h <= maxHeight;
            float aspect = Math.max(w, h) / (float) Math.min(w, h);
            double aspectDiff = Math.abs(aspect - targetAspect);
            long area = (long) w * h;
            // Strongly prefer sizes within max bounds with matching aspect ratio and high resolution
            double penalty = withinMax ? 0.0 : 10.0;
            double score = penalty + aspectDiff * 3.0 - (Math.min(area, (long) maxWidth * maxHeight) / 1.0e8);
            if (score < bestScore) {
                bestScore = score;
                best = option;
            }
        }
        return best;
    }

    private final CameraDevice.StateCallback stateCallback = new CameraDevice.StateCallback() {
        @Override
        public void onOpened(@NonNull CameraDevice camera) {
            cameraOpenCloseLock.release();
            cameraDevice = camera;
            createCameraPreviewSession();
        }

        @Override
        public void onDisconnected(@NonNull CameraDevice camera) {
            cameraOpenCloseLock.release();
            camera.close();
            cameraDevice = null;
        }

        @Override
        public void onError(@NonNull CameraDevice camera, int error) {
            cameraOpenCloseLock.release();
            camera.close();
            cameraDevice = null;
            runOnUiThread(() -> showFallback(
                    "相机连接中断",
                    "无法持续访问相机预览（状态码 " + error + "），请返回重试或使用系统相机。",
                    false
            ));
        }
    };

    private void createCameraPreviewSession() {
        try {
            CameraDevice device = cameraDevice;
            SurfaceTexture texture = textureView.getSurfaceTexture();
            Size pSize = previewSize;
            ImageReader reader = imageReader;
            if (device == null || texture == null || pSize == null || reader == null) {
                return;
            }
            texture.setDefaultBufferSize(pSize.getWidth(), pSize.getHeight());
            Surface previewSurface = new Surface(texture);
            CaptureRequest.Builder builder =
                    device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            builder.addTarget(previewSurface);
            builder.set(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            );
            builder.set(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON
            );
            applyZoomAndExposureToBuilder(builder);
            previewRequestBuilder = builder;

            device.createCaptureSession(
                    Arrays.asList(previewSurface, reader.getSurface()),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(@NonNull CameraCaptureSession session) {
                            if (cameraDevice == null) {
                                return;
                            }
                            captureSession = session;
                            try {
                                applyZoomAndExposureToBuilder(builder);
                                session.setRepeatingRequest(
                                        builder.build(),
                                        null,
                                        backgroundHandler
                                );
                            } catch (CameraAccessException | IllegalStateException e) {
                                Log.e(TAG, "Failed to start preview", e);
                            }
                        }

                        @Override
                        public void onConfigureFailed(@NonNull CameraCaptureSession session) {
                            runOnUiThread(() -> showFallback(
                                    "相机预览初始化失败",
                                    "当前设备不支持此预览配置，请返回使用系统相机拍照。",
                                    false
                            ));
                        }
                    },
                    backgroundHandler
            );
        } catch (CameraAccessException | IllegalStateException e) {
            Log.e(TAG, "createCameraPreviewSession error", e);
        }
    }

    private void configureTransform(int viewWidth, int viewHeight) {
        if (textureView == null || previewSize == null || viewWidth <= 0 || viewHeight <= 0) {
            return;
        }
        int rotation = getDisplayRotation();
        Matrix matrix = new Matrix();
        RectF viewRect = new RectF(0, 0, viewWidth, viewHeight);
        float centerX = viewRect.centerX();
        float centerY = viewRect.centerY();

        // Buffer dimensions in portrait vs landscape
        int bufW = previewSize.getHeight();
        int bufH = previewSize.getWidth();
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            RectF bufferRect = new RectF(0, 0, previewSize.getHeight(), previewSize.getWidth());
            bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY());
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL);
            float scale = Math.max(
                    (float) viewHeight / previewSize.getHeight(),
                    (float) viewWidth / previewSize.getWidth()
            );
            matrix.postScale(scale, scale, centerX, centerY);
            matrix.postRotate(90 * (rotation - 2), centerX, centerY);
        } else {
            // Preserve true preview aspect ratio via center-crop without distortion
            float viewAspect = (float) viewWidth / (float) viewHeight;
            float previewAspect = (float) bufW / (float) Math.max(1, bufH);
            float scaleX = 1f;
            float scaleY = 1f;
            if (previewAspect > viewAspect) {
                scaleX = previewAspect / viewAspect;
            } else {
                scaleY = viewAspect / previewAspect;
            }
            matrix.setScale(scaleX, scaleY, centerX, centerY);
            if (rotation == Surface.ROTATION_180) {
                matrix.postRotate(180f, centerX, centerY);
            }
        }
        textureView.setTransform(matrix);
    }

    private void captureStillPicture() {
        CameraDevice device = cameraDevice;
        CameraCaptureSession session = captureSession;
        ImageReader reader = imageReader;
        if (isCapturing || device == null || session == null || reader == null) {
            if (device == null) {
                Toast.makeText(this, "相机尚未就绪，请稍候", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        isCapturing = true;
        btnShutter.setEnabled(false);
        tvHint.setText("正在定格画面…");
        playShutterFlash();

        try {
            CaptureRequest.Builder captureBuilder =
                    device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            captureBuilder.addTarget(reader.getSurface());
            captureBuilder.set(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            );
            captureBuilder.set(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON
            );
            captureBuilder.set(
                    CaptureRequest.CONTROL_MODE,
                    CameraMetadata.CONTROL_MODE_AUTO
            );
            applyZoomAndExposureToBuilder(captureBuilder);
            MeteringRectangle aeRegion = activeAeRegion;
            if (aeRegion != null && maxAeRegions > 0) {
                captureBuilder.set(
                        CaptureRequest.CONTROL_AE_REGIONS,
                        new MeteringRectangle[] { aeRegion }
                );
            }
            captureBuilder.set(CaptureRequest.JPEG_ORIENTATION, computeJpegOrientation());
            captureBuilder.set(CaptureRequest.JPEG_QUALITY, (byte) 95);

            session.capture(captureBuilder.build(), new CameraCaptureSession.CaptureCallback() {
                @Override
                public void onCaptureCompleted(
                        @NonNull CameraCaptureSession s,
                        @NonNull CaptureRequest request,
                        @NonNull TotalCaptureResult result
                ) {
                    // Handled when ImageReader receives the JPEG frame
                }
            }, backgroundHandler);
        } catch (CameraAccessException | IllegalStateException e) {
            Log.e(TAG, "Still capture failed", e);
            isCapturing = false;
            btnShutter.setEnabled(true);
            tvHint.setText("拍摄失败，请重试");
            Toast.makeText(this, "快门拍摄失败，请重试", Toast.LENGTH_SHORT).show();
        }
    }

    private final ImageReader.OnImageAvailableListener onImageAvailableListener = reader -> {
        Image image = null;
        try {
            image = reader.acquireLatestImage();
            if (image == null) {
                return;
            }
            ByteBuffer buffer = image.getPlanes()[0].getBuffer();
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);

            File outputFile = createCaptureOutputFile();
            try (FileOutputStream fos = new FileOutputStream(outputFile)) {
                fos.write(bytes);
                fos.flush();
            }
            Uri fileUri = FileProvider.getUriForFile(
                    GhostOverlayCameraActivity.this,
                    getPackageName() + ".fileprovider",
                    outputFile
            );
            if (openInHomeOnCapture) {
                saveCaptureCopyToSystemAlbumBestEffort(fileUri);
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (openInHomeOnCapture) {
                    Intent homeIntent = new Intent(GhostOverlayCameraActivity.this, MainActivity.class);
                    homeIntent.setAction(Intent.ACTION_SEND);
                    homeIntent.setType("image/jpeg");
                    homeIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
                    homeIntent.addFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    );
                    startActivity(homeIntent);
                    finish();
                    return;
                }
                Intent resultIntent = new Intent();
                resultIntent.putExtra(EXTRA_CAPTURED_URI, fileUri.toString());
                resultIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                setResult(RESULT_OK, resultIntent);
                finish();
            });
        } catch (Exception e) {
            Log.e(TAG, "Failed to save ghost capture JPEG", e);
            runOnUiThread(() -> {
                isCapturing = false;
                btnShutter.setEnabled(true);
                tvHint.setText("保存照片失败，请重试");
                Toast.makeText(GhostOverlayCameraActivity.this, "照片保存失败，请重试", Toast.LENGTH_SHORT).show();
            });
        } finally {
            if (image != null) {
                image.close();
            }
        }
    };

    private void saveCaptureCopyToSystemAlbumBestEffort(@NonNull Uri capturedUri) {
        Bitmap decoded = null;
        Bitmap oriented = null;
        try {
            decoded = MainMediaBitmapHelper.decodeScaledBitmap(this, capturedUri, 2048);
            oriented = MainMediaBitmapHelper.applyExifRotation(this, capturedUri, decoded);
            String spotTitle = getIntent().getStringExtra(EXTRA_SPOT_TITLE);
            String prefix = (spotTitle != null && !spotTitle.trim().isEmpty())
                    ? spotTitle.trim()
                    : "pilgrim_shot";
            MediaStoreSaveHelper.saveBitmapToSystemAlbum(this, oriented, prefix);
        } catch (Exception | OutOfMemoryError e) {
            Log.w(TAG, "Best-effort album copy failed for ghost capture", e);
        } finally {
            if (oriented != null && oriented != decoded && !oriented.isRecycled()) {
                oriented.recycle();
            }
            if (decoded != null && !decoded.isRecycled()) {
                decoded.recycle();
            }
        }
    }

    @NonNull
    private File createCaptureOutputFile() throws IOException {
        File externalPicturesDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        if (externalPicturesDir != null) {
            File privateDir = new File(externalPicturesDir, PRIVATE_CAPTURE_DIR_NAME);
            if (privateDir.exists() || privateDir.mkdirs()) {
                return File.createTempFile("ghost_", ".jpg", privateDir);
            }
        }
        File cacheDir = new File(getCacheDir(), CACHE_CAPTURE_DIR_NAME);
        if (!cacheDir.exists() && !cacheDir.mkdirs()) {
            throw new IOException("Unable to create capture directory");
        }
        return File.createTempFile("ghost_", ".jpg", cacheDir);
    }

    private int computeJpegOrientation() {
        int rotation = getDisplayRotation();
        int deviceDegrees;
        switch (rotation) {
            case Surface.ROTATION_90:
                deviceDegrees = 90;
                break;
            case Surface.ROTATION_180:
                deviceDegrees = 180;
                break;
            case Surface.ROTATION_270:
                deviceDegrees = 270;
                break;
            case Surface.ROTATION_0:
            default:
                deviceDegrees = 0;
                break;
        }
        if (lensFacing == CameraCharacteristics.LENS_FACING_FRONT) {
            return (sensorOrientation + deviceDegrees) % 360;
        }
        return (sensorOrientation - deviceDegrees + 360) % 360;
    }

    private int getDisplayRotation() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && getDisplay() != null) {
            return getDisplay().getRotation();
        }
        if (getWindowManager() != null && getWindowManager().getDefaultDisplay() != null) {
            return getWindowManager().getDefaultDisplay().getRotation();
        }
        return Surface.ROTATION_0;
    }

    private void playShutterFlash() {
        shutterFlashView.setVisibility(View.VISIBLE);
        shutterFlashView.setAlpha(0.75f);
        shutterFlashView.animate()
                .alpha(0f)
                .setDuration(180L)
                .withEndAction(() -> shutterFlashView.setVisibility(View.GONE))
                .start();
    }

    private void closeCamera() {
        try {
            cameraOpenCloseLock.acquire();
            if (captureSession != null) {
                captureSession.close();
                captureSession = null;
            }
            previewRequestBuilder = null;
            activeAeRegion = null;
            if (cameraDevice != null) {
                cameraDevice.close();
                cameraDevice = null;
            }
            if (imageReader != null) {
                imageReader.close();
                imageReader = null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            cameraOpenCloseLock.release();
        }
    }

    private void startBackgroundThread() {
        if (backgroundThread != null) {
            return;
        }
        backgroundThread = new HandlerThread("GhostCameraBg");
        backgroundThread.start();
        backgroundHandler = new Handler(backgroundThread.getLooper());
    }

    private void stopBackgroundThread() {
        if (backgroundThread == null) {
            return;
        }
        backgroundThread.quitSafely();
        try {
            backgroundThread.join(1500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        backgroundThread = null;
        backgroundHandler = null;
    }

    private void showFallback(@NonNull String title, @NonNull String message, boolean showGrantButton) {
        layoutFallback.setVisibility(View.VISIBLE);
        tvFallbackTitle.setText(title);
        tvFallbackMessage.setText(message);
        btnFallbackAction.setVisibility(showGrantButton ? View.VISIBLE : View.GONE);
    }

    private void hideFallback() {
        layoutFallback.setVisibility(View.GONE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /**
     * Lightweight rule-of-thirds composition grid overlay.
     */
    public static class GridOverlayView extends View {
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        public GridOverlayView(Context context) {
            super(context);
            init();
        }

        public GridOverlayView(Context context, @Nullable AttributeSet attrs) {
            super(context, attrs);
            init();
        }

        public GridOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
            super(context, attrs, defStyleAttr);
            init();
        }

        private void init() {
            linePaint.setColor(Color.parseColor("#66FFFFFF"));
            linePaint.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density));
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) {
                return;
            }
            float x1 = w / 3f;
            float x2 = w * 2f / 3f;
            float y1 = h / 3f;
            float y2 = h * 2f / 3f;
            canvas.drawLine(x1, 0f, x1, h, linePaint);
            canvas.drawLine(x2, 0f, x2, h, linePaint);
            canvas.drawLine(0f, y1, w, y1, linePaint);
            canvas.drawLine(0f, y2, w, y2, linePaint);
        }
    }
}
