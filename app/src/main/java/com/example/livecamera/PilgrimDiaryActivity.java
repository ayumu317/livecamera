package com.example.livecamera;

import android.content.Intent;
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
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.TextViewCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.FileOutputStream;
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

public class PilgrimDiaryActivity extends AppCompatActivity {

    private static final String PRIVATE_DIARY_DIR_NAME = "livecamera_diary";
    private static final String FILTER_ALL = "全部";
    private static final String FILTER_ANIME = "动漫巡礼";
    private static final String FILTER_DOMESTIC = "国内旅行";
    private static final int MAX_WORK_CHIPS = 3;

    private static final String[] OVERSEAS_ANIME_KEYWORDS = {
            "日本", "东京", "京都", "大阪", "镰仓", "神奈川", "北海道", "秋叶原", "江之岛", "新宿", "涩谷"
    };

    private static final String[] DOMESTIC_LOCATION_KEYWORDS = {
            "中国", "浙江", "杭州", "西湖", "北京", "上海", "苏州", "成都", "西安",
            "南京", "广州", "深圳", "重庆", "武汉", "厦门", "青岛", "大理", "丽江",
            "桂林", "黄山", "故宫", "长城", "西藏", "拉萨", "新疆", "三亚", "长沙",
            "天津", "哈尔滨", "张家界", "九寨沟", "敦煌", "泰山", "峨眉山", "乌镇",
            "鼓浪屿", "外滩", "颐和园", "天坛", "兵马俑", "洪崖洞", "省", "市"
    };

    private static final String[] DOMESTIC_DESC_KEYWORDS = {
            "国内", "景点", "导览", "景区", "古镇", "博物院", "博物馆"
    };

    private static final String[] ANIME_DESC_KEYWORDS = {
            "动漫", "动画", "番剧", "圣地", "巡礼", "分镜", "剧集", "原作", "二次元", "角色", "anime"
    };

    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    private final List<PilgrimRecord> currentRecords = new ArrayList<>();

    private View layoutDiaryHeader;
    private View layoutDiaryTools;
    private android.widget.EditText etDiarySearch;
    private HorizontalScrollView hsvDiaryFilterChips;
    private LinearLayout layoutDiaryFilterChips;
    private MaterialButton btnExportDiary;
    private MaterialButton btnDiaryLayoutToggle;
    private MaterialButton btnDiaryClearSearch;
    private MaterialButton btnDiaryEmptyAction;
    private TextView tvDiaryCount;
    private TextView tvDiaryWorkStats;
    private boolean isGridMode;
    private boolean diaryLoadFailed;
    private String activeFilter = FILTER_ALL;
    private ProgressBar pbDiaryLoading;
    private TextView tvDiaryLoading;
    private MaterialCardView cardDiaryEmpty;
    private TextView tvDiaryEmptyBadge;
    private ImageView ivDiaryEmptyIllustration;
    private TextView tvDiaryEmptyTitle;
    private TextView tvDiaryEmptyMessage;
    private View scrollDiaryContent;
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
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainDiary));
        styleDiarySearchIcon();
        ViewCompat.requestApplyInsets(findViewById(R.id.mainDiary));
        loadRecords();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        backgroundExecutor.shutdownNow();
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
        layoutDiaryRecords = findViewById(R.id.layoutDiaryRecords);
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
                renderFilteredRecords();
            }
            public void afterTextChanged(android.text.Editable s) { }
        });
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
        btnExportDiary.setOnClickListener(view -> showExportFormatDialog());
    }

    private void clearDiarySearch() {
        boolean hadQuery = !etDiarySearch.getText().toString().isEmpty();
        activeFilter = FILTER_ALL;
        rebuildFilterChips();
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
        diaryLoadFailed = false;
        showLoading(true);
        backgroundExecutor.execute(() -> {
            try {
                List<PilgrimRecord> records = AppDatabase.getInstance(PilgrimDiaryActivity.this)
                        .pilgrimDao()
                        .getAllRecordsByNewest();
                runSafelyOnUiThread(() -> renderRecords(records));
            } catch (Exception e) {
                runSafelyOnUiThread(() -> {
                    diaryLoadFailed = true;
                    showLoading(false);
                    updateHeaderBadge();
                    tvDiaryCount.setText("日记暂时未加载");
                    renderEmptyState(
                            "✦ LOAD NOTICE",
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
        layoutDiaryRecords.removeAllViews();
        currentRecords.clear();
        if (records != null) {
            currentRecords.addAll(records);
        }
        updateHeaderBadge();
        updateExportButtonState();
        rebuildFilterChips();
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
            activeFilter = FILTER_ALL;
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
                pillBg.setColor(palette.primary);
                chip.setTextColor(Color.WHITE);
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
                    rebuildFilterChips();
                    renderFilteredRecords();
                }
            });
            layoutDiaryFilterChips.addView(chip);
        }
    }

    private boolean isDomesticRecord(PilgrimRecord record) {
        if (record == null) {
            return false;
        }
        if (!isBlank(record.referenceImageUrl)) {
            return false;
        }
        String titleAndLocation = (chooseFirstNonBlank(record.animeName, "") + " "
                + chooseFirstNonBlank(record.locationName, "")).trim();
        String description = chooseFirstNonBlank(record.description, "");

        if (containsAnyKeyword(titleAndLocation, OVERSEAS_ANIME_KEYWORDS)) {
            return false;
        }
        if (containsAnyKeyword(titleAndLocation, DOMESTIC_LOCATION_KEYWORDS)) {
            return true;
        }
        String combinedLower = (titleAndLocation + " " + description).toLowerCase(Locale.ROOT);
        if (!containsAnyKeyword(combinedLower, ANIME_DESC_KEYWORDS)
                && containsAnyKeyword(description, DOMESTIC_DESC_KEYWORDS)) {
            return true;
        }
        return false;
    }

    private boolean containsAnyKeyword(String text, String[] keywords) {
        if (isBlank(text) || keywords == null) {
            return false;
        }
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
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
        return activeFilter.equals(chooseFirstNonBlank(record.animeName, ""));
    }

    private void renderFilteredRecords() {
        layoutDiaryRecords.removeAllViews();
        String query = etDiarySearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        boolean hasFilter = !FILTER_ALL.equals(activeFilter);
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
            if (matchesQuery && matchesActiveFilter(record)) {
                records.add(record);
            }
        }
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
            renderEmptyState(
                    "✦ NO MATCHES",
                    "没有找到匹配的日记",
                    "可以换个关键词试试，或一键清空当前搜索与筛选条件。",
                    "清空筛选并查看全部"
            );
            return;
        }
        if (records.isEmpty()) {
            renderEmptyState(
                    "✦ PILGRIMAGE ALBUM",
                    "还没有巡礼记录",
                    "去首页拍摄或选择一张风景图，保存你的第一张圣地巡礼票根吧。",
                    "去首页识图"
            );
            return;
        }

        cardDiaryEmpty.setVisibility(View.GONE);
        scrollDiaryContent.setVisibility(View.VISIBLE);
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
    }

    private View createGridRecordCard(LayoutInflater inflater, LinearLayout parent, PilgrimRecord record) {
        View card = inflater.inflate(R.layout.item_pilgrim_grid, parent, false);
        ShapeableImageView ivPhoto = card.findViewById(R.id.ivGridPhoto);
        TextView tvModeBadge = card.findViewById(R.id.tvGridModeBadge);
        TextView tvTitle = card.findViewById(R.id.tvGridTitle);
        TextView tvLocation = card.findViewById(R.id.tvGridLocation);
        boolean domestic = isDomesticRecord(record);
        if (tvModeBadge != null) {
            tvModeBadge.setText(domestic ? "✦ 国内" : "✦ 动漫");
            tvModeBadge.setBackgroundResource(domestic
                    ? R.drawable.bg_diary_badge_domestic
                    : R.drawable.bg_diary_badge_anime);
        }
        tvTitle.setText(chooseFirstNonBlank(record.animeName, record.locationName, "未命名记录"));
        tvLocation.setText(chooseFirstNonBlank(record.locationName, "地点待补充"));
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
        ShapeableImageView ivDetailPhoto = detailView.findViewById(R.id.ivDetailPhoto);
        TextView tvDetailAnimeTitle = detailView.findViewById(R.id.tvDetailAnimeTitle);
        TextView tvDetailLocation = detailView.findViewById(R.id.tvDetailLocation);
        TextView tvDetailTime = detailView.findViewById(R.id.tvDetailTime);
        TextView tvDetailDescription = detailView.findViewById(R.id.tvDetailDescription);
        MaterialButton btnDetailClose = detailView.findViewById(R.id.btnDetailClose);
        MaterialButton btnDetailDelete = detailView.findViewById(R.id.btnDetailDelete);
        MaterialButton btnDetailShareCard = detailView.findViewById(R.id.btnDetailShareCard);

        tvDetailAnimeTitle.setText(chooseFirstNonBlank(record.animeName, record.locationName, "未命名记录"));
        tvDetailLocation.setText(chooseFirstNonBlank(record.locationName, "地点待补充"));
        tvDetailTime.setText(getString(R.string.diary_record_time_prefix) + formatTimestamp(record.timestamp));
        tvDetailDescription.setText(chooseFirstNonBlank(
                record.description,
                getString(R.string.diary_record_description_placeholder)
        ));
        bindRecordImage(ivDetailPhoto, record);
        AppThemeStyler.applyToBottomSheet(this, detailView);

        if (btnDetailShareCard != null) {
            UiMotionHelper.attachSpringPress(btnDetailShareCard);
            btnDetailShareCard.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                shareCommemorativePostcard(record);
            });
        }
        btnDetailClose.setOnClickListener(view -> sheetDialog.dismiss());
        btnDetailDelete.setOnClickListener(view -> {
            sheetDialog.dismiss();
            confirmDeleteRecord(record);
        });

        sheetDialog.setContentView(detailView);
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

    private void confirmDeleteRecord(PilgrimRecord record) {
        new MaterialAlertDialogBuilder(this)
                .setTitle("删除这条日记？")
                .setMessage("删除后无法从本地日记中恢复。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> deleteRecord(record))
                .show();
    }

    private void deleteRecord(PilgrimRecord record) {
        backgroundExecutor.execute(() -> {
            try {
                AppDatabase.getInstance(PilgrimDiaryActivity.this)
                        .pilgrimDao()
                        .deleteById(record.id);
                deletePrivateDiaryImage(record.localImageUri);
                runSafelyOnUiThread(() -> {
                    Toast.makeText(PilgrimDiaryActivity.this, "已删除这条日记", Toast.LENGTH_SHORT).show();
                    loadRecords();
                });
            } catch (Exception e) {
                runSafelyOnUiThread(() -> Toast.makeText(
                        PilgrimDiaryActivity.this,
                        "删除失败，请稍后重试",
                        Toast.LENGTH_SHORT
                ).show());
            }
        });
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
        Toast.makeText(this, "正在绘制拍立得纪念卡…", Toast.LENGTH_SHORT).show();
        backgroundExecutor.execute(() -> {
            try {
                File cardFile = PilgrimPostcardGenerator.generatePostcardPng(PilgrimDiaryActivity.this, record);
                Uri fileUri = FileProvider.getUriForFile(
                        PilgrimDiaryActivity.this,
                        getPackageName() + ".fileprovider",
                        cardFile
                );
                Intent shareIntent = new Intent(Intent.ACTION_SEND);
                shareIntent.setType("image/png");
                shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
                shareIntent.putExtra(Intent.EXTRA_SUBJECT, "LiveCamera 圣地巡礼纪念卡");
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runSafelyOnUiThread(() -> startActivity(Intent.createChooser(shareIntent, "保存或分享巡礼纪念卡")));
            } catch (Exception e) {
                runSafelyOnUiThread(() -> Toast.makeText(
                        PilgrimDiaryActivity.this,
                        "纪念卡生成失败，请稍后重试",
                        Toast.LENGTH_SHORT
                ).show());
            }
        });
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

    private void bindRecordImage(ShapeableImageView imageView, PilgrimRecord record) {
        boolean hasLocalImage = !isBlank(record.localImageUri);
        boolean hasReferenceImage = !isBlank(record.referenceImageUrl);
        if (!hasLocalImage && !hasReferenceImage) {
            imageView.setVisibility(View.GONE);
            return;
        }

        imageView.setVisibility(View.VISIBLE);
        RequestBuilder<Drawable> requestBuilder;
        if (hasLocalImage) {
            requestBuilder = Glide.with(this)
                    .load(Uri.parse(record.localImageUri))
                    .centerCrop();
            if (hasReferenceImage) {
                requestBuilder = requestBuilder.error(
                        Glide.with(this)
                                .load(record.referenceImageUrl)
                                .centerCrop()
                );
            }
        } else {
            requestBuilder = Glide.with(this)
                    .load(record.referenceImageUrl)
                    .centerCrop();
        }
        if (imageView.getId() == R.id.ivDetailPhoto) {
            requestBuilder = requestBuilder.fitCenter();
            if (hasLocalImage && hasReferenceImage) {
                requestBuilder = requestBuilder.error(Glide.with(this).load(record.referenceImageUrl).fitCenter());
            }
        }
        requestBuilder.into(imageView);
    }

    private void renderEmptyState(String badgeText, String title, String message, String ctaLabel) {
        scrollDiaryContent.setVisibility(View.GONE);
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
        if (loading) {
            tvDiaryCount.setText("正在加载日记…");
        }
        pbDiaryLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        tvDiaryLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (btnExportDiary != null) {
            btnExportDiary.setEnabled(!loading && !currentRecords.isEmpty());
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
        btnExportDiary.setEnabled(!currentRecords.isEmpty());
    }

    private String formatTimestamp(long timestamp) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(timestamp);
    }

    private String formatShortDate(long timestamp) {
        return new SimpleDateFormat("yyyy.MM.dd", Locale.getDefault()).format(timestamp);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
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
