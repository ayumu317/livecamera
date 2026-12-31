package com.example.livecamera;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;

/**
 * Package-private UI helper for the floating 2-row composer dock, reasoning effort slider popover,
 * context ring usage popover & compact trigger wiring, carried context pill/thumbnail, thinking
 * indicator, PA connectivity status sheet, and feed compaction marker dividers.
 */
final class AgentComposerDockHelper {

    interface Callbacks {
        boolean isDestroyed();

        boolean isRequestRunning();

        void onClearContextClicked();

        void onCancelRequestClicked();

        void onSubmitInputText(@NonNull String text);

        void onModelControlsChanged();

        void onContextMeterRefreshRequested();

        void onTriggerManualCompaction();

        void onRecheckLiveAppChannel();

        void onVoiceInputClicked();
    }

    private final AppCompatActivity activity;
    private final AgentModelSettings modelSettings;
    private final TourAuthSession authSession;
    private final Callbacks callbacks;

    private final View layoutContextBar;
    @Nullable private final ImageView ivContextIcon;
    @Nullable private final ShapeableImageView ivContextThumb;
    private final TextView tvContextText;
    private final View btnClearContext;

    @Nullable private final TextView tvBridgeChip;
    @Nullable private final View layoutContextStats;
    @Nullable private final ContextRingView viewContextRing;
    @Nullable private final TextView tvContextMeterText;
    @Nullable private final TextView btnCompactContext;
    @Nullable private final View cardContextPopover;
    @Nullable private final TextView tvContextPopoverPercent;
    @Nullable private final TextView tvContextPopoverDetail;
    @Nullable private final View btnContextPopoverCompact;
    @Nullable private final View btnContextPopoverLimit;

    private final View layoutThinkingPill;
    private final ImageView ivThinkingSparkle;
    private final TextView tvThinkingStage;
    @Nullable private final View cardComposerDock;
    private final EditText etInput;
    private final MaterialButton btnSend;
    @Nullable private final MaterialButton btnVoiceInput;
    @Nullable private final MaterialButton btnPasteClue;

    @Nullable private final View cardReasoningPopover;
    @Nullable private final ImageView btnEffortPopoverFast;
    @Nullable private final TextView tvUltraFastBadge;
    @Nullable private final TextView tvEffortPopoverLevel;
    @Nullable private final TextView btnEffortPopoverModel;
    @Nullable private final View btnEffortPopoverReset;
    @Nullable private final ReasoningEffortSliderView sliderReasoningEffort;
    @Nullable private final TextView tvEffortPopoverDesc;
    @Nullable private final MaterialButton btnModelEffort;
    @Nullable private final MaterialButton btnModelSettings;

    @Nullable private ObjectAnimator sparkleAnimator;

    AgentComposerDockHelper(
            @NonNull AppCompatActivity activity,
            @NonNull View workspaceRoot,
            @NonNull AgentModelSettings modelSettings,
            @NonNull TourAuthSession authSession,
            @NonNull Callbacks callbacks
    ) {
        this.activity = activity;
        this.modelSettings = modelSettings;
        this.authSession = authSession;
        this.callbacks = callbacks;

        this.layoutContextBar = workspaceRoot.findViewById(R.id.layoutAgentContextBar);
        this.ivContextIcon = workspaceRoot.findViewById(R.id.ivAgentContextIcon);
        this.ivContextThumb = workspaceRoot.findViewById(R.id.ivAgentContextThumb);
        this.tvContextText = workspaceRoot.findViewById(R.id.tvAgentContextText);
        this.btnClearContext = workspaceRoot.findViewById(R.id.btnAgentClearContext);
        if (this.ivContextThumb != null) {
            this.ivContextThumb.setShapeAppearanceModel(
                    this.ivContextThumb.getShapeAppearanceModel().toBuilder()
                            .setAllCornerSizes(dp(activity, 8))
                            .build()
            );
        }

        this.tvBridgeChip = workspaceRoot.findViewById(R.id.tvAgentBridgeChip);
        this.layoutContextStats = workspaceRoot.findViewById(R.id.layoutAgentContextStats);
        this.viewContextRing = workspaceRoot.findViewById(R.id.viewAgentContextRing);
        this.tvContextMeterText = workspaceRoot.findViewById(R.id.tvAgentContextMeterText);
        this.btnCompactContext = workspaceRoot.findViewById(R.id.btnAgentCompact);
        this.cardContextPopover = workspaceRoot.findViewById(R.id.cardAgentContextPopover);
        this.tvContextPopoverPercent = workspaceRoot.findViewById(R.id.tvContextPopoverPercent);
        this.tvContextPopoverDetail = workspaceRoot.findViewById(R.id.tvContextPopoverDetail);
        this.btnContextPopoverCompact = workspaceRoot.findViewById(R.id.btnContextPopoverCompact);
        this.btnContextPopoverLimit = workspaceRoot.findViewById(R.id.btnContextPopoverLimit);

        this.layoutThinkingPill = workspaceRoot.findViewById(R.id.layoutAgentThinkingPill);
        this.ivThinkingSparkle = workspaceRoot.findViewById(R.id.ivAgentThinkingSparkle);
        this.tvThinkingStage = workspaceRoot.findViewById(R.id.tvAgentThinkingStage);
        this.cardComposerDock = workspaceRoot.findViewById(R.id.cardAgentComposerDock);
        this.etInput = workspaceRoot.findViewById(R.id.etAgentInput);
        this.btnSend = workspaceRoot.findViewById(R.id.btnAgentSend);
        this.btnVoiceInput = workspaceRoot.findViewById(R.id.btnAgentVoiceInput);
        this.btnPasteClue = workspaceRoot.findViewById(R.id.btnAgentPasteClue);

        this.cardReasoningPopover = workspaceRoot.findViewById(R.id.cardAgentReasoningPopover);
        this.btnEffortPopoverFast = workspaceRoot.findViewById(R.id.btnEffortPopoverFast);
        this.tvUltraFastBadge = workspaceRoot.findViewById(R.id.tvUltraFastBadge);
        this.tvEffortPopoverLevel = workspaceRoot.findViewById(R.id.tvEffortPopoverLevel);
        this.btnEffortPopoverModel = workspaceRoot.findViewById(R.id.btnEffortPopoverModel);
        this.btnEffortPopoverReset = workspaceRoot.findViewById(R.id.btnEffortPopoverReset);
        this.sliderReasoningEffort = workspaceRoot.findViewById(R.id.sliderReasoningEffort);
        this.tvEffortPopoverDesc = workspaceRoot.findViewById(R.id.tvEffortPopoverDesc);
        this.btnModelEffort = workspaceRoot.findViewById(R.id.btnAgentModelEffort);
        this.btnModelSettings = workspaceRoot.findViewById(R.id.btnAgentModelSettings);
    }

    void prefillInputText(@Nullable String text) {
        if (etInput == null || text == null || text.trim().isEmpty()) {
            return;
        }
        String trimmed = text.trim();
        etInput.setText(trimmed);
        etInput.setSelection(trimmed.length());
        etInput.requestFocus();
    }

    void bindInteractions() {
        if (btnClearContext != null) {
            btnClearContext.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                callbacks.onClearContextClicked();
            });
        }

        UiMotionHelper.attachSpringPress(btnSend);
        btnSend.setOnClickListener(v -> {
            if (callbacks.isRequestRunning()) {
                callbacks.onCancelRequestClicked();
                return;
            }
            String text = etInput.getText() == null ? "" : etInput.getText().toString().trim();
            if (text.isEmpty()) return;
            etInput.setText("");
            callbacks.onSubmitInputText(text);
        });

        etInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND && !callbacks.isRequestRunning()) {
                btnSend.performClick();
                return true;
            }
            return false;
        });

        if (btnModelEffort != null) {
            UiMotionHelper.attachSpringPress(btnModelEffort);
            btnModelEffort.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                toggleReasoningPopover();
            });
        }
        if (btnModelSettings != null) {
            UiMotionHelper.attachSpringPress(btnModelSettings);
            btnModelSettings.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideReasoningPopover();
                AgentModelPickerSheet.show(activity, modelSettings, callbacks::onModelControlsChanged);
            });
        }
        if (btnVoiceInput != null) {
            UiMotionHelper.attachSpringPress(btnVoiceInput);
            btnVoiceInput.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideAllPopovers();
                callbacks.onVoiceInputClicked();
            });
        }
        if (btnPasteClue != null) {
            UiMotionHelper.attachSpringPress(btnPasteClue);
            btnPasteClue.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideAllPopovers();
                handlePasteClipboardClueClick();
            });
        }
        if (btnEffortPopoverModel != null) {
            btnEffortPopoverModel.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideReasoningPopover();
                AgentModelPickerSheet.showQuickModelSwitcher(activity, modelSettings, callbacks::onModelControlsChanged);
            });
        }
        if (btnEffortPopoverFast != null) {
            UiMotionHelper.attachSpringPress(btnEffortPopoverFast);
            btnEffortPopoverFast.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                boolean next = !modelSettings.isUltraFastEnabled();
                modelSettings.setUltraFastEnabled(next);
                callbacks.onModelControlsChanged();
                Toast.makeText(activity, next ? "⚡ UltraFast · 1.5 倍速度已开启" : "已关闭 UltraFast 加速", Toast.LENGTH_SHORT).show();
            });
        }
        if (btnEffortPopoverReset != null) {
            btnEffortPopoverReset.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                modelSettings.resetReasoningEffort();
                callbacks.onModelControlsChanged();
            });
        }
        if (sliderReasoningEffort != null) {
            sliderReasoningEffort.setStepCount(AgentModelSettings.EFFORT_VALUES.length);
            sliderReasoningEffort.setOnStepChangedListener((stepIndex, fromUser) -> {
                modelSettings.setReasoningEffortByIndex(stepIndex);
                callbacks.onModelControlsChanged();
            });
        }
        if (tvBridgeChip != null) {
            UiMotionHelper.attachSpringPress(tvBridgeChip);
            tvBridgeChip.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideContextPopover();
                hideReasoningPopover();
                showPaConnectivitySheet();
            });
        }
        if (layoutContextStats != null) {
            UiMotionHelper.attachSpringPress(layoutContextStats);
            layoutContextStats.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                toggleContextPopover();
            });
        }
        if (btnCompactContext != null) {
            UiMotionHelper.attachSpringPress(btnCompactContext);
            btnCompactContext.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideContextPopover();
                callbacks.onTriggerManualCompaction();
            });
        }
        if (btnContextPopoverCompact != null) {
            btnContextPopoverCompact.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideContextPopover();
                callbacks.onTriggerManualCompaction();
            });
        }
        if (btnContextPopoverLimit != null) {
            btnContextPopoverLimit.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                hideContextPopover();
                activity.startActivity(new Intent(activity, AgentSettingsActivity.class));
            });
        }
        etInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                callbacks.onContextMeterRefreshRequested();
            }
        });
    }

    @NonNull
    String getDraftInputText() {
        return etInput.getText() == null ? "" : etInput.getText().toString();
    }

    void submitDraftNow() {
        if (callbacks.isRequestRunning() || etInput == null) {
            return;
        }
        String text = getDraftInputText().trim();
        if (text.isEmpty()) {
            return;
        }
        etInput.setText("");
        callbacks.onSubmitInputText(text);
    }

    void applyVoiceTranscript(@Nullable String transcript) {
        if (etInput == null || transcript == null || transcript.trim().isEmpty()) {
            return;
        }
        String merged = PilgrimVoiceInputHelper.mergeTranscriptWithDraft(getDraftInputText(), transcript);
        if (merged.trim().isEmpty()) {
            return;
        }
        prefillInputText(merged);
        highlightComposerClueArrival("✦ 已识别语音输入");
    }

    void highlightComposerClueArrival(@NonNull String bannerMessage) {
        View hapticTarget = cardComposerDock != null ? cardComposerDock : etInput;
        UiMotionHelper.confirm(hapticTarget);
        if (cardComposerDock != null) {
            UiMotionHelper.pulseMorph(cardComposerDock);
        }
        AppFeedbackBarHelper.showUndo(
                activity,
                bannerMessage,
                "立即发送",
                AppFeedbackBarHelper.DEFAULT_UNDO_DURATION_MS,
                this::submitDraftNow,
                null
        );
    }

    private void handlePasteClipboardClueClick() {
        CharSequence rawClipText = null;
        try {
            ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null && clipboard.hasPrimaryClip()) {
                ClipData clipData = clipboard.getPrimaryClip();
                if (clipData != null && clipData.getItemCount() > 0) {
                    ClipData.Item item = clipData.getItemAt(0);
                    if (item != null) {
                        rawClipText = item.coerceToText(activity);
                    }
                }
            }
        } catch (Exception ignored) {
            rawClipText = null;
        }
        ExternalClueIntentHelper.ClipboardClue clue = ExternalClueIntentHelper.parseClipboardClue(rawClipText);
        if (clue == null || clue.prefillPrompt.isEmpty()) {
            AppFeedbackBarHelper.show(activity, "剪贴板暂无地点或链接线索", AppFeedbackBarHelper.Tone.WARNING);
            return;
        }
        prefillInputText(clue.prefillPrompt);
        String previewSuffix = clue.displayPreview.isEmpty() ? "" : (" · " + clue.displayPreview);
        highlightComposerClueArrival("✦ 已载入「" + clue.sourceLabel + "」线索" + previewSuffix);
    }

    void toggleReasoningPopover() {
        if (cardReasoningPopover == null) return;
        if (cardReasoningPopover.getVisibility() == View.VISIBLE) {
            hideReasoningPopover();
        } else {
            hideContextPopover();
            callbacks.onModelControlsChanged();
            UiMotionHelper.animatePopoverShow(cardReasoningPopover);
        }
    }

    void hideReasoningPopover() {
        if (cardReasoningPopover != null && cardReasoningPopover.getVisibility() == View.VISIBLE) {
            cardReasoningPopover.animate().cancel();
            cardReasoningPopover.setVisibility(View.GONE);
        }
    }

    void toggleContextPopover() {
        if (cardContextPopover == null) return;
        if (cardContextPopover.getVisibility() == View.VISIBLE) {
            hideContextPopover();
        } else {
            hideReasoningPopover();
            callbacks.onContextMeterRefreshRequested();
            UiMotionHelper.animatePopoverShow(cardContextPopover);
        }
    }

    void hideContextPopover() {
        if (cardContextPopover != null && cardContextPopover.getVisibility() == View.VISIBLE) {
            cardContextPopover.animate().cancel();
            cardContextPopover.setVisibility(View.GONE);
        }
    }

    void hideAllPopovers() {
        hideReasoningPopover();
        hideContextPopover();
    }

    void refreshModelControlsViews(@NonNull AppThemeStyler.Palette palette) {
        AgentModelSettings.ResolvedEndpoint directEp = modelSettings.resolveEffectiveDirectEndpoint();
        int stepIdx = modelSettings.getReasoningEffortIndex();
        boolean fast = modelSettings.isUltraFastEnabled();
        String effortLabel = AgentModelSettings.effortLabelForIndex(stepIdx);
        String effortDesc = AgentModelSettings.EFFORT_DESCRIPTIONS[stepIdx];
        int tierAccent = AgentModelSettings.effortAccentColorForIndex(stepIdx, palette.isDark);

        if (btnModelEffort != null) {
            if (directEp == null) {
                btnModelEffort.setText((fast ? "⚡ " : "") + "巡礼服务端 · " + effortLabel);
            } else {
                String shortModel = directEp.displayLabel;
                if (shortModel.length() > 14) shortModel = shortModel.substring(0, 13) + "…";
                btnModelEffort.setText((fast ? "⚡ " : "") + shortModel + " · " + effortLabel);
            }
            btnModelEffort.setTextColor(stepIdx >= 4 || fast ? tierAccent : palette.textPrimary);
            btnModelEffort.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
            btnModelEffort.setStrokeColor(ColorStateList.valueOf(stepIdx >= 4 || fast ? tierAccent : palette.stroke));
        }
        int frostedFill = palette.isDark
                ? Color.argb(215, Color.red(palette.surfaceElevated), Color.green(palette.surfaceElevated), Color.blue(palette.surfaceElevated))
                : palette.softPrimaryBg;
        int frostedStroke = palette.isDark
                ? Color.argb(230, Color.red(palette.stroke), Color.green(palette.stroke), Color.blue(palette.stroke))
                : palette.stroke;
        int accentTint = palette.isDark ? palette.primary : palette.primaryButtonBg;
        if (btnVoiceInput != null) {
            btnVoiceInput.setBackgroundTintList(ColorStateList.valueOf(frostedFill));
            btnVoiceInput.setStrokeColor(ColorStateList.valueOf(frostedStroke));
            btnVoiceInput.setStrokeWidth(Math.max(1, dp(activity, 1)));
            btnVoiceInput.setTextColor(accentTint);
            btnVoiceInput.setIconTint(ColorStateList.valueOf(accentTint));
        }
        if (btnPasteClue != null) {
            btnPasteClue.setBackgroundTintList(ColorStateList.valueOf(frostedFill));
            btnPasteClue.setStrokeColor(ColorStateList.valueOf(frostedStroke));
            btnPasteClue.setStrokeWidth(Math.max(1, dp(activity, 1)));
            btnPasteClue.setTextColor(accentTint);
            btnPasteClue.setIconTint(ColorStateList.valueOf(accentTint));
        }
        if (btnEffortPopoverFast != null) {
            int boltColor = fast
                    ? (palette.isDark ? Color.parseColor("#C084FC") : Color.parseColor("#9333EA"))
                    : palette.textSecondary;
            btnEffortPopoverFast.setImageTintList(ColorStateList.valueOf(boltColor));
            if (fast) {
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(Color.argb(palette.isDark ? 52 : 36, 147, 51, 234));
                btnEffortPopoverFast.setBackground(bg);
            } else {
                btnEffortPopoverFast.setBackground(null);
            }
        }
        if (tvUltraFastBadge != null) {
            tvUltraFastBadge.setVisibility(fast ? View.VISIBLE : View.GONE);
        }
        if (tvEffortPopoverLevel != null) {
            tvEffortPopoverLevel.setText(effortLabel);
            tvEffortPopoverLevel.setTextColor(tierAccent);
        }
        if (btnEffortPopoverModel != null) {
            btnEffortPopoverModel.setText(directEp == null
                    ? "巡礼服务端（默认） ›"
                    : (directEp.displayLabel + " ›"));
            btnEffortPopoverModel.setTextColor(palette.textSecondary);
        }
        if (tvEffortPopoverDesc != null) {
            tvEffortPopoverDesc.setText(effortDesc);
            tvEffortPopoverDesc.setTextColor(palette.textSecondary);
        }
        if (sliderReasoningEffort != null) {
            sliderReasoningEffort.applyTheme(palette);
            sliderReasoningEffort.setUltraFast(fast);
            if (sliderReasoningEffort.getCurrentStep() != stepIdx) {
                sliderReasoningEffort.setCurrentStep(stepIdx, false);
            }
        }
    }

    void refreshBridgeChip() {
        if (tvBridgeChip == null) return;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        boolean enabled = modelSettings.isAppTakeoverEnabled();
        if (!enabled) {
            tvBridgeChip.setText("○ PA 已暂停");
            styleDraftBadgePill(activity, tvBridgeChip, palette);
            return;
        }
        tvBridgeChip.setText("● PA 已联通");
        styleSuccessBadgePill(activity, tvBridgeChip, palette);
    }

    void refreshContextMeter(
            @NonNull AgentContextCompactor.ContextUsageSnapshot usage,
            boolean isCompacting,
            boolean isRequestRunning
    ) {
        if (callbacks.isDestroyed()) return;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        int accentColor = usage.usagePercent >= 85
                ? (palette.isDark ? Color.parseColor("#F87171") : Color.parseColor("#DC2626"))
                : (usage.usagePercent >= 60
                        ? (palette.isDark ? Color.parseColor("#FBBF24") : Color.parseColor("#D97706"))
                        : (palette.isDark ? Color.parseColor("#94A3B8") : Color.parseColor("#64748B")));
        int trackColor = palette.isDark ? Color.parseColor("#33FFFFFF") : Color.parseColor("#22000000");

        if (viewContextRing != null) {
            viewContextRing.setRingColors(trackColor, accentColor);
            float fraction = usage.contextWindowTokens > 0
                    ? (usage.totalUsedTokens / (float) usage.contextWindowTokens)
                    : 0f;
            viewContextRing.setProgressFraction(fraction, usage.totalUsedTokens > 0);
        }
        if (tvContextMeterText != null) {
            tvContextMeterText.setText(usage.usagePercent + "%");
            tvContextMeterText.setTextColor(usage.usagePercent >= 60 ? accentColor : palette.textSecondary);
        }
        if (tvContextPopoverPercent != null) {
            String compactNote = usage.compressionCount > 0 ? (" · 已压缩×" + usage.compressionCount) : "";
            tvContextPopoverPercent.setText(usage.usagePercent + "% 已用" + compactNote);
            tvContextPopoverPercent.setTextColor(usage.usagePercent >= 85
                    ? Color.parseColor("#FCA5A5")
                    : (usage.usagePercent >= 60 ? Color.parseColor("#FCD34D") : Color.parseColor("#D1D5DB")));
        }
        if (tvContextPopoverDetail != null) {
            tvContextPopoverDetail.setText("已用 "
                    + AgentContextCompactor.formatTokenCount(usage.totalUsedTokens)
                    + " 标记，共 "
                    + AgentContextCompactor.formatTokenCount(usage.contextWindowTokens));
        }
        if (btnCompactContext != null) {
            boolean showInlineCompact = usage.usagePercent >= 75 || isCompacting;
            boolean wasGone = btnCompactContext.getVisibility() != View.VISIBLE;
            btnCompactContext.setVisibility(showInlineCompact ? View.VISIBLE : View.GONE);
            btnCompactContext.setEnabled(!isCompacting && !isRequestRunning);
            btnCompactContext.setAlpha((isCompacting || isRequestRunning) ? 0.55f : 1.0f);
            btnCompactContext.setText(isCompacting ? "压缩中" : "压缩");
            btnCompactContext.setTextColor(usage.usagePercent >= 85
                    ? (palette.isDark ? Color.parseColor("#F87171") : Color.parseColor("#DC2626"))
                    : palette.primary);
            if (showInlineCompact && wasGone) {
                UiMotionHelper.springPopIn(btnCompactContext, 0L);
            }
        }
    }

    void refreshContextPill(
            @NonNull TourAgentModels.AgentContextSnapshot currentContext,
            @NonNull String carriedContextPhotoUri
    ) {
        if (layoutContextBar == null || tvContextText == null) return;
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        int readableAccent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        if (currentContext.hasVisibleContext()) {
            layoutContextBar.setVisibility(View.VISIBLE);
            tvContextText.setText("已携带：" + currentContext.buildContextLabel());
            tvContextText.setTextColor(readableAccent);
            if (ivContextIcon != null) {
                ivContextIcon.setImageTintList(ColorStateList.valueOf(readableAccent));
            }
            String thumbUri = AgentTraceSummaryHelper.resolveContextThumbnailUri(
                    currentContext,
                    carriedContextPhotoUri
            );
            bindContextThumbnail(thumbUri, palette);
        } else {
            layoutContextBar.setVisibility(View.GONE);
            bindContextThumbnail("", palette);
        }
    }

    private void bindContextThumbnail(
            @NonNull String thumbUri,
            @NonNull AppThemeStyler.Palette palette
    ) {
        if (ivContextThumb == null) {
            if (ivContextIcon != null) {
                ivContextIcon.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (thumbUri.isEmpty() || callbacks.isDestroyed() || activity.isFinishing() || activity.isDestroyed()) {
            ivContextThumb.setVisibility(View.GONE);
            if (!activity.isDestroyed()) {
                try {
                    Glide.with(activity).clear(ivContextThumb);
                } catch (Exception ignored) {
                }
            }
            if (ivContextIcon != null) {
                ivContextIcon.setVisibility(View.VISIBLE);
            }
            return;
        }
        ivContextThumb.setBackgroundColor(palette.placeholderBg);
        ivContextThumb.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        ivContextThumb.setStrokeWidth(Math.max(1, dp(activity, 1)));
        ivContextThumb.setVisibility(View.VISIBLE);
        if (ivContextIcon != null) {
            ivContextIcon.setVisibility(View.GONE);
        }
        try {
            Glide.with(activity)
                    .load(thumbUri)
                    .transform(new CenterCrop(), new RoundedCorners(dp(activity, 8)))
                    .listener(new RequestListener<Drawable>() {
                        @Override
                        public boolean onLoadFailed(
                                @Nullable GlideException e,
                                Object model,
                                Target<Drawable> target,
                                boolean isFirstResource
                        ) {
                            if (!callbacks.isDestroyed() && ivContextThumb != null) {
                                ivContextThumb.setVisibility(View.GONE);
                                if (ivContextIcon != null) {
                                    ivContextIcon.setVisibility(View.VISIBLE);
                                }
                            }
                            return false;
                        }

                        @Override
                        public boolean onResourceReady(
                                Drawable resource,
                                Object model,
                                Target<Drawable> target,
                                DataSource dataSource,
                                boolean isFirstResource
                        ) {
                            return false;
                        }
                    })
                    .into(ivContextThumb);
        } catch (Exception ignored) {
            ivContextThumb.setVisibility(View.GONE);
            if (ivContextIcon != null) {
                ivContextIcon.setVisibility(View.VISIBLE);
            }
        }
    }

    void startThinkingIndicator(@NonNull String stageLabel) {
        if (layoutThinkingPill == null || tvThinkingStage == null) return;
        tvThinkingStage.setText(stageLabel);
        layoutThinkingPill.setVisibility(View.VISIBLE);
        if (ivThinkingSparkle != null && sparkleAnimator == null && ValueAnimator.areAnimatorsEnabled()) {
            sparkleAnimator = ObjectAnimator.ofFloat(ivThinkingSparkle, View.ROTATION, 0f, 360f);
            sparkleAnimator.setDuration(2200L);
            sparkleAnimator.setRepeatCount(ValueAnimator.INFINITE);
            sparkleAnimator.setInterpolator(new LinearInterpolator());
            sparkleAnimator.start();
        }
    }

    void stopThinkingIndicator() {
        if (sparkleAnimator != null) {
            sparkleAnimator.cancel();
            sparkleAnimator = null;
        }
        if (ivThinkingSparkle != null) {
            ivThinkingSparkle.setRotation(0f);
        }
        if (layoutThinkingPill != null) {
            layoutThinkingPill.setVisibility(View.GONE);
        }
    }

    void updateSendButtonState(boolean isRequestRunning, boolean animate) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        btnSend.setAlpha(1.0f);
        if (isRequestRunning) {
            btnSend.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D92D20")));
            btnSend.setIconTint(ColorStateList.valueOf(Color.WHITE));
            btnSend.setCornerRadius(dp(activity, 10));
            btnSend.setIconResource(R.drawable.ic_stop_square);
            btnSend.setContentDescription("停止生成");
        } else {
            btnSend.setBackgroundTintList(ColorStateList.valueOf(palette.primaryButtonBg));
            btnSend.setIconTint(ColorStateList.valueOf(palette.primaryButtonFg));
            btnSend.setCornerRadius(dp(activity, 18));
            btnSend.setIconResource(R.drawable.ic_send_arrow);
            btnSend.setContentDescription("发送给巡礼助手");
        }
        if (animate) {
            UiMotionHelper.pulseMorph(btnSend);
        }
    }

    void showPaConnectivitySheet() {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        boolean appChannelOn = modelSettings.isAppTakeoverEnabled();

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(activity, 20), dp(activity, 16), dp(activity, 20), dp(activity, 22));

        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(activity);
        title.setText("PA 联通状态");
        title.setTextSize(17f);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(palette.textPrimary);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerRow.addView(title);

        TextView badge = new TextView(activity);
        badge.setText(appChannelOn ? "● 已联通" : "○ 已暂停");
        badge.setTextSize(11.5f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        if (appChannelOn) {
            styleSuccessBadgePill(activity, badge, palette);
        } else {
            styleDraftBadgePill(activity, badge, palette);
        }
        headerRow.addView(badge);
        root.addView(headerRow);

        AgentModelSettings.ResolvedEndpoint directEp = modelSettings.resolveEffectiveDirectEndpoint();
        AgentModelSettings.ResolvedEndpoint fallbackEp = directEp == null
                ? modelSettings.resolveFallbackDirectEndpoint()
                : null;
        String engineLabel;
        if (directEp != null) {
            engineLabel = "高级自配 · 第三方 · " + directEp.displayLabel;
        } else if (fallbackEp != null) {
            engineLabel = "巡礼服务端优先 · 备选 " + fallbackEp.displayLabel;
        } else {
            engineLabel = "巡礼服务端（默认）";
        }

        PaDeviceKeyStore.DeviceBinding paBinding = authSession.isLoggedIn()
                ? new PaDeviceKeyStore(activity).getBinding(authSession.getCurrentAppUserId())
                : null;
        String desktopPaLabel = paBinding != null
                ? "已配对 · " + (paBinding.label.isEmpty() ? "本机设备" : paBinding.label)
                : "未配对（可切至「我的 PA」绑定）";

        addConnectivityRow(
                root,
                palette,
                "内置巡礼 PA 通道",
                appChannelOn ? "已联通" : "已暂停",
                appChannelOn
        );
        addConnectivityRow(
                root,
                palette,
                "对话推理引擎",
                engineLabel,
                true
        );
        addConnectivityRow(
                root,
                palette,
                "本机 PA 桌面端",
                desktopPaLabel,
                paBinding != null
        );

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(activity, 16);
        actions.setLayoutParams(alp);

        MaterialButton btnRecheck = new MaterialButton(activity);
        btnRecheck.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        btnRecheck.setText("重新检测");
        btnRecheck.setAllCaps(false);
        btnRecheck.setCornerRadius(dp(activity, 14));
        btnRecheck.setBackgroundTintList(ColorStateList.valueOf(palette.primaryButtonBg));
        btnRecheck.setTextColor(palette.primaryButtonFg);
        btnRecheck.setOnClickListener(v -> {
            dialog.dismiss();
            callbacks.onRecheckLiveAppChannel();
        });
        actions.addView(btnRecheck);

        MaterialButton btnSettings = new MaterialButton(activity);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.setMarginStart(dp(activity, 10));
        btnSettings.setLayoutParams(slp);
        btnSettings.setText("助手设置");
        btnSettings.setAllCaps(false);
        btnSettings.setCornerRadius(dp(activity, 14));
        btnSettings.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btnSettings.setTextColor(palette.primary);
        btnSettings.setOnClickListener(v -> {
            dialog.dismiss();
            activity.startActivity(new Intent(activity, AgentSettingsActivity.class));
        });
        actions.addView(btnSettings);
        root.addView(actions);

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private void addConnectivityRow(
            @NonNull LinearLayout container,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label,
            @NonNull String status,
            boolean active
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(activity, 12);
        row.setLayoutParams(rlp);
        row.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(activity, 14));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(dp(activity, 1), palette.stroke);
        row.setBackground(bg);

        TextView tvDot = new TextView(activity);
        tvDot.setText(active ? "●" : "○");
        tvDot.setTextSize(12f);
        tvDot.setTextColor(active ? Color.parseColor("#10B981") : palette.textSecondary);
        row.addView(tvDot);

        TextView tvLabel = new TextView(activity);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        llp.setMarginStart(dp(activity, 8));
        tvLabel.setLayoutParams(llp);
        tvLabel.setText(label);
        tvLabel.setTextSize(13.5f);
        tvLabel.setTypeface(null, Typeface.BOLD);
        tvLabel.setTextColor(palette.textPrimary);
        row.addView(tvLabel);

        TextView tvStatus = new TextView(activity);
        tvStatus.setText(status);
        tvStatus.setTextSize(12f);
        tvStatus.setTextColor(active ? successTextColor(palette) : palette.textSecondary);
        row.addView(tvStatus);

        container.addView(row);
    }

    void appendCompactionSummaryCard(
            @NonNull LinearLayout layoutFeed,
            @NonNull AgentContextCompactor.CompactionOutcome outcome,
            boolean manualTrigger
    ) {
        String label = "✦ 已折叠 " + outcome.foldedTurnCount + " 轮 · 省 "
                + AgentContextCompactor.formatTokenCount(outcome.savedTokens());
        String meta = "已" + (manualTrigger ? "手动" : "自动") + "折叠 " + outcome.foldedTurnCount + " 轮较早对话 · 保留最近 "
                + outcome.keptTurns.size() + " 轮 · "
                + AgentContextCompactor.formatTokenCount(outcome.tokensBefore) + " → "
                + AgentContextCompactor.formatTokenCount(outcome.tokensAfter)
                + (outcome.usedLlm ? "（智能提炼）" : "（本地提炼）");
        String detail = outcome.newSummary.trim().isEmpty() ? meta : (meta + "\n\n" + outcome.newSummary.trim());
        appendMarkerDivider(layoutFeed, label, detail, true);
    }

    void appendMarkerDivider(
            @NonNull LinearLayout layoutFeed,
            @NonNull String centerLabel,
            @Nullable String expandableDetail,
            boolean accentStyle
    ) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        LinearLayout wrapper = new LinearLayout(activity);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wLp.topMargin = dp(activity, 8);
        wLp.bottomMargin = dp(activity, 8);
        wrapper.setLayoutParams(wLp);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        int hairlineColor = Color.argb(
                palette.isDark ? 160 : 190,
                Color.red(palette.stroke),
                Color.green(palette.stroke),
                Color.blue(palette.stroke)
        );
        View leftLine = new View(activity);
        leftLine.setLayoutParams(new LinearLayout.LayoutParams(0, Math.max(1, dp(activity, 1)), 1f));
        leftLine.setBackgroundColor(hairlineColor);
        row.addView(leftLine);

        boolean hasDetail = expandableDetail != null && !expandableDetail.trim().isEmpty();
        final String baseLabel = centerLabel.trim();

        TextView pill = new TextView(activity);
        pill.setText(hasDetail ? (baseLabel + " ▾") : baseLabel);
        pill.setTextSize(11.5f);
        pill.setTypeface(null, accentStyle ? Typeface.BOLD : Typeface.NORMAL);
        pill.setTextColor(accentStyle ? palette.primary : palette.textSecondary);
        pill.setPadding(dp(activity, 11), dp(activity, 4), dp(activity, 11), dp(activity, 4));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(dp(activity, 99));
        pillBg.setColor(accentStyle ? palette.softPrimaryBg : palette.surfaceElevated);
        pillBg.setStroke(Math.max(1, dp(activity, 1)), palette.stroke);
        pill.setBackground(pillBg);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.leftMargin = dp(activity, 10);
        pLp.rightMargin = dp(activity, 10);
        pill.setLayoutParams(pLp);
        row.addView(pill);

        View rightLine = new View(activity);
        rightLine.setLayoutParams(new LinearLayout.LayoutParams(0, Math.max(1, dp(activity, 1)), 1f));
        rightLine.setBackgroundColor(hairlineColor);
        row.addView(rightLine);

        wrapper.addView(row);

        if (hasDetail) {
            TextView tvDetail = new TextView(activity);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.topMargin = dp(activity, 6);
            tvDetail.setLayoutParams(dLp);
            tvDetail.setText(expandableDetail.trim());
            tvDetail.setTextColor(palette.textBody);
            tvDetail.setTextSize(12f);
            tvDetail.setLineSpacing(dp(activity, 3), 1f);
            tvDetail.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
            GradientDrawable detailBg = new GradientDrawable();
            detailBg.setCornerRadius(dp(activity, 16));
            detailBg.setColor(palette.surfaceElevated);
            detailBg.setStroke(dp(activity, 1), palette.stroke);
            tvDetail.setBackground(detailBg);
            tvDetail.setVisibility(View.GONE);
            wrapper.addView(tvDetail);

            pill.setClickable(true);
            pill.setFocusable(true);
            UiMotionHelper.attachSpringPress(pill);
            pill.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                beginSmoothHeightTransition(wrapper);
                boolean expand = tvDetail.getVisibility() != View.VISIBLE;
                tvDetail.setVisibility(expand ? View.VISIBLE : View.GONE);
                pill.setText(baseLabel + (expand ? " ▴" : " ▾"));
            });
        }

        layoutFeed.addView(wrapper);
        UiMotionHelper.springPopIn(wrapper, 0L);
    }

    void destroy() {
        stopThinkingIndicator();
        if (ivContextThumb != null && !activity.isDestroyed()) {
            try {
                Glide.with(activity).clear(ivContextThumb);
            } catch (Exception ignored) {
            }
        }
    }

    @NonNull
    static String readCarriedPhotoUriFromIntent(@Nullable Intent intent) {
        if (intent == null) {
            return "";
        }
        String[] extraKeys = {
                "extra_agent_context_photo_uri",
                "extra_photo_uri",
                "photo_uri"
        };
        for (String key : extraKeys) {
            String candidate = AgentTraceSummaryHelper.normalizeThumbnailUri(intent.getStringExtra(key));
            if (!candidate.isEmpty()) {
                return candidate;
            }
        }
        String rawCtxJson = intent.getStringExtra(AgentAssistantActivity.EXTRA_CONTEXT_JSON);
        return AgentTraceSummaryHelper.extractThumbnailUriFromContextJson(rawCtxJson);
    }

    static int successTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F7B58");
    }

    static int successStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? Color.parseColor("#245B49") : Color.parseColor("#18B797");
    }

    static void styleSuccessBadgePill(
            @NonNull Context context,
            @NonNull TextView view,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 99));
        bg.setColor(palette.isDark ? Color.parseColor("#132B24") : Color.parseColor("#E3F9F3"));
        bg.setStroke(Math.max(1, dp(context, 1)), palette.isDark ? Color.parseColor("#245B49") : Color.parseColor("#9BE5D4"));
        view.setBackground(bg);
        view.setTextColor(successTextColor(palette));
    }

    static void styleDraftBadgePill(
            @NonNull Context context,
            @NonNull TextView view,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 99));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        view.setBackground(bg);
        view.setTextColor(palette.textSecondary);
    }

    static void styleStripChipAmber(
            @NonNull Context context,
            @NonNull TextView chip,
            @NonNull AppThemeStyler.Palette palette
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(context, 999));
        bg.setColor(palette.isDark ? Color.parseColor("#3D2D14") : Color.parseColor("#FFF7E6"));
        bg.setStroke(Math.max(1, dp(context, 1)), palette.isDark ? Color.parseColor("#92400E") : Color.parseColor("#F4C97A"));
        chip.setBackground(bg);
        chip.setTextColor(palette.isDark ? Color.parseColor("#FCD34D") : Color.parseColor("#9A5400"));
    }

    static void beginSmoothHeightTransition(@NonNull ViewGroup container) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O
                && !ValueAnimator.areAnimatorsEnabled()) {
            return;
        }
        AutoTransition transition = new AutoTransition();
        transition.setDuration(220L);
        transition.setInterpolator(new DecelerateInterpolator());
        TransitionManager.beginDelayedTransition(container, transition);
    }

    static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
