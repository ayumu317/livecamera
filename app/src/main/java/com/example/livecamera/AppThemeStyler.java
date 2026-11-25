package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Unified anime-inspired theme & night-pilgrimage palette engine shared across all Activities.
 */
public final class AppThemeStyler {

    public static final String PREF_COLOR_THEME = "color_theme";
    public static final String THEME_DEFAULT = "default";
    public static final String THEME_MINT = "mint";
    public static final String THEME_WARM = "warm";
    public static final String THEME_DARK = "dark";

    public static final class Palette {
        public final String key;
        public final boolean isDark;
        public final int primary;
        public final int secondaryAccent;
        public final int softPrimaryBg;
        public final int surface;
        public final int surfaceElevated;
        public final int stroke;
        public final int textPrimary;
        public final int textSecondary;
        public final int textBody;
        public final int placeholderBg;
        public final int disabledBg;
        public final int disabledText;

        Palette(
                String key,
                boolean isDark,
                int primary,
                int secondaryAccent,
                int softPrimaryBg,
                int surface,
                int surfaceElevated,
                int stroke,
                int textPrimary,
                int textSecondary,
                int textBody,
                int placeholderBg,
                int disabledBg,
                int disabledText
        ) {
            this.key = key;
            this.isDark = isDark;
            this.primary = primary;
            this.secondaryAccent = secondaryAccent;
            this.softPrimaryBg = softPrimaryBg;
            this.surface = surface;
            this.surfaceElevated = surfaceElevated;
            this.stroke = stroke;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.textBody = textBody;
            this.placeholderBg = placeholderBg;
            this.disabledBg = disabledBg;
            this.disabledText = disabledText;
        }
    }

    private AppThemeStyler() {
    }

    @NonNull
    public static String getSavedThemeKey(@NonNull Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
                TourManagementBackendConfig.PREFS_NAME,
                Context.MODE_PRIVATE
        );
        String value = prefs.getString(PREF_COLOR_THEME, THEME_DEFAULT);
        if (THEME_MINT.equals(value) || THEME_WARM.equals(value) || THEME_DARK.equals(value)) {
            return value;
        }
        return THEME_DEFAULT;
    }

    @NonNull
    public static Palette resolvePalette(@NonNull Context context) {
        return paletteForKey(getSavedThemeKey(context));
    }

    @NonNull
    public static Palette paletteForKey(String themeKey) {
        if (THEME_MINT.equals(themeKey)) {
            return new Palette(
                    THEME_MINT,
                    false,
                    Color.parseColor("#0FA39B"),
                    Color.parseColor("#38BDF8"),
                    Color.parseColor("#E0F7F5"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#F5FCFB"),
                    Color.parseColor("#C7EAE6"),
                    Color.parseColor("#132A2E"),
                    Color.parseColor("#547278"),
                    Color.parseColor("#2E4B52"),
                    Color.parseColor("#E3F3F1"),
                    Color.parseColor("#D9E8E6"),
                    Color.parseColor("#6E888E")
            );
        }
        if (THEME_WARM.equals(themeKey)) {
            return new Palette(
                    THEME_WARM,
                    false,
                    Color.parseColor("#E86A33"),
                    Color.parseColor("#F59E0B"),
                    Color.parseColor("#FFF0E6"),
                    Color.parseColor("#FFFEFC"),
                    Color.parseColor("#FFF9F3"),
                    Color.parseColor("#F0DCC8"),
                    Color.parseColor("#2C1D15"),
                    Color.parseColor("#7A5E4E"),
                    Color.parseColor("#4F392D"),
                    Color.parseColor("#F6EAE0"),
                    Color.parseColor("#ECE0D5"),
                    Color.parseColor("#8C7365")
            );
        }
        if (THEME_DARK.equals(themeKey)) {
            return new Palette(
                    THEME_DARK,
                    true,
                    Color.parseColor("#7C8CFF"),
                    Color.parseColor("#FF7AB6"),
                    Color.parseColor("#252E4D"),
                    Color.parseColor("#171E35"),
                    Color.parseColor("#1E2744"),
                    Color.parseColor("#2F3B63"),
                    Color.parseColor("#F2F5FF"),
                    Color.parseColor("#9BA7C9"),
                    Color.parseColor("#CBD5F2"),
                    Color.parseColor("#222B4A"),
                    Color.parseColor("#262F4D"),
                    Color.parseColor("#6F7C9E")
            );
        }
        return new Palette(
                THEME_DEFAULT,
                false,
                Color.parseColor("#5B6CFF"),
                Color.parseColor("#FF6B9D"),
                Color.parseColor("#ECEFFF"),
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#F8FAFF"),
                Color.parseColor("#DCE3FA"),
                Color.parseColor("#181D31"),
                Color.parseColor("#64708D"),
                Color.parseColor("#3E4863"),
                Color.parseColor("#E9EEFB"),
                Color.parseColor("#DEE4F4"),
                Color.parseColor("#6E7894")
        );
    }

    public static void applyStatusBarMode(@NonNull AppCompatActivity activity, @NonNull Palette palette) {
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(
                activity.getWindow(),
                activity.getWindow().getDecorView()
        );
        controller.setAppearanceLightStatusBars(!palette.isDark);
        controller.setAppearanceLightNavigationBars(!palette.isDark);
    }

    public static void applyToSecondaryScreen(@NonNull AppCompatActivity activity, @NonNull View rootView) {
        Palette palette = resolvePalette(activity);
        applyStatusBarMode(activity, palette);
        rootView.setBackgroundResource(palette.isDark
                ? R.drawable.bg_journey_dark
                : R.drawable.bg_journey_page);
        tintViewHierarchy(rootView, palette, dp(activity, 16));
    }

    public static void applyToBottomSheet(@NonNull Context context, @NonNull View sheetRoot) {
        Palette palette = resolvePalette(context);
        int radius = dp(context, 28);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadii(new float[] {radius, radius, radius, radius, 0, 0, 0, 0});
        bg.setColor(palette.surface);
        sheetRoot.setBackground(bg);
        tintViewHierarchy(sheetRoot, palette, dp(context, 16));
    }

    private static void tintViewHierarchy(@NonNull View view, @NonNull Palette palette, int fieldRadiusPx) {
        Object tag = view.getTag();
        if ("keep_style".equals(tag)) {
            return;
        }
        if (view instanceof MaterialCardView) {
            MaterialCardView card = (MaterialCardView) view;
            card.setCardBackgroundColor(palette.surface);
            card.setStrokeColor(palette.stroke);
        } else if (view instanceof MaterialButton) {
            styleSecondaryButton((MaterialButton) view, palette);
            return;
        } else if (view instanceof TextInputLayout) {
            TextInputLayout inputLayout = (TextInputLayout) view;
            inputLayout.setEndIconTintList(ColorStateList.valueOf(palette.primary));
        } else if (view instanceof EditText) {
            EditText editText = (EditText) view;
            editText.setTextColor(palette.textPrimary);
            editText.setHintTextColor(palette.textSecondary);
            GradientDrawable fieldBg = new GradientDrawable();
            fieldBg.setShape(GradientDrawable.RECTANGLE);
            fieldBg.setCornerRadius(fieldRadiusPx);
            fieldBg.setColor(palette.surfaceElevated);
            fieldBg.setStroke(Math.max(1, fieldRadiusPx / 14), palette.stroke);
            editText.setBackground(fieldBg);
            return;
        } else if (view instanceof ProgressBar) {
            ((ProgressBar) view).setIndeterminateTintList(ColorStateList.valueOf(palette.primary));
            return;
        } else if (view instanceof TextView) {
            TextView tv = (TextView) view;
            int id = tv.getId();
            if (id == R.id.tvSettingValue || id == R.id.tvRecordTime || id == R.id.tvDetailLocation) {
                tv.setTextColor(palette.primary);
            } else if ("›".equals(tv.getText().toString())) {
                tv.setTextColor(palette.primary);
            } else if (tv.getTypeface() != null && tv.getTypeface().isBold()) {
                tv.setTextColor(palette.textPrimary);
            } else if (tv.getTextSize() <= tv.getResources().getDisplayMetrics().scaledDensity * 13.6f) {
                tv.setTextColor(palette.textSecondary);
            } else {
                tv.setTextColor(palette.textBody);
            }
            if (id == R.id.tvAccountFeedback && tv.getBackground() != null) {
                GradientDrawable bannerBg = new GradientDrawable();
                bannerBg.setShape(GradientDrawable.RECTANGLE);
                bannerBg.setCornerRadius(fieldRadiusPx);
                bannerBg.setColor(palette.softPrimaryBg);
                bannerBg.setStroke(Math.max(1, fieldRadiusPx / 14), palette.stroke);
                tv.setBackground(bannerBg);
                tv.setTextColor(palette.textPrimary);
            }
            return;
        }

        if (view.getId() == R.id.layoutAccountLoading) {
            GradientDrawable loadingBg = new GradientDrawable();
            loadingBg.setShape(GradientDrawable.RECTANGLE);
            loadingBg.setCornerRadius(fieldRadiusPx);
            loadingBg.setColor(palette.softPrimaryBg);
            loadingBg.setStroke(Math.max(1, fieldRadiusPx / 14), palette.stroke);
            view.setBackground(loadingBg);
        }

        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                tintViewHierarchy(group.getChildAt(i), palette, fieldRadiusPx);
            }
        }
    }

    private static void styleSecondaryButton(@NonNull MaterialButton button, @NonNull Palette palette) {
        int id = button.getId();
        if (id == R.id.btnDeleteRecord || id == R.id.btnDetailDelete) {
            return;
        }
        boolean isPrimaryFilled = id == R.id.btnAccountLogin
                || id == R.id.btnProfileSave
                || id == R.id.btnDiaryEmptyAction
                || id == R.id.btnTravelPlanAddPlace
                || id == R.id.btnDetailClose;
        if (isPrimaryFilled) {
            int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
            button.setBackgroundTintList(new ColorStateList(
                    states,
                    new int[] {palette.disabledBg, palette.primary}
            ));
            ColorStateList fg = new ColorStateList(
                    states,
                    new int[] {palette.disabledText, Color.WHITE}
            );
            button.setTextColor(fg);
            button.setIconTint(fg);
        } else {
            button.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            button.setTextColor(palette.primary);
            button.setIconTint(ColorStateList.valueOf(palette.primary));
            if (button.getStrokeWidth() > 0) {
                button.setStrokeColor(ColorStateList.valueOf(palette.stroke));
            }
        }
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
