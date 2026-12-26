package com.example.livecamera;

import android.Manifest;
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
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.AttributeSet;
import android.util.Log;
import android.util.Size;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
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
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Translucent anime-reference overlay camera powered by lightweight Android Camera2 + TextureView.
 * Lets pilgrims align framing live with adjustable reference opacity (15%-85%), composition grid,
 * mirror flip, and hide/show quick toggle, then returns the captured photo Uri for instant compare.
 */
public class GhostOverlayCameraActivity extends AppCompatActivity {

    private static final String TAG = "GhostOverlayCamera";

    public static final String EXTRA_REFERENCE_URL = "extra_reference_url";
    public static final String EXTRA_REFERENCE_PATH = "extra_reference_path";
    public static final String EXTRA_SPOT_TITLE = "extra_spot_title";
    public static final String EXTRA_SPOT_SUBTITLE = "extra_spot_subtitle";
    public static final String EXTRA_CAPTURED_URI = "extra_captured_uri";
    public static final String EXTRA_OPEN_IN_HOME_ON_CAPTURE = "extra_open_in_home_on_capture";

    public static final int MIN_OPACITY_PERCENT = 15;
    public static final int MAX_OPACITY_PERCENT = 85;
    public static final int DEFAULT_OPACITY_PERCENT = 45;

    private static final String PRIVATE_CAPTURE_DIR_NAME = "livecamera_captures";
    private static final String CACHE_CAPTURE_DIR_NAME = "images";

    private TextureView textureView;
    private ImageView ivReferenceOverlay;
    private View gridOverlayView;
    private GhostHorizonLevelView horizonLevelView;
    private TextView tvCompassBadge;
    private View shutterFlashView;
    private View topBar;
    private View bottomDock;
    private View layoutOpacityRow;
    private View btnShutter;
    private View shutterRingView;
    private View shutterCoreView;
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
    private final GhostCameraSensorHelper.SensorListener sensorListener =
            new GhostCameraSensorHelper.SensorListener();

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
        tvCompassBadge = findViewById(R.id.tvGhostCompassBadge);
        shutterFlashView = findViewById(R.id.viewGhostShutterFlash);
        topBar = findViewById(R.id.layoutGhostTopBar);
        bottomDock = findViewById(R.id.layoutGhostBottomDock);
        layoutOpacityRow = findViewById(R.id.layoutGhostOpacityRow);
        btnShutter = findViewById(R.id.btnGhostShutter);
        shutterRingView = findViewById(R.id.viewGhostShutterRing);
        shutterCoreView = findViewById(R.id.viewGhostShutterCore);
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
            tvHint.setText(openInHomeOnCapture
                    ? "实景水平仪拍摄模式 · 拍后保存相册并直达首页识图"
                    : "实景水平仪拍摄模式");
        } else if (openInHomeOnCapture) {
            tvHint.setText("拍摄后保存至相册并直达首页识图");
        }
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

        AppThemeStyler.stylePrimaryFilledButton(btnFallbackAction, activePalette);
        updateToggleStyles();
    }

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

        btnShutter.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            captureStillPicture();
        });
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
        sensorListener.start(this, (rollDegrees, azimuthDegrees, hasCompass) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (horizonLevelView != null) {
                horizonLevelView.updateRollDegrees(rollDegrees);
            }
            if (tvCompassBadge != null) {
                if (hasCompass) {
                    tvCompassBadge.setText(
                            GhostCameraSensorHelper.formatCompassDirection(azimuthDegrees) + " · 音量键快门"
                    );
                } else {
                    tvCompassBadge.setText("水平仪 · 音量键快门");
                }
            }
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
        sensorListener.stop();
        closeCamera();
        stopBackgroundThread();
        super.onPause();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            boolean cameraReady = cameraDevice != null
                    && captureSession != null
                    && (layoutFallback == null || layoutFallback.getVisibility() != View.VISIBLE);
            if (cameraReady) {
                if (event != null && event.getRepeatCount() == 0 && !isCapturing) {
                    UiMotionHelper.confirm(btnShutter);
                    captureStillPicture();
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
            CaptureRequest.Builder previewRequestBuilder =
                    device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            previewRequestBuilder.addTarget(previewSurface);
            previewRequestBuilder.set(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            );
            previewRequestBuilder.set(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON
            );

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
                                session.setRepeatingRequest(
                                        previewRequestBuilder.build(),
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
