package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.CompoundButtonCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Theme-aware Material 3 BottomSheetDialog flows for Pilgrimage Assistant v0.1 & Sites integration:
 * 1. Work candidate selection & manual correction (已核实取景来源 vs 待核实线索, source links, fingerprint-gated remember)
 * 2. Layered guide sheet (spoiler-free brief, opt-in 查看详细解读 -> intent:"explain_detail" + SceneEvidence)
 * 3. Cloud-synced route drafts (/drafts, 409 conflict compare dialog, /drafts/merge) & /routes/preview (5 statuses)
 * 4. Formal travel plan prepare & confirm (/actions/prepare + /actions/{id}/confirm + reorder diff)
 * 5. Opt-in "行程中" active risk alerts with explicit user confirmation before replanning
 */
public final class PilgrimV01Sheets {

    public static final String TAG_CANDIDATE_VERIFIED_SECTION = "pilgrim_verified_candidates_section";
    public static final String TAG_CANDIDATE_UNVERIFIED_TOGGLE = "pilgrim_unverified_candidates_toggle";
    public static final String TAG_CANDIDATE_REMEMBER_CHECKBOX = "pilgrim_remember_correction_checkbox";
    public static final String TAG_GUIDE_EXPLAIN_DETAIL_BUTTON = "pilgrim_explain_detail_button";
    public static final String TAG_GUIDE_SCENE_EVIDENCE_CARD = "pilgrim_scene_evidence_card";
    public static final String TAG_DRAFT_SYNC_CLOUD_BUTTON = "pilgrim_draft_sync_cloud_button";
    public static final String TAG_DRAFT_CONFLICT_USE_CLOUD = "pilgrim_draft_conflict_use_cloud";
    public static final String TAG_DRAFT_CONFLICT_OVERWRITE = "pilgrim_draft_conflict_overwrite";
    public static final String TAG_PREVIEW_CURRENT_LOCATION_OPT_IN = "pilgrim_preview_current_location_checkbox";
    public static final String TAG_PREVIEW_RUN_BUTTON = "pilgrim_preview_run_button";
    public static final String TAG_PREVIEW_RESULT_CONTAINER = "pilgrim_preview_result_container";
    public static final String TAG_PREVIEW_DROP_ACCEPT_BUTTON = "pilgrim_preview_drop_accept_button";
    public static final String TAG_PREVIEW_DROP_KEEP_BUTTON = "pilgrim_preview_drop_keep_button";
    public static final String TAG_PREPARE_SWITCH_PLAN_BUTTON = "pilgrim_prepare_switch_plan_button";
    public static final String TAG_PREPARE_CONFIRM_BUTTON = "pilgrim_prepare_confirm_button";
    public static final String TAG_PREPARE_REORDER_DIFF_CARD = "pilgrim_prepare_reorder_diff_card";

    private static final int[] QUICK_REMAINING_MINUTES = {90, 120, 180, 240};
    private static final int[] QUICK_DEPART_OFFSET_MINUTES = {0, 30, 60};
    private static final String[] QUICK_DEPART_OFFSET_LABELS = {"现在", "30分后", "1小时后"};

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private PilgrimV01Sheets() {
    }

    public interface WorkSelectionCallback {
        void onSelectionApplied(
                @NonNull String workName,
                int subjectId,
                @NonNull String spotName,
                boolean spotConfirmed,
                boolean saveLongTermMemory
        );

        default void onSelectionApplied(
                @NonNull String workName,
                int subjectId,
                @NonNull String spotName,
                @NonNull String pointId,
                boolean spotConfirmed,
                boolean saveLongTermMemory
        ) {
            onSelectionApplied(workName, subjectId, spotName, spotConfirmed, saveLongTermMemory);
        }
    }

    public interface GuideActionCallback {
        void onConfirmSpotRequested();

        void onNavigateSpotRequested();

        void onAskDetailedInChat(@NonNull String prompt);

        default void onDetailedAnalysisLoaded(@NonNull TourAgentModels.AgentTurnResult turnResult) {
        }
    }

    public interface RouteDraftCallback {
        void onDraftUpdated(@NonNull PilgrimAssistantStore.WorkRouteDraft updated);

        void onRequestConfirmSaveToPlan(@NonNull PilgrimAssistantStore.WorkRouteDraft draft);

        default void onRequestReorderExistingPlan(int planId, @NonNull String planTitle) {
        }
    }

    public interface InTripCallback {
        void onInTripToggled(boolean enabled);

        void onApplySkipStopAndReplan(@NonNull PilgrimAssistantStore.WorkRouteDraft updatedDraft);
    }

    public interface ActionConfirmedCallback {
        void onConfirmed(@NonNull TourAgentModels.AgentActionConfirmResult confirmResult);
    }

    private interface DraftConsumer {
        void accept(@NonNull PilgrimAssistantStore.WorkRouteDraft draft);
    }

    // =========================================================================
    // 1. Work Candidate Selection & Manual Correction Sheet
    // =========================================================================

    public static void showWorkCandidateAndCorrectionSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            @Nullable List<PilgrimAssistantStore.WorkCandidate> candidates,
            @Nullable PilgrimAssistantStore.CorrectionMemory existingMemory,
            @NonNull WorkSelectionCallback callback
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final TourAgentModels.AgentContextSnapshot ctx = contextSnapshot == null
                ? TourAgentModels.AgentContextSnapshot.empty()
                : contextSnapshot;
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final PilgrimAssistantStore.VisionCandidatePartition partition =
                PilgrimAssistantStore.partitionVisionCandidates(ctx.verifiedWorkCandidates, candidates);

        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final String subtitle = ctx.locationName.isEmpty()
                ? "点选候选作品，或手动填写正确的作品与机位名称"
                : "当前地点：" + ctx.locationName + " · 点选候选作品或手动纠正";
        final LinearLayout root = createStyledSheetRoot(activity, palette, "核对作品与取景机位", subtitle);
        final LinearLayout content = AppThemeStyler.createSheetScrollContainer(activity, root);

        final int[] pickedSubjectId = {ctx.subjectId};
        final String[] pickedWorkName = {ctx.animeName};
        final String[] pickedPointId = {ctx.pointId};

        final EditText etWorkName = createStyledInput(
                activity,
                palette,
                "输入作品名称，例如：孤独摇滚、你的名字",
                ctx.animeName
        );
        final EditText etSpotName = createStyledInput(
                activity,
                palette,
                "输入具体取景机位（选填，留空时先仅确认作品）",
                ctx.locationName
        );

        final boolean hasFingerprint = !ctx.imageFingerprint.trim().isEmpty();
        final CheckBox cbRemember = new CheckBox(activity);
        cbRemember.setTag(TAG_CANDIDATE_REMEMBER_CHECKBOX);
        cbRemember.setContentDescription(TAG_CANDIDATE_REMEMBER_CHECKBOX);
        cbRemember.setText("长期记住此次同图纠正（仅本人账号生效）");
        cbRemember.setTextColor(hasFingerprint ? palette.textPrimary : palette.textSecondary);
        cbRemember.setTextSize(13.5f);
        cbRemember.setChecked(false);
        cbRemember.setEnabled(hasFingerprint);
        styleCheckBox(cbRemember, palette);

        // Existing correction memory pill (tap to apply immediately)
        if (existingMemory != null && !existingMemory.correctedWork.isEmpty()) {
            MaterialCardView memoryCard = createTintedCard(
                    activity,
                    palette.softPrimaryBg,
                    withAlpha(palette.primary, palette.isDark ? 140 : 95),
                    14
            );
            LinearLayout.LayoutParams memLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            memLp.bottomMargin = dp(activity, 12);
            memoryCard.setLayoutParams(memLp);

            LinearLayout memRow = new LinearLayout(activity);
            memRow.setOrientation(LinearLayout.HORIZONTAL);
            memRow.setGravity(Gravity.CENTER_VERTICAL);
            memRow.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

            TextView tvMem = new TextView(activity);
            String spotPart = existingMemory.correctedSpot.isEmpty()
                    ? ""
                    : " · " + existingMemory.correctedSpot;
            tvMem.setText("已记住你上次的纠正：《" + existingMemory.correctedWork + "》" + spotPart);
            tvMem.setTextColor(palette.primary);
            tvMem.setTextSize(12.5f);
            tvMem.setTypeface(null, Typeface.BOLD);
            memRow.addView(tvMem, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvTap = createPillBadge(activity, "一键应用", palette.primaryButtonFg, palette.primaryButtonBg);
            LinearLayout.LayoutParams tapLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tapLp.setMarginStart(dp(activity, 8));
            memRow.addView(tvTap, tapLp);

            memoryCard.addView(memRow);
            UiMotionHelper.attachSpringPress(memoryCard);
            memoryCard.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                String memSpot = existingMemory.correctedSpot.isEmpty()
                        ? ctx.locationName
                        : existingMemory.correctedSpot;
                boolean confirmed = !existingMemory.correctedSpot.isEmpty();
                dialog.dismiss();
                callback.onSelectionApplied(
                        existingMemory.correctedWork,
                        0,
                        memSpot,
                        "",
                        confirmed,
                        false
                );
            });
            content.addView(memoryCard);
        }

        // Primary section: 已核实取景来源 (verifiedSpotEvidence == true)
        LinearLayout verifiedHeader = createSectionHeader(
                activity,
                palette,
                "已核实取景来源",
                partition.verifiedSources.isEmpty()
                        ? "暂无"
                        : partition.verifiedSources.size() + " 项 · 点击即选"
        );
        verifiedHeader.setTag(TAG_CANDIDATE_VERIFIED_SECTION);
        content.addView(verifiedHeader);

        if (partition.verifiedSources.isEmpty()) {
            content.addView(createInfoBanner(
                    activity,
                    palette,
                    "当前点位暂未匹配到已核实取景来源，可展开下方待核实线索或直接手动填写。"
            ));
        } else {
            LinearLayout gridContainer = new LinearLayout(activity);
            gridContainer.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gridLp.bottomMargin = dp(activity, 10);
            gridContainer.setLayoutParams(gridLp);

            List<TourAgentModels.VisionWorkCandidate> verified = partition.verifiedSources;
            for (int i = 0; i < verified.size(); i += 2) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setBaselineAligned(false);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.bottomMargin = dp(activity, 8);
                row.setLayoutParams(rowLp);

                TourAgentModels.VisionWorkCandidate left = verified.get(i);
                View leftCard = createVerifiedVisionCandidateCard(
                        activity,
                        palette,
                        left,
                        left.workName.equalsIgnoreCase(ctx.animeName),
                        v -> {
                            UiMotionHelper.confirm(v);
                            String resolvedSpot = left.spotName.isEmpty() ? ctx.locationName : left.spotName;
                            boolean confirmed = !left.spotName.isEmpty();
                            boolean remember = PilgrimAssistantStore.canRememberCorrection(
                                    cbRemember.isChecked(), ctx.imageFingerprint);
                            dialog.dismiss();
                            callback.onSelectionApplied(
                                    left.workName,
                                    left.subjectId,
                                    resolvedSpot,
                                    "",
                                    confirmed,
                                    remember
                            );
                        }
                );
                LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i + 1 < verified.size()) {
                    leftLp.setMarginEnd(dp(activity, 8));
                }
                row.addView(leftCard, leftLp);

                if (i + 1 < verified.size()) {
                    TourAgentModels.VisionWorkCandidate right = verified.get(i + 1);
                    View rightCard = createVerifiedVisionCandidateCard(
                            activity,
                            palette,
                            right,
                            right.workName.equalsIgnoreCase(ctx.animeName),
                            v -> {
                                UiMotionHelper.confirm(v);
                                String resolvedSpot = right.spotName.isEmpty() ? ctx.locationName : right.spotName;
                                boolean confirmed = !right.spotName.isEmpty();
                                boolean remember = PilgrimAssistantStore.canRememberCorrection(
                                        cbRemember.isChecked(), ctx.imageFingerprint);
                                dialog.dismiss();
                                callback.onSelectionApplied(
                                        right.workName,
                                        right.subjectId,
                                        resolvedSpot,
                                        "",
                                        confirmed,
                                        remember
                                );
                            }
                    );
                    row.addView(rightCard, new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                gridContainer.addView(row);
            }
            content.addView(gridContainer);
        }

        // Collapsible section: 待核实线索 · 更多候选 (verifiedSpotEvidence == false)
        if (!partition.unverifiedClues.isEmpty()) {
            MaterialCardView moreToggleCard = createTintedCard(
                    activity,
                    palette.surfaceElevated,
                    palette.stroke,
                    14
            );
            moreToggleCard.setTag(TAG_CANDIDATE_UNVERIFIED_TOGGLE);
            LinearLayout.LayoutParams mtLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mtLp.bottomMargin = dp(activity, 8);
            moreToggleCard.setLayoutParams(mtLp);

            LinearLayout toggleRow = new LinearLayout(activity);
            toggleRow.setOrientation(LinearLayout.HORIZONTAL);
            toggleRow.setGravity(Gravity.CENTER_VERTICAL);
            toggleRow.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 11));

            TextView tvMoreTitle = new TextView(activity);
            tvMoreTitle.setText("待核实线索 · 更多候选（" + partition.unverifiedClues.size() + "）");
            tvMoreTitle.setTextColor(palette.textPrimary);
            tvMoreTitle.setTextSize(13.5f);
            tvMoreTitle.setTypeface(null, Typeface.BOLD);
            toggleRow.addView(tvMoreTitle, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvToggleIndicator = new TextView(activity);
            tvToggleIndicator.setText("展开 ▾");
            tvToggleIndicator.setTextColor(palette.primary);
            tvToggleIndicator.setTextSize(12.5f);
            tvToggleIndicator.setTypeface(null, Typeface.BOLD);
            toggleRow.addView(tvToggleIndicator);
            moreToggleCard.addView(toggleRow);

            LinearLayout moreListContainer = new LinearLayout(activity);
            moreListContainer.setOrientation(LinearLayout.VERTICAL);
            moreListContainer.setVisibility(View.GONE);
            LinearLayout.LayoutParams mlLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlLp.bottomMargin = dp(activity, 10);
            moreListContainer.setLayoutParams(mlLp);

            final List<MaterialCardView> unverifiedCards = new ArrayList<>();
            for (TourAgentModels.VisionWorkCandidate cand : partition.unverifiedClues) {
                MaterialCardView card = createTintedCard(
                        activity,
                        palette.surfaceElevated,
                        palette.stroke,
                        14
                );
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cLp.bottomMargin = dp(activity, 8);
                card.setLayoutParams(cLp);

                LinearLayout inner = new LinearLayout(activity);
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(dp(activity, 13), dp(activity, 11), dp(activity, 13), dp(activity, 11));

                LinearLayout topRow = new LinearLayout(activity);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);

                TextView tvName = new TextView(activity);
                tvName.setText(cand.workName);
                tvName.setTextColor(palette.textPrimary);
                tvName.setTextSize(14f);
                tvName.setTypeface(null, Typeface.BOLD);
                topRow.addView(tvName, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                boolean isOfficial = PilgrimAssistantStore.isOfficialAssociationCandidate(cand);
                TextView tvPending = createPillBadge(
                        activity,
                        PilgrimAssistantStore.candidateRelationBadgeLabel(cand),
                        isOfficial ? palette.primary : amberTextColor(palette),
                        isOfficial ? palette.softPrimaryBg : amberBgColor(palette)
                );
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pLp.setMarginStart(dp(activity, 8));
                topRow.addView(tvPending, pLp);
                inner.addView(topRow);

                String cleanEvidence = PilgrimAssistantStore.scrubTechnicalJargon(cand.evidenceNote);
                if (!cand.spotName.isEmpty() || !cleanEvidence.isEmpty()) {
                    TextView tvNote = new TextView(activity);
                    StringBuilder sb = new StringBuilder();
                    if (!cand.spotName.isEmpty()) {
                        sb.append("候选机位：").append(cand.spotName);
                    }
                    if (!cleanEvidence.isEmpty()) {
                        if (sb.length() > 0) sb.append(" · ");
                        sb.append(cleanEvidence);
                    }
                    tvNote.setText(sb.toString());
                    tvNote.setTextColor(palette.textSecondary);
                    tvNote.setTextSize(12f);
                    LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    nLp.topMargin = dp(activity, 4);
                    inner.addView(tvNote, nLp);
                }

                if (!cand.sourceUrl.isEmpty()) {
                    MaterialButton btnSrc = createCompactActionButton(
                            activity, "查看来源 ↗", palette.primary, palette.softPrimaryBg);
                    LinearLayout.LayoutParams srcLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    srcLp.topMargin = dp(activity, 6);
                    btnSrc.setLayoutParams(srcLp);
                    btnSrc.setOnClickListener(v -> {
                        UiMotionHelper.tick(v);
                        openExternalUrl(activity, cand.sourceUrl);
                    });
                    inner.addView(btnSrc);
                }

                card.addView(inner);
                UiMotionHelper.attachSpringPress(card);
                unverifiedCards.add(card);
                card.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    pickedWorkName[0] = cand.workName;
                    pickedSubjectId[0] = cand.subjectId;
                    pickedPointId[0] = "";
                    etWorkName.setText(cand.workName);
                    etWorkName.setSelection(cand.workName.length());
                    if (!cand.spotName.isEmpty()) {
                        etSpotName.setText(cand.spotName);
                        etSpotName.setSelection(cand.spotName.length());
                    }
                    for (MaterialCardView other : unverifiedCards) {
                        other.setStrokeColor(other == card ? palette.primary : palette.stroke);
                        other.setStrokeWidth(dp(activity, other == card ? 2 : 1));
                    }
                    Toast.makeText(activity, "已填入「" + cand.workName + "」，核对后点击下方按钮应用", Toast.LENGTH_SHORT).show();
                });
                moreListContainer.addView(card);
            }

            UiMotionHelper.attachSpringPress(moreToggleCard);
            moreToggleCard.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                boolean expand = moreListContainer.getVisibility() != View.VISIBLE;
                moreListContainer.setVisibility(expand ? View.VISIBLE : View.GONE);
                tvToggleIndicator.setText(expand ? "收起 ▴" : "展开 ▾");
                if (expand) {
                    UiMotionHelper.softFadeSlideIn(moreListContainer, dp(activity, 8));
                }
            });

            content.addView(moreToggleCard);
            content.addView(moreListContainer);
        }

        // Manual search / correction inputs
        content.addView(createSectionHeader(activity, palette, "手动搜索或纠正", "可直接修改作品与机位"));

        MaterialCardView manualCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 16);
        LinearLayout.LayoutParams mcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mcLp.bottomMargin = dp(activity, 12);
        manualCard.setLayoutParams(mcLp);

        LinearLayout manualInner = new LinearLayout(activity);
        manualInner.setOrientation(LinearLayout.VERTICAL);
        manualInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));

        manualInner.addView(createFieldLabel(activity, palette, "作品名称"));
        LinearLayout.LayoutParams workLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        workLp.topMargin = dp(activity, 4);
        workLp.bottomMargin = dp(activity, 4);
        manualInner.addView(etWorkName, workLp);

        final TextView tvWorkError = new TextView(activity);
        tvWorkError.setTextColor(dangerTextColor(palette));
        tvWorkError.setTextSize(12f);
        tvWorkError.setVisibility(View.GONE);
        LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        errLp.bottomMargin = dp(activity, 8);
        manualInner.addView(tvWorkError, errLp);
        etWorkName.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (tvWorkError.getVisibility() == View.VISIBLE) {
                    tvWorkError.setVisibility(View.GONE);
                }
            }
        });

        manualInner.addView(createFieldLabel(activity, palette, "机位名称"));
        LinearLayout.LayoutParams spotLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spotLp.topMargin = dp(activity, 4);
        spotLp.bottomMargin = dp(activity, 8);
        manualInner.addView(etSpotName, spotLp);

        manualInner.addView(cbRemember);

        TextView tvMemHint = new TextView(activity);
        tvMemHint.setText(hasFingerprint
                ? "默认仅本次生效；勾选后遇到同一画面会自动应用你的纠正记录（仅本人账号可见）。"
                : "当前未携带画面特征记录，本次纠正仅在当前会话生效；从识图页进入后可勾选同图长期记忆。");
        tvMemHint.setTextColor(palette.textSecondary);
        tvMemHint.setTextSize(11.5f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = dp(activity, 2);
        manualInner.addView(tvMemHint, hintLp);

        manualCard.addView(manualInner);
        content.addView(manualCard);

        // Pinned Primary CTA
        MaterialButton btnApply = createPrimaryButton(activity, palette, "应用并刷新解说与机位");
        LinearLayout.LayoutParams ctaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctaLp.topMargin = dp(activity, 8);
        btnApply.setLayoutParams(ctaLp);
        btnApply.setOnClickListener(v -> {
            String enteredWork = readTrimmed(etWorkName);
            String enteredSpot = readTrimmed(etSpotName);
            if (enteredWork.isEmpty()) {
                tvWorkError.setText("请先选择或输入作品名称");
                tvWorkError.setVisibility(View.VISIBLE);
                UiMotionHelper.shakeError(etWorkName);
                return;
            }
            int finalSubjectId = 0;
            String finalPointId = "";
            if (enteredWork.equalsIgnoreCase(pickedWorkName[0])) {
                finalSubjectId = pickedSubjectId[0];
                if (enteredSpot.equalsIgnoreCase(ctx.locationName)) {
                    finalPointId = pickedPointId[0];
                }
            } else if (enteredWork.equalsIgnoreCase(ctx.animeName)) {
                finalSubjectId = ctx.subjectId;
                if (enteredSpot.equalsIgnoreCase(ctx.locationName)) {
                    finalPointId = ctx.pointId;
                }
            }
            boolean confirmed = !enteredSpot.isEmpty();
            boolean remember = PilgrimAssistantStore.canRememberCorrection(
                    cbRemember.isChecked(), ctx.imageFingerprint);
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            callback.onSelectionApplied(
                    enteredWork,
                    finalSubjectId,
                    enteredSpot,
                    finalPointId,
                    confirmed,
                    remember
            );
        });
        root.addView(btnApply);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static View createVerifiedVisionCandidateCard(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull TourAgentModels.VisionWorkCandidate cand,
            boolean isCurrent,
            @NonNull View.OnClickListener onClick
    ) {
        MaterialCardView card = createTintedCard(
                activity,
                isCurrent ? palette.softPrimaryBg : palette.surfaceElevated,
                isCurrent ? palette.primary : palette.stroke,
                16
        );
        card.setStrokeWidth(dp(activity, isCurrent ? 2 : 1));

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setMinimumHeight(dp(activity, 92));
        inner.setPadding(dp(activity, 12), dp(activity, 11), dp(activity, 12), dp(activity, 11));

        LinearLayout badgeRow = new LinearLayout(activity);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvBadge = createPillBadge(
                activity,
                isCurrent ? "✦ 当前作品" : PilgrimAssistantStore.candidateRelationBadgeLabel(cand),
                isCurrent ? Color.WHITE : emeraldTextColor(palette),
                isCurrent ? palette.primary : emeraldBgColor(palette)
        );
        badgeRow.addView(tvBadge);
        inner.addView(badgeRow);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(cand.workName);
        tvTitle.setTextColor(isCurrent ? palette.primary : palette.textPrimary);
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setMaxLines(2);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(activity, 6);
        inner.addView(tvTitle, tLp);

        if (!cand.spotName.isEmpty()) {
            TextView tvSpot = new TextView(activity);
            tvSpot.setText("机位：" + cand.spotName);
            tvSpot.setTextColor(palette.textBody);
            tvSpot.setTextSize(12f);
            tvSpot.setMaxLines(2);
            tvSpot.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(activity, 3);
            inner.addView(tvSpot, sLp);
        }

        String cleanEvidence = PilgrimAssistantStore.scrubTechnicalJargon(cand.evidenceNote);
        if (!cleanEvidence.isEmpty()) {
            TextView tvEvidence = new TextView(activity);
            tvEvidence.setText(cleanEvidence);
            tvEvidence.setTextColor(palette.textSecondary);
            tvEvidence.setTextSize(11.5f);
            tvEvidence.setMaxLines(2);
            tvEvidence.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            eLp.topMargin = dp(activity, 3);
            inner.addView(tvEvidence, eLp);
        }

        if (!cand.sourceUrl.isEmpty()) {
            MaterialButton btnSource = createCompactActionButton(
                    activity, "查看来源 ↗", palette.primary, palette.softPrimaryBg);
            LinearLayout.LayoutParams srcLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            srcLp.topMargin = dp(activity, 6);
            btnSource.setLayoutParams(srcLp);
            btnSource.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                openExternalUrl(activity, cand.sourceUrl);
            });
            inner.addView(btnSource);
        }

        card.addView(inner);
        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(onClick);
        return card;
    }

    // =========================================================================
    // 2. Layered Guide Sheet + Opt-In Detailed Analysis ("explain_detail" + SceneEvidence)
    // =========================================================================

    public static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
            @NonNull GuideActionCallback callback
    ) {
        TourAuthSession authSession = new TourAuthSession(activity);
        String authCred = authSession.isLoggedIn() ? authSession.getToken() : null;
        showLayeredGuideSheet(
                activity,
                contextSnapshot,
                spotConfirmed,
                verifiedEpisodeCitation,
                new TourAgentApiClient(activity),
                authCred,
                authSession.getCurrentAppUserId(),
                null,
                Collections.emptyList(),
                callback
        );
    }

    public static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @Nullable String appUserId,
            @Nullable String sessionId,
            @Nullable List<TourAgentModels.AgentChatMessage> history,
            @NonNull GuideActionCallback callback
    ) {
        AgentModelSettings settings = new AgentModelSettings(activity);
        AgentModelSettings.ResolvedEndpoint fallbackDirect = settings.resolveEffectiveDirectEndpoint();
        if (fallbackDirect == null) {
            fallbackDirect = settings.resolveFallbackDirectEndpoint();
        }
        showLayeredGuideSheet(
                activity,
                contextSnapshot,
                spotConfirmed,
                verifiedEpisodeCitation,
                apiClient,
                authCred,
                appUserId,
                sessionId,
                history,
                fallbackDirect,
                callback
        );
    }

    public static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @Nullable String appUserId,
            @Nullable String sessionId,
            @Nullable List<TourAgentModels.AgentChatMessage> history,
            @Nullable AgentModelSettings.ResolvedEndpoint fallbackDirectEndpoint,
            @NonNull GuideActionCallback callback
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final TourAgentModels.AgentContextSnapshot ctx = contextSnapshot == null
                ? TourAgentModels.AgentContextSnapshot.empty()
                : contextSnapshot;
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final PilgrimAssistantStore.GuidePresentation guide =
                PilgrimAssistantStore.buildGuidePresentation(ctx, spotConfirmed, verifiedEpisodeCitation);

        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final String ctxLabel = ctx.buildContextLabel();
        final String subtitle = ctxLabel.isEmpty()
                ? "现场导览讲解，按需展开深度解读"
                : ctxLabel;
        final LinearLayout root = createStyledSheetRoot(activity, palette, "现场导游解说", subtitle);
        final LinearLayout content = AppThemeStyler.createSheetScrollContainer(activity, root);

        // Status badges row (wrapping ChipGroup prevents right-edge clipping)
        ChipGroup statusRow = new ChipGroup(activity);
        statusRow.setSingleLine(false);
        statusRow.setChipSpacingHorizontal(dp(activity, 8));
        statusRow.setChipSpacingVertical(dp(activity, 6));
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.bottomMargin = dp(activity, 12);
        statusRow.setLayoutParams(srLp);

        if (!spotConfirmed && !ctx.animeName.isEmpty()) {
            statusRow.addView(createPillBadge(
                    activity,
                    "作品已确认 · 机位待确认",
                    amberTextColor(palette),
                    amberBgColor(palette)
            ));
        } else if (spotConfirmed && !ctx.animeName.isEmpty()) {
            statusRow.addView(createPillBadge(
                    activity,
                    "作品与机位已确认",
                    emeraldTextColor(palette),
                    emeraldBgColor(palette)
            ));
            TextView beatBadge = createPillBadge(
                    activity,
                    guide.hasVerifiedSceneBeat ? "已核实画面线索" : PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE,
                    guide.hasVerifiedSceneBeat ? palette.primary : amberTextColor(palette),
                    guide.hasVerifiedSceneBeat ? palette.softPrimaryBg : amberBgColor(palette)
            );
            statusRow.addView(beatBadge);
        } else {
            statusRow.addView(createPillBadge(
                    activity,
                    "尚未选定关联作品",
                    palette.textSecondary,
                    palette.surfaceElevated
            ));
        }
        content.addView(statusRow);

        // Spoiler-free brief guide card
        MaterialCardView briefCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 18);
        LinearLayout.LayoutParams bcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bcLp.bottomMargin = dp(activity, 12);
        briefCard.setLayoutParams(bcLp);

        LinearLayout briefInner = new LinearLayout(activity);
        briefInner.setOrientation(LinearLayout.VERTICAL);
        briefInner.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));

        TextView tvBriefTitle = new TextView(activity);
        tvBriefTitle.setText("现场导览要点");
        tvBriefTitle.setTextColor(palette.primary);
        tvBriefTitle.setTextSize(13f);
        tvBriefTitle.setTypeface(null, Typeface.BOLD);
        briefInner.addView(tvBriefTitle);

        TextView tvBriefBody = new TextView(activity);
        tvBriefBody.setText(guide.briefSpoilerFree);
        tvBriefBody.setTextColor(palette.textPrimary);
        tvBriefBody.setTextSize(14.5f);
        tvBriefBody.setLineSpacing(dp(activity, 4), 1f);
        tvBriefBody.setTextIsSelectable(true);
        LinearLayout.LayoutParams bbBodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bbBodyLp.topMargin = dp(activity, 8);
        briefInner.addView(tvBriefBody, bbBodyLp);

        briefCard.addView(briefInner);
        content.addView(briefCard);

        // Primary contextual action (confirm spot OR user-tapped navigation)
        if (!spotConfirmed && !ctx.animeName.isEmpty()) {
            MaterialButton btnConfirmSpot = createPrimaryButton(
                    activity, palette, "确认当前机位，解锁场景解说与导航");
            LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            csLp.bottomMargin = dp(activity, 10);
            btnConfirmSpot.setLayoutParams(csLp);
            btnConfirmSpot.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                dialog.dismiss();
                callback.onConfirmSpotRequested();
            });
            content.addView(btnConfirmSpot);
        } else if (spotConfirmed) {
            MaterialButton btnNavigate = createPrimaryButton(activity, palette, "导航前往此机位");
            LinearLayout.LayoutParams navLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            navLp.bottomMargin = dp(activity, 10);
            btnNavigate.setLayoutParams(navLp);
            btnNavigate.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                dialog.dismiss();
                callback.onNavigateSpotRequested();
            });
            content.addView(btnNavigate);
        }

        // Opt-In Detailed Analysis button ("查看详细解读") -> requests intent:"explain_detail"
        final MaterialButton btnToggleDetail = createSoftButton(
                activity, palette, "查看详细解读");
        btnToggleDetail.setTag(TAG_GUIDE_EXPLAIN_DETAIL_BUTTON);
        btnToggleDetail.setContentDescription(TAG_GUIDE_EXPLAIN_DETAIL_BUTTON);
        LinearLayout.LayoutParams tdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tdLp.bottomMargin = dp(activity, 10);
        btnToggleDetail.setLayoutParams(tdLp);
        content.addView(btnToggleDetail);

        final MaterialCardView detailCard = createTintedCard(
                activity,
                palette.surfaceElevated,
                withAlpha(palette.primary, palette.isDark ? 120 : 80),
                18
        );
        detailCard.setVisibility(View.GONE);
        LinearLayout.LayoutParams dcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dcLp.bottomMargin = dp(activity, 10);
        detailCard.setLayoutParams(dcLp);

        final LinearLayout detailInner = new LinearLayout(activity);
        detailInner.setOrientation(LinearLayout.VERTICAL);
        detailInner.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));

        final LinearLayout evidenceHolder = new LinearLayout(activity);
        evidenceHolder.setOrientation(LinearLayout.VERTICAL);
        evidenceHolder.setTag(TAG_GUIDE_SCENE_EVIDENCE_CARD);
        detailInner.addView(evidenceHolder);

        final TextView tvDetailBody = new TextView(activity);
        tvDetailBody.setTextColor(palette.textBody);
        tvDetailBody.setTextSize(13.8f);
        tvDetailBody.setLineSpacing(dp(activity, 4), 1f);
        tvDetailBody.setTextIsSelectable(true);
        detailInner.addView(tvDetailBody);

        MaterialButton btnAskChat = createOutlinedButton(activity, palette, "在对话中继续追问详情");
        LinearLayout.LayoutParams askLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        askLp.topMargin = dp(activity, 12);
        btnAskChat.setLayoutParams(askLp);
        btnAskChat.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            String prompt = buildExplainDetailPrompt(ctx);
            dialog.dismiss();
            callback.onAskDetailedInChat(prompt);
        });
        detailInner.addView(btnAskChat);

        detailCard.addView(detailInner);
        content.addView(detailCard);

        final boolean[] detailFetchedOnce = {false};
        final boolean[] detailLoading = {false};

        final Runnable renderFallbackDetail = () -> {
            evidenceHolder.removeAllViews();
            evidenceHolder.addView(createSceneEvidenceBlockView(
                    activity, palette, ctx.sceneEvidence, ctx, spotConfirmed));
            String fallbackBody = guide.detailedAnalysis;
            if ((ctx.sceneEvidence == null || !ctx.sceneEvidence.isSceneVerified())
                    && !fallbackBody.contains(PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE)) {
                fallbackBody = fallbackBody + "\n• " + PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE;
            }
            tvDetailBody.setText(fallbackBody);
        };

        renderFallbackDetail.run();

        btnToggleDetail.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            boolean reveal = detailCard.getVisibility() != View.VISIBLE;
            detailCard.setVisibility(reveal ? View.VISIBLE : View.GONE);
            btnToggleDetail.setText(reveal ? "收起详细解读" : "查看详细解读");
            if (!reveal) {
                return;
            }
            UiMotionHelper.softFadeSlideIn(detailCard, dp(activity, 10));
            if (detailFetchedOnce[0] || detailLoading[0] || apiClient == null
                    || (ctx.animeName.isEmpty() && ctx.locationName.isEmpty())) {
                return;
            }
            detailLoading[0] = true;
            tvDetailBody.setText("正在获取作品、机位与分镜核实详情…");
            TourAgentModels.AgentContextSnapshot outboundSnapshot =
                    ctx.withSpotConfirmed(spotConfirmed, spotConfirmed ? ctx.pointId : "");
            List<TourAgentModels.AgentChatMessage> safeHistory =
                    history == null ? Collections.emptyList() : history;
            apiClient.chat(
                    sessionId,
                    buildExplainDetailPrompt(ctx),
                    "explain_detail",
                    safeHistory,
                    outboundSnapshot,
                    authCred,
                    appUserId,
                    fallbackDirectEndpoint,
                    new TourAgentApiClient.ApiCallback<TourAgentModels.AgentTurnResult>() {
                        @Override
                        public void onSuccess(@NonNull TourAgentModels.AgentTurnResult result) {
                            MAIN_HANDLER.post(() -> {
                                detailLoading[0] = false;
                                detailFetchedOnce[0] = true;
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) {
                                    return;
                                }
                                callback.onDetailedAnalysisLoaded(result);
                                TourAgentModels.SceneEvidence ev = result.sceneEvidence != null
                                        ? result.sceneEvidence
                                        : ctx.sceneEvidence;
                                evidenceHolder.removeAllViews();
                                evidenceHolder.addView(createSceneEvidenceBlockView(
                                        activity, palette, ev, ctx, spotConfirmed));
                                String replyText = PilgrimAssistantStore.scrubTechnicalJargon(result.reply);
                                if (replyText.isEmpty()) {
                                    replyText = guide.detailedAnalysis;
                                }
                                if ((ev == null || !ev.isSceneVerified())
                                        && !replyText.contains(PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE)) {
                                    replyText = replyText + "\n• " + PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE;
                                }
                                tvDetailBody.setText(replyText);
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                detailLoading[0] = false;
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) {
                                    return;
                                }
                                renderFallbackDetail.run();
                            });
                        }
                    }
            );
        });

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    @NonNull
    private static String buildExplainDetailPrompt(@NonNull TourAgentModels.AgentContextSnapshot ctx) {
        if (ctx.animeName.isEmpty()) {
            return "请帮我介绍当前地点的巡礼看点、构图角度和周边延伸路线。";
        }
        String placePart = ctx.locationName.isEmpty() ? "" : "在「" + ctx.locationName + "」";
        return "请继续为我详细解读《" + ctx.animeName + "》" + placePart
                + "的角色关系、场景意义与拍摄建议；若具体动画桥段暂无确凿记录，请如实注明待核实。";
    }

    /**
     * Reusable SceneEvidence verification view used both in Layered Guide Sheet and AgentAssistantController chat feed.
     */
    @NonNull
    public static View createSceneEvidenceBlockView(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @Nullable TourAgentModels.SceneEvidence evidence,
            @Nullable TourAgentModels.AgentContextSnapshot ctx,
            boolean spotConfirmed
    ) {
        PilgrimAssistantStore.SceneEvidencePresentation pres =
                PilgrimAssistantStore.presentSceneEvidence(evidence, ctx, spotConfirmed);

        MaterialCardView card = createTintedCard(
                activity,
                palette.surface,
                palette.stroke,
                14
        );
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(activity, 10);
        card.setLayoutParams(cLp);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

        TextView tvHead = new TextView(activity);
        tvHead.setText("取景核实状态");
        tvHead.setTextColor(palette.textSecondary);
        tvHead.setTextSize(11.5f);
        tvHead.setTypeface(null, Typeface.BOLD);
        inner.addView(tvHead);

        // Separate verification status pills for Work / Spot / Shot (wraps cleanly on narrow cards)
        ChipGroup pillRow = new ChipGroup(activity);
        pillRow.setSingleLine(false);
        pillRow.setChipSpacingHorizontal(dp(activity, 6));
        pillRow.setChipSpacingVertical(dp(activity, 6));
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.topMargin = dp(activity, 6);
        pillRow.setLayoutParams(prLp);

        TextView workPill = createPillBadge(
                activity,
                pres.workStatusLabel,
                pres.workVerified ? emeraldTextColor(palette) : amberTextColor(palette),
                pres.workVerified ? emeraldBgColor(palette) : amberBgColor(palette)
        );
        pillRow.addView(workPill);

        TextView spotPill = createPillBadge(
                activity,
                pres.spotStatusLabel,
                pres.spotVerified ? emeraldTextColor(palette) : amberTextColor(palette),
                pres.spotVerified ? emeraldBgColor(palette) : amberBgColor(palette)
        );
        pillRow.addView(spotPill);

        TextView scenePill = createPillBadge(
                activity,
                pres.sceneStatusLabel,
                pres.sceneVerified ? emeraldTextColor(palette) : amberTextColor(palette),
                pres.sceneVerified ? emeraldBgColor(palette) : amberBgColor(palette)
        );
        pillRow.addView(scenePill);
        inner.addView(pillRow);

        if (pres.sceneVerified) {
            StringBuilder beatLine = new StringBuilder("已核实分镜：");
            if (!pres.episodeLabel.isEmpty()) {
                beatLine.append(pres.episodeLabel);
            }
            if (!pres.timestampLabel.isEmpty()) {
                if (!pres.episodeLabel.isEmpty()) beatLine.append(" · ");
                beatLine.append("时码 ").append(pres.timestampLabel);
            }
            if (!pres.noteText.isEmpty()) {
                beatLine.append(" · ").append(pres.noteText);
            }
            TextView tvBeat = new TextView(activity);
            tvBeat.setText(beatLine.toString());
            tvBeat.setTextColor(emeraldTextColor(palette));
            tvBeat.setTextSize(12.5f);
            tvBeat.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.topMargin = dp(activity, 8);
            inner.addView(tvBeat, bLp);

            if (!pres.sourceUrl.isEmpty() || !pres.workUrl.isEmpty()) {
                LinearLayout linkRow = new LinearLayout(activity);
                linkRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams lrLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lrLp.topMargin = dp(activity, 6);
                linkRow.setLayoutParams(lrLp);

                if (!pres.sourceUrl.isEmpty()) {
                    MaterialButton btnSceneSrc = createCompactActionButton(
                            activity, "查看分镜来源 ↗", palette.primary, palette.softPrimaryBg);
                    LinearLayout.LayoutParams s1Lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    s1Lp.setMarginEnd(dp(activity, 8));
                    btnSceneSrc.setLayoutParams(s1Lp);
                    btnSceneSrc.setOnClickListener(v -> {
                        UiMotionHelper.tick(v);
                        openExternalUrl(activity, pres.sourceUrl);
                    });
                    linkRow.addView(btnSceneSrc);
                }
                if (!pres.workUrl.isEmpty()) {
                    MaterialButton btnWorkSrc = createCompactActionButton(
                            activity, "作品资料 ↗", palette.primary, palette.softPrimaryBg);
                    btnWorkSrc.setOnClickListener(v -> {
                        UiMotionHelper.tick(v);
                        openExternalUrl(activity, pres.workUrl);
                    });
                    linkRow.addView(btnWorkSrc);
                }
                inner.addView(linkRow);
            }
        } else {
            TextView tvUnverifiedTag = createPillBadge(
                    activity,
                    PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE,
                    amberTextColor(palette),
                    amberBgColor(palette)
            );
            LinearLayout.LayoutParams uvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            uvLp.topMargin = dp(activity, 8);
            inner.addView(tvUnverifiedTag, uvLp);

            if (!pres.noteText.isEmpty()) {
                TextView tvNote = new TextView(activity);
                tvNote.setText(pres.noteText);
                tvNote.setTextColor(palette.textSecondary);
                tvNote.setTextSize(12f);
                LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                nLp.topMargin = dp(activity, 4);
                inner.addView(tvNote, nLp);
            }
        }

        card.addView(inner);
        return card;
    }

    // =========================================================================
    // 3. Cloud Drafts, 409 Conflict Compare, Cross-Work Merge & Route Preview Sheet
    // =========================================================================

    public static void showRouteDraftAndMergeSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @Nullable List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            @NonNull RouteDraftCallback callback
    ) {
        TourAuthSession authSession = new TourAuthSession(activity);
        String authCred = authSession.isLoggedIn() ? authSession.getToken() : null;
        showRouteDraftAndMergeSheet(
                activity,
                store,
                appUserId,
                currentDraft,
                allDrafts,
                null,
                new TourAgentApiClient(activity),
                authCred,
                callback
        );
    }

    public static void showRouteDraftAndMergeSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @Nullable List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @NonNull RouteDraftCallback callback
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final TourAgentModels.AgentContextSnapshot ctx = contextSnapshot == null
                ? TourAgentModels.AgentContextSnapshot.empty()
                : contextSnapshot;
        final boolean isLoggedIn = authCred != null && !authCred.trim().isEmpty();
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final List<PilgrimAssistantStore.WorkRouteDraft> draftList = new ArrayList<>();
        if (allDrafts != null) {
            for (PilgrimAssistantStore.WorkRouteDraft d : allDrafts) {
                if (d != null) upsertDraft(draftList, d, false);
            }
        } else {
            for (PilgrimAssistantStore.WorkRouteDraft d : store.loadDrafts(appUserId)) {
                if (d != null) upsertDraft(draftList, d, false);
            }
        }
        if (currentDraft != null) {
            upsertDraft(draftList, currentDraft, true);
        }

        final PilgrimAssistantStore.WorkRouteDraft[] activeRef = {
                currentDraft != null ? currentDraft : (draftList.isEmpty() ? null : draftList.get(0))
        };
        final boolean[] mergePickerExpanded = {false};
        final boolean[] optInCurrentLocation = {
                activeRef[0] != null
                        && PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(activeRef[0].departureMode)
        };
        final boolean[] limitReturnDeadline = {true};
        final int[] selectedDepartOffsetIdx = {0};
        final TourAgentModels.RoutePreviewResult[] lastPreviewResult = {null};
        final String[] lastPreviewOfflineNotice = {""};
        final Set<String> checkedUnverifiedNames = new LinkedHashSet<>();

        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createStyledSheetRoot(
                activity,
                palette,
                "巡礼路线草稿",
                "核对站点 → 试排时间轴 → 确认写入正式行程"
        );
        root.setPadding(dp(activity, 20), dp(activity, 10), dp(activity, 20), dp(activity, 16));
        if (root.getChildCount() >= 3) {
            View subView = root.getChildAt(2);
            ViewGroup.LayoutParams rawSubLp = subView.getLayoutParams();
            if (rawSubLp instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) rawSubLp).bottomMargin = dp(activity, 10);
                subView.setLayoutParams(rawSubLp);
            }
        }
        final LinearLayout content = AppThemeStyler.createSheetScrollContainer(activity, root);

        // Sticky Bottom Action Bar: the ONLY solid primary filled CTA in this BottomSheet
        LinearLayout stickyFooter = new LinearLayout(activity);
        stickyFooter.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sfLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sfLp.topMargin = dp(activity, 6);
        stickyFooter.setLayoutParams(sfLp);

        View footerDivider = new View(activity);
        footerDivider.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 120 : 155));
        LinearLayout.LayoutParams fdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
        fdLp.bottomMargin = dp(activity, 10);
        stickyFooter.addView(footerDivider, fdLp);

        final MaterialButton btnConfirmPlan = new MaterialButton(activity);
        btnConfirmPlan.setText("生成行程确认提案（确认后写入正式行程）");
        btnConfirmPlan.setAllCaps(false);
        btnConfirmPlan.setTextSize(14.5f);
        btnConfirmPlan.setTypeface(null, Typeface.BOLD);
        btnConfirmPlan.setCornerRadius(dp(activity, 16));
        btnConfirmPlan.setInsetTop(0);
        btnConfirmPlan.setInsetBottom(0);
        btnConfirmPlan.setMinHeight(dp(activity, 48));
        btnConfirmPlan.setMinimumHeight(dp(activity, 48));
        AppThemeStyler.stylePrimaryFilledButton(btnConfirmPlan, palette);
        UiMotionHelper.attachSpringPress(btnConfirmPlan);
        stickyFooter.addView(btnConfirmPlan, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView tvConfirmCaption = new TextView(activity);
        tvConfirmCaption.setText("仅生成预览提案，确认后才会写入正式行程");
        tvConfirmCaption.setTextColor(palette.textSecondary);
        tvConfirmCaption.setTextSize(11.5f);
        tvConfirmCaption.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        capLp.topMargin = dp(activity, 5);
        stickyFooter.addView(tvConfirmCaption, capLp);

        root.addView(stickyFooter);

        final Runnable[] renderRef = new Runnable[1];

        // Auto-sync cloud drafts when logged in (graceful silent fallback when unswitched/offline)
        if (isLoggedIn && apiClient != null) {
            apiClient.listDrafts(authCred, new TourAgentApiClient.ApiCallback<List<TourAgentModels.CloudDraft>>() {
                @Override
                public void onSuccess(@NonNull List<TourAgentModels.CloudDraft> cloudDrafts) {
                    MAIN_HANDLER.post(() -> {
                        if (isActivityUnavailable(activity) || !dialog.isShowing() || cloudDrafts.isEmpty()) {
                            return;
                        }
                        boolean updatedAny = mergePulledCloudDrafts(
                                store, appUserId, draftList, activeRef, cloudDrafts, false);
                        if (updatedAny && renderRef[0] != null) {
                            renderRef[0].run();
                        }
                    });
                }

                @Override
                public void onFailure(@NonNull Exception error) {
                    // Online Sites may not have switched yet; silently retain local drafts.
                }
            });
        }

        renderRef[0] = () -> {
            content.removeAllViews();
            final PilgrimAssistantStore.WorkRouteDraft active = activeRef[0];

            // Compact multi-work draft switcher (soft-tinted chips, only when 2+ drafts exist)
            if (draftList.size() > 1) {
                HorizontalScrollView tabScroll = new HorizontalScrollView(activity);
                tabScroll.setHorizontalScrollBarEnabled(false);
                LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tsLp.bottomMargin = dp(activity, 8);
                tabScroll.setLayoutParams(tsLp);

                LinearLayout tabRow = new LinearLayout(activity);
                tabRow.setOrientation(LinearLayout.HORIZONTAL);
                for (PilgrimAssistantStore.WorkRouteDraft item : draftList) {
                    boolean selected = active != null && item.draftKey.equals(active.draftKey);
                    String revTag = item.isCloudSynced() ? (" · v" + item.cloudRevision) : "";
                    TextView chip = createSelectableChip(
                            activity,
                            palette,
                            item.workName + " · " + item.activeStops.size() + "站" + revTag,
                            selected
                    );
                    LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    cLp.setMarginEnd(dp(activity, 6));
                    chip.setLayoutParams(cLp);
                    chip.setOnClickListener(v -> {
                        UiMotionHelper.tick(v);
                        activeRef[0] = item;
                        optInCurrentLocation[0] = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(item.departureMode);
                        mergePickerExpanded[0] = false;
                        lastPreviewResult[0] = null;
                        lastPreviewOfflineNotice[0] = "";
                        checkedUnverifiedNames.clear();
                        renderRef[0].run();
                    });
                    tabRow.addView(chip);
                }
                tabScroll.addView(tabRow);
                content.addView(tabScroll);
            }

            if (active == null) {
                content.addView(createInfoBanner(
                        activity,
                        palette,
                        "暂无可编辑的路线草稿。请先选择一部作品生成路线建议，再回到此处排序或合并。"
                ));
                btnConfirmPlan.setEnabled(false);
                return;
            }

            // Keep origin state single-source-of-truth with active draft
            optInCurrentLocation[0] = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(active.departureMode);

            boolean canConfirm = !active.activeStops.isEmpty();
            btnConfirmPlan.setEnabled(canConfirm);
            btnConfirmPlan.setOnClickListener(v -> {
                PilgrimAssistantStore.WorkRouteDraft latest = activeRef[0];
                if (latest == null || latest.activeStops.isEmpty()) {
                    Toast.makeText(activity, "请先保留至少 1 个主路线站点", Toast.LENGTH_SHORT).show();
                    return;
                }
                UiMotionHelper.confirm(v);
                dialog.dismiss();
                callback.onRequestConfirmSaveToPlan(latest);
            });

            // Helper to commit & notify draft update
            final DraftConsumer applyUpdate = updated -> {
                activeRef[0] = updated;
                optInCurrentLocation[0] = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(updated.departureMode);
                upsertDraft(draftList, updated, false);
                store.saveDraft(appUserId, updated);
                callback.onDraftUpdated(updated);
                renderRef[0].run();
            };

            // Compact 1-Row Inline Cloud Sync Strip (soft/outlined pills, NEVER heavy solid-blue)
            if (isLoggedIn && apiClient != null) {
                MaterialCardView cloudStrip = createTintedCard(
                        activity,
                        palette.surfaceElevated,
                        palette.stroke,
                        14
                );
                LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clLp.bottomMargin = dp(activity, 12);
                cloudStrip.setLayoutParams(clLp);

                LinearLayout cloudRow = new LinearLayout(activity);
                cloudRow.setOrientation(LinearLayout.HORIZONTAL);
                cloudRow.setGravity(Gravity.CENTER_VERTICAL);
                cloudRow.setPadding(dp(activity, 12), dp(activity, 7), dp(activity, 10), dp(activity, 7));

                View statusDot = new View(activity);
                GradientDrawable dotBg = new GradientDrawable();
                dotBg.setShape(GradientDrawable.OVAL);
                dotBg.setColor(active.isCloudSynced() ? emeraldTextColor(palette) : amberTextColor(palette));
                statusDot.setBackground(dotBg);
                LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(activity, 7), dp(activity, 7));
                dotLp.setMarginEnd(dp(activity, 8));
                cloudRow.addView(statusDot, dotLp);

                TextView tvCloudStatus = new TextView(activity);
                tvCloudStatus.setText(active.isCloudSynced()
                        ? "云端草稿 · 第 " + active.cloudRevision + " 版"
                        : "本机草稿 · 未同步");
                tvCloudStatus.setTextColor(active.isCloudSynced() ? emeraldTextColor(palette) : palette.textPrimary);
                tvCloudStatus.setTextSize(12.5f);
                tvCloudStatus.setTypeface(null, Typeface.BOLD);
                tvCloudStatus.setSingleLine(true);
                tvCloudStatus.setEllipsize(TextUtils.TruncateAt.END);
                cloudRow.addView(tvCloudStatus, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                final TextView btnPullCloud = createInlineStripPill(
                        activity,
                        palette,
                        "拉取云端",
                        false
                );
                LinearLayout.LayoutParams pullLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pullLp.setMarginStart(dp(activity, 6));
                btnPullCloud.setLayoutParams(pullLp);
                btnPullCloud.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    btnPullCloud.setEnabled(false);
                    btnPullCloud.setText("拉取中…");
                    apiClient.listDrafts(authCred, new TourAgentApiClient.ApiCallback<List<TourAgentModels.CloudDraft>>() {
                        @Override
                        public void onSuccess(@NonNull List<TourAgentModels.CloudDraft> cloudDrafts) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                btnPullCloud.setEnabled(true);
                                btnPullCloud.setText("拉取云端");
                                if (cloudDrafts.isEmpty()) {
                                    Toast.makeText(activity, "云端暂无可拉取的草稿", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                boolean updated = mergePulledCloudDrafts(
                                        store, appUserId, draftList, activeRef, cloudDrafts, true);
                                if (updated) {
                                    Toast.makeText(activity, "已拉取最新云端草稿", Toast.LENGTH_SHORT).show();
                                    renderRef[0].run();
                                } else {
                                    Toast.makeText(activity, "当前已是最新云端版本", Toast.LENGTH_SHORT).show();
                                }
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                btnPullCloud.setEnabled(true);
                                btnPullCloud.setText("拉取云端");
                                Toast.makeText(
                                        activity,
                                        PilgrimAssistantStore.formatFriendlySitesError(error, "暂无法拉取云端草稿"),
                                        Toast.LENGTH_SHORT
                                ).show();
                            });
                        }
                    });
                });
                cloudRow.addView(btnPullCloud);

                final String syncLabel = active.isCloudSynced() ? "同步修改" : "同步云端";
                final TextView btnSyncCloud = createInlineStripPill(
                        activity,
                        palette,
                        syncLabel,
                        true
                );
                btnSyncCloud.setTag(TAG_DRAFT_SYNC_CLOUD_BUTTON);
                btnSyncCloud.setContentDescription(TAG_DRAFT_SYNC_CLOUD_BUTTON);
                LinearLayout.LayoutParams bsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bsLp.setMarginStart(dp(activity, 6));
                btnSyncCloud.setLayoutParams(bsLp);
                btnSyncCloud.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    btnSyncCloud.setEnabled(false);
                    btnSyncCloud.setText("同步中…");
                    saveDraftToCloudWithConflictHandling(
                            activity,
                            palette,
                            apiClient,
                            authCred,
                            active,
                            ctx,
                            syncedDraft -> applyUpdate.accept(syncedDraft),
                            () -> {
                                if (!isActivityUnavailable(activity) && dialog.isShowing()) {
                                    btnSyncCloud.setEnabled(true);
                                    btnSyncCloud.setText(syncLabel);
                                }
                            }
                    );
                });
                cloudRow.addView(btnSyncCloud);
                cloudStrip.addView(cloudRow);
                content.addView(cloudStrip);
            }

            // =========================================================
            // Step ① 路线站点 (Immediately visible above the fold!)
            // =========================================================
            int estimatedTotal = active.estimateTotalMinutes();
            boolean overBudget = limitReturnDeadline[0] && estimatedTotal > active.remainingMinutes;

            LinearLayout step1Header = new LinearLayout(activity);
            step1Header.setOrientation(LinearLayout.HORIZONTAL);
            step1Header.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams s1hLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            s1hLp.bottomMargin = dp(activity, 8);
            step1Header.setLayoutParams(s1hLp);

            LinearLayout step1TitleGroup = new LinearLayout(activity);
            step1TitleGroup.setOrientation(LinearLayout.HORIZONTAL);
            step1TitleGroup.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvStep1Title = new TextView(activity);
            tvStep1Title.setText("① 路线站点");
            tvStep1Title.setTextColor(palette.textPrimary);
            tvStep1Title.setTextSize(14.5f);
            tvStep1Title.setTypeface(null, Typeface.BOLD);
            step1TitleGroup.addView(tvStep1Title);

            if (!active.workName.isEmpty()) {
                TextView tvStep1Work = new TextView(activity);
                tvStep1Work.setText(" · " + active.workName);
                tvStep1Work.setTextColor(palette.textSecondary);
                tvStep1Work.setTextSize(12f);
                tvStep1Work.setSingleLine(true);
                tvStep1Work.setEllipsize(TextUtils.TruncateAt.END);
                step1TitleGroup.addView(tvStep1Work, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            step1Header.addView(step1TitleGroup, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvLiveSummary = createPillBadge(
                    activity,
                    active.activeStops.size() + " 站 · 约 " + estimatedTotal + " 分钟",
                    overBudget ? amberTextColor(palette) : accentTextColor(palette),
                    overBudget ? amberBgColor(palette) : palette.softPrimaryBg
            );
            LinearLayout.LayoutParams lsBadgeLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lsBadgeLp.setMarginStart(dp(activity, 8));
            step1Header.addView(tvLiveSummary, lsBadgeLp);
            content.addView(step1Header);

            // Unified 20dp card containing all active stops with crisp hairline dividers
            MaterialCardView stopsCard = createTintedCard(activity, palette.surface, palette.stroke, 20);
            LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            scLp.bottomMargin = dp(activity, 10);
            stopsCard.setLayoutParams(scLp);

            LinearLayout stopsListContainer = new LinearLayout(activity);
            stopsListContainer.setOrientation(LinearLayout.VERTICAL);

            if (active.activeStops.isEmpty()) {
                TextView tvEmptyStops = new TextView(activity);
                tvEmptyStops.setText("当前主路线暂无站点，可从下方备选机位点击加入。");
                tvEmptyStops.setTextColor(palette.textSecondary);
                tvEmptyStops.setTextSize(13f);
                tvEmptyStops.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
                stopsListContainer.addView(tvEmptyStops);
            } else {
                for (int i = 0; i < active.activeStops.size(); i++) {
                    if (i > 0) {
                        View divider = new View(activity);
                        divider.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 115 : 145));
                        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
                        dLp.setMarginStart(dp(activity, 46));
                        dLp.setMarginEnd(dp(activity, 14));
                        stopsListContainer.addView(divider, dLp);
                    }
                    final int index = i;
                    final TourAgentModels.AgentStopItem stop = active.activeStops.get(i);
                    stopsListContainer.addView(createEditableStopRow(
                            activity,
                            palette,
                            index,
                            active.activeStops.size(),
                            active.workName,
                            stop,
                            () -> {
                                if (index <= 0) return;
                                List<TourAgentModels.AgentStopItem> reordered = new ArrayList<>(active.activeStops);
                                TourAgentModels.AgentStopItem cur = reordered.remove(index);
                                reordered.add(index - 1, cur);
                                applyUpdate.accept(copyDraft(
                                        active,
                                        active.departureMode,
                                        active.remainingMinutes,
                                        reordered,
                                        active.backupStops
                                ));
                            },
                            () -> {
                                if (index >= active.activeStops.size() - 1) return;
                                List<TourAgentModels.AgentStopItem> reordered = new ArrayList<>(active.activeStops);
                                TourAgentModels.AgentStopItem cur = reordered.remove(index);
                                reordered.add(index + 1, cur);
                                applyUpdate.accept(copyDraft(
                                        active,
                                        active.departureMode,
                                        active.remainingMinutes,
                                        reordered,
                                        active.backupStops
                                ));
                            },
                            () -> {
                                List<TourAgentModels.AgentStopItem> remaining = new ArrayList<>(active.activeStops);
                                remaining.remove(index);
                                applyUpdate.accept(copyDraft(
                                        active,
                                        active.departureMode,
                                        active.remainingMinutes,
                                        remaining,
                                        active.backupStops
                                ));
                            }
                    ));
                }
            }
            stopsCard.addView(stopsListContainer);
            content.addView(stopsCard);

            // Backup stops section (备选（开放时间待确认）)
            if (!active.backupStops.isEmpty()) {
                MaterialCardView backupCard = createTintedCard(
                        activity, palette.surfaceElevated, palette.stroke, 16);
                LinearLayout.LayoutParams bkCardLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bkCardLp.bottomMargin = dp(activity, 10);
                backupCard.setLayoutParams(bkCardLp);

                LinearLayout backupInner = new LinearLayout(activity);
                backupInner.setOrientation(LinearLayout.VERTICAL);
                backupInner.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 10));

                backupInner.addView(createSectionHeader(
                        activity,
                        palette,
                        PilgrimAssistantStore.BACKUP_UNKNOWN_SECTION_TITLE,
                        active.backupStops.size() + " 站"
                ));

                TextView tvBackupHint = new TextView(activity);
                tvBackupHint.setText("以下机位暂未核实开放时间，默认放入备选池，确认后可随时加入主路线并重排。");
                tvBackupHint.setTextColor(palette.textSecondary);
                tvBackupHint.setTextSize(11.8f);
                LinearLayout.LayoutParams bhLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bhLp.bottomMargin = dp(activity, 6);
                backupInner.addView(tvBackupHint, bhLp);

                for (int i = 0; i < active.backupStops.size(); i++) {
                    if (i > 0) {
                        View bDiv = new View(activity);
                        bDiv.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 115 : 145));
                        LinearLayout.LayoutParams bdLp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
                        bdLp.topMargin = dp(activity, 6);
                        bdLp.bottomMargin = dp(activity, 6);
                        backupInner.addView(bDiv, bdLp);
                    }
                    final int backupIndex = i;
                    final TourAgentModels.AgentStopItem backupStop = active.backupStops.get(i);

                    LinearLayout row = new LinearLayout(activity);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, dp(activity, 4), 0, dp(activity, 4));

                    LinearLayout info = new LinearLayout(activity);
                    info.setOrientation(LinearLayout.VERTICAL);

                    TextView tvName = new TextView(activity);
                    tvName.setText(backupStop.name);
                    tvName.setTextColor(palette.textPrimary);
                    tvName.setTextSize(13.5f);
                    tvName.setTypeface(null, Typeface.BOLD);
                    info.addView(tvName);

                    LinearLayout metaRow = new LinearLayout(activity);
                    metaRow.setOrientation(LinearLayout.HORIZONTAL);
                    metaRow.setGravity(Gravity.CENTER_VERTICAL);
                    LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    mrLp.topMargin = dp(activity, 3);
                    metaRow.setLayoutParams(mrLp);

                    metaRow.addView(createPillBadge(
                            activity,
                            PilgrimAssistantStore.UNKNOWN_HOURS_LABEL,
                            amberTextColor(palette),
                            amberBgColor(palette)
                    ));

                    TextView tvMeta = new TextView(activity);
                    tvMeta.setText(buildCompactStopTimingText(backupStop));
                    tvMeta.setTextColor(palette.textSecondary);
                    tvMeta.setTextSize(11.5f);
                    LinearLayout.LayoutParams tmLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tmLp.setMarginStart(dp(activity, 6));
                    metaRow.addView(tvMeta, tmLp);
                    info.addView(metaRow);

                    row.addView(info, new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView btnPromote = createInlineStripPill(activity, palette, "加入路线", true);
                    LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    prLp.setMarginStart(dp(activity, 8));
                    btnPromote.setLayoutParams(prLp);
                    btnPromote.setOnClickListener(v -> {
                        UiMotionHelper.confirm(v);
                        List<TourAgentModels.AgentStopItem> nextActive = new ArrayList<>(active.activeStops);
                        List<TourAgentModels.AgentStopItem> nextBackup = new ArrayList<>(active.backupStops);
                        TourAgentModels.AgentStopItem promoted = nextBackup.remove(backupIndex);
                        nextActive.add(promoted);
                        checkedUnverifiedNames.add(promoted.name);
                        applyUpdate.accept(copyDraft(
                                active,
                                active.departureMode,
                                active.remainingMinutes,
                                nextActive,
                                nextBackup
                        ));
                    });
                    row.addView(btnPromote);
                    backupInner.addView(row);
                }

                backupCard.addView(backupInner);
                content.addView(backupCard);
            }

            // Collapsible Cross-Work Merge secondary row (tucked cleanly right below stops card)
            PilgrimAssistantStore.CrossWorkMergeRecommendation bestMerge = findBestMergeRecommendation(
                    active, draftList, active.remainingMinutes);
            if (bestMerge != null) {
                content.addView(createCrossWorkMergeCard(
                        activity,
                        palette,
                        bestMerge,
                        active.remainingMinutes,
                        mergePickerExpanded,
                        apiClient,
                        authCred,
                        merged -> {
                            mergePickerExpanded[0] = false;
                            upsertDraft(draftList, merged, true);
                            activeRef[0] = merged;
                            optInCurrentLocation[0] = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(merged.departureMode);
                            store.saveDraft(appUserId, merged);
                            callback.onDraftUpdated(merged);
                            Toast.makeText(activity, "已生成合并试排路线，原作品草稿均已保留", Toast.LENGTH_SHORT).show();
                            renderRef[0].run();
                        }
                ));
            }

            // Reorder existing formal travel plan secondary row if context carries travelPlanId > 0
            if (isLoggedIn && ctx.travelPlanId > 0) {
                MaterialCardView reorderRowCard = createTintedCard(
                        activity, palette.surfaceElevated, palette.stroke, 14);
                LinearLayout.LayoutParams roLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                roLp.bottomMargin = dp(activity, 12);
                reorderRowCard.setLayoutParams(roLp);

                LinearLayout roRow = new LinearLayout(activity);
                roRow.setOrientation(LinearLayout.HORIZONTAL);
                roRow.setGravity(Gravity.CENTER_VERTICAL);
                roRow.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));

                TextView tvRo = new TextView(activity);
                tvRo.setText("调整正式行程「"
                        + (ctx.travelPlanTitle.isEmpty() ? ("#" + ctx.travelPlanId) : ctx.travelPlanTitle)
                        + "」站点顺序");
                tvRo.setTextColor(accentTextColor(palette));
                tvRo.setTextSize(13f);
                tvRo.setTypeface(null, Typeface.BOLD);
                tvRo.setSingleLine(true);
                tvRo.setEllipsize(TextUtils.TruncateAt.END);
                roRow.addView(tvRo, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView tvRoArrow = new TextView(activity);
                tvRoArrow.setText("›");
                tvRoArrow.setTextColor(accentTextColor(palette));
                tvRoArrow.setTextSize(16f);
                tvRoArrow.setTypeface(null, Typeface.BOLD);
                roRow.addView(tvRoArrow);

                reorderRowCard.addView(roRow);
                UiMotionHelper.attachSpringPress(reorderRowCard);
                reorderRowCard.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    dialog.dismiss();
                    callback.onRequestReorderExistingPlan(ctx.travelPlanId, ctx.travelPlanTitle);
                });
                content.addView(reorderRowCard);
            }

            // =========================================================
            // Step ② 时间轴试排 (Deduplicated 3-row controls, zero redundant checkboxes)
            // =========================================================
            content.addView(createSectionHeader(
                    activity,
                    palette,
                    "② 时间轴试排",
                    "最多 " + PilgrimAssistantStore.MAX_ROUTE_PREVIEW_STOPS + " 站"
            ));

            content.addView(createRoutePreviewSectionCard(
                    activity,
                    palette,
                    active,
                    ctx,
                    apiClient,
                    authCred,
                    optInCurrentLocation,
                    limitReturnDeadline,
                    selectedDepartOffsetIdx,
                    checkedUnverifiedNames,
                    lastPreviewResult,
                    lastPreviewOfflineNotice,
                    applyUpdate,
                    renderRef[0]
            ));
        };

        renderRef[0].run();
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static boolean mergePulledCloudDrafts(
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> draftList,
            @NonNull PilgrimAssistantStore.WorkRouteDraft[] activeRef,
            @NonNull List<TourAgentModels.CloudDraft> cloudDrafts,
            boolean adoptNewerRevision
    ) {
        boolean updatedAny = false;
        for (TourAgentModels.CloudDraft cd : cloudDrafts) {
            PilgrimAssistantStore.WorkRouteDraft matchedLocal = findMatchingLocalDraft(draftList, cd);
            if (matchedLocal == null) {
                PilgrimAssistantStore.WorkRouteDraft imported =
                        PilgrimAssistantStore.WorkRouteDraft.fromCloudDraft(cd, null);
                upsertDraft(draftList, imported, false);
                store.saveDraft(appUserId, imported);
                updatedAny = true;
            } else if (matchedLocal.cloudId.isEmpty()) {
                PilgrimAssistantStore.WorkRouteDraft linked =
                        matchedLocal.withCloudSync(cd.id, cd.revision, cd.updatedAt);
                upsertDraft(draftList, linked, false);
                store.saveDraft(appUserId, linked);
                if (activeRef[0] != null && activeRef[0].draftKey.equals(linked.draftKey)) {
                    activeRef[0] = linked;
                }
                updatedAny = true;
            } else if (adoptNewerRevision && cd.revision > matchedLocal.cloudRevision) {
                PilgrimAssistantStore.WorkRouteDraft refreshed =
                        PilgrimAssistantStore.resolveConflictUseCloud(matchedLocal, cd);
                upsertDraft(draftList, refreshed, false);
                store.saveDraft(appUserId, refreshed);
                if (activeRef[0] != null && activeRef[0].draftKey.equals(refreshed.draftKey)) {
                    activeRef[0] = refreshed;
                }
                updatedAny = true;
            }
        }
        if (activeRef[0] == null && !draftList.isEmpty()) {
            activeRef[0] = draftList.get(0);
            updatedAny = true;
        }
        return updatedAny;
    }

    private static void saveDraftToCloudWithConflictHandling(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull TourAgentApiClient apiClient,
            @NonNull String authCred,
            @NonNull PilgrimAssistantStore.WorkRouteDraft draft,
            @NonNull TourAgentModels.AgentContextSnapshot ctx,
            @NonNull DraftConsumer onSynced,
            @NonNull Runnable onFinished
    ) {
        TourAgentModels.CloudDraft outbound = draft.toCloudDraft(ctx);
        if (!draft.isCloudSynced()) {
            apiClient.createDraft(authCred, outbound, new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                @Override
                public void onSuccess(@NonNull TourAgentModels.CloudDraft result) {
                    MAIN_HANDLER.post(() -> {
                        onFinished.run();
                        if (isActivityUnavailable(activity)) return;
                        PilgrimAssistantStore.WorkRouteDraft synced =
                                draft.withCloudSync(result.id, result.revision, result.updatedAt);
                        onSynced.accept(synced);
                        Toast.makeText(activity, "已保存到云端草稿（第 " + result.revision + " 版）", Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onFailure(@NonNull Exception error) {
                    MAIN_HANDLER.post(() -> {
                        onFinished.run();
                        if (isActivityUnavailable(activity)) return;
                        if (PilgrimAssistantStore.isRouteMissingOnLegacyServer(error)) {
                            Toast.makeText(activity, "已保存在本机草稿（云端同步服务尚未开启）", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(
                                    activity,
                                    PilgrimAssistantStore.formatFriendlySitesError(error, "已保存在本机草稿，云端暂未连接"),
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    });
                }
            });
            return;
        }

        apiClient.updateDraft(
                authCred,
                draft.cloudId,
                draft.cloudRevision,
                outbound,
                new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.CloudDraft result) {
                        MAIN_HANDLER.post(() -> {
                            onFinished.run();
                            if (isActivityUnavailable(activity)) return;
                            PilgrimAssistantStore.WorkRouteDraft synced =
                                    draft.withCloudSync(result.id, result.revision, result.updatedAt);
                            onSynced.accept(synced);
                            Toast.makeText(activity, "云端草稿已更新至第 " + result.revision + " 版", Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        MAIN_HANDLER.post(() -> {
                            if (isActivityUnavailable(activity)) {
                                onFinished.run();
                                return;
                            }
                            if (error instanceof TourAgentApiClient.SitesApiException
                                    && ((TourAgentApiClient.SitesApiException) error).isConflict()) {
                                // HTTP 409 revision conflict -> fetch latest cloud version and compare!
                                apiClient.getDraft(authCred, draft.cloudId, new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                                    @Override
                                    public void onSuccess(@NonNull TourAgentModels.CloudDraft latestCloud) {
                                        MAIN_HANDLER.post(() -> {
                                            onFinished.run();
                                            if (isActivityUnavailable(activity)) return;
                                            showDraftConflictComparisonDialog(
                                                    activity,
                                                    palette,
                                                    apiClient,
                                                    authCred,
                                                    draft,
                                                    latestCloud,
                                                    ctx,
                                                    onSynced
                                            );
                                        });
                                    }

                                    @Override
                                    public void onFailure(@NonNull Exception fetchErr) {
                                        MAIN_HANDLER.post(() -> {
                                            onFinished.run();
                                            if (isActivityUnavailable(activity)) return;
                                            Toast.makeText(
                                                    activity,
                                                    "云端草稿版本已更新，请稍后重新打开草稿面板核对最新版本",
                                                    Toast.LENGTH_LONG
                                            ).show();
                                        });
                                    }
                                });
                                return;
                            }
                            onFinished.run();
                            Toast.makeText(
                                    activity,
                                    PilgrimAssistantStore.formatFriendlySitesError(error, "云端同步暂未成功，本机修改已保留"),
                                    Toast.LENGTH_SHORT
                            ).show();
                        });
                    }
                }
        );
    }

    public static void showDraftConflictComparisonDialog(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull TourAgentApiClient apiClient,
            @NonNull String authCred,
            @NonNull PilgrimAssistantStore.WorkRouteDraft localDraft,
            @NonNull TourAgentModels.CloudDraft latestCloud,
            @NonNull TourAgentModels.AgentContextSnapshot ctx,
            @NonNull DraftConsumer onResolved
    ) {
        if (isActivityUnavailable(activity)) return;
        PilgrimAssistantStore.DraftConflictComparison cmp =
                PilgrimAssistantStore.buildDraftConflictComparison(localDraft, latestCloud);

        BottomSheetDialog conflictDialog = new BottomSheetDialog(activity);
        LinearLayout root = createStyledSheetRoot(
                activity,
                palette,
                "发现草稿版本冲突",
                "云端已有更新版本，请核对两份站点后选择保留方式"
        );
        LinearLayout body = AppThemeStyler.createSheetScrollContainer(activity, root);

        // Local version card
        MaterialCardView localCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 16);
        LinearLayout.LayoutParams lcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lcLp.bottomMargin = dp(activity, 10);
        localCard.setLayoutParams(lcLp);
        LinearLayout localInner = new LinearLayout(activity);
        localInner.setOrientation(LinearLayout.VERTICAL);
        localInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        localInner.addView(createPillBadge(
                activity, "本机当前修改 · 基于第 " + Math.max(1, cmp.localRevision) + " 版", palette.primary, palette.softPrimaryBg));
        TextView tvLocalSum = new TextView(activity);
        tvLocalSum.setText(cmp.localSummary);
        tvLocalSum.setTextColor(palette.textPrimary);
        tvLocalSum.setTextSize(13.5f);
        tvLocalSum.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams lsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lsLp.topMargin = dp(activity, 8);
        localInner.addView(tvLocalSum, lsLp);
        localCard.addView(localInner);
        body.addView(localCard);

        // Cloud latest card
        MaterialCardView cloudCard = createTintedCard(
                activity, emeraldBgColor(palette), emeraldStrokeColor(palette), 16);
        LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ccLp.bottomMargin = dp(activity, 14);
        cloudCard.setLayoutParams(ccLp);
        LinearLayout cloudInner = new LinearLayout(activity);
        cloudInner.setOrientation(LinearLayout.VERTICAL);
        cloudInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        cloudInner.addView(createPillBadge(
                activity, "云端最新版本 · 第 " + Math.max(1, cmp.cloudRevision) + " 版", emeraldTextColor(palette), palette.surface));
        TextView tvCloudSum = new TextView(activity);
        tvCloudSum.setText(cmp.cloudSummary);
        tvCloudSum.setTextColor(emeraldBodyColor(palette));
        tvCloudSum.setTextSize(13.5f);
        tvCloudSum.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        csLp.topMargin = dp(activity, 8);
        cloudInner.addView(tvCloudSum, csLp);
        cloudCard.addView(cloudInner);
        body.addView(cloudCard);

        // Action 1: 采用云端最新
        MaterialButton btnUseCloud = createOutlinedButton(activity, palette, "采用云端最新");
        btnUseCloud.setTag(TAG_DRAFT_CONFLICT_USE_CLOUD);
        btnUseCloud.setContentDescription(TAG_DRAFT_CONFLICT_USE_CLOUD);
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b1Lp.bottomMargin = dp(activity, 8);
        btnUseCloud.setLayoutParams(b1Lp);
        btnUseCloud.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            conflictDialog.dismiss();
            PilgrimAssistantStore.WorkRouteDraft adopted =
                    PilgrimAssistantStore.resolveConflictUseCloud(localDraft, latestCloud);
            onResolved.accept(adopted);
            Toast.makeText(activity, "已采用云端第 " + latestCloud.revision + " 版草稿", Toast.LENGTH_SHORT).show();
        });
        root.addView(btnUseCloud);

        // Action 2: 基于最新版本覆盖保存
        MaterialButton btnOverwrite = createPrimaryButton(activity, palette, "基于最新版本覆盖保存");
        btnOverwrite.setTag(TAG_DRAFT_CONFLICT_OVERWRITE);
        btnOverwrite.setContentDescription(TAG_DRAFT_CONFLICT_OVERWRITE);
        btnOverwrite.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            btnOverwrite.setEnabled(false);
            btnUseCloud.setEnabled(false);
            btnOverwrite.setText("正在覆盖保存…");
            PilgrimAssistantStore.WorkRouteDraft rebased =
                    PilgrimAssistantStore.resolveConflictOverwriteWithLocal(localDraft, latestCloud);
            apiClient.updateDraft(
                    authCred,
                    latestCloud.id,
                    latestCloud.revision,
                    rebased.toCloudDraft(ctx),
                    new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                        @Override
                        public void onSuccess(@NonNull TourAgentModels.CloudDraft saved) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity)) return;
                                conflictDialog.dismiss();
                                onResolved.accept(rebased.withCloudSync(saved.id, saved.revision, saved.updatedAt));
                                Toast.makeText(activity, "已基于最新版本保存（第 " + saved.revision + " 版）", Toast.LENGTH_SHORT).show();
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity)) return;
                                btnOverwrite.setEnabled(true);
                                btnUseCloud.setEnabled(true);
                                btnOverwrite.setText("基于最新版本覆盖保存");
                                Toast.makeText(
                                        activity,
                                        PilgrimAssistantStore.formatFriendlySitesError(error, "覆盖保存未成功，请重试"),
                                        Toast.LENGTH_SHORT
                                ).show();
                            });
                        }
                    }
            );
        });
        root.addView(btnOverwrite);

        AppThemeStyler.presentBottomSheet(conflictDialog, root);
    }

    @NonNull
    private static View createRoutePreviewSectionCard(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull PilgrimAssistantStore.WorkRouteDraft active,
            @NonNull TourAgentModels.AgentContextSnapshot ctx,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @NonNull boolean[] optInCurrentLocation,
            @NonNull boolean[] limitReturnDeadline,
            @NonNull int[] selectedDepartOffsetIdx,
            @NonNull Set<String> checkedUnverifiedNames,
            @NonNull TourAgentModels.RoutePreviewResult[] lastPreviewResult,
            @NonNull String[] lastPreviewOfflineNotice,
            @NonNull DraftConsumer applyUpdate,
            @NonNull Runnable triggerSheetRerender
    ) {
        MaterialCardView card = createTintedCard(activity, palette.surface, palette.stroke, 20);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(activity, 12);
        card.setLayoutParams(cLp);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 14), dp(activity, 13), dp(activity, 14), dp(activity, 13));

        // Selector Row 1: 出发起点 (已确认机位 / 当前位置) — single source of truth, zero redundant checkbox
        LinearLayout originRow = new LinearLayout(activity);
        originRow.setOrientation(LinearLayout.HORIZONTAL);
        originRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams orgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        orgLp.bottomMargin = dp(activity, 10);
        originRow.setLayoutParams(orgLp);

        TextView tvOriginLabel = createCompactSelectorLabel(activity, palette, "出发起点");
        originRow.addView(tvOriginLabel, new LinearLayout.LayoutParams(
                dp(activity, 64), ViewGroup.LayoutParams.WRAP_CONTENT));

        boolean isMyLocation = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(active.departureMode);
        TextView pillConfirmedSpot = createTogglePill(activity, palette, "已确认机位", !isMyLocation);
        LinearLayout.LayoutParams o1Lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        o1Lp.setMarginEnd(dp(activity, 6));
        pillConfirmedSpot.setLayoutParams(o1Lp);
        pillConfirmedSpot.setOnClickListener(v -> {
            if (!isMyLocation) return;
            UiMotionHelper.tick(v);
            optInCurrentLocation[0] = false;
            applyUpdate.accept(copyDraft(
                    active,
                    PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT,
                    active.remainingMinutes,
                    active.activeStops,
                    active.backupStops
            ));
        });

        TextView pillMyLocation = createTogglePill(activity, palette, "当前位置", isMyLocation);
        pillMyLocation.setTag(TAG_PREVIEW_CURRENT_LOCATION_OPT_IN);
        pillMyLocation.setContentDescription(TAG_PREVIEW_CURRENT_LOCATION_OPT_IN);
        pillMyLocation.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pillMyLocation.setOnClickListener(v -> {
            if (isMyLocation) return;
            UiMotionHelper.tick(v);
            optInCurrentLocation[0] = true;
            applyUpdate.accept(copyDraft(
                    active,
                    PilgrimAssistantStore.DEPARTURE_MY_LOCATION,
                    active.remainingMinutes,
                    active.activeStops,
                    active.backupStops
            ));
        });

        originRow.addView(pillConfirmedSpot);
        originRow.addView(pillMyLocation);
        inner.addView(originRow);

        // Selector Row 2: 返程预算 (不限 / 90分 / 120分 / 180分 / 240分) — single source of truth, zero redundant checkbox
        int estimatedTotal = active.estimateTotalMinutes();
        LinearLayout budgetHeader = new LinearLayout(activity);
        budgetHeader.setOrientation(LinearLayout.HORIZONTAL);
        budgetHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bhLp.bottomMargin = dp(activity, 6);
        budgetHeader.setLayoutParams(bhLp);

        budgetHeader.addView(createCompactSelectorLabel(activity, palette, "返程预算"),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvBudgetHint = new TextView(activity);
        tvBudgetHint.setText(limitReturnDeadline[0]
                ? ("预计 " + estimatedTotal + " / " + active.remainingMinutes + " 分钟")
                : "不限返程时间");
        tvBudgetHint.setTextColor(limitReturnDeadline[0] && estimatedTotal > active.remainingMinutes
                ? amberTextColor(palette)
                : palette.textSecondary);
        tvBudgetHint.setTextSize(11.5f);
        budgetHeader.addView(tvBudgetHint);
        inner.addView(budgetHeader);

        LinearLayout budgetRow = new LinearLayout(activity);
        budgetRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.bottomMargin = dp(activity, 10);
        budgetRow.setLayoutParams(brLp);

        TextView pillUnlimited = createTogglePill(activity, palette, "不限", !limitReturnDeadline[0]);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        uLp.setMarginEnd(dp(activity, 5));
        pillUnlimited.setLayoutParams(uLp);
        pillUnlimited.setOnClickListener(v -> {
            if (!limitReturnDeadline[0]) return;
            UiMotionHelper.tick(v);
            limitReturnDeadline[0] = false;
            triggerSheetRerender.run();
        });
        budgetRow.addView(pillUnlimited);

        for (int i = 0; i < QUICK_REMAINING_MINUTES.length; i++) {
            final int minutes = QUICK_REMAINING_MINUTES[i];
            boolean selected = limitReturnDeadline[0] && active.remainingMinutes == minutes;
            TextView timePill = createTogglePill(activity, palette, minutes + "分", selected);
            LinearLayout.LayoutParams tpLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < QUICK_REMAINING_MINUTES.length - 1) {
                tpLp.setMarginEnd(dp(activity, 5));
            }
            timePill.setLayoutParams(tpLp);
            timePill.setOnClickListener(v -> {
                if (limitReturnDeadline[0] && active.remainingMinutes == minutes) return;
                UiMotionHelper.tick(v);
                limitReturnDeadline[0] = true;
                if (active.remainingMinutes == minutes) {
                    triggerSheetRerender.run();
                } else {
                    applyUpdate.accept(copyDraft(
                            active,
                            active.departureMode,
                            minutes,
                            active.activeStops,
                            active.backupStops
                    ));
                }
            });
            budgetRow.addView(timePill);
        }
        inner.addView(budgetRow);

        // Selector Row 3: 出发时间 (现在 / 30分后 / 1小时后)
        LinearLayout departRow = new LinearLayout(activity);
        departRow.setOrientation(LinearLayout.HORIZONTAL);
        departRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams drLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        drLp.bottomMargin = dp(activity, 12);
        departRow.setLayoutParams(drLp);

        departRow.addView(createCompactSelectorLabel(activity, palette, "出发时间"),
                new LinearLayout.LayoutParams(dp(activity, 64), ViewGroup.LayoutParams.WRAP_CONTENT));

        for (int i = 0; i < QUICK_DEPART_OFFSET_LABELS.length; i++) {
            final int idx = i;
            boolean sel = selectedDepartOffsetIdx[0] == idx;
            TextView pill = createTogglePill(activity, palette, QUICK_DEPART_OFFSET_LABELS[i], sel);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < QUICK_DEPART_OFFSET_LABELS.length - 1) pLp.setMarginEnd(dp(activity, 6));
            pill.setLayoutParams(pLp);
            pill.setOnClickListener(v -> {
                if (selectedDepartOffsetIdx[0] == idx) return;
                UiMotionHelper.tick(v);
                selectedDepartOffsetIdx[0] = idx;
                triggerSheetRerender.run();
            });
            departRow.addView(pill);
        }
        inner.addView(departRow);

        // Local Return-conflict advisor (shown only when return budget is active & no cloud conflict shown)
        PilgrimAssistantStore.ReturnConflictAdvice conflict =
                PilgrimAssistantStore.evaluateReturnConflict(active);
        boolean cloudHasReturnConflict = lastPreviewResult[0] != null
                && TourAgentModels.RoutePreviewResult.STATUS_RETURN_CONFLICT.equals(lastPreviewResult[0].status);
        if (limitReturnDeadline[0] && conflict.hasConflict && !cloudHasReturnConflict) {
            MaterialCardView conflictCard = createTintedCard(
                    activity,
                    amberBgColor(palette),
                    amberStrokeColor(palette),
                    14
            );
            LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ccLp.bottomMargin = dp(activity, 10);
            conflictCard.setLayoutParams(ccLp);

            LinearLayout cInner = new LinearLayout(activity);
            cInner.setOrientation(LinearLayout.VERTICAL);
            cInner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

            LinearLayout cHeader = new LinearLayout(activity);
            cHeader.setOrientation(LinearLayout.HORIZONTAL);
            cHeader.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvCTitle = new TextView(activity);
            tvCTitle.setText("返程时间冲突提醒");
            tvCTitle.setTextColor(amberTextColor(palette));
            tvCTitle.setTextSize(13f);
            tvCTitle.setTypeface(null, Typeface.BOLD);
            cHeader.addView(tvCTitle, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvSaved = createPillBadge(
                    activity,
                    "可省约 " + conflict.estimatedSavedMinutes + " 分钟",
                    amberTextColor(palette),
                    palette.surface
            );
            cHeader.addView(tvSaved);
            cInner.addView(cHeader);

            TextView tvReason = new TextView(activity);
            tvReason.setText(conflict.reason + "（原始站点均已保留，需你确认后才会移除）");
            tvReason.setTextColor(amberBodyColor(palette));
            tvReason.setTextSize(12.2f);
            tvReason.setLineSpacing(dp(activity, 3), 1f);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.topMargin = dp(activity, 5);
            cInner.addView(tvReason, rLp);

            if (conflict.recommendedDropStop != null) {
                final TourAgentModels.AgentStopItem dropTarget = conflict.recommendedDropStop;
                MaterialButton btnDrop = createAmberButton(activity, "按建议移除并重排");
                LinearLayout.LayoutParams bdLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bdLp.topMargin = dp(activity, 8);
                btnDrop.setLayoutParams(bdLp);
                btnDrop.setOnClickListener(v -> {
                    UiMotionHelper.confirm(v);
                    List<TourAgentModels.AgentStopItem> nextActive = removeStop(active.activeStops, dropTarget);
                    applyUpdate.accept(copyDraft(
                            active,
                            active.departureMode,
                            active.remainingMinutes,
                            nextActive,
                            active.backupStops
                    ));
                    Toast.makeText(activity, "已移除「" + dropTarget.name + "」并重排", Toast.LENGTH_SHORT).show();
                });
                cInner.addView(btnDrop);
            }

            conflictCard.addView(cInner);
            inner.addView(conflictCard);
        }

        final MaterialButton btnRunPreview = createSoftButton(
                activity,
                palette,
                lastPreviewResult[0] != null ? "重新试排路线时间轴" : "开始路线时间轴试排"
        );
        btnRunPreview.setCornerRadius(dp(activity, 16));
        btnRunPreview.setMinHeight(dp(activity, 44));
        btnRunPreview.setMinimumHeight(dp(activity, 44));
        btnRunPreview.setTag(TAG_PREVIEW_RUN_BUTTON);
        btnRunPreview.setContentDescription(TAG_PREVIEW_RUN_BUTTON);
        inner.addView(btnRunPreview);

        final LinearLayout resultContainer = new LinearLayout(activity);
        resultContainer.setOrientation(LinearLayout.VERTICAL);
        resultContainer.setTag(TAG_PREVIEW_RESULT_CONTAINER);
        LinearLayout.LayoutParams rcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rcLp.topMargin = (lastPreviewResult[0] != null || !lastPreviewOfflineNotice[0].isEmpty())
                ? dp(activity, 8)
                : 0;
        resultContainer.setLayoutParams(rcLp);
        inner.addView(resultContainer);

        final Runnable executePreviewCall = new Runnable() {
            @Override
            public void run() {
                if (active.activeStops.isEmpty() && active.backupStops.isEmpty()) {
                    Toast.makeText(activity, "当前草稿暂无可试排的机位", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (apiClient == null) {
                    lastPreviewResult[0] = null;
                    lastPreviewOfflineNotice[0] = "当前处于本地试排模式，已为你估算步行与停留总时长（约 "
                            + active.estimateTotalMinutes() + " 分钟）。";
                    triggerSheetRerender.run();
                    return;
                }
                TimeZone tz = TimeZone.getDefault();
                long baseNow = System.currentTimeMillis()
                        + QUICK_DEPART_OFFSET_MINUTES[selectedDepartOffsetIdx[0]] * 60_000L;
                String departAtIso = PilgrimAssistantStore.formatIsoWithTimezone(baseNow, tz);
                String returnByIso = limitReturnDeadline[0]
                        ? PilgrimAssistantStore.formatIsoPlusMinutes(baseNow, active.remainingMinutes, tz)
                        : null;

                TourAgentModels.RoutePreviewRequest req = PilgrimAssistantStore.buildRoutePreviewRequest(
                        active,
                        ctx,
                        optInCurrentLocation[0],
                        departAtIso,
                        returnByIso,
                        new ArrayList<>(checkedUnverifiedNames)
                );

                btnRunPreview.setEnabled(false);
                btnRunPreview.setText("正在测算路线时间轴…");
                apiClient.previewRoute(
                        authCred,
                        req,
                        new TourAgentApiClient.ApiCallback<TourAgentModels.RoutePreviewResult>() {
                            @Override
                            public void onSuccess(@NonNull TourAgentModels.RoutePreviewResult result) {
                                MAIN_HANDLER.post(() -> {
                                    if (isActivityUnavailable(activity)) return;
                                    btnRunPreview.setEnabled(true);
                                    btnRunPreview.setText("重新试排路线时间轴");
                                    lastPreviewResult[0] = result;
                                    lastPreviewOfflineNotice[0] = "";
                                    if (TourAgentModels.RoutePreviewResult.STATUS_NO_ELIGIBLE_STOPS.equals(result.status)
                                            || TourAgentModels.RoutePreviewResult.STATUS_OPENING_HOURS_CONFLICT.equals(result.status)) {
                                        PilgrimAssistantStore.WorkRouteDraft partitioned =
                                                PilgrimAssistantStore.mergePreviewAlternativesIntoBackup(active, result.alternatives);
                                        if (partitioned != active) {
                                            applyUpdate.accept(partitioned);
                                            return;
                                        }
                                    }
                                    triggerSheetRerender.run();
                                });
                            }

                            @Override
                            public void onFailure(@NonNull Exception error) {
                                MAIN_HANDLER.post(() -> {
                                    if (isActivityUnavailable(activity)) return;
                                    btnRunPreview.setEnabled(true);
                                    btnRunPreview.setText("开始路线时间轴试排");
                                    lastPreviewResult[0] = null;
                                    lastPreviewOfflineNotice[0] = "云端时间轴服务暂未连接，已为你切换本地耗时估算：共 "
                                            + active.activeStops.size() + " 站，预计约 " + active.estimateTotalMinutes() + " 分钟。";
                                    triggerSheetRerender.run();
                                });
                            }
                        }
                );
            }
        };

        btnRunPreview.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            executePreviewCall.run();
        });

        // Render active RoutePreviewResult (all 5 statuses) or offline fallback notice
        if (lastPreviewResult[0] != null) {
            renderRoutePreviewOutcome(
                    activity,
                    palette,
                    resultContainer,
                    active,
                    lastPreviewResult[0],
                    checkedUnverifiedNames,
                    executePreviewCall,
                    updatedAfterDrop -> {
                        lastPreviewResult[0] = null;
                        applyUpdate.accept(updatedAfterDrop);
                    },
                    () -> {
                        Toast.makeText(activity, "已保留原站点不变", Toast.LENGTH_SHORT).show();
                    }
            );
        } else if (!lastPreviewOfflineNotice[0].isEmpty()) {
            resultContainer.addView(createInfoBanner(activity, palette, lastPreviewOfflineNotice[0]));
        }

        card.addView(inner);
        return card;
    }

    private static void renderRoutePreviewOutcome(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull LinearLayout container,
            @NonNull PilgrimAssistantStore.WorkRouteDraft activeDraft,
            @NonNull TourAgentModels.RoutePreviewResult previewResult,
            @NonNull Set<String> checkedUnverifiedNames,
            @NonNull Runnable onRerunPreview,
            @NonNull DraftConsumer onAcceptDropAndReplan,
            @NonNull Runnable onKeepOriginalStops
    ) {
        PilgrimAssistantStore.RoutePreviewPresentation pres =
                PilgrimAssistantStore.presentRoutePreviewResult(previewResult);

        boolean isWarn = pres.hasReturnConflict || pres.requiresUnverifiedSelection || pres.isNavigationFallback;
        MaterialCardView statusCard = createTintedCard(
                activity,
                isWarn ? amberBgColor(palette) : emeraldBgColor(palette),
                isWarn ? amberStrokeColor(palette) : emeraldStrokeColor(palette),
                14
        );
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.bottomMargin = dp(activity, 8);
        statusCard.setLayoutParams(scLp);

        LinearLayout sInner = new LinearLayout(activity);
        sInner.setOrientation(LinearLayout.VERTICAL);
        sInner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

        LinearLayout sHead = new LinearLayout(activity);
        sHead.setOrientation(LinearLayout.HORIZONTAL);
        sHead.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvHeadline = new TextView(activity);
        tvHeadline.setText(pres.headline);
        tvHeadline.setTextColor(isWarn ? amberTextColor(palette) : emeraldTextColor(palette));
        tvHeadline.setTextSize(13.5f);
        tvHeadline.setTypeface(null, Typeface.BOLD);
        sHead.addView(tvHeadline, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sHead.addView(createPillBadge(
                activity,
                pres.statusBadge,
                isWarn ? amberTextColor(palette) : emeraldTextColor(palette),
                palette.surface
        ));
        sInner.addView(sHead);

        if (!pres.noticeText.isEmpty()) {
            TextView tvNotice = new TextView(activity);
            tvNotice.setText(pres.noticeText);
            tvNotice.setTextColor(isWarn ? amberBodyColor(palette) : emeraldBodyColor(palette));
            tvNotice.setTextSize(12.5f);
            tvNotice.setLineSpacing(dp(activity, 3), 1f);
            LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nLp.topMargin = dp(activity, 5);
            sInner.addView(tvNotice, nLp);
        }

        // Status: return_conflict -> explicit user confirmation buttons ("按建议移除并重排" vs "保留原站点")
        if (pres.hasReturnConflict && pres.dropSuggestion != null && !pres.dropSuggestion.stopName.isEmpty()) {
            final String dropName = pres.dropSuggestion.stopName;
            LinearLayout dropActions = new LinearLayout(activity);
            dropActions.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams daLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            daLp.topMargin = dp(activity, 10);
            dropActions.setLayoutParams(daLp);

            MaterialButton btnKeep = createOutlinedButton(activity, palette, "保留原站点");
            btnKeep.setTag(TAG_PREVIEW_DROP_KEEP_BUTTON);
            btnKeep.setContentDescription(TAG_PREVIEW_DROP_KEEP_BUTTON);
            LinearLayout.LayoutParams bkLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            bkLp.setMarginEnd(dp(activity, 8));
            btnKeep.setLayoutParams(bkLp);
            btnKeep.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                onKeepOriginalStops.run();
            });
            dropActions.addView(btnKeep);

            MaterialButton btnAcceptDrop = createAmberButton(activity, "按建议移除并重排");
            btnAcceptDrop.setTag(TAG_PREVIEW_DROP_ACCEPT_BUTTON);
            btnAcceptDrop.setContentDescription(TAG_PREVIEW_DROP_ACCEPT_BUTTON);
            btnAcceptDrop.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f));
            btnAcceptDrop.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                PilgrimAssistantStore.WorkRouteDraft updated =
                        PilgrimAssistantStore.applyAcceptedDropSuggestion(activeDraft, dropName);
                onAcceptDropAndReplan.accept(updated);
                onRerunPreview.run();
            });
            dropActions.addView(btnAcceptDrop);
            sInner.addView(dropActions);
        }

        statusCard.addView(sInner);
        container.addView(statusCard);

        // Scheduled timeline rows
        for (int i = 0; i < pres.scheduledStops.size(); i++) {
            TourAgentModels.RoutePreviewResult.ScheduledStop sched = pres.scheduledStops.get(i);
            MaterialCardView rowCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 12);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = dp(activity, 6);
            rowCard.setLayoutParams(rLp);

            LinearLayout rInner = new LinearLayout(activity);
            rInner.setOrientation(LinearLayout.VERTICAL);
            rInner.setPadding(dp(activity, 11), dp(activity, 9), dp(activity, 11), dp(activity, 9));

            LinearLayout top = new LinearLayout(activity);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvStopTitle = new TextView(activity);
            tvStopTitle.setText((i + 1) + ". " + sched.stop.name);
            tvStopTitle.setTextColor(palette.textPrimary);
            tvStopTitle.setTextSize(13.5f);
            tvStopTitle.setTypeface(null, Typeface.BOLD);
            top.addView(tvStopTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            String arrClock = PilgrimAssistantStore.formatFriendlyClock(sched.arriveAt);
            String depClock = PilgrimAssistantStore.formatFriendlyClock(sched.departAt);
            if (!arrClock.isEmpty() || !depClock.isEmpty()) {
                TextView tvClock = createPillBadge(
                        activity,
                        arrClock + (depClock.isEmpty() ? "" : " ~ " + depClock),
                        accentTextColor(palette),
                        palette.softPrimaryBg
                );
                top.addView(tvClock);
            }
            rInner.addView(top);

            String hrsStatus = sched.openHoursStatus;
            String hrsLabel = !sched.openHoursLabel.isEmpty()
                    ? sched.openHoursLabel
                    : (PilgrimAssistantStore.HOURS_UNKNOWN.equals(hrsStatus)
                    ? PilgrimAssistantStore.UNKNOWN_HOURS_LABEL
                    : (PilgrimAssistantStore.HOURS_CLOSING_SOON.equals(hrsStatus) ? "临近闭馆" : "开放时段正常"));
            StringBuilder subLine = new StringBuilder(hrsLabel);
            if (!sched.risk.isEmpty()) {
                subLine.append(" · ").append(PilgrimAssistantStore.scrubTechnicalJargon(sched.risk));
            }
            TextView tvSub = new TextView(activity);
            tvSub.setText(subLine.toString());
            tvSub.setTextColor(PilgrimAssistantStore.HOURS_CLOSING_SOON.equals(hrsStatus)
                    || PilgrimAssistantStore.HOURS_UNKNOWN.equals(hrsStatus)
                    ? amberTextColor(palette)
                    : palette.textSecondary);
            tvSub.setTextSize(11.8f);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(activity, 3);
            rInner.addView(tvSub, subLp);

            if (!sched.openingSourceUrl.isEmpty()) {
                MaterialButton btnHoursSrc = createCompactActionButton(
                        activity, "营业信息来源 ↗", accentTextColor(palette), palette.softPrimaryBg);
                LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hsLp.topMargin = dp(activity, 5);
                btnHoursSrc.setLayoutParams(hsLp);
                btnHoursSrc.setOnClickListener(v -> openExternalUrl(activity, sched.openingSourceUrl));
                rInner.addView(btnHoursSrc);
            }

            rowCard.addView(rInner);
            container.addView(rowCard);
        }

        // Unverified / alternative stops pool with checkboxes to re-run via include_unverified_names
        if (!pres.unverifiedAlternatives.isEmpty()) {
            MaterialCardView altCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 14);
            LinearLayout altInner = new LinearLayout(activity);
            altInner.setOrientation(LinearLayout.VERTICAL);
            altInner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

            TextView tvAltHead = new TextView(activity);
            tvAltHead.setText(PilgrimAssistantStore.BACKUP_UNKNOWN_SECTION_TITLE);
            tvAltHead.setTextColor(palette.textPrimary);
            tvAltHead.setTextSize(13f);
            tvAltHead.setTypeface(null, Typeface.BOLD);
            altInner.addView(tvAltHead);

            final List<CheckBox> boxes = new ArrayList<>();
            final List<String> names = new ArrayList<>();
            for (TourAgentModels.RoutePreviewResult.AlternativeStop alt : pres.unverifiedAlternatives) {
                CheckBox cb = new CheckBox(activity);
                cb.setText(alt.stop.name);
                cb.setTextColor(palette.textBody);
                cb.setTextSize(12.8f);
                cb.setChecked(checkedUnverifiedNames.contains(alt.stop.name));
                styleCheckBox(cb, palette);
                altInner.addView(cb);
                boxes.add(cb);
                names.add(alt.stop.name);
            }

            MaterialButton btnRerunWithUnverified = createSoftButton(
                    activity, palette, "纳入勾选备选机位并重新试排");
            LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rrLp.topMargin = dp(activity, 8);
            btnRerunWithUnverified.setLayoutParams(rrLp);
            btnRerunWithUnverified.setOnClickListener(v -> {
                checkedUnverifiedNames.clear();
                for (int i = 0; i < boxes.size(); i++) {
                    if (boxes.get(i).isChecked()) {
                        checkedUnverifiedNames.add(names.get(i));
                    }
                }
                if (checkedUnverifiedNames.isEmpty()) {
                    Toast.makeText(activity, "请先勾选至少 1 处已确认开放的机位", Toast.LENGTH_SHORT).show();
                    return;
                }
                UiMotionHelper.confirm(v);
                onRerunPreview.run();
            });
            altInner.addView(btnRerunWithUnverified);

            altCard.addView(altInner);
            container.addView(altCard);
        }
    }

    @Nullable
    private static PilgrimAssistantStore.WorkRouteDraft findMatchingLocalDraft(
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> list,
            @NonNull TourAgentModels.CloudDraft cloud
    ) {
        for (PilgrimAssistantStore.WorkRouteDraft local : list) {
            if (!cloud.id.isEmpty() && cloud.id.equals(local.cloudId)) {
                return local;
            }
        }
        for (PilgrimAssistantStore.WorkRouteDraft local : list) {
            if (!cloud.confirmedWork.isEmpty() && cloud.confirmedWork.equalsIgnoreCase(local.workName)) {
                return local;
            }
        }
        return null;
    }

    @Nullable
    private static PilgrimAssistantStore.CrossWorkMergeRecommendation findBestMergeRecommendation(
            @NonNull PilgrimAssistantStore.WorkRouteDraft active,
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            int remainingMinutes
    ) {
        PilgrimAssistantStore.CrossWorkMergeRecommendation bestNearby = null;
        PilgrimAssistantStore.WorkRouteDraft fallbackOther = null;
        for (PilgrimAssistantStore.WorkRouteDraft other : allDrafts) {
            if (other == null || other.draftKey.equals(active.draftKey)
                    || other.workName.equalsIgnoreCase(active.workName)
                    || other.activeStops.isEmpty()) {
                continue;
            }
            if (fallbackOther == null) {
                fallbackOther = other;
            }
            PilgrimAssistantStore.CrossWorkMergeRecommendation rec =
                    PilgrimAssistantStore.evaluateCrossWorkMerge(active, other, remainingMinutes);
            if (rec.worthMerging && (bestNearby == null || rec.transferMinutes < bestNearby.transferMinutes)) {
                bestNearby = rec;
            }
        }
        if (bestNearby != null) {
            return bestNearby;
        }
        if (fallbackOther != null && !active.activeStops.isEmpty()) {
            return new PilgrimAssistantStore.CrossWorkMergeRecommendation(
                    true,
                    active,
                    fallbackOther,
                    25,
                    "可从《" + active.workName + "》与《" + fallbackOther.workName + "》中勾选机位合并为新草稿，原草稿将独立保留。"
            );
        }
        return null;
    }

    private static View createCrossWorkMergeCard(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull PilgrimAssistantStore.CrossWorkMergeRecommendation rec,
            int remainingMinutes,
            @NonNull boolean[] expandedState,
            @Nullable TourAgentApiClient apiClient,
            @Nullable String authCred,
            @NonNull DraftConsumer onMergedCreated
    ) {
        MaterialCardView card = createTintedCard(
                activity,
                palette.surfaceElevated,
                palette.stroke,
                14
        );
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(activity, 12);
        card.setLayoutParams(cLp);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);

        // Compact 1-row collapsible trigger header
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 10));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("＋ 合并其他作品草稿");
        tvTitle.setTextColor(accentTextColor(palette));
        tvTitle.setTextSize(13f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        headerRow.addView(tvTitle);

        TextView tvSubHint = new TextView(activity);
        tvSubHint.setText(" · 《" + rec.draftB.workName + "》约" + rec.transferMinutes + "分");
        tvSubHint.setTextColor(palette.textSecondary);
        tvSubHint.setTextSize(11.8f);
        tvSubHint.setSingleLine(true);
        tvSubHint.setEllipsize(TextUtils.TruncateAt.END);
        headerRow.addView(tvSubHint, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView tvToggle = new TextView(activity);
        tvToggle.setText(expandedState[0] ? "收起 ▴" : "展开 ▾");
        tvToggle.setTextColor(accentTextColor(palette));
        tvToggle.setTextSize(12f);
        tvToggle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tgLp.setMarginStart(dp(activity, 8));
        headerRow.addView(tvToggle, tgLp);
        UiMotionHelper.attachSpringPress(headerRow);
        inner.addView(headerRow);

        LinearLayout pickerBox = new LinearLayout(activity);
        pickerBox.setOrientation(LinearLayout.VERTICAL);
        pickerBox.setPadding(dp(activity, 14), dp(activity, 2), dp(activity, 14), dp(activity, 12));
        pickerBox.setVisibility(expandedState[0] ? View.VISIBLE : View.GONE);

        View topDiv = new View(activity);
        topDiv.setBackgroundColor(withAlpha(palette.stroke, palette.isDark ? 115 : 145));
        LinearLayout.LayoutParams tdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
        tdLp.bottomMargin = dp(activity, 8);
        pickerBox.addView(topDiv, tdLp);

        TextView tvSummary = new TextView(activity);
        tvSummary.setText(rec.summary);
        tvSummary.setTextColor(palette.textSecondary);
        tvSummary.setTextSize(12.2f);
        tvSummary.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = dp(activity, 6);
        pickerBox.addView(tvSummary, sLp);

        final List<CheckBox> stopCheckBoxes = new ArrayList<>();
        final List<String> stopCheckboxNames = new ArrayList<>();

        addMergeWorkStopGroup(activity, palette, pickerBox, rec.draftA, stopCheckBoxes, stopCheckboxNames);
        addMergeWorkStopGroup(activity, palette, pickerBox, rec.draftB, stopCheckBoxes, stopCheckboxNames);

        final MaterialButton btnBuildMerge = createSoftButton(activity, palette, "生成合并试排路线");
        LinearLayout.LayoutParams bmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bmLp.topMargin = dp(activity, 8);
        btnBuildMerge.setLayoutParams(bmLp);
        btnBuildMerge.setOnClickListener(v -> {
            final Set<String> selectedNames = new LinkedHashSet<>();
            for (int i = 0; i < stopCheckBoxes.size(); i++) {
                if (stopCheckBoxes.get(i).isChecked()) {
                    selectedNames.add(stopCheckboxNames.get(i));
                }
            }
            if (selectedNames.isEmpty()) {
                UiMotionHelper.shakeError(pickerBox);
                Toast.makeText(activity, "请至少勾选 1 个需要合并的机位", Toast.LENGTH_SHORT).show();
                return;
            }
            UiMotionHelper.confirm(v);
            String mergeTitle = rec.draftA.workName + " × " + rec.draftB.workName + " 合并路线";
            List<TourAgentModels.DraftMergeSelection> cloudSelections =
                    PilgrimAssistantStore.buildCloudMergeSelections(rec.draftA, rec.draftB, selectedNames);

            if (apiClient != null && authCred != null && !authCred.trim().isEmpty() && !cloudSelections.isEmpty()) {
                btnBuildMerge.setEnabled(false);
                btnBuildMerge.setText("正在合并云端草稿…");
                apiClient.mergeDrafts(
                        authCred,
                        mergeTitle,
                        cloudSelections,
                        new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                            @Override
                            public void onSuccess(@NonNull TourAgentModels.CloudDraft mergedCloud) {
                                MAIN_HANDLER.post(() -> {
                                    if (isActivityUnavailable(activity)) return;
                                    btnBuildMerge.setEnabled(true);
                                    btnBuildMerge.setText("生成合并试排路线");
                                    PilgrimAssistantStore.WorkRouteDraft converted =
                                            PilgrimAssistantStore.WorkRouteDraft.fromCloudDraft(mergedCloud, null);
                                    onMergedCreated.accept(converted);
                                });
                            }

                            @Override
                            public void onFailure(@NonNull Exception error) {
                                MAIN_HANDLER.post(() -> {
                                    if (isActivityUnavailable(activity)) return;
                                    btnBuildMerge.setEnabled(true);
                                    btnBuildMerge.setText("生成合并试排路线");
                                    if (error instanceof TourAgentApiClient.SitesApiException
                                            && ((TourAgentApiClient.SitesApiException) error).isConflict()) {
                                        Toast.makeText(
                                                activity,
                                                "原草稿在云端已有新版本，请先同步最新草稿后再执行云端合并",
                                                Toast.LENGTH_LONG
                                        ).show();
                                        return;
                                    }
                                    // Graceful offline / unswitched fallback to local merge preserving originals
                                    PilgrimAssistantStore.WorkRouteDraft localMerged =
                                            PilgrimAssistantStore.buildMergedDraft(
                                                    rec.draftA, rec.draftB, selectedNames, remainingMinutes);
                                    onMergedCreated.accept(localMerged);
                                });
                            }
                        }
                );
                return;
            }

            PilgrimAssistantStore.WorkRouteDraft merged = PilgrimAssistantStore.buildMergedDraft(
                    rec.draftA,
                    rec.draftB,
                    selectedNames,
                    remainingMinutes
            );
            onMergedCreated.accept(merged);
        });
        pickerBox.addView(btnBuildMerge);
        inner.addView(pickerBox);

        headerRow.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            expandedState[0] = !expandedState[0];
            pickerBox.setVisibility(expandedState[0] ? View.VISIBLE : View.GONE);
            tvToggle.setText(expandedState[0] ? "收起 ▴" : "展开 ▾");
            if (expandedState[0]) {
                UiMotionHelper.softFadeSlideIn(pickerBox, dp(activity, 8));
            }
        });

        card.addView(inner);
        return card;
    }

    private static void addMergeWorkStopGroup(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull LinearLayout container,
            @NonNull PilgrimAssistantStore.WorkRouteDraft draft,
            @NonNull List<CheckBox> outBoxes,
            @NonNull List<String> outNames
    ) {
        TextView tvGroup = new TextView(context);
        tvGroup.setText("《" + draft.workName + "》机位");
        tvGroup.setTextColor(palette.textPrimary);
        tvGroup.setTextSize(12.5f);
        tvGroup.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gLp.topMargin = dp(context, 4);
        gLp.bottomMargin = dp(context, 2);
        container.addView(tvGroup, gLp);

        for (TourAgentModels.AgentStopItem stop : draft.activeStops) {
            CheckBox cb = new CheckBox(context);
            cb.setText(stop.name + "（" + buildStopTimingText(stop) + "）");
            cb.setTextColor(palette.textBody);
            cb.setTextSize(13f);
            cb.setChecked(true);
            styleCheckBox(cb, palette);
            container.addView(cb);
            outBoxes.add(cb);
            outNames.add(stop.name);
        }
    }

    private static View createEditableStopRow(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            int index,
            int totalCount,
            @NonNull String activeWorkName,
            @NonNull TourAgentModels.AgentStopItem stop,
            @NonNull Runnable onMoveUp,
            @NonNull Runnable onMoveDown,
            @NonNull Runnable onRemove
    ) {
        LinearLayout rowRoot = new LinearLayout(context);
        rowRoot.setOrientation(LinearLayout.VERTICAL);
        rowRoot.setPadding(dp(context, 14), dp(context, 10), dp(context, 12), dp(context, 9));

        // Line 1: soft-tinted index circle + stop name + optional closing-soon badge
        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvIndex = new TextView(context);
        tvIndex.setText(String.valueOf(index + 1));
        tvIndex.setTextColor(accentTextColor(palette));
        tvIndex.setTextSize(11.5f);
        tvIndex.setTypeface(null, Typeface.BOLD);
        tvIndex.setGravity(Gravity.CENTER);
        GradientDrawable idxBg = new GradientDrawable();
        idxBg.setShape(GradientDrawable.OVAL);
        idxBg.setColor(palette.softPrimaryBg);
        idxBg.setStroke(Math.max(1, dp(context, 1)), withAlpha(palette.primary, palette.isDark ? 120 : 80));
        tvIndex.setBackground(idxBg);
        LinearLayout.LayoutParams idxLp = new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22));
        idxLp.setMarginEnd(dp(context, 10));
        topRow.addView(tvIndex, idxLp);

        TextView tvName = new TextView(context);
        tvName.setText(stop.name);
        tvName.setTextColor(palette.textPrimary);
        tvName.setTextSize(14f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setSingleLine(true);
        tvName.setEllipsize(TextUtils.TruncateAt.END);
        topRow.addView(tvName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (PilgrimAssistantStore.HOURS_CLOSING_SOON.equals(stop.openHoursStatus)) {
            TextView tvClosing = createPillBadge(
                    context, "临近闭馆", amberTextColor(palette), amberBgColor(palette));
            LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clLp.setMarginStart(dp(context, 6));
            topRow.addView(tvClosing, clLp);
        }

        rowRoot.addView(topRow);

        // Line 2: compact walk/stay metadata on left + unobtrusive inline reorder/remove controls on right
        LinearLayout bottomRow = new LinearLayout(context);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(context, 3);
        brLp.setMarginStart(dp(context, 32));
        bottomRow.setLayoutParams(brLp);

        StringBuilder meta = new StringBuilder(buildCompactStopTimingText(stop));
        if (!stop.workName.isEmpty() && !stop.workName.equalsIgnoreCase(activeWorkName)) {
            meta.append(" · 《").append(stop.workName).append("》");
        }
        if (!stop.openHoursLabel.isEmpty()) {
            meta.append(" · ").append(stop.openHoursLabel);
        }
        TextView tvMeta = new TextView(context);
        tvMeta.setText(meta.toString());
        tvMeta.setTextColor(palette.textSecondary);
        tvMeta.setTextSize(11.5f);
        tvMeta.setSingleLine(true);
        tvMeta.setEllipsize(TextUtils.TruncateAt.END);
        bottomRow.addView(tvMeta, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        boolean canMoveUp = index > 0;
        TextView btnUp = createQuietStopControl(
                context,
                palette,
                "上移",
                canMoveUp,
                false
        );
        btnUp.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onMoveUp.run();
        });
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uLp.setMarginStart(dp(context, 6));
        bottomRow.addView(btnUp, uLp);

        boolean canMoveDown = index < totalCount - 1;
        TextView btnDown = createQuietStopControl(
                context,
                palette,
                "下移",
                canMoveDown,
                false
        );
        btnDown.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onMoveDown.run();
        });
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.setMarginStart(dp(context, 4));
        bottomRow.addView(btnDown, dLp);

        TextView btnRemove = createQuietStopControl(
                context,
                palette,
                "移除",
                true,
                true
        );
        btnRemove.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onRemove.run();
        });
        LinearLayout.LayoutParams rmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rmLp.setMarginStart(dp(context, 4));
        bottomRow.addView(btnRemove, rmLp);

        rowRoot.addView(bottomRow);
        return rowRoot;
    }

    @NonNull
    private static TextView createQuietStopControl(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label,
            boolean enabled,
            boolean isDanger
    ) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setEnabled(enabled);
        tv.setClickable(enabled);
        tv.setTextSize(11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(dp(context, 26));
        tv.setPadding(dp(context, 7), dp(context, 3), dp(context, 7), dp(context, 3));
        int textColor;
        int bgColor;
        if (!enabled) {
            textColor = palette.disabledText;
            bgColor = Color.TRANSPARENT;
        } else if (isDanger) {
            textColor = dangerTextColor(palette);
            bgColor = dangerBgColor(palette);
        } else {
            textColor = accentTextColor(palette);
            bgColor = palette.surfaceElevated;
        }
        tv.setTextColor(textColor);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 8));
        bg.setColor(bgColor);
        if (enabled && !isDanger) {
            bg.setStroke(Math.max(1, dp(context, 1)), withAlpha(palette.stroke, palette.isDark ? 160 : 185));
        }
        tv.setBackground(bg);
        if (enabled) {
            UiMotionHelper.attachSpringPress(tv);
        }
        return tv;
    }

    @NonNull
    private static TextView createInlineStripPill(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label,
            boolean softTinted
    ) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(accentTextColor(palette));
        tv.setTextSize(11.8f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight(dp(context, 30));
        tv.setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 99));
        bg.setColor(softTinted ? palette.softPrimaryBg : palette.surface);
        bg.setStroke(
                Math.max(1, dp(context, 1)),
                softTinted
                        ? withAlpha(palette.primary, palette.isDark ? 125 : 90)
                        : palette.stroke
        );
        tv.setBackground(bg);
        UiMotionHelper.attachSpringPress(tv);
        return tv;
    }

    @NonNull
    private static TextView createCompactSelectorLabel(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label
    ) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(palette.textSecondary);
        tv.setTextSize(12.2f);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    @NonNull
    private static String buildCompactStopTimingText(@NonNull TourAgentModels.AgentStopItem stop) {
        int walk = stop.walkMinutes != null && stop.walkMinutes > 0 ? stop.walkMinutes : 12;
        int stay = stop.stayMinutes > 0 ? stop.stayMinutes : 20;
        return "步行" + walk + "分 · 停留" + stay + "分";
    }

    // =========================================================================
    // 4. Formal Travel Plan Prepare & Confirm + Reorder Diff Sheet
    // =========================================================================

    /**
     * Reusable Reorder Diff view rendering clear 调整前 (previousOrder) → 调整后 (proposedOrder) lists.
     */
    @NonNull
    public static View createReorderDiffCardView(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull List<TourAgentModels.OrderedStopRef> previousOrder,
            @NonNull List<TourAgentModels.OrderedStopRef> proposedOrder
    ) {
        MaterialCardView diffCard = createTintedCard(context, palette.surfaceElevated, palette.stroke, 14);
        diffCard.setTag(TAG_PREPARE_REORDER_DIFF_CARD);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(context, 6);
        dLp.bottomMargin = dp(context, 8);
        diffCard.setLayoutParams(dLp);

        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(context, 13), dp(context, 11), dp(context, 13), dp(context, 11));

        TextView tvBeforeLabel = new TextView(context);
        tvBeforeLabel.setText("调整前");
        tvBeforeLabel.setTextColor(palette.textSecondary);
        tvBeforeLabel.setTextSize(12f);
        tvBeforeLabel.setTypeface(null, Typeface.BOLD);
        inner.addView(tvBeforeLabel);

        TextView tvBeforeChain = new TextView(context);
        tvBeforeChain.setText(PilgrimAssistantStore.formatOrderedStopChain(previousOrder));
        tvBeforeChain.setTextColor(palette.textBody);
        tvBeforeChain.setTextSize(13f);
        tvBeforeChain.setLineSpacing(dp(context, 3), 1f);
        LinearLayout.LayoutParams bcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bcLp.topMargin = dp(context, 3);
        bcLp.bottomMargin = dp(context, 8);
        inner.addView(tvBeforeChain, bcLp);

        TextView tvAfterLabel = new TextView(context);
        tvAfterLabel.setText("调整后");
        tvAfterLabel.setTextColor(palette.primary);
        tvAfterLabel.setTextSize(12f);
        tvAfterLabel.setTypeface(null, Typeface.BOLD);
        inner.addView(tvAfterLabel);

        TextView tvAfterChain = new TextView(context);
        tvAfterChain.setText(PilgrimAssistantStore.formatOrderedStopChain(proposedOrder));
        tvAfterChain.setTextColor(palette.textPrimary);
        tvAfterChain.setTextSize(13.5f);
        tvAfterChain.setTypeface(null, Typeface.BOLD);
        tvAfterChain.setLineSpacing(dp(context, 3), 1f);
        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        acLp.topMargin = dp(context, 3);
        inner.addView(tvAfterChain, acLp);

        diffCard.addView(inner);
        return diffCard;
    }

    /**
     * Opens a formal travel plan prepare & confirm sheet supporting:
     * - New travel plan creation (target_plan_id = 0, plan_name + destination_name)
     * - Appending/merging into existing travel plan (target_plan_id > 0)
     * - Cloud draft source (draft_id + draft_revision) OR stop items source
     * - Automatic re-prepare whenever target plan changes or 409 conflict occurs
     * - Graceful fallback to legacy confirmAction when unswitched legacy server returns 404 on /actions/prepare
     */
    public static void showActionPrepareConfirmSheet(
            @NonNull AppCompatActivity activity,
            @NonNull TourAgentApiClient apiClient,
            @Nullable String authCred,
            @Nullable PilgrimAssistantStore.WorkRouteDraft sourceDraft,
            @NonNull List<TourAgentModels.AgentStopItem> fallbackItems,
            int initialTargetPlanId,
            @Nullable String initialTargetPlanName,
            @Nullable String defaultDestinationName,
            @NonNull ActionConfirmedCallback callback
    ) {
        if (isActivityUnavailable(activity)) return;
        if (authCred == null || authCred.trim().isEmpty()) {
            Toast.makeText(activity, "请先登录账号后再写入正式待出行计划", Toast.LENGTH_SHORT).show();
            activity.startActivity(new Intent(activity, AccountActivity.class));
            return;
        }

        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createStyledSheetRoot(
                activity,
                palette,
                "写入正式待出行计划预览",
                "先核对目标行程与站点变更，确认后才会正式写入"
        );
        final LinearLayout body = AppThemeStyler.createSheetScrollContainer(activity, root);

        final int[] targetPlanIdRef = {Math.max(0, initialTargetPlanId)};
        final String[] targetPlanTitleRef = {sanitizeExistingPlanTitle(initialTargetPlanName)};
        final int[] lastExistingPlanIdRef = {Math.max(0, initialTargetPlanId)};
        final String[] lastExistingPlanTitleRef = {sanitizeExistingPlanTitle(initialTargetPlanName)};
        final String[] cloudDraftIdRef = {sourceDraft != null && sourceDraft.isCloudSynced() ? sourceDraft.cloudId : ""};
        final int[] cloudDraftRevRef = {sourceDraft != null && sourceDraft.isCloudSynced() ? sourceDraft.cloudRevision : 0};
        final TourAgentModels.ActionPrepareResult[] preparedRef = {null};
        final boolean[] legacyPrepareFallback = {false};
        final boolean[] existingPlanPrepareFailed = {false};
        final boolean[] newPlanFieldsDirty = {false};
        final boolean[] pendingConfirmAfterPrepare = {false};
        final String[] preparedPlanNameRef = {""};
        final String[] preparedDestNameRef = {""};
        final String[] statusBannerMsg = {"正在生成写入预览…"};

        final String initialNewName = sanitizePlanTitleForCreate(initialTargetPlanName, sourceDraft, fallbackItems);
        final String initialDest = resolveDefaultDestination(defaultDestinationName, sourceDraft, fallbackItems);

        final EditText etNewPlanName = createStyledInput(activity, palette, "新建行程名称", initialNewName);
        final EditText etNewDestName = createStyledInput(activity, palette, "目的地名称", initialDest);

        final TextView tvNewPlanFormError = new TextView(activity);
        tvNewPlanFormError.setTextColor(dangerTextColor(palette));
        tvNewPlanFormError.setTextSize(12f);
        tvNewPlanFormError.setVisibility(View.GONE);

        final MaterialButton btnConfirm = new MaterialButton(activity);
        btnConfirm.setText("确认写入正式行程");
        btnConfirm.setAllCaps(false);
        btnConfirm.setTextSize(14.5f);
        btnConfirm.setTypeface(null, Typeface.BOLD);
        btnConfirm.setCornerRadius(dp(activity, 16));
        btnConfirm.setInsetTop(0);
        btnConfirm.setInsetBottom(0);
        btnConfirm.setMinHeight(dp(activity, 48));
        btnConfirm.setMinimumHeight(dp(activity, 48));
        AppThemeStyler.stylePrimaryFilledButton(btnConfirm, palette);
        UiMotionHelper.attachSpringPress(btnConfirm);
        btnConfirm.setTag(TAG_PREPARE_CONFIRM_BUTTON);
        btnConfirm.setContentDescription(TAG_PREPARE_CONFIRM_BUTTON);
        LinearLayout.LayoutParams cfLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cfLp.topMargin = dp(activity, 10);
        btnConfirm.setLayoutParams(cfLp);
        root.addView(btnConfirm);

        final Runnable[] renderSheet = new Runnable[1];
        final Runnable[] runPrepare = new Runnable[1];
        final Runnable[] executeConfirmPrepared = new Runnable[1];

        TextWatcher newPlanWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (tvNewPlanFormError.getVisibility() == View.VISIBLE) {
                    tvNewPlanFormError.setVisibility(View.GONE);
                }
                if (targetPlanIdRef[0] == 0) {
                    String curName = readTrimmed(etNewPlanName);
                    String curDest = readTrimmed(etNewDestName);
                    newPlanFieldsDirty[0] = preparedRef[0] == null
                            || !curName.equals(preparedPlanNameRef[0])
                            || !curDest.equals(preparedDestNameRef[0]);
                    boolean canSubmitNew = !curName.isEmpty() && !curDest.isEmpty();
                    if (newPlanFieldsDirty[0] && canSubmitNew) {
                        btnConfirm.setEnabled(true);
                    }
                }
            }
        };
        etNewPlanName.addTextChangedListener(newPlanWatcher);
        etNewDestName.addTextChangedListener(newPlanWatcher);

        final Runnable switchToCreateNewMode = () -> {
            if (targetPlanIdRef[0] > 0) {
                lastExistingPlanIdRef[0] = targetPlanIdRef[0];
                lastExistingPlanTitleRef[0] = targetPlanTitleRef[0];
            }
            targetPlanIdRef[0] = 0;
            targetPlanTitleRef[0] = "";
            existingPlanPrepareFailed[0] = false;
            String cleanedDraftTitle = sanitizePlanTitleForCreate(
                    lastExistingPlanTitleRef[0], sourceDraft, fallbackItems);
            if (readTrimmed(etNewPlanName).isEmpty()
                    || readTrimmed(etNewPlanName).contains("建议更名")) {
                etNewPlanName.setText(cleanedDraftTitle);
                etNewPlanName.setSelection(cleanedDraftTitle.length());
            }
            if (readTrimmed(etNewDestName).isEmpty()) {
                etNewDestName.setText(initialDest);
                etNewDestName.setSelection(initialDest.length());
            }
            runPrepare[0].run();
        };

        executeConfirmPrepared[0] = () -> {
            TourAgentModels.ActionPrepareResult prep = preparedRef[0];
            if (prep == null || prep.proposalId.isEmpty()) {
                runPrepare[0].run();
                return;
            }
            btnConfirm.setEnabled(false);
            btnConfirm.setText("正在确认写入…");
            apiClient.confirmPreparedAction(
                    authCred,
                    prep.proposalId,
                    prep.targetPlanId,
                    prep.proposalHash,
                    new TourAgentApiClient.ApiCallback<TourAgentModels.ActionConfirmReceipt>() {
                        @Override
                        public void onSuccess(@NonNull TourAgentModels.ActionConfirmReceipt receipt) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity)) return;
                                dialog.dismiss();
                                callback.onConfirmed(receipt.toLegacyConfirmResult());
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                btnConfirm.setText("确认写入正式行程");
                                if (error instanceof TourAgentApiClient.SitesApiException) {
                                    TourAgentApiClient.SitesApiException ex = (TourAgentApiClient.SitesApiException) error;
                                    if (ex.isAuthRequired()) {
                                        Toast.makeText(activity, "登录状态已失效，请先登录账号", Toast.LENGTH_SHORT).show();
                                        dialog.dismiss();
                                        activity.startActivity(new Intent(activity, AccountActivity.class));
                                        return;
                                    }
                                    if (ex.isConflict()) {
                                        Toast.makeText(
                                                activity,
                                                "预览已过期或目标行程已变化，已为你重新生成最新预览，请核对后再确认",
                                                Toast.LENGTH_LONG
                                        ).show();
                                        runPrepare[0].run();
                                        return;
                                    }
                                }
                                btnConfirm.setEnabled(true);
                                Toast.makeText(
                                        activity,
                                        PilgrimAssistantStore.formatFriendlySitesError(error, "确认写入未成功，请稍后重试"),
                                        Toast.LENGTH_LONG
                                ).show();
                            });
                        }
                    }
            );
        };

        runPrepare[0] = () -> {
            preparedRef[0] = null;
            legacyPrepareFallback[0] = false;
            existingPlanPrepareFailed[0] = false;
            statusBannerMsg[0] = "正在向服务端生成写入预览…";
            btnConfirm.setEnabled(false);
            if (!pendingConfirmAfterPrepare[0]) {
                btnConfirm.setText("确认写入正式行程");
            }
            if (renderSheet[0] != null) renderSheet[0].run();

            final int targetId = targetPlanIdRef[0];
            final String newPlanName = readTrimmed(etNewPlanName).isEmpty() ? initialNewName : readTrimmed(etNewPlanName);
            final String newDestName = readTrimmed(etNewDestName).isEmpty() ? initialDest : readTrimmed(etNewDestName);
            final boolean useDraft = !cloudDraftIdRef[0].isEmpty() && cloudDraftRevRef[0] > 0;

            TourAgentApiClient.ApiCallback<TourAgentModels.ActionPrepareResult> prepCb =
                    new TourAgentApiClient.ApiCallback<TourAgentModels.ActionPrepareResult>() {
                        @Override
                        public void onSuccess(@NonNull TourAgentModels.ActionPrepareResult result) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                preparedRef[0] = result;
                                existingPlanPrepareFailed[0] = false;
                                if (targetId == 0) {
                                    preparedPlanNameRef[0] = newPlanName;
                                    preparedDestNameRef[0] = newDestName;
                                    newPlanFieldsDirty[0] = false;
                                }
                                statusBannerMsg[0] = "";
                                btnConfirm.setEnabled(true);
                                if (pendingConfirmAfterPrepare[0]) {
                                    pendingConfirmAfterPrepare[0] = false;
                                    renderSheet[0].run();
                                    executeConfirmPrepared[0].run();
                                    return;
                                }
                                btnConfirm.setText("确认写入正式行程");
                                renderSheet[0].run();
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                pendingConfirmAfterPrepare[0] = false;
                                btnConfirm.setText("确认写入正式行程");
                                if (PilgrimAssistantStore.isRouteMissingOnLegacyServer(error) && targetId > 0) {
                                    legacyPrepareFallback[0] = true;
                                    statusBannerMsg[0] = "当前服务端使用兼容确认通道：核对下方 "
                                            + fallbackItems.size() + " 处站点后即可确认加入行程。";
                                    btnConfirm.setEnabled(!fallbackItems.isEmpty());
                                    renderSheet[0].run();
                                    return;
                                }
                                if (error instanceof TourAgentApiClient.SitesApiException
                                        && ((TourAgentApiClient.SitesApiException) error).isAuthRequired()) {
                                    Toast.makeText(activity, "登录状态已过期，请重新登录", Toast.LENGTH_SHORT).show();
                                    dialog.dismiss();
                                    activity.startActivity(new Intent(activity, AccountActivity.class));
                                    return;
                                }
                                if (error instanceof TourAgentApiClient.SitesApiException
                                        && ((TourAgentApiClient.SitesApiException) error).isConflict()
                                        && useDraft) {
                                    // Draft revision changed on server -> fetch latest draft revision & re-prepare
                                    apiClient.getDraft(authCred, cloudDraftIdRef[0], new TourAgentApiClient.ApiCallback<TourAgentModels.CloudDraft>() {
                                        @Override
                                        public void onSuccess(@NonNull TourAgentModels.CloudDraft latest) {
                                            MAIN_HANDLER.post(() -> {
                                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                                cloudDraftRevRef[0] = latest.revision;
                                                Toast.makeText(activity, "草稿版本已刷新，正在重新生成行程预览", Toast.LENGTH_SHORT).show();
                                                runPrepare[0].run();
                                            });
                                        }

                                        @Override
                                        public void onFailure(@NonNull Exception ignored) {
                                            MAIN_HANDLER.post(() -> {
                                                statusBannerMsg[0] = PilgrimAssistantStore.formatFriendlySitesError(
                                                        error, "草稿版本已变化，请先刷新草稿后重试");
                                                renderSheet[0].run();
                                            });
                                        }
                                    });
                                    return;
                                }
                                if (error instanceof TourAgentApiClient.SitesApiException
                                        && ((TourAgentApiClient.SitesApiException) error).isNotFoundOrForbidden()
                                        && useDraft
                                        && !fallbackItems.isEmpty()
                                        && (((TourAgentApiClient.SitesApiException) error).serverMessage.contains("草稿")
                                        || targetId == 0)) {
                                    // Cloud draft missing on server -> seamlessly fall back to stop items payload
                                    cloudDraftIdRef[0] = "";
                                    cloudDraftRevRef[0] = 0;
                                    runPrepare[0].run();
                                    return;
                                }
                                if (targetId > 0) {
                                    existingPlanPrepareFailed[0] = true;
                                }
                                statusBannerMsg[0] = PilgrimAssistantStore.formatFriendlySitesError(
                                        error, "暂时无法生成写入预览，请切换目标行程或改为新建计划");
                                renderSheet[0].run();
                            });
                        }
                    };

            if (targetId == 0) {
                if (useDraft) {
                    apiClient.prepareCreatePlanFromDraftAction(
                            authCred, newPlanName, newDestName, cloudDraftIdRef[0], cloudDraftRevRef[0], prepCb);
                } else {
                    apiClient.prepareCreatePlanAction(
                            authCred, newPlanName, newDestName, fallbackItems, prepCb);
                }
            } else {
                if (useDraft) {
                    apiClient.prepareAppendDraftAction(
                            authCred, targetId, cloudDraftIdRef[0], cloudDraftRevRef[0], prepCb);
                } else {
                    apiClient.prepareAppendStopsAction(
                            authCred, targetId, fallbackItems, prepCb);
                }
            }
        };

        renderSheet[0] = () -> {
            body.removeAllViews();

            final boolean isCreateNew = targetPlanIdRef[0] == 0;

            // Prominent 2-option soft-chip mode switcher right at the top: 写入已有行程 vs ＋ 新建待出行计划
            LinearLayout modeRow = new LinearLayout(activity);
            modeRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mrLp.bottomMargin = dp(activity, 10);
            modeRow.setLayoutParams(mrLp);

            TextView chipExisting = createTogglePill(activity, palette, "写入已有行程", !isCreateNew);
            LinearLayout.LayoutParams ceLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ceLp.setMarginEnd(dp(activity, 8));
            chipExisting.setLayoutParams(ceLp);
            chipExisting.setOnClickListener(v -> {
                if (!isCreateNew) return;
                UiMotionHelper.tick(v);
                if (lastExistingPlanIdRef[0] > 0) {
                    targetPlanIdRef[0] = lastExistingPlanIdRef[0];
                    targetPlanTitleRef[0] = lastExistingPlanTitleRef[0];
                    runPrepare[0].run();
                } else {
                    pickTargetTravelPlanIncludingCreateNew(
                            activity,
                            authCred,
                            0,
                            (chosenId, chosenTitle) -> {
                                targetPlanIdRef[0] = chosenId;
                                targetPlanTitleRef[0] = sanitizeExistingPlanTitle(chosenTitle);
                                if (chosenId > 0) {
                                    lastExistingPlanIdRef[0] = chosenId;
                                    lastExistingPlanTitleRef[0] = targetPlanTitleRef[0];
                                }
                                runPrepare[0].run();
                            }
                    );
                }
            });

            TextView chipCreateNew = createTogglePill(activity, palette, "＋ 新建待出行计划", isCreateNew);
            chipCreateNew.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            chipCreateNew.setOnClickListener(v -> {
                if (isCreateNew) return;
                UiMotionHelper.tick(v);
                switchToCreateNewMode.run();
            });

            modeRow.addView(chipExisting);
            modeRow.addView(chipCreateNew);
            body.addView(modeRow);

            // Target plan details card
            MaterialCardView planCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 16);
            LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pcLp.bottomMargin = dp(activity, 12);
            planCard.setLayoutParams(pcLp);

            LinearLayout pInner = new LinearLayout(activity);
            pInner.setOrientation(LinearLayout.VERTICAL);
            pInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));

            if (!isCreateNew) {
                LinearLayout pTop = new LinearLayout(activity);
                pTop.setOrientation(LinearLayout.HORIZONTAL);
                pTop.setGravity(Gravity.CENTER_VERTICAL);

                String currentPlanDesc = "已有行程："
                        + (targetPlanTitleRef[0].isEmpty() ? ("#" + targetPlanIdRef[0]) : targetPlanTitleRef[0]);
                TextView tvTargetPlan = new TextView(activity);
                tvTargetPlan.setText(currentPlanDesc);
                tvTargetPlan.setTextColor(palette.textPrimary);
                tvTargetPlan.setTextSize(14f);
                tvTargetPlan.setTypeface(null, Typeface.BOLD);
                pTop.addView(tvTargetPlan, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView btnSwitchTarget = createInlineStripPill(activity, palette, "切换目标行程", true);
                btnSwitchTarget.setTag(TAG_PREPARE_SWITCH_PLAN_BUTTON);
                btnSwitchTarget.setContentDescription(TAG_PREPARE_SWITCH_PLAN_BUTTON);
                LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                stLp.setMarginStart(dp(activity, 8));
                btnSwitchTarget.setLayoutParams(stLp);
                btnSwitchTarget.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    pickTargetTravelPlanIncludingCreateNew(
                            activity,
                            authCred,
                            targetPlanIdRef[0],
                            (chosenId, chosenTitle) -> {
                                if (chosenId == 0) {
                                    switchToCreateNewMode.run();
                                } else {
                                    targetPlanIdRef[0] = chosenId;
                                    targetPlanTitleRef[0] = sanitizeExistingPlanTitle(chosenTitle);
                                    lastExistingPlanIdRef[0] = chosenId;
                                    lastExistingPlanTitleRef[0] = targetPlanTitleRef[0];
                                    runPrepare[0].run();
                                }
                            }
                    );
                });
                pTop.addView(btnSwitchTarget);
                pInner.addView(pTop);
            } else {
                TextView tvNewHeader = new TextView(activity);
                tvNewHeader.setText("将创建全新的云端待出行计划并写入下方机位");
                tvNewHeader.setTextColor(palette.textSecondary);
                tvNewHeader.setTextSize(12.2f);
                pInner.addView(tvNewHeader);

                if (etNewPlanName.getParent() instanceof ViewGroup) {
                    ((ViewGroup) etNewPlanName.getParent()).removeView(etNewPlanName);
                }
                if (etNewDestName.getParent() instanceof ViewGroup) {
                    ((ViewGroup) etNewDestName.getParent()).removeView(etNewDestName);
                }
                if (tvNewPlanFormError.getParent() instanceof ViewGroup) {
                    ((ViewGroup) tvNewPlanFormError.getParent()).removeView(tvNewPlanFormError);
                }

                LinearLayout.LayoutParams f1 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                f1.topMargin = dp(activity, 10);
                pInner.addView(createFieldLabel(activity, palette, "新建行程名称"), f1);
                LinearLayout.LayoutParams e1 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                e1.topMargin = dp(activity, 4);
                pInner.addView(etNewPlanName, e1);

                LinearLayout.LayoutParams f2 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                f2.topMargin = dp(activity, 8);
                pInner.addView(createFieldLabel(activity, palette, "目的地"), f2);
                LinearLayout.LayoutParams e2 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                e2.topMargin = dp(activity, 4);
                pInner.addView(etNewDestName, e2);

                LinearLayout.LayoutParams errLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                errLp.topMargin = dp(activity, 6);
                pInner.addView(tvNewPlanFormError, errLp);

                MaterialButton btnRefreshNewPrep = createSoftButton(activity, palette, "按新名称刷新写入预览");
                LinearLayout.LayoutParams rnLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rnLp.topMargin = dp(activity, 8);
                btnRefreshNewPrep.setLayoutParams(rnLp);
                btnRefreshNewPrep.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    if (readTrimmed(etNewPlanName).isEmpty()) {
                        tvNewPlanFormError.setText("请填写新建行程名称");
                        tvNewPlanFormError.setVisibility(View.VISIBLE);
                        UiMotionHelper.shakeError(etNewPlanName);
                        return;
                    }
                    if (readTrimmed(etNewDestName).isEmpty()) {
                        tvNewPlanFormError.setText("请填写目的地名称");
                        tvNewPlanFormError.setVisibility(View.VISIBLE);
                        UiMotionHelper.shakeError(etNewDestName);
                        return;
                    }
                    runPrepare[0].run();
                });
                pInner.addView(btnRefreshNewPrep);
            }

            planCard.addView(pInner);
            body.addView(planCard);

            // Actionable inline recovery card when actions/prepare rejects an existing target plan
            if (existingPlanPrepareFailed[0] && !isCreateNew) {
                MaterialCardView recoveryCard = createTintedCard(
                        activity,
                        amberBgColor(palette),
                        amberStrokeColor(palette),
                        16
                );
                LinearLayout.LayoutParams rcLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rcLp.bottomMargin = dp(activity, 12);
                recoveryCard.setLayoutParams(rcLp);

                LinearLayout rInner = new LinearLayout(activity);
                rInner.setOrientation(LinearLayout.VERTICAL);
                rInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));

                TextView tvRecTitle = new TextView(activity);
                tvRecTitle.setText("无法写入当前选中的已有行程");
                tvRecTitle.setTextColor(amberTextColor(palette));
                tvRecTitle.setTextSize(13.5f);
                tvRecTitle.setTypeface(null, Typeface.BOLD);
                rInner.addView(tvRecTitle);

                TextView tvRecBody = new TextView(activity);
                String reason = statusBannerMsg[0].isEmpty()
                        ? "目标行程不存在、状态非「待出发」，或未绑定当前登录账号。"
                        : statusBannerMsg[0] + "（该行程可能不是「待出发」状态、未绑定当前账号或已删除）。";
                tvRecBody.setText(reason + "你可以直接新建一份待出行计划并写入本次站点。");
                tvRecBody.setTextColor(amberBodyColor(palette));
                tvRecBody.setTextSize(12.4f);
                tvRecBody.setLineSpacing(dp(activity, 3), 1f);
                LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rbLp.topMargin = dp(activity, 5);
                rInner.addView(tvRecBody, rbLp);

                MaterialButton btnSwitchCreate = new MaterialButton(activity);
                btnSwitchCreate.setText("改为新建待出行计划并写入");
                btnSwitchCreate.setAllCaps(false);
                btnSwitchCreate.setTextSize(13.8f);
                btnSwitchCreate.setTypeface(null, Typeface.BOLD);
                btnSwitchCreate.setCornerRadius(dp(activity, 14));
                btnSwitchCreate.setInsetTop(0);
                btnSwitchCreate.setInsetBottom(0);
                btnSwitchCreate.setMinHeight(dp(activity, 44));
                btnSwitchCreate.setMinimumHeight(dp(activity, 44));
                AppThemeStyler.stylePrimaryFilledButton(btnSwitchCreate, palette);
                UiMotionHelper.attachSpringPress(btnSwitchCreate);
                LinearLayout.LayoutParams scBtnLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                scBtnLp.topMargin = dp(activity, 10);
                btnSwitchCreate.setLayoutParams(scBtnLp);
                btnSwitchCreate.setOnClickListener(v -> {
                    UiMotionHelper.confirm(v);
                    switchToCreateNewMode.run();
                });
                rInner.addView(btnSwitchCreate);

                recoveryCard.addView(rInner);
                body.addView(recoveryCard);
            } else if (!statusBannerMsg[0].isEmpty()) {
                body.addView(createInfoBanner(activity, palette, statusBannerMsg[0]));
            }

            TourAgentModels.ActionPrepareResult prep = preparedRef[0];
            if (prep != null) {
                PilgrimAssistantStore.ReorderDiffPresentation diffPres =
                        PilgrimAssistantStore.presentActionPrepare(prep);

                MaterialCardView summaryCard = createTintedCard(
                        activity, emeraldBgColor(palette), emeraldStrokeColor(palette), 14);
                LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                scLp.bottomMargin = dp(activity, 10);
                summaryCard.setLayoutParams(scLp);
                TextView tvSum = new TextView(activity);
                tvSum.setText(diffPres.countsSummary);
                tvSum.setTextColor(emeraldTextColor(palette));
                tvSum.setTextSize(13.2f);
                tvSum.setTypeface(null, Typeface.BOLD);
                tvSum.setPadding(dp(activity, 13), dp(activity, 11), dp(activity, 13), dp(activity, 11));
                summaryCard.addView(tvSum);
                body.addView(summaryCard);

                if (diffPres.hasReorderDiff) {
                    body.addView(createReorderDiffCardView(
                            activity, palette, prep.previousOrder, prep.proposedOrder));
                }

                List<TourAgentModels.AgentStopItem> stopsToList = !prep.items.isEmpty() ? prep.items : fallbackItems;
                for (int i = 0; i < stopsToList.size(); i++) {
                    TourAgentModels.AgentStopItem item = stopsToList.get(i);
                    MaterialCardView itemCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 12);
                    LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    icLp.bottomMargin = dp(activity, 6);
                    itemCard.setLayoutParams(icLp);
                    TextView tvItem = new TextView(activity);
                    tvItem.setText((i + 1) + ". " + item.name + (item.address.isEmpty() ? "" : " · " + item.address));
                    tvItem.setTextColor(palette.textPrimary);
                    tvItem.setTextSize(13.5f);
                    tvItem.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
                    itemCard.addView(tvItem);
                    body.addView(itemCard);
                }
            }
        };

        btnConfirm.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            if (legacyPrepareFallback[0] && targetPlanIdRef[0] > 0) {
                btnConfirm.setEnabled(false);
                btnConfirm.setText("正在确认写入…");
                TourAgentModels.AgentCard legacyCard = new TourAgentModels.AgentCard(
                        "action_proposal",
                        "legacy_prep_" + System.currentTimeMillis(),
                        "",
                        TourAgentModels.computeProposalHash(targetPlanIdRef[0], fallbackItems),
                        "travel_plan_add_stops",
                        "行程更新提案",
                        "",
                        "pending_confirmation",
                        targetPlanIdRef[0],
                        targetPlanTitleRef[0],
                        false,
                        "确认写入正式行程",
                        "暂不写入",
                        null,
                        null,
                        fallbackItems,
                        "",
                        ""
                );
                apiClient.confirmAction(legacyCard, targetPlanIdRef[0], targetPlanTitleRef[0], authCred, new TourAgentApiClient.ConfirmCallback() {
                    @Override
                    public void onSuccess(@NonNull TourAgentModels.AgentActionConfirmResult result) {
                        MAIN_HANDLER.post(() -> {
                            if (isActivityUnavailable(activity)) return;
                            dialog.dismiss();
                            callback.onConfirmed(result);
                        });
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        MAIN_HANDLER.post(() -> {
                            if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                            btnConfirm.setEnabled(true);
                            btnConfirm.setText("确认写入正式行程");
                            Toast.makeText(
                                    activity,
                                    PilgrimAssistantStore.formatFriendlySitesError(error, "写入行程未成功，请稍后重试"),
                                    Toast.LENGTH_LONG
                            ).show();
                        });
                    }
                });
                return;
            }

            if (targetPlanIdRef[0] == 0) {
                String enteredName = readTrimmed(etNewPlanName);
                String enteredDest = readTrimmed(etNewDestName);
                if (enteredName.isEmpty()) {
                    tvNewPlanFormError.setText("请填写新建行程名称");
                    tvNewPlanFormError.setVisibility(View.VISIBLE);
                    UiMotionHelper.shakeError(etNewPlanName);
                    return;
                }
                if (enteredDest.isEmpty()) {
                    tvNewPlanFormError.setText("请填写目的地名称");
                    tvNewPlanFormError.setVisibility(View.VISIBLE);
                    UiMotionHelper.shakeError(etNewDestName);
                    return;
                }
                boolean needsFreshPrep = preparedRef[0] == null
                        || preparedRef[0].proposalId.isEmpty()
                        || newPlanFieldsDirty[0]
                        || !enteredName.equals(preparedPlanNameRef[0])
                        || !enteredDest.equals(preparedDestNameRef[0]);
                if (needsFreshPrep) {
                    pendingConfirmAfterPrepare[0] = true;
                    btnConfirm.setEnabled(false);
                    btnConfirm.setText("正在按新名称确认写入…");
                    runPrepare[0].run();
                    return;
                }
            }

            executeConfirmPrepared[0].run();
        });

        runPrepare[0].run();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    /**
     * Opens a sheet to reorder stops of an existing formal Travel Plan via
     * action_type:"travel_plan_reorder_stops", showing 调整前 (previousOrder) → 调整后 (proposedOrder)
     * before confirming via /actions/{proposal_id}/confirm.
     */
    public static void showPlanReorderPrepareSheet(
            @NonNull AppCompatActivity activity,
            @NonNull TourAgentApiClient apiClient,
            @Nullable String authCred,
            int targetPlanId,
            @Nullable String targetPlanTitle,
            @NonNull ActionConfirmedCallback callback
    ) {
        if (isActivityUnavailable(activity)) return;
        if (authCred == null || authCred.trim().isEmpty()) {
            Toast.makeText(activity, "请先登录账号后再调整正式行程顺序", Toast.LENGTH_SHORT).show();
            activity.startActivity(new Intent(activity, AccountActivity.class));
            return;
        }
        if (targetPlanId <= 0) {
            Toast.makeText(activity, "请先选择一个待出行计划", Toast.LENGTH_SHORT).show();
            return;
        }

        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final String cleanTitle = TourAgentModels.safeText(targetPlanTitle);
        final LinearLayout root = createStyledSheetRoot(
                activity,
                palette,
                "调整行程站点顺序",
                (cleanTitle.isEmpty() ? ("行程 #" + targetPlanId) : cleanTitle) + " · 预览变化后确认生效"
        );
        final LinearLayout body = AppThemeStyler.createSheetScrollContainer(activity, root);

        final List<TourAgentModels.OrderedStopRef> workingStops = new ArrayList<>();
        final TourAgentModels.ActionPrepareResult[] preparedReorder = {null};
        final String[] bannerText = {"正在读取行程站点顺序…"};

        final MaterialButton btnAction = createPrimaryButton(activity, palette, "生成顺序变更预览");
        LinearLayout.LayoutParams baLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        baLp.topMargin = dp(activity, 10);
        btnAction.setLayoutParams(baLp);
        btnAction.setEnabled(false);
        applyPrimaryButtonState(btnAction, palette, false);
        root.addView(btnAction);

        final Runnable[] renderBody = new Runnable[1];
        final Runnable[] runPrepareReorder = new Runnable[1];

        final Runnable loadLatestPlanStops = () -> {
            bannerText[0] = "正在读取最新行程站点…";
            preparedReorder[0] = null;
            if (renderBody[0] != null) renderBody[0].run();
            TourInfoApiClient tourClient = TourManagementBackendConfig.newClient(activity);
            tourClient.getTravelPlanOverview(targetPlanId, authCred, new TourInfoApiClient.ApiCallback<TourTravelPlanOverviewResult>() {
                @Override
                public void onSuccess(TourTravelPlanOverviewResult data) {
                    MAIN_HANDLER.post(() -> {
                        if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                        workingStops.clear();
                        if (data != null && data.getAttractions() != null) {
                            for (TourTravelAttractionResult a : data.getAttractions()) {
                                if (a != null && a.getId() > 0) {
                                    workingStops.add(new TourAgentModels.OrderedStopRef(
                                            a.getId(), a.getAttractionName()));
                                }
                            }
                        }
                        bannerText[0] = workingStops.size() < 2
                                ? "当前行程少于 2 处站点，暂无需调整顺序。"
                                : "上下移动站点后点击下方生成预览，核对「调整前 → 调整后」再确认。";
                        btnAction.setEnabled(workingStops.size() >= 2);
                        applyPrimaryButtonState(btnAction, palette, workingStops.size() >= 2);
                        btnAction.setText("生成顺序变更预览");
                        renderBody[0].run();
                    });
                }

                @Override
                public void onFailure(@NonNull Exception exception) {
                    MAIN_HANDLER.post(() -> {
                        if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                        bannerText[0] = "暂时无法读取该行程的站点列表，请确认行程属于当前登录账号。";
                        renderBody[0].run();
                    });
                }
            });
        };

        runPrepareReorder[0] = () -> {
            List<Integer> stopIds = new ArrayList<>();
            for (TourAgentModels.OrderedStopRef ref : workingStops) {
                stopIds.add(ref.id);
            }
            btnAction.setEnabled(false);
            btnAction.setText("正在生成重排预览…");
            apiClient.prepareReorderStopsAction(
                    authCred,
                    targetPlanId,
                    stopIds,
                    new TourAgentApiClient.ApiCallback<TourAgentModels.ActionPrepareResult>() {
                        @Override
                        public void onSuccess(@NonNull TourAgentModels.ActionPrepareResult result) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                preparedReorder[0] = result;
                                bannerText[0] = "请核对下方「调整前 → 调整后」站点顺序，确认后正式生效。";
                                btnAction.setEnabled(true);
                                applyPrimaryButtonState(btnAction, palette, true);
                                btnAction.setText("确认应用新站点顺序");
                                renderBody[0].run();
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                btnAction.setEnabled(workingStops.size() >= 2);
                                applyPrimaryButtonState(btnAction, palette, workingStops.size() >= 2);
                                btnAction.setText("生成顺序变更预览");
                                if (error instanceof TourAgentApiClient.SitesApiException
                                        && ((TourAgentApiClient.SitesApiException) error).isConflict()) {
                                    Toast.makeText(activity, "云端行程站点已变化，已为你重新同步最新站点顺序", Toast.LENGTH_LONG).show();
                                    loadLatestPlanStops.run();
                                    return;
                                }
                                bannerText[0] = PilgrimAssistantStore.formatFriendlySitesError(
                                        error, "暂时无法生成站点重排预览");
                                renderBody[0].run();
                            });
                        }
                    }
            );
        };

        renderBody[0] = () -> {
            body.removeAllViews();
            if (!bannerText[0].isEmpty()) {
                body.addView(createInfoBanner(activity, palette, bannerText[0]));
            }
            if (preparedReorder[0] != null) {
                body.addView(createReorderDiffCardView(
                        activity,
                        palette,
                        preparedReorder[0].previousOrder,
                        preparedReorder[0].proposedOrder
                ));
            }
            for (int i = 0; i < workingStops.size(); i++) {
                final int idx = i;
                TourAgentModels.OrderedStopRef ref = workingStops.get(i);
                MaterialCardView rowCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 12);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(activity, 6);
                rowCard.setLayoutParams(rLp);

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));

                TextView tvName = new TextView(activity);
                tvName.setText((idx + 1) + ". " + ref.name);
                tvName.setTextColor(palette.textPrimary);
                tvName.setTextSize(14f);
                tvName.setTypeface(null, Typeface.BOLD);
                row.addView(tvName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                MaterialButton bUp = createCompactActionButton(
                        activity, "上移", idx > 0 ? palette.primary : palette.disabledText,
                        idx > 0 ? palette.softPrimaryBg : palette.disabledBg);
                bUp.setEnabled(idx > 0);
                bUp.setOnClickListener(v -> {
                    if (idx <= 0) return;
                    TourAgentModels.OrderedStopRef moved = workingStops.remove(idx);
                    workingStops.add(idx - 1, moved);
                    preparedReorder[0] = null;
                    btnAction.setText("生成顺序变更预览");
                    renderBody[0].run();
                });
                LinearLayout.LayoutParams upLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                upLp.setMarginEnd(dp(activity, 6));
                row.addView(bUp, upLp);

                boolean canDown = idx < workingStops.size() - 1;
                MaterialButton bDown = createCompactActionButton(
                        activity, "下移", canDown ? palette.primary : palette.disabledText,
                        canDown ? palette.softPrimaryBg : palette.disabledBg);
                bDown.setEnabled(canDown);
                bDown.setOnClickListener(v -> {
                    if (!canDown) return;
                    TourAgentModels.OrderedStopRef moved = workingStops.remove(idx);
                    workingStops.add(idx + 1, moved);
                    preparedReorder[0] = null;
                    btnAction.setText("生成顺序变更预览");
                    renderBody[0].run();
                });
                row.addView(bDown);

                rowCard.addView(row);
                body.addView(rowCard);
            }
        };

        btnAction.setOnClickListener(v -> {
            UiMotionHelper.confirm(v);
            TourAgentModels.ActionPrepareResult prep = preparedReorder[0];
            if (prep == null || prep.proposalId.isEmpty()) {
                runPrepareReorder[0].run();
                return;
            }
            btnAction.setEnabled(false);
            btnAction.setText("正在确认保存顺序…");
            apiClient.confirmPreparedAction(
                    authCred,
                    prep.proposalId,
                    prep.targetPlanId,
                    prep.proposalHash,
                    new TourAgentApiClient.ApiCallback<TourAgentModels.ActionConfirmReceipt>() {
                        @Override
                        public void onSuccess(@NonNull TourAgentModels.ActionConfirmReceipt receipt) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity)) return;
                                dialog.dismiss();
                                callback.onConfirmed(receipt.toLegacyConfirmResult());
                            });
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            MAIN_HANDLER.post(() -> {
                                if (isActivityUnavailable(activity) || !dialog.isShowing()) return;
                                if (error instanceof TourAgentApiClient.SitesApiException) {
                                    TourAgentApiClient.SitesApiException ex = (TourAgentApiClient.SitesApiException) error;
                                    if (ex.isAuthRequired()) {
                                        Toast.makeText(activity, "请先登录账号后再执行此操作", Toast.LENGTH_SHORT).show();
                                        dialog.dismiss();
                                        activity.startActivity(new Intent(activity, AccountActivity.class));
                                        return;
                                    }
                                    if (ex.isConflict()) {
                                        Toast.makeText(
                                                activity,
                                                "预览已过期或行程已变化，正在重新刷新最新顺序供你核对",
                                                Toast.LENGTH_LONG
                                        ).show();
                                        loadLatestPlanStops.run();
                                        return;
                                    }
                                }
                                btnAction.setEnabled(true);
                                btnAction.setText("确认应用新站点顺序");
                                Toast.makeText(
                                        activity,
                                        PilgrimAssistantStore.formatFriendlySitesError(error, "保存站点顺序未成功，请稍后重试"),
                                        Toast.LENGTH_LONG
                                ).show();
                            });
                        }
                    }
            );
        });

        loadLatestPlanStops.run();
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    public interface TargetPlanPickedListener {
        void onPlanPicked(int planId, @NonNull String planTitle);
    }

    public static void pickTargetTravelPlanIncludingCreateNew(
            @NonNull AppCompatActivity activity,
            @NonNull String authCred,
            int currentPlanId,
            @NonNull TargetPlanPickedListener listener
    ) {
        TourInfoApiClient tourClient = TourManagementBackendConfig.newClient(activity);
        tourClient.listTravelPlans(1, 20, authCred, new TourInfoApiClient.ApiCallback<TourTravelPlanPageResult>() {
            @Override
            public void onSuccess(TourTravelPlanPageResult data) {
                MAIN_HANDLER.post(() -> {
                    if (isActivityUnavailable(activity)) return;
                    List<TourTravelPlanResult> plans = data == null || data.getItems() == null
                            ? Collections.emptyList()
                            : data.getItems();
                    int total = 1 + plans.size();
                    String[] labels = new String[total];
                    String[] descs = new String[total];
                    String[] values = new String[total];

                    labels[0] = "➕ 新建待出行计划";
                    descs[0] = "创建一份全新的云端待出行计划并写入机位";
                    values[0] = "0";

                    for (int i = 0; i < plans.size(); i++) {
                        TourTravelPlanResult p = plans.get(i);
                        String rawName = TextUtils.isEmpty(p.getPlanName()) ? ("行程 #" + p.getId()) : p.getPlanName();
                        String statusLabel = formatTravelPlanStatusForPicker(p.getTravelStatus());
                        boolean writable = isWritablePendingStatus(p.getTravelStatus());
                        labels[i + 1] = writable ? rawName : (rawName + "（" + statusLabel + "）");
                        String dest = !TextUtils.isEmpty(p.getDestinationName())
                                ? p.getDestinationName()
                                : p.getDestinationCity();
                        if (writable) {
                            descs[i + 1] = TextUtils.isEmpty(dest)
                                    ? "待出发 · 可直接追加机位"
                                    : dest + " · 待出发（可写入）";
                        } else {
                            descs[i + 1] = TextUtils.isEmpty(dest)
                                    ? statusLabel + " · 非待出发状态可能无法追加"
                                    : dest + " · " + statusLabel + "（可能不可追加）";
                        }
                        values[i + 1] = String.valueOf(p.getId());
                    }

                    AppThemeStyler.showChoiceBottomSheet(
                            activity,
                            "选择目标待出行计划",
                            "切换计划后将自动重新生成站点变更预览",
                            labels,
                            descs,
                            values,
                            String.valueOf(Math.max(0, currentPlanId)),
                            selectedVal -> {
                                int pickedId = 0;
                                try {
                                    pickedId = Integer.parseInt(selectedVal);
                                } catch (Exception ignored) {
                                }
                                String pickedTitle = "";
                                if (pickedId > 0) {
                                    for (TourTravelPlanResult p : plans) {
                                        if (p.getId() == pickedId) {
                                            pickedTitle = TourAgentModels.safeText(p.getPlanName());
                                            break;
                                        }
                                    }
                                }
                                listener.onPlanPicked(pickedId, pickedTitle);
                            }
                    );
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                MAIN_HANDLER.post(() -> {
                    if (isActivityUnavailable(activity)) return;
                    // Still allow switching to target_plan_id = 0 (create new plan)
                    listener.onPlanPicked(0, "");
                });
            }
        });
    }

    // =========================================================================
    // 5. Opt-in "行程中" Active Risk Alerts Sheet (§2.4)
    // =========================================================================

    public static void showInTripAlertsSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @NonNull InTripCallback callback
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final PilgrimAssistantStore.WorkRouteDraft[] draftRef = {currentDraft};
        final boolean[] enabledRef = {store.isInTripModeEnabled(appUserId)};

        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createStyledSheetRoot(
                activity,
                palette,
                "「行程中」主动提醒",
                "默认关闭；开启后仅提示闭馆与返程风险，重排均需你手动确认"
        );
        final LinearLayout content = AppThemeStyler.createSheetScrollContainer(activity, root);

        MaterialCardView switchCard = createTintedCard(activity, palette.surfaceElevated, palette.stroke, 16);
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scLp.bottomMargin = dp(activity, 12);
        switchCard.setLayoutParams(scLp);

        LinearLayout switchInner = new LinearLayout(activity);
        switchInner.setOrientation(LinearLayout.VERTICAL);
        switchInner.setPadding(dp(activity, 14), dp(activity, 10), dp(activity, 14), dp(activity, 12));

        MaterialSwitch swInTrip = new MaterialSwitch(activity);
        swInTrip.setText("开启「行程中」主动提醒");
        swInTrip.setTextSize(15f);
        swInTrip.setTypeface(null, Typeface.BOLD);
        swInTrip.setChecked(enabledRef[0]);
        styleMaterialSwitch(swInTrip, palette);
        switchInner.addView(swInTrip);

        TextView tvSwitchDesc = new TextView(activity);
        tvSwitchDesc.setText("发现站点临近闭馆或返程时间超支时，将列出影响说明与可确认的替代方案。");
        tvSwitchDesc.setTextColor(palette.textSecondary);
        tvSwitchDesc.setTextSize(12f);
        LinearLayout.LayoutParams sdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sdLp.topMargin = dp(activity, 4);
        switchInner.addView(tvSwitchDesc, sdLp);

        switchCard.addView(switchInner);
        content.addView(switchCard);

        final LinearLayout alertsContainer = new LinearLayout(activity);
        alertsContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(alertsContainer);

        final Runnable[] renderAlerts = new Runnable[1];
        renderAlerts[0] = () -> {
            alertsContainer.removeAllViews();
            if (!enabledRef[0]) {
                alertsContainer.addView(createInfoBanner(
                        activity,
                        palette,
                        "主动提醒当前已关闭。打开上方开关后，将实时评估当前路线草稿的闭馆与返程风险。"
                ));
                return;
            }
            final PilgrimAssistantStore.WorkRouteDraft draft = draftRef[0];
            if (draft == null || draft.activeStops.isEmpty()) {
                alertsContainer.addView(createInfoBanner(
                        activity,
                        palette,
                        "已开启主动提醒，当前暂无路线草稿可监测。请先在「路线草稿」中生成或选择一条路线。"
                ));
                return;
            }

            alertsContainer.addView(createSectionHeader(
                    activity,
                    palette,
                    "监测中：" + draft.workName,
                    draft.activeStops.size() + " 站 · " + draft.estimateTotalMinutes() + "/" + draft.remainingMinutes + " 分钟"
            ));

            List<PilgrimAssistantStore.InTripRiskAlert> alerts =
                    PilgrimAssistantStore.evaluateInTripAlerts(draft);
            if (alerts.isEmpty()) {
                MaterialCardView okCard = createTintedCard(
                        activity,
                        emeraldBgColor(palette),
                        emeraldStrokeColor(palette),
                        16
                );
                LinearLayout okInner = new LinearLayout(activity);
                okInner.setOrientation(LinearLayout.VERTICAL);
                okInner.setPadding(dp(activity, 14), dp(activity, 13), dp(activity, 14), dp(activity, 13));

                TextView tvOkTitle = new TextView(activity);
                tvOkTitle.setText("✓ 当前行程节奏顺畅，暂无风险提醒");
                tvOkTitle.setTextColor(emeraldTextColor(palette));
                tvOkTitle.setTextSize(14f);
                tvOkTitle.setTypeface(null, Typeface.BOLD);
                okInner.addView(tvOkTitle);

                TextView tvOkDesc = new TextView(activity);
                tvOkDesc.setText("所有站点预计耗时均在返程预算内，暂未发现临近闭馆站点。");
                tvOkDesc.setTextColor(emeraldBodyColor(palette));
                tvOkDesc.setTextSize(12.5f);
                LinearLayout.LayoutParams odLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                odLp.topMargin = dp(activity, 4);
                okInner.addView(tvOkDesc, odLp);

                okCard.addView(okInner);
                alertsContainer.addView(okCard);
                return;
            }

            for (PilgrimAssistantStore.InTripRiskAlert alert : alerts) {
                MaterialCardView aCard = createTintedCard(
                        activity,
                        amberBgColor(palette),
                        amberStrokeColor(palette),
                        16
                );
                LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                acLp.bottomMargin = dp(activity, 10);
                aCard.setLayoutParams(acLp);

                LinearLayout aInner = new LinearLayout(activity);
                aInner.setOrientation(LinearLayout.VERTICAL);
                aInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));

                TextView tvATitle = new TextView(activity);
                tvATitle.setText(alert.title);
                tvATitle.setTextColor(amberTextColor(palette));
                tvATitle.setTextSize(14f);
                tvATitle.setTypeface(null, Typeface.BOLD);
                aInner.addView(tvATitle);

                TextView tvImpact = new TextView(activity);
                tvImpact.setText(alert.impactSummary);
                tvImpact.setTextColor(amberBodyColor(palette));
                tvImpact.setTextSize(12.8f);
                tvImpact.setLineSpacing(dp(activity, 3), 1f);
                LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                iLp.topMargin = dp(activity, 5);
                aInner.addView(tvImpact, iLp);

                if (alert.affectedStop != null) {
                    final TourAgentModels.AgentStopItem targetStop = alert.affectedStop;
                    String buttonLabel = alert.alternativeLabel.startsWith("确认")
                            ? alert.alternativeLabel
                            : "确认" + (alert.alternativeLabel.isEmpty() ? "跳过此站并重排" : alert.alternativeLabel);
                    MaterialButton btnConfirmSkip = createAmberButton(activity, buttonLabel);
                    LinearLayout.LayoutParams bsLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    bsLp.topMargin = dp(activity, 10);
                    btnConfirmSkip.setLayoutParams(bsLp);
                    btnConfirmSkip.setOnClickListener(v -> {
                        UiMotionHelper.confirm(v);
                        List<TourAgentModels.AgentStopItem> nextActive = removeStop(draft.activeStops, targetStop);
                        PilgrimAssistantStore.WorkRouteDraft updated = copyDraft(
                                draft,
                                draft.departureMode,
                                draft.remainingMinutes,
                                nextActive,
                                draft.backupStops
                        );
                        draftRef[0] = updated;
                        store.saveDraft(appUserId, updated);
                        callback.onApplySkipStopAndReplan(updated);
                        Toast.makeText(activity, "已跳过「" + targetStop.name + "」并重排路线", Toast.LENGTH_SHORT).show();
                        renderAlerts[0].run();
                    });
                    aInner.addView(btnConfirmSkip);
                }

                aCard.addView(aInner);
                alertsContainer.addView(aCard);
            }
        };

        swInTrip.setOnCheckedChangeListener((buttonView, isChecked) -> {
            UiMotionHelper.tick(buttonView);
            enabledRef[0] = isChecked;
            store.setInTripModeEnabled(appUserId, isChecked);
            callback.onInTripToggled(isChecked);
            renderAlerts[0].run();
        });

        renderAlerts[0].run();
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    // =========================================================================
    // Pure Helper & Draft Mutation Utilities
    // =========================================================================

    private static void openExternalUrl(@NonNull Activity activity, @NonNull String rawUrl) {
        String clean = rawUrl.trim();
        if (clean.isEmpty()) return;
        try {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(clean));
            activity.startActivity(browserIntent);
        } catch (Exception e) {
            Toast.makeText(activity, "无法打开外部来源链接", Toast.LENGTH_SHORT).show();
        }
    }

    private static void upsertDraft(
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> list,
            @NonNull PilgrimAssistantStore.WorkRouteDraft draft,
            boolean moveToFront
    ) {
        int existingIndex = -1;
        for (int i = 0; i < list.size(); i++) {
            PilgrimAssistantStore.WorkRouteDraft cur = list.get(i);
            if (cur.draftKey.equals(draft.draftKey)
                    || (!draft.cloudId.isEmpty() && draft.cloudId.equals(cur.cloudId))) {
                existingIndex = i;
                break;
            }
        }
        if (existingIndex >= 0) {
            if (moveToFront) {
                list.remove(existingIndex);
                list.add(0, draft);
            } else {
                list.set(existingIndex, draft);
            }
        } else if (moveToFront) {
            list.add(0, draft);
        } else {
            list.add(draft);
        }
    }

    @NonNull
    private static PilgrimAssistantStore.WorkRouteDraft copyDraft(
            @NonNull PilgrimAssistantStore.WorkRouteDraft src,
            @NonNull String departureMode,
            int remainingMinutes,
            @NonNull List<TourAgentModels.AgentStopItem> activeStops,
            @NonNull List<TourAgentModels.AgentStopItem> backupStops
    ) {
        return new PilgrimAssistantStore.WorkRouteDraft(
                src.draftKey,
                src.workName,
                src.subjectId,
                departureMode,
                remainingMinutes,
                activeStops,
                backupStops,
                null,
                src.cloudId,
                src.cloudRevision,
                src.title,
                src.confirmedSpot,
                src.confirmedPointId,
                src.commentary
        );
    }

    @NonNull
    private static List<TourAgentModels.AgentStopItem> removeStop(
            @NonNull List<TourAgentModels.AgentStopItem> stops,
            @NonNull TourAgentModels.AgentStopItem target
    ) {
        List<TourAgentModels.AgentStopItem> next = new ArrayList<>(stops);
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i) == target) {
                next.remove(i);
                return next;
            }
        }
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i).name.equals(target.name)) {
                next.remove(i);
                return next;
            }
        }
        return next;
    }

    @NonNull
    private static String buildStopTimingText(@NonNull TourAgentModels.AgentStopItem stop) {
        int walk = stop.walkMinutes != null && stop.walkMinutes > 0 ? stop.walkMinutes : 12;
        int stay = stop.stayMinutes > 0 ? stop.stayMinutes : 20;
        return "步行约 " + walk + " 分钟 · 停留 " + stay + " 分钟";
    }

    @NonNull
    private static String sanitizeExistingPlanTitle(@Nullable String raw) {
        String s = TourAgentModels.safeText(raw);
        if (s.isEmpty()) return "";
        String cleaned = s.replaceAll("[（(]\\s*建议更名[^）)]*[）)]", "").trim();
        return cleaned.isEmpty() ? s : cleaned;
    }

    @NonNull
    private static String sanitizePlanTitleForCreate(
            @Nullable String rawTitle,
            @Nullable PilgrimAssistantStore.WorkRouteDraft sourceDraft,
            @NonNull List<TourAgentModels.AgentStopItem> fallbackItems
    ) {
        if (sourceDraft != null && !sourceDraft.title.trim().isEmpty()) {
            return sanitizeExistingPlanTitle(sourceDraft.title);
        }
        String raw = TourAgentModels.safeText(rawTitle);
        if (!raw.isEmpty()) {
            // If LLM embedded a suggested rename like "测试（建议更名为：东京临海 + 镰仓）", strip parenthetical cleanly
            String cleaned = raw.replaceAll("[（(]\\s*建议更名[^）)]*[）)]", "").trim();
            if (!cleaned.isEmpty()) {
                return cleaned;
            }
        }
        if (sourceDraft != null && !sourceDraft.workName.trim().isEmpty()) {
            return sourceDraft.workName.trim() + " 巡礼行程";
        }
        for (TourAgentModels.AgentStopItem item : fallbackItems) {
            if (item != null && !item.workName.trim().isEmpty()) {
                return item.workName.trim() + " 巡礼行程";
            }
        }
        return "圣地巡礼行程";
    }

    @NonNull
    private static String resolveDefaultDestination(
            @Nullable String defaultDestinationName,
            @Nullable PilgrimAssistantStore.WorkRouteDraft sourceDraft,
            @NonNull List<TourAgentModels.AgentStopItem> fallbackItems
    ) {
        String explicit = TourAgentModels.safeText(defaultDestinationName);
        if (!explicit.isEmpty()) return explicit;
        for (TourAgentModels.AgentStopItem item : fallbackItems) {
            if (item != null && !item.address.trim().isEmpty()) {
                return item.address.trim();
            }
        }
        if (sourceDraft != null && !sourceDraft.workName.trim().isEmpty()) {
            return sourceDraft.workName.trim() + " 取景地";
        }
        return "巡礼目的地";
    }

    private static boolean isWritablePendingStatus(@Nullable String rawStatus) {
        String s = TourAgentModels.safeText(rawStatus).toLowerCase(Locale.US);
        return s.isEmpty() || "pending".equals(s) || "待出发".equals(s);
    }

    @NonNull
    private static String formatTravelPlanStatusForPicker(@Nullable String rawStatus) {
        String s = TourAgentModels.safeText(rawStatus).toLowerCase(Locale.US);
        if (s.isEmpty() || "pending".equals(s) || "待出发".equals(s)) {
            return "待出发";
        }
        if (s.contains("complete") || s.contains("done") || s.contains("finish") || s.contains("已完成")) {
            return "已完成";
        }
        if (s.contains("ongoing") || s.contains("progress") || s.contains("active") || s.contains("进行中")) {
            return "进行中";
        }
        if ("planned".equals(s) || "planning".equals(s)) {
            return "计划中";
        }
        return TourAgentModels.safeText(rawStatus);
    }

    @NonNull
    private static String readTrimmed(@NonNull EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private static boolean isActivityUnavailable(@Nullable Activity activity) {
        return activity == null || activity.isFinishing() || activity.isDestroyed();
    }

    // =========================================================================
    // Theme-Aware Material 3 UI Building Blocks (5 Themes + Dark Mode)
    // =========================================================================

    @NonNull
    private static LinearLayout createStyledSheetRoot(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String title,
            @NonNull String subtitle
    ) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 24));
        AppThemeStyler.applyToBottomSheet(context, root);

        View handle = new View(context);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(context, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(context, 42), dp(context, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(context, 14);
        root.addView(handle, hLp);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        root.addView(tvTitle);

        TextView tvSub = new TextView(context);
        tvSub.setText(subtitle);
        tvSub.setTextColor(palette.textSecondary);
        tvSub.setTextSize(12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(context, 4);
        subLp.bottomMargin = dp(context, 14);
        root.addView(tvSub, subLp);

        return root;
    }

    @NonNull
    private static LinearLayout createSectionHeader(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String title,
            @Nullable String trailingHint
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(context, 2);
        lp.bottomMargin = dp(context, 8);
        row.setLayoutParams(lp);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        row.addView(tvTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (trailingHint != null && !trailingHint.trim().isEmpty()) {
            TextView tvHint = new TextView(context);
            tvHint.setText(trailingHint);
            tvHint.setTextColor(palette.textSecondary);
            tvHint.setTextSize(12f);
            row.addView(tvHint);
        }
        return row;
    }

    @NonNull
    private static TextView createFieldLabel(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String text
    ) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(palette.textSecondary);
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    @NonNull
    private static EditText createStyledInput(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String hint,
            @Nullable String initialValue
    ) {
        EditText et = new EditText(context);
        et.setHint(hint);
        et.setText(initialValue == null ? "" : initialValue);
        et.setTextColor(palette.textPrimary);
        et.setHintTextColor(palette.textSecondary);
        et.setTextSize(14.5f);
        et.setSingleLine(true);
        et.setMinHeight(dp(context, 44));
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setPadding(dp(context, 13), dp(context, 11), dp(context, 13), dp(context, 11));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(context, 16));
        bg.setColor(palette.surface);
        bg.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        et.setBackground(bg);
        return et;
    }

    @NonNull
    private static MaterialCardView createTintedCard(
            @NonNull Context context,
            int fillColor,
            int strokeColor,
            int cornerDp
    ) {
        MaterialCardView card = new MaterialCardView(context);
        card.setRadius(dp(context, cornerDp));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(fillColor);
        card.setStrokeColor(strokeColor);
        card.setStrokeWidth(Math.max(1, dp(context, 1)));
        return card;
    }

    @NonNull
    private static View createInfoBanner(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String message
    ) {
        MaterialCardView card = createTintedCard(context, palette.surfaceElevated, palette.stroke, 14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 10);
        card.setLayoutParams(lp);

        TextView tv = new TextView(context);
        tv.setText(message);
        tv.setTextColor(palette.textSecondary);
        tv.setTextSize(13f);
        tv.setLineSpacing(dp(context, 3), 1f);
        tv.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
        card.addView(tv);
        return card;
    }

    @NonNull
    private static TextView createPillBadge(
            @NonNull Context context,
            @NonNull String text,
            int textColor,
            int bgColor
    ) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(textColor);
        tv.setTextSize(11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 99));
        bg.setColor(bgColor);
        tv.setBackground(bg);
        return tv;
    }

    @NonNull
    private static TextView createSelectableChip(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label,
            boolean selected
    ) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(selected ? accentTextColor(palette) : palette.textBody);
        tv.setTextSize(12.2f);
        tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tv.setPadding(dp(context, 12), dp(context, 6), dp(context, 12), dp(context, 6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 99));
        bg.setColor(selected ? palette.softPrimaryBg : palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(context, 1)), selected ? palette.primary : palette.stroke);
        tv.setBackground(bg);
        UiMotionHelper.attachSpringPress(tv);
        return tv;
    }

    @NonNull
    private static TextView createTogglePill(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label,
            boolean selected
    ) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setTextColor(selected ? accentTextColor(palette) : palette.textBody);
        tv.setTextSize(12.2f);
        tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tv.setMinHeight(dp(context, 34));
        tv.setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 10));
        bg.setColor(selected ? palette.softPrimaryBg : palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(context, 1)), selected ? palette.primary : palette.stroke);
        tv.setBackground(bg);
        UiMotionHelper.attachSpringPress(tv);
        return tv;
    }

    @NonNull
    private static MaterialButton createPrimaryButton(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(14.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 16));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(context, 44));
        applyPrimaryButtonState(btn, palette, true);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    private static void applyPrimaryButtonState(
            @NonNull MaterialButton btn,
            @NonNull AppThemeStyler.Palette palette,
            boolean enabled
    ) {
        btn.setBackgroundTintList(ColorStateList.valueOf(enabled ? palette.primaryButtonBg : palette.disabledBg));
        btn.setTextColor(enabled ? palette.primaryButtonFg : palette.disabledText);
    }

    @NonNull
    private static MaterialButton createSoftButton(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(13.8f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 14));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(context, 42));
        btn.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btn.setTextColor(accentTextColor(palette));
        btn.setStrokeWidth(Math.max(1, dp(context, 1)));
        btn.setStrokeColor(ColorStateList.valueOf(withAlpha(palette.primary, palette.isDark ? 115 : 80)));
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private static MaterialButton createOutlinedButton(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(
                context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(13.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 14));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(context, 40));
        btn.setBackgroundTintList(ColorStateList.valueOf(palette.surface));
        btn.setTextColor(palette.primary);
        btn.setStrokeWidth(Math.max(1, dp(context, 1)));
        btn.setStrokeColor(ColorStateList.valueOf(palette.primary));
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private static MaterialButton createAmberButton(
            @NonNull Context context,
            @NonNull String label
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(13.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 12));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinHeight(dp(context, 40));
        btn.setBackgroundTintList(ColorStateList.valueOf(0xFFB45309));
        btn.setTextColor(Color.WHITE);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    private static MaterialButton createCompactActionButton(
            @NonNull Context context,
            @NonNull String label,
            int textColor,
            int bgColor
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(12f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 10));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight(dp(context, 32));
        btn.setMinimumHeight(dp(context, 32));
        btn.setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4));
        btn.setBackgroundTintList(ColorStateList.valueOf(bgColor));
        btn.setTextColor(textColor);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    private static void styleCheckBox(
            @NonNull CheckBox checkBox,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int[][] states = {
                new int[] {android.R.attr.state_checked},
                new int[] {}
        };
        CompoundButtonCompat.setButtonTintList(
                checkBox,
                new ColorStateList(states, new int[] {palette.primary, palette.textSecondary})
        );
    }

    private static void styleMaterialSwitch(
            @NonNull MaterialSwitch materialSwitch,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int[][] states = {
                new int[] {-android.R.attr.state_enabled},
                new int[] {android.R.attr.state_checked},
                new int[] {}
        };
        int uncheckedTrack = palette.isDark ? palette.surface : palette.disabledBg;
        materialSwitch.setTrackTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, palette.primary, uncheckedTrack}
        ));
        materialSwitch.setTrackDecorationTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, Color.TRANSPARENT, palette.stroke}
        ));
        materialSwitch.setThumbTintList(new ColorStateList(
                states,
                new int[] {palette.disabledText, Color.WHITE, palette.textSecondary}
        ));
        materialSwitch.setTextColor(palette.textPrimary);
    }

    private static int accentTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? palette.primary : palette.primaryButtonBg;
    }

    private static int amberBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF2D2414 : 0xFFFFFBEB;
    }

    private static int amberStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFB45309 : 0xFFFCD34D;
    }

    private static int amberTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFFCD34D : 0xFFB45309;
    }

    private static int amberBodyColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFFDE68A : 0xFF78350F;
    }

    private static int emeraldBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF132B24 : 0xFFECFDF5;
    }

    private static int emeraldStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF059669 : 0xFFA7F3D0;
    }

    private static int emeraldTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF6EE7B7 : 0xFF047857;
    }

    private static int emeraldBodyColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFA7F3D0 : 0xFF065F46;
    }

    private static int dangerBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF331B1E : 0xFFFEF2F2;
    }

    private static int dangerTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFF87171 : 0xFFDC2626;
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
