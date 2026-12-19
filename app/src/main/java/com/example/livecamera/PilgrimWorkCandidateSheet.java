package com.example.livecamera;

import static com.example.livecamera.PilgrimSheetUiKit.*;
import static com.example.livecamera.PilgrimV01Sheets.TAG_CANDIDATE_REMEMBER_CHECKBOX;
import static com.example.livecamera.PilgrimV01Sheets.TAG_CANDIDATE_UNVERIFIED_TOGGLE;
import static com.example.livecamera.PilgrimV01Sheets.TAG_CANDIDATE_VERIFIED_SECTION;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

/**
 * Section 1: Work Candidate Selection & Manual Correction Sheet.
 */
final class PilgrimWorkCandidateSheet {

    private PilgrimWorkCandidateSheet() {
    }

    static void showWorkCandidateAndCorrectionSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            @Nullable List<PilgrimAssistantStore.WorkCandidate> candidates,
            @Nullable PilgrimAssistantStore.CorrectionMemory existingMemory,
            @NonNull PilgrimV01Sheets.WorkSelectionCallback callback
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

}
