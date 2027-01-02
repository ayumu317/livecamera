package com.example.livecamera;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Stage 6D 5-theme frosted BottomSheet for per-plan Pre-Trip Gear & Must-Shoot Spot Checklists,
 * linked directly to {@link TravelPlanActivity} and {@link DepartureNotificationHelper}.
 */
public final class TravelChecklistSheet {

    public interface Callback {
        void onChecklistChanged(@NonNull TravelChecklistHelper.ChecklistProgress progress);
    }

    private static final String FILTER_ALL = "all";

    private TravelChecklistSheet() {
    }

    @Nullable
    public static BottomSheetDialog show(
            @NonNull AppCompatActivity activity,
            int planId,
            @NonNull String planName,
            @Nullable List<DepartureNotificationHelper.StopEntry> stops,
            @Nullable Callback callback
    ) {
        if (activity.isFinishing() || activity.isDestroyed() || planId <= 0) {
            return null;
        }
        final AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        final int accent = palette.isDark ? palette.primary : palette.primaryButtonBg;

        final List<TravelChecklistHelper.ChecklistItem>[] itemsRef = new List[] {
                TravelChecklistHelper.loadOrCreateForPlan(activity, planId, stops)
        };
        final String[] activeFilter = { FILTER_ALL };

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_bottom_sheet_surface);
        root.setPadding(dp(activity, 18), dp(activity, 12), dp(activity, 18), dp(activity, 20));

        View handle = new View(activity);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(activity, 12);
        handle.setLayoutParams(hLp);
        handle.setBackgroundResource(R.drawable.bg_sheet_handle);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        root.addView(handle);

        // Header Row: Title + Progress Pill
        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText("行前与必拍机位清单");
        tvTitle.setTextSize(17.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        titleCol.addView(tvTitle);

        TextView tvSub = new TextView(activity);
        tvSub.setText(planName + " · 勾选状态自动联动锁屏伴随通知");
        tvSub.setTextSize(12f);
        tvSub.setTextColor(palette.textSecondary);
        tvSub.setSingleLine(true);
        tvSub.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(activity, 3);
        titleCol.addView(tvSub, sLp);
        headerRow.addView(titleCol);

        TextView tvProgressBadge = new TextView(activity);
        tvProgressBadge.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvProgressBadge.setTextSize(12f);
        tvProgressBadge.setTypeface(null, Typeface.BOLD);
        tvProgressBadge.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        headerRow.addView(tvProgressBadge);
        root.addView(headerRow);

        // Live progress bar
        ProgressBar pbProgress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        pbProgress.setMax(100);
        pbProgress.setProgressTintList(ColorStateList.valueOf(accent));
        pbProgress.setProgressBackgroundTintList(ColorStateList.valueOf(palette.stroke));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 6));
        pbLp.topMargin = dp(activity, 10);
        root.addView(pbProgress, pbLp);

        // Filter pills: 全部 / 行前装备 / 必拍机位
        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = dp(activity, 12);
        fLp.bottomMargin = dp(activity, 8);
        filterRow.setLayoutParams(fLp);

        MaterialButton btnAll = createFilterChip(activity, "全部", palette);
        MaterialButton btnGear = createFilterChip(activity, "行前装备", palette);
        MaterialButton btnShot = createFilterChip(activity, "必拍机位", palette);
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, dp(activity, 34), 0.9f);
        LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(0, dp(activity, 34), 1.05f);
        c2.setMarginStart(dp(activity, 6));
        LinearLayout.LayoutParams c3 = new LinearLayout.LayoutParams(0, dp(activity, 34), 1.05f);
        c3.setMarginStart(dp(activity, 6));
        filterRow.addView(btnAll, c1);
        filterRow.addView(btnGear, c2);
        filterRow.addView(btnShot, c3);
        root.addView(filterRow);

        // Scrollable checklist items
        NestedScrollView scroll = new NestedScrollView(activity);
        int maxListH = Math.min(dp(activity, 360),
                (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.48f));
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxListH));
        LinearLayout listContainer = new LinearLayout(activity);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer);
        root.addView(scroll);

        // Inline add custom item bar
        LinearLayout addRow = new LinearLayout(activity);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addLp.topMargin = dp(activity, 12);
        addRow.setLayoutParams(addLp);

        EditText etCustom = PilgrimThemedDialogHelper.createRoundedInput(
                activity, palette, "", "添加待带装备或必拍镜头…");
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(0, dp(activity, 42), 1f);
        etCustom.setLayoutParams(etLp);
        addRow.addView(etCustom);

        MaterialButton btnAdd = new MaterialButton(activity);
        btnAdd.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btnAdd.setText("＋ 添加");
        btnAdd.setAllCaps(false);
        btnAdd.setSingleLine(true);
        btnAdd.setTextSize(12.5f);
        btnAdd.setTypeface(null, Typeface.BOLD);
        btnAdd.setCornerRadius(dp(activity, 14));
        btnAdd.setInsetTop(0);
        btnAdd.setInsetBottom(0);
        btnAdd.setElevation(0f);
        btnAdd.setStateListAnimator(null);
        btnAdd.setPadding(dp(activity, 14), dp(activity, 6), dp(activity, 14), dp(activity, 6));
        btnAdd.setBackgroundTintList(ColorStateList.valueOf(palette.primaryButtonBg));
        btnAdd.setTextColor(palette.primaryButtonFg);
        LinearLayout.LayoutParams bAddLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 42));
        bAddLp.setMarginStart(dp(activity, 8));
        btnAdd.setLayoutParams(bAddLp);
        UiMotionHelper.attachSpringPress(btnAdd);
        addRow.addView(btnAdd);
        root.addView(addRow);

        final Runnable[] rebuildRef = new Runnable[1];
        Runnable persistAndNotify = () -> {
            TravelChecklistHelper.saveForPlan(activity, planId, itemsRef[0]);
            TravelChecklistHelper.ChecklistProgress progress =
                    TravelChecklistHelper.computeProgress(itemsRef[0]);
            if (DepartureNotificationHelper.isCompanionActiveForPlan(activity, planId)) {
                DepartureNotificationHelper.showOrUpdateNotification(activity, planId, planName, stops);
            }
            if (callback != null) {
                callback.onChecklistChanged(progress);
            }
        };

        rebuildRef[0] = () -> {
            TravelChecklistHelper.ChecklistProgress prog =
                    TravelChecklistHelper.computeProgress(itemsRef[0]);
            boolean allDone = prog.isAllDone();
            tvProgressBadge.setText(allDone
                    ? "✓ 全部完成"
                    : String.format(Locale.CHINA, "%d / %d", prog.checkedCount, prog.totalCount));
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(dp(activity, 999));
            if (allDone) {
                badgeBg.setColor(palette.isDark ? 0xFF133329 : 0xFFE6F8F0);
                badgeBg.setStroke(Math.max(1, dp(activity, 1)), palette.isDark ? 0xFF236E55 : 0xFFA6E5C8);
                tvProgressBadge.setTextColor(palette.isDark ? 0xFF6EE7B7 : 0xFF0A6C4F);
            } else {
                badgeBg.setColor(palette.softPrimaryBg);
                badgeBg.setStroke(Math.max(1, dp(activity, 1)), palette.stroke);
                tvProgressBadge.setTextColor(accent);
            }
            tvProgressBadge.setBackground(badgeBg);
            pbProgress.setProgress(prog.percent);

            btnAll.setText("全部 (" + prog.totalCount + ")");
            btnGear.setText("装备 (" + prog.preTripChecked + "/" + prog.preTripTotal + ")");
            btnShot.setText("机位 (" + prog.shotChecked + "/" + prog.shotTotal + ")");
            styleFilterChip(btnAll, FILTER_ALL.equals(activeFilter[0]), palette);
            styleFilterChip(btnGear, TravelChecklistHelper.CATEGORY_PRE_TRIP.equals(activeFilter[0]), palette);
            styleFilterChip(btnShot, TravelChecklistHelper.CATEGORY_SHOT.equals(activeFilter[0]), palette);

            listContainer.removeAllViews();
            List<TravelChecklistHelper.ChecklistItem> visible = new ArrayList<>();
            for (TravelChecklistHelper.ChecklistItem item : itemsRef[0]) {
                if (item == null) continue;
                if (FILTER_ALL.equals(activeFilter[0]) || activeFilter[0].equals(item.category)) {
                    visible.add(item);
                }
            }
            if (visible.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText("当前分类暂无清单项，可在下方输入并添加。");
                empty.setTextSize(13f);
                empty.setTextColor(palette.textSecondary);
                empty.setPadding(dp(activity, 12), dp(activity, 20), dp(activity, 12), dp(activity, 20));
                empty.setGravity(Gravity.CENTER);
                listContainer.addView(empty);
                return;
            }

            MaterialCardView groupCard = new MaterialCardView(activity);
            groupCard.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            groupCard.setCardBackgroundColor(palette.surface);
            groupCard.setRadius(dp(activity, 18));
            groupCard.setCardElevation(0f);
            groupCard.setStrokeColor(palette.stroke);
            groupCard.setStrokeWidth(Math.max(1, dp(activity, 1)));

            LinearLayout rows = new LinearLayout(activity);
            rows.setOrientation(LinearLayout.VERTICAL);

            for (int i = 0; i < visible.size(); i++) {
                final TravelChecklistHelper.ChecklistItem item = visible.get(i);
                if (i > 0) {
                    View div = new View(activity);
                    div.setBackgroundColor(palette.stroke);
                    LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(activity, 1)));
                    dLp.setMarginStart(dp(activity, 46));
                    rows.addView(div, dLp);
                }
                rows.addView(createChecklistRow(activity, item, palette,
                        () -> {
                            itemsRef[0] = TravelChecklistHelper.toggleItem(itemsRef[0], item.id);
                            persistAndNotify.run();
                            rebuildRef[0].run();
                        },
                        item.custom ? () -> {
                            itemsRef[0] = TravelChecklistHelper.removeItem(itemsRef[0], item.id);
                            persistAndNotify.run();
                            rebuildRef[0].run();
                        } : null
                ));
            }
            groupCard.addView(rows);
            listContainer.addView(groupCard);
        };

        btnAll.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            activeFilter[0] = FILTER_ALL;
            rebuildRef[0].run();
        });
        btnGear.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            activeFilter[0] = TravelChecklistHelper.CATEGORY_PRE_TRIP;
            rebuildRef[0].run();
        });
        btnShot.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            activeFilter[0] = TravelChecklistHelper.CATEGORY_SHOT;
            rebuildRef[0].run();
        });
        btnAdd.setOnClickListener(v -> {
            String text = etCustom.getText() == null ? "" : etCustom.getText().toString().trim();
            if (text.isEmpty()) {
                UiMotionHelper.shakeError(etCustom);
                return;
            }
            UiMotionHelper.confirm(v);
            String targetCategory = TravelChecklistHelper.CATEGORY_SHOT.equals(activeFilter[0])
                    ? TravelChecklistHelper.CATEGORY_SHOT
                    : TravelChecklistHelper.CATEGORY_PRE_TRIP;
            itemsRef[0] = TravelChecklistHelper.addCustomItem(
                    itemsRef[0], targetCategory, text, System.currentTimeMillis());
            etCustom.setText("");
            persistAndNotify.run();
            rebuildRef[0].run();
        });

        rebuildRef[0].run();
        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
        dialog.show();
        return dialog;
    }

    @NonNull
    private static LinearLayout createChecklistRow(
            @NonNull Context context,
            @NonNull TravelChecklistHelper.ChecklistItem item,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Runnable onToggle,
            @Nullable Runnable onDelete
    ) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 46));
        row.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
        row.setClickable(true);
        row.setFocusable(true);
        UiMotionHelper.attachSpringPress(row);

        // Tactile circular check indicator
        TextView checkBox = new TextView(context);
        checkBox.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        checkBox.setGravity(Gravity.CENTER);
        checkBox.setText(item.checked ? "✓" : "");
        checkBox.setTextSize(12f);
        checkBox.setTypeface(null, Typeface.BOLD);
        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setShape(GradientDrawable.OVAL);
        if (item.checked) {
            int emerald = palette.isDark ? 0xFF1EC497 : 0xFF0F7B58;
            boxBg.setColor(emerald);
            checkBox.setTextColor(palette.isDark ? 0xFF0B1024 : Color.WHITE);
        } else {
            boxBg.setColor(Color.TRANSPARENT);
            boxBg.setStroke(Math.max(1, dp(context, 2)), palette.stroke);
            checkBox.setTextColor(palette.textSecondary);
        }
        checkBox.setBackground(boxBg);
        row.addView(checkBox, new LinearLayout.LayoutParams(dp(context, 22), dp(context, 22)));

        TextView tvText = new TextView(context);
        tvText.setText(item.title);
        tvText.setTextSize(13.5f);
        tvText.setTextColor(item.checked ? palette.textSecondary : palette.textPrimary);
        if (item.checked) {
            tvText.setPaintFlags(tvText.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.setMarginStart(dp(context, 11));
        row.addView(tvText, textLp);

        TextView tvCat = new TextView(context);
        tvCat.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        boolean isShot = TravelChecklistHelper.CATEGORY_SHOT.equals(item.category);
        tvCat.setText(isShot ? "机位" : "装备");
        tvCat.setTextSize(10f);
        tvCat.setTypeface(null, Typeface.BOLD);
        tvCat.setPadding(dp(context, 7), dp(context, 2), dp(context, 7), dp(context, 2));
        GradientDrawable catBg = new GradientDrawable();
        catBg.setCornerRadius(dp(context, 999));
        catBg.setColor(isShot ? palette.softPrimaryBg : palette.surfaceElevated);
        catBg.setStroke(Math.max(1, dp(context, 1)), palette.stroke);
        tvCat.setBackground(catBg);
        tvCat.setTextColor(isShot ? (palette.isDark ? palette.primary : palette.primaryButtonBg) : palette.textSecondary);
        row.addView(tvCat);

        if (onDelete != null) {
            TextView tvDel = new TextView(context);
            tvDel.setText("×");
            tvDel.setTextSize(16f);
            tvDel.setTypeface(null, Typeface.BOLD);
            tvDel.setTextColor(palette.textSecondary);
            tvDel.setPadding(dp(context, 10), dp(context, 4), dp(context, 4), dp(context, 4));
            tvDel.setContentDescription("删除自定义清单项");
            tvDel.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                onDelete.run();
            });
            row.addView(tvDel);
        }

        row.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            onToggle.run();
        });
        return row;
    }

    @NonNull
    private static MaterialButton createFilterChip(
            @NonNull Context context,
            @NonNull String text,
            @NonNull AppThemeStyler.Palette palette
    ) {
        MaterialButton btn = new MaterialButton(context);
        btn.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setTextSize(11.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(context, 999));
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setElevation(0f);
        btn.setStateListAnimator(null);
        btn.setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4));
        UiMotionHelper.attachSpringPress(btn);
        styleFilterChip(btn, false, palette);
        return btn;
    }

    private static void styleFilterChip(
            @NonNull MaterialButton btn,
            boolean active,
            @NonNull AppThemeStyler.Palette palette
    ) {
        int accent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        btn.setBackgroundTintList(ColorStateList.valueOf(active ? palette.softPrimaryBg : palette.surfaceElevated));
        btn.setTextColor(active ? accent : palette.textSecondary);
        btn.setStrokeWidth(Math.max(1, dp(btn.getContext(), 1)));
        btn.setStrokeColor(ColorStateList.valueOf(active ? accent : palette.stroke));
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
