package com.example.livecamera;

import static com.example.livecamera.PilgrimSheetUiKit.*;
import static com.example.livecamera.PilgrimV01Sheets.TAG_PREPARE_CONFIRM_BUTTON;
import static com.example.livecamera.PilgrimV01Sheets.TAG_PREPARE_REORDER_DIFF_CARD;
import static com.example.livecamera.PilgrimV01Sheets.TAG_PREPARE_SWITCH_PLAN_BUTTON;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Section 4: Formal Travel Plan Prepare & Confirm + Reorder Diff + Target Plan Picker.
 */
final class PilgrimActionConfirmSheet {

    private PilgrimActionConfirmSheet() {
    }

    /**
     * Reusable Reorder Diff view rendering clear 调整前 (previousOrder) → 调整后 (proposedOrder) lists.
     */
    @NonNull
    static View createReorderDiffCardView(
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
    static void showActionPrepareConfirmSheet(
            @NonNull AppCompatActivity activity,
            @NonNull TourAgentApiClient apiClient,
            @Nullable String authCred,
            @Nullable PilgrimAssistantStore.WorkRouteDraft sourceDraft,
            @NonNull List<TourAgentModels.AgentStopItem> fallbackItems,
            int initialTargetPlanId,
            @Nullable String initialTargetPlanName,
            @Nullable String defaultDestinationName,
            @NonNull PilgrimV01Sheets.ActionConfirmedCallback callback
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
    static void showPlanReorderPrepareSheet(
            @NonNull AppCompatActivity activity,
            @NonNull TourAgentApiClient apiClient,
            @Nullable String authCred,
            int targetPlanId,
            @Nullable String targetPlanTitle,
            @NonNull PilgrimV01Sheets.ActionConfirmedCallback callback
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


    static void pickTargetTravelPlanIncludingCreateNew(
            @NonNull AppCompatActivity activity,
            @NonNull String authCred,
            int currentPlanId,
            @NonNull PilgrimV01Sheets.TargetPlanPickedListener listener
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

}
