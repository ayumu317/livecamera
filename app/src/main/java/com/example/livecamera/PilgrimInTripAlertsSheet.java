package com.example.livecamera;

import static com.example.livecamera.PilgrimSheetUiKit.*;

import android.app.Activity;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.List;

/**
 * Section 5: Opt-in "行程中" Active Risk Alerts Sheet.
 */
final class PilgrimInTripAlertsSheet {

    private PilgrimInTripAlertsSheet() {
    }

    static void showInTripAlertsSheet(
            @NonNull Activity activity,
            @NonNull PilgrimAssistantStore store,
            @Nullable String appUserId,
            @Nullable PilgrimAssistantStore.WorkRouteDraft currentDraft,
            @NonNull PilgrimV01Sheets.InTripCallback callback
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

}
