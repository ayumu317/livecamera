package com.example.livecamera;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Codex-inspired model & settings picker BottomSheet for the Pilgrimage Agent:
 * 1. Recommended OpenCode Go models (with checkmark + live /models refresh + key override)
 * 2. Custom third-party OpenAI/Anthropic-compatible models (aligned with local Personal Agent schema)
 * 3. Replicated independent Vision Settings ("识图模型" & "识图解析深度", isolated from Agent chat models)
 */
public final class AgentModelPickerSheet {

    private AgentModelPickerSheet() {
    }

    public static void show(
            @NonNull AppCompatActivity activity,
            @NonNull AgentModelSettings agentSettings,
            @NonNull Runnable onChanged
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) return;

        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final VisionSettings visionSettings = new VisionSettings(activity);
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(activity, 18), dp(activity, 10), dp(activity, 18), dp(activity, 20));

        // Drag handle
        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(activity, 12);
        handle.setLayoutParams(hLp);
        handle.setBackgroundResource(R.drawable.bg_sheet_handle);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        root.addView(handle);

        // Header
        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("模型与推理设置");
        tvTitle.setTextSize(17.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        titleCol.addView(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setText("自定义第三方对话模型与首页识图配置互不干扰");
        tvSub.setTextSize(11.5f);
        tvSub.setTextColor(palette.textSecondary);
        titleCol.addView(tvSub);
        head.addView(titleCol);
        root.addView(head);

        NestedScrollView scroll = new NestedScrollView(activity);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(dp(activity, 520), (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.68f))
        );
        scrollLp.topMargin = dp(activity, 12);
        scroll.setLayoutParams(scrollLp);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll);

        final Runnable[] rebuildRef = new Runnable[1];
        rebuildRef[0] = () -> {
            content.removeAllViews();

            // Section 0: Chat model channel switch (Pilgrimage Server default vs Custom Direct Model)
            addSectionLabel(activity, content, "对话模型通道", palette);
            content.addView(createDirectChannelCard(
                    activity,
                    agentSettings,
                    palette,
                    onChanged,
                    () -> rebuildRef[0].run()
            ));

            // Section 1: Standalone Quick Model Switcher (placed above Custom Third-Party Models)
            addQuickModelSwitchSection(
                    activity,
                    content,
                    agentSettings,
                    palette,
                    mainHandler,
                    dialog,
                    onChanged
            );

            if (!agentSettings.getCustomProfiles().isEmpty()) {
                content.addView(createActionRow(activity, "渠道连通性", "用一条简短消息验证生成权限", "选择测试",
                        palette, () -> testGeneration(activity, agentSettings, mainHandler)));
            }

            // Section 2: Unified Custom Third-Party Models channel
            LinearLayout customHeader = new LinearLayout(activity);
            customHeader.setOrientation(LinearLayout.HORIZONTAL);
            customHeader.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chLp.topMargin = dp(activity, 16);
            chLp.bottomMargin = dp(activity, 6);
            customHeader.setLayoutParams(chLp);

            TextView tvCustomTitle = new TextView(activity);
            tvCustomTitle.setText("自定义第三方模型");
            tvCustomTitle.setTextSize(12f);
            tvCustomTitle.setTypeface(null, Typeface.BOLD);
            tvCustomTitle.setTextColor(palette.textSecondary);
            tvCustomTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            customHeader.addView(tvCustomTitle);

            MaterialButton btnAddCustom = createPillButton(activity, "＋ 添加模型", palette, true);
            btnAddCustom.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                showCustomModelEditor(activity, agentSettings, null, () -> {
                    onChanged.run();
                    rebuildRef[0].run();
                });
            });
            customHeader.addView(btnAddCustom);
            content.addView(customHeader);

            List<AgentModelSettings.CustomModelProfile> customs = agentSettings.getCustomProfiles();
            MaterialCardView customCard = createGroupCard(activity, palette);
            LinearLayout customList = new LinearLayout(activity);
            customList.setOrientation(LinearLayout.VERTICAL);

            if (customs.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText("尚未添加自定义第三方模型。点击右上角「＋ 添加模型」，支持任意 OpenAI Chat / Responses 或 Anthropic 兼容接口。");
                empty.setTextSize(12.5f);
                empty.setTextColor(palette.textSecondary);
                empty.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
                customList.addView(empty);
            } else {
                String activeCustomId = agentSettings.getActiveCustomProfileId();
                boolean directEnabled = agentSettings.isAdvancedDirectModelEnabled();
                for (int i = 0; i < customs.size(); i++) {
                    final AgentModelSettings.CustomModelProfile p = customs.get(i);
                    boolean selected = p.id.equals(activeCustomId)
                            || (activeCustomId.isEmpty() && i == 0);
                    customList.addView(createCustomModelRow(
                            activity,
                            p,
                            selected,
                            selected && directEnabled,
                            palette,
                            () -> {
                                agentSettings.selectCustomProfile(p.id);
                                if (!p.baseUrl.isEmpty() && !p.modelId.isEmpty() && !p.credential.isEmpty()) {
                                    agentSettings.setAdvancedDirectModelEnabled(true);
                                    onChanged.run();
                                    Toast.makeText(activity, "已切换为自定义直连模型：" + p.label, Toast.LENGTH_SHORT).show();
                                    dialog.dismiss();
                                } else {
                                    onChanged.run();
                                    rebuildRef[0].run();
                                    Toast.makeText(activity, "已选中 " + p.label + "，请先完善配置与密钥后即可启用直连", Toast.LENGTH_SHORT).show();
                                }
                            },
                            () -> showChannelModelChooser(
                                    activity,
                                    agentSettings,
                                    p,
                                    mainHandler,
                                    () -> {
                                        onChanged.run();
                                        rebuildRef[0].run();
                                    }
                            ),
                            () -> showCustomModelEditor(activity, agentSettings, p, () -> {
                                onChanged.run();
                                rebuildRef[0].run();
                            })
                    ));
                    if (i < customs.size() - 1) {
                        customList.addView(createDivider(activity, palette));
                    }
                }
            }
            customCard.addView(customList);
            content.addView(customCard);

            // Section 2: Replicated Vision Recognition Settings (mutually independent from Agent chat models!)
            addSectionLabel(activity, content, "首页识图设置快捷同步（独立生效 · 互不干扰）", palette);
            MaterialCardView visionCard = createGroupCard(activity, palette);
            LinearLayout visionList = new LinearLayout(activity);
            visionList.setOrientation(LinearLayout.VERTICAL);

            String visionModelLabel = VisionSettings.DEFAULT.equals(visionSettings.profile())
                    ? "智能推荐（默认）"
                    : ("跟随服务器".equals(visionSettings.modelLabel()) ? "智能推荐（默认）" : visionSettings.modelLabel());
            String visionThinkingLabel = VisionSettings.ENABLED.equals(visionSettings.thinking())
                    ? "深度解析"
                    : (VisionSettings.DISABLED.equals(visionSettings.thinking()) ? "快速识图" : "自动推荐");

            visionList.addView(createActionRow(
                    activity,
                    "识图模型",
                    "当前：" + visionModelLabel + "（仅作用于首页拍照识图）",
                    "切换",
                    palette,
                    () -> loadAndShowVisionModelChooser(activity, visionSettings, () -> {
                        rebuildRef[0].run();
                        Toast.makeText(activity, "识图模型设置已更新", Toast.LENGTH_SHORT).show();
                    })
            ));
            visionList.addView(createDivider(activity, palette));
            visionList.addView(createActionRow(
                    activity,
                    "识图解析深度",
                    "当前：" + visionThinkingLabel + "（与对话推理滑块独立）",
                    "切换",
                    palette,
                    () -> showVisionThinkingChooser(activity, visionSettings, () -> {
                        rebuildRef[0].run();
                        Toast.makeText(activity, "识图解析深度已更新", Toast.LENGTH_SHORT).show();
                    })
            ));
            visionCard.addView(visionList);
            content.addView(visionCard);
        };

        rebuildRef[0].run();
        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    /**
     * Compact Codex-style in-chat model switcher invoked directly from the reasoning popover model label.
     */
    public static void showQuickModelSwitcher(
            @NonNull AppCompatActivity activity,
            @NonNull AgentModelSettings agentSettings,
            @NonNull Runnable onChanged
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) return;

        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);

        LinearLayout root = createFormSheetRoot(
                activity,
                palette,
                "切换对话模型",
                "在巡礼服务端与已配置渠道模型之间快速切换"
        );

        NestedScrollView scroll = new NestedScrollView(activity);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll);

        addQuickModelSwitchSection(activity, content, agentSettings, palette, mainHandler, dialog, onChanged);

        MaterialButton btnManage = createPillButton(activity, "管理自定义第三方模型与识图设置 ›", palette, false);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.topMargin = dp(activity, 12);
        btnManage.setLayoutParams(mLp);
        btnManage.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
            show(activity, agentSettings, onChanged);
        });
        root.addView(btnManage);

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static void testGeneration(AppCompatActivity activity, AgentModelSettings settings, Handler handler) {
        List<AgentModelSettings.ResolvedEndpoint> endpoints = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (AgentModelSettings.CustomModelProfile p : settings.getCustomProfiles()) {
            AgentModelSettings.ResolvedEndpoint ep = settings.endpointFor(p);
            if (ep.isReady()) {
                endpoints.add(ep);
                labels.add(ModelPolicy.label(ep, ""));
            }
        }
        if (endpoints.isEmpty()) {
            Toast.makeText(activity, "请先完善渠道配置", Toast.LENGTH_SHORT).show();
            return;
        }
        PilgrimThemedDialogHelper.showStyled(
                activity,
                PilgrimThemedDialogHelper.createBuilder(activity, "选择测试渠道")
                        .setItems(labels.toArray(new String[0]), (d, index) -> {
                            AgentModelSettings.ResolvedEndpoint ep = endpoints.get(index);
                            PilgrimThemedDialogHelper.showStyled(
                                    activity,
                                    PilgrimThemedDialogHelper.createBuilder(activity, labels.get(index))
                                            .setMessage("发送「请只回复 OK」验证生成权限，可能产生费用。不发送对话、照片或位置，不切换模型。")
                                            .setNegativeButton("取消", null)
                                            .setPositiveButton("开始测试", (dialog, which) -> {
                                                Toast.makeText(activity, "正在测试生成权限…", Toast.LENGTH_SHORT).show();
                                                new OpenCodeDirectClient(activity).completeSinglePrompt(ep, UUID.randomUUID().toString(),
                                                        "Reply briefly.", "请只回复 OK", new OpenCodeDirectClient.SingleCompletionCallback() {
                                                            private void show(String message) {
                                                                handler.post(() -> {
                                                                    if (!activity.isFinishing() && !activity.isDestroyed())
                                                                        PilgrimThemedDialogHelper.showStyled(
                                                                                activity,
                                                                                PilgrimThemedDialogHelper.createBuilder(activity, labels.get(index))
                                                                                        .setMessage(message)
                                                                                        .setPositiveButton("知道了", null)
                                                                        );
                                                                });
                                                            }
                                                            public void onSuccess(String text) { show("已收到模型回复，生成可用。"); }
                                                            public void onFailure(Exception error) {
                                                                show(error instanceof java.io.IOException ? error.getMessage() : "未能验证生成权限。");
                                                            }
                                                        });
                                            })
                            );
                        })
                        .setNegativeButton("取消", null)
        );
    }

    private static void addQuickModelSwitchSection(
            @NonNull AppCompatActivity activity,
            @NonNull LinearLayout parent,
            @NonNull AgentModelSettings agentSettings,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Handler mainHandler,
            @NonNull BottomSheetDialog parentDialog,
            @NonNull Runnable onChanged
    ) {
        List<AgentModelSettings.CustomModelProfile> customs = agentSettings.getCustomProfiles();
        AgentModelSettings.CustomModelProfile activeProfile = agentSettings.resolveCustomProfile(customs);
        boolean directEnabled = agentSettings.isAdvancedDirectModelEnabled();
        addSectionLabel(activity, parent, "模型切换 · 点按渠道选择模型", palette);

        MaterialCardView card = createGroupCard(activity, palette);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);

        // First option: Pilgrimage Server Default
        list.addView(createChannelRow(
                activity,
                "巡礼服务端（默认）",
                "默认云端巡礼对话通道",
                "巡礼云端",
                "",
                true,
                !directEnabled,
                palette,
                () -> {
                    agentSettings.setAdvancedDirectModelEnabled(false);
                    onChanged.run();
                    Toast.makeText(activity, "已切换为巡礼服务端（默认）", Toast.LENGTH_SHORT).show();
                    parentDialog.dismiss();
                }
        ));

        // Keep the configured order and identity even when two channels offer the same model.
        for (AgentModelSettings.CustomModelProfile profile : customs) {
            list.addView(createDivider(activity, palette));
            String label = profile.label.isEmpty() ? profile.modelId : profile.label;
            String hostTag = PilgrimEvidenceCardHelper.extractEndpointHost(profile.baseUrl);
            list.addView(createChannelRow(
                    activity,
                    profile.channelName() + "  ›",
                    label,
                    shortProtocolBadgeLabel(profile.protocol),
                    hostTag,
                    false,
                    directEnabled && profile == activeProfile,
                    palette,
                    () -> {
                        if (profile.credential.isEmpty() || profile.baseUrl.isEmpty()) {
                            Toast.makeText(activity, "请先完善渠道地址与密钥", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        showChannelModelChooser(activity, agentSettings, profile, mainHandler, () -> {
                            agentSettings.setAdvancedDirectModelEnabled(true);
                            onChanged.run();
                            parentDialog.dismiss();
                        });
                    }
            ));
        }

        card.addView(list);
        parent.addView(card);
    }

    private static void showCustomModelEditor(
            @NonNull AppCompatActivity activity,
            @NonNull AgentModelSettings agentSettings,
            @Nullable AgentModelSettings.CustomModelProfile editing,
            @NonNull Runnable onSaved
    ) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LinearLayout root = createFormSheetRoot(
                activity,
                palette,
                editing == null ? "添加自定义第三方模型" : "编辑第三方模型",
                "兼容 OpenAI Chat / Responses 与 Anthropic Messages 协议，与本机 Agent 格式保持一致。"
        );

        EditText etLabel = addLabeledFormInput(activity, root, "显示名称", "例如：DeepSeek / Claude Sonnet", editing == null ? "" : editing.label, false, palette);
        EditText etBaseUrl = addLabeledFormInput(activity, root, "接口 Base URL", "如 https://api.openai.com/v1",
                editing == null ? "" : editing.baseUrl, false, palette);
        EditText etModelId = addLabeledFormInput(activity, root, "模型 ID", "如 gpt-4o / deepseek-reasoner",
                editing == null ? "" : editing.modelId, false, palette);
        EditText etCred = addLabeledFormInput(activity, root, "访问密钥",
                editing == null ? "输入 API 密钥" : "留空保持原密钥不变",
                "", true, palette);

        TextView tvFormError = new TextView(activity);
        tvFormError.setTextColor(palette.isDark ? 0xFFF87171 : 0xFFD92D20);
        tvFormError.setTextSize(12.5f);
        tvFormError.setVisibility(View.GONE);
        LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errLp.topMargin = dp(activity, 8);
        tvFormError.setLayoutParams(errLp);

        TextWatcher clearErrorWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (tvFormError.getVisibility() == View.VISIBLE) {
                    tvFormError.setVisibility(View.GONE);
                }
            }
        };
        etLabel.addTextChangedListener(clearErrorWatcher);
        etBaseUrl.addTextChangedListener(clearErrorWatcher);
        etModelId.addTextChangedListener(clearErrorWatcher);
        etCred.addTextChangedListener(clearErrorWatcher);

        MaterialButton btnFetchChannelModels = createPillButton(activity, "↻ 从渠道拉取并自选模型", palette, false);
        LinearLayout.LayoutParams fetchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fetchLp.topMargin = dp(activity, 10);
        btnFetchChannelModels.setLayoutParams(fetchLp);
        btnFetchChannelModels.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            String url = etBaseUrl.getText() == null ? "" : etBaseUrl.getText().toString().trim();
            String cred = etCred.getText() == null ? "" : etCred.getText().toString().trim();
            if (cred.isEmpty() && editing != null) cred = editing.credential;
            if (url.isEmpty() || (!url.startsWith("https://") && !url.startsWith("http://"))) {
                tvFormError.setText("请先填写有效的 Base URL（以 https:// 开头）");
                tvFormError.setVisibility(View.VISIBLE);
                UiMotionHelper.shakeError(etBaseUrl);
                return;
            }
            if (cred.isEmpty()) {
                tvFormError.setText("请先填写访问密钥后再拉取渠道模型");
                tvFormError.setVisibility(View.VISIBLE);
                UiMotionHelper.shakeError(etCred);
                return;
            }
            String currentId = etModelId.getText() == null ? "" : etModelId.getText().toString().trim();
            showChannelModelPickerForEditor(
                    activity,
                    agentSettings,
                    url,
                    cred,
                    currentId,
                    new Handler(Looper.getMainLooper()),
                    (pickedId, pickedLabel) -> {
                        etModelId.setText(pickedId);
                        if (etLabel.getText() == null || etLabel.getText().toString().trim().isEmpty()
                                || (editing != null && etLabel.getText().toString().trim().equals(editing.label))) {
                            etLabel.setText(pickedLabel);
                        }
                    }
            );
        });
        root.addView(btnFetchChannelModels);

        final String[] selectedProtocol = {
                editing == null ? AgentModelSettings.PROTOCOL_OPENAI_CHAT : editing.protocol
        };
        TextView tvProtoVal = new TextView(activity);
        tvProtoVal.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvProtoVal.setText("接口协议：" + protocolLabel(selectedProtocol[0]) + "（点此切换）");
        tvProtoVal.setTextSize(13f);
        tvProtoVal.setTypeface(null, Typeface.BOLD);
        tvProtoVal.setTextColor(readableAccent(palette));
        tvProtoVal.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        GradientDrawable protoBg = new GradientDrawable();
        protoBg.setCornerRadius(dp(activity, 16));
        protoBg.setColor(palette.softPrimaryBg);
        protoBg.setStroke(Math.max(1, dp(activity, 1)), withAlpha(palette.primary, palette.isDark ? 115 : 80));
        tvProtoVal.setBackground(protoBg);
        UiMotionHelper.attachSpringPress(tvProtoVal);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = dp(activity, 10);
        tvProtoVal.setLayoutParams(pLp);
        tvProtoVal.setOnClickListener(v -> {
            if (AgentModelSettings.PROTOCOL_OPENAI_CHAT.equals(selectedProtocol[0])) {
                selectedProtocol[0] = AgentModelSettings.PROTOCOL_OPENAI_RESPONSES;
            } else if (AgentModelSettings.PROTOCOL_OPENAI_RESPONSES.equals(selectedProtocol[0])) {
                selectedProtocol[0] = AgentModelSettings.PROTOCOL_ANTHROPIC_MESSAGES;
            } else {
                selectedProtocol[0] = AgentModelSettings.PROTOCOL_OPENAI_CHAT;
            }
            tvProtoVal.setText("接口协议：" + protocolLabel(selectedProtocol[0]) + "（点此切换）");
        });
        root.addView(tvProtoVal);

        MaterialSwitch swReasoning = new MaterialSwitch(activity);
        swReasoning.setText("支持推理强度参数（滑块联动）");
        swReasoning.setTextColor(palette.textPrimary);
        swReasoning.setChecked(editing == null || editing.supportsReasoning);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swLp.topMargin = dp(activity, 10);
        swReasoning.setLayoutParams(swLp);
        root.addView(swReasoning);

        root.addView(tvFormError);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = dp(activity, 12);
        actions.setLayoutParams(aLp);

        if (editing != null) {
            MaterialButton btnDel = createPillButton(activity, "删除", palette, false);
            btnDel.setMinHeight(dp(activity, 44));
            btnDel.setCornerRadius(dp(activity, 16));
            btnDel.setTextColor(palette.isDark ? 0xFFF87171 : Color.parseColor("#D92D20"));
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
            dLp.rightMargin = dp(activity, 8);
            btnDel.setLayoutParams(dLp);
            btnDel.setOnClickListener(v -> {
                agentSettings.deleteCustomProfile(editing.id);
                onSaved.run();
                dialog.dismiss();
                Toast.makeText(activity, "已移除自定义模型", Toast.LENGTH_SHORT).show();
            });
            actions.addView(btnDel);
        }

        MaterialButton btnSave = createPillButton(activity, "保存并立即启用", palette, true);
        btnSave.setMinHeight(dp(activity, 44));
        btnSave.setCornerRadius(dp(activity, 16));
        AppThemeStyler.stylePrimaryFilledButton(btnSave, palette);
        btnSave.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        btnSave.setOnClickListener(v -> {
            String label = etLabel.getText() == null ? "" : etLabel.getText().toString().trim();
            String url = etBaseUrl.getText() == null ? "" : etBaseUrl.getText().toString().trim();
            String modelId = etModelId.getText() == null ? "" : etModelId.getText().toString().trim();
            String cred = etCred.getText() == null ? "" : etCred.getText().toString().trim();
            if (cred.isEmpty() && editing != null) cred = editing.credential;

            if (label.isEmpty() || url.isEmpty() || modelId.isEmpty() || cred.isEmpty()) {
                tvFormError.setText("请完整填写显示名称、Base URL、模型 ID 与密钥");
                tvFormError.setVisibility(View.VISIBLE);
                EditText firstEmpty = label.isEmpty() ? etLabel : (url.isEmpty() ? etBaseUrl : (modelId.isEmpty() ? etModelId : etCred));
                UiMotionHelper.shakeError(firstEmpty);
                return;
            }
            if (!url.startsWith("https://") && !url.startsWith("http://")) {
                tvFormError.setText("Base URL 请以 https:// 或 http:// 开头");
                tvFormError.setVisibility(View.VISIBLE);
                UiMotionHelper.shakeError(etBaseUrl);
                return;
            }
            AgentModelSettings.CustomModelProfile saved = new AgentModelSettings.CustomModelProfile(
                    editing == null ? null : editing.id,
                    label,
                    url,
                    modelId,
                    selectedProtocol[0],
                    cred,
                    swReasoning.isChecked()
            );
            agentSettings.upsertCustomProfile(saved);
            agentSettings.selectCustomProfile(saved.id);
            agentSettings.setAdvancedDirectModelEnabled(true);
            onSaved.run();
            dialog.dismiss();
            Toast.makeText(activity, "已切换为自定义直连模型：" + saved.label, Toast.LENGTH_SHORT).show();
        });
        actions.addView(btnSave);
        root.addView(actions);

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static void loadAndShowVisionModelChooser(
            @NonNull AppCompatActivity activity,
            @NonNull VisionSettings visionSettings,
            @NonNull Runnable onUpdated
    ) {
        Toast.makeText(activity, "正在获取可用识图方案…", Toast.LENGTH_SHORT).show();
        TourInfoApiClient client = TourManagementBackendConfig.newClient(activity);
        Handler handler = new Handler(Looper.getMainLooper());
        client.getVisionOptions(new TourInfoApiClient.ApiCallback<VisionSettings.Catalog>() {
            @Override
            public void onSuccess(VisionSettings.Catalog catalog) {
                handler.post(() -> showVisionModelSheet(activity, visionSettings, catalog, onUpdated));
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                handler.post(() -> showVisionModelSheet(activity, visionSettings, null, onUpdated));
            }
        });
    }

    private static void showVisionModelSheet(
            @NonNull AppCompatActivity activity,
            @NonNull VisionSettings visionSettings,
            @Nullable VisionSettings.Catalog catalog,
            @NonNull Runnable onUpdated
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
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
                activity,
                "识图方案（独立于助手对话模型）",
                "选择用于首页识别地点与作品的识图方案",
                labels.toArray(new String[0]),
                descs.toArray(new String[0]),
                ids.toArray(new String[0]),
                visionSettings.profile(),
                selected -> {
                    int idx = ids.indexOf(selected);
                    String label = idx >= 0 ? labels.get(idx) : "智能推荐（默认）";
                    visionSettings.setProfile(selected, label);
                    onUpdated.run();
                }
        );
    }

    private static void showVisionThinkingChooser(
            @NonNull AppCompatActivity activity,
            @NonNull VisionSettings visionSettings,
            @NonNull Runnable onUpdated
    ) {
        AppThemeStyler.showChoiceBottomSheet(
                activity,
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
                    onUpdated.run();
                }
        );
    }

    @NonNull
    private static LinearLayout createFormSheetRoot(
            @NonNull AppCompatActivity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String title,
            @NonNull String subtitle
    ) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 22));

        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(activity, 12);
        handle.setLayoutParams(hLp);
        handle.setBackgroundResource(R.drawable.bg_sheet_handle);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        root.addView(handle);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextSize(17f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        root.addView(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setText(subtitle);
        tvSub.setTextSize(12f);
        tvSub.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(activity, 4);
        sLp.bottomMargin = dp(activity, 8);
        tvSub.setLayoutParams(sLp);
        root.addView(tvSub);
        return root;
    }

    @NonNull
    private static EditText addLabeledFormInput(
            @NonNull AppCompatActivity activity,
            @NonNull LinearLayout parent,
            @NonNull String label,
            @NonNull String hint,
            @NonNull String initial,
            boolean isPassword,
            @NonNull AppThemeStyler.Palette palette
    ) {
        TextView tvLabel = new TextView(activity);
        tvLabel.setText(label);
        tvLabel.setTextSize(12f);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.topMargin = dp(activity, 10);
        lLp.bottomMargin = dp(activity, 4);
        tvLabel.setLayoutParams(lLp);
        parent.addView(tvLabel);

        EditText et = new EditText(activity);
        et.setHint(hint);
        et.setText(initial);
        et.setSingleLine(true);
        et.setMinHeight(dp(activity, 44));
        et.setTextSize(14f);
        et.setTextColor(palette.textPrimary);
        et.setHintTextColor(palette.textSecondary);
        et.setInputType(isPassword
                ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI));
        GradientDrawable fieldBg = new GradientDrawable();
        fieldBg.setShape(GradientDrawable.RECTANGLE);
        fieldBg.setCornerRadius(dp(activity, 16));
        fieldBg.setColor(palette.surfaceElevated);
        fieldBg.setStroke(Math.max(1, dp(activity, 1)), palette.stroke);
        et.setBackground(fieldBg);
        et.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 11));
        et.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        parent.addView(et);
        return et;
    }

    private static void addSectionLabel(
            @NonNull AppCompatActivity activity,
            @NonNull LinearLayout parent,
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette
    ) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(activity, 14);
        lp.bottomMargin = dp(activity, 6);
        tv.setLayoutParams(lp);
        parent.addView(tv);
    }

    @NonNull
    private static MaterialCardView createDirectChannelCard(
            @NonNull AppCompatActivity activity,
            @NonNull AgentModelSettings agentSettings,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Runnable onChanged,
            @NonNull Runnable onRebuild
    ) {
        MaterialCardView card = createGroupCard(activity, palette);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));

        boolean directEnabled = agentSettings.isAdvancedDirectModelEnabled();
        AgentModelSettings.ResolvedEndpoint activeEp = agentSettings.resolveActiveEndpoint();

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText("使用自定义模型直连");
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(directEnabled ? readableAccent(palette) : palette.textPrimary);
        texts.addView(tvTitle);

        TextView tvStatus = new TextView(activity);
        tvStatus.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        if (directEnabled) {
            tvStatus.setText(activeEp.isReady()
                    ? "当前：" + ModelPolicy.label(activeEp, "")
                    : "已开启，请在下方添加自定义第三方模型");
            tvStatus.setTextColor(activeEp.isReady() ? readableAccent(palette) : palette.textSecondary);
        } else {
            tvStatus.setText(activeEp.isReady()
                    ? "当前：巡礼服务端（备用渠道需本次确认）"
                    : "当前：巡礼服务端");
            tvStatus.setTextColor(palette.textSecondary);
        }
        tvStatus.setTextSize(12f);
        tvStatus.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = dp(activity, 2);
        tvStatus.setLayoutParams(stLp);
        texts.addView(tvStatus);

        topRow.addView(texts);

        MaterialSwitch swDirect = new MaterialSwitch(activity);
        swDirect.setChecked(directEnabled);
        swDirect.setContentDescription("使用自定义模型直连");
        swDirect.setOnCheckedChangeListener((buttonView, isChecked) -> {
            UiMotionHelper.tick(buttonView);
            agentSettings.setAdvancedDirectModelEnabled(isChecked);
            onChanged.run();
            onRebuild.run();
            if (isChecked) {
                AgentModelSettings.ResolvedEndpoint ep = agentSettings.resolveActiveEndpoint();
                if (ep.isReady()) {
                    Toast.makeText(activity, "已启用自定义模型直连", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(activity, "已开启直连，请点击下方「＋ 添加模型」完成配置", Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(activity, "已切回巡礼服务端", Toast.LENGTH_SHORT).show();
            }
        });
        topRow.addView(swDirect);
        container.addView(topRow);

        TextView tvExplain = new TextView(activity);
        tvExplain.setText("关闭时优先由巡礼服务端处理对话；开启后直接调用下方选中的自定义模型。");
        tvExplain.setTextSize(11.5f);
        tvExplain.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        exLp.topMargin = dp(activity, 6);
        tvExplain.setLayoutParams(exLp);
        container.addView(tvExplain);

        topRow.setClickable(true);
        topRow.setOnClickListener(v -> swDirect.setChecked(!swDirect.isChecked()));

        card.addView(container);
        return card;
    }

    @NonNull
    private static MaterialCardView createGroupCard(@NonNull AppCompatActivity activity, @NonNull AppThemeStyler.Palette palette) {
        MaterialCardView card = new MaterialCardView(activity);
        card.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setTag(AppThemeStyler.TAG_GROUPED_CARD);
        card.setCardBackgroundColor(palette.surface);
        card.setRadius(dp(activity, 20));
        card.setCardElevation(0f);
        card.setStrokeColor(palette.stroke);
        card.setStrokeWidth(dp(activity, 1));
        return card;
    }

    @NonNull
    private static View createChannelRow(
            @NonNull AppCompatActivity activity,
            @NonNull String title,
            @NonNull String subtitle,
            @NonNull String channelBadgeText,
            @NonNull String hostTag,
            boolean cloudBadge,
            boolean active,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Runnable onClick
    ) {
        int accent = readableAccent(palette);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        row.setClickable(true);
        row.setFocusable(true);
        if (active) {
            row.setBackgroundColor(withAlpha(palette.softPrimaryBg, palette.isDark ? 210 : 230));
        }

        row.addView(createStatusDot(activity, active, false, palette));

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(dp(activity, 10));
        tLp.setMarginEnd(dp(activity, 8));
        texts.setLayoutParams(tLp);

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText(title);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        tvTitle.setTextColor(active ? accent : palette.textPrimary);
        tvTitle.setMaxLines(1);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(tvTitle);

        LinearLayout metaRow = new LinearLayout(activity);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(activity, 4);
        metaRow.setLayoutParams(metaLp);
        metaRow.addView(createChannelPillBadge(activity, channelBadgeText, cloudBadge, palette));
        if (!hostTag.isEmpty()) {
            metaRow.addView(createHostTag(activity, hostTag, palette));
        }
        texts.addView(metaRow);

        if (!subtitle.isEmpty()) {
            TextView tvSub = new TextView(activity);
            tvSub.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvSub.setText(subtitle);
            tvSub.setTextSize(11.6f);
            tvSub.setTextColor(palette.textSecondary);
            tvSub.setMaxLines(1);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(activity, 4);
            tvSub.setLayoutParams(subLp);
            texts.addView(tvSub);
        }
        row.addView(texts);

        TextView tvCheck = new TextView(activity);
        tvCheck.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvCheck.setText(active ? "✓" : "");
        tvCheck.setTextSize(15.5f);
        tvCheck.setTypeface(null, Typeface.BOLD);
        tvCheck.setTextColor(accent);
        row.addView(tvCheck);

        UiMotionHelper.attachSpringPress(row);
        row.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onClick.run();
        });
        return row;
    }

    @NonNull
    private static View createModelRow(
            @NonNull AppCompatActivity activity,
            @NonNull String title,
            @NonNull String subtitle,
            boolean selected,
            boolean showDefaultPill,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Runnable onClick
    ) {
        int accent = readableAccent(palette);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        row.setClickable(true);
        row.setFocusable(true);
        if (selected) {
            row.setBackgroundColor(withAlpha(palette.softPrimaryBg, palette.isDark ? 210 : 230));
        }

        row.addView(createStatusDot(activity, selected, false, palette));

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(dp(activity, 10));
        tLp.setMarginEnd(dp(activity, 8));
        texts.setLayoutParams(tLp);

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText(title);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tvTitle.setTextColor(selected ? accent : palette.textPrimary);
        tvTitle.setMaxLines(1);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(tvTitle);

        if (!subtitle.isEmpty()) {
            TextView tvSub = new TextView(activity);
            tvSub.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvSub.setText(subtitle);
            tvSub.setTextSize(11.5f);
            tvSub.setTextColor(palette.textSecondary);
            tvSub.setMaxLines(2);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(activity, 2);
            tvSub.setLayoutParams(subLp);
            texts.addView(tvSub);
        }
        row.addView(texts);

        if (showDefaultPill) {
            TextView tvDefaultBadge = new TextView(activity);
            tvDefaultBadge.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvDefaultBadge.setText("★ 当前默认");
            tvDefaultBadge.setTextSize(10.8f);
            tvDefaultBadge.setTypeface(null, Typeface.BOLD);
            tvDefaultBadge.setIncludeFontPadding(false);
            tvDefaultBadge.setTextColor(accent);
            tvDefaultBadge.setPadding(dp(activity, 8), dp(activity, 4), dp(activity, 8), dp(activity, 4));
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(dp(activity, 999));
            badgeBg.setColor(palette.isDark
                    ? withAlpha(palette.surfaceElevated, 235)
                    : withAlpha(Color.WHITE, 230));
            badgeBg.setStroke(Math.max(1, dp(activity, 1)), withAlpha(palette.primary, palette.isDark ? 135 : 95));
            tvDefaultBadge.setBackground(badgeBg);
            row.addView(tvDefaultBadge);
        } else if (selected) {
            TextView tvCheck = new TextView(activity);
            tvCheck.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvCheck.setText("✓");
            tvCheck.setTextSize(15.5f);
            tvCheck.setTypeface(null, Typeface.BOLD);
            tvCheck.setTextColor(accent);
            row.addView(tvCheck);
        }

        UiMotionHelper.attachSpringPress(row);
        row.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onClick.run();
        });
        return row;
    }

    @NonNull
    private static View createCustomModelRow(
            @NonNull AppCompatActivity activity,
            @NonNull AgentModelSettings.CustomModelProfile p,
            boolean selected,
            boolean activeDirect,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Runnable onSelect,
            @NonNull Runnable onPickChannelModel,
            @NonNull Runnable onEdit
    ) {
        int accent = readableAccent(palette);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 10), dp(activity, 12));
        if (selected) {
            row.setBackgroundColor(withAlpha(palette.softPrimaryBg, palette.isDark ? 195 : 225));
        }

        row.addView(createStatusDot(activity, activeDirect, selected && !activeDirect, palette));

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginStart(dp(activity, 10));
        texts.setLayoutParams(tLp);
        texts.setClickable(true);
        texts.setFocusable(true);
        UiMotionHelper.attachSpringPress(texts);
        texts.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onSelect.run();
        });

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText((selected ? "✓ " : "") + p.label);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tvTitle.setTextColor(selected ? accent : palette.textPrimary);
        tvTitle.setMaxLines(1);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(tvTitle);

        LinearLayout metaRow = new LinearLayout(activity);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(activity, 4);
        metaRow.setLayoutParams(metaLp);
        metaRow.addView(createChannelPillBadge(activity, shortProtocolBadgeLabel(p.protocol), false, palette));
        String hostTag = PilgrimEvidenceCardHelper.extractEndpointHost(p.baseUrl);
        if (!hostTag.isEmpty()) {
            metaRow.addView(createHostTag(activity, hostTag, palette));
        }
        texts.addView(metaRow);

        TextView tvSub = new TextView(activity);
        tvSub.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSub.setText(p.modelId + " · " + AgentModelSettings.maskCredential(p.credential));
        tvSub.setTextSize(11.3f);
        tvSub.setTextColor(palette.textSecondary);
        tvSub.setMaxLines(1);
        tvSub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(activity, 4);
        tvSub.setLayoutParams(subLp);
        texts.addView(tvSub);
        row.addView(texts);

        MaterialButton btnSwitchModel = createPillButton(activity, "换模型", palette, false);
        btnSwitchModel.setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 10), dp(activity, 6));
        LinearLayout.LayoutParams smLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        smLp.leftMargin = dp(activity, 6);
        smLp.rightMargin = dp(activity, 5);
        btnSwitchModel.setLayoutParams(smLp);
        btnSwitchModel.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onPickChannelModel.run();
        });
        row.addView(btnSwitchModel);

        MaterialButton btnEdit = createPillButton(activity, "编辑", palette, false);
        btnEdit.setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 10), dp(activity, 6));
        btnEdit.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onEdit.run();
        });
        row.addView(btnEdit);
        return row;
    }

    private interface ChannelModelPickedCallback {
        void onPicked(@NonNull String modelId, @NonNull String label);
    }

    private static void showChannelModelChooser(
            @NonNull AppCompatActivity activity,
            @NonNull AgentModelSettings agentSettings,
            @NonNull AgentModelSettings.CustomModelProfile profile,
            @NonNull Handler mainHandler,
            @NonNull Runnable onUpdated
    ) {
        showChannelModelPickerDialog(
                activity,
                agentSettings,
                profile.baseUrl,
                profile.credential,
                profile.modelId,
                profile,
                mainHandler,
                (pickedId, pickedLabel) -> {
                    if (agentSettings.switchCustomProfileModel(profile.id, pickedId, pickedLabel) == null) {
                        Toast.makeText(activity, "渠道已变更，请重新选择", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    onUpdated.run();
                    Toast.makeText(activity, "已切换渠道模型：" + pickedLabel, Toast.LENGTH_SHORT).show();
                }
        );
    }

    private static void showChannelModelPickerForEditor(
            @NonNull AppCompatActivity activity,
            @NonNull AgentModelSettings agentSettings,
            @NonNull String baseUrl,
            @NonNull String credential,
            @NonNull String currentModelId,
            @NonNull Handler mainHandler,
            @NonNull ChannelModelPickedCallback callback
    ) {
        showChannelModelPickerDialog(
                activity,
                agentSettings,
                baseUrl,
                credential,
                currentModelId,
                null,
                mainHandler,
                callback
        );
    }

    private static void showChannelModelPickerDialog(
            @NonNull AppCompatActivity activity,
            @NonNull AgentModelSettings agentSettings,
            @NonNull String baseUrl,
            @NonNull String credential,
            @NonNull String currentModelId,
            @Nullable AgentModelSettings.CustomModelProfile profile,
            @NonNull Handler mainHandler,
            @NonNull ChannelModelPickedCallback callback
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog sheet = new BottomSheetDialog(activity);
        final OpenCodeDirectClient directClient = new OpenCodeDirectClient(activity);

        LinearLayout root = createFormSheetRoot(
                activity,
                palette,
                profile == null ? "选择渠道内模型" : profile.channelName() + " · 选择模型",
                "同一接口与密钥下可随时切换该渠道提供的其他模型，支持实时拉取最新列表。"
        );

        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.bottomMargin = dp(activity, 10);
        bar.setLayoutParams(bLp);

        LinearLayout countWrap = new LinearLayout(activity);
        countWrap.setOrientation(LinearLayout.HORIZONTAL);
        countWrap.setGravity(Gravity.CENTER_VERTICAL);
        countWrap.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvCount = new TextView(activity);
        tvCount.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvCount.setTextSize(11.6f);
        tvCount.setTypeface(null, Typeface.BOLD);
        tvCount.setIncludeFontPadding(false);
        tvCount.setTextColor(readableAccent(palette));
        tvCount.setPadding(dp(activity, 10), dp(activity, 5), dp(activity, 10), dp(activity, 5));
        GradientDrawable countBg = new GradientDrawable();
        countBg.setCornerRadius(dp(activity, 999));
        countBg.setColor(palette.surfaceElevated);
        countBg.setStroke(Math.max(1, dp(activity, 1)), palette.stroke);
        tvCount.setBackground(countBg);
        countWrap.addView(tvCount);
        bar.addView(countWrap);

        MaterialButton btnRefresh = createPillButton(activity, "↻ 刷新列表", palette, false);
        bar.addView(btnRefresh);
        root.addView(bar);

        NestedScrollView scroll = new NestedScrollView(activity);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(dp(activity, 400), (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.52f))
        ));
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);

        MaterialCardView listCard = createGroupCard(activity, palette);
        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listCard.addView(listBox);
        scroll.addView(listCard);
        root.addView(scroll);

        final Runnable renderOptions = () -> {
            listBox.removeAllViews();
            List<AgentModelSettings.ModelOption> options = profile == null
                    ? agentSettings.getChannelModelOptions(baseUrl) : agentSettings.modelsForProfile(profile);
            tvCount.setText(options.isEmpty() ? "暂未发现模型" : ("✦ 共 " + options.size() + " 个可选模型"));
            tvCount.setTextColor(options.isEmpty() ? palette.textSecondary : readableAccent(palette));
            if (options.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText("正在或尚未获取到该渠道的模型列表，点击右上角「↻ 刷新列表」尝试从 /models 拉取。");
                empty.setTextSize(12.5f);
                empty.setTextColor(palette.textSecondary);
                empty.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
                listBox.addView(empty);
                return;
            }
            for (int i = 0; i < options.size(); i++) {
                final AgentModelSettings.ModelOption opt = options.get(i);
                boolean isCurrent = opt.id.equalsIgnoreCase(currentModelId);
                boolean isDefaultEntry = isCurrent || "渠道默认".equals(opt.subtitle);
                String sub = opt.subtitle.isEmpty() ? opt.id : (opt.id + " · " + opt.subtitle);
                listBox.addView(createModelRow(
                        activity,
                        opt.label,
                        sub,
                        isCurrent,
                        isDefaultEntry,
                        palette,
                        () -> {
                            callback.onPicked(opt.id, opt.label);
                            sheet.dismiss();
                        }
                ));
                if (i < options.size() - 1) {
                    listBox.addView(createDivider(activity, palette));
                }
            }
        };

        final Runnable triggerFetch = () -> {
            if (baseUrl.trim().isEmpty() || credential.trim().isEmpty()) {
                Toast.makeText(activity, "当前配置缺少 Base URL 或密钥，无法拉取列表", Toast.LENGTH_SHORT).show();
                return;
            }
            btnRefresh.setEnabled(false);
            btnRefresh.setText("拉取中…");
            directClient.fetchModels(baseUrl, credential, "model_picker_" + UUID.randomUUID().toString().substring(0, 6),
                    new OpenCodeDirectClient.ModelsCallback() {
                        @Override
                        public void onSuccess(@NonNull List<String> modelIds) {
                            agentSettings.saveDiscoveredChannelModels(baseUrl, modelIds);
                            mainHandler.post(() -> {
                                if (activity.isFinishing() || activity.isDestroyed()) return;
                                btnRefresh.setEnabled(true);
                                btnRefresh.setText("↻ 刷新列表");
                                renderOptions.run();
                                Toast.makeText(activity, "已同步 " + modelIds.size() + " 个渠道模型", Toast.LENGTH_SHORT).show();
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            mainHandler.post(() -> {
                                if (activity.isFinishing() || activity.isDestroyed()) return;
                                btnRefresh.setEnabled(true);
                                btnRefresh.setText("↻ 刷新列表");
                                String msg = error.getMessage() == null ? "拉取失败" : error.getMessage();
                                Toast.makeText(activity, "刷新模型列表失败：" + msg, Toast.LENGTH_SHORT).show();
                            });
                        }
                    });
        };

        btnRefresh.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            triggerFetch.run();
        });

        renderOptions.run();
        if (agentSettings.getChannelModelOptions(baseUrl).isEmpty() && !credential.trim().isEmpty()) {
            triggerFetch.run();
        }

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(sheet, root);
    }

    @NonNull
    private static View createActionRow(
            @NonNull AppCompatActivity activity,
            @NonNull String title,
            @NonNull String subtitle,
            @NonNull String actionText,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 12), dp(activity, 12));

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        texts.addView(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setText(subtitle);
        tvSub.setTextSize(11.5f);
        tvSub.setTextColor(palette.textSecondary);
        texts.addView(tvSub);
        row.addView(texts);

        MaterialButton btn = createPillButton(activity, actionText, palette, false);
        btn.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onClick.run();
        });
        row.addView(btn);
        return row;
    }

    @NonNull
    private static MaterialButton createPillButton(
            @NonNull AppCompatActivity activity,
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette,
            boolean primary
    ) {
        MaterialButton btn = new MaterialButton(activity);
        btn.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(12f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight(dp(activity, 34));
        btn.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));
        btn.setCornerRadius(dp(activity, 12));
        btn.setElevation(0f);
        btn.setStateListAnimator(null);
        btn.setBackgroundTintList(ColorStateList.valueOf(primary ? palette.primaryButtonBg : palette.softPrimaryBg));
        btn.setTextColor(primary ? palette.primaryButtonFg : readableAccent(palette));
        if (!primary) {
            btn.setStrokeWidth(Math.max(1, dp(activity, 1)));
            btn.setStrokeColor(ColorStateList.valueOf(withAlpha(palette.primary, palette.isDark ? 110 : 72)));
        }
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private static View createStatusDot(
            @NonNull AppCompatActivity activity,
            boolean liveActive,
            boolean standbySelected,
            @NonNull AppThemeStyler.Palette palette
    ) {
        View dot = new View(activity);
        dot.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        int size = dp(activity, 10);
        dot.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        if (liveActive) {
            int emerald = 0xFF1EC497;
            bg.setColor(emerald);
            bg.setStroke(Math.max(1, dp(activity, 2)), withAlpha(emerald, palette.isDark ? 96 : 72));
        } else if (standbySelected) {
            bg.setColor(Color.TRANSPARENT);
            bg.setStroke(Math.max(1, dp(activity, 2)), readableAccent(palette));
        } else {
            bg.setColor(Color.TRANSPARENT);
            bg.setStroke(Math.max(1, dp(activity, 2)), withAlpha(palette.textSecondary, palette.isDark ? 110 : 92));
        }
        dot.setBackground(bg);
        return dot;
    }

    @NonNull
    private static TextView createChannelPillBadge(
            @NonNull AppCompatActivity activity,
            @NonNull String label,
            boolean cloudBadge,
            @NonNull AppThemeStyler.Palette palette
    ) {
        TextView badge = new TextView(activity);
        badge.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        badge.setText(label);
        badge.setTextSize(10.4f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setIncludeFontPadding(false);
        badge.setSingleLine(true);
        badge.setPadding(dp(activity, 7), dp(activity, 3), dp(activity, 7), dp(activity, 3));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 999));
        if (cloudBadge) {
            bg.setColor(palette.isDark ? 0xFF133329 : 0xFFE6F8F0);
            bg.setStroke(Math.max(1, dp(activity, 1)), palette.isDark ? 0xFF236E55 : 0xFFA6E5C8);
            badge.setTextColor(palette.isDark ? 0xFF6EE7B7 : 0xFF0A6C4F);
        } else {
            bg.setColor(palette.softPrimaryBg);
            bg.setStroke(Math.max(1, dp(activity, 1)), withAlpha(palette.primary, palette.isDark ? 118 : 82));
            badge.setTextColor(readableAccent(palette));
        }
        badge.setBackground(bg);
        return badge;
    }

    @NonNull
    private static TextView createHostTag(
            @NonNull AppCompatActivity activity,
            @NonNull String host,
            @NonNull AppThemeStyler.Palette palette
    ) {
        TextView tvHost = new TextView(activity);
        tvHost.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvHost.setText(host);
        tvHost.setTextSize(10.4f);
        tvHost.setIncludeFontPadding(false);
        tvHost.setSingleLine(true);
        tvHost.setEllipsize(TextUtils.TruncateAt.END);
        tvHost.setTextColor(palette.textSecondary);
        tvHost.setPadding(dp(activity, 7), dp(activity, 3), dp(activity, 7), dp(activity, 3));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 8));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(activity, 1)), palette.stroke);
        tvHost.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(dp(activity, 6));
        tvHost.setLayoutParams(lp);
        return tvHost;
    }

    @NonNull
    private static String shortProtocolBadgeLabel(@NonNull String protocol) {
        if (AgentModelSettings.PROTOCOL_OPENAI_RESPONSES.equals(protocol)) return "Responses";
        if (AgentModelSettings.PROTOCOL_ANTHROPIC_MESSAGES.equals(protocol)) return "Anthropic";
        return "OpenAI Chat";
    }

    private static int readableAccent(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? palette.primary : palette.primaryButtonBg;
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    @NonNull
    private static View createDivider(@NonNull AppCompatActivity activity, @NonNull AppThemeStyler.Palette palette) {
        View v = new View(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1));
        lp.leftMargin = dp(activity, 14);
        lp.rightMargin = dp(activity, 14);
        v.setLayoutParams(lp);
        v.setBackgroundColor(palette.stroke);
        v.setTag(AppThemeStyler.TAG_DIVIDER_HAIRLINE);
        return v;
    }

    @NonNull
    private static String protocolLabel(@NonNull String protocol) {
        if (AgentModelSettings.PROTOCOL_OPENAI_RESPONSES.equals(protocol)) return "OpenAI Responses";
        if (AgentModelSettings.PROTOCOL_ANTHROPIC_MESSAGES.equals(protocol)) return "Anthropic Messages";
        return "OpenAI Chat";
    }

    private static int dp(@NonNull AppCompatActivity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
