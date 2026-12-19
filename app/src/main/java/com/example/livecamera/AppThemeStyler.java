package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Unified anime-inspired theme & night-pilgrimage palette engine shared across all Activities.
 */
public final class AppThemeStyler {

    public static final String PREF_COLOR_THEME = "color_theme";
    public static final String THEME_SYSTEM = "system";
    public static final String THEME_DEFAULT = "default";
    public static final String THEME_MINT = "mint";
    public static final String THEME_WARM = "warm";
    public static final String THEME_DARK = "dark";

    public static final String TAG_KEEP_STYLE = "keep_style";
    public static final String TAG_SURFACE_ELEVATED = "surface_elevated";
    public static final String TAG_GROUPED_CARD = "grouped_card";
    public static final String TAG_SURFACE_INSET = "surface_inset";
    public static final String TAG_DIVIDER_HAIRLINE = "divider_hairline";
    public static final String TAG_SECONDARY_GLASS_HEADER = "secondary_glass_header";

    public interface OnOptionSelectedListener {
        void onSelected(@NonNull String value);
    }

    public static final class Palette {
        public final String key;
        public final boolean isDark;
        public final int primary;
        public final int primaryButtonBg;
        public final int primaryButtonFg;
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
                int primaryButtonBg,
                int primaryButtonFg,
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
            this.primaryButtonBg = primaryButtonBg;
            this.primaryButtonFg = primaryButtonFg;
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
        if (THEME_SYSTEM.equals(value)
                || THEME_MINT.equals(value)
                || THEME_WARM.equals(value)
                || THEME_DARK.equals(value)) {
            return value;
        }
        return THEME_DEFAULT;
    }

    public static boolean isSystemNightMode(@NonNull Context context) {
        int mode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    public static boolean isDarkTheme(@NonNull Context context) {
        return resolvePalette(context).isDark;
    }

    @NonNull
    public static Palette resolvePalette(@NonNull Context context) {
        return paletteForKey(context, getSavedThemeKey(context));
    }

    @NonNull
    public static Palette paletteForKey(@NonNull Context context, String themeKey) {
        if (THEME_SYSTEM.equals(themeKey)) {
            return paletteForKey(isSystemNightMode(context) ? THEME_DARK : THEME_DEFAULT);
        }
        return paletteForKey(themeKey);
    }

    @NonNull
    public static Palette paletteForKey(String themeKey) {
        if (THEME_MINT.equals(themeKey)) {
            return new Palette(
                    THEME_MINT,
                    false,
                    Color.parseColor("#0FA39B"),
                    Color.parseColor("#0B7A74"),
                    Color.WHITE,
                    Color.parseColor("#38BDF8"),
                    Color.parseColor("#E0F7F5"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#F5FCFB"),
                    Color.parseColor("#C7EAE6"),
                    Color.parseColor("#132A2E"),
                    Color.parseColor("#4A666C"),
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
                    Color.parseColor("#BA4A1B"),
                    Color.WHITE,
                    Color.parseColor("#F59E0B"),
                    Color.parseColor("#FFF0E6"),
                    Color.parseColor("#FFFEFC"),
                    Color.parseColor("#FFF9F3"),
                    Color.parseColor("#F0DCC8"),
                    Color.parseColor("#2C1D15"),
                    Color.parseColor("#6E5344"),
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
                    Color.parseColor("#7C8CFF"),
                    Color.parseColor("#0B1024"),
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
                Color.parseColor("#4758EB"),
                Color.WHITE,
                Color.parseColor("#FF6B9D"),
                Color.parseColor("#ECEFFF"),
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#F8FAFF"),
                Color.parseColor("#DCE3FA"),
                Color.parseColor("#181D31"),
                Color.parseColor("#56627F"),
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

    public static void bindSecondaryHeader(
            @NonNull AppCompatActivity activity,
            @NonNull View headerRoot,
            @NonNull String title,
            @Nullable String subtitle,
            @Nullable String badgeText
    ) {
        Palette palette = resolvePalette(activity);
        if (TAG_SECONDARY_GLASS_HEADER.equals(headerRoot.getTag())) {
            headerRoot.setBackgroundResource(palette.isDark
                    ? R.drawable.bg_secondary_glass_header_dark
                    : R.drawable.bg_secondary_glass_header);
        }

        View backBtn = headerRoot.findViewById(R.id.btnSecondaryBack);
        if (backBtn != null) {
            backBtn.setOnClickListener(v -> activity.finish());
            UiMotionHelper.attachSpringPress(backBtn);
            if (backBtn instanceof MaterialButton) {
                styleSecondaryButton((MaterialButton) backBtn, palette);
            }
        }

        View titleView = headerRoot.findViewById(R.id.tvSecondaryHeaderTitle);
        if (titleView instanceof TextView) {
            TextView tvTitle = (TextView) titleView;
            tvTitle.setText(title);
            tvTitle.setTextColor(palette.textPrimary);
        }

        View subtitleView = headerRoot.findViewById(R.id.tvSecondaryHeaderSubtitle);
        if (subtitleView instanceof TextView) {
            TextView tvSubtitle = (TextView) subtitleView;
            String cleanedSubtitle = subtitle == null ? "" : subtitle.trim();
            if (cleanedSubtitle.isEmpty()) {
                tvSubtitle.setVisibility(View.GONE);
            } else {
                tvSubtitle.setText(cleanedSubtitle);
                tvSubtitle.setTextColor(palette.textSecondary);
                tvSubtitle.setVisibility(View.VISIBLE);
            }
        }

        View badgeView = headerRoot.findViewById(R.id.tvSecondaryHeaderBadge);
        if (badgeView instanceof TextView) {
            TextView tvBadge = (TextView) badgeView;
            String cleanedBadge = badgeText == null ? "" : badgeText.trim();
            if (cleanedBadge.isEmpty()) {
                tvBadge.setVisibility(View.GONE);
            } else {
                tvBadge.setText(cleanedBadge);
                styleSecondaryHeaderBadge(tvBadge, palette);
                tvBadge.setVisibility(View.VISIBLE);
            }
        }
    }

    private static void tintViewHierarchy(@NonNull View view, @NonNull Palette palette, int fieldRadiusPx) {
        Object tag = view.getTag();
        if (TAG_KEEP_STYLE.equals(tag)) {
            return;
        }
        if (TAG_SECONDARY_GLASS_HEADER.equals(tag)) {
            view.setBackgroundResource(palette.isDark
                    ? R.drawable.bg_secondary_glass_header_dark
                    : R.drawable.bg_secondary_glass_header);
        } else if (TAG_DIVIDER_HAIRLINE.equals(tag)) {
            int dividerColor = withAlpha(palette.stroke, palette.isDark ? 115 : 140);
            Drawable background = view.getBackground();
            if (background == null || background instanceof ColorDrawable) {
                view.setBackgroundColor(dividerColor);
            } else {
                view.setBackgroundTintList(ColorStateList.valueOf(dividerColor));
            }
            return;
        }

        if (view instanceof MaterialCardView) {
            MaterialCardView card = (MaterialCardView) view;
            int oneDp = Math.max(1, dp(card.getContext(), 1));
            if (TAG_SURFACE_ELEVATED.equals(tag)) {
                card.setCardBackgroundColor(palette.surface);
                card.setStrokeColor(palette.stroke);
                card.setStrokeWidth(oneDp);
                card.setCardElevation(dp(card.getContext(), palette.isDark ? 3 : 4));
            } else if (TAG_GROUPED_CARD.equals(tag)) {
                card.setCardBackgroundColor(palette.surface);
                card.setStrokeColor(withAlpha(palette.stroke, palette.isDark ? 200 : 215));
                card.setStrokeWidth(oneDp);
                card.setCardElevation(0f);
            } else if (TAG_SURFACE_INSET.equals(tag)) {
                card.setCardBackgroundColor(palette.surfaceElevated);
                card.setStrokeColor(withAlpha(palette.stroke, palette.isDark ? 180 : 210));
                card.setStrokeWidth(oneDp);
                card.setCardElevation(0f);
            } else {
                card.setCardBackgroundColor(palette.surface);
                card.setStrokeColor(palette.stroke);
            }
        } else if (TAG_SURFACE_INSET.equals(tag)) {
            GradientDrawable insetBg = new GradientDrawable();
            insetBg.setShape(GradientDrawable.RECTANGLE);
            insetBg.setCornerRadius(dp(view.getContext(), 16));
            insetBg.setColor(palette.surfaceElevated);
            insetBg.setStroke(
                    Math.max(1, dp(view.getContext(), 1)),
                    withAlpha(palette.stroke, palette.isDark ? 180 : 210)
            );
            view.setBackground(insetBg);
        } else if (view instanceof MaterialSwitch) {
            styleMaterialSwitch((MaterialSwitch) view, palette);
            return;
        } else if (view instanceof MaterialButton) {
            styleSecondaryButton((MaterialButton) view, palette);
            return;
        } else if (view instanceof TextInputLayout) {
            TextInputLayout inputLayout = (TextInputLayout) view;
            inputLayout.setEndIconTintList(ColorStateList.valueOf(palette.primary));
            inputLayout.setStartIconTintList(ColorStateList.valueOf(palette.textSecondary));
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
            if (id == R.id.tvSecondaryHeaderBadge) {
                styleSecondaryHeaderBadge(tv, palette);
                return;
            }
            if (id == R.id.tvSecondaryHeaderTitle) {
                tv.setTextColor(palette.textPrimary);
                return;
            }
            if (id == R.id.tvSecondaryHeaderSubtitle) {
                tv.setTextColor(palette.textSecondary);
                return;
            }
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

    private static void styleMaterialSwitch(@NonNull MaterialSwitch materialSwitch, @NonNull Palette palette) {
        int[][] states = {
                new int[] {-android.R.attr.state_enabled},
                new int[] {android.R.attr.state_checked},
                new int[] {}
        };
        int uncheckedTrack = palette.isDark ? palette.surfaceElevated : palette.disabledBg;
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

    private static void styleSecondaryHeaderBadge(@NonNull TextView badgeView, @NonNull Palette palette) {
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setShape(GradientDrawable.RECTANGLE);
        pillBg.setCornerRadius(dp(badgeView.getContext(), 999));
        pillBg.setColor(palette.softPrimaryBg);
        pillBg.setStroke(
                Math.max(1, dp(badgeView.getContext(), 1)),
                withAlpha(palette.primary, palette.isDark ? 96 : 64)
        );
        badgeView.setBackground(pillBg);
        badgeView.setTextColor(palette.primary);
    }

    public static void stylePrimaryFilledButton(@NonNull MaterialButton button, @NonNull Palette palette) {
        int[][] states = {new int[] {-android.R.attr.state_enabled}, new int[] {}};
        button.setBackgroundTintList(new ColorStateList(
                states,
                new int[] {palette.disabledBg, palette.primaryButtonBg}
        ));
        ColorStateList fg = new ColorStateList(
                states,
                new int[] {palette.disabledText, palette.primaryButtonFg}
        );
        button.setTextColor(fg);
        button.setIconTint(fg);
    }

    private static void styleSecondaryButton(@NonNull MaterialButton button, @NonNull Palette palette) {
        int id = button.getId();
        if (id == R.id.btnDeleteRecord || id == R.id.btnDetailDelete) {
            return;
        }
        if (id == R.id.btnSecondaryBack) {
            int fill = palette.isDark
                    ? withAlpha(palette.surfaceElevated, 215)
                    : withAlpha(Color.WHITE, 218);
            int border = withAlpha(palette.stroke, palette.isDark ? 230 : 210);
            button.setBackgroundTintList(ColorStateList.valueOf(fill));
            button.setTextColor(palette.primary);
            button.setIconTint(ColorStateList.valueOf(palette.primary));
            button.setStrokeWidth(Math.max(1, dp(button.getContext(), 1)));
            button.setStrokeColor(ColorStateList.valueOf(border));
            button.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 42)));
            return;
        }
        boolean isPrimaryFilled = id == R.id.btnAccountLogin
                || id == R.id.btnProfileSave
                || id == R.id.btnDiaryEmptyAction
                || id == R.id.btnTravelPlanAddPlace
                || id == R.id.btnDetailClose;
        if (isPrimaryFilled) {
            stylePrimaryFilledButton(button, palette);
        } else {
            button.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            button.setTextColor(palette.primary);
            button.setIconTint(ColorStateList.valueOf(palette.primary));
            if (button.getStrokeWidth() > 0) {
                button.setStrokeColor(ColorStateList.valueOf(palette.stroke));
            }
        }
    }

    public static void showChoiceBottomSheet(
            @NonNull AppCompatActivity activity,
            @NonNull String title,
            @NonNull String subtitle,
            @NonNull String[] labels,
            @NonNull String[] descriptions,
            @NonNull String[] values,
            @NonNull String currentValue,
            @NonNull OnOptionSelectedListener listener
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Palette palette = resolvePalette(activity);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LinearLayout root = createSheetRoot(activity, palette, title, subtitle);
        LinearLayout optionsContainer = createSheetScrollContainer(activity, root);

        for (int i = 0; i < labels.length && i < values.length; i++) {
            final String value = values[i];
            boolean selected = value.equals(currentValue);
            MaterialCardView optionCard = createOptionCard(activity, palette, selected);
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));

            LinearLayout texts = new LinearLayout(activity);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView tvLabel = new TextView(activity);
            tvLabel.setText(labels[i]);
            tvLabel.setTextColor(selected ? palette.primary : palette.textPrimary);
            tvLabel.setTextSize(15.5f);
            tvLabel.setTypeface(tvLabel.getTypeface(), android.graphics.Typeface.BOLD);
            texts.addView(tvLabel);

            if (i < descriptions.length && descriptions[i] != null && !descriptions[i].isEmpty()) {
                TextView tvDesc = new TextView(activity);
                tvDesc.setText(descriptions[i]);
                tvDesc.setTextColor(palette.textSecondary);
                tvDesc.setTextSize(12.5f);
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dLp.topMargin = dp(activity, 3);
                texts.addView(tvDesc, dLp);
            }
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView badge = new TextView(activity);
            badge.setText(selected ? "✦ 当前" : "选择");
            badge.setTextColor(selected ? palette.primaryButtonFg : palette.primary);
            badge.setTextSize(12f);
            badge.setTypeface(badge.getTypeface(), android.graphics.Typeface.BOLD);
            badge.setPadding(dp(activity, 10), dp(activity, 5), dp(activity, 10), dp(activity, 5));
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(dp(activity, 99));
            badgeBg.setColor(selected ? palette.primaryButtonBg : palette.softPrimaryBg);
            badge.setBackground(badgeBg);
            row.addView(badge);

            optionCard.addView(row);
            UiMotionHelper.attachSpringPress(optionCard);
            optionCard.setOnClickListener(v -> {
                UiMotionHelper.tick(v);
                dialog.dismiss();
                listener.onSelected(value);
            });
            optionsContainer.addView(optionCard);
        }

        presentBottomSheet(dialog, root);
    }

    public static void showConfirmBottomSheet(
            @NonNull Context context,
            @NonNull String title,
            @Nullable String message,
            @NonNull String positiveLabel,
            @NonNull String negativeLabel,
            boolean destructive,
            @Nullable Runnable onConfirm
    ) {
        if (context instanceof android.app.Activity) {
            android.app.Activity activity = (android.app.Activity) context;
            if (activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
        }
        Palette palette = resolvePalette(context);
        BottomSheetDialog dialog = new BottomSheetDialog(context);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 24));

        View handle = new View(context);
        handle.setTag(TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(context, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(context, 42), dp(context, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(context, 16);
        root.addView(handle, hLp);

        if (destructive) {
            TextView tvBadge = new TextView(context);
            tvBadge.setTag(TAG_KEEP_STYLE);
            tvBadge.setText("操作不可撤销");
            tvBadge.setTextSize(11.5f);
            tvBadge.setTypeface(tvBadge.getTypeface(), android.graphics.Typeface.BOLD);
            tvBadge.setTextColor(palette.isDark
                    ? Color.parseColor("#FCA5A5")
                    : Color.parseColor("#D92D20"));
            tvBadge.setPadding(dp(context, 10), dp(context, 4), dp(context, 10), dp(context, 4));
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setShape(GradientDrawable.RECTANGLE);
            badgeBg.setCornerRadius(dp(context, 999));
            badgeBg.setColor(palette.isDark
                    ? Color.parseColor("#3A191D")
                    : Color.parseColor("#FFF1F0"));
            badgeBg.setStroke(
                    Math.max(1, dp(context, 1)),
                    palette.isDark
                            ? Color.parseColor("#7A271A")
                            : Color.parseColor("#FECDC9")
            );
            tvBadge.setBackground(badgeBg);
            LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            badgeLp.bottomMargin = dp(context, 10);
            root.addView(tvBadge, badgeLp);
        }

        TextView tvTitle = new TextView(context);
        tvTitle.setTag(TAG_KEEP_STYLE);
        tvTitle.setText(title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(tvTitle);

        String cleanedMessage = message == null ? "" : message.trim();
        if (!cleanedMessage.isEmpty()) {
            TextView tvMessage = new TextView(context);
            tvMessage.setTag(TAG_KEEP_STYLE);
            tvMessage.setText(cleanedMessage);
            tvMessage.setTextColor(palette.textBody);
            tvMessage.setTextSize(14.5f);
            tvMessage.setLineSpacing(dp(context, 4), 1f);
            LinearLayout.LayoutParams msgLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            msgLp.topMargin = dp(context, 8);
            root.addView(tvMessage, msgLp);
        }

        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        footerLp.topMargin = dp(context, 22);

        MaterialButton btnNegative = new MaterialButton(
                context,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
        );
        btnNegative.setTag(TAG_KEEP_STYLE);
        btnNegative.setText(negativeLabel);
        btnNegative.setAllCaps(false);
        btnNegative.setTextSize(14f);
        btnNegative.setTypeface(btnNegative.getTypeface(), android.graphics.Typeface.BOLD);
        btnNegative.setCornerRadius(dp(context, 16));
        btnNegative.setInsetTop(0);
        btnNegative.setInsetBottom(0);
        btnNegative.setMinHeight(dp(context, 44));
        btnNegative.setMinimumHeight(dp(context, 44));
        btnNegative.setBackgroundTintList(ColorStateList.valueOf(palette.surfaceElevated));
        btnNegative.setTextColor(palette.textPrimary);
        btnNegative.setStrokeWidth(Math.max(1, dp(context, 1)));
        btnNegative.setStrokeColor(ColorStateList.valueOf(palette.stroke));
        btnNegative.setRippleColor(ColorStateList.valueOf(withAlpha(palette.primary, 28)));
        LinearLayout.LayoutParams negLp = new LinearLayout.LayoutParams(0, dp(context, 44), 1f);
        negLp.setMarginEnd(dp(context, 10));
        UiMotionHelper.attachSpringPress(btnNegative);
        btnNegative.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        footer.addView(btnNegative, negLp);

        MaterialButton btnPositive = new MaterialButton(context);
        btnPositive.setTag(TAG_KEEP_STYLE);
        btnPositive.setText(positiveLabel);
        btnPositive.setAllCaps(false);
        btnPositive.setTextSize(14f);
        btnPositive.setTypeface(btnPositive.getTypeface(), android.graphics.Typeface.BOLD);
        btnPositive.setCornerRadius(dp(context, 16));
        btnPositive.setInsetTop(0);
        btnPositive.setInsetBottom(0);
        btnPositive.setMinHeight(dp(context, 44));
        btnPositive.setMinimumHeight(dp(context, 44));
        btnPositive.setElevation(0f);
        if (destructive) {
            btnPositive.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D92D20")));
            btnPositive.setTextColor(Color.WHITE);
            btnPositive.setRippleColor(ColorStateList.valueOf(withAlpha(Color.WHITE, 48)));
        } else {
            stylePrimaryFilledButton(btnPositive, palette);
        }
        LinearLayout.LayoutParams posLp = new LinearLayout.LayoutParams(0, dp(context, 44), 1f);
        UiMotionHelper.attachSpringPress(btnPositive);
        btnPositive.setOnClickListener(v -> {
            if (destructive) {
                UiMotionHelper.tick(v);
            } else {
                UiMotionHelper.confirm(v);
            }
            dialog.dismiss();
            if (onConfirm != null) {
                onConfirm.run();
            }
        });
        footer.addView(btnPositive, posLp);

        root.addView(footer, footerLp);

        applyToBottomSheet(context, root);
        presentBottomSheet(dialog, root);
    }

    public static void showColorThemeBottomSheet(
            @NonNull AppCompatActivity activity,
            @NonNull String currentValue,
            @NonNull OnOptionSelectedListener listener
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        Palette active = resolvePalette(activity);
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        LinearLayout root = createSheetRoot(
                activity,
                active,
                "选择次元主题配色",
                "全局实时切换首页、手帐与全部二级页面风格"
        );
        LinearLayout optionsContainer = createSheetScrollContainer(activity, root);

        String[][] themes = new String[][] {
                {THEME_SYSTEM, "跟随系统（昼夜自适应）", "白天星穹蓝紫，夜间自动切夜巡星空", "#5B6CFF", "#171E35"},
                {THEME_DEFAULT, "星穹蓝紫", "经典二次元电光蓝紫 × 樱花粉高光", "#5B6CFF", "#FF6B9D"},
                {THEME_MINT, "清爽青绿", "夏日晴空与海边车站的清透青绿", "#0FA39B", "#38BDF8"},
                {THEME_WARM, "暖色旅行", "日落琥珀与纸质明信片的温润暖调", "#E86A33", "#F59E0B"},
                {THEME_DARK, "夜巡星空深色", "深邃夜空蓝紫底板，夜间巡礼护眼模式", "#7C8CFF", "#0E1324"}
        };

        for (String[] item : themes) {
            final String key = item[0];
            boolean selected = key.equals(currentValue);
            MaterialCardView card = createOptionCard(activity, active, selected);

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(activity, 14), dp(activity, 13), dp(activity, 14), dp(activity, 13));

            // Dual-color visual palette swatch pill
            LinearLayout swatchBox = new LinearLayout(activity);
            swatchBox.setOrientation(LinearLayout.HORIZONTAL);
            swatchBox.setGravity(Gravity.CENTER);
            swatchBox.setPadding(dp(activity, 6), dp(activity, 6), dp(activity, 6), dp(activity, 6));
            GradientDrawable swatchContainer = new GradientDrawable();
            swatchContainer.setCornerRadius(dp(activity, 14));
            swatchContainer.setColor(THEME_DARK.equals(key) ? Color.parseColor("#171E35") : active.softPrimaryBg);
            swatchBox.setBackground(swatchContainer);

            View dot1 = new View(activity);
            GradientDrawable d1 = new GradientDrawable();
            d1.setShape(GradientDrawable.OVAL);
            d1.setColor(Color.parseColor(item[3]));
            dot1.setBackground(d1);
            LinearLayout.LayoutParams d1Lp = new LinearLayout.LayoutParams(dp(activity, 18), dp(activity, 18));
            swatchBox.addView(dot1, d1Lp);

            View dot2 = new View(activity);
            GradientDrawable d2 = new GradientDrawable();
            d2.setShape(GradientDrawable.OVAL);
            d2.setColor(Color.parseColor(item[4]));
            dot2.setBackground(d2);
            LinearLayout.LayoutParams d2Lp = new LinearLayout.LayoutParams(dp(activity, 18), dp(activity, 18));
            d2Lp.setMarginStart(dp(activity, 5));
            swatchBox.addView(dot2, d2Lp);

            LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sbLp.setMarginEnd(dp(activity, 12));
            row.addView(swatchBox, sbLp);

            LinearLayout texts = new LinearLayout(activity);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView tvTitle = new TextView(activity);
            tvTitle.setText(item[1]);
            tvTitle.setTextColor(selected ? active.primary : active.textPrimary);
            tvTitle.setTextSize(15f);
            tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
            texts.addView(tvTitle);

            TextView tvSub = new TextView(activity);
            tvSub.setText(item[2]);
            tvSub.setTextColor(active.textSecondary);
            tvSub.setTextSize(12f);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(activity, 2);
            texts.addView(tvSub, subLp);
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (selected) {
                TextView activeMark = new TextView(activity);
                activeMark.setText("✦");
                activeMark.setTextColor(active.primary);
                activeMark.setTextSize(18f);
                row.addView(activeMark);
            }

            card.addView(row);
            UiMotionHelper.attachSpringPress(card);
            card.setOnClickListener(v -> {
                UiMotionHelper.confirm(v);
                dialog.dismiss();
                listener.onSelected(key);
            });
            optionsContainer.addView(card);
        }

        presentBottomSheet(dialog, root);
    }

    @NonNull
    public static LinearLayout createSheetScrollContainer(
            @NonNull Context context,
            @NonNull LinearLayout root
    ) {
        NestedScrollView scrollView = new NestedScrollView(context);
        scrollView.setClipToPadding(false);
        scrollView.setFillViewport(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        );
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(container, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, scrollLp);
        return container;
    }

    private static LinearLayout createSheetRoot(
            @NonNull Context context,
            @NonNull Palette palette,
            @NonNull String title,
            @NonNull String subtitle
    ) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 28));
        int radius = dp(context, 28);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadii(new float[] {radius, radius, radius, radius, 0, 0, 0, 0});
        bg.setColor(palette.surface);
        root.setBackground(bg);

        View handle = new View(context);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(context, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(context, 42), dp(context, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(context, 16);
        root.addView(handle, hLp);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(19f);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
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

    private static MaterialCardView createOptionCard(
            @NonNull Context context,
            @NonNull Palette palette,
            boolean selected
    ) {
        MaterialCardView card = new MaterialCardView(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(context, 10);
        card.setLayoutParams(lp);
        card.setRadius(dp(context, 16));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(selected ? palette.softPrimaryBg : palette.surfaceElevated);
        card.setStrokeColor(selected ? palette.primary : palette.stroke);
        card.setStrokeWidth(dp(context, selected ? 2 : 1));
        return card;
    }

    public static void presentBottomSheet(@NonNull BottomSheetDialog dialog, @NonNull View content) {
        dialog.setContentView(content);
        int fullHeight = content.getResources().getDisplayMetrics().heightPixels;
        BottomSheetBehavior<?> preBehavior = dialog.getBehavior();
        preBehavior.setSkipCollapsed(true);
        preBehavior.setPeekHeight(fullHeight);
        preBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        View preSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (preSheet != null) {
            preSheet.setBackgroundColor(Color.TRANSPARENT);
        }
        Window window = dialog.getWindow();
        if (window != null) {
            // Avoid a 20%p window slide-in transform shifting touch coordinates under immediate taps.
            window.setWindowAnimations(0);
        }
        dialog.setOnShowListener(d -> {
            View sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) {
                sheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(sheet);
                behavior.setSkipCollapsed(true);
                behavior.setPeekHeight(fullHeight);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });
        dialog.show();
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
