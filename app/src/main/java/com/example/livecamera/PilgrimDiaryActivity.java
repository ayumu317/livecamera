package com.example.livecamera;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.HorizontalScrollView;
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
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.core.widget.TextViewCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PilgrimDiaryActivity extends AppCompatActivity {

    private static final String PRIVATE_DIARY_DIR_NAME = "livecamera_diary";
    private static final String PREF_PASSPORT_EXPANDED = "diary_passport_expanded";
    private static final String FILTER_ALL = "全部";
    private static final String FILTER_ANIME = "动漫巡礼";
    private static final String FILTER_DOMESTIC = "国内旅行";
    private static final int MAX_WORK_CHIPS = 3;
    private static final Pattern DESCRIPTION_COORD_PATTERN = Pattern.compile(
            "(-?\\d{1,2}\\.\\d{3,})\\s*[,，\\s]+\\s*(-?\\d{1,3}\\.\\d{3,})"
    );

    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    private final List<PilgrimRecord> currentRecords = new ArrayList<>();
    @Nullable
    private PendingDeleteState pendingDeleteState;
    private boolean backupTaskRunning;

    private static final class PendingDeleteState {
        final PilgrimRecord record;
        final int originalIndex;
        boolean settled;

        PendingDeleteState(@NonNull PilgrimRecord record, int originalIndex) {
            this.record = record;
            this.originalIndex = originalIndex;
        }
    }

    private final ActivityResultLauncher<String> createBackupZipLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.CreateDocument(PilgrimBackupRestoreHelper.MIME_TYPE_ZIP),
                    uri -> {
                        if (uri != null) {
                            performDiaryBackupExport(uri);
                        }
                    }
            );

    private final ActivityResultLauncher<String[]> openBackupZipLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.OpenDocument(),
                    uri -> {
                        if (uri != null) {
                            performDiaryBackupRestore(uri);
                        }
                    }
            );

    private final ActivityResultLauncher<String> createDiaryGpxLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.CreateDocument(PilgrimGpxKmlHelper.MIME_GPX),
                    uri -> {
                        if (uri != null) {
                            performDiaryGpxExport(uri);
                        }
                    }
            );

    private final ActivityResultLauncher<String> createPassportPdfLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.CreateDocument(PilgrimPassportPdfExporter.MIME_PDF),
                    uri -> {
                        if (uri != null) {
                            performPassportPdfExport(uri);
                        }
                    }
            );

    @Nullable
    private PilgrimRecord pendingCompareDiaryRecord;
    private final ActivityResultLauncher<String> pickCompareReferenceLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.GetContent(),
                    uri -> {
                        PilgrimRecord record = pendingCompareDiaryRecord;
                        pendingCompareDiaryRecord = null;
                        if (uri == null || record == null) {
                            return;
                        }
                        launchDiaryCompareStudioWithUri(record, uri);
                    }
            );

    @Nullable
    private Runnable pendingExifScanPermissionCallback;
    @Nullable
    private java.util.function.Consumer<List<Uri>> pendingExifManualPickerCallback;
    private final ActivityResultLauncher<String[]> exifScanPermissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestMultiplePermissions(),
                    result -> {
                        Runnable pending = pendingExifScanPermissionCallback;
                        pendingExifScanPermissionCallback = null;
                        if (pending != null) {
                            pending.run();
                        }
                    }
            );
    private final ActivityResultLauncher<String> exifManualPickerLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.GetMultipleContents(),
                    uris -> {
                        java.util.function.Consumer<List<Uri>> pending = pendingExifManualPickerCallback;
                        pendingExifManualPickerCallback = null;
                        if (pending != null && uris != null && !uris.isEmpty()) {
                            pending.accept(uris);
                        }
                    }
            );

    private View layoutDiaryHeader;
    private View layoutDiaryTools;
    private android.widget.EditText etDiarySearch;
    private HorizontalScrollView hsvDiaryFilterChips;
    private LinearLayout layoutDiaryFilterChips;
    private HorizontalScrollView hsvDiaryMonthChips;
    private LinearLayout layoutDiaryMonthChips;
    private MaterialButton btnExportDiary;
    private MaterialButton btnDiaryLayoutToggle;
    private MaterialButton btnDiaryClearSearch;
    private MaterialButton btnDiaryEmptyAction;
    private TextView tvDiaryCount;
    private TextView tvDiaryWorkStats;
    private boolean isGridMode;
    private boolean diaryLoadFailed;
    private boolean passportPrefExpanded = true;
    private boolean passportExpanded = true;
    private boolean passportManualOverrideInCompact;
    private String activeFilter = FILTER_ALL;
    private String activeMonthKey = PilgrimTimelineHelper.ALL_MONTHS_KEY;
    private ProgressBar pbDiaryLoading;
    private TextView tvDiaryLoading;
    private MaterialCardView cardDiaryEmpty;
    private TextView tvDiaryEmptyBadge;
    private ImageView ivDiaryEmptyIllustration;
    private TextView tvDiaryEmptyTitle;
    private TextView tvDiaryEmptyMessage;
    private View scrollDiaryContent;
    private MaterialCardView cardDiaryPassport;
    private View layoutPassportHeader;
    private ImageView ivPassportEmblem;
    private TextView tvPassportTitle;
    private TextView tvPassportCompactSummary;
    private MaterialButton btnDiaryAchievementGallery;
    private MaterialButton btnDiaryRecap;
    private TextView tvPassportToggleLabel;
    private ImageView ivPassportChevron;
    @Nullable
    private PilgrimAudioGuideHelper.AudioGuidePlayer diaryAudioGuidePlayer;
    @Nullable
    private MaterialButton activeDetailAudioButton;
    @Nullable
    private TextView activeDetailAudioSpeed;
    @Nullable
    private String activeDetailAudioKey;
    private View layoutPassportBody;
    private View layoutPassportKpiTotal;
    private View layoutPassportKpiWorks;
    private View layoutPassportKpiLocations;
    private TextView tvPassportTotalCount;
    private TextView tvPassportTotalLabel;
    private TextView tvPassportWorksCount;
    private TextView tvPassportWorksLabel;
    private TextView tvPassportLocationsCount;
    private TextView tvPassportLocationsLabel;
    private TextView tvPassportBreakdown;
    private TextView tvPassportLatestMeta;
    private HorizontalScrollView hsvPassportWorkStamps;
    private LinearLayout layoutPassportWorkStamps;
    private MaterialCardView cardDiaryTopology;
    private View layoutDiaryTopologyHeader;
    private ImageView ivDiaryTopologyIcon;
    private TextView tvDiaryTopologyTitle;
    private TextView tvDiaryTopologySummary;
    private MaterialButton btnDiaryLongImage;
    private ImageView ivDiaryTopologyChevron;
    private View layoutDiaryTopologyBody;
    private RouteTopologyCanvasView viewDiaryTopologyCanvas;
    private TextView tvDiaryTopologySelectedHint;
    private boolean diaryTopologyExpanded = false;
    private volatile int topologyGeneration = 0;
    private RouteTopologyHelper.TopologyModel activeDiaryTopologyModel;
    private final List<PilgrimRecord> activeFilteredRecords = new ArrayList<>();
    private final Map<String, PhotoExifMetadataHelper.ExifPhotoInfo> exifGpsCache =
            Collections.synchronizedMap(new LinkedHashMap<>());
    private LinearLayout layoutDiaryRecords;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_pilgrim_diary);
        bindViews();
        applyWindowInsets();
        initListeners();
        rebuildFilterChips();
        rebuildMonthChips();
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainDiary));
        styleDiarySearchIcon();
        ViewCompat.requestApplyInsets(findViewById(R.id.mainDiary));
        loadRecords();
    }

    @Override
    protected void onPause() {
        if (diaryAudioGuidePlayer != null) {
            diaryAudioGuidePlayer.stop();
        }
        AppFeedbackBarHelper.dismissActive(this, true);
        flushPendingDeleteNow();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        topologyGeneration++;
        if (diaryAudioGuidePlayer != null) {
            diaryAudioGuidePlayer.release();
            diaryAudioGuidePlayer = null;
        }
        activeDetailAudioButton = null;
        activeDetailAudioSpeed = null;
        activeDetailAudioKey = null;
        AppFeedbackBarHelper.dismissActive(this, true);
        flushPendingDeleteNow();
        clearDiaryRecordImages();
        super.onDestroy();
        backgroundExecutor.shutdown();
    }

    @Override
    public void finish() {
        super.finish();
        UiMotionHelper.applyBackTransition(this);
    }

    private void applyWindowInsets() {
        final int headerStart = layoutDiaryHeader.getPaddingStart();
        final int headerTop = layoutDiaryHeader.getPaddingTop();
        final int headerEnd = layoutDiaryHeader.getPaddingEnd();
        final int headerBottom = layoutDiaryHeader.getPaddingBottom();

        final int toolsStart = layoutDiaryTools.getPaddingStart();
        final int toolsTop = layoutDiaryTools.getPaddingTop();
        final int toolsEnd = layoutDiaryTools.getPaddingEnd();
        final int toolsBottom = layoutDiaryTools.getPaddingBottom();

        final int scrollStart = scrollDiaryContent.getPaddingStart();
        final int scrollTop = scrollDiaryContent.getPaddingTop();
        final int scrollEnd = scrollDiaryContent.getPaddingEnd();
        final int scrollBottom = scrollDiaryContent.getPaddingBottom();

        int initialEmptyStart = 0;
        int initialEmptyEnd = 0;
        int initialEmptyBottom = 0;
        ViewGroup.LayoutParams initialEmptyLp = cardDiaryEmpty.getLayoutParams();
        if (initialEmptyLp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams marginLp = (ViewGroup.MarginLayoutParams) initialEmptyLp;
            initialEmptyStart = marginLp.getMarginStart();
            initialEmptyEnd = marginLp.getMarginEnd();
            initialEmptyBottom = marginLp.bottomMargin;
        }
        final int emptyMarginStart = initialEmptyStart;
        final int emptyMarginEnd = initialEmptyEnd;
        final int emptyMarginBottom = initialEmptyBottom;

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainDiary), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets keyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
            int bottomInset = Math.max(systemBars.bottom, keyboard.bottom);

            layoutDiaryHeader.setPaddingRelative(
                    headerStart + systemBars.left,
                    headerTop + systemBars.top,
                    headerEnd + systemBars.right,
                    headerBottom
            );
            layoutDiaryTools.setPaddingRelative(
                    toolsStart + systemBars.left,
                    toolsTop,
                    toolsEnd + systemBars.right,
                    toolsBottom
            );
            scrollDiaryContent.setPaddingRelative(
                    scrollStart + systemBars.left,
                    scrollTop,
                    scrollEnd + systemBars.right,
                    scrollBottom + bottomInset
            );

            ViewGroup.LayoutParams rawLp = cardDiaryEmpty.getLayoutParams();
            if (rawLp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams emptyLp = (ViewGroup.MarginLayoutParams) rawLp;
                emptyLp.setMarginStart(emptyMarginStart + systemBars.left);
                emptyLp.setMarginEnd(emptyMarginEnd + systemBars.right);
                emptyLp.bottomMargin = emptyMarginBottom + bottomInset;
                cardDiaryEmpty.setLayoutParams(emptyLp);
            }
            return insets;
        });
    }

    private void bindViews() {
        layoutDiaryHeader = findViewById(R.id.layoutDiaryHeader);
        layoutDiaryTools = findViewById(R.id.layoutDiaryTools);
        etDiarySearch = findViewById(R.id.etDiarySearch);
        hsvDiaryFilterChips = findViewById(R.id.hsvDiaryFilterChips);
        layoutDiaryFilterChips = findViewById(R.id.layoutDiaryFilterChips);
        hsvDiaryMonthChips = findViewById(R.id.hsvDiaryMonthChips);
        layoutDiaryMonthChips = findViewById(R.id.layoutDiaryMonthChips);
        btnExportDiary = findViewById(R.id.btnExportDiary);
        btnDiaryLayoutToggle = findViewById(R.id.btnDiaryLayoutToggle);
        MaterialButton btnDiaryAgent = findViewById(R.id.btnDiaryAgentSummary);
        if (btnDiaryAgent != null) {
            UiMotionHelper.attachSpringPress(btnDiaryAgent);
            btnDiaryAgent.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openAgentForDiarySummary();
            });
        }
        btnDiaryClearSearch = findViewById(R.id.btnDiaryClearSearch);
        btnDiaryEmptyAction = findViewById(R.id.btnDiaryEmptyAction);
        tvDiaryCount = findViewById(R.id.tvDiaryCount);
        tvDiaryWorkStats = findViewById(R.id.tvDiaryWorkStats);
        pbDiaryLoading = findViewById(R.id.pbDiaryLoading);
        tvDiaryLoading = findViewById(R.id.tvDiaryLoading);
        cardDiaryEmpty = findViewById(R.id.cardDiaryEmpty);
        tvDiaryEmptyBadge = findViewById(R.id.tvDiaryEmptyBadge);
        ivDiaryEmptyIllustration = findViewById(R.id.ivDiaryEmptyIllustration);
        tvDiaryEmptyTitle = findViewById(R.id.tvDiaryEmptyTitle);
        tvDiaryEmptyMessage = findViewById(R.id.tvDiaryEmptyMessage);
        scrollDiaryContent = findViewById(R.id.scrollDiaryContent);
        cardDiaryPassport = findViewById(R.id.cardDiaryPassport);
        layoutPassportHeader = findViewById(R.id.layoutPassportHeader);
        ivPassportEmblem = findViewById(R.id.ivPassportEmblem);
        tvPassportTitle = findViewById(R.id.tvPassportTitle);
        tvPassportCompactSummary = findViewById(R.id.tvPassportCompactSummary);
        tvPassportToggleLabel = findViewById(R.id.tvPassportToggleLabel);
        ivPassportChevron = findViewById(R.id.ivPassportChevron);
        attachAchievementGalleryButton();
        layoutPassportBody = findViewById(R.id.layoutPassportBody);
        layoutPassportKpiTotal = findViewById(R.id.layoutPassportKpiTotal);
        layoutPassportKpiWorks = findViewById(R.id.layoutPassportKpiWorks);
        layoutPassportKpiLocations = findViewById(R.id.layoutPassportKpiLocations);
        tvPassportTotalCount = findViewById(R.id.tvPassportTotalCount);
        tvPassportTotalLabel = findViewById(R.id.tvPassportTotalLabel);
        tvPassportWorksCount = findViewById(R.id.tvPassportWorksCount);
        tvPassportWorksLabel = findViewById(R.id.tvPassportWorksLabel);
        tvPassportLocationsCount = findViewById(R.id.tvPassportLocationsCount);
        tvPassportLocationsLabel = findViewById(R.id.tvPassportLocationsLabel);
        tvPassportBreakdown = findViewById(R.id.tvPassportBreakdown);
        tvPassportLatestMeta = findViewById(R.id.tvPassportLatestMeta);
        hsvPassportWorkStamps = findViewById(R.id.hsvPassportWorkStamps);
        layoutPassportWorkStamps = findViewById(R.id.layoutPassportWorkStamps);
        cardDiaryTopology = findViewById(R.id.cardDiaryTopology);
        layoutDiaryTopologyHeader = findViewById(R.id.layoutDiaryTopologyHeader);
        ivDiaryTopologyIcon = findViewById(R.id.ivDiaryTopologyIcon);
        tvDiaryTopologyTitle = findViewById(R.id.tvDiaryTopologyTitle);
        tvDiaryTopologySummary = findViewById(R.id.tvDiaryTopologySummary);
        btnDiaryLongImage = findViewById(R.id.btnDiaryLongImage);
        ivDiaryTopologyChevron = findViewById(R.id.ivDiaryTopologyChevron);
        layoutDiaryTopologyBody = findViewById(R.id.layoutDiaryTopologyBody);
        viewDiaryTopologyCanvas = findViewById(R.id.viewDiaryTopologyCanvas);
        tvDiaryTopologySelectedHint = findViewById(R.id.tvDiaryTopologySelectedHint);
        layoutDiaryRecords = findViewById(R.id.layoutDiaryRecords);
        applyDiaryTopologyExpandedState(false, false);
        SharedPreferences diaryPrefs = getSharedPreferences(
                TourManagementBackendConfig.PREFS_NAME,
                MODE_PRIVATE
        );
        passportPrefExpanded = diaryPrefs.getBoolean(PREF_PASSPORT_EXPANDED, true);
        passportExpanded = passportPrefExpanded;
        updateHeaderBadge();
    }

    private void openAgentForDiarySummary() {
        List<TourAgentModels.AgentDiaryDigest> digests = new ArrayList<>();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        int limit = Math.min(12, currentRecords.size());
        for (int i = 0; i < limit; i++) {
            PilgrimRecord rec = currentRecords.get(i);
            if (rec == null) continue;
            String dateStr = rec.timestamp > 0 ? fmt.format(new java.util.Date(rec.timestamp)) : "";
            String desc = rec.description == null ? "" : rec.description.trim();
            if (desc.length() > 140) desc = desc.substring(0, 140);
            digests.add(new TourAgentModels.AgentDiaryDigest(
                    rec.animeName,
                    rec.locationName,
                    dateStr,
                    desc
            ));
        }
        TourAgentModels.AgentContextSnapshot ctx = new TourAgentModels.AgentContextSnapshot(
                "diary",
                "",
                0,
                "",
                "",
                null,
                null,
                0,
                "",
                null,
                digests,
                "帮我总结这些巡礼手帐足迹，并给出下次顺路补拍建议",
                "summarize_diary"
        );
        AgentAssistantSheet.show(this, ctx);
    }

    private void updateHeaderBadge() {
        if (layoutDiaryHeader == null) {
            return;
        }
        String badgeText = currentRecords.isEmpty()
                ? "手帐档案"
                : "共 " + currentRecords.size() + " 篇";
        AppThemeStyler.bindSecondaryHeader(
                this,
                layoutDiaryHeader,
                getString(R.string.diary_title),
                getString(R.string.diary_subtitle),
                badgeText
        );
    }

    private void styleDiarySearchIcon() {
        if (etDiarySearch == null) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        TextViewCompat.setCompoundDrawableTintList(
                etDiarySearch,
                ColorStateList.valueOf(palette.primary)
        );
    }

    private void initListeners() {
        etDiarySearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                passportManualOverrideInCompact = false;
                renderFilteredRecords();
            }
            public void afterTextChanged(android.text.Editable s) { }
        });
        if (layoutPassportHeader != null) {
            UiMotionHelper.attachSpringPress(layoutPassportHeader);
            layoutPassportHeader.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                togglePassportExpanded();
            });
        }
        if (btnDiaryAchievementGallery != null) {
            UiMotionHelper.attachSpringPress(btnDiaryAchievementGallery);
            btnDiaryAchievementGallery.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                PilgrimAchievementSheet.show(PilgrimDiaryActivity.this, new ArrayList<>(currentRecords));
            });
        }
        if (btnDiaryRecap != null) {
            UiMotionHelper.attachSpringPress(btnDiaryRecap);
            btnDiaryRecap.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                PilgrimDiaryRecapHelper.showRecapSheet(
                        PilgrimDiaryActivity.this,
                        new ArrayList<>(currentRecords)
                );
            });
        }
        if (layoutDiaryTopologyHeader != null) {
            UiMotionHelper.attachSpringPress(layoutDiaryTopologyHeader);
            layoutDiaryTopologyHeader.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                applyDiaryTopologyExpandedState(!diaryTopologyExpanded, true);
            });
        }
        if (btnDiaryLongImage != null) {
            UiMotionHelper.attachSpringPress(btnDiaryLongImage);
            btnDiaryLongImage.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openDiaryLongImageSheet();
            });
        }
        if (viewDiaryTopologyCanvas != null) {
            viewDiaryTopologyCanvas.setOnNodeSelectedListener((nodeIndex, stop) -> {
                if (tvDiaryTopologySelectedHint == null || stop == null) {
                    return;
                }
                int displayNum = (activeDiaryTopologyModel != null
                        && activeDiaryTopologyModel.nodes != null
                        && nodeIndex >= 0
                        && nodeIndex < activeDiaryTopologyModel.nodes.size())
                        ? activeDiaryTopologyModel.nodes.get(nodeIndex).displayNumber
                        : (nodeIndex + 1);
                String locLabel = chooseFirstNonBlank(stop.label, "打卡点位");
                String workLabel = chooseFirstNonBlank(stop.sublabel, "");
                String hintText = !workLabel.isEmpty()
                        ? ("#" + displayNum + " · " + locLabel + " (" + workLabel + ")")
                        : ("#" + displayNum + " · " + locLabel);
                tvDiaryTopologySelectedHint.setText(hintText);
            });
        }
        UiMotionHelper.attachSpringPress(btnDiaryClearSearch);
        btnDiaryClearSearch.setOnClickListener(view -> {
            UiMotionHelper.tick(view);
            clearDiarySearch();
        });
        if (btnDiaryLayoutToggle != null) {
            UiMotionHelper.attachSpringPress(btnDiaryLayoutToggle);
            btnDiaryLayoutToggle.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                isGridMode = !isGridMode;
                passportManualOverrideInCompact = false;
                btnDiaryLayoutToggle.setText(isGridMode ? "票根" : "相册");
                renderFilteredRecords();
            });
        }
        UiMotionHelper.attachSpringPress(btnExportDiary);
        UiMotionHelper.attachSpringPress(btnDiaryEmptyAction);
        btnDiaryEmptyAction.setOnClickListener(view -> {
            UiMotionHelper.tick(view);
            if (diaryLoadFailed) {
                loadRecords();
            } else if (!currentRecords.isEmpty()) {
                clearDiarySearch();
            } else {
                Intent intent = new Intent(this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                finish();
            }
        });
        btnExportDiary.setOnClickListener(view -> showExportActionSheet());
    }

    private void clearDiarySearch() {
        boolean hadQuery = !etDiarySearch.getText().toString().isEmpty();
        activeFilter = FILTER_ALL;
        activeMonthKey = PilgrimTimelineHelper.ALL_MONTHS_KEY;
        passportManualOverrideInCompact = false;
        rebuildFilterChips();
        rebuildMonthChips();
        if (hadQuery) {
            etDiarySearch.setText("");
        } else {
            renderFilteredRecords();
        }
        etDiarySearch.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(etDiarySearch.getWindowToken(), 0);
        }
    }

    private void loadRecords() {
        flushPendingDeleteNow();
        diaryLoadFailed = false;
        showLoading(true);
        backgroundExecutor.execute(() -> {
            try {
                List<PilgrimRecord> records = AppDatabase.getInstance(PilgrimDiaryActivity.this)
                        .pilgrimDao()
                        .getAllRecordsByNewest();
                syncDiarySummaryToWidget(records);
                runSafelyOnUiThread(() -> renderRecords(records));
            } catch (Exception e) {
                runSafelyOnUiThread(() -> {
                    diaryLoadFailed = true;
                    showLoading(false);
                    updateHeaderBadge();
                    tvDiaryCount.setText("日记暂时未加载");
                    renderEmptyState(
                            "✦ 读取提示",
                            getString(R.string.diary_load_failed),
                            "本地手帐暂时未能读取，可点击下方按钮重新加载。",
                            "重新加载"
                    );
                    Toast.makeText(
                            PilgrimDiaryActivity.this,
                            R.string.diary_load_failed,
                            Toast.LENGTH_SHORT
                    ).show();
                });
            }
        });
    }

    private void renderRecords(List<PilgrimRecord> records) {
        diaryLoadFailed = false;
        showLoading(false);
        clearDiaryRecordImages();
        layoutDiaryRecords.removeAllViews();
        currentRecords.clear();
        if (records != null) {
            currentRecords.addAll(records);
        }
        updateHeaderBadge();
        updateAchievementGalleryButton();
        updateExportButtonState();
        rebuildFilterChips();
        rebuildMonthChips();
        renderFilteredRecords();
    }

    private List<String> buildFilterChipLabels() {
        List<String> labels = new ArrayList<>();
        labels.add(FILTER_ALL);
        labels.add(FILTER_ANIME);
        labels.add(FILTER_DOMESTIC);

        Map<String, Integer> workCounts = new LinkedHashMap<>();
        for (PilgrimRecord record : currentRecords) {
            String workName = chooseFirstNonBlank(record.animeName, "");
            if (workName.isEmpty()
                    || FILTER_ALL.equals(workName)
                    || FILTER_ANIME.equals(workName)
                    || FILTER_DOMESTIC.equals(workName)) {
                continue;
            }
            Integer existing = workCounts.get(workName);
            workCounts.put(workName, existing == null ? 1 : existing + 1);
        }

        List<Map.Entry<String, Integer>> rankedWorks = new ArrayList<>(workCounts.entrySet());
        Collections.sort(rankedWorks, (left, right) -> Integer.compare(right.getValue(), left.getValue()));

        int added = 0;
        for (Map.Entry<String, Integer> entry : rankedWorks) {
            if (added >= MAX_WORK_CHIPS) {
                break;
            }
            labels.add(entry.getKey());
            added++;
        }

        if (!labels.contains(activeFilter)) {
            boolean matchesExistingWork = false;
            for (String workName : workCounts.keySet()) {
                if (workName.equalsIgnoreCase(activeFilter)) {
                    matchesExistingWork = true;
                    break;
                }
            }
            if (matchesExistingWork) {
                labels.add(activeFilter);
            } else {
                activeFilter = FILTER_ALL;
            }
        }
        return labels;
    }

    private void rebuildFilterChips() {
        if (layoutDiaryFilterChips == null) {
            return;
        }
        List<String> labels = buildFilterChipLabels();
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        layoutDiaryFilterChips.removeAllViews();

        int horizontalPad = dp(14);
        int verticalPad = dp(7);
        int chipGap = dp(8);
        int minHeight = dp(36);
        int maxChipWidth = dp(168);
        int strokeWidth = Math.max(1, dp(1));

        for (int i = 0; i < labels.size(); i++) {
            final String label = labels.get(i);
            boolean selected = label.equals(activeFilter);

            TextView chip = new TextView(this);
            chip.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            chip.setText(label);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setMaxWidth(maxChipWidth);
            chip.setGravity(Gravity.CENTER);
            chip.setIncludeFontPadding(false);
            chip.setMinHeight(minHeight);
            chip.setPadding(horizontalPad, verticalPad, horizontalPad, verticalPad);
            chip.setTextSize(12.5f);
            chip.setTypeface(chip.getTypeface(), Typeface.BOLD);

            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setShape(GradientDrawable.RECTANGLE);
            pillBg.setCornerRadius(dp(999));
            if (selected) {
                pillBg.setColor(palette.primaryButtonBg);
                chip.setTextColor(palette.primaryButtonFg);
            } else {
                pillBg.setColor(palette.isDark ? palette.surfaceElevated : palette.surface);
                pillBg.setStroke(strokeWidth, palette.stroke);
                chip.setTextColor(palette.textSecondary);
            }
            chip.setBackground(pillBg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i < labels.size() - 1) {
                lp.setMarginEnd(chipGap);
            }
            chip.setLayoutParams(lp);

            UiMotionHelper.attachSpringPress(chip);
            chip.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                if (!label.equals(activeFilter)) {
                    activeFilter = label;
                    passportManualOverrideInCompact = false;
                    rebuildFilterChips();
                    renderFilteredRecords();
                }
            });
            layoutDiaryFilterChips.addView(chip);
        }
    }

    private void rebuildMonthChips() {
        if (layoutDiaryMonthChips == null || hsvDiaryMonthChips == null) {
            return;
        }
        List<PilgrimTimelineHelper.MonthBucket> buckets =
                PilgrimTimelineHelper.buildMonthBuckets(currentRecords);
        layoutDiaryMonthChips.removeAllViews();
        if (buckets.isEmpty()) {
            activeMonthKey = PilgrimTimelineHelper.ALL_MONTHS_KEY;
            hsvDiaryMonthChips.setVisibility(View.GONE);
            return;
        }

        boolean foundActiveMonth = PilgrimTimelineHelper.ALL_MONTHS_KEY.equals(activeMonthKey);
        if (!foundActiveMonth) {
            for (PilgrimTimelineHelper.MonthBucket bucket : buckets) {
                if (bucket != null && bucket.monthKey.equals(activeMonthKey)) {
                    foundActiveMonth = true;
                    break;
                }
            }
        }
        if (!foundActiveMonth) {
            activeMonthKey = PilgrimTimelineHelper.ALL_MONTHS_KEY;
        }

        hsvDiaryMonthChips.setVisibility(View.VISIBLE);
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);

        List<String> keys = new ArrayList<>(buckets.size() + 1);
        List<String> labels = new ArrayList<>(buckets.size() + 1);
        keys.add(PilgrimTimelineHelper.ALL_MONTHS_KEY);
        labels.add("全部时间");
        for (PilgrimTimelineHelper.MonthBucket bucket : buckets) {
            if (bucket == null) {
                continue;
            }
            keys.add(bucket.monthKey);
            labels.add(bucket.chipLabel);
        }

        int horizontalPad = dp(14);
        int verticalPad = dp(7);
        int chipGap = dp(8);
        int minHeight = dp(36);
        int maxChipWidth = dp(168);
        int strokeWidth = Math.max(1, dp(1));

        for (int i = 0; i < keys.size(); i++) {
            final String monthKey = keys.get(i);
            final String label = labels.get(i);
            boolean selected = monthKey.equals(activeMonthKey);

            TextView chip = new TextView(this);
            chip.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            chip.setText(label);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setMaxWidth(maxChipWidth);
            chip.setGravity(Gravity.CENTER);
            chip.setIncludeFontPadding(false);
            chip.setMinHeight(minHeight);
            chip.setPadding(horizontalPad, verticalPad, horizontalPad, verticalPad);
            chip.setTextSize(12.5f);
            chip.setTypeface(chip.getTypeface(), Typeface.BOLD);

            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setShape(GradientDrawable.RECTANGLE);
            pillBg.setCornerRadius(dp(999));
            if (selected) {
                pillBg.setColor(palette.primaryButtonBg);
                chip.setTextColor(palette.primaryButtonFg);
            } else {
                pillBg.setColor(palette.isDark ? palette.surfaceElevated : palette.surface);
                pillBg.setStroke(strokeWidth, palette.stroke);
                chip.setTextColor(palette.textSecondary);
            }
            chip.setBackground(pillBg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i < keys.size() - 1) {
                lp.setMarginEnd(chipGap);
            }
            chip.setLayoutParams(lp);

            UiMotionHelper.attachSpringPress(chip);
            chip.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                String nextKey = (monthKey.equals(activeMonthKey)
                        && !PilgrimTimelineHelper.ALL_MONTHS_KEY.equals(monthKey))
                        ? PilgrimTimelineHelper.ALL_MONTHS_KEY
                        : monthKey;
                if (!nextKey.equals(activeMonthKey)) {
                    activeMonthKey = nextKey;
                    passportManualOverrideInCompact = false;
                    rebuildMonthChips();
                    renderFilteredRecords();
                }
            });
            layoutDiaryMonthChips.addView(chip);
        }
    }

    private boolean hasActiveMonthFilter() {
        return !isBlank(activeMonthKey)
                && !PilgrimTimelineHelper.ALL_MONTHS_KEY.equals(activeMonthKey);
    }

    private boolean isDomesticRecord(PilgrimRecord record) {
        return PilgrimPassportHelper.isDomesticRecord(record);
    }

    private boolean matchesActiveFilter(PilgrimRecord record) {
        if (FILTER_ALL.equals(activeFilter)) {
            return true;
        }
        if (FILTER_ANIME.equals(activeFilter)) {
            return !isDomesticRecord(record);
        }
        if (FILTER_DOMESTIC.equals(activeFilter)) {
            return isDomesticRecord(record);
        }
        return activeFilter.equalsIgnoreCase(chooseFirstNonBlank(record.animeName, ""));
    }

    private void renderFilteredRecords() {
        clearDiaryRecordImages();
        layoutDiaryRecords.removeAllViews();
        String query = etDiarySearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        boolean hasFilter = !FILTER_ALL.equals(activeFilter) || hasActiveMonthFilter();
        boolean hasActiveConstraint = !query.isEmpty() || hasFilter;
        btnDiaryClearSearch.setVisibility(hasActiveConstraint ? View.VISIBLE : View.GONE);
        if (!query.isEmpty() && hasFilter) {
            btnDiaryClearSearch.setText("清空搜索与筛选");
        } else if (hasFilter) {
            btnDiaryClearSearch.setText("清空筛选");
        } else {
            btnDiaryClearSearch.setText("清空搜索");
        }

        List<PilgrimRecord> records = new ArrayList<>();
        for (PilgrimRecord record : currentRecords) {
            String searchable = (chooseFirstNonBlank(record.animeName, "") + " "
                    + chooseFirstNonBlank(record.locationName, "")).toLowerCase(Locale.ROOT);
            boolean matchesQuery = query.isEmpty() || searchable.contains(query);
            if (matchesQuery
                    && matchesActiveFilter(record)
                    && PilgrimTimelineHelper.matchesMonth(record, activeMonthKey)) {
                records.add(record);
            }
        }
        activeFilteredRecords.clear();
        activeFilteredRecords.addAll(records);
        tvDiaryCount.setText(!hasActiveConstraint
                ? "共 " + currentRecords.size() + " 篇日记"
                : "找到 " + records.size() + " / " + currentRecords.size() + " 篇");
        if (tvDiaryWorkStats != null) {
            java.util.Set<String> works = new java.util.HashSet<>();
            for (PilgrimRecord r : currentRecords) {
                String w = chooseFirstNonBlank(r.animeName, r.locationName, "");
                if (!w.isEmpty()) works.add(w);
            }
            if (!works.isEmpty()) {
                tvDiaryWorkStats.setText("✦ 已点亮 " + works.size() + " 部作品 / 地点");
                tvDiaryWorkStats.setVisibility(View.VISIBLE);
            } else {
                tvDiaryWorkStats.setVisibility(View.GONE);
            }
        }
        if (!currentRecords.isEmpty() && records.isEmpty()) {
            topologyGeneration++;
            activeDiaryTopologyModel = null;
            renderEmptyState(
                    "✦ 暂无匹配",
                    "没有找到匹配的日记",
                    "可以换个关键词试试，或一键清空当前搜索与筛选条件。",
                    "清空筛选并查看全部"
            );
            return;
        }
        if (records.isEmpty()) {
            topologyGeneration++;
            activeDiaryTopologyModel = null;
            renderEmptyState(
                    "✦ 巡礼手帐",
                    "还没有巡礼记录",
                    "去首页拍摄或选择一张风景图，保存你的第一张圣地巡礼票根吧。",
                    "去首页识图"
            );
            return;
        }

        cardDiaryEmpty.setVisibility(View.GONE);
        scrollDiaryContent.setVisibility(View.VISIBLE);
        updatePassportCard(hasActiveConstraint);
        updateDiaryTopologyCard(records);
        LayoutInflater inflater = LayoutInflater.from(this);
        if (isGridMode) {
            int gap = dp(10);
            for (int i = 0; i < records.size(); i += 2) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                rowLp.bottomMargin = gap;
                row.setLayoutParams(rowLp);

                View leftCard = createGridRecordCard(inflater, row, records.get(i));
                LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                leftLp.setMarginEnd(gap / 2);
                row.addView(leftCard, leftLp);

                if (i + 1 < records.size()) {
                    View rightCard = createGridRecordCard(inflater, row, records.get(i + 1));
                    LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    rightLp.setMarginStart(gap / 2);
                    row.addView(rightCard, rightLp);
                } else {
                    View spacer = new View(this);
                    LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, 1, 1f);
                    spLp.setMarginStart(gap / 2);
                    row.addView(spacer, spLp);
                }
                layoutDiaryRecords.addView(row);
            }
        } else {
            for (PilgrimRecord record : records) {
                View itemView = inflater.inflate(R.layout.item_pilgrim_record, layoutDiaryRecords, false);
                bindRecordView(itemView, record);
                layoutDiaryRecords.addView(itemView);
            }
        }
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainDiary));
        styleDiarySearchIcon();
        AppThemeStyler.Palette resolvedPalette = AppThemeStyler.resolvePalette(this);
        stylePassportCardChrome(resolvedPalette);
        styleDiaryTopologyCardChrome(resolvedPalette);
    }

    private boolean isCompactPassportContext() {
        String query = etDiarySearch != null ? etDiarySearch.getText().toString().trim() : "";
        boolean hasConstraint = !query.isEmpty()
                || !FILTER_ALL.equals(activeFilter)
                || hasActiveMonthFilter();
        return hasConstraint || isGridMode;
    }

    private void togglePassportExpanded() {
        boolean nextExpanded = !passportExpanded;
        if (isCompactPassportContext()) {
            passportManualOverrideInCompact = nextExpanded;
        } else {
            passportPrefExpanded = nextExpanded;
            getSharedPreferences(TourManagementBackendConfig.PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putBoolean(PREF_PASSPORT_EXPANDED, passportPrefExpanded)
                    .apply();
        }
        applyPassportExpandedState(nextExpanded, true);
    }

    private void updatePassportCard(boolean hasActiveConstraint) {
        if (cardDiaryPassport == null) {
            return;
        }
        PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(currentRecords);
        if (stats.isEmpty()) {
            cardDiaryPassport.setVisibility(View.GONE);
            return;
        }
        cardDiaryPassport.setVisibility(View.VISIBLE);

        if (tvPassportCompactSummary != null) {
            tvPassportCompactSummary.setText(
                    stats.totalCheckIns + " 打卡 · "
                            + stats.uniqueWorksCount + " 作品 · "
                            + stats.uniqueLocationsCount + " 地点"
            );
        }
        updateAchievementGalleryButton();
        if (tvPassportTotalCount != null) {
            tvPassportTotalCount.setText(String.valueOf(stats.totalCheckIns));
        }
        if (tvPassportWorksCount != null) {
            tvPassportWorksCount.setText(String.valueOf(stats.uniqueWorksCount));
        }
        if (tvPassportLocationsCount != null) {
            tvPassportLocationsCount.setText(String.valueOf(stats.uniqueLocationsCount));
        }
        if (tvPassportBreakdown != null) {
            tvPassportBreakdown.setText(
                    "动漫巡礼 " + stats.animeCount + " · 国内旅行 " + stats.domesticCount
            );
        }
        if (tvPassportLatestMeta != null) {
            if (!stats.latestDateLabel.isEmpty()) {
                tvPassportLatestMeta.setText("最近 " + stats.latestDateLabel);
                tvPassportLatestMeta.setVisibility(View.VISIBLE);
            } else if (!stats.latestTitle.isEmpty()) {
                tvPassportLatestMeta.setText("最近 · " + stats.latestTitle);
                tvPassportLatestMeta.setVisibility(View.VISIBLE);
            } else {
                tvPassportLatestMeta.setVisibility(View.GONE);
            }
        }

        boolean compactContext = hasActiveConstraint || isGridMode;
        boolean desiredExpanded = compactContext ? passportManualOverrideInCompact : passportPrefExpanded;
        applyPassportExpandedState(desiredExpanded, false);

        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        rebuildPassportWorkStamps(stats, palette);
        stylePassportCardChrome(palette);
    }

    private void applyPassportExpandedState(boolean expanded, boolean animate) {
        passportExpanded = expanded;
        if (tvPassportToggleLabel != null) {
            tvPassportToggleLabel.setText(expanded ? "收起" : "展开");
        }
        if (ivPassportChevron != null) {
            ivPassportChevron.animate().cancel();
            float targetRotation = expanded ? 180f : 0f;
            if (animate) {
                ivPassportChevron.animate()
                        .rotation(targetRotation)
                        .setDuration(240L)
                        .setInterpolator(new OvershootInterpolator(1.35f))
                        .start();
            } else {
                ivPassportChevron.setRotation(targetRotation);
            }
        }
        if (layoutPassportBody != null) {
            layoutPassportBody.animate().cancel();
            if (expanded) {
                layoutPassportBody.setVisibility(View.VISIBLE);
                if (animate) {
                    UiMotionHelper.softFadeSlideIn(layoutPassportBody, dp(6));
                } else {
                    layoutPassportBody.setAlpha(1f);
                    layoutPassportBody.setTranslationY(0f);
                }
            } else {
                layoutPassportBody.setVisibility(View.GONE);
            }
        }
    }

    private void rebuildPassportWorkStamps(
            PilgrimPassportHelper.PassportStats stats,
            AppThemeStyler.Palette palette
    ) {
        if (layoutPassportWorkStamps == null || hsvPassportWorkStamps == null) {
            return;
        }
        layoutPassportWorkStamps.removeAllViews();
        if (stats.topWorks.isEmpty()) {
            hsvPassportWorkStamps.setVisibility(View.GONE);
            return;
        }
        hsvPassportWorkStamps.setVisibility(View.VISIBLE);

        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        int chipGap = dp(8);
        int strokeWidth = Math.max(1, dp(1));
        int barHeight = Math.max(2, dp(3));

        for (int i = 0; i < stats.topWorks.size(); i++) {
            final PilgrimPassportHelper.WorkStamp stamp = stats.topWorks.get(i);
            boolean selected = stamp.workName.equalsIgnoreCase(activeFilter);

            LinearLayout chip = new LinearLayout(this);
            chip.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            chip.setOrientation(LinearLayout.VERTICAL);
            chip.setMinimumHeight(dp(36));
            chip.setPadding(dp(11), dp(6), dp(11), dp(6));

            GradientDrawable chipBg = new GradientDrawable();
            chipBg.setShape(GradientDrawable.RECTANGLE);
            chipBg.setCornerRadius(dp(12));
            if (selected) {
                chipBg.setColor(palette.primaryButtonBg);
            } else {
                chipBg.setColor(palette.surfaceElevated);
                chipBg.setStroke(strokeWidth, palette.stroke);
            }
            chip.setBackground(chipBg);

            TextView tvStamp = new TextView(this);
            tvStamp.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvStamp.setText("《" + stamp.workName + "》×" + stamp.count);
            tvStamp.setSingleLine(true);
            tvStamp.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            tvStamp.setMaxWidth(dp(186));
            tvStamp.setIncludeFontPadding(false);
            tvStamp.setTextSize(12f);
            tvStamp.setTypeface(tvStamp.getTypeface(), Typeface.BOLD);
            tvStamp.setTextColor(selected ? palette.primaryButtonFg : palette.textPrimary);
            chip.addView(tvStamp);

            LinearLayout progressTrack = new LinearLayout(this);
            progressTrack.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            progressTrack.setOrientation(LinearLayout.HORIZONTAL);
            GradientDrawable trackBg = new GradientDrawable();
            trackBg.setCornerRadius(dp(99));
            trackBg.setColor(selected
                    ? withAlpha(palette.primaryButtonFg, 70)
                    : withAlpha(palette.stroke, palette.isDark ? 140 : 180));
            progressTrack.setBackground(trackBg);
            LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    barHeight
            );
            trackLp.topMargin = dp(4);

            float fillWeight = Math.max(0.18f, Math.min(1.0f, stamp.progressRatio));
            View fillView = new View(this);
            fillView.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            GradientDrawable fillBg = new GradientDrawable();
            fillBg.setCornerRadius(dp(99));
            fillBg.setColor(selected ? palette.primaryButtonFg : readableAccent);
            fillView.setBackground(fillBg);
            progressTrack.addView(fillView, new LinearLayout.LayoutParams(0, barHeight, fillWeight));

            float remainWeight = Math.max(0f, 1.0f - fillWeight);
            if (remainWeight > 0.001f) {
                View remainView = new View(this);
                remainView.setTag(AppThemeStyler.TAG_KEEP_STYLE);
                progressTrack.addView(remainView, new LinearLayout.LayoutParams(0, barHeight, remainWeight));
            }
            chip.addView(progressTrack, trackLp);

            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i < stats.topWorks.size() - 1) {
                chipLp.setMarginEnd(chipGap);
            }
            chip.setLayoutParams(chipLp);

            UiMotionHelper.attachSpringPress(chip);
            chip.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                if (stamp.workName.equalsIgnoreCase(activeFilter)) {
                    activeFilter = FILTER_ALL;
                } else {
                    activeFilter = stamp.workName;
                }
                passportManualOverrideInCompact = false;
                rebuildFilterChips();
                renderFilteredRecords();
            });
            layoutPassportWorkStamps.addView(chip);
        }
    }

    private void stylePassportCardChrome(AppThemeStyler.Palette palette) {
        if (cardDiaryPassport == null || cardDiaryPassport.getVisibility() != View.VISIBLE) {
            return;
        }
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        if (ivPassportEmblem != null) {
            ImageViewCompat.setImageTintList(ivPassportEmblem, ColorStateList.valueOf(readableAccent));
        }
        if (ivPassportChevron != null) {
            ImageViewCompat.setImageTintList(ivPassportChevron, ColorStateList.valueOf(palette.textSecondary));
        }
        if (tvPassportTitle != null) {
            tvPassportTitle.setTextColor(palette.textPrimary);
        }
        if (tvPassportCompactSummary != null) {
            tvPassportCompactSummary.setTextColor(palette.textSecondary);
        }
        if (tvPassportToggleLabel != null) {
            tvPassportToggleLabel.setTextColor(palette.textSecondary);
        }
        if (tvPassportBreakdown != null) {
            tvPassportBreakdown.setTextColor(palette.textSecondary);
        }
        if (tvPassportLatestMeta != null) {
            tvPassportLatestMeta.setTextColor(palette.textSecondary);
        }
        if (btnDiaryAchievementGallery != null) {
            btnDiaryAchievementGallery.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btnDiaryAchievementGallery.setTextColor(readableAccent);
            btnDiaryAchievementGallery.setStrokeWidth(Math.max(1, dp(1)));
            btnDiaryAchievementGallery.setStrokeColor(ColorStateList.valueOf(palette.stroke));
            btnDiaryAchievementGallery.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));
        }
        if (btnDiaryRecap != null) {
            btnDiaryRecap.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btnDiaryRecap.setTextColor(readableAccent);
            btnDiaryRecap.setStrokeWidth(Math.max(1, dp(1)));
            btnDiaryRecap.setStrokeColor(ColorStateList.valueOf(palette.stroke));
            btnDiaryRecap.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));
        }
        stylePassportKpiTile(layoutPassportKpiTotal, tvPassportTotalCount, tvPassportTotalLabel, palette, readableAccent);
        stylePassportKpiTile(layoutPassportKpiWorks, tvPassportWorksCount, tvPassportWorksLabel, palette, readableAccent);
        stylePassportKpiTile(layoutPassportKpiLocations, tvPassportLocationsCount, tvPassportLocationsLabel, palette, readableAccent);
    }

    private void updateDiaryTopologyCard(List<PilgrimRecord> filteredRecords) {
        if (cardDiaryTopology == null) {
            return;
        }
        if (filteredRecords == null || filteredRecords.isEmpty()) {
            topologyGeneration++;
            activeDiaryTopologyModel = null;
            cardDiaryTopology.setVisibility(View.GONE);
            return;
        }

        final int generation = ++topologyGeneration;
        List<PilgrimRecord> chronological = sortChronologicalOldestFirst(filteredRecords);
        RouteTopologyHelper.TopologyModel initialModel = buildTopologyModelFromChronological(chronological);
        cardDiaryTopology.setVisibility(View.VISIBLE);
        applyDiaryTopologyExpandedState(diaryTopologyExpanded, false);
        bindDiaryTopologyModel(initialModel, true);

        final List<String> uncachedUris = new ArrayList<>();
        for (PilgrimRecord rec : chronological) {
            if (rec == null || isBlank(rec.localImageUri)) {
                continue;
            }
            String uriStr = rec.localImageUri.trim();
            if (!exifGpsCache.containsKey(uriStr) && !uncachedUris.contains(uriStr)) {
                uncachedUris.add(uriStr);
            }
        }
        if (uncachedUris.isEmpty() || backgroundExecutor.isShutdown()) {
            return;
        }

        final android.content.Context appContext = getApplicationContext();
        final List<PilgrimRecord> snapshotChronological = new ArrayList<>(chronological);
        try {
            backgroundExecutor.execute(() -> {
                boolean foundNewCoords = false;
                for (String uriStr : uncachedUris) {
                    if (generation != topologyGeneration) {
                        return;
                    }
                    PhotoExifMetadataHelper.ExifPhotoInfo info;
                    try {
                        info = PhotoExifMetadataHelper.extractFromUri(appContext, Uri.parse(uriStr));
                    } catch (Throwable ignored) {
                        info = PhotoExifMetadataHelper.ExifPhotoInfo.empty();
                    }
                    exifGpsCache.put(uriStr, info);
                    if (info.isValid()) {
                        foundNewCoords = true;
                    }
                }
                if (!foundNewCoords || generation != topologyGeneration) {
                    return;
                }
                final RouteTopologyHelper.TopologyModel enrichedModel =
                        buildTopologyModelFromChronological(snapshotChronological);
                runSafelyOnUiThread(() -> {
                    if (generation != topologyGeneration) {
                        return;
                    }
                    bindDiaryTopologyModel(enrichedModel, false);
                });
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // Executor already shut down during activity teardown
        }
    }

    private List<PilgrimRecord> sortChronologicalOldestFirst(List<PilgrimRecord> source) {
        List<PilgrimRecord> chronological = new ArrayList<>();
        if (source != null) {
            for (PilgrimRecord item : source) {
                if (item != null) {
                    chronological.add(item);
                }
            }
        }
        Collections.reverse(chronological);
        Collections.sort(chronological, (left, right) -> Long.compare(left.timestamp, right.timestamp));
        return chronological;
    }

    private RouteTopologyHelper.TopologyModel buildDiaryTopologyModelFromCache(List<PilgrimRecord> source) {
        return buildTopologyModelFromChronological(sortChronologicalOldestFirst(source));
    }

    private RouteTopologyHelper.TopologyModel buildTopologyModelFromChronological(
            List<PilgrimRecord> chronological
    ) {
        List<RouteTopologyHelper.TopologyStop> stops = new ArrayList<>(chronological.size());
        for (int i = 0; i < chronological.size(); i++) {
            PilgrimRecord rec = chronological.get(i);
            String id = rec.id != 0 ? ("rec:" + rec.id) : ("idx:" + i);
            String locLabel = chooseFirstNonBlank(rec.locationName, rec.animeName, "打卡点位");
            String workSublabel = chooseFirstNonBlank(rec.animeName, "");
            boolean hasCoords = false;
            double lat = Double.NaN;
            double lng = Double.NaN;
            if (!isBlank(rec.localImageUri)) {
                PhotoExifMetadataHelper.ExifPhotoInfo cached = exifGpsCache.get(rec.localImageUri.trim());
                if (cached != null && cached.isValid()) {
                    hasCoords = true;
                    lat = cached.latitude;
                    lng = cached.longitude;
                }
            }
            stops.add(new RouteTopologyHelper.TopologyStop(
                    id,
                    locLabel,
                    workSublabel,
                    lat,
                    lng,
                    hasCoords,
                    true,
                    rec.timestamp
            ));
        }
        return RouteTopologyHelper.buildModel(stops);
    }

    private void bindDiaryTopologyModel(
            RouteTopologyHelper.TopologyModel model,
            boolean resetSelection
    ) {
        activeDiaryTopologyModel = model;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        if (tvDiaryTopologySummary != null) {
            String summary = (model != null && !isBlank(model.spanBadgeText))
                    ? model.spanBadgeText
                    : ("共 " + activeFilteredRecords.size() + " 站");
            tvDiaryTopologySummary.setText(summary);
        }
        if (viewDiaryTopologyCanvas != null) {
            viewDiaryTopologyCanvas.setTopologyModel(model, palette);
            if (resetSelection) {
                viewDiaryTopologyCanvas.setSelectedNodeIndex(-1);
            }
        }
        if (resetSelection && tvDiaryTopologySelectedHint != null) {
            tvDiaryTopologySelectedHint.setText("轻触节点查看打卡点位");
        }
    }

    private void applyDiaryTopologyExpandedState(boolean expanded, boolean animate) {
        diaryTopologyExpanded = expanded;
        if (ivDiaryTopologyChevron != null) {
            ivDiaryTopologyChevron.animate().cancel();
            float targetRotation = expanded ? 180f : 0f;
            if (animate) {
                ivDiaryTopologyChevron.animate()
                        .rotation(targetRotation)
                        .setDuration(240L)
                        .setInterpolator(new OvershootInterpolator(1.35f))
                        .start();
            } else {
                ivDiaryTopologyChevron.setRotation(targetRotation);
            }
        }
        if (layoutDiaryTopologyBody != null) {
            layoutDiaryTopologyBody.animate().cancel();
            if (expanded) {
                layoutDiaryTopologyBody.setVisibility(View.VISIBLE);
                if (animate) {
                    UiMotionHelper.softFadeSlideIn(layoutDiaryTopologyBody, dp(6));
                } else {
                    layoutDiaryTopologyBody.setAlpha(1f);
                    layoutDiaryTopologyBody.setTranslationY(0f);
                }
            } else {
                layoutDiaryTopologyBody.setVisibility(View.GONE);
            }
        }
    }

    private void styleDiaryTopologyCardChrome(AppThemeStyler.Palette palette) {
        if (cardDiaryTopology == null || cardDiaryTopology.getVisibility() != View.VISIBLE) {
            return;
        }
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        if (ivDiaryTopologyIcon != null) {
            ImageViewCompat.setImageTintList(ivDiaryTopologyIcon, ColorStateList.valueOf(readableAccent));
        }
        if (ivDiaryTopologyChevron != null) {
            ImageViewCompat.setImageTintList(ivDiaryTopologyChevron, ColorStateList.valueOf(palette.textSecondary));
        }
        if (tvDiaryTopologyTitle != null) {
            tvDiaryTopologyTitle.setTextColor(palette.textPrimary);
        }
        if (tvDiaryTopologySummary != null) {
            tvDiaryTopologySummary.setTextColor(palette.textSecondary);
        }
        if (tvDiaryTopologySelectedHint != null) {
            tvDiaryTopologySelectedHint.setTextColor(palette.textSecondary);
        }
        if (viewDiaryTopologyCanvas != null && activeDiaryTopologyModel != null) {
            viewDiaryTopologyCanvas.setTopologyModel(activeDiaryTopologyModel, palette);
        }
    }

    private void stylePassportKpiTile(
            View container,
            TextView countView,
            TextView labelView,
            AppThemeStyler.Palette palette,
            int readableAccent
    ) {
        if (container != null) {
            GradientDrawable tileBg = new GradientDrawable();
            tileBg.setShape(GradientDrawable.RECTANGLE);
            tileBg.setCornerRadius(dp(12));
            tileBg.setColor(palette.surfaceElevated);
            container.setBackground(tileBg);
        }
        if (countView != null) {
            countView.setTextColor(readableAccent);
        }
        if (labelView != null) {
            labelView.setTextColor(palette.textSecondary);
        }
    }

    private View createGridRecordCard(LayoutInflater inflater, LinearLayout parent, PilgrimRecord record) {
        View card = inflater.inflate(R.layout.item_pilgrim_grid, parent, false);
        ShapeableImageView ivPhoto = card.findViewById(R.id.ivGridPhoto);
        TextView tvModeBadge = card.findViewById(R.id.tvGridModeBadge);
        TextView tvMetaBadge = card.findViewById(R.id.tvGridMetaBadge);
        TextView tvTitle = card.findViewById(R.id.tvGridTitle);
        TextView tvLocation = card.findViewById(R.id.tvGridLocation);
        TextView tvDate = card.findViewById(R.id.tvGridDate);
        boolean domestic = isDomesticRecord(record);
        if (tvModeBadge != null) {
            tvModeBadge.setText(domestic ? "✦ 国内" : "✦ 动漫");
            tvModeBadge.setBackgroundResource(domestic
                    ? R.drawable.bg_diary_badge_domestic
                    : R.drawable.bg_diary_badge_anime);
        }
        if (tvMetaBadge != null) {
            double[] coords = resolveRecordCoordinates(record, false);
            String metaBadge = coords != null
                    ? PilgrimDiaryRecapHelper.resolveGridMetaBadge(record, coords[0], coords[1])
                    : PilgrimDiaryRecapHelper.resolveGridMetaBadge(record);
            if (!isBlank(metaBadge)) {
                tvMetaBadge.setText(metaBadge);
                tvMetaBadge.setTextColor(Color.WHITE);
                tvMetaBadge.setTextSize(9.5f);
                tvMetaBadge.setTypeface(null, Typeface.BOLD);
                GradientDrawable metaBg = new GradientDrawable();
                metaBg.setShape(GradientDrawable.RECTANGLE);
                metaBg.setCornerRadius(dp(999));
                metaBg.setColor(Color.parseColor("#B8111827"));
                metaBg.setStroke(Math.max(1, dp(1)), Color.parseColor("#38FFFFFF"));
                tvMetaBadge.setBackground(metaBg);
                tvMetaBadge.setVisibility(View.VISIBLE);
            } else {
                tvMetaBadge.setVisibility(View.GONE);
            }
        }
        tvTitle.setText(chooseFirstNonBlank(record.animeName, record.locationName, "未命名记录"));
        tvLocation.setText(chooseFirstNonBlank(record.locationName, "地点待补充"));
        if (tvDate != null) {
            String shortDate = record.timestamp > 0L ? formatShortDate(record.timestamp) : "";
            if (!isBlank(shortDate)) {
                tvDate.setText(shortDate);
                tvDate.setVisibility(View.VISIBLE);
            } else {
                tvDate.setVisibility(View.GONE);
            }
        }
        bindRecordImage(ivPhoto, record);
        if (ivPhoto.getVisibility() != View.VISIBLE) {
            ivPhoto.setVisibility(View.VISIBLE);
            ivPhoto.setImageResource(R.drawable.illustration_journey_anime);
            ivPhoto.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }
        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(v -> showRecordDetail(record));
        return card;
    }

    private void bindRecordView(View itemView, PilgrimRecord record) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        View layoutRecordCover = itemView.findViewById(R.id.layoutRecordCover);
        ShapeableImageView ivRecordPhoto = itemView.findViewById(R.id.ivRecordPhoto);
        TextView tvRecordCoverModeBadge = itemView.findViewById(R.id.tvRecordCoverModeBadge);
        TextView tvRecordCoverDate = itemView.findViewById(R.id.tvRecordCoverDate);
        TextView tvRecordCoverLocation = itemView.findViewById(R.id.tvRecordCoverLocation);
        View layoutRecordInlineHeader = itemView.findViewById(R.id.layoutRecordInlineHeader);
        TextView tvRecordInlineModeBadge = itemView.findViewById(R.id.tvRecordInlineModeBadge);
        TextView tvRecordInlineDate = itemView.findViewById(R.id.tvRecordInlineDate);
        View viewRecordTicketDivider = itemView.findViewById(R.id.viewRecordTicketDivider);
        View viewRecordNotchLeft = itemView.findViewById(R.id.viewRecordNotchLeft);
        View viewRecordNotchRight = itemView.findViewById(R.id.viewRecordNotchRight);
        TextView tvRecordAnimeTitle = itemView.findViewById(R.id.tvRecordAnimeTitle);
        TextView tvRecordLocation = itemView.findViewById(R.id.tvRecordLocation);
        TextView tvRecordTime = itemView.findViewById(R.id.tvRecordTime);
        TextView tvRecordDescription = itemView.findViewById(R.id.tvRecordDescription);
        MaterialButton btnRecordDetail = itemView.findViewById(R.id.btnRecordDetail);
        MaterialButton btnRecordQuickShare = itemView.findViewById(R.id.btnRecordQuickShare);
        MaterialButton btnDeleteRecord = itemView.findViewById(R.id.btnDeleteRecord);

        boolean domestic = isDomesticRecord(record);
        String modeLabel = domestic ? "✦ 国内旅行" : "✦ 动漫巡礼";
        int modeBadgeRes = domestic
                ? R.drawable.bg_diary_badge_domestic
                : R.drawable.bg_diary_badge_anime;
        String locationText = chooseFirstNonBlank(record.locationName, "地点待补充");
        String shortDate = formatShortDate(record.timestamp);

        tvRecordAnimeTitle.setText(chooseFirstNonBlank(record.animeName, record.locationName, "未命名记录"));
        tvRecordLocation.setText(locationText);
        TextViewCompat.setCompoundDrawableTintList(
                tvRecordLocation,
                ColorStateList.valueOf(palette.primary)
        );
        tvRecordTime.setText(formatTimestamp(record.timestamp));
        tvRecordDescription.setText(chooseFirstNonBlank(
                record.description,
                getString(R.string.diary_record_description_placeholder)
        ));

        bindRecordImage(ivRecordPhoto, record);
        boolean hasImage = ivRecordPhoto.getVisibility() == View.VISIBLE;
        if (hasImage) {
            layoutRecordCover.setVisibility(View.VISIBLE);
            layoutRecordInlineHeader.setVisibility(View.GONE);
            tvRecordCoverModeBadge.setText(modeLabel);
            tvRecordCoverModeBadge.setBackgroundResource(modeBadgeRes);
            tvRecordCoverDate.setText(shortDate);
            tvRecordCoverLocation.setText(locationText);
        } else {
            layoutRecordCover.setVisibility(View.GONE);
            layoutRecordInlineHeader.setVisibility(View.VISIBLE);
            tvRecordInlineModeBadge.setText(modeLabel);
            tvRecordInlineModeBadge.setBackgroundResource(modeBadgeRes);
            tvRecordInlineDate.setText(shortDate);
        }

        int notchColor = palette.isDark
                ? Color.parseColor("#0E1324")
                : palette.placeholderBg;
        ColorStateList notchTint = ColorStateList.valueOf(notchColor);
        ViewCompat.setBackgroundTintList(viewRecordNotchLeft, notchTint);
        ViewCompat.setBackgroundTintList(viewRecordNotchRight, notchTint);
        if (viewRecordTicketDivider != null) {
            viewRecordTicketDivider.setAlpha(palette.isDark ? 0.35f : 0.9f);
        }

        itemView.setOnClickListener(view -> showRecordDetail(record));
        UiMotionHelper.attachSpringPress(btnRecordDetail);
        btnRecordDetail.setOnClickListener(view -> showRecordDetail(record));
        if (btnRecordQuickShare != null) {
            UiMotionHelper.attachSpringPress(btnRecordQuickShare);
            btnRecordQuickShare.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                shareCommemorativePostcard(record);
            });
        }
        btnDeleteRecord.setOnClickListener(view -> confirmDeleteRecord(record));
    }

    private void showRecordDetail(PilgrimRecord record) {
        BottomSheetDialog sheetDialog = new BottomSheetDialog(this);
        View detailView = LayoutInflater.from(this).inflate(R.layout.dialog_pilgrim_record_detail, null, false);
        View layoutDetailPhotoWrap = detailView.findViewById(R.id.layoutDetailPhotoWrap);
        ShapeableImageView ivDetailPhoto = detailView.findViewById(R.id.ivDetailPhoto);
        TextView tvDetailPhotoZoomPill = detailView.findViewById(R.id.tvDetailPhotoZoomPill);
        TextView tvDetailAnimeTitle = detailView.findViewById(R.id.tvDetailAnimeTitle);
        TextView tvDetailLocation = detailView.findViewById(R.id.tvDetailLocation);
        TextView tvDetailTime = detailView.findViewById(R.id.tvDetailTime);
        TextView tvDetailDescription = detailView.findViewById(R.id.tvDetailDescription);
        MaterialButton btnDetailNavigate = detailView.findViewById(R.id.btnDetailNavigate);
        MaterialButton btnDetailTaxiCard = detailView.findViewById(R.id.btnDetailTaxiCard);
        MaterialButton btnDetailAskAgent = detailView.findViewById(R.id.btnDetailAskAgent);
        MaterialButton btnDetailAudioGuide = detailView.findViewById(R.id.btnDetailAudioGuide);
        TextView tvDetailAudioSpeed = detailView.findViewById(R.id.tvDetailAudioSpeed);
        MaterialButton btnDetailClose = detailView.findViewById(R.id.btnDetailClose);
        MaterialButton btnDetailDelete = detailView.findViewById(R.id.btnDetailDelete);
        MaterialButton btnDetailShareCard = detailView.findViewById(R.id.btnDetailShareCard);
        MaterialButton btnDetailCompareStudio = detailView.findViewById(R.id.btnDetailCompareStudio);

        tvDetailAnimeTitle.setText(chooseFirstNonBlank(record.animeName, record.locationName, "未命名记录"));
        tvDetailLocation.setText(chooseFirstNonBlank(record.locationName, "地点待补充"));
        tvDetailTime.setText(getString(R.string.diary_record_time_prefix) + formatTimestamp(record.timestamp));
        tvDetailDescription.setText(chooseFirstNonBlank(
                record.description,
                getString(R.string.diary_record_description_placeholder)
        ));
        bindRecordImage(ivDetailPhoto, record);
        boolean hasDetailPhoto = ivDetailPhoto.getVisibility() == View.VISIBLE;
        if (layoutDetailPhotoWrap != null) {
            layoutDetailPhotoWrap.setVisibility(hasDetailPhoto ? View.VISIBLE : View.GONE);
        }
        if (hasDetailPhoto) {
            if (tvDetailPhotoZoomPill != null) {
                Drawable[] drawables = tvDetailPhotoZoomPill.getCompoundDrawablesRelative();
                if (drawables[0] != null) {
                    Drawable icon = DrawableCompat.wrap(drawables[0].mutate());
                    int iconSize = dp(13);
                    icon.setBounds(0, 0, iconSize, iconSize);
                    DrawableCompat.setTint(icon, Color.WHITE);
                    tvDetailPhotoZoomPill.setCompoundDrawablesRelative(icon, null, null, null);
                }
                UiMotionHelper.attachSpringPress(tvDetailPhotoZoomPill);
            }
            View.OnClickListener openLightbox = view -> {
                UiMotionHelper.tick(view);
                PilgrimPassportHelper.showPhotoLightbox(PilgrimDiaryActivity.this, record);
            };
            ivDetailPhoto.setOnClickListener(openLightbox);
            if (tvDetailPhotoZoomPill != null) {
                tvDetailPhotoZoomPill.setOnClickListener(openLightbox);
            }
        }

        AppThemeStyler.applyToBottomSheet(this, detailView);
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        tvDetailLocation.setTextColor(readableAccent);
        TextViewCompat.setCompoundDrawableTintList(
                tvDetailLocation,
                ColorStateList.valueOf(readableAccent)
        );
        styleDetailQuickActionButton(btnDetailNavigate, palette, readableAccent);
        styleDetailQuickActionButton(btnDetailTaxiCard, palette, readableAccent);
        styleDetailQuickActionButton(btnDetailAskAgent, palette, readableAccent);
        if (btnDetailShareCard != null) {
            btnDetailShareCard.setTextColor(readableAccent);
            btnDetailShareCard.setIconTint(ColorStateList.valueOf(readableAccent));
        }
        if (btnDetailCompareStudio != null) {
            styleDetailQuickActionButton(btnDetailCompareStudio, palette, readableAccent);
        }

        final String detailAudioKey = "diary_detail_" + (record.id != 0 ? record.id : record.timestamp);
        final String detailSpeechText = buildDetailSpeechText(record);
        activeDetailAudioButton = btnDetailAudioGuide;
        activeDetailAudioSpeed = tvDetailAudioSpeed;
        activeDetailAudioKey = detailAudioKey;
        float initialAudioSpeed = diaryAudioGuidePlayer != null ? diaryAudioGuidePlayer.getCurrentSpeed() : 1.0f;
        boolean initialAudioPlaying = diaryAudioGuidePlayer != null
                && diaryAudioGuidePlayer.isPlaying()
                && detailAudioKey.equals(diaryAudioGuidePlayer.getActiveKey());
        styleDetailAudioGuideControls(
                btnDetailAudioGuide,
                tvDetailAudioSpeed,
                initialAudioPlaying,
                initialAudioSpeed,
                palette
        );
        if (btnDetailAudioGuide != null) {
            UiMotionHelper.attachSpringPress(btnDetailAudioGuide);
            btnDetailAudioGuide.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                getOrCreateDiaryAudioGuidePlayer().toggleSpeak(detailAudioKey, detailSpeechText);
            });
        }
        if (tvDetailAudioSpeed != null) {
            UiMotionHelper.attachSpringPress(tvDetailAudioSpeed);
            tvDetailAudioSpeed.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                float nextSpeed = getOrCreateDiaryAudioGuidePlayer().cycleSpeed();
                tvDetailAudioSpeed.setText(PilgrimAudioGuideHelper.formatSpeedLabel(nextSpeed));
            });
        }

        if (btnDetailNavigate != null) {
            String navTarget = chooseFirstNonBlank(record.locationName, record.animeName, "");
            btnDetailNavigate.setEnabled(!navTarget.isEmpty());
            UiMotionHelper.attachSpringPress(btnDetailNavigate);
            btnDetailNavigate.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openMapNavigation(navTarget);
            });
        }
        if (btnDetailTaxiCard != null) {
            UiMotionHelper.attachSpringPress(btnDetailTaxiCard);
            btnDetailTaxiCard.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                double[] coords = resolveRecordCoordinates(record, false);
                Double lat = coords != null ? coords[0] : null;
                Double lng = coords != null ? coords[1] : null;
                PilgrimTaxiCardHelper.TaxiCardPayload payload = PilgrimTaxiCardHelper.buildPayload(
                        chooseFirstNonBlank(record.locationName, record.animeName, "目的地"),
                        record.locationName,
                        record.animeName,
                        lat,
                        lng
                );
                PilgrimTaxiCardHelper.show(PilgrimDiaryActivity.this, payload);
            });
        }
        if (btnDetailAskAgent != null) {
            UiMotionHelper.attachSpringPress(btnDetailAskAgent);
            btnDetailAskAgent.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                sheetDialog.dismiss();
                openAgentForRecordDetail(record);
            });
        }
        if (btnDetailShareCard != null) {
            UiMotionHelper.attachSpringPress(btnDetailShareCard);
            btnDetailShareCard.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                sheetDialog.dismiss();
                shareCommemorativePostcard(record);
            });
        }
        if (btnDetailCompareStudio != null) {
            UiMotionHelper.attachSpringPress(btnDetailCompareStudio);
            btnDetailCompareStudio.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                sheetDialog.dismiss();
                openCompareStudioForRecord(record);
            });
        }
        btnDetailClose.setOnClickListener(view -> sheetDialog.dismiss());
        btnDetailDelete.setOnClickListener(view -> {
            sheetDialog.dismiss();
            confirmDeleteRecord(record);
        });

        sheetDialog.setContentView(detailView);
        sheetDialog.setOnDismissListener(dialogInterface -> {
            if (diaryAudioGuidePlayer != null) {
                diaryAudioGuidePlayer.stop();
            }
            if (activeDetailAudioButton == btnDetailAudioGuide) {
                activeDetailAudioButton = null;
                activeDetailAudioSpeed = null;
                activeDetailAudioKey = null;
            }
        });
        sheetDialog.setOnShowListener(dialogInterface -> {
            View bottomSheet = sheetDialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });
        sheetDialog.show();
    }

    private void attachAchievementGalleryButton() {
        if (!(layoutPassportHeader instanceof LinearLayout)) {
            return;
        }
        LinearLayout header = (LinearLayout) layoutPassportHeader;
        if (tvPassportTitle != null) {
            tvPassportTitle.setSingleLine(true);
            tvPassportTitle.setEllipsize(TextUtils.TruncateAt.END);
        }
        btnDiaryAchievementGallery = new MaterialButton(this);
        btnDiaryAchievementGallery.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnDiaryAchievementGallery.setContentDescription("巡礼朱印成就馆");
        btnDiaryAchievementGallery.setAllCaps(false);
        btnDiaryAchievementGallery.setSingleLine(true);
        btnDiaryAchievementGallery.setTextSize(11f);
        btnDiaryAchievementGallery.setTypeface(null, Typeface.BOLD);
        btnDiaryAchievementGallery.setInsetTop(0);
        btnDiaryAchievementGallery.setInsetBottom(0);
        btnDiaryAchievementGallery.setMinWidth(0);
        btnDiaryAchievementGallery.setMinimumWidth(0);
        btnDiaryAchievementGallery.setMinHeight(dp(28));
        btnDiaryAchievementGallery.setMinimumHeight(dp(28));
        btnDiaryAchievementGallery.setPadding(dp(8), dp(4), dp(8), dp(4));
        btnDiaryAchievementGallery.setCornerRadius(dp(999));
        btnDiaryAchievementGallery.setElevation(0f);
        btnDiaryAchievementGallery.setStateListAnimator(null);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMarginEnd(dp(5));
        int insertIndex = tvPassportToggleLabel != null ? header.indexOfChild(tvPassportToggleLabel) : -1;
        if (insertIndex >= 0) {
            header.addView(btnDiaryAchievementGallery, insertIndex, lp);
        } else {
            header.addView(btnDiaryAchievementGallery, lp);
        }

        btnDiaryRecap = new MaterialButton(this);
        btnDiaryRecap.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnDiaryRecap.setContentDescription("巡礼足迹回顾");
        btnDiaryRecap.setText("✦ 回顾");
        btnDiaryRecap.setAllCaps(false);
        btnDiaryRecap.setSingleLine(true);
        btnDiaryRecap.setTextSize(11f);
        btnDiaryRecap.setTypeface(null, Typeface.BOLD);
        btnDiaryRecap.setInsetTop(0);
        btnDiaryRecap.setInsetBottom(0);
        btnDiaryRecap.setMinWidth(0);
        btnDiaryRecap.setMinimumWidth(0);
        btnDiaryRecap.setMinHeight(dp(28));
        btnDiaryRecap.setMinimumHeight(dp(28));
        btnDiaryRecap.setPadding(dp(8), dp(4), dp(8), dp(4));
        btnDiaryRecap.setCornerRadius(dp(999));
        btnDiaryRecap.setElevation(0f);
        btnDiaryRecap.setStateListAnimator(null);

        LinearLayout.LayoutParams recapLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        recapLp.setMarginEnd(dp(6));
        int recapInsertIndex = tvPassportToggleLabel != null ? header.indexOfChild(tvPassportToggleLabel) : -1;
        if (recapInsertIndex >= 0) {
            header.addView(btnDiaryRecap, recapInsertIndex, recapLp);
        } else {
            header.addView(btnDiaryRecap, recapLp);
        }

        updateAchievementGalleryButton();
    }

    private void updateAchievementGalleryButton() {
        if (btnDiaryAchievementGallery == null) {
            return;
        }
        PilgrimAchievementHelper.AchievementSummary summary =
                PilgrimAchievementHelper.evaluate(currentRecords);
        btnDiaryAchievementGallery.setText(
                "✦ 朱印馆 " + summary.unlockedCount + "/" + summary.totalCount
        );
    }

    @NonNull
    private PilgrimAudioGuideHelper.AudioGuidePlayer getOrCreateDiaryAudioGuidePlayer() {
        if (diaryAudioGuidePlayer == null) {
            diaryAudioGuidePlayer = new PilgrimAudioGuideHelper.AudioGuidePlayer(
                    this,
                    (playing, activeKey, speed, statusHint) -> runSafelyOnUiThread(() -> {
                        if (statusHint != null && !statusHint.trim().isEmpty()) {
                            Toast.makeText(PilgrimDiaryActivity.this, statusHint, Toast.LENGTH_SHORT).show();
                        }
                        if (activeDetailAudioButton != null) {
                            boolean isThisPlaying = playing
                                    && activeKey != null
                                    && activeKey.equals(activeDetailAudioKey);
                            styleDetailAudioGuideControls(
                                    activeDetailAudioButton,
                                    activeDetailAudioSpeed,
                                    isThisPlaying,
                                    speed,
                                    AppThemeStyler.resolvePalette(PilgrimDiaryActivity.this)
                            );
                        }
                    })
            );
        }
        return diaryAudioGuidePlayer;
    }

    @NonNull
    private String buildDetailSpeechText(@NonNull PilgrimRecord record) {
        StringBuilder sb = new StringBuilder();
        String title = chooseFirstNonBlank(record.animeName, "");
        String location = chooseFirstNonBlank(record.locationName, "");
        String description = chooseFirstNonBlank(record.description, "");
        if (!title.isEmpty()) {
            sb.append(title);
        }
        if (!location.isEmpty() && !location.equals(title)) {
            if (sb.length() > 0) sb.append("，");
            sb.append(location);
        }
        if (!description.isEmpty()) {
            if (sb.length() > 0) sb.append("。");
            sb.append(description);
        }
        return sb.toString();
    }

    private void styleDetailAudioGuideControls(
            @Nullable MaterialButton btnAudio,
            @Nullable TextView tvSpeed,
            boolean isPlaying,
            float speed,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        if (btnAudio != null) {
            btnAudio.setText(isPlaying ? "⏹ 停止朗读" : "🎧 朗读解说");
            btnAudio.setBackgroundTintList(ColorStateList.valueOf(
                    isPlaying ? palette.softPrimaryBg : palette.surfaceElevated
            ));
            btnAudio.setTextColor(readableAccent);
            btnAudio.setStrokeWidth(Math.max(1, dp(1)));
            btnAudio.setStrokeColor(ColorStateList.valueOf(isPlaying ? readableAccent : palette.stroke));
            btnAudio.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));
        }
        if (tvSpeed != null) {
            tvSpeed.setText(PilgrimAudioGuideHelper.formatSpeedLabel(speed));
            GradientDrawable speedBg = new GradientDrawable();
            speedBg.setCornerRadius(dp(99));
            speedBg.setColor(isPlaying ? palette.softPrimaryBg : palette.surfaceElevated);
            speedBg.setStroke(Math.max(1, dp(1)), isPlaying ? readableAccent : palette.stroke);
            tvSpeed.setBackground(speedBg);
            tvSpeed.setTextColor(isPlaying ? readableAccent : palette.textSecondary);
        }
    }

    private void styleDetailQuickActionButton(
            MaterialButton button,
            AppThemeStyler.Palette palette,
            int readableAccent
    ) {
        if (button == null) {
            return;
        }
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        button.setBackgroundTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, palette.surfaceElevated}
        ));
        button.setTextColor(new ColorStateList(
                states,
                new int[] {palette.disabledText, palette.textPrimary}
        ));
        button.setIconTint(new ColorStateList(
                states,
                new int[] {palette.disabledText, readableAccent}
        ));
        button.setStrokeWidth(Math.max(1, dp(1)));
        button.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        button.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 36)));
    }

    private void openMapNavigation(String locationQuery) {
        if (isBlank(locationQuery)) {
            Toast.makeText(this, "该记录暂无可导航地点", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            String encoded = Uri.encode(locationQuery.trim());
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + encoded));
            if (mapIntent.resolveActivity(getPackageManager()) != null) {
                startActivity(mapIntent);
                return;
            }
            Intent webIntent = new Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/search/?api=1&query=" + encoded)
            );
            startActivity(webIntent);
        } catch (Exception e) {
            Toast.makeText(this, "打开地图失败，请稍后重试", Toast.LENGTH_SHORT).show();
        }
    }

    private void openAgentForRecordDetail(PilgrimRecord record) {
        String workTitle = chooseFirstNonBlank(record.animeName, "");
        String location = chooseFirstNonBlank(record.locationName, "");
        String dateStr = record.timestamp > 0L
                ? new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date(record.timestamp))
                : "";
        String desc = record.description == null ? "" : record.description.trim();
        if (desc.length() > 140) {
            desc = desc.substring(0, 140);
        }

        List<TourAgentModels.AgentDiaryDigest> digests = new ArrayList<>();
        digests.add(new TourAgentModels.AgentDiaryDigest(workTitle, location, dateStr, desc));

        String initialPrompt;
        if (!workTitle.isEmpty() && !location.isEmpty()) {
            initialPrompt = "关于我在「" + location + "」打卡的《" + workTitle
                    + "》，帮我推荐周边顺路机位、拍摄贴士或补拍建议";
        } else if (!workTitle.isEmpty()) {
            initialPrompt = "关于我打卡的《" + workTitle + "》，帮我推荐相关圣地机位与顺路巡礼建议";
        } else if (!location.isEmpty()) {
            initialPrompt = "关于我去过的「" + location + "」，帮我推荐周边顺路巡礼机位与拍摄贴士";
        } else {
            initialPrompt = "帮我结合这条巡礼日记给出周边顺路机位与拍摄建议";
        }

        TourAgentModels.AgentContextSnapshot ctx = new TourAgentModels.AgentContextSnapshot(
                "diary_detail",
                workTitle,
                0,
                location,
                "",
                null,
                null,
                0,
                "",
                null,
                digests,
                initialPrompt,
                "diary_spot_followup"
        );
        AgentAssistantActivity.launch(this, ctx);
    }

    private void confirmDeleteRecord(PilgrimRecord record) {
        AppThemeStyler.showConfirmBottomSheet(
                this,
                "删除这条日记？",
                "删除后无法从本地日记中恢复。",
                "删除",
                "取消",
                true,
                () -> deleteRecord(record)
        );
    }

    private void flushPendingDeleteNow() {
        PendingDeleteState state = pendingDeleteState;
        if (state == null || state.settled) {
            pendingDeleteState = null;
            return;
        }
        state.settled = true;
        pendingDeleteState = null;
        AppFeedbackBarHelper.dismissActive(this, false);
        commitRecordDeletion(state.record);
    }

    private void deleteRecord(PilgrimRecord record) {
        if (record == null) {
            return;
        }
        flushPendingDeleteNow();
        int originalIndex = currentRecords.indexOf(record);
        if (originalIndex < 0) {
            for (int i = 0; i < currentRecords.size(); i++) {
                PilgrimRecord item = currentRecords.get(i);
                if (item != null && item.id == record.id && record.id > 0) {
                    originalIndex = i;
                    break;
                }
            }
        }
        if (originalIndex < 0) {
            return;
        }

        currentRecords.remove(originalIndex);
        renderRecords(new ArrayList<>(currentRecords));

        final PendingDeleteState state = new PendingDeleteState(record, originalIndex);
        pendingDeleteState = state;
        String displayTitle = chooseFirstNonBlank(record.animeName, record.locationName, "巡礼日记");
        AppFeedbackBarHelper.showUndo(
                this,
                "已移出「" + displayTitle + "」",
                "撤销",
                AppFeedbackBarHelper.DEFAULT_UNDO_DURATION_MS,
                () -> {
                    if (state.settled) {
                        return;
                    }
                    state.settled = true;
                    if (pendingDeleteState == state) {
                        pendingDeleteState = null;
                    }
                    int insertIndex = Math.max(0, Math.min(state.originalIndex, currentRecords.size()));
                    currentRecords.add(insertIndex, state.record);
                    renderRecords(new ArrayList<>(currentRecords));
                    AppFeedbackBarHelper.show(
                            PilgrimDiaryActivity.this,
                            "已恢复这条巡礼日记",
                            AppFeedbackBarHelper.Tone.SUCCESS
                    );
                },
                () -> {
                    if (state.settled) {
                        return;
                    }
                    state.settled = true;
                    if (pendingDeleteState == state) {
                        pendingDeleteState = null;
                    }
                    commitRecordDeletion(state.record);
                }
        );
    }

    private void commitRecordDeletion(@NonNull PilgrimRecord record) {
        final android.content.Context appContext = getApplicationContext();
        Runnable deleteTask = () -> {
            try {
                AppDatabase.getInstance(appContext)
                        .pilgrimDao()
                        .deleteById(record.id);
                deletePrivateDiaryImage(record.localImageUri);
                List<PilgrimRecord> remainingRecords = AppDatabase.getInstance(appContext)
                        .pilgrimDao()
                        .getAllRecordsByNewest();
                syncDiarySummaryToWidget(remainingRecords);
            } catch (Exception e) {
                runSafelyOnUiThread(() -> AppFeedbackBarHelper.show(
                        PilgrimDiaryActivity.this,
                        "删除失败，请稍后重试",
                        AppFeedbackBarHelper.Tone.ERROR
                ));
            }
        };
        if (backgroundExecutor.isShutdown()) {
            new Thread(deleteTask, "diary-delete-commit").start();
        } else {
            try {
                backgroundExecutor.execute(deleteTask);
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                new Thread(deleteTask, "diary-delete-commit").start();
            }
        }
    }

    private void syncDiarySummaryToWidget(List<PilgrimRecord> records) {
        try {
            android.content.Context appContext = getApplicationContext();
            PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(records);
            PilgrimRecord latestRecord = null;
            if (records != null) {
                for (PilgrimRecord item : records) {
                    if (item == null) {
                        continue;
                    }
                    if (latestRecord == null || item.timestamp > latestRecord.timestamp) {
                        latestRecord = item;
                    }
                }
            }
            String latestLocation = latestRecord == null ? "" : chooseFirstNonBlank(latestRecord.locationName, "");
            String latestPhotoUri = latestRecord == null ? "" : chooseFirstNonBlank(latestRecord.localImageUri, "");
            PilgrimWidgetStateHelper.saveDiarySummarySnapshot(
                    appContext,
                    stats.totalCheckIns,
                    stats.uniqueWorksCount,
                    stats.latestTitle,
                    latestLocation,
                    latestPhotoUri,
                    stats.latestTimestamp
            );
            PilgrimPolaroidWidgetHelper.savePolaroidEntries(appContext, records);
            if (latestRecord != null && !isBlank(latestRecord.localImageUri)) {
                PhotoExifMetadataHelper.ExifPhotoInfo cachedExif =
                        exifGpsCache.get(latestRecord.localImageUri.trim());
                if (cachedExif != null && cachedExif.isValid()) {
                    PilgrimSolarWidgetHelper.saveDiaryFallbackSpot(
                            appContext,
                            chooseFirstNonBlank(latestRecord.locationName, latestRecord.animeName, "巡礼足迹"),
                            cachedExif.latitude,
                            cachedExif.longitude
                    );
                }
            }
            PilgrimAppWidgetProvider.requestRefresh(appContext);
        } catch (Exception ignored) {
            // Never disrupt diary rendering when syncing home widget
        }
    }

    private void deletePrivateDiaryImage(String localImageUri) {
        if (isBlank(localImageUri)) {
            return;
        }
        try {
            Uri uri = Uri.parse(localImageUri);
            if (!"file".equalsIgnoreCase(uri.getScheme())) {
                return;
            }
            File imageFile = new File(uri.getPath());
            File parent = imageFile.getParentFile();
            if (parent == null
                    || !PRIVATE_DIARY_DIR_NAME.equals(parent.getName())
                    || !imageFile.getName().startsWith("diary_")) {
                return;
            }
            if (imageFile.exists() && !imageFile.delete()) {
                android.util.Log.w("PilgrimDiary", "Unable to delete diary image copy");
            }
        } catch (Exception ignored) {
            android.util.Log.w("PilgrimDiary", "Invalid diary image path");
        }
    }

    private void shareCommemorativePostcard(PilgrimRecord record) {
        PilgrimPostcardSheet.show(this, record);
    }

    private void openCompareStudioForRecord(@NonNull PilgrimRecord record) {
        boolean hasLocal = !isBlank(record.localImageUri);
        boolean hasRef = !isBlank(record.referenceImageUrl);
        String title = chooseFirstNonBlank(record.animeName, record.locationName, "圣地同框对照");
        String subtitle = chooseFirstNonBlank(record.locationName, formatTimestamp(record.timestamp), "巡礼手帐记录");
        String themeKey = AppThemeStyler.resolvePalette(this).key;

        if (hasLocal && hasRef) {
            Object realSource = resolveDiaryImageModel(record.localImageUri);
            MainCompareDialogController.openStandaloneSceneCompare(
                    this,
                    themeKey,
                    backgroundExecutor,
                    record.referenceImageUrl.trim(),
                    realSource,
                    title,
                    subtitle,
                    "巡礼手帐",
                    msg -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            );
            return;
        }
        if (!hasLocal && !hasRef) {
            Toast.makeText(this, "该条手帐暂无图片，请从首页「同框对照」双图进入", Toast.LENGTH_SHORT).show();
            return;
        }
        pendingCompareDiaryRecord = record;
        Toast.makeText(
                this,
                hasLocal ? "请选择一张动漫原片 / 参考图进入同框对照" : "请选择一张实拍照片进入同框对照",
                Toast.LENGTH_SHORT
        ).show();
        pickCompareReferenceLauncher.launch("image/*");
    }

    private void launchDiaryCompareStudioWithUri(@NonNull PilgrimRecord record, @NonNull Uri pickedUri) {
        boolean hasLocal = !isBlank(record.localImageUri);
        Object refSource = hasLocal ? pickedUri : record.referenceImageUrl.trim();
        Object realSource = hasLocal ? resolveDiaryImageModel(record.localImageUri) : pickedUri;
        String title = chooseFirstNonBlank(record.animeName, record.locationName, "圣地同框对照");
        String subtitle = chooseFirstNonBlank(record.locationName, formatTimestamp(record.timestamp), "巡礼手帐记录");
        String themeKey = AppThemeStyler.resolvePalette(this).key;
        MainCompareDialogController.openStandaloneSceneCompare(
                this,
                themeKey,
                backgroundExecutor,
                refSource,
                realSource,
                title,
                subtitle,
                "巡礼手帐",
                msg -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        );
    }

    @NonNull
    private Object resolveDiaryImageModel(@NonNull String rawUriOrPath) {
        String trimmed = rawUriOrPath.trim();
        if (trimmed.startsWith("content://")
                || trimmed.startsWith("file://")
                || trimmed.startsWith("http://")
                || trimmed.startsWith("https://")) {
            return Uri.parse(trimmed);
        }
        File file = new File(trimmed);
        return file.exists() ? file : Uri.parse(trimmed);
    }

    private void showExportActionSheet() {
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "护照翻页、导出与扫描",
                "翻阅电子巡礼护照本、导出多页 PDF 手帐、扫描本机相册 EXIF 或备份",
                new String[] {
                        "翻阅巡礼护照本（翻页 / PDF）",
                        "导出多页护照手帐本 (.pdf)",
                        "相册 EXIF 足迹扫描（零上传）",
                        "生成巡礼战绩长图",
                        "导出手帐数据文件",
                        "完整备份与恢复 (.zip)",
                        "导出足迹 GPX 轨迹 (.gpx)"
                },
                new String[] {
                        "左右滑页翻看封面、御朱印签证页与每站实拍纪念页",
                        "零权限原生排版 A4 多页 PDF 纪念手帐本，便于打印留念",
                        "本机离线聚类带定位的相册实拍，一键批量识图或补录手帐",
                        "直存系统相册「巡礼相机」或分享高清竖版手帐长图",
                        "导出原本的巡礼记录归档文件以便备份分享",
                        "打包文字与实拍图，支持跨机无损去重恢复",
                        "将含坐标的巡礼足迹导出为标准 GPX 1.1 轨迹文件"
                },
                new String[] {"passport_book", "passport_pdf", "exif_scan", "long_image", "data_file", "backup_zip", "gpx_export"},
                "",
                selected -> {
                    if ("passport_book".equals(selected)) {
                        openPassportFlipbookSheet();
                    } else if ("passport_pdf".equals(selected)) {
                        launchPassportPdfExport();
                    } else if ("exif_scan".equals(selected)) {
                        openDiaryAlbumExifScanner();
                    } else if ("long_image".equals(selected)) {
                        openDiaryLongImageSheet();
                    } else if ("backup_zip".equals(selected)) {
                        openBackupRestoreSheet();
                    } else if ("gpx_export".equals(selected)) {
                        launchDiaryGpxExport();
                    } else {
                        showExportFormatDialog();
                    }
                }
        );
    }

    private void openPassportFlipbookSheet() {
        PilgrimPassportBookSheet.show(
                this,
                new ArrayList<>(currentRecords),
                this::launchPassportPdfExport
        );
    }

    private void launchPassportPdfExport() {
        try {
            String fileName = PilgrimPassportPdfExporter.buildSuggestedFileName(System.currentTimeMillis());
            createPassportPdfLauncher.launch(fileName);
        } catch (Exception e) {
            AppFeedbackBarHelper.show(this, "未找到可用的系统文件保存器", AppFeedbackBarHelper.Tone.ERROR);
        }
    }

    private void performPassportPdfExport(@NonNull Uri targetUri) {
        final List<PilgrimRecord> snapshot = new ArrayList<>(currentRecords);
        AppFeedbackBarHelper.show(this, "正在排版并生成多页 PDF 巡礼护照本…", AppFeedbackBarHelper.Tone.NEUTRAL);
        backgroundExecutor.execute(() -> {
            try {
                PilgrimPassportPdfExporter.ExportPlan plan = PilgrimPassportPdfExporter.exportToUri(
                        getApplicationContext(),
                        snapshot,
                        targetUri,
                        null
                );
                runSafelyOnUiThread(() -> {
                    UiMotionHelper.confirm(layoutDiaryHeader);
                    AppFeedbackBarHelper.show(
                            PilgrimDiaryActivity.this,
                            "已导出 " + plan.totalPages + " 页巡礼护照 PDF（含 " + plan.includedRecordCount + " 条足迹）",
                            AppFeedbackBarHelper.Tone.SUCCESS
                    );
                });
            } catch (Exception e) {
                runSafelyOnUiThread(() -> AppFeedbackBarHelper.show(
                        PilgrimDiaryActivity.this,
                        "PDF 护照本导出失败，请稍后重试",
                        AppFeedbackBarHelper.Tone.ERROR
                ));
            }
        });
    }

    private void openDiaryAlbumExifScanner() {
        AlbumExifScannerSheet.show(this, new AlbumExifScannerSheet.Callback() {
            @Override
            public void onSendToBatchIdentify(@NonNull List<Uri> photoUris, @NonNull String regionLabel) {
                if (photoUris.isEmpty()) {
                    return;
                }
                startActivity(ShareIntentHelper.buildInternalBatchIdentifyIntent(PilgrimDiaryActivity.this, photoUris));
                UiMotionHelper.applyForwardTransition(PilgrimDiaryActivity.this);
            }

            @Override
            public void onImportedToDiary(int importedCount, @NonNull String regionLabel) {
                loadRecords();
                AppFeedbackBarHelper.show(
                        PilgrimDiaryActivity.this,
                        "已从「" + regionLabel + "」导入 " + importedCount + " 条巡礼手帐",
                        AppFeedbackBarHelper.Tone.SUCCESS
                );
            }

            @Override
            public void onRequestScanPermission(@NonNull Runnable onPermissionResult) {
                pendingExifScanPermissionCallback = onPermissionResult;
                List<String> perms = new ArrayList<>();
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    perms.add(android.Manifest.permission.READ_MEDIA_IMAGES);
                } else {
                    perms.add(android.Manifest.permission.READ_EXTERNAL_STORAGE);
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    perms.add(android.Manifest.permission.ACCESS_MEDIA_LOCATION);
                }
                exifScanPermissionLauncher.launch(perms.toArray(new String[0]));
            }

            @Override
            public void onPickManualPhotos(@NonNull java.util.function.Consumer<List<Uri>> onUrisPicked) {
                pendingExifManualPickerCallback = onUrisPicked;
                exifManualPickerLauncher.launch("image/*");
            }
        });
    }

    private void launchDiaryGpxExport() {
        if (currentRecords.isEmpty()) {
            AppFeedbackBarHelper.show(this, "暂无可导出的巡礼日记", AppFeedbackBarHelper.Tone.WARNING);
            return;
        }
        try {
            String fileName = PilgrimGpxKmlHelper.buildExportFileName(
                    "pilgrim_diary",
                    "gpx",
                    System.currentTimeMillis()
            );
            createDiaryGpxLauncher.launch(fileName);
        } catch (Exception e) {
            AppFeedbackBarHelper.show(this, "未找到可用的系统文件保存器", AppFeedbackBarHelper.Tone.ERROR);
        }
    }

    private void performDiaryGpxExport(@NonNull Uri targetUri) {
        final List<PilgrimRecord> snapshot = new ArrayList<>(currentRecords);
        if (snapshot.isEmpty()) {
            AppFeedbackBarHelper.show(this, "暂无可导出的巡礼日记", AppFeedbackBarHelper.Tone.WARNING);
            return;
        }
        AppFeedbackBarHelper.show(this, "正在整理足迹坐标并生成 GPX 轨迹…", AppFeedbackBarHelper.Tone.NEUTRAL);
        backgroundExecutor.execute(() -> {
            try {
                List<PilgrimRecord> chronological = sortChronologicalOldestFirst(snapshot);
                List<PilgrimGpxKmlHelper.TrackWaypoint> waypoints = new ArrayList<>();
                for (PilgrimRecord rec : chronological) {
                    if (rec == null) {
                        continue;
                    }
                    double[] coords = resolveRecordCoordinates(rec, true);
                    if (coords == null) {
                        continue;
                    }
                    String name = chooseFirstNonBlank(rec.locationName, rec.animeName, "巡礼足迹");
                    String desc = chooseFirstNonBlank(rec.animeName, rec.description, "");
                    waypoints.add(new PilgrimGpxKmlHelper.TrackWaypoint(
                            name,
                            desc,
                            coords[0],
                            coords[1]
                    ));
                }
                if (waypoints.isEmpty()) {
                    runSafelyOnUiThread(() -> AppFeedbackBarHelper.show(
                            PilgrimDiaryActivity.this,
                            "当前手帐暂不含 GPS 坐标，请保存带定位信息的巡礼照片后再试",
                            AppFeedbackBarHelper.Tone.WARNING
                    ));
                    return;
                }
                String gpxXml = PilgrimGpxKmlHelper.exportToGpx(
                        "巡礼手帐足迹",
                        waypoints,
                        System.currentTimeMillis()
                );
                try (OutputStream out = getContentResolver().openOutputStream(targetUri)) {
                    if (out == null) {
                        throw new IllegalStateException("无法写入目标文件");
                    }
                    out.write(gpxXml.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                }
                final int exportedCount = waypoints.size();
                runSafelyOnUiThread(() -> AppFeedbackBarHelper.show(
                        PilgrimDiaryActivity.this,
                        "已导出足迹 GPX 轨迹（共 " + exportedCount + " 个坐标点）",
                        AppFeedbackBarHelper.Tone.SUCCESS
                ));
            } catch (Exception e) {
                String detail = e.getMessage();
                String errMsg = isBlank(detail) ? "导出 GPX 轨迹失败，请稍后重试" : ("导出 GPX 失败：" + detail.trim());
                runSafelyOnUiThread(() -> AppFeedbackBarHelper.show(
                        PilgrimDiaryActivity.this,
                        errMsg,
                        AppFeedbackBarHelper.Tone.ERROR
                ));
            }
        });
    }

    @Nullable
    private double[] resolveRecordCoordinates(
            @NonNull PilgrimRecord record,
            boolean allowBlockingExifLookup
    ) {
        if (!isBlank(record.localImageUri)) {
            String uriKey = record.localImageUri.trim();
            PhotoExifMetadataHelper.ExifPhotoInfo cached = exifGpsCache.get(uriKey);
            if (cached == null && allowBlockingExifLookup) {
                try {
                    cached = PhotoExifMetadataHelper.extractFromUri(getApplicationContext(), Uri.parse(uriKey));
                } catch (Throwable ignored) {
                    cached = PhotoExifMetadataHelper.ExifPhotoInfo.empty();
                }
                exifGpsCache.put(uriKey, cached);
            }
            if (cached != null && cached.isValid()) {
                return new double[] {cached.latitude, cached.longitude};
            }
        }
        return extractCoordinatesFromDescription(record.description);
    }

    @Nullable
    private double[] extractCoordinatesFromDescription(@Nullable String description) {
        if (isBlank(description)) {
            return null;
        }
        Matcher matcher = DESCRIPTION_COORD_PATTERN.matcher(description);
        while (matcher.find()) {
            try {
                double first = Double.parseDouble(matcher.group(1));
                double second = Double.parseDouble(matcher.group(2));
                if (TravelDepartureHelper.isValidCoordinatePair(first, second)) {
                    return new double[] {first, second};
                }
            } catch (NumberFormatException ignored) {
                // Skip malformed number pair
            }
        }
        return null;
    }

    private void openBackupRestoreSheet() {
        flushPendingDeleteNow();
        final android.content.Context appContext = getApplicationContext();
        final int fallbackRecordCount = currentRecords.size();
        backgroundExecutor.execute(() -> {
            int totalRecords = fallbackRecordCount;
            int localPhotoCount = 0;
            try {
                PilgrimBackupRestoreHelper.LocalDiaryBackupStats stats =
                        PilgrimBackupRestoreHelper.inspectLocalStats(appContext);
                if (stats != null) {
                    totalRecords = stats.totalRecords;
                    localPhotoCount = stats.localPhotoCount;
                }
            } catch (Exception ignored) {
                // Fall back to in-memory count
            }
            final int finalTotalRecords = totalRecords;
            final int finalLocalPhotoCount = localPhotoCount;
            runSafelyOnUiThread(() -> PilgrimBackupSheet.show(
                    PilgrimDiaryActivity.this,
                    finalTotalRecords,
                    finalLocalPhotoCount,
                    new PilgrimBackupSheet.Callbacks() {
                        @Override
                        public void onRequestExportZip() {
                            launchBackupZipCreate();
                        }

                        @Override
                        public void onRequestImportBackup() {
                            launchBackupZipOpen();
                        }
                    }
            ));
        });
    }

    private void launchBackupZipCreate() {
        try {
            String filename = PilgrimBackupRestoreHelper.buildDefaultBackupFilename(System.currentTimeMillis());
            createBackupZipLauncher.launch(filename);
        } catch (Exception e) {
            AppFeedbackBarHelper.show(this, "未找到可用的系统文件保存器", AppFeedbackBarHelper.Tone.ERROR);
        }
    }

    private void launchBackupZipOpen() {
        try {
            openBackupZipLauncher.launch(PilgrimBackupRestoreHelper.OPEN_BACKUP_MIME_TYPES);
        } catch (Exception e) {
            AppFeedbackBarHelper.show(this, "未找到可用的系统文件选择器", AppFeedbackBarHelper.Tone.ERROR);
        }
    }

    private void performDiaryBackupExport(@NonNull Uri targetUri) {
        if (backupTaskRunning) {
            AppFeedbackBarHelper.show(this, "正在处理备份任务，请稍候", AppFeedbackBarHelper.Tone.WARNING);
            return;
        }
        flushPendingDeleteNow();
        backupTaskRunning = true;
        AppFeedbackBarHelper.show(this, "正在打包日记与实拍照片…", AppFeedbackBarHelper.Tone.NEUTRAL);
        final android.content.Context appContext = getApplicationContext();
        backgroundExecutor.execute(() -> {
            try {
                PilgrimBackupRestoreHelper.ExportSummary summary =
                        PilgrimBackupRestoreHelper.exportToUri(appContext, targetUri);
                runSafelyOnUiThread(() -> {
                    backupTaskRunning = false;
                    AppFeedbackBarHelper.show(
                            PilgrimDiaryActivity.this,
                            "已备份 " + summary.recordCount + " 篇日记（含 " + summary.photoCount + " 张照片）",
                            AppFeedbackBarHelper.Tone.SUCCESS
                    );
                });
            } catch (Exception e) {
                String detail = e.getMessage();
                String errorMsg = isBlank(detail) ? "备份导出失败，请稍后重试" : ("备份导出失败：" + detail.trim());
                runSafelyOnUiThread(() -> {
                    backupTaskRunning = false;
                    AppFeedbackBarHelper.show(
                            PilgrimDiaryActivity.this,
                            errorMsg,
                            AppFeedbackBarHelper.Tone.ERROR
                    );
                });
            }
        });
    }

    private void performDiaryBackupRestore(@NonNull Uri sourceUri) {
        if (backupTaskRunning) {
            AppFeedbackBarHelper.show(this, "正在处理备份任务，请稍候", AppFeedbackBarHelper.Tone.WARNING);
            return;
        }
        flushPendingDeleteNow();
        backupTaskRunning = true;
        AppFeedbackBarHelper.show(this, "正在校验并恢复备份档案…", AppFeedbackBarHelper.Tone.NEUTRAL);
        final android.content.Context appContext = getApplicationContext();
        backgroundExecutor.execute(() -> {
            try {
                PilgrimBackupRestoreHelper.RestoreSummary summary =
                        PilgrimBackupRestoreHelper.restoreFromUri(appContext, sourceUri);
                runSafelyOnUiThread(() -> {
                    backupTaskRunning = false;
                    loadRecords();
                    AppFeedbackBarHelper.show(
                            PilgrimDiaryActivity.this,
                            "恢复完成：新增 " + summary.importedCount + " 篇（跳过重复 " + summary.skippedDuplicates + " 篇）",
                            AppFeedbackBarHelper.Tone.SUCCESS
                    );
                });
            } catch (Exception e) {
                String detail = e.getMessage();
                String errorMsg = isBlank(detail) ? "备份恢复失败，请确认文件格式有效" : ("备份恢复失败：" + detail.trim());
                runSafelyOnUiThread(() -> {
                    backupTaskRunning = false;
                    AppFeedbackBarHelper.show(
                            PilgrimDiaryActivity.this,
                            errorMsg,
                            AppFeedbackBarHelper.Tone.ERROR
                    );
                });
            }
        });
    }

    private void openDiaryLongImageSheet() {
        if (currentRecords.isEmpty()) {
            Toast.makeText(this, "暂无可导出的日记", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean useFiltered = !activeFilteredRecords.isEmpty();
        List<PilgrimRecord> exportList = useFiltered
                ? new ArrayList<>(activeFilteredRecords)
                : new ArrayList<>(currentRecords);
        RouteTopologyHelper.TopologyModel exportTopology =
                (useFiltered && activeDiaryTopologyModel != null)
                        ? activeDiaryTopologyModel
                        : buildDiaryTopologyModelFromCache(exportList);
        String subtitle = buildDiaryExportSubtitle(exportList.size(), useFiltered);
        PilgrimLongImageSheet.showForDiary(this, subtitle, exportList, exportTopology);
    }

    private String buildDiaryExportSubtitle(int count, boolean useFiltered) {
        if (!useFiltered) {
            return "全部巡礼足迹 · 共 " + count + " 站";
        }
        List<String> parts = new ArrayList<>();
        if (!FILTER_ALL.equals(activeFilter)) {
            parts.add(activeFilter);
        }
        if (hasActiveMonthFilter()) {
            parts.add(activeMonthKey.replace('-', '.'));
        }
        String query = etDiarySearch == null ? "" : etDiarySearch.getText().toString().trim();
        if (!query.isEmpty()) {
            parts.add("「" + query + "」");
        }
        if (parts.isEmpty()) {
            return "全部巡礼足迹 · 共 " + count + " 站";
        }
        parts.add("共 " + count + " 站");
        return TextUtils.join(" · ", parts);
    }

    private void showExportFormatDialog() {
        if (currentRecords.isEmpty()) {
            Toast.makeText(this, "暂无可导出的日记", Toast.LENGTH_SHORT).show();
            return;
        }
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "导出巡礼日记",
                "选择适合备份或分享的导出格式",
                new String[] {"JSON 结构化备份", "TXT 文本摘要"},
                new String[] {"保留完整作品、地点、时间戳与解说字段，适合迁移备份", "易读纯文本格式，方便整理游记或分享给同好"},
                new String[] {"json", "txt"},
                "",
                selected -> exportRecords("json".equals(selected))
        );
    }

    private void exportRecords(boolean asJson) {
        List<PilgrimRecord> snapshot = new ArrayList<>(currentRecords);
        backgroundExecutor.execute(() -> {
            try {
                File exportDir = new File(getCacheDir(), "exports");
                if (!exportDir.exists() && !exportDir.mkdirs()) {
                    throw new IllegalStateException("Unable to create export directory");
                }
                String extension = asJson ? "json" : "txt";
                File exportFile = new File(exportDir, "pilgrim_diary_" + System.currentTimeMillis() + "." + extension);
                String content = asJson ? buildJsonExport(snapshot) : buildTextExport(snapshot);
                try (OutputStreamWriter writer = new OutputStreamWriter(
                        new FileOutputStream(exportFile),
                        StandardCharsets.UTF_8
                )) {
                    writer.write(content);
                }
                Uri fileUri = FileProvider.getUriForFile(
                        this,
                        getPackageName() + ".fileprovider",
                        exportFile
                );
                runSafelyOnUiThread(() -> shareExportFile(fileUri, asJson));
            } catch (Exception e) {
                runSafelyOnUiThread(() -> Toast.makeText(
                        PilgrimDiaryActivity.this,
                        "导出失败，请稍后重试",
                        Toast.LENGTH_SHORT
                ).show());
            }
        });
    }

    private String buildJsonExport(List<PilgrimRecord> records) {
        JsonArray array = new JsonArray();
        for (PilgrimRecord record : records) {
            JsonObject item = new JsonObject();
            item.addProperty("id", record.id);
            item.addProperty("anime_name", chooseFirstNonBlank(record.animeName, ""));
            item.addProperty("location_name", chooseFirstNonBlank(record.locationName, ""));
            item.addProperty("description", chooseFirstNonBlank(record.description, ""));
            item.addProperty("local_image_uri", chooseFirstNonBlank(record.localImageUri, ""));
            item.addProperty("reference_image_url", chooseFirstNonBlank(record.referenceImageUrl, ""));
            item.addProperty("timestamp", record.timestamp);
            item.addProperty("saved_time", formatTimestamp(record.timestamp));
            array.add(item);
        }
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        return gson.toJson(array);
    }

    private String buildTextExport(List<PilgrimRecord> records) {
        StringBuilder builder = new StringBuilder();
        builder.append("LiveCamera-LBS 巡礼日记导出\n");
        builder.append("导出时间：").append(formatTimestamp(System.currentTimeMillis())).append("\n");
        builder.append("记录数量：").append(records.size()).append("\n\n");
        for (int i = 0; i < records.size(); i++) {
            PilgrimRecord record = records.get(i);
            builder.append(i + 1).append(". ")
                    .append(chooseFirstNonBlank(record.animeName, record.locationName, "未命名记录"))
                    .append("\n");
            builder.append("地点：").append(chooseFirstNonBlank(record.locationName, "地点待补充")).append("\n");
            builder.append("时间：").append(formatTimestamp(record.timestamp)).append("\n");
            if (!isBlank(record.description)) {
                builder.append("说明：").append(record.description).append("\n");
            }
            if (!isBlank(record.localImageUri)) {
                builder.append("本地图片：").append(record.localImageUri).append("\n");
            }
            if (!isBlank(record.referenceImageUrl)) {
                builder.append("参考图：").append(record.referenceImageUrl).append("\n");
            }
            builder.append("\n");
        }
        return builder.toString();
    }

    private void shareExportFile(Uri fileUri, boolean asJson) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(asJson ? "application/json" : "text/plain");
        intent.putExtra(Intent.EXTRA_STREAM, fileUri);
        intent.putExtra(Intent.EXTRA_SUBJECT, "LiveCamera-LBS 巡礼日记导出");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, "分享巡礼日记"));
    }

    private void clearDiaryRecordImages() {
        if (layoutDiaryRecords == null || layoutDiaryRecords.getChildCount() == 0 || isDestroyed()) {
            return;
        }
        clearImageTargetsRecursive(layoutDiaryRecords);
    }

    private void clearImageTargetsRecursive(View view) {
        if (view instanceof ImageView) {
            int id = view.getId();
            if (id == R.id.ivRecordPhoto || id == R.id.ivGridPhoto) {
                try {
                    Glide.with(this).clear(view);
                } catch (IllegalArgumentException ignored) {
                    // Activity may already be tearing down
                }
                ((ImageView) view).setImageDrawable(null);
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                clearImageTargetsRecursive(group.getChildAt(i));
            }
        }
    }

    private void bindRecordImage(ShapeableImageView imageView, PilgrimRecord record) {
        boolean hasLocalImage = !isBlank(record.localImageUri);
        boolean hasReferenceImage = !isBlank(record.referenceImageUrl);
        if (!hasLocalImage && !hasReferenceImage) {
            try {
                Glide.with(this).clear(imageView);
            } catch (IllegalArgumentException ignored) {
                // Ignore if activity is finishing
            }
            imageView.setVisibility(View.GONE);
            return;
        }

        imageView.setVisibility(View.VISIBLE);
        int viewId = imageView.getId();
        boolean isDetailPhoto = viewId == R.id.ivDetailPhoto;
        boolean isGridPhoto = viewId == R.id.ivGridPhoto;
        int overrideWidth = isGridPhoto ? dpToPx(200) : dpToPx(360);
        int overrideHeight = isGridPhoto ? dpToPx(160) : dpToPx(220);

        RequestBuilder<Drawable> requestBuilder;
        if (hasLocalImage) {
            requestBuilder = Glide.with(this)
                    .load(Uri.parse(record.localImageUri))
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC);
            if (isDetailPhoto) {
                requestBuilder = requestBuilder.fitCenter();
                if (hasReferenceImage) {
                    requestBuilder = requestBuilder.error(
                            Glide.with(this)
                                    .load(record.referenceImageUrl)
                                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                                    .fitCenter()
                    );
                }
            } else {
                requestBuilder = requestBuilder
                        .override(overrideWidth, overrideHeight)
                        .thumbnail(0.25f)
                        .centerCrop();
                if (hasReferenceImage) {
                    requestBuilder = requestBuilder.error(
                            Glide.with(this)
                                    .load(record.referenceImageUrl)
                                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                                    .override(overrideWidth, overrideHeight)
                                    .centerCrop()
                    );
                }
            }
        } else {
            requestBuilder = Glide.with(this)
                    .load(record.referenceImageUrl)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC);
            if (isDetailPhoto) {
                requestBuilder = requestBuilder.fitCenter();
            } else {
                requestBuilder = requestBuilder
                        .override(overrideWidth, overrideHeight)
                        .thumbnail(0.25f)
                        .centerCrop();
            }
        }
        requestBuilder.into(imageView);
    }

    private void renderEmptyState(String badgeText, String title, String message, String ctaLabel) {
        scrollDiaryContent.setVisibility(View.GONE);
        if (cardDiaryPassport != null) {
            cardDiaryPassport.setVisibility(View.GONE);
        }
        if (cardDiaryTopology != null) {
            cardDiaryTopology.setVisibility(View.GONE);
        }
        cardDiaryEmpty.setVisibility(View.VISIBLE);
        if (tvDiaryEmptyBadge != null) {
            tvDiaryEmptyBadge.setText(badgeText);
        }
        if (ivDiaryEmptyIllustration != null) {
            ivDiaryEmptyIllustration.setVisibility(View.VISIBLE);
        }
        tvDiaryEmptyTitle.setText(title);
        tvDiaryEmptyMessage.setText(message);
        btnDiaryEmptyAction.setText(ctaLabel);
    }

    private void showLoading(boolean loading) {
        etDiarySearch.setEnabled(!loading);
        btnDiaryClearSearch.setEnabled(!loading);
        if (hsvDiaryFilterChips != null) {
            hsvDiaryFilterChips.setEnabled(!loading);
        }
        if (hsvDiaryMonthChips != null) {
            hsvDiaryMonthChips.setEnabled(!loading);
        }
        if (loading) {
            tvDiaryCount.setText("正在加载日记…");
        }
        pbDiaryLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        tvDiaryLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (btnExportDiary != null) {
            btnExportDiary.setEnabled(!loading);
        }
        if (loading) {
            cardDiaryEmpty.setVisibility(View.GONE);
            scrollDiaryContent.setVisibility(View.GONE);
        }
    }

    private void updateExportButtonState() {
        if (btnExportDiary == null) {
            return;
        }
        btnExportDiary.setEnabled(true);
    }

    private String formatTimestamp(long timestamp) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(timestamp);
    }

    private String formatShortDate(long timestamp) {
        return new SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(timestamp);
    }

    private int dpToPx(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int dp(int value) {
        return dpToPx(value);
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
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

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void runSafelyOnUiThread(Runnable action) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        runOnUiThread(action);
    }
}
