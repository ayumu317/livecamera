package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Shared 5-theme WCAG AA dialog & inline form styling utility aligned with DESIGN.md
 * ("Clear-Sky Journal · 24dp Rounded Surface · 1dp Hairline Stroke · Soft Pill Controls").
 * Upgrades Codex Rounds 1-4 modal forms and authorization dialogs (TravelFieldActions,
 * AgentAssistantController backup chooser, AgentModelPickerSheet connectivity test)
 * without altering any dialog title, message, hint, item text, button label, or API behavior.
 */
final class PilgrimThemedDialogHelper {

    private PilgrimThemedDialogHelper() {
    }

    @NonNull
    static Context themedContext(@NonNull Context host) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(host);
        ContextThemeWrapper themed = new ContextThemeWrapper(
                host,
                palette.isDark
                        ? com.google.android.material.R.style.Theme_Material3_Dark_NoActionBar
                        : com.google.android.material.R.style.Theme_Material3_Light_NoActionBar
        );
        Configuration config = new Configuration(host.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (palette.isDark ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        themed.applyOverrideConfiguration(config);
        return themed;
    }

    @NonNull
    static MaterialAlertDialogBuilder createBuilder(@NonNull Context host, @Nullable CharSequence title) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(themedContext(host));
        if (title != null) {
            builder.setTitle(title);
        }
        return builder;
    }

    @NonNull
    static AlertDialog showStyled(@NonNull Context host, @NonNull MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = builder.show();
        applyDialogSurface(host, dialog);
        return dialog;
    }

    static void applyDialogSurface(@NonNull Context host, @NonNull AlertDialog dialog) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(host);
        int accent = readableAccent(palette);

        if (dialog.getWindow() != null) {
            GradientDrawable panel = new GradientDrawable();
            panel.setShape(GradientDrawable.RECTANGLE);
            panel.setCornerRadius(dp(host, 24));
            panel.setColor(palette.surface);
            panel.setStroke(Math.max(1, dp(host, 1)), palette.stroke);
            dialog.getWindow().setBackgroundDrawable(panel);
            if (host instanceof Activity) {
                int screenWidth = host.getResources().getDisplayMetrics().widthPixels;
                int targetWidth = Math.min(dp(host, 500), Math.max(dp(host, 280), screenWidth - dp(host, 32)));
                dialog.getWindow().setLayout(targetWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        }

        TextView tvTitle = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (tvTitle != null) {
            tvTitle.setTextColor(palette.textPrimary);
            tvTitle.setTextSize(17f);
            tvTitle.setTypeface(null, Typeface.BOLD);
        }

        TextView tvMessage = dialog.findViewById(android.R.id.message);
        if (tvMessage != null) {
            tvMessage.setTextColor(palette.textBody);
            tvMessage.setTextSize(13.5f);
            tvMessage.setLineSpacing(dp(host, 3), 1f);
        }

        Button positive = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        if (positive != null) {
            positive.setAllCaps(false);
            positive.setTypeface(null, Typeface.BOLD);
            positive.setTextColor(accent);
        }

        Button negative = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
        if (negative != null) {
            negative.setAllCaps(false);
            negative.setTextColor(palette.textSecondary);
        }

        Button neutral = dialog.getButton(DialogInterface.BUTTON_NEUTRAL);
        if (neutral != null) {
            neutral.setAllCaps(false);
            neutral.setTypeface(null, Typeface.BOLD);
            neutral.setTextColor(accent);
        }
    }

    @NonNull
    static LinearLayout createFormContainer(@NonNull Context host) {
        LinearLayout form = new LinearLayout(themedContext(host));
        form.setOrientation(LinearLayout.VERTICAL);
        int hPad = dp(host, 20);
        int vPad = dp(host, 8);
        form.setPadding(hPad, vPad, hPad, vPad);
        return form;
    }

    @NonNull
    static TextView createInfoCard(
            @NonNull Context host,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull CharSequence text
    ) {
        TextView card = new TextView(host);
        card.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        card.setText(text);
        card.setTextSize(12.5f);
        card.setTextColor(palette.textBody);
        card.setLineSpacing(dp(host, 3), 1f);
        card.setPadding(dp(host, 12), dp(host, 10), dp(host, 12), dp(host, 10));

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(host, 16));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(host, 1)), palette.stroke);
        card.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(host, 8);
        card.setLayoutParams(lp);
        return card;
    }

    @NonNull
    static TextView createAccentHintCard(
            @NonNull Context host,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull CharSequence text
    ) {
        TextView hint = new TextView(host);
        hint.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        hint.setText(text);
        hint.setTextSize(12.5f);
        hint.setTextColor(readableAccent(palette));
        hint.setLineSpacing(dp(host, 2), 1f);
        hint.setPadding(dp(host, 12), dp(host, 9), dp(host, 12), dp(host, 9));

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(host, 14));
        bg.setColor(palette.softPrimaryBg);
        bg.setStroke(Math.max(1, dp(host, 1)), withAlpha(palette.primary, palette.isDark ? 110 : 72));
        hint.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(host, 8);
        hint.setLayoutParams(lp);
        return hint;
    }

    @NonNull
    static TextView createFieldLabel(
            @NonNull Context host,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String label
    ) {
        TextView tv = new TextView(host);
        tv.setText(label);
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(host, 8);
        lp.bottomMargin = dp(host, 4);
        tv.setLayoutParams(lp);
        return tv;
    }

    @NonNull
    static EditText createRoundedInput(
            @NonNull Context host,
            @NonNull AppThemeStyler.Palette palette,
            @Nullable String initialValue,
            @Nullable String hint
    ) {
        EditText field = new EditText(themedContext(host));
        field.setSingleLine(true);
        if (initialValue != null) {
            field.setText(initialValue);
        }
        if (hint != null) {
            field.setHint(hint);
        }
        field.setMinHeight(dp(host, 44));
        field.setTextSize(14f);
        field.setTextColor(palette.textPrimary);
        field.setHintTextColor(withAlpha(palette.textSecondary, palette.isDark ? 190 : 170));
        field.setPadding(dp(host, 13), dp(host, 10), dp(host, 13), dp(host, 10));

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(host, 14));
        bg.setColor(palette.surfaceElevated);
        bg.setStroke(Math.max(1, dp(host, 1)), palette.stroke);
        field.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(host, 6);
        field.setLayoutParams(lp);
        return field;
    }

    @NonNull
    static MaterialButton createSoftPillButton(
            @NonNull Context host,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull String text
    ) {
        MaterialButton btn = new MaterialButton(themedContext(host));
        btn.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextSize(12.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setCornerRadius(dp(host, 14));
        btn.setMinHeight(dp(host, 38));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setElevation(0f);
        btn.setStateListAnimator(null);
        btn.setPadding(dp(host, 14), dp(host, 6), dp(host, 14), dp(host, 6));
        btn.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
        btn.setTextColor(readableAccent(palette));
        btn.setStrokeWidth(Math.max(1, dp(host, 1)));
        btn.setStrokeColor(ColorStateList.valueOf(withAlpha(palette.primary, palette.isDark ? 110 : 72)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(host, 6);
        btn.setLayoutParams(lp);
        UiMotionHelper.attachSpringPress(btn);
        return btn;
    }

    @NonNull
    static LinearLayout wrapImagePreview(
            @NonNull Context host,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull Bitmap bitmap,
            @NonNull String contentDescription
    ) {
        LinearLayout frame = createFormContainer(host);
        ImageView view = new ImageView(host);
        view.setImageBitmap(bitmap);
        view.setAdjustViewBounds(true);
        view.setContentDescription(contentDescription);
        GradientDrawable border = new GradientDrawable();
        border.setCornerRadius(dp(host, 14));
        border.setStroke(Math.max(1, dp(host, 1)), palette.stroke);
        view.setPadding(dp(host, 2), dp(host, 2), dp(host, 2), dp(host, 2));
        view.setBackground(border);
        frame.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return frame;
    }

    static int readableAccent(@NonNull AppThemeStyler.Palette palette) {
        return palette.isDark ? palette.primary : palette.primaryButtonBg;
    }

    static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
