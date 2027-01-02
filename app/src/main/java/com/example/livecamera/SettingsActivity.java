package com.example.livecamera;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    private View layoutSettingsHeader;
    private View scrollSettingsContent;
    private View rowDefaultMode;
    private View rowVisionModel;
    private View rowVisionThinking;
    private View rowPreviewMode;
    private View rowRecognitionDebug;
    private MaterialSwitch swRecognitionDebug;
    private View rowShareAutoIdentify;
    private MaterialSwitch swShareAutoIdentify;
    private View rowScreenshotBanner;
    private MaterialSwitch swScreenshotBanner;
    private View rowAddHomeWidget;
    private View rowAddPolaroidWidget;
    private View rowAddSolarWidget;
    private View rowSaveAction;
    private View rowColorTheme;
    private View dividerManagementBackend;
    private View rowManagementBackend;
    private View rowAgentSettings;
    private View rowDiaryBackupRestore;
    private View rowSystemTtsSettings;
    private View rowFeatureGuide;
    private View rowMapServicePolicy;
    private boolean updatingDebugSwitch;
    private boolean backupTaskRunning;
    private final ExecutorService backupExecutor = Executors.newSingleThreadExecutor();
    @Nullable
    private ActivityResultLauncher<String> screenshotPermissionLauncher;
    @Nullable
    private ActivityResultLauncher<String> createBackupZipLauncher;
    @Nullable
    private ActivityResultLauncher<String[]> openBackupZipLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_settings);
        settings = getSharedPreferences(TourManagementBackendConfig.PREFS_NAME, MODE_PRIVATE);
        visionSettings = new VisionSettings(this);
        screenshotPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted || RecentScreenshotDetector.hasReadMediaPermission(this)) {
                        ShareIntentHelper.setRecentScreenshotBannerEnabled(settings, true);
                        Toast.makeText(this, "已开启前景截屏快速载入", Toast.LENGTH_SHORT).show();
                    } else {
                        ShareIntentHelper.setRecentScreenshotBannerEnabled(settings, false);
                        Toast.makeText(this, "未授予相册读取权限，暂无法感知最近截屏", Toast.LENGTH_SHORT).show();
                    }
                    refreshSettingRows();
                }
        );
        createBackupZipLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument(PilgrimBackupRestoreHelper.MIME_TYPE_ZIP),
                uri -> {
                    if (uri != null) {
                        performDiaryBackupExport(uri);
                    }
                }
        );
        openBackupZipLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(),
                uri -> {
                    if (uri != null) {
                        performDiaryBackupRestore(uri);
                    }
                }
        );
        bindViews();
        applyWindowInsets();
        initListeners();
        refreshSettingRows();
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainSettings));
        ViewCompat.requestApplyInsets(findViewById(R.id.mainSettings));
    }

    private void applyWindowInsets() {
        final int headerStart = layoutSettingsHeader.getPaddingStart();
        final int headerTop = layoutSettingsHeader.getPaddingTop();
        final int headerEnd = layoutSettingsHeader.getPaddingEnd();
        final int headerBottom = layoutSettingsHeader.getPaddingBottom();

        final int scrollStart = scrollSettingsContent.getPaddingStart();
        final int scrollTop = scrollSettingsContent.getPaddingTop();
        final int scrollEnd = scrollSettingsContent.getPaddingEnd();
        final int scrollBottom = scrollSettingsContent.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainSettings), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            layoutSettingsHeader.setPaddingRelative(
                    headerStart + systemBars.left,
                    headerTop + systemBars.top,
                    headerEnd + systemBars.right,
                    headerBottom
            );
            scrollSettingsContent.setPaddingRelative(
                    scrollStart + systemBars.left,
                    scrollTop,
                    scrollEnd + systemBars.right,
                    scrollBottom + systemBars.bottom
            );
            return insets;
        });
    }

    private void bindViews() {
        layoutSettingsHeader = findViewById(R.id.layoutSettingsHeader);
        scrollSettingsContent = findViewById(R.id.scrollSettingsContent);
        AppThemeStyler.bindSecondaryHeader(
                this,
                layoutSettingsHeader,
                "应用设置",
                "识别偏好 · 画面与外观",
                null
        );

        rowDefaultMode = findViewById(R.id.rowDefaultMode);
        rowVisionModel = findViewById(R.id.rowVisionModel);
        rowVisionThinking = findViewById(R.id.rowVisionThinking);
        rowPreviewMode = findViewById(R.id.rowPreviewMode);
        rowRecognitionDebug = findViewById(R.id.rowRecognitionDebug);
        swRecognitionDebug = rowRecognitionDebug.findViewById(R.id.swSettingToggle);
        rowShareAutoIdentify = findViewById(R.id.rowShareAutoIdentify);
        swShareAutoIdentify = rowShareAutoIdentify == null ? null : rowShareAutoIdentify.findViewById(R.id.swSettingToggle);
        rowScreenshotBanner = findViewById(R.id.rowScreenshotBanner);
        swScreenshotBanner = rowScreenshotBanner == null ? null : rowScreenshotBanner.findViewById(R.id.swSettingToggle);
        rowAddHomeWidget = findViewById(R.id.rowAddHomeWidget);
        rowAddPolaroidWidget = findViewById(R.id.rowAddPolaroidWidget);
        rowAddSolarWidget = findViewById(R.id.rowAddSolarWidget);
        rowSaveAction = findViewById(R.id.rowSaveAction);
        rowColorTheme = findViewById(R.id.rowColorTheme);
        dividerManagementBackend = findViewById(R.id.dividerManagementBackend);
        rowManagementBackend = findViewById(R.id.rowManagementBackend);
        int backendVisibility = BuildConfig.DEBUG ? View.VISIBLE : View.GONE;
        dividerManagementBackend.setVisibility(backendVisibility);
        rowManagementBackend.setVisibility(backendVisibility);
        rowAgentSettings = findViewById(R.id.rowAgentSettings);
        rowDiaryBackupRestore = findViewById(R.id.rowDiaryBackupRestore);
        rowSystemTtsSettings = findViewById(R.id.rowSystemTtsSettings);
        rowFeatureGuide = findViewById(R.id.rowFeatureGuide);
        rowMapServicePolicy = findViewById(R.id.rowMapServicePolicy);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshSettingRows();
    }

    private void initListeners() {
        rowDefaultMode.setOnClickListener(view -> chooseDefaultMode());
        rowVisionModel.setOnClickListener(view -> loadVisionModels());
        rowVisionThinking.setOnClickListener(view -> chooseVisionThinking());
        rowPreviewMode.setOnClickListener(view -> choosePreviewMode());
        if (swRecognitionDebug != null) {
            swRecognitionDebug.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingDebugSwitch) {
                    return;
                }
                UiMotionHelper.tick(buttonView);
                applyRecognitionDebugInfo(isChecked);
            });
        }
        rowRecognitionDebug.setOnClickListener(view -> {
            if (swRecognitionDebug != null) {
                swRecognitionDebug.setChecked(!swRecognitionDebug.isChecked());
            } else {
                applyRecognitionDebugInfo(!isRecognitionDebugEnabled());
            }
        });
        if (swShareAutoIdentify != null) {
            swShareAutoIdentify.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingDebugSwitch) {
                    return;
                }
                UiMotionHelper.tick(buttonView);
                applyShareAutoIdentify(isChecked);
            });
        }
        if (rowShareAutoIdentify != null) {
            rowShareAutoIdentify.setOnClickListener(view -> {
                if (swShareAutoIdentify != null) {
                    swShareAutoIdentify.setChecked(!swShareAutoIdentify.isChecked());
                } else {
                    applyShareAutoIdentify(!ShareIntentHelper.isAutoIdentifyOnShareEnabled(settings));
                }
            });
        }
        if (swScreenshotBanner != null) {
            swScreenshotBanner.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingDebugSwitch) {
                    return;
                }
                UiMotionHelper.tick(buttonView);
                applyScreenshotBannerSetting(isChecked);
            });
        }
        if (rowScreenshotBanner != null) {
            rowScreenshotBanner.setOnClickListener(view -> {
                if (swScreenshotBanner != null) {
                    swScreenshotBanner.setChecked(!swScreenshotBanner.isChecked());
                } else {
                    applyScreenshotBannerSetting(!ShareIntentHelper.isRecentScreenshotBannerEnabled(settings));
                }
            });
        }
        if (rowAddHomeWidget != null) {
            rowAddHomeWidget.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                boolean requested = PilgrimAppWidgetProvider.requestPinWidget(this);
                Toast.makeText(
                        this,
                        requested
                                ? "已请求在桌面添加「巡礼手帐」小组件"
                                : "请在手机桌面双指捏合 → 添加小组件中选择「巡礼手帐」",
                        Toast.LENGTH_SHORT
                ).show();
            });
        }
        if (rowAddPolaroidWidget != null) {
            rowAddPolaroidWidget.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                boolean requested = PilgrimPolaroidWidgetProvider.requestPinWidget(this);
                Toast.makeText(
                        this,
                        requested
                                ? "已请求在桌面添加「圣地拍立得」小组件"
                                : "请在手机桌面双指捏合 → 添加小组件中选择「圣地拍立得」",
                        Toast.LENGTH_SHORT
                ).show();
            });
        }
        if (rowAddSolarWidget != null) {
            rowAddSolarWidget.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                boolean requested = PilgrimSolarWidgetProvider.requestPinWidget(this);
                Toast.makeText(
                        this,
                        requested
                                ? "已请求在桌面添加「黄金追光」小组件"
                                : "请在手机桌面双指捏合 → 添加小组件中选择「黄金追光 · 下一站日照」",
                        Toast.LENGTH_SHORT
                ).show();
            });
        }
        rowSaveAction.setOnClickListener(view -> chooseSaveAction());
        rowColorTheme.setOnClickListener(view -> chooseColorTheme());
        rowManagementBackend.setOnClickListener(view -> openManagementBackendDialog());
        if (rowAgentSettings != null) {
            rowAgentSettings.setOnClickListener(view -> {
                startActivity(new Intent(this, AgentSettingsActivity.class));
                UiMotionHelper.applyForwardTransition(this);
            });
        }
        rowMapServicePolicy.setOnClickListener(view -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://api.xunli.work/map-service")));
            } catch (android.content.ActivityNotFoundException exception) {
                Toast.makeText(this, "无法打开地点服务说明", Toast.LENGTH_SHORT).show();
            }
        });
        if (rowDiaryBackupRestore != null) {
            rowDiaryBackupRestore.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                openDiaryBackupSheet();
            });
        }
        if (rowSystemTtsSettings != null) {
            rowSystemTtsSettings.setOnClickListener(view -> {
                UiMotionHelper.tick(view);
                boolean opened = PilgrimAudioGuideHelper.openSystemTtsSettings(this);
                if (!opened) {
                    Toast.makeText(
                            this,
                            "未找到系统语音设置页，请在系统设置中搜索「文字转语音」",
                            Toast.LENGTH_SHORT
                    ).show();
                }
            });
        }
        rowFeatureGuide.setOnClickListener(view -> {
            startActivity(new Intent(this, FeatureGuideActivity.class));
            UiMotionHelper.applyForwardTransition(this);
        });
    }

    private void refreshSettingRows() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        bindSettingRow(
                rowDefaultMode,
                R.drawable.ic_sparkles_auto,
                "默认识别模式",
                "控制首页启动后优先使用的识别入口",
                getDefaultModeLabel(getDefaultModeValue()),
                null,
                null,
                false
        );
        bindSettingRow(
                rowVisionModel,
                R.drawable.ic_sparkles_auto,
                "识图模型",
                "更改后，下一次识图或重新识别作品时生效",
                visionModelDisplayLabel(),
                "新",
                null,
                false
        );
        bindSettingRow(
                rowVisionThinking,
                R.drawable.ic_settings_tune,
                "识图解析深度",
                "深度解析会分析更多画面线索，耗时略长",
                visionThinkingLabel(),
                null,
                null,
                false
        );
        bindSettingRow(
                rowPreviewMode,
                R.drawable.ic_gallery_photo,
                "图片预览方式",
                "完整显示适合确认构图，填充裁剪更像封面",
                getPreviewModeLabel(getPreviewModeValue()),
                null,
                null,
                false
        );
        bindSettingRow(
                rowSaveAction,
                R.drawable.ic_diary_book,
                "保存后动作",
                "记录打卡成功后是否自动打开巡礼日记",
                getSaveActionLabel(getSaveActionValue()),
                null,
                null,
                false
        );
        bindSettingRow(
                rowColorTheme,
                R.drawable.ic_anime_aperture,
                "颜色主题",
                "全局切换星穹蓝紫、清爽青绿、暖色旅行与夜巡深色",
                getColorThemeLabel(getColorThemeValue()),
                "推荐",
                palette.primary,
                false
        );
        bindSwitchSettingRow(
                rowRecognitionDebug,
                swRecognitionDebug,
                R.drawable.ic_settings_tune,
                "识别调试信息",
                "在结果页展示匹配来源与候选排序详情",
                isRecognitionDebugEnabled()
        );
        if (rowShareAutoIdentify != null) {
            bindSwitchSettingRow(
                    rowShareAutoIdentify,
                    swShareAutoIdentify,
                    R.drawable.ic_share_export,
                    "系统分享自动识图",
                    "从相册、小红书或聊天分享图片进来后，直接开始识别",
                    ShareIntentHelper.isAutoIdentifyOnShareEnabled(settings)
            );
        }
        if (rowScreenshotBanner != null) {
            boolean bannerPrefEnabled = ShareIntentHelper.isRecentScreenshotBannerEnabled(settings);
            boolean hasMediaPerm = RecentScreenshotDetector.hasReadMediaPermission(this);
            String screenshotSubtitle = hasMediaPerm
                    ? "刚截完图切回首页时弹出快速载入胶囊条（纯前景、零后台）"
                    : "需开启相册读取授权，仅在切回首页时感知 90 秒内新截屏";
            bindSwitchSettingRow(
                    rowScreenshotBanner,
                    swScreenshotBanner,
                    R.drawable.ic_gallery_photo,
                    "前景截屏快速载入",
                    screenshotSubtitle,
                    bannerPrefEnabled && hasMediaPerm
            );
        }
        if (rowAddHomeWidget != null) {
            bindSettingRow(
                    rowAddHomeWidget,
                    R.drawable.ic_qs_pilgrim_tile,
                    "4×2 晴空桌面小组件",
                    "在手机桌面展示巡礼足迹与出发进度，支持一键拍照识图",
                    "添加到桌面",
                    "新",
                    null,
                    false
            );
        }
        if (rowAddPolaroidWidget != null) {
            bindSettingRow(
                    rowAddPolaroidWidget,
                    R.drawable.ic_gallery_photo,
                    "2×2 圣地拍立得相框",
                    "在桌面挂出巡礼打卡拍立得照片，点角标可切换下一张",
                    "添加到桌面",
                    "新",
                    null,
                    false
            );
        }
        if (rowAddSolarWidget != null) {
            bindSettingRow(
                    rowAddSolarWidget,
                    R.drawable.ic_compass_domestic,
                    "4×2 黄金追光小组件",
                    "离线推算下一站黄金时刻、日出日落与蓝调时间，一键追光拍",
                    "添加到桌面",
                    "新",
                    null,
                    false
            );
        }
        if (rowAgentSettings != null) {
            AgentModelSettings agentSettings = new AgentModelSettings(this);
            AgentModelSettings.ResolvedEndpoint ep = agentSettings.resolveActiveEndpoint();
            bindSettingRow(
                    rowAgentSettings,
                    R.drawable.ic_agent_compass,
                    "巡礼助手设置",
                    "独立管理对话模型、上下文上限、推理滑块与自定义第三方模型",
                    ep.displayLabel + " · " + agentSettings.getContextWindowDisplayLabel(),
                    "新",
                    null,
                    false
            );
        }
        if (rowDiaryBackupRestore != null) {
            bindSettingRow(
                    rowDiaryBackupRestore,
                    R.drawable.ic_diary_book,
                    "手帐完整备份与恢复",
                    "打包导出日记与实拍照片（.zip），或从备份无损恢复",
                    "管理备份",
                    "安全",
                    null,
                    false
            );
        }
        if (rowSystemTtsSettings != null) {
            bindSettingRow(
                    rowSystemTtsSettings,
                    R.drawable.ic_settings_tune,
                    "系统语音与日语语音包",
                    "切换语音引擎或下载离线日语语音数据",
                    "去设置",
                    "语音",
                    null,
                    false
            );
        }
        bindSettingRow(
                rowFeatureGuide,
                R.drawable.ic_info_spark,
                "功能介绍",
                "查看识别流程、模式说明和日记导出方法",
                "查看指南",
                null,
                null,
                false
        );
        bindSettingRow(rowMapServicePolicy, R.drawable.ic_info_spark, "地点服务条款与隐私",
                "Google Maps 地点查询和导航的数据说明", "查看", null, null, false);
        bindSettingRow(
                rowManagementBackend,
                R.drawable.ic_route_plan,
                "后台连接",
                "用于账号同步与识别服务连接",
                getManagementBackendLabel(),
                null,
                null,
                false
        );
    }

    private void bindSettingRow(
            View row,
            int iconResId,
            String title,
            String subtitle,
            String value,
            @Nullable String badgeText,
            @Nullable Integer swatchColor,
            boolean loading
    ) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        ImageView ivIcon = row.findViewById(R.id.ivSettingIcon);
        View swatch = row.findViewById(R.id.vSettingSwatch);
        ProgressBar pbLoading = row.findViewById(R.id.pbSettingLoading);
        TextView tvTitle = row.findViewById(R.id.tvSettingTitle);
        TextView tvBadge = row.findViewById(R.id.tvSettingBadge);
        TextView tvSubtitle = row.findViewById(R.id.tvSettingSubtitle);
        TextView tvValue = row.findViewById(R.id.tvSettingValue);

        styleSettingIcon(ivIcon, iconResId, palette);

        if (tvBadge != null) {
            if (badgeText != null && !badgeText.trim().isEmpty()) {
                tvBadge.setVisibility(View.VISIBLE);
                tvBadge.setText(badgeText);
                tvBadge.setTextColor(palette.primary);
                GradientDrawable badgeBg = new GradientDrawable();
                badgeBg.setShape(GradientDrawable.RECTANGLE);
                badgeBg.setCornerRadius(dp(99));
                badgeBg.setColor(palette.softPrimaryBg);
                tvBadge.setBackground(badgeBg);
            } else {
                tvBadge.setVisibility(View.GONE);
            }
        }

        if (swatch != null) {
            if (swatchColor != null && !loading) {
                swatch.setVisibility(View.VISIBLE);
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.OVAL);
                dot.setColor(swatchColor);
                swatch.setBackground(dot);
            } else {
                swatch.setVisibility(View.GONE);
            }
        }

        if (pbLoading != null) {
            pbLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
            pbLoading.setIndeterminateTintList(ColorStateList.valueOf(palette.primary));
        }

        tvTitle.setText(title);
        tvSubtitle.setText(subtitle);
        tvValue.setText(value);
        row.setContentDescription(title + "，" + value);
    }

    private void bindSwitchSettingRow(
            View row,
            @Nullable MaterialSwitch toggle,
            int iconResId,
            String title,
            String subtitle,
            boolean checked
    ) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        ImageView ivIcon = row.findViewById(R.id.ivSettingIcon);
        TextView tvTitle = row.findViewById(R.id.tvSettingTitle);
        TextView tvSubtitle = row.findViewById(R.id.tvSettingSubtitle);

        styleSettingIcon(ivIcon, iconResId, palette);
        tvTitle.setText(title);
        tvSubtitle.setText(subtitle);

        if (toggle != null) {
            updatingDebugSwitch = true;
            toggle.setChecked(checked);
            updatingDebugSwitch = false;
        }
        row.setContentDescription(title + "，" + (checked ? "开启" : "关闭"));
    }

    private void styleSettingIcon(@Nullable ImageView ivIcon, int iconResId, @NonNull AppThemeStyler.Palette palette) {
        if (ivIcon == null) {
            return;
        }
        ivIcon.setImageResource(iconResId);
        ivIcon.setImageTintList(ColorStateList.valueOf(palette.primary));
        GradientDrawable iconBg = new GradientDrawable();
        iconBg.setShape(GradientDrawable.RECTANGLE);
        iconBg.setCornerRadius(dp(12));
        iconBg.setColor(palette.softPrimaryBg);
        ivIcon.setBackground(iconBg);
    }

    private void chooseDefaultMode() {
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "默认识别模式",
                "选择打开首页时默认激活的识别入口",
                new String[] {"自动判断", "动漫巡礼", "国内旅行"},
                new String[] {
                        "根据画面内容自动匹配最合适的识别方式",
                        "优先保留番剧圣地巡礼与原片分镜比对",
                        "专注中国景点与城市地标明信片导览"
                },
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
        if (visionCatalogClient != null) {
            return;
        }
        visionCatalogClient = TourManagementBackendConfig.newClient(this);
        bindSettingRow(
                rowVisionModel,
                R.drawable.ic_sparkles_auto,
                "识图模型",
                "正在获取可用的识图方案",
                "获取中…",
                "新",
                null,
                true
        );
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

    private void finishLoadingVisionModels(@Nullable VisionSettings.Catalog catalog) {
        visionCatalogClient = null;
        if (isFinishing() || isDestroyed()) {
            return;
        }
        refreshSettingRows();
        List<String> labels = new ArrayList<>();
        List<String> descriptions = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        labels.add("智能推荐（默认）");
        descriptions.add(catalog == null
                ? "方案列表暂时无法获取，可恢复为智能推荐"
                : "当前默认：" + valueOrDefault(catalog.default_label, "智能推荐"));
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
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "识图方案",
                "选择用于识别地点与作品的识图方案",
                labels.toArray(new String[0]),
                descriptions.toArray(new String[0]),
                ids.toArray(new String[0]),
                visionSettings.profile(),
                selected -> {
                    int selectedIndex = ids.indexOf(selected);
                    String selectedLabel = selectedIndex >= 0 ? labels.get(selectedIndex) : "智能推荐（默认）";
                    visionSettings.setProfile(selected, selectedLabel);
                    refreshSettingRows();
                    Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void chooseVisionThinking() {
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "识图解析深度",
                "设置下一次识图时的画面解析深度",
                new String[] {"自动推荐", "快速识图", "深度解析"},
                new String[] {
                        "根据画面复杂度自动匹配解析深度",
                        "优先缩短等待时间，快速返回结果",
                        "分析更多画面与构图线索，耗时略长"
                },
                new String[] {VisionSettings.DEFAULT, VisionSettings.DISABLED, VisionSettings.ENABLED},
                visionSettings.thinking(),
                selected -> {
                    visionSettings.setThinking(selected);
                    refreshSettingRows();
                    Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private String visionModelDisplayLabel() {
        if (VisionSettings.DEFAULT.equals(visionSettings.profile())) {
            return "智能推荐（默认）";
        }
        String savedLabel = visionSettings.modelLabel();
        if ("跟随服务器".equals(savedLabel)) {
            return "智能推荐（默认）";
        }
        return valueOrDefault(savedLabel, "智能推荐（默认）");
    }

    private String visionThinkingLabel() {
        switch (visionSettings.thinking()) {
            case VisionSettings.ENABLED:
                return "深度解析";
            case VisionSettings.DISABLED:
                return "快速识图";
            default:
                return "自动推荐";
        }
    }

    @Override
    protected void onDestroy() {
        AppFeedbackBarHelper.dismissActive(this, false);
        if (visionCatalogClient != null) {
            visionCatalogClient.cancelAll();
        }
        backupExecutor.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void finish() {
        super.finish();
        UiMotionHelper.applyBackTransition(this);
    }

    private void openDiaryBackupSheet() {
        final android.content.Context appContext = getApplicationContext();
        backupExecutor.execute(() -> {
            int totalRecords = 0;
            int localPhotoCount = 0;
            try {
                PilgrimBackupRestoreHelper.LocalDiaryBackupStats stats =
                        PilgrimBackupRestoreHelper.inspectLocalStats(appContext);
                if (stats != null) {
                    totalRecords = stats.totalRecords;
                    localPhotoCount = stats.localPhotoCount;
                }
            } catch (Exception ignored) {
                // Fall back to zero stats if local store is unavailable
            }
            final int finalTotalRecords = totalRecords;
            final int finalLocalPhotoCount = localPhotoCount;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                PilgrimBackupSheet.show(
                        SettingsActivity.this,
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
                );
            });
        });
    }

    private void launchBackupZipCreate() {
        if (createBackupZipLauncher == null) {
            return;
        }
        try {
            String filename = PilgrimBackupRestoreHelper.buildDefaultBackupFilename(System.currentTimeMillis());
            createBackupZipLauncher.launch(filename);
        } catch (Exception e) {
            AppFeedbackBarHelper.show(this, "未找到可用的系统文件保存器", AppFeedbackBarHelper.Tone.ERROR);
        }
    }

    private void launchBackupZipOpen() {
        if (openBackupZipLauncher == null) {
            return;
        }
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
        backupTaskRunning = true;
        AppFeedbackBarHelper.show(this, "正在打包日记与实拍照片…", AppFeedbackBarHelper.Tone.NEUTRAL);
        final android.content.Context appContext = getApplicationContext();
        backupExecutor.execute(() -> {
            try {
                PilgrimBackupRestoreHelper.ExportSummary summary =
                        PilgrimBackupRestoreHelper.exportToUri(appContext, targetUri);
                runOnUiThread(() -> {
                    backupTaskRunning = false;
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    AppFeedbackBarHelper.show(
                            SettingsActivity.this,
                            "已备份 " + summary.recordCount + " 篇日记（含 " + summary.photoCount + " 张照片）",
                            AppFeedbackBarHelper.Tone.SUCCESS
                    );
                });
            } catch (Exception e) {
                String detail = e.getMessage();
                String errorMsg = (detail == null || detail.trim().isEmpty())
                        ? "备份导出失败，请稍后重试"
                        : ("备份导出失败：" + detail.trim());
                runOnUiThread(() -> {
                    backupTaskRunning = false;
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    AppFeedbackBarHelper.show(
                            SettingsActivity.this,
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
        backupTaskRunning = true;
        AppFeedbackBarHelper.show(this, "正在校验并恢复备份档案…", AppFeedbackBarHelper.Tone.NEUTRAL);
        final android.content.Context appContext = getApplicationContext();
        backupExecutor.execute(() -> {
            try {
                PilgrimBackupRestoreHelper.RestoreSummary summary =
                        PilgrimBackupRestoreHelper.restoreFromUri(appContext, sourceUri);
                PilgrimAppWidgetProvider.requestRefresh(appContext);
                runOnUiThread(() -> {
                    backupTaskRunning = false;
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    AppFeedbackBarHelper.show(
                            SettingsActivity.this,
                            "恢复完成：新增 " + summary.importedCount + " 篇（跳过重复 " + summary.skippedDuplicates + " 篇）",
                            AppFeedbackBarHelper.Tone.SUCCESS
                    );
                });
            } catch (Exception e) {
                String detail = e.getMessage();
                String errorMsg = (detail == null || detail.trim().isEmpty())
                        ? "备份恢复失败，请确认文件格式有效"
                        : ("备份恢复失败：" + detail.trim());
                runOnUiThread(() -> {
                    backupTaskRunning = false;
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    AppFeedbackBarHelper.show(
                            SettingsActivity.this,
                            errorMsg,
                            AppFeedbackBarHelper.Tone.ERROR
                    );
                });
            }
        });
    }

    private void choosePreviewMode() {
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "图片预览方式",
                "调整首页取景框展示上传照片的裁切比例",
                new String[] {"完整显示", "填充裁剪"},
                new String[] {
                        "完整保留原始画面边缘，方便确认构图细节",
                        "沉浸式铺满取景框，封面视觉更统一"
                },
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
                "记录打卡成功后希望执行的下一步",
                new String[] {"停留当前页", "保存后打开巡礼日记"},
                new String[] {
                        "继续查看当前结果、对照原片或地图导航",
                        "打卡后自动跳转巡礼手帐查看新生成的票根"
                },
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
            ViewCompat.requestApplyInsets(findViewById(R.id.mainSettings));
            PilgrimAppWidgetProvider.requestRefresh(this);
            Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
        });
    }

    private void applyRecognitionDebugInfo(boolean enabled) {
        settings.edit().putBoolean(PREF_RECOGNITION_DEBUG_INFO, enabled).apply();
        refreshSettingRows();
        Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
    }

    private void applyShareAutoIdentify(boolean enabled) {
        ShareIntentHelper.setAutoIdentifyOnShareEnabled(settings, enabled);
        refreshSettingRows();
        Toast.makeText(this, enabled ? "系统分享图片后将自动开始识别" : "系统分享图片后将先载入确认", Toast.LENGTH_SHORT).show();
    }

    private void applyScreenshotBannerSetting(boolean enabled) {
        if (enabled && !RecentScreenshotDetector.hasReadMediaPermission(this)) {
            if (screenshotPermissionLauncher != null) {
                screenshotPermissionLauncher.launch(RecentScreenshotDetector.requiredReadPermission());
            }
            return;
        }
        ShareIntentHelper.setRecentScreenshotBannerEnabled(settings, enabled);
        refreshSettingRows();
        Toast.makeText(this, enabled ? "前景截屏快速载入已开启" : "前景截屏快速载入已关闭", Toast.LENGTH_SHORT).show();
    }

    private void openManagementBackendDialog() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        String currentUrl = TourManagementBackendConfig.resolveBaseUrl(this);
        boolean hasOverride = TourManagementBackendConfig.hasOverride(this);

        BottomSheetDialog dialog = new BottomSheetDialog(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(24));

        View handle = new View(this);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(16);
        root.addView(handle, hLp);

        TextView tvTitle = new TextView(this);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText("后台连接");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSub.setText("管理或诊断云端同步与巡礼服务接口");
        tvSub.setTextColor(palette.textSecondary);
        tvSub.setTextSize(12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(14);
        root.addView(tvSub, subLp);

        LinearLayout container = AppThemeStyler.createSheetScrollContainer(this, root);

        TextView tvAddress = new TextView(this);
        tvAddress.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvAddress.setText("当前地址（" + (hasOverride ? "调试覆盖" : "默认线上") + "）：\n" + currentUrl);
        tvAddress.setTextSize(13f);
        tvAddress.setTextColor(palette.textSecondary);
        tvAddress.setTextIsSelectable(true);
        tvAddress.setLineSpacing(dp(3), 1f);
        tvAddress.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable addrBg = new GradientDrawable();
        addrBg.setShape(GradientDrawable.RECTANGLE);
        addrBg.setCornerRadius(dp(12));
        addrBg.setColor(palette.surfaceElevated);
        addrBg.setStroke(dp(1), palette.stroke);
        tvAddress.setBackground(addrBg);
        LinearLayout.LayoutParams addrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addrLp.bottomMargin = dp(12);
        container.addView(tvAddress, addrLp);

        container.addView(createBackendActionButton("编辑后台地址", palette, false, () -> {
            dialog.dismiss();
            showBackendEditDialog();
        }));
        container.addView(createBackendActionButton("恢复默认服务地址", palette, hasOverride, () -> {
            dialog.dismiss();
            TourManagementBackendConfig.clearOverride(this);
            refreshSettingRows();
            Toast.makeText(this, "已恢复默认服务地址", Toast.LENGTH_SHORT).show();
        }));
        container.addView(createBackendActionButton("测试当前连接", palette, false, () -> {
            dialog.dismiss();
            testManagementBackendConnection();
        }));

        MaterialButton btnCancel = new MaterialButton(
                this,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
        );
        btnCancel.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnCancel.setText("取消");
        btnCancel.setAllCaps(false);
        btnCancel.setTextSize(14f);
        btnCancel.setTypeface(btnCancel.getTypeface(), android.graphics.Typeface.BOLD);
        btnCancel.setCornerRadius(dp(16));
        btnCancel.setInsetTop(0);
        btnCancel.setInsetBottom(0);
        btnCancel.setMinHeight(dp(44));
        btnCancel.setMinimumHeight(dp(44));
        btnCancel.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnCancel.setTextColor(palette.textPrimary);
        btnCancel.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnCancel.setStrokeWidth(Math.max(1, dp(1)));
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        cancelLp.topMargin = dp(6);
        UiMotionHelper.attachSpringPress(btnCancel);
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        root.addView(btnCancel, cancelLp);

        AppThemeStyler.applyToBottomSheet(this, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private MaterialButton createBackendActionButton(
            @NonNull String label,
            @NonNull AppThemeStyler.Palette palette,
            boolean emphasized,
            @NonNull Runnable onClick
    ) {
        MaterialButton btn = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        btn.setCornerRadius(dp(14));
        btn.setTextSize(14f);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(44));
        btn.setPadding(dp(14), dp(8), dp(14), dp(8));
        if (emphasized) {
            btn.setTextColor(palette.primary);
            btn.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btn.setStrokeColor(ColorStateList.valueOf(palette.primary));
            btn.setStrokeWidth(dp(1));
        } else {
            btn.setTextColor(palette.textPrimary);
            btn.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
            btn.setStrokeColor(ColorStateList.valueOf(palette.stroke));
            btn.setStrokeWidth(dp(1));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        btn.setLayoutParams(lp);
        UiMotionHelper.attachSpringPress(btn);
        btn.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onClick.run();
        });
        return btn;
    }

    private void showBackendEditDialog() {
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
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(42), dp(4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(16);
        root.addView(handle, hLp);

        TextView tvTitle = new TextView(this);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText("编辑后台地址");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSub.setText("填写 http:// 或 https:// 开头的服务地址");
        tvSub.setTextColor(palette.textSecondary);
        tvSub.setTextSize(12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(4);
        subLp.bottomMargin = dp(14);
        root.addView(tvSub, subLp);

        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(TourManagementBackendConfig.resolveBaseUrl(this));
        input.setSelection(input.getText().length());
        input.setHint(TourManagementBackendConfig.DEFAULT_PUBLIC_BASE_URL);
        input.setTextSize(14.5f);
        input.setMinHeight(dp(44));
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        root.addView(input, inputLp);

        TextView tvError = new TextView(this);
        tvError.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvError.setTextColor(palette.isDark
                ? android.graphics.Color.parseColor("#FCA5A5")
                : android.graphics.Color.parseColor("#D92D20"));
        tvError.setTextSize(12.5f);
        tvError.setVisibility(View.GONE);
        LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errLp.topMargin = dp(6);
        root.addView(tvError, errLp);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(20);

        MaterialButton btnCancel = new MaterialButton(
                this,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
        );
        btnCancel.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnCancel.setText("取消");
        btnCancel.setAllCaps(false);
        btnCancel.setTextSize(14f);
        btnCancel.setTypeface(btnCancel.getTypeface(), android.graphics.Typeface.BOLD);
        btnCancel.setCornerRadius(dp(16));
        btnCancel.setInsetTop(0);
        btnCancel.setInsetBottom(0);
        btnCancel.setMinHeight(dp(44));
        btnCancel.setMinimumHeight(dp(44));
        btnCancel.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnCancel.setTextColor(palette.textPrimary);
        btnCancel.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnCancel.setStrokeWidth(Math.max(1, dp(1)));
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        cancelLp.setMarginEnd(dp(10));
        UiMotionHelper.attachSpringPress(btnCancel);
        btnCancel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        footer.addView(btnCancel, cancelLp);

        MaterialButton btnSave = new MaterialButton(this);
        btnSave.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnSave.setText("保存");
        btnSave.setAllCaps(false);
        btnSave.setTextSize(14f);
        btnSave.setTypeface(btnSave.getTypeface(), android.graphics.Typeface.BOLD);
        btnSave.setCornerRadius(dp(16));
        btnSave.setInsetTop(0);
        btnSave.setInsetBottom(0);
        btnSave.setMinHeight(dp(44));
        btnSave.setMinimumHeight(dp(44));
        btnSave.setElevation(0f);
        AppThemeStyler.stylePrimaryFilledButton(btnSave, palette);
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        UiMotionHelper.attachSpringPress(btnSave);
        btnSave.setOnClickListener(v -> {
            String value = input.getText() == null ? "" : input.getText().toString();
            if (!TourManagementBackendConfig.isValidHttpUrl(value)) {
                tvError.setText("地址无效，请填写 http 或 https 地址");
                tvError.setVisibility(View.VISIBLE);
                Toast.makeText(this, "地址无效，请填写 http 或 https 地址", Toast.LENGTH_SHORT).show();
                return;
            }
            UiMotionHelper.confirm(v);
            TourManagementBackendConfig.saveOverride(this, value);
            refreshSettingRows();
            dialog.dismiss();
            Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
        });
        footer.addView(btnSave, saveLp);

        root.addView(footer, footerLp);

        AppThemeStyler.applyToBottomSheet(this, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
