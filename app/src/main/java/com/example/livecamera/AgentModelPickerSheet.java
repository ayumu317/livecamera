package com.example.livecamera;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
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
        tvSub.setText("对话模型（OpenCode Go / 自定义）与首页识图配置互不干扰");
        tvSub.setTextSize(11.5f);
        tvSub.setTextColor(palette.textSecondary);
        titleCol.addView(tvSub);
        head.addView(titleCol);

        MaterialButton btnRefresh = createPillButton(activity, "↻ 刷新", palette, false);
        head.addView(btnRefresh);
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

            // Section 0: Chat model channel switch (Pilgrimage Server default vs Advanced Direct Model)
            addSectionLabel(activity, content, "对话模型通道", palette);
            content.addView(createDirectChannelCard(
                    activity,
                    agentSettings,
                    palette,
                    onChanged,
                    () -> rebuildRef[0].run()
            ));

            // Section 1: Recommended OpenCode Go models (Codex Screenshot 2 style)
            addSectionLabel(activity, content, "推荐模型集 · OpenCode Go 频道", palette);
            MaterialCardView openCodeCard = createGroupCard(activity, palette);
            LinearLayout openCodeList = new LinearLayout(activity);
            openCodeList.setOrientation(LinearLayout.VERTICAL);

            boolean isOpenCodeActive = AgentModelSettings.PROVIDER_OPENCODE_GO.equals(agentSettings.getActiveProvider());
            String activeModelId = agentSettings.getActiveOpenCodeModelId();
            List<AgentModelSettings.ModelOption> recommended = agentSettings.getOpenCodeRecommendedModels();

            for (int i = 0; i < recommended.size(); i++) {
                final AgentModelSettings.ModelOption opt = recommended.get(i);
                boolean selected = isOpenCodeActive && opt.id.equals(activeModelId);
                openCodeList.addView(createModelRow(
                        activity,
                        opt.label,
                        opt.subtitle,
                        selected,
                        palette,
                        () -> {
                            agentSettings.selectOpenCodeModel(opt.id);
                            if (!agentSettings.getOpenCodeCredential().isEmpty()) {
                                agentSettings.setAdvancedDirectModelEnabled(true);
                                onChanged.run();
                                Toast.makeText(activity, "已切换为直连模型：" + opt.label, Toast.LENGTH_SHORT).show();
                                dialog.dismiss();
                            } else {
                                onChanged.run();
                                rebuildRef[0].run();
                                Toast.makeText(activity, "已选中 " + opt.label + "，请先在下方配置密钥后即可启用直连", Toast.LENGTH_SHORT).show();
                            }
                        }
                ));
                if (i < recommended.size() - 1) {
                    openCodeList.addView(createDivider(activity, palette));
                }
            }
            openCodeCard.addView(openCodeList);
            content.addView(openCodeCard);

            // OpenCode Go key status row
            MaterialCardView keyCard = createGroupCard(activity, palette);
            ((LinearLayout.LayoutParams) keyCard.getLayoutParams()).topMargin = dp(activity, 8);
            keyCard.addView(createActionRow(
                    activity,
                    "OpenCode Go 频道密钥",
                    agentSettings.getOpenCodeKeyStatusLabel(),
                    "配置",
                    palette,
                    () -> showOpenCodeKeyDialog(activity, agentSettings, () -> {
                        onChanged.run();
                        rebuildRef[0].run();
                    })
            ));
            content.addView(keyCard);

            // Section 2: Custom Third-Party Models (aligned with local Personal Agent!)
            LinearLayout customHeader = new LinearLayout(activity);
            customHeader.setOrientation(LinearLayout.HORIZONTAL);
            customHeader.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chLp.topMargin = dp(activity, 16);
            chLp.bottomMargin = dp(activity, 6);
            customHeader.setLayoutParams(chLp);

            TextView tvCustomTitle = new TextView(activity);
            tvCustomTitle.setText("自定义第三方模型（与本机 Agent 一致）");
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
                empty.setText("尚未添加自定义第三方模型，支持任意 OpenAI / Anthropic 兼容接口。");
                empty.setTextSize(12.5f);
                empty.setTextColor(palette.textSecondary);
                empty.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
                customList.addView(empty);
            } else {
                boolean isCustomActive = AgentModelSettings.PROVIDER_CUSTOM.equals(agentSettings.getActiveProvider());
                String activeCustomId = agentSettings.getActiveCustomProfileId();
                for (int i = 0; i < customs.size(); i++) {
                    final AgentModelSettings.CustomModelProfile p = customs.get(i);
                    boolean selected = isCustomActive && p.id.equals(activeCustomId);
                    customList.addView(createCustomModelRow(
                            activity,
                            p,
                            selected,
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

            // Section 3: Replicated Vision Recognition Settings (mutually independent from Agent chat models!)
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

        btnRefresh.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            String cred = agentSettings.getOpenCodeCredential();
            if (cred.isEmpty()) {
                Toast.makeText(activity, "请先配置 OpenCode Go 密钥后再刷新模型列表", Toast.LENGTH_SHORT).show();
                return;
            }
            btnRefresh.setEnabled(false);
            btnRefresh.setText("刷新中…");
            OpenCodeDirectClient client = new OpenCodeDirectClient(activity);
            client.fetchModels(
                    agentSettings.getOpenCodeBaseUrl(),
                    cred,
                    "pa_sync_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8),
                    new OpenCodeDirectClient.ModelsCallback() {
                        @Override
                        public void onSuccess(@NonNull List<String> modelIds) {
                            agentSettings.saveDiscoveredOpenCodeModels(modelIds);
                            mainHandler.post(() -> {
                                btnRefresh.setEnabled(true);
                                btnRefresh.setText("↻ 刷新");
                                rebuildRef[0].run();
                                Toast.makeText(activity, "已同步 OpenCode Go 最新模型列表（" + modelIds.size() + "）", Toast.LENGTH_SHORT).show();
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            mainHandler.post(() -> {
                                btnRefresh.setEnabled(true);
                                btnRefresh.setText("↻ 刷新");
                                Toast.makeText(activity, "刷新失败：" + error.getMessage(), Toast.LENGTH_SHORT).show();
                            });
                        }
                    }
            );
        });

        rebuildRef[0].run();
        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static void showOpenCodeKeyDialog(
            @NonNull AppCompatActivity activity,
            @NonNull AgentModelSettings agentSettings,
            @NonNull Runnable onSaved
    ) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LinearLayout root = createFormSheetRoot(activity, palette, "OpenCode Go 频道配置", "留空密钥则自动使用本机预置默认密钥；密钥仅保存在本地设备。");

        EditText etUrl = addFormInput(activity, root, "接口 Base URL", agentSettings.getOpenCodeBaseUrl(), false, palette);
        EditText etCred = addFormInput(activity, root, "覆盖密钥（留空保留当前默认）", "", true, palette);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = dp(activity, 14);
        actions.setLayoutParams(aLp);

        MaterialButton btnReset = createPillButton(activity, "恢复默认", palette, false);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rLp.rightMargin = dp(activity, 8);
        btnReset.setLayoutParams(rLp);
        btnReset.setOnClickListener(v -> {
            agentSettings.clearOpenCodeOverride();
            onSaved.run();
            dialog.dismiss();
            Toast.makeText(activity, "已恢复 OpenCode Go 默认配置", Toast.LENGTH_SHORT).show();
        });

        MaterialButton btnSave = createPillButton(activity, "保存配置", palette, true);
        btnSave.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        btnSave.setOnClickListener(v -> {
            String url = etUrl.getText() == null ? "" : etUrl.getText().toString().trim();
            String cred = etCred.getText() == null ? "" : etCred.getText().toString().trim();
            agentSettings.saveOpenCodeOverride(url.isEmpty() ? null : url, cred.isEmpty() ? null : cred);
            boolean hasCred = !agentSettings.getOpenCodeCredential().isEmpty();
            if (hasCred) {
                agentSettings.selectOpenCodeModel(agentSettings.getActiveOpenCodeModelId());
                agentSettings.setAdvancedDirectModelEnabled(true);
            }
            onSaved.run();
            dialog.dismiss();
            Toast.makeText(
                    activity,
                    hasCred ? "OpenCode Go 密钥已保存并启用自配直连" : "OpenCode Go 配置已保存",
                    Toast.LENGTH_SHORT
            ).show();
        });

        actions.addView(btnReset);
        actions.addView(btnSave);
        root.addView(actions);

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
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

        EditText etLabel = addFormInput(activity, root, "显示名称", editing == null ? "" : editing.label, false, palette);
        EditText etBaseUrl = addFormInput(activity, root, "接口 Base URL（如 https://api.openai.com/v1）",
                editing == null ? "" : editing.baseUrl, false, palette);
        EditText etModelId = addFormInput(activity, root, "模型 ID（如 gpt-4o / deepseek-reasoner）",
                editing == null ? "" : editing.modelId, false, palette);
        EditText etCred = addFormInput(activity, root,
                editing == null ? "访问密钥" : "访问密钥（留空保持原密钥不变）",
                "", true, palette);

        final String[] selectedProtocol = {
                editing == null ? AgentModelSettings.PROTOCOL_OPENAI_CHAT : editing.protocol
        };
        TextView tvProtoVal = new TextView(activity);
        tvProtoVal.setText("接口协议：" + protocolLabel(selectedProtocol[0]) + "（点此切换）");
        tvProtoVal.setTextSize(13f);
        tvProtoVal.setTypeface(null, Typeface.BOLD);
        tvProtoVal.setTextColor(palette.primary);
        tvProtoVal.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        GradientDrawable protoBg = new GradientDrawable();
        protoBg.setCornerRadius(dp(activity, 12));
        protoBg.setColor(palette.softPrimaryBg);
        tvProtoVal.setBackground(protoBg);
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

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = dp(activity, 14);
        actions.setLayoutParams(aLp);

        if (editing != null) {
            MaterialButton btnDel = createPillButton(activity, "删除", palette, false);
            btnDel.setTextColor(Color.parseColor("#D92D20"));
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
        btnSave.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        btnSave.setOnClickListener(v -> {
            String label = etLabel.getText() == null ? "" : etLabel.getText().toString().trim();
            String url = etBaseUrl.getText() == null ? "" : etBaseUrl.getText().toString().trim();
            String modelId = etModelId.getText() == null ? "" : etModelId.getText().toString().trim();
            String cred = etCred.getText() == null ? "" : etCred.getText().toString().trim();
            if (cred.isEmpty() && editing != null) cred = editing.credential;

            if (label.isEmpty() || url.isEmpty() || modelId.isEmpty() || cred.isEmpty()) {
                Toast.makeText(activity, "请完整填写名称、Base URL、模型 ID 与密钥", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!url.startsWith("https://") && !url.startsWith("http://")) {
                Toast.makeText(activity, "Base URL 请以 https:// 开头", Toast.LENGTH_SHORT).show();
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
    private static EditText addFormInput(
            @NonNull AppCompatActivity activity,
            @NonNull LinearLayout parent,
            @NonNull String hint,
            @NonNull String initial,
            boolean isPassword,
            @NonNull AppThemeStyler.Palette palette
    ) {
        EditText et = new EditText(activity);
        et.setHint(hint);
        et.setText(initial);
        et.setSingleLine(true);
        et.setTextSize(14f);
        et.setTextColor(palette.textPrimary);
        et.setHintTextColor(palette.textSecondary);
        et.setInputType(isPassword
                ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
                : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI));
        et.setBackgroundResource(R.drawable.bg_account_field);
        et.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(activity, 8);
        et.setLayoutParams(lp);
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
        tvTitle.setText(directEnabled ? "启用高级自配直连模型" : "默认走巡礼服务端");
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(directEnabled ? palette.primary : palette.textPrimary);
        texts.addView(tvTitle);

        TextView tvStatus = new TextView(activity);
        if (directEnabled) {
            tvStatus.setText(activeEp.isReady()
                    ? "当前直连：" + activeEp.displayLabel
                    : "已开启自配直连，请在下方选择模型并配置密钥后生效");
            tvStatus.setTextColor(activeEp.isReady() ? palette.primary : palette.textSecondary);
        } else {
            tvStatus.setText(activeEp.isReady()
                    ? "当前通道：巡礼服务端优先（云端对话暂未开放时自动切换 " + activeEp.displayLabel + "）"
                    : "当前通道：巡礼服务端（开启右侧开关并配置密钥可直连个人模型）");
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
        swDirect.setContentDescription("启用高级自配直连模型");
        swDirect.setOnCheckedChangeListener((buttonView, isChecked) -> {
            UiMotionHelper.tick(buttonView);
            agentSettings.setAdvancedDirectModelEnabled(isChecked);
            onChanged.run();
            onRebuild.run();
            if (isChecked) {
                AgentModelSettings.ResolvedEndpoint ep = agentSettings.resolveActiveEndpoint();
                if (ep.isReady()) {
                    Toast.makeText(activity, "已切换为直连模型：" + ep.displayLabel, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(activity, "已开启自配直连，请先在下方配置密钥或添加模型", Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(activity, "已切换为默认走巡礼服务端", Toast.LENGTH_SHORT).show();
            }
        });
        topRow.addView(swDirect);
        container.addView(topRow);

        TextView tvExplain = new TextView(activity);
        tvExplain.setText("默认使用巡礼服务端；若服务端对话尚未上线或希望直连个人模型，可开启自配直连并在下方选择模型与配置密钥。");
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
        card.setRadius(dp(activity, 18));
        card.setCardElevation(0f);
        card.setStrokeColor(palette.stroke);
        card.setStrokeWidth(dp(activity, 1));
        return card;
    }

    @NonNull
    private static View createModelRow(
            @NonNull AppCompatActivity activity,
            @NonNull String title,
            @NonNull String subtitle,
            boolean selected,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        row.setClickable(true);
        row.setFocusable(true);
        if (selected) row.setBackgroundColor(palette.softPrimaryBg);

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tvTitle.setTextColor(selected ? palette.primary : palette.textPrimary);
        texts.addView(tvTitle);

        if (!subtitle.isEmpty()) {
            TextView tvSub = new TextView(activity);
            tvSub.setText(subtitle);
            tvSub.setTextSize(11.5f);
            tvSub.setTextColor(palette.textSecondary);
            texts.addView(tvSub);
        }
        row.addView(texts);

        TextView tvCheck = new TextView(activity);
        tvCheck.setText(selected ? "✓" : "");
        tvCheck.setTextSize(16f);
        tvCheck.setTypeface(null, Typeface.BOLD);
        tvCheck.setTextColor(palette.primary);
        row.addView(tvCheck);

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
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Runnable onSelect,
            @NonNull Runnable onEdit
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 10), dp(activity, 11));
        if (selected) row.setBackgroundColor(palette.softPrimaryBg);

        LinearLayout texts = new LinearLayout(activity);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        texts.setClickable(true);
        texts.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onSelect.run();
        });

        TextView tvTitle = new TextView(activity);
        tvTitle.setText((selected ? "✓ " : "") + p.label);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tvTitle.setTextColor(selected ? palette.primary : palette.textPrimary);
        texts.addView(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setText(p.modelId + " · " + protocolLabel(p.protocol) + " · " + AgentModelSettings.maskCredential(p.credential));
        tvSub.setTextSize(11.5f);
        tvSub.setTextColor(palette.textSecondary);
        texts.addView(tvSub);
        row.addView(texts);

        MaterialButton btnEdit = createPillButton(activity, "编辑", palette, false);
        btnEdit.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onEdit.run();
        });
        row.addView(btnEdit);
        return row;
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
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(12f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinWidth(0);
        btn.setMinHeight(dp(activity, 34));
        btn.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));
        btn.setCornerRadius(dp(activity, 14));
        btn.setElevation(0f);
        btn.setStateListAnimator(null);
        btn.setBackgroundTintList(ColorStateList.valueOf(primary ? palette.primary : palette.softPrimaryBg));
        btn.setTextColor(primary ? Color.WHITE : palette.primary);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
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
