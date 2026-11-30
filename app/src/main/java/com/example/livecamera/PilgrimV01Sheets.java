package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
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
import androidx.core.widget.CompoundButtonCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Theme-aware Material 3 BottomSheetDialog flows for Pilgrimage Assistant v0.1 (§2.1-§2.4):
 * 1. Work candidate selection & manual correction (verified primary vs unverified "更多候选", opt-in memory)
 * 2. Layered guide sheet (spoiler-free brief, spot confirmation / user-tapped navigation, opt-in detail)
 * 3. Multi-work editable route draft, backup pool, return-conflict advisor & cross-work selective merge
 * 4. Opt-in "行程中" active risk alerts with explicit user confirmation before replanning
 */
public final class PilgrimV01Sheets {

    private static final int[] QUICK_REMAINING_MINUTES = {90, 120, 180, 240};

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
    }

    public interface GuideActionCallback {
        void onConfirmSpotRequested();

        void onNavigateSpotRequested();

        void onAskDetailedInChat(@NonNull String prompt);
    }

    public interface RouteDraftCallback {
        void onDraftUpdated(@NonNull PilgrimAssistantStore.WorkRouteDraft updated);

        void onRequestConfirmSaveToPlan(@NonNull PilgrimAssistantStore.WorkRouteDraft draft);
    }

    public interface InTripCallback {
        void onInTripToggled(boolean enabled);

        void onApplySkipStopAndReplan(@NonNull PilgrimAssistantStore.WorkRouteDraft updatedDraft);
    }

    private interface DraftConsumer {
        void accept(@NonNull PilgrimAssistantStore.WorkRouteDraft draft);
    }

    // =========================================================================
    // 1. Work Candidate Selection & Manual Correction Sheet (§2.1, §2.2, §2.4)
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
        final PilgrimAssistantStore.CandidatePartition partition =
                PilgrimAssistantStore.partitionCandidates(candidates);

        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final String subtitle = ctx.locationName.isEmpty()
                ? "点选候选作品，或手动填写正确的作品与机位名称"
                : "当前地点：" + ctx.locationName + " · 点选候选作品或手动纠正";
        final LinearLayout root = createStyledSheetRoot(activity, palette, "核对作品与取景机位", subtitle);
        final LinearLayout content = AppThemeStyler.createSheetScrollContainer(activity, root);

        final int[] pickedSubjectId = {ctx.subjectId};
        final String[] pickedWorkName = {ctx.animeName};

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

        final CheckBox cbRemember = new CheckBox(activity);
        cbRemember.setText("长期记住此次纠正（仅对本人账号生效）");
        cbRemember.setTextColor(palette.textPrimary);
        cbRemember.setTextSize(13.5f);
        cbRemember.setChecked(false); // Strictly opt-in per §2.2 & §2.4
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

            TextView tvTap = createPillBadge(activity, "一键应用", Color.WHITE, palette.primary);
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
                        confirmed,
                        false
                );
            });
            content.addView(memoryCard);
        }

        // Primary section: verified candidates side-by-side
        content.addView(createSectionHeader(
                activity,
                palette,
                "已核实候选作品",
                partition.primaryVerified.isEmpty()
                        ? "暂无"
                        : partition.primaryVerified.size() + " 项 · 点击即选"
        ));

        if (partition.primaryVerified.isEmpty()) {
            content.addView(createInfoBanner(
                    activity,
                    palette,
                    "当前点位暂未匹配到已核实候选作品，可展开下方待核实线索或直接手动填写。"
            ));
        } else {
            LinearLayout gridContainer = new LinearLayout(activity);
            gridContainer.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gridLp.bottomMargin = dp(activity, 10);
            gridContainer.setLayoutParams(gridLp);

            List<PilgrimAssistantStore.WorkCandidate> verified = partition.primaryVerified;
            for (int i = 0; i < verified.size(); i += 2) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setBaselineAligned(false);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.bottomMargin = dp(activity, 8);
                row.setLayoutParams(rowLp);

                PilgrimAssistantStore.WorkCandidate left = verified.get(i);
                View leftCard = createVerifiedCandidateCard(
                        activity, palette, left,
                        left.workName.equalsIgnoreCase(ctx.animeName),
                        v -> {
                            UiMotionHelper.confirm(v);
                            String resolvedSpot = left.spotName.isEmpty() ? ctx.locationName : left.spotName;
                            boolean confirmed = !left.spotName.isEmpty();
                            dialog.dismiss();
                            callback.onSelectionApplied(
                                    left.workName,
                                    left.subjectId,
                                    resolvedSpot,
                                    confirmed,
                                    cbRemember.isChecked()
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
                    PilgrimAssistantStore.WorkCandidate right = verified.get(i + 1);
                    View rightCard = createVerifiedCandidateCard(
                            activity, palette, right,
                            right.workName.equalsIgnoreCase(ctx.animeName),
                            v -> {
                                UiMotionHelper.confirm(v);
                                String resolvedSpot = right.spotName.isEmpty() ? ctx.locationName : right.spotName;
                                boolean confirmed = !right.spotName.isEmpty();
                                dialog.dismiss();
                                callback.onSelectionApplied(
                                        right.workName,
                                        right.subjectId,
                                        resolvedSpot,
                                        confirmed,
                                        cbRemember.isChecked()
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

        // Collapsible section: 更多候选（待核实）
        if (!partition.moreUnverified.isEmpty()) {
            MaterialCardView moreToggleCard = createTintedCard(
                    activity,
                    palette.surfaceElevated,
                    palette.stroke,
                    14
            );
            LinearLayout.LayoutParams mtLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mtLp.bottomMargin = dp(activity, 8);
            moreToggleCard.setLayoutParams(mtLp);

            LinearLayout toggleRow = new LinearLayout(activity);
            toggleRow.setOrientation(LinearLayout.HORIZONTAL);
            toggleRow.setGravity(Gravity.CENTER_VERTICAL);
            toggleRow.setPadding(dp(activity, 14), dp(activity, 11), dp(activity, 14), dp(activity, 11));

            TextView tvMoreTitle = new TextView(activity);
            tvMoreTitle.setText("更多候选（待核实 · " + partition.moreUnverified.size() + "）");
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
            for (PilgrimAssistantStore.WorkCandidate cand : partition.moreUnverified) {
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

                TextView tvPending = createPillBadge(
                        activity,
                        "线索待核实",
                        amberTextColor(palette),
                        amberBgColor(palette)
                );
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pLp.setMarginStart(dp(activity, 8));
                topRow.addView(tvPending, pLp);
                inner.addView(topRow);

                if (!cand.spotName.isEmpty() || !cand.evidenceNote.isEmpty()) {
                    TextView tvNote = new TextView(activity);
                    StringBuilder sb = new StringBuilder();
                    if (!cand.spotName.isEmpty()) {
                        sb.append("候选机位：").append(cand.spotName);
                    }
                    if (!cand.evidenceNote.isEmpty()) {
                        if (sb.length() > 0) sb.append(" · ");
                        sb.append(cand.evidenceNote);
                    }
                    tvNote.setText(sb.toString());
                    tvNote.setTextColor(palette.textSecondary);
                    tvNote.setTextSize(12f);
                    LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    nLp.topMargin = dp(activity, 4);
                    inner.addView(tvNote, nLp);
                }

                card.addView(inner);
                UiMotionHelper.attachSpringPress(card);
                unverifiedCards.add(card);
                card.setOnClickListener(v -> {
                    UiMotionHelper.tick(v);
                    pickedWorkName[0] = cand.workName;
                    pickedSubjectId[0] = cand.subjectId;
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
        workLp.bottomMargin = dp(activity, 10);
        manualInner.addView(etWorkName, workLp);

        manualInner.addView(createFieldLabel(activity, palette, "机位名称"));
        LinearLayout.LayoutParams spotLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spotLp.topMargin = dp(activity, 4);
        spotLp.bottomMargin = dp(activity, 8);
        manualInner.addView(etSpotName, spotLp);

        manualInner.addView(cbRemember);

        TextView tvMemHint = new TextView(activity);
        tvMemHint.setText("默认仅本次生效；勾选后下次回到同一地点会自动提示你的纠正结果。");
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
                UiMotionHelper.shakeError(etWorkName);
                Toast.makeText(activity, "请先选择或输入作品名称", Toast.LENGTH_SHORT).show();
                return;
            }
            int finalSubjectId = 0;
            if (enteredWork.equalsIgnoreCase(pickedWorkName[0])) {
                finalSubjectId = pickedSubjectId[0];
            } else if (enteredWork.equalsIgnoreCase(ctx.animeName)) {
                finalSubjectId = ctx.subjectId;
            }
            boolean confirmed = !enteredSpot.isEmpty();
            UiMotionHelper.confirm(v);
            dialog.dismiss();
            callback.onSelectionApplied(
                    enteredWork,
                    finalSubjectId,
                    enteredSpot,
                    confirmed,
                    cbRemember.isChecked()
            );
        });
        root.addView(btnApply);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static View createVerifiedCandidateCard(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull PilgrimAssistantStore.WorkCandidate cand,
            boolean isCurrent,
            @NonNull View.OnClickListener onClick
    ) {
        MaterialCardView card = createTintedCard(
                context,
                isCurrent ? palette.softPrimaryBg : palette.surfaceElevated,
                isCurrent ? palette.primary : palette.stroke,
                16
        );
        card.setStrokeWidth(dp(context, isCurrent ? 2 : 1));

        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setMinimumHeight(dp(context, 86));
        inner.setPadding(dp(context, 12), dp(context, 11), dp(context, 12), dp(context, 11));

        LinearLayout badgeRow = new LinearLayout(context);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvBadge = createPillBadge(
                context,
                isCurrent ? "✦ 当前作品" : "已核实",
                isCurrent ? Color.WHITE : emeraldTextColor(palette),
                isCurrent ? palette.primary : emeraldBgColor(palette)
        );
        badgeRow.addView(tvBadge);
        inner.addView(badgeRow);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(cand.workName);
        tvTitle.setTextColor(isCurrent ? palette.primary : palette.textPrimary);
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setMaxLines(2);
        tvTitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(context, 6);
        inner.addView(tvTitle, tLp);

        if (!cand.spotName.isEmpty()) {
            TextView tvSpot = new TextView(context);
            tvSpot.setText("机位：" + cand.spotName);
            tvSpot.setTextColor(palette.textBody);
            tvSpot.setTextSize(12f);
            tvSpot.setMaxLines(2);
            tvSpot.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(context, 3);
            inner.addView(tvSpot, sLp);
        }

        if (!cand.evidenceNote.isEmpty()) {
            TextView tvEvidence = new TextView(context);
            tvEvidence.setText(cand.evidenceNote);
            tvEvidence.setTextColor(palette.textSecondary);
            tvEvidence.setTextSize(11.5f);
            tvEvidence.setMaxLines(2);
            tvEvidence.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            eLp.topMargin = dp(context, 3);
            inner.addView(tvEvidence, eLp);
        }

        card.addView(inner);
        UiMotionHelper.attachSpringPress(card);
        card.setOnClickListener(onClick);
        return card;
    }

    // =========================================================================
    // 2. Layered Guide Sheet (§2.1, §2.2)
    // =========================================================================

    public static void showLayeredGuideSheet(
            @NonNull Activity activity,
            @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
            boolean spotConfirmed,
            @Nullable String verifiedEpisodeCitation,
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
                ? "默认展示无剧透现场讲解，按需展开深度解读"
                : ctxLabel + " · 默认无剧透";
        final LinearLayout root = createStyledSheetRoot(activity, palette, "无剧透现场导游解说", subtitle);
        final LinearLayout content = AppThemeStyler.createSheetScrollContainer(activity, root);

        // Status badges row
        LinearLayout statusRow = new LinearLayout(activity);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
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
                    guide.hasVerifiedSceneBeat ? "已核实画面线索" : "具体桥段待核实",
                    guide.hasVerifiedSceneBeat ? palette.primary : amberTextColor(palette),
                    guide.hasVerifiedSceneBeat ? palette.softPrimaryBg : amberBgColor(palette)
            );
            LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bbLp.setMarginStart(dp(activity, 8));
            statusRow.addView(beatBadge, bbLp);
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
        tvBriefTitle.setText("现场导览要点（无剧透）");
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

        // Primary contextual action (confirm spot OR user-tapped navigation per §2.1)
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

        // Collapsible Detailed Analysis section (default COLLAPSED)
        final MaterialButton btnToggleDetail = createSoftButton(
                activity, palette, "生成详细解读（含角色与场景意义）");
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

        LinearLayout detailInner = new LinearLayout(activity);
        detailInner.setOrientation(LinearLayout.VERTICAL);
        detailInner.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));

        // Explicit verification notice banner inside detailed section
        if (!guide.hasVerifiedSceneBeat) {
            TextView tvUnverified = createPillBadge(
                    activity,
                    PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE,
                    amberTextColor(palette),
                    amberBgColor(palette)
            );
            LinearLayout.LayoutParams uvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            uvLp.bottomMargin = dp(activity, 8);
            detailInner.addView(tvUnverified, uvLp);
        } else if (!guide.sceneCitation.isEmpty()) {
            TextView tvCited = createPillBadge(
                    activity,
                    "已核实画面：" + guide.sceneCitation,
                    emeraldTextColor(palette),
                    emeraldBgColor(palette)
            );
            LinearLayout.LayoutParams ctLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ctLp.bottomMargin = dp(activity, 8);
            detailInner.addView(tvCited, ctLp);
        }

        TextView tvDetailBody = new TextView(activity);
        String detailText = guide.detailedAnalysis;
        if (!guide.hasVerifiedSceneBeat && !detailText.contains(PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE)) {
            detailText = detailText + "\n• " + PilgrimAssistantStore.UNVERIFIED_SCENE_NOTE;
        }
        tvDetailBody.setText(detailText);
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
            String prompt;
            if (ctx.animeName.isEmpty()) {
                prompt = "请帮我介绍当前地点的巡礼看点、构图角度和周边延伸路线。";
            } else {
                String placePart = ctx.locationName.isEmpty() ? "" : "在「" + ctx.locationName + "」";
                prompt = "请继续为我详细解读《" + ctx.animeName + "》" + placePart
                        + "的角色关系、场景意义与拍摄建议；若具体动画桥段暂无确凿记录，请如实注明待核实。";
            }
            dialog.dismiss();
            callback.onAskDetailedInChat(prompt);
        });
        detailInner.addView(btnAskChat);

        detailCard.addView(detailInner);
        content.addView(detailCard);

        btnToggleDetail.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            boolean reveal = detailCard.getVisibility() != View.VISIBLE;
            detailCard.setVisibility(reveal ? View.VISIBLE : View.GONE);
            btnToggleDetail.setText(reveal ? "收起详细解读" : "生成详细解读（含角色与场景意义）");
            if (reveal) {
                UiMotionHelper.softFadeSlideIn(detailCard, dp(activity, 10));
            }
        });

        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    // =========================================================================
    // 3. Multi-Work Editable Route Draft & Cross-Work Merge Sheet (§2.3, §2.4)
    // =========================================================================

    public static void showRouteDraftAndMergeSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @Nullable List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            @NonNull RouteDraftCallback callback
    ) {
        if (isActivityUnavailable(activity)) {
            return;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final List<PilgrimAssistantStore.WorkRouteDraft> draftList = new ArrayList<>();
        if (allDrafts != null) {
            for (PilgrimAssistantStore.WorkRouteDraft d : allDrafts) {
                if (d != null) {
                    upsertDraft(draftList, d, false);
                }
            }
        } else {
            for (PilgrimAssistantStore.WorkRouteDraft d : store.loadDrafts(appUserId)) {
                if (d != null) {
                    upsertDraft(draftList, d, false);
                }
            }
        }
        if (currentDraft != null) {
            upsertDraft(draftList, currentDraft, true);
        }

        final PilgrimAssistantStore.WorkRouteDraft[] activeRef = {
                currentDraft != null ? currentDraft : (draftList.isEmpty() ? null : draftList.get(0))
        };
        final boolean[] mergePickerExpanded = {false};

        final BottomSheetDialog dialog = new BottomSheetDialog(activity);
        final LinearLayout root = createStyledSheetRoot(
                activity,
                palette,
                "巡礼路线草稿与合并试排",
                "多作品草稿互不覆盖，调整顺序与时间后再确认写入正式行程"
        );
        final LinearLayout content = AppThemeStyler.createSheetScrollContainer(activity, root);

        final MaterialButton btnConfirmPlan = createPrimaryButton(
                activity, palette, "生成行程确认提案（确认后写入正式行程）");
        LinearLayout.LayoutParams ctaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctaLp.topMargin = dp(activity, 10);
        btnConfirmPlan.setLayoutParams(ctaLp);
        root.addView(btnConfirmPlan);

        final Runnable[] renderRef = new Runnable[1];
        renderRef[0] = () -> {
            content.removeAllViews();
            final PilgrimAssistantStore.WorkRouteDraft active = activeRef[0];

            // Multi-work draft tabs/chips (switching works never loses prior drafts)
            if (draftList.size() > 1) {
                content.addView(createSectionHeader(
                        activity, palette, "已保存的作品草稿", "切换作品不丢失进度"));
                HorizontalScrollView tabScroll = new HorizontalScrollView(activity);
                tabScroll.setHorizontalScrollBarEnabled(false);
                LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tsLp.bottomMargin = dp(activity, 12);
                tabScroll.setLayoutParams(tsLp);

                LinearLayout tabRow = new LinearLayout(activity);
                tabRow.setOrientation(LinearLayout.HORIZONTAL);
                for (PilgrimAssistantStore.WorkRouteDraft item : draftList) {
                    boolean selected = active != null && item.draftKey.equals(active.draftKey);
                    TextView chip = createSelectableChip(
                            activity,
                            palette,
                            item.workName + " · " + item.activeStops.size() + "站",
                            selected
                    );
                    LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    cLp.setMarginEnd(dp(activity, 8));
                    chip.setLayoutParams(cLp);
                    chip.setOnClickListener(v -> {
                        UiMotionHelper.tick(v);
                        activeRef[0] = item;
                        mergePickerExpanded[0] = false;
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
                applyPrimaryButtonState(btnConfirmPlan, palette, false);
                return;
            }

            boolean canConfirm = !active.activeStops.isEmpty();
            btnConfirmPlan.setEnabled(canConfirm);
            applyPrimaryButtonState(btnConfirmPlan, palette, canConfirm);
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
                upsertDraft(draftList, updated, false);
                store.saveDraft(appUserId, updated);
                callback.onDraftUpdated(updated);
                renderRef[0].run();
            };

            // Departure mode toggle pills (§2.3 / §2.4: confirmed spot default vs opt-in my location)
            content.addView(createSectionHeader(activity, palette, "出发起点", "默认从已确认机位出发"));
            LinearLayout depRow = new LinearLayout(activity);
            depRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams depLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            depLp.bottomMargin = dp(activity, 12);
            depRow.setLayoutParams(depLp);

            boolean isMyLocation = PilgrimAssistantStore.DEPARTURE_MY_LOCATION.equals(active.departureMode);
            TextView pillConfirmedSpot = createTogglePill(
                    activity, palette, "从已确认机位出发", !isMyLocation);
            LinearLayout.LayoutParams p1Lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            p1Lp.setMarginEnd(dp(activity, 8));
            pillConfirmedSpot.setLayoutParams(p1Lp);
            pillConfirmedSpot.setOnClickListener(v -> {
                if (!isMyLocation) return;
                UiMotionHelper.tick(v);
                applyUpdate.accept(copyDraft(
                        active,
                        PilgrimAssistantStore.DEPARTURE_CONFIRMED_SPOT,
                        active.remainingMinutes,
                        active.activeStops,
                        active.backupStops
                ));
            });

            TextView pillMyLocation = createTogglePill(
                    activity, palette, "从我这里出发", isMyLocation);
            pillMyLocation.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            pillMyLocation.setOnClickListener(v -> {
                if (isMyLocation) return;
                UiMotionHelper.tick(v);
                applyUpdate.accept(copyDraft(
                        active,
                        PilgrimAssistantStore.DEPARTURE_MY_LOCATION,
                        active.remainingMinutes,
                        active.activeStops,
                        active.backupStops
                ));
            });

            depRow.addView(pillConfirmedSpot);
            depRow.addView(pillMyLocation);
            content.addView(depRow);

            // Quick remaining-time selector (90 / 120 / 180 / 240 分钟)
            int estimatedTotal = active.estimateTotalMinutes();
            content.addView(createSectionHeader(
                    activity,
                    palette,
                    "剩余返程时间预算",
                    "预计 " + estimatedTotal + " / " + active.remainingMinutes + " 分钟"
            ));
            LinearLayout timeRow = new LinearLayout(activity);
            timeRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            trLp.bottomMargin = dp(activity, 12);
            timeRow.setLayoutParams(trLp);

            for (int i = 0; i < QUICK_REMAINING_MINUTES.length; i++) {
                final int minutes = QUICK_REMAINING_MINUTES[i];
                boolean selected = active.remainingMinutes == minutes;
                TextView timePill = createTogglePill(activity, palette, minutes + " 分钟", selected);
                LinearLayout.LayoutParams tpLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i < QUICK_REMAINING_MINUTES.length - 1) {
                    tpLp.setMarginEnd(dp(activity, 6));
                }
                timePill.setLayoutParams(tpLp);
                timePill.setOnClickListener(v -> {
                    if (active.remainingMinutes == minutes) return;
                    UiMotionHelper.tick(v);
                    applyUpdate.accept(copyDraft(
                            active,
                            active.departureMode,
                            minutes,
                            active.activeStops,
                            active.backupStops
                    ));
                });
                timeRow.addView(timePill);
            }
            content.addView(timeRow);

            // Return-conflict advisor (keeps original stops intact per §2.3)
            PilgrimAssistantStore.ReturnConflictAdvice conflict =
                    PilgrimAssistantStore.evaluateReturnConflict(active);
            if (conflict.hasConflict) {
                MaterialCardView conflictCard = createTintedCard(
                        activity,
                        amberBgColor(palette),
                        amberStrokeColor(palette),
                        16
                );
                LinearLayout.LayoutParams ccLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ccLp.bottomMargin = dp(activity, 12);
                conflictCard.setLayoutParams(ccLp);

                LinearLayout cInner = new LinearLayout(activity);
                cInner.setOrientation(LinearLayout.VERTICAL);
                cInner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));

                LinearLayout cHeader = new LinearLayout(activity);
                cHeader.setOrientation(LinearLayout.HORIZONTAL);
                cHeader.setGravity(Gravity.CENTER_VERTICAL);

                TextView tvCTitle = new TextView(activity);
                tvCTitle.setText("返程时间冲突提醒");
                tvCTitle.setTextColor(amberTextColor(palette));
                tvCTitle.setTextSize(14f);
                tvCTitle.setTypeface(null, Typeface.BOLD);
                cHeader.addView(tvCTitle, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView tvSaved = createPillBadge(
                        activity,
                        "可省约 " + conflict.estimatedSavedMinutes + " 分钟",
                        Color.WHITE,
                        0xFFD97706
                );
                cHeader.addView(tvSaved);
                cInner.addView(cHeader);

                TextView tvReason = new TextView(activity);
                tvReason.setText(conflict.reason + "（原始站点均已保留，需你确认后才会移除）");
                tvReason.setTextColor(amberBodyColor(palette));
                tvReason.setTextSize(12.8f);
                tvReason.setLineSpacing(dp(activity, 3), 1f);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.topMargin = dp(activity, 6);
                cInner.addView(tvReason, rLp);

                if (conflict.recommendedDropStop != null) {
                    final TourAgentModels.AgentStopItem dropTarget = conflict.recommendedDropStop;
                    MaterialButton btnDrop = createAmberButton(activity, "确认舍弃该站并重排");
                    LinearLayout.LayoutParams bdLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    bdLp.topMargin = dp(activity, 10);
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
                        Toast.makeText(activity, "已舍弃「" + dropTarget.name + "」并重排", Toast.LENGTH_SHORT).show();
                    });
                    cInner.addView(btnDrop);
                }

                conflictCard.addView(cInner);
                content.addView(conflictCard);
            }

            // Cross-work merge advisor
            PilgrimAssistantStore.CrossWorkMergeRecommendation bestMerge = findBestMergeRecommendation(
                    active, draftList, active.remainingMinutes);
            if (bestMerge != null && bestMerge.worthMerging) {
                content.addView(createCrossWorkMergeCard(
                        activity,
                        palette,
                        bestMerge,
                        active.remainingMinutes,
                        mergePickerExpanded,
                        merged -> {
                            mergePickerExpanded[0] = false;
                            upsertDraft(draftList, merged, true);
                            activeRef[0] = merged;
                            store.saveDraft(appUserId, merged);
                            callback.onDraftUpdated(merged);
                            Toast.makeText(activity, "已生成合并试排路线，原作品草稿均已保留", Toast.LENGTH_SHORT).show();
                            renderRef[0].run();
                        }
                ));
            }

            // Editable active stops list
            content.addView(createSectionHeader(
                    activity,
                    palette,
                    "主路线站点（" + active.workName + "）",
                    active.activeStops.size() + " 站"
            ));

            if (active.activeStops.isEmpty()) {
                content.addView(createInfoBanner(
                        activity,
                        palette,
                        "当前主路线暂无站点，可从下方备选机位点击加入。"
                ));
            } else {
                for (int i = 0; i < active.activeStops.size(); i++) {
                    final int index = i;
                    final TourAgentModels.AgentStopItem stop = active.activeStops.get(i);
                    content.addView(createEditableStopCard(
                            activity,
                            palette,
                            index,
                            active.activeStops.size(),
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

            // Backup stops section (unknown opening hours per §2.3)
            if (!active.backupStops.isEmpty()) {
                content.addView(createSectionHeader(
                        activity,
                        palette,
                        "备选机位 · 开放时间待确认",
                        active.backupStops.size() + " 站"
                ));

                TextView tvBackupHint = new TextView(activity);
                tvBackupHint.setText("以下机位暂未核实开放时间，默认放入备选池，确认后可随时加入主路线并重排。");
                tvBackupHint.setTextColor(palette.textSecondary);
                tvBackupHint.setTextSize(12f);
                LinearLayout.LayoutParams bhLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bhLp.bottomMargin = dp(activity, 8);
                content.addView(tvBackupHint, bhLp);

                for (int i = 0; i < active.backupStops.size(); i++) {
                    final int backupIndex = i;
                    final TourAgentModels.AgentStopItem backupStop = active.backupStops.get(i);
                    MaterialCardView bCard = createTintedCard(
                            activity, palette.surfaceElevated, palette.stroke, 14);
                    LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    bLp.bottomMargin = dp(activity, 8);
                    bCard.setLayoutParams(bLp);

                    LinearLayout row = new LinearLayout(activity);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(activity, 13), dp(activity, 11), dp(activity, 13), dp(activity, 11));

                    LinearLayout info = new LinearLayout(activity);
                    info.setOrientation(LinearLayout.VERTICAL);

                    TextView tvName = new TextView(activity);
                    tvName.setText(backupStop.name);
                    tvName.setTextColor(palette.textPrimary);
                    tvName.setTextSize(14f);
                    tvName.setTypeface(null, Typeface.BOLD);
                    info.addView(tvName);

                    LinearLayout metaRow = new LinearLayout(activity);
                    metaRow.setOrientation(LinearLayout.HORIZONTAL);
                    metaRow.setGravity(Gravity.CENTER_VERTICAL);
                    LinearLayout.LayoutParams mrLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    mrLp.topMargin = dp(activity, 4);
                    metaRow.setLayoutParams(mrLp);

                    metaRow.addView(createPillBadge(
                            activity,
                            PilgrimAssistantStore.UNKNOWN_HOURS_LABEL,
                            amberTextColor(palette),
                            amberBgColor(palette)
                    ));

                    TextView tvMeta = new TextView(activity);
                    tvMeta.setText(buildStopTimingText(backupStop));
                    tvMeta.setTextColor(palette.textSecondary);
                    tvMeta.setTextSize(11.5f);
                    LinearLayout.LayoutParams tmLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tmLp.setMarginStart(dp(activity, 6));
                    metaRow.addView(tvMeta, tmLp);
                    info.addView(metaRow);

                    row.addView(info, new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    MaterialButton btnPromote = createCompactActionButton(
                            activity, "加入路线并重排", palette.primary, palette.softPrimaryBg);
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
                        applyUpdate.accept(copyDraft(
                                active,
                                active.departureMode,
                                active.remainingMinutes,
                                nextActive,
                                nextBackup
                        ));
                    });
                    row.addView(btnPromote);

                    bCard.addView(row);
                    content.addView(bCard);
                }
            }
        };

        renderRef[0].run();
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    @Nullable
    private static PilgrimAssistantStore.CrossWorkMergeRecommendation findBestMergeRecommendation(
            @NonNull PilgrimAssistantStore.WorkRouteDraft active,
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> allDrafts,
            int remainingMinutes
    ) {
        PilgrimAssistantStore.CrossWorkMergeRecommendation best = null;
        for (PilgrimAssistantStore.WorkRouteDraft other : allDrafts) {
            if (other == null || other.draftKey.equals(active.draftKey)) {
                continue;
            }
            PilgrimAssistantStore.CrossWorkMergeRecommendation rec =
                    PilgrimAssistantStore.evaluateCrossWorkMerge(active, other, remainingMinutes);
            if (rec.worthMerging && (best == null || rec.transferMinutes < best.transferMinutes)) {
                best = rec;
            }
        }
        return best;
    }

    private static View createCrossWorkMergeCard(
            @NonNull Activity activity,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull PilgrimAssistantStore.CrossWorkMergeRecommendation rec,
            int remainingMinutes,
            @NonNull boolean[] expandedState,
            @NonNull DraftConsumer onMergedCreated
    ) {
        MaterialCardView card = createTintedCard(
                activity,
                palette.softPrimaryBg,
                withAlpha(palette.primary, palette.isDark ? 150 : 105),
                16
        );
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(activity, 12);
        card.setLayoutParams(cLp);

        LinearLayout inner = new LinearLayout(activity);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("跨作品顺路合并建议");
        tvTitle.setTextColor(palette.primary);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        header.addView(tvTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        header.addView(createPillBadge(
                activity,
                "跨作移动约 " + rec.transferMinutes + " 分钟",
                Color.WHITE,
                palette.primary
        ));
        inner.addView(header);

        TextView tvSummary = new TextView(activity);
        tvSummary.setText(rec.summary);
        tvSummary.setTextColor(palette.textPrimary);
        tvSummary.setTextSize(12.8f);
        tvSummary.setLineSpacing(dp(activity, 3), 1f);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(activity, 6);
        inner.addView(tvSummary, sLp);

        MaterialButton btnTogglePicker = createOutlinedButton(
                activity,
                palette,
                expandedState[0] ? "收起合并机位勾选" : "勾选两部作品机位试排合并"
        );
        LinearLayout.LayoutParams tpLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tpLp.topMargin = dp(activity, 10);
        btnTogglePicker.setLayoutParams(tpLp);
        inner.addView(btnTogglePicker);

        // Inline selective checkbox picker over both works' stops
        LinearLayout pickerBox = new LinearLayout(activity);
        pickerBox.setOrientation(LinearLayout.VERTICAL);
        pickerBox.setVisibility(expandedState[0] ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = dp(activity, 10);
        pickerBox.setLayoutParams(pbLp);

        final List<CheckBox> stopCheckBoxes = new ArrayList<>();
        final List<String> stopCheckboxNames = new ArrayList<>();

        addMergeWorkStopGroup(activity, palette, pickerBox, rec.draftA, stopCheckBoxes, stopCheckboxNames);
        addMergeWorkStopGroup(activity, palette, pickerBox, rec.draftB, stopCheckBoxes, stopCheckboxNames);

        MaterialButton btnBuildMerge = createPrimaryButton(activity, palette, "生成合并试排路线");
        LinearLayout.LayoutParams bmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bmLp.topMargin = dp(activity, 8);
        btnBuildMerge.setLayoutParams(bmLp);
        btnBuildMerge.setOnClickListener(v -> {
            Set<String> selectedNames = new LinkedHashSet<>();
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

        btnTogglePicker.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            expandedState[0] = !expandedState[0];
            pickerBox.setVisibility(expandedState[0] ? View.VISIBLE : View.GONE);
            btnTogglePicker.setText(expandedState[0] ? "收起合并机位勾选" : "勾选两部作品机位试排合并");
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

    private static View createEditableStopCard(
            @NonNull Context context,
            @NonNull AppThemeStyler.Palette palette,
            int index,
            int totalCount,
            @NonNull TourAgentModels.AgentStopItem stop,
            @NonNull Runnable onMoveUp,
            @NonNull Runnable onMoveDown,
            @NonNull Runnable onRemove
    ) {
        MaterialCardView card = createTintedCard(context, palette.surfaceElevated, palette.stroke, 14);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(context, 8);
        card.setLayoutParams(cLp);

        LinearLayout inner = new LinearLayout(context);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(context, 13), dp(context, 11), dp(context, 13), dp(context, 10));

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvIndex = new TextView(context);
        tvIndex.setText(String.valueOf(index + 1));
        tvIndex.setTextColor(Color.WHITE);
        tvIndex.setTextSize(12f);
        tvIndex.setTypeface(null, Typeface.BOLD);
        tvIndex.setGravity(Gravity.CENTER);
        GradientDrawable idxBg = new GradientDrawable();
        idxBg.setShape(GradientDrawable.OVAL);
        idxBg.setColor(palette.primary);
        tvIndex.setBackground(idxBg);
        LinearLayout.LayoutParams idxLp = new LinearLayout.LayoutParams(dp(context, 24), dp(context, 24));
        idxLp.setMarginEnd(dp(context, 10));
        topRow.addView(tvIndex, idxLp);

        LinearLayout info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);

        TextView tvName = new TextView(context);
        tvName.setText(stop.name);
        tvName.setTextColor(palette.textPrimary);
        tvName.setTextSize(14.5f);
        tvName.setTypeface(null, Typeface.BOLD);
        info.addView(tvName);

        StringBuilder meta = new StringBuilder(buildStopTimingText(stop));
        if (!stop.workName.isEmpty()) {
            meta.append(" · 《").append(stop.workName).append("》");
        }
        if (!stop.openHoursLabel.isEmpty()) {
            meta.append(" · ").append(stop.openHoursLabel);
        }
        TextView tvMeta = new TextView(context);
        tvMeta.setText(meta.toString());
        tvMeta.setTextColor(palette.textSecondary);
        tvMeta.setTextSize(12f);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mLp.topMargin = dp(context, 2);
        info.addView(tvMeta, mLp);

        topRow.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (PilgrimAssistantStore.HOURS_CLOSING_SOON.equals(stop.openHoursStatus)) {
            TextView tvClosing = createPillBadge(
                    context, "临近闭馆", amberTextColor(palette), amberBgColor(palette));
            LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clLp.setMarginStart(dp(context, 6));
            topRow.addView(tvClosing, clLp);
        }

        inner.addView(topRow);

        // Action bar: move up, move down, remove
        LinearLayout actionRow = new LinearLayout(context);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        arLp.topMargin = dp(context, 8);
        actionRow.setLayoutParams(arLp);

        MaterialButton btnUp = createCompactActionButton(
                context,
                "上移",
                index > 0 ? palette.primary : palette.disabledText,
                index > 0 ? palette.softPrimaryBg : palette.disabledBg
        );
        btnUp.setEnabled(index > 0);
        btnUp.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onMoveUp.run();
        });
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uLp.setMarginEnd(dp(context, 6));
        actionRow.addView(btnUp, uLp);

        boolean canMoveDown = index < totalCount - 1;
        MaterialButton btnDown = createCompactActionButton(
                context,
                "下移",
                canMoveDown ? palette.primary : palette.disabledText,
                canMoveDown ? palette.softPrimaryBg : palette.disabledBg
        );
        btnDown.setEnabled(canMoveDown);
        btnDown.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onMoveDown.run();
        });
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.setMarginEnd(dp(context, 6));
        actionRow.addView(btnDown, dLp);

        MaterialButton btnRemove = createCompactActionButton(
                context,
                "移除",
                dangerTextColor(palette),
                dangerBgColor(palette)
        );
        btnRemove.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onRemove.run();
        });
        actionRow.addView(btnRemove);

        inner.addView(actionRow);
        card.addView(inner);
        return card;
    }

    // =========================================================================
    // 4. Opt-in "行程中" Active Risk Alerts Sheet (§2.4)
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

        // Explicit opt-in switch card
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

    private static void upsertDraft(
            @NonNull List<PilgrimAssistantStore.WorkRouteDraft> list,
            @NonNull PilgrimAssistantStore.WorkRouteDraft draft,
            boolean moveToFront
    ) {
        int existingIndex = -1;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).draftKey.equals(draft.draftKey)) {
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
                null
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
        // Apply official rounded bottom-sheet surface from AppThemeStyler before adding styled views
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
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setPadding(dp(context, 13), dp(context, 11), dp(context, 13), dp(context, 11));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(context, 12));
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
        tv.setTextColor(selected ? Color.WHITE : palette.textPrimary);
        tv.setTextSize(12.5f);
        tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tv.setPadding(dp(context, 13), dp(context, 8), dp(context, 13), dp(context, 8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 99));
        bg.setColor(selected ? palette.primary : palette.surfaceElevated);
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
        tv.setTextColor(selected ? Color.WHITE : palette.textPrimary);
        tv.setTextSize(12.5f);
        tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tv.setPadding(dp(context, 8), dp(context, 9), dp(context, 8), dp(context, 9));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(context, 12));
        bg.setColor(selected ? palette.primary : palette.surfaceElevated);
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
        btn.setMinHeight(dp(context, 46));
        applyPrimaryButtonState(btn, palette, true);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    private static void applyPrimaryButtonState(
            @NonNull MaterialButton btn,
            @NonNull AppThemeStyler.Palette palette,
            boolean enabled
    ) {
        btn.setBackgroundTintList(ColorStateList.valueOf(enabled ? palette.primary : palette.disabledBg));
        btn.setTextColor(enabled ? Color.WHITE : palette.disabledText);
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
        btn.setTextColor(palette.primary);
        btn.setStrokeWidth(Math.max(1, dp(context, 1)));
        btn.setStrokeColor(ColorStateList.valueOf(withAlpha(palette.primary, palette.isDark ? 110 : 75)));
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
        btn.setBackgroundTintList(ColorStateList.valueOf(0xFFD97706));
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
