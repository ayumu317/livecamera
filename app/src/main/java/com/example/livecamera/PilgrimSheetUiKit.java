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
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.CompoundButtonCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared theme-aware Material 3 UI building blocks, colors, and draft/activity utilities
 * used across the PilgrimV01 BottomSheet modules.
 */
final class PilgrimSheetUiKit {

    static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private PilgrimSheetUiKit() {
    }

    // =========================================================================
    // Pure Helper & Draft Mutation Utilities
    // =========================================================================

    static void openExternalUrl(@NonNull Activity activity, @NonNull String rawUrl) {
        String clean = rawUrl.trim();
        if (clean.isEmpty()) return;
        try {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(clean));
            activity.startActivity(browserIntent);
        } catch (Exception e) {
            Toast.makeText(activity, "无法打开外部来源链接", Toast.LENGTH_SHORT).show();
        }
    }

    static void upsertDraft(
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
    static PilgrimAssistantStore.WorkRouteDraft copyDraft(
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
    static List<TourAgentModels.AgentStopItem> removeStop(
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
    static String buildStopTimingText(@NonNull TourAgentModels.AgentStopItem stop) {
        int walk = stop.walkMinutes != null && stop.walkMinutes > 0 ? stop.walkMinutes : 12;
        int stay = stop.stayMinutes > 0 ? stop.stayMinutes : 20;
        return "步行约 " + walk + " 分钟 · 停留 " + stay + " 分钟";
    }


    @NonNull
    static String readTrimmed(@NonNull EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    static boolean isActivityUnavailable(@Nullable Activity activity) {
        return activity == null || activity.isFinishing() || activity.isDestroyed();
    }

    // =========================================================================
    // Theme-Aware Material 3 UI Building Blocks (5 Themes + Dark Mode)
    // =========================================================================

    @NonNull
    static LinearLayout createStyledSheetRoot(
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
    static LinearLayout createSectionHeader(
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
    static TextView createFieldLabel(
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
    static EditText createStyledInput(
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
    static MaterialCardView createTintedCard(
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
    static View createInfoBanner(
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
    static TextView createPillBadge(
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
    static TextView createSelectableChip(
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
    static TextView createTogglePill(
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
    static MaterialButton createPrimaryButton(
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

    static void applyPrimaryButtonState(
            @NonNull MaterialButton btn,
            @NonNull AppThemeStyler.Palette palette,
            boolean enabled
    ) {
        btn.setBackgroundTintList(ColorStateList.valueOf(enabled ? palette.primaryButtonBg : palette.disabledBg));
        btn.setTextColor(enabled ? palette.primaryButtonFg : palette.disabledText);
    }

    @NonNull
    static MaterialButton createSoftButton(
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
    static MaterialButton createOutlinedButton(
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
    static MaterialButton createAmberButton(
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
    static MaterialButton createCompactActionButton(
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

    static void styleCheckBox(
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

    static void styleMaterialSwitch(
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

    static int accentTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? palette.primary : palette.primaryButtonBg;
    }

    static int amberBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF2D2414 : 0xFFFFFBEB;
    }

    static int amberStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFB45309 : 0xFFFCD34D;
    }

    static int amberTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFFCD34D : 0xFFB45309;
    }

    static int amberBodyColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFFDE68A : 0xFF78350F;
    }

    static int emeraldBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF132B24 : 0xFFECFDF5;
    }

    static int emeraldStrokeColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF059669 : 0xFFA7F3D0;
    }

    static int emeraldTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF6EE7B7 : 0xFF047857;
    }

    static int emeraldBodyColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFA7F3D0 : 0xFF065F46;
    }

    static int dangerBgColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFF331B1E : 0xFFFEF2F2;
    }

    static int dangerTextColor(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? 0xFFF87171 : 0xFFDC2626;
    }

    static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    @NonNull
    static TextView createInlineStripPill(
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

}
