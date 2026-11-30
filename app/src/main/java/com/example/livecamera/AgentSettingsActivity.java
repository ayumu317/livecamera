package com.example.livecamera;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.DrawableRes;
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

/**
 * Dedicated settings page exclusively for the Pilgrimage Agent (decoupled from general APP Settings).
 * Reachable both from the top-right gear button inside 巡礼助手 and from APP SettingsActivity.
 */
public class AgentSettingsActivity extends AppCompatActivity {

    private AgentModelSettings agentSettings;
    private VisionSettings visionSettings;
    private TourAuthSession authSession;
    private PaDeviceKeyStore paKeyStore;
    private PaMobileBridgeClient paBridgeClient;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private View layoutHeader;
    private View scrollContent;
    private View rowMyPaBridge;
    private View rowMyPaDevices;
    private View rowAdvancedDirect;
    private MaterialSwitch swAdvancedDirect;
    private View rowActiveModel;
    private ReasoningEffortSliderView sliderEffort;
    private TextView tvEffortValue;
    private TextView tvEffortDesc;
    private View rowUltraFast;
    private MaterialSwitch swUltraFast;
    private View rowContextWindow;
    private View rowAutoCompact;
    private MaterialSwitch swAutoCompact;
    private View rowOpenCodeChannel;
    private View rowCustomModels;
    private View rowVisionModel;
    private View rowVisionThinking;
    private View rowShowReasoning;
    private MaterialSwitch swShowReasoning;
    private View rowAppTakeover;
    private MaterialSwitch swAppTakeover;
    private View rowSafetyGuard;

    private boolean updatingSwitches;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_agent_settings);

        agentSettings = new AgentModelSettings(this);
        visionSettings = new VisionSettings(this);
        authSession = new TourAuthSession(this);
        paKeyStore = new PaDeviceKeyStore(this);
        paBridgeClient = new PaMobileBridgeClient(this);

        bindViews();
        applyWindowInsets();
        initListeners();
        refreshAllRows();
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainAgentSettings));
        ViewCompat.requestApplyInsets(findViewById(R.id.mainAgentSettings));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshAllRows();
    }

    private void bindViews() {
        layoutHeader = findViewById(R.id.layoutAgentSettingsHeader);
        scrollContent = findViewById(R.id.scrollAgentSettings);
        rowMyPaBridge = findViewById(R.id.rowAgentMyPaBridge);
        rowMyPaDevices = findViewById(R.id.rowAgentMyPaDevices);
        rowAdvancedDirect = findViewById(R.id.rowAgentAdvancedDirect);
        swAdvancedDirect = rowAdvancedDirect.findViewById(R.id.swSettingToggle);
        rowActiveModel = findViewById(R.id.rowAgentActiveModel);
        sliderEffort = findViewById(R.id.sliderAgentSettingsEffort);
        tvEffortValue = findViewById(R.id.tvAgentSettingsEffortValue);
        tvEffortDesc = findViewById(R.id.tvAgentSettingsEffortDesc);
        rowUltraFast = findViewById(R.id.rowAgentUltraFast);
        swUltraFast = rowUltraFast.findViewById(R.id.swSettingToggle);
        rowContextWindow = findViewById(R.id.rowAgentContextWindow);
        rowAutoCompact = findViewById(R.id.rowAgentAutoCompact);
        swAutoCompact = rowAutoCompact.findViewById(R.id.swSettingToggle);
        rowOpenCodeChannel = findViewById(R.id.rowAgentOpenCodeChannel);
        rowCustomModels = findViewById(R.id.rowAgentCustomModels);
        rowVisionModel = findViewById(R.id.rowAgentVisionModel);
        rowVisionThinking = findViewById(R.id.rowAgentVisionThinking);
        rowShowReasoning = findViewById(R.id.rowAgentShowReasoning);
        swShowReasoning = rowShowReasoning.findViewById(R.id.swSettingToggle);
        rowAppTakeover = findViewById(R.id.rowAgentAppTakeover);
        swAppTakeover = rowAppTakeover.findViewById(R.id.swSettingToggle);
        rowSafetyGuard = findViewById(R.id.rowAgentSafetyGuard);
    }

    private void applyWindowInsets() {
        final int hs = layoutHeader.getPaddingStart();
        final int ht = layoutHeader.getPaddingTop();
        final int he = layoutHeader.getPaddingEnd();
        final int hb = layoutHeader.getPaddingBottom();

        final int ss = scrollContent.getPaddingStart();
        final int st = scrollContent.getPaddingTop();
        final int se = scrollContent.getPaddingEnd();
        final int sb = scrollContent.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainAgentSettings), (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            layoutHeader.setPaddingRelative(hs + sys.left, ht + sys.top, he + sys.right, hb);
            scrollContent.setPaddingRelative(ss + sys.left, st, se + sys.right, sb + sys.bottom);
            return insets;
        });
    }

    private void initListeners() {
        rowMyPaBridge.setOnClickListener(v -> AgentAssistantActivity.launchMyPa(this));
        rowMyPaDevices.setOnClickListener(v -> {
            if (!authSession.isLoggedIn()) {
                Toast.makeText(this, "请先登录巡礼账号后再管理设备", Toast.LENGTH_SHORT).show();
                startActivity(new android.content.Intent(this, AccountActivity.class));
                return;
            }
            MyPaWorkspaceController.showDeviceManagementSheet(
                    this, paKeyStore, paBridgeClient, authSession, this::refreshAllRows
            );
        });

        if (swAdvancedDirect != null) {
            swAdvancedDirect.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingSwitches) return;
                UiMotionHelper.tick(buttonView);
                agentSettings.setAdvancedDirectModelEnabled(isChecked);
                refreshAllRows();
                Toast.makeText(
                        this,
                        isChecked ? "已开启高级自配模型直连" : "已恢复默认走巡礼服务端",
                        Toast.LENGTH_SHORT
                ).show();
            });
        }
        rowAdvancedDirect.setOnClickListener(v -> {
            if (swAdvancedDirect != null) swAdvancedDirect.setChecked(!swAdvancedDirect.isChecked());
        });

        rowActiveModel.setOnClickListener(v ->
                AgentModelPickerSheet.show(this, agentSettings, this::refreshAllRows));

        sliderEffort.setStepCount(AgentModelSettings.EFFORT_VALUES.length);
        sliderEffort.setOnStepChangedListener((stepIndex, fromUser) -> {
            agentSettings.setReasoningEffortByIndex(stepIndex);
            refreshSliderOnly();
        });

        if (swUltraFast != null) {
            swUltraFast.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingSwitches) return;
                UiMotionHelper.tick(buttonView);
                agentSettings.setUltraFastEnabled(isChecked);
                refreshSliderOnly();
                Toast.makeText(this, isChecked ? "⚡ 已开启 UltraFast 1.5 倍加速模式" : "已关闭 UltraFast 加速", Toast.LENGTH_SHORT).show();
            });
        }
        rowUltraFast.setOnClickListener(v -> {
            if (swUltraFast != null) swUltraFast.setChecked(!swUltraFast.isChecked());
        });

        rowContextWindow.setOnClickListener(v -> showContextWindowPicker());

        if (swAutoCompact != null) {
            swAutoCompact.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingSwitches) return;
                UiMotionHelper.tick(buttonView);
                agentSettings.setAutoCompactEnabled(isChecked);
                Toast.makeText(this, isChecked ? "已开启高占用自动压缩上下文" : "已关闭自动压缩（仍可手动压缩）", Toast.LENGTH_SHORT).show();
            });
        }
        rowAutoCompact.setOnClickListener(v -> {
            if (swAutoCompact != null) swAutoCompact.setChecked(!swAutoCompact.isChecked());
        });

        rowOpenCodeChannel.setOnClickListener(v ->
                AgentModelPickerSheet.show(this, agentSettings, this::refreshAllRows));

        rowCustomModels.setOnClickListener(v ->
                AgentModelPickerSheet.show(this, agentSettings, this::refreshAllRows));

        rowVisionModel.setOnClickListener(v -> loadAndShowVisionModelChooser());
        rowVisionThinking.setOnClickListener(v -> showVisionThinkingChooser());

        if (swShowReasoning != null) {
            swShowReasoning.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingSwitches) return;
                UiMotionHelper.tick(buttonView);
                agentSettings.setShowReasoningChainEnabled(isChecked);
                Toast.makeText(this, "设置已更新", Toast.LENGTH_SHORT).show();
            });
        }
        rowShowReasoning.setOnClickListener(v -> {
            if (swShowReasoning != null) swShowReasoning.setChecked(!swShowReasoning.isChecked());
        });

        if (swAppTakeover != null) {
            swAppTakeover.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (updatingSwitches) return;
                UiMotionHelper.tick(buttonView);
                agentSettings.setAppTakeoverEnabled(isChecked);
                Toast.makeText(this, isChecked ? "已打通 APP 信息通道与接管能力" : "已暂停 APP 接管（仅纯对话）", Toast.LENGTH_SHORT).show();
            });
        }
        rowAppTakeover.setOnClickListener(v -> {
            if (swAppTakeover != null) swAppTakeover.setChecked(!swAppTakeover.isChecked());
        });

        rowSafetyGuard.setOnClickListener(v ->
                Toast.makeText(this, "所有行程写入与高风险动作均需你手动点击确认后才会生效", Toast.LENGTH_SHORT).show());
    }

    private void refreshAllRows() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        AppThemeStyler.bindSecondaryHeader(
                this,
                layoutHeader,
                "巡礼助手设置",
                "独立于应用设置 · 模型、上下文与推理引擎",
                agentSettings.getContextWindowDisplayLabel()
        );

        AgentModelSettings.ResolvedEndpoint ep = agentSettings.resolveActiveEndpoint();
        String providerTag = AgentModelSettings.PROVIDER_CUSTOM.equals(ep.providerType) ? "第三方" : "OpenCode Go";

        PaDeviceKeyStore.DeviceBinding paBinding = authSession.isLoggedIn()
                ? paKeyStore.getBinding(authSession.getCurrentAppUserId())
                : null;
        String paStatusVal = !authSession.isLoggedIn()
                ? "未登录账号"
                : (paBinding != null ? "已配对 · " + (paBinding.label.isEmpty() ? "本机" : paBinding.label) : "未配对（去绑定）");
        bindRow(
                rowMyPaBridge,
                R.drawable.ic_pa_desktop,
                "我的 PA 桌面联机",
                "配对本人桌面 Personal Agent，查看任务进度与已确认交付的正文",
                paStatusVal,
                paBinding != null ? "已配对" : null,
                palette
        );
        bindRow(
                rowMyPaDevices,
                R.drawable.ic_settings_tune,
                "已配对设备与撤销管理",
                "查看当前账号已绑定的手机设备，支持随时一键撤销访问权限",
                paBinding != null ? "查看 / 撤销" : "管理设备",
                null,
                palette
        );

        bindRow(
                rowActiveModel,
                R.drawable.ic_agent_compass,
                "自配对话模型",
                "开启上方高级自配直连后生效；关闭时默认走巡礼服务端模型",
                ep.displayLabel + "（" + providerTag + "）",
                agentSettings.isAdvancedDirectModelEnabled() ? "直连中" : "服务端默认",
                palette
        );

        refreshSliderOnly();

        updatingSwitches = true;
        bindSwitchRow(
                rowAdvancedDirect,
                swAdvancedDirect,
                R.drawable.ic_tune_model,
                "启用高级自配直连模型",
                "默认关闭（巡礼助手走服务端）；开启后使用下方自配 OpenCode Go 或第三方模型",
                agentSettings.isAdvancedDirectModelEnabled(),
                palette
        );
        bindSwitchRow(
                rowUltraFast,
                swUltraFast,
                R.drawable.ic_bolt_reasoning,
                "UltraFast 闪电加速（1.5×）",
                "提升模型响应速度与流光动效速率，消耗额度略高",
                agentSettings.isUltraFastEnabled(),
                palette
        );
        bindSwitchRow(
                rowShowReasoning,
                swShowReasoning,
                R.drawable.ic_sparkles_auto,
                "展示实时思考过程",
                "对话中提供可折叠的思考链过程块，关闭后仅显示最终回答",
                agentSettings.isShowReasoningChainEnabled(),
                palette
        );
        bindSwitchRow(
                rowAutoCompact,
                swAutoCompact,
                R.drawable.ic_refresh_reset,
                "自动压缩上下文（≥" + agentSettings.getAutoCompactThresholdPercent() + "%）",
                "达到上下文占用阈值时自动折叠较早轮次为结构化记忆，也可随时点「压缩」或发 /compact",
                agentSettings.isAutoCompactEnabled(),
                palette
        );
        bindSwitchRow(
                rowAppTakeover,
                swAppTakeover,
                R.drawable.ic_agent_compass,
                "APP 信息通道与接管控制",
                "允许巡礼助手读取手帐、待出行计划、主题/识图偏好，并代为跳转页面或切换设置",
                agentSettings.isAppTakeoverEnabled(),
                palette
        );
        updatingSwitches = false;

        bindRow(
                rowContextWindow,
                R.drawable.ic_tune_model,
                "模型上下文窗口上限",
                "默认 300K，可按模型能力自定义历史对话保留长度",
                agentSettings.getContextWindowDisplayLabel() + " tokens",
                null,
                palette
        );

        bindRow(
                rowOpenCodeChannel,
                R.drawable.ic_settings_tune,
                "OpenCode Go 频道与密钥",
                agentSettings.getOpenCodeBaseUrl(),
                agentSettings.getOpenCodeKeyStatusLabel(),
                null,
                palette
        );

        int customCount = agentSettings.getCustomProfiles().size();
        bindRow(
                rowCustomModels,
                R.drawable.ic_route_plan,
                "自定义第三方模型管理",
                "支持 OpenAI Chat / Responses / Anthropic 兼容接口，与本机 Agent 一致",
                customCount == 0 ? "未添加（点此新增）" : "已配置 " + customCount + " 个模型",
                null,
                palette
        );

        String visionModelLabel = VisionSettings.DEFAULT.equals(visionSettings.profile())
                ? "智能推荐（默认）"
                : ("跟随服务器".equals(visionSettings.modelLabel()) ? "智能推荐（默认）" : visionSettings.modelLabel());
        String visionThinkingLabel = VisionSettings.ENABLED.equals(visionSettings.thinking())
                ? "深度解析"
                : (VisionSettings.DISABLED.equals(visionSettings.thinking()) ? "快速识图" : "自动推荐");

        bindRow(
                rowVisionModel,
                R.drawable.ic_sparkles_auto,
                "识图模型（独立生效）",
                "仅作用于首页拍照识图，与当前助手对话模型互不干扰",
                visionModelLabel,
                null,
                palette
        );
        bindRow(
                rowVisionThinking,
                R.drawable.ic_settings_tune,
                "识图解析深度（独立生效）",
                "仅控制首页识图解析深度，与上方推理滑块独立",
                visionThinkingLabel,
                null,
                palette
        );

        bindRow(
                rowSafetyGuard,
                R.drawable.ic_check_stamp,
                "行程写入两步确认护栏",
                "助手生成的路线与机位仅为草稿，需人工点击确认后才写回云端行程",
                "已强制开启",
                null,
                palette
        );
    }

    private void refreshSliderOnly() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        int idx = agentSettings.getReasoningEffortIndex();
        boolean fast = agentSettings.isUltraFastEnabled();
        int accent = AgentModelSettings.effortAccentColorForIndex(idx);
        tvEffortValue.setText((fast ? "⚡ " : "") + AgentModelSettings.effortLabelForIndex(idx));
        tvEffortValue.setTextColor(accent);
        tvEffortDesc.setText(fast
                ? "⚡ UltraFast 1.5 倍速度 · " + AgentModelSettings.EFFORT_DESCRIPTIONS[idx]
                : AgentModelSettings.EFFORT_DESCRIPTIONS[idx]);
        sliderEffort.applyTheme(palette);
        sliderEffort.setUltraFast(fast);
        if (sliderEffort.getCurrentStep() != idx) {
            sliderEffort.setCurrentStep(idx, false);
        }
    }

    private void showContextWindowPicker() {
        String[] labels = {"128K", "200K", "300K（推荐默认）", "512K", "1M", "自定义输入…"};
        String[] descs = {
                "轻量长对话预算，响应轻快",
                "平衡型长上下文预算",
                "默认统一标准，兼容绝大多数巡礼规划与长游记整理",
                "超长多日行程与完整手帐上下文",
                "百万级上下文窗口（需所选模型支持）",
                "手动输入任意 K 值（16K – 2000K）"
        };
        String[] values = {"128000", "200000", "300000", "512000", "1000000", "custom"};
        String current = String.valueOf(agentSettings.getContextWindowTokens());

        AppThemeStyler.showChoiceBottomSheet(
                this,
                "模型上下文窗口上限",
                "设置对话历史与场景摘要的最大上下文长度（当前 " + agentSettings.getContextWindowDisplayLabel() + "）",
                labels,
                descs,
                values,
                current,
                selected -> {
                    if ("custom".equals(selected)) {
                        showCustomContextInputSheet();
                        return;
                    }
                    try {
                        agentSettings.setContextWindowTokens(Integer.parseInt(selected));
                        refreshAllRows();
                        Toast.makeText(this, "上下文窗口已更新为 " + agentSettings.getContextWindowDisplayLabel(), Toast.LENGTH_SHORT).show();
                    } catch (Exception ignored) {
                    }
                }
        );
    }

    private void showCustomContextInputSheet() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(this);
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(20), dp(14), dp(20), dp(22));

        TextView tvTitle = new TextView(this);
        tvTitle.setText("自定义上下文窗口（单位：K）");
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        root.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText("输入 16 到 2000 之间的整数（例如 300 表示 300K tokens）");
        tvSub.setTextSize(12f);
        tvSub.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(4);
        tvSub.setLayoutParams(sLp);
        root.addView(tvSub);

        EditText etK = new EditText(this);
        etK.setInputType(InputType.TYPE_CLASS_NUMBER);
        etK.setText(String.valueOf(agentSettings.getContextWindowTokens() / 1000));
        etK.setHint("300");
        etK.setTextColor(palette.textPrimary);
        etK.setHintTextColor(palette.textSecondary);
        etK.setBackgroundResource(R.drawable.bg_account_field);
        etK.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eLp.topMargin = dp(12);
        etK.setLayoutParams(eLp);
        root.addView(etK);

        MaterialButton btnSave = new MaterialButton(this);
        btnSave.setText("保存上下文设置");
        btnSave.setAllCaps(false);
        btnSave.setCornerRadius(dp(16));
        btnSave.setBackgroundTintList(ColorStateList.valueOf(palette.primary));
        btnSave.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = dp(14);
        btnSave.setLayoutParams(bLp);
        btnSave.setOnClickListener(v -> {
            String raw = etK.getText() == null ? "" : etK.getText().toString().trim();
            try {
                int k = Integer.parseInt(raw);
                if (k < 16 || k > 2000) {
                    Toast.makeText(this, "请输入 16 到 2000 之间的数值", Toast.LENGTH_SHORT).show();
                    return;
                }
                agentSettings.setContextWindowTokens(k * 1000);
                refreshAllRows();
                dialog.dismiss();
                Toast.makeText(this, "上下文窗口已更新为 " + agentSettings.getContextWindowDisplayLabel(), Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "请输入有效数字", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(btnSave);

        AppThemeStyler.applyToBottomSheet(this, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void loadAndShowVisionModelChooser() {
        Toast.makeText(this, "正在获取可用识图方案…", Toast.LENGTH_SHORT).show();
        TourInfoApiClient client = TourManagementBackendConfig.newClient(this);
        client.getVisionOptions(new TourInfoApiClient.ApiCallback<VisionSettings.Catalog>() {
            @Override
            public void onSuccess(VisionSettings.Catalog catalog) {
                mainHandler.post(() -> showVisionModelSheet(catalog));
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                mainHandler.post(() -> showVisionModelSheet(null));
            }
        });
    }

    private void showVisionModelSheet(@Nullable VisionSettings.Catalog catalog) {
        if (isFinishing() || isDestroyed()) return;
        List<String> labels = new ArrayList<>();
        List<String> descs = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        labels.add("智能推荐（默认）");
        descs.add(catalog == null
                ? "方案列表暂时无法获取，可恢复为智能推荐"
                : "当前默认：" + (catalog.default_label == null || catalog.default_label.trim().isEmpty() ? "智能推荐" : catalog.default_label));
        ids.add(VisionSettings.DEFAULT);
        if (catalog != null && catalog.items != null) {
            for (VisionSettings.Option opt : catalog.items) {
                if (opt == null || opt.id == null || opt.id.trim().isEmpty()
                        || opt.label == null || opt.label.trim().isEmpty() || ids.contains(opt.id)) {
                    continue;
                }
                ids.add(opt.id);
                labels.add(opt.label);
                descs.add(opt.description == null ? "" : opt.description);
            }
        }
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "识图方案（独立于对话模型）",
                "选择用于首页识别地点与作品的识图方案",
                labels.toArray(new String[0]),
                descs.toArray(new String[0]),
                ids.toArray(new String[0]),
                visionSettings.profile(),
                selected -> {
                    int idx = ids.indexOf(selected);
                    String label = idx >= 0 ? labels.get(idx) : "智能推荐（默认）";
                    visionSettings.setProfile(selected, label);
                    refreshAllRows();
                    Toast.makeText(this, "识图模型已更新", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void showVisionThinkingChooser() {
        AppThemeStyler.showChoiceBottomSheet(
                this,
                "识图解析深度（独立于对话滑块）",
                "设置首页识图时的画面解析深度",
                new String[]{"自动推荐", "快速识图", "深度解析"},
                new String[]{
                        "根据画面复杂度自动匹配解析深度",
                        "优先缩短等待时间，快速返回结果",
                        "分析更多画面与构图线索，耗时略长"
                },
                new String[]{VisionSettings.DEFAULT, VisionSettings.DISABLED, VisionSettings.ENABLED},
                visionSettings.thinking(),
                selected -> {
                    visionSettings.setThinking(selected);
                    refreshAllRows();
                    Toast.makeText(this, "识图解析深度已更新", Toast.LENGTH_SHORT).show();
                }
        );
    }

    private void bindRow(
            @NonNull View row,
            @DrawableRes int iconRes,
            @NonNull String title,
            @NonNull String summary,
            @NonNull String value,
            @Nullable String badge,
            @NonNull AppThemeStyler.Palette palette
    ) {
        ImageView ivIcon = row.findViewById(R.id.ivSettingIcon);
        TextView tvTitle = row.findViewById(R.id.tvSettingTitle);
        TextView tvSummary = row.findViewById(R.id.tvSettingSubtitle);
        TextView tvValue = row.findViewById(R.id.tvSettingValue);
        TextView tvBadge = row.findViewById(R.id.tvSettingBadge);
        View pb = row.findViewById(R.id.pbSettingLoading);
        View swatch = row.findViewById(R.id.vSettingSwatch);

        if (ivIcon != null) {
            ivIcon.setImageResource(iconRes);
            ivIcon.setImageTintList(ColorStateList.valueOf(palette.primary));
        }
        if (tvTitle != null) {
            tvTitle.setText(title);
            tvTitle.setTextColor(palette.textPrimary);
        }
        if (tvSummary != null) {
            tvSummary.setText(summary);
            tvSummary.setTextColor(palette.textSecondary);
            tvSummary.setVisibility(View.VISIBLE);
        }
        if (tvValue != null) {
            tvValue.setText(value);
            tvValue.setTextColor(palette.primary);
        }
        if (tvBadge != null) {
            if (badge != null && !badge.isEmpty()) {
                tvBadge.setVisibility(View.VISIBLE);
                tvBadge.setText(badge);
                tvBadge.setTextColor(palette.primary);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(99));
                bg.setColor(palette.softPrimaryBg);
                tvBadge.setBackground(bg);
            } else {
                tvBadge.setVisibility(View.GONE);
            }
        }
        if (pb != null) pb.setVisibility(View.GONE);
        if (swatch != null) swatch.setVisibility(View.GONE);
    }

    private void bindSwitchRow(
            @NonNull View row,
            @Nullable MaterialSwitch sw,
            @DrawableRes int iconRes,
            @NonNull String title,
            @NonNull String summary,
            boolean checked,
            @NonNull AppThemeStyler.Palette palette
    ) {
        ImageView ivIcon = row.findViewById(R.id.ivSettingIcon);
        TextView tvTitle = row.findViewById(R.id.tvSettingTitle);
        TextView tvSummary = row.findViewById(R.id.tvSettingSubtitle);
        if (ivIcon != null) {
            ivIcon.setImageResource(iconRes);
            ivIcon.setImageTintList(ColorStateList.valueOf(palette.primary));
        }
        if (tvTitle != null) {
            tvTitle.setText(title);
            tvTitle.setTextColor(palette.textPrimary);
        }
        if (tvSummary != null) {
            tvSummary.setText(summary);
            tvSummary.setTextColor(palette.textSecondary);
        }
        if (sw != null) {
            sw.setChecked(checked);
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
