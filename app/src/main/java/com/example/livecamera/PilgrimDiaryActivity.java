package com.example.livecamera;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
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
import java.util.ArrayList;
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PilgrimDiaryActivity extends AppCompatActivity {

    private static final String PRIVATE_DIARY_DIR_NAME = "livecamera_diary";

    private final ExecutorService backgroundExecutor = Executors.newSingleThreadExecutor();
    private final List<PilgrimRecord> currentRecords = new ArrayList<>();

    private android.widget.EditText etDiarySearch;
    private MaterialButton btnDiaryBack;
    private MaterialButton btnExportDiary;
    private MaterialButton btnDiaryLayoutToggle;
    private MaterialButton btnDiaryClearSearch;
    private MaterialButton btnDiaryEmptyAction;
    private TextView tvDiaryCount;
    private TextView tvDiaryWorkStats;
    private boolean isGridMode;
    private boolean diaryLoadFailed;
    private ProgressBar pbDiaryLoading;
    private TextView tvDiaryLoading;
    private MaterialCardView cardDiaryEmpty;
    private TextView tvDiaryEmptyTitle;
    private TextView tvDiaryEmptyMessage;
    private View scrollDiaryContent;
    private LinearLayout layoutDiaryRecords;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_pilgrim_diary);
        applyWindowInsets();
        bindViews();
        initListeners();
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainDiary));
        loadRecords();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        backgroundExecutor.shutdownNow();
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainDiary), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets keyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(systemBars.left, systemBars.top, systemBars.right,
                    Math.max(systemBars.bottom, keyboard.bottom));
            return insets;
        });
    }

    private void bindViews() {
        etDiarySearch = findViewById(R.id.etDiarySearch);
        btnDiaryBack = findViewById(R.id.btnDiaryBack);
        btnExportDiary = findViewById(R.id.btnExportDiary);
        btnDiaryLayoutToggle = findViewById(R.id.btnDiaryLayoutToggle);
        btnDiaryClearSearch = findViewById(R.id.btnDiaryClearSearch);
        btnDiaryEmptyAction = findViewById(R.id.btnDiaryEmptyAction);
        tvDiaryCount = findViewById(R.id.tvDiaryCount);
        tvDiaryWorkStats = findViewById(R.id.tvDiaryWorkStats);
        pbDiaryLoading = findViewById(R.id.pbDiaryLoading);
        tvDiaryLoading = findViewById(R.id.tvDiaryLoading);
        cardDiaryEmpty = findViewById(R.id.cardDiaryEmpty);
        tvDiaryEmptyTitle = findViewById(R.id.tvDiaryEmptyTitle);
        tvDiaryEmptyMessage = findViewById(R.id.tvDiaryEmptyMessage);
        scrollDiaryContent = findViewById(R.id.scrollDiaryContent);
        layoutDiaryRecords = findViewById(R.id.layoutDiaryRecords);
    }

    private void initListeners() {
        etDiarySearch.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderFilteredRecords();
            }
            public void afterTextChanged(android.text.Editable s) { }
        });
        btnDiaryClearSearch.setOnClickListener(view -> clearDiarySearch());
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
        UiMotionHelper.attachSpringPress(btnDiaryBack);
        btnDiaryEmptyAction.setOnClickListener(view -> {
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
        btnDiaryBack.setOnClickListener(view -> finish());
        btnExportDiary.setOnClickListener(view -> showExportFormatDialog());
    }

    private void clearDiarySearch() {
        etDiarySearch.setText("");
        etDiarySearch.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(etDiarySearch.getWindowToken(), 0);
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
                    tvDiaryCount.setText("日记暂时未加载");
                    renderEmptyState(
                            getString(R.string.diary_load_failed),
                            getString(R.string.diary_empty_message)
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
        updateExportButtonState();
        renderFilteredRecords();
    }

    private void renderFilteredRecords() {
        layoutDiaryRecords.removeAllViews();
        String query = etDiarySearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        btnDiaryClearSearch.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
        List<PilgrimRecord> records = new ArrayList<>();
        for (PilgrimRecord record : currentRecords) {
            String searchable = (chooseFirstNonBlank(record.animeName, "") + " "
                    + chooseFirstNonBlank(record.locationName, "")).toLowerCase(Locale.ROOT);
            if (query.isEmpty() || searchable.contains(query)) {
                records.add(record);
            }
        }
        tvDiaryCount.setText(query.isEmpty()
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
            renderEmptyState("没有匹配的日记", "");
            return;
        }
        if (records.isEmpty()) {
            renderEmptyState(
                    getString(R.string.diary_empty_title),
                    getString(R.string.diary_empty_message)
            );
            return;
        }

        cardDiaryEmpty.setVisibility(View.GONE);
        scrollDiaryContent.setVisibility(View.VISIBLE);
        LayoutInflater inflater = LayoutInflater.from(this);
        if (isGridMode) {
            int gap = Math.round(10 * getResources().getDisplayMetrics().density);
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
    }

    private View createGridRecordCard(LayoutInflater inflater, LinearLayout parent, PilgrimRecord record) {
        View card = inflater.inflate(R.layout.item_pilgrim_grid, parent, false);
        ShapeableImageView ivPhoto = card.findViewById(R.id.ivGridPhoto);
        TextView tvTitle = card.findViewById(R.id.tvGridTitle);
        TextView tvLocation = card.findViewById(R.id.tvGridLocation);
        tvTitle.setText(chooseFirstNonBlank(record.animeName, record.locationName, "未命名记录"));
        tvLocation.setText(chooseFirstNonBlank(record.locationName, "地点待补充"));
        bindRecordImage(ivPhoto, record);
        if (ivPhoto.getVisibility() != View.VISIBLE) {
            ivPhoto.setVisibility(View.VISIBLE);
            ivPhoto.setImageResource(R.drawable.illustration_journey_anime);
            ivPhoto.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        }
        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(v -> showRecordDetail(record));
        return card;
    }

    private void bindRecordView(View itemView, PilgrimRecord record) {
        ShapeableImageView ivRecordPhoto = itemView.findViewById(R.id.ivRecordPhoto);
        TextView tvRecordAnimeTitle = itemView.findViewById(R.id.tvRecordAnimeTitle);
        TextView tvRecordLocation = itemView.findViewById(R.id.tvRecordLocation);
        TextView tvRecordTime = itemView.findViewById(R.id.tvRecordTime);
        TextView tvRecordDescription = itemView.findViewById(R.id.tvRecordDescription);
        MaterialButton btnDeleteRecord = itemView.findViewById(R.id.btnDeleteRecord);

        tvRecordAnimeTitle.setText(chooseFirstNonBlank(record.animeName, record.locationName, "未命名记录"));
        tvRecordLocation.setText(chooseFirstNonBlank(record.locationName, "地点待补充"));
        tvRecordTime.setText(formatTimestamp(record.timestamp));
        tvRecordDescription.setText(chooseFirstNonBlank(
                record.description,
                getString(R.string.diary_record_description_placeholder)
        ));

        bindRecordImage(ivRecordPhoto, record);
        itemView.setOnClickListener(view -> showRecordDetail(record));
        itemView.findViewById(R.id.btnRecordDetail).setOnClickListener(view -> showRecordDetail(record));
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
                bottomSheet.setBackgroundColor(android.graphics.Color.TRANSPARENT);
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

    private void renderEmptyState(String title, String message) {
        scrollDiaryContent.setVisibility(View.GONE);
        cardDiaryEmpty.setVisibility(View.VISIBLE);
        tvDiaryEmptyTitle.setText(title);
        tvDiaryEmptyMessage.setText(message);
        btnDiaryEmptyAction.setText(diaryLoadFailed ? "重新加载"
                : currentRecords.isEmpty() ? "去识别图片" : "查看全部日记");
    }

    private void showLoading(boolean loading) {
        etDiarySearch.setEnabled(!loading);
        btnDiaryClearSearch.setEnabled(!loading);
        if (loading) tvDiaryCount.setText("正在加载日记…");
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
