package com.example.livecamera;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

public class SettingsActivity extends AppCompatActivity {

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

    private SharedPreferences settings;
    private VisionSettings visionSettings;
    private TourInfoApiClient visionCatalogClient;
    private MaterialCardView rowDefaultMode;
    private MaterialCardView rowVisionModel;
    private MaterialCardView rowVisionThinking;
    private MaterialCardView rowPreviewMode;
    private MaterialCardView rowRecognitionDebug;
    private MaterialCardView rowSaveAction;
    private MaterialCardView rowColorTheme;
    private MaterialCardView rowManagementBackend;
    private MaterialCardView rowFeatureGuide;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_settings);
        settings = getSharedPreferences(TourManagementBackendConfig.PREFS_NAME, MODE_PRIVATE);
        visionSettings = new VisionSettings(this);
        applyWindowInsets();
        bindViews();
        initListeners();
        refreshSettingRows();
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainSettings));
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainSettings), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private void bindViews() {
        MaterialButton btnSettingsBack = findViewById(R.id.btnSettingsBack);
        btnSettingsBack.setOnClickListener(view -> finish());
        rowDefaultMode = findViewById(R.id.rowDefaultMode);
        rowVisionModel = findViewById(R.id.rowVisionModel);
        rowVisionThinking = findViewById(R.id.rowVisionThinking);
        rowPreviewMode = findViewById(R.id.rowPreviewMode);
        rowRecognitionDebug = findViewById(R.id.rowRecognitionDebug);
        rowSaveAction = findViewById(R.id.rowSaveAction);
        rowColorTheme = findViewById(R.id.rowColorTheme);
        rowManagementBackend = findViewById(R.id.rowManagementBackend);
        rowManagementBackend.setVisibility(BuildConfig.DEBUG ? View.VISIBLE : View.GONE);
        findViewById(R.id.tvBackendSettingsHeading).setVisibility(BuildConfig.DEBUG ? View.VISIBLE : View.GONE);
        rowFeatureGuide = findViewById(R.id.rowFeatureGuide);
    }

    private void initListeners() {
        rowDefaultMode.setOnClickListener(view -> chooseDefaultMode());
        rowVisionModel.setOnClickListener(view -> loadVisionModels());
        rowVisionThinking.setOnClickListener(view -> chooseVisionThinking());
        rowPreviewMode.setOnClickListener(view -> choosePreviewMode());
        rowRecognitionDebug.setOnClickListener(view -> toggleRecognitionDebugInfo());
        rowSaveAction.setOnClickListener(view -> chooseSaveAction());
        rowColorTheme.setOnClickListener(view -> chooseColorTheme());
        rowManagementBackend.setOnClickListener(view -> openManagementBackendDialog());
        rowFeatureGuide.setOnClickListener(view -> startActivity(new Intent(this, FeatureGuideActivity.class)));
    }

    private void refreshSettingRows() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        bindSettingRow(
                rowDefaultMode,
                R.drawable.ic_sparkles_auto,
                "默认识别模式",
                "控制首页启动后优先使用的识别入口",
                getDefaultModeLabel(getDefaultModeValue()),
                null
        );
        bindSettingRow(rowVisionModel, R.drawable.ic_sparkles_auto, "识图模型",
                "更改后，下一次识图或作品复匹配时生效", visionSettings.modelLabel(), null);
        bindSettingRow(rowVisionThinking, R.drawable.ic_settings_tune, "模型深度思考",
                "开启后通常需要更长时间，可能影响候选结果", visionThinkingLabel(), null);
        bindSettingRow(
                rowPreviewMode,
                R.drawable.ic_gallery_photo,
                "图片预览方式",
                "完整显示适合确认构图，填充裁剪更像封面",
                getPreviewModeLabel(getPreviewModeValue()),
                null
        );
        bindSettingRow(
                rowRecognitionDebug,
                R.drawable.ic_settings_tune,
                "识别调试信息",
                "显示候选排序来源、纠正命中和后台学习推荐依据",
                getRecognitionDebugLabel(),
                null
        );
        bindSettingRow(
                rowSaveAction,
                R.drawable.ic_diary_book,
                "保存后动作",
                "记录打卡成功后是否自动打开巡礼日记",
                getSaveActionLabel(getSaveActionValue()),
                null
        );
        bindSettingRow(
                rowColorTheme,
                R.drawable.ic_anime_aperture,
                "颜色主题",
                "全局切换星穹蓝紫、清爽青绿、暖色旅行与夜巡深色模式",
                getColorThemeLabel(getColorThemeValue()),
                palette.primary
        );
        bindSettingRow(
                rowManagementBackend,
                R.drawable.ic_route_plan,
                "后台连接",
                "用于账号登录、费用统计和系统增强数据同步",
                getManagementBackendLabel(),
                null
        );
        bindSettingRow(
                rowFeatureGuide,
                R.drawable.ic_info_spark,
                "功能介绍",
                "查看识别流程、模式说明和日记导出方法",
                "查看指南",
                null
        );
    }

    private void bindSettingRow(
            MaterialCardView row,
            int iconResId,
            String title,
            String summary,
            String value,
            Integer swatchColor
    ) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        android.widget.ImageView ivIcon = row.findViewById(R.id.ivSettingIcon);
        View swatch = row.findViewById(R.id.vSettingSwatch);
        TextView tvTitle = row.findViewById(R.id.tvSettingTitle);
        TextView tvSummary = row.findViewById(R.id.tvSettingSummary);
        TextView tvValue = row.findViewById(R.id.tvSettingValue);
        if (ivIcon != null) {
            ivIcon.setImageResource(iconResId);
            ivIcon.setImageTintList(android.content.res.ColorStateList.valueOf(palette.primary));
            android.graphics.drawable.GradientDrawable iconBg = new android.graphics.drawable.GradientDrawable();
            iconBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
            iconBg.setCornerRadius(Math.round(12 * getResources().getDisplayMetrics().density));
            iconBg.setColor(palette.softPrimaryBg);
            ivIcon.setBackground(iconBg);
        }
        if (swatch != null) {
            if (swatchColor != null) {
                swatch.setVisibility(View.VISIBLE);
                android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
                dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                dot.setColor(swatchColor);
                swatch.setBackground(dot);
            } else {
                swatch.setVisibility(View.GONE);
            }
        }
        tvTitle.setText(title);
        tvSummary.setText(summary);
        tvValue.setText(value);
        row.setContentDescription(title + "，" + value);
    }

    private void chooseDefaultMode() {
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "默认识别模式",
                "选择打开首页时默认激活的识别入口",
                new String[] {"自动判断", "动漫巡礼", "国内旅行"},
                new String[] {"AI 根据图片内容自动分流最合适的链路", "优先保留番剧圣地巡礼与原片分镜比对", "专注中国景点与城市地标明信片导览"},
                new String[] {"AUTO", "ANIME", "DOMESTIC"},
                getDefaultModeValue(),
                selected -> {
                    settings.edit().putString(PREF_DEFAULT_MODE, selected).apply();
                    refreshSettingRows();
                    Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void loadVisionModels() {
        if (visionCatalogClient != null) return;
        visionCatalogClient = TourManagementBackendConfig.newClient(this);
        bindSettingRow(rowVisionModel, R.drawable.ic_sparkles_auto, "识图模型",
                "正在获取服务器支持的模型", "加载中…", null);
        try {
            visionCatalogClient.getVisionOptions(new TourInfoApiClient.ApiCallback<VisionSettings.Catalog>() {
                @Override
                public void onSuccess(VisionSettings.Catalog catalog) {
                    runOnUiThread(() -> finishLoadingVisionModels(catalog));
                }

                @Override
                public void onFailure(@NonNull Exception exception) {
                    runOnUiThread(() -> finishLoadingVisionModels(null));
                }
            });
        } catch (RuntimeException exception) {
            finishLoadingVisionModels(null);
        }
    }

    private void finishLoadingVisionModels(VisionSettings.Catalog catalog) {
        visionCatalogClient = null;
        if (isFinishing() || isDestroyed()) return;
        refreshSettingRows();
        List<String> labels = new ArrayList<>();
        List<String> descriptions = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        labels.add("跟随服务器");
        descriptions.add(catalog == null ? "模型列表暂时无法获取，可以恢复为服务器默认"
                : "当前默认：" + valueOrDefault(catalog.default_label, "服务器默认模型"));
        ids.add(VisionSettings.DEFAULT);
        if (catalog != null && catalog.items != null) {
            for (VisionSettings.Option option : catalog.items) {
                if (option == null || option.id == null || option.id.trim().isEmpty()
                        || option.label == null || option.label.trim().isEmpty() || ids.contains(option.id)) {
                    continue;
                }
                ids.add(option.id);
                labels.add(option.label);
                descriptions.add(valueOrDefault(option.description, ""));
            }
        }
        AppThemeStyler.showChoiceBottomSheet(this, "识图模型", "选择用于识别地点和作品的模型",
                labels.toArray(new String[0]), descriptions.toArray(new String[0]),
                ids.toArray(new String[0]), visionSettings.profile(), selected -> {
                    visionSettings.setProfile(selected, labels.get(ids.indexOf(selected)));
                    refreshSettingRows();
                });
    }

    private void chooseVisionThinking() {
        AppThemeStyler.showChoiceBottomSheet(this, "模型深度思考", "设置下一次识图的思考模式",
                new String[] {"跟随服务器", "关闭", "开启"},
                new String[] {"由服务器使用推荐配置", "优先缩短等待时间", "多分析画面线索，等待可能更长"},
                new String[] {VisionSettings.DEFAULT, VisionSettings.DISABLED, VisionSettings.ENABLED},
                visionSettings.thinking(), selected -> {
                    visionSettings.setThinking(selected);
                    refreshSettingRows();
                });
    }

    private String visionThinkingLabel() {
        switch (visionSettings.thinking()) {
            case VisionSettings.ENABLED: return "开启";
            case VisionSettings.DISABLED: return "关闭";
            default: return "跟随服务器";
        }
    }

    @Override
    protected void onDestroy() {
        if (visionCatalogClient != null) visionCatalogClient.cancelAll();
        super.onDestroy();
    }

    private void choosePreviewMode() {
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "图片预览方式",
                "调整首页取景框展示上传照片的裁切比例",
                new String[] {"完整显示", "填充裁剪"},
                new String[] {"完整保留原始画面边缘，方便确认构图细节", "沉浸式铺满取景框，封面视觉更统一"},
                new String[] {PREVIEW_FIT, PREVIEW_FILL},
                getPreviewModeValue(),
                selected -> {
                    settings.edit().putString(PREF_PREVIEW_MODE, selected).apply();
                    refreshSettingRows();
                    Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void chooseSaveAction() {
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "保存后动作",
                "记录打卡成功后希望 APP 执行的下一步",
                new String[] {"停留当前页", "保存后打开巡礼日记"},
                new String[] {"继续查看当前结果、对照原片或地图导航", "打卡后自动跳转巡礼手帐查看新生成的票根"},
                new String[] {SAVE_ACTION_STAY, SAVE_ACTION_OPEN_DIARY},
                getSaveActionValue(),
                selected -> {
                    settings.edit().putString(PREF_SAVE_ACTION, selected).apply();
                    refreshSettingRows();
                    Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void chooseColorTheme() {
        AppThemeStyler.showColorThemeBottomSheet(this, getColorThemeValue(), selected -> {
            settings.edit().putString(PREF_COLOR_THEME, selected).apply();
            refreshSettingRows();
            AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainSettings));
            Toast.makeText(this, "主题已切换：" + getColorThemeLabel(selected), Toast.LENGTH_SHORT).show();
        });
    }

    private void toggleRecognitionDebugInfo() {
        boolean enabled = !isRecognitionDebugEnabled();
        settings.edit().putBoolean(PREF_RECOGNITION_DEBUG_INFO, enabled).apply();
        refreshSettingRows();
        Toast.makeText(this, enabled ? "识别调试信息已开启" : "识别调试信息已关闭", Toast.LENGTH_SHORT).show();
    }

    private void openManagementBackendDialog() {
        String[] actions = new String[] {"编辑后台地址", "恢复默认服务地址", "测试当前连接"};
        new MaterialAlertDialogBuilder(this)
                .setTitle("后台连接")
                .setMessage("当前地址：\n" + TourManagementBackendConfig.resolveBaseUrl(this))
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        showBackendEditDialog();
                    } else if (which == 1) {
                        TourManagementBackendConfig.clearOverride(this);
                        refreshSettingRows();
                        Toast.makeText(this, "已恢复默认服务地址 后台", Toast.LENGTH_SHORT).show();
                    } else {
                        testManagementBackendConnection();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showBackendEditDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(TourManagementBackendConfig.resolveBaseUrl(this));
        input.setSelection(input.getText().length());
        input.setHint(TourManagementBackendConfig.DEFAULT_PUBLIC_BASE_URL);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, padding / 2);
        new MaterialAlertDialogBuilder(this)
                .setTitle("编辑后台地址")
                .setView(input)
                .setPositiveButton("保存", (dialog, which) -> {
                    String value = input.getText() == null ? "" : input.getText().toString();
                    if (!TourManagementBackendConfig.isValidHttpUrl(value)) {
                        Toast.makeText(this, "地址无效，请填写 http 或 https 地址", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    TourManagementBackendConfig.saveOverride(this, value);
                    refreshSettingRows();
                    Toast.makeText(this, "后台地址已保存，重新进入账号页后生效", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void testManagementBackendConnection() {
        String baseUrl = TourManagementBackendConfig.resolveBaseUrl(this);
        TourInfoApiClient client = new TourInfoApiClient(this, baseUrl);
        client.getRecognitionAssist("Tokyo", TourAuthSession.LOCAL_APP_USER_ID, new TourInfoApiClient.ApiCallback<TourRecognitionAssistResponse>() {
            @Override
            public void onSuccess(TourRecognitionAssistResponse data) {
                runOnUiThread(() -> {
                    client.cancelAll();
                    Toast.makeText(SettingsActivity.this, "后台连接正常：" + TourManagementBackendConfig.shortLabel(baseUrl), Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                runOnUiThread(() -> {
                    client.cancelAll();
                    Toast.makeText(SettingsActivity.this, "后台连接失败：" + valueOrDefault(exception.getMessage(), "无法连接"), Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void showChoiceDialog(String title, String[] labels, String[] values, String currentValue, String prefKey) {
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(currentValue)) {
                checked = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    int safeIndex = Math.max(0, Math.min(which, values.length - 1));
                    settings.edit().putString(prefKey, values[safeIndex]).apply();
                    refreshSettingRows();
                    AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainSettings));
                    Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String getDefaultModeValue() {
        return settings.getString(PREF_DEFAULT_MODE, "AUTO");
    }

    private String getPreviewModeValue() {
        return settings.getString(PREF_PREVIEW_MODE, PREVIEW_FILL);
    }

    private String getSaveActionValue() {
        return settings.getString(PREF_SAVE_ACTION, SAVE_ACTION_STAY);
    }

    private String getColorThemeValue() {
        return settings.getString(PREF_COLOR_THEME, THEME_DEFAULT);
    }

    private boolean isRecognitionDebugEnabled() {
        return settings.getBoolean(PREF_RECOGNITION_DEBUG_INFO, false);
    }

    private String getRecognitionDebugLabel() {
        return isRecognitionDebugEnabled() ? "开启" : "关闭";
    }

    private String getManagementBackendLabel() {
        String suffix = TourManagementBackendConfig.hasOverride(this) ? "自定义" : "默认";
        return TourManagementBackendConfig.shortLabel(TourManagementBackendConfig.resolveBaseUrl(this)) + " · " + suffix;
    }

    private String getDefaultModeLabel(String value) {
        if ("ANIME".equals(value)) {
            return "动漫巡礼";
        }
        if ("DOMESTIC".equals(value)) {
            return "国内旅行";
        }
        return "自动判断";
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

    private String valueOrDefault(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
