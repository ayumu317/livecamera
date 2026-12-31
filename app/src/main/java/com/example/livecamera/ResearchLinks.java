package com.example.livecamera;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class ResearchLinks {
    private ResearchLinks() {}

    static String publisher(String url) {
        try {
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme()) || uri.getUserInfo() != null || uri.getPort() != -1 ||
                    uri.getHost() == null || !uri.getHost().matches("[A-Za-z0-9.-]+\\.[a-zA-Z]{2,}")) return "";
            return uri.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        } catch (RuntimeException ignored) { return ""; }
    }

    static List<String> sources(JsonObject work) {
        List<String> urls = new ArrayList<>();
        add(urls, work.get("landmark_source_url"));
        if (work.has("research_links") && work.get("research_links").isJsonArray()) {
            for (JsonElement link : work.getAsJsonArray("research_links")) add(urls, link);
        }
        return urls;
    }

    private static void add(List<String> urls, JsonElement link) {
        if (urls.size() >= 4 || link == null || !link.isJsonPrimitive() || !link.getAsJsonPrimitive().isString()) return;
        String url = link.getAsString();
        if (!publisher(url).isEmpty() && !urls.contains(url)) urls.add(url);
    }

    static String caption(List<String> urls) {
        return urls.size() == 1 ? "查看来源 · " + publisher(urls.get(0)) + " ↗" : "查看 " + urls.size() + " 条来源 ↗";
    }

    static void open(Activity activity, List<String> urls) {
        if (activity == null || urls == null || urls.isEmpty()
                || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        if (urls.size() == 1) {
            PilgrimSheetUiKit.openExternalUrl(activity, urls.get(0));
            return;
        }
        if (activity instanceof AppCompatActivity) {
            showSourcesBottomSheet((AppCompatActivity) activity, urls);
            return;
        }
        String[] hosts = new String[urls.size()];
        for (int i = 0; i < urls.size(); i++) hosts[i] = publisher(urls.get(i));
        new MaterialAlertDialogBuilder(activity).setTitle("查看资料来源")
                .setItems(hosts, (dialog, index) -> PilgrimSheetUiKit.openExternalUrl(activity, urls.get(index)))
                .setNegativeButton("取消", null).show();
    }

    private static void showSourcesBottomSheet(
            @NonNull AppCompatActivity activity,
            @NonNull List<String> urls
    ) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(activity);
        int accent = palette.isDark ? palette.primary : palette.primaryButtonBg;
        BottomSheetDialog dialog = new BottomSheetDialog(activity);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 24));

        View handle = new View(activity);
        handle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setCornerRadius(dp(activity, 99));
        handleBg.setColor(palette.stroke);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(dp(activity, 42), dp(activity, 4));
        hLp.gravity = Gravity.CENTER_HORIZONTAL;
        hLp.bottomMargin = dp(activity, 14);
        root.addView(handle, hLp);

        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setTag(AppThemeStyler.TAG_KEEP_STYLE);

        TextView tvTitle = new TextView(activity);
        tvTitle.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvTitle.setText("✦ 公开资料与巡礼证据来源");
        tvTitle.setTextSize(17.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerRow.addView(tvTitle);

        TextView tvCount = new TextView(activity);
        tvCount.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvCount.setText(urls.size() + " 条来源");
        tvCount.setTextSize(11.5f);
        tvCount.setTypeface(null, Typeface.BOLD);
        tvCount.setTextColor(accent);
        tvCount.setPadding(dp(activity, 9), dp(activity, 4), dp(activity, 9), dp(activity, 4));
        GradientDrawable countBg = new GradientDrawable();
        countBg.setCornerRadius(dp(activity, 999));
        countBg.setColor(palette.softPrimaryBg);
        countBg.setStroke(Math.max(1, dp(activity, 1)), withAlpha(palette.primary, palette.isDark ? 120 : 84));
        tvCount.setBackground(countBg);
        headerRow.addView(tvCount);
        root.addView(headerRow);

        TextView tvSub = new TextView(activity);
        tvSub.setTag(AppThemeStyler.TAG_KEEP_STYLE);
        tvSub.setText("仅展示已校验 HTTPS 公开站点，点按卡片可在外部浏览器查看原文。");
        tvSub.setTextSize(12.2f);
        tvSub.setTextColor(palette.textSecondary);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(activity, 5);
        subLp.bottomMargin = dp(activity, 14);
        root.addView(tvSub, subLp);

        LinearLayout listContainer = AppThemeStyler.createSheetScrollContainer(activity, root);

        for (int i = 0; i < urls.size(); i++) {
            final String url = urls.get(i);
            String host = publisher(url);
            if (host.isEmpty()) {
                host = "公开网页";
            }
            String preview = PilgrimEvidenceCardHelper.formatUrlPreview(url);
            if (preview.isEmpty()) {
                preview = host;
            }

            MaterialCardView card = new MaterialCardView(activity);
            card.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dp(activity, 10);
            card.setLayoutParams(cardLp);
            card.setRadius(dp(activity, 16));
            card.setCardElevation(0f);
            card.setCardBackgroundColor(palette.surfaceElevated);
            card.setStrokeColor(palette.stroke);
            card.setStrokeWidth(Math.max(1, dp(activity, 1)));
            card.setClickable(true);
            card.setFocusable(true);

            LinearLayout row = new LinearLayout(activity);
            row.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 12), dp(activity, 12));

            LinearLayout infoCol = new LinearLayout(activity);
            infoCol.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            infoLp.setMarginEnd(dp(activity, 10));
            infoCol.setLayoutParams(infoLp);

            LinearLayout badgeRow = new LinearLayout(activity);
            badgeRow.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            badgeRow.setOrientation(LinearLayout.HORIZONTAL);
            badgeRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView tvIndex = new TextView(activity);
            tvIndex.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvIndex.setText(String.format(Locale.ROOT, "%02d", i + 1));
            tvIndex.setTextSize(10.8f);
            tvIndex.setTypeface(null, Typeface.BOLD);
            tvIndex.setTextColor(accent);
            tvIndex.setPadding(dp(activity, 7), dp(activity, 2), dp(activity, 7), dp(activity, 2));
            GradientDrawable idxBg = new GradientDrawable();
            idxBg.setCornerRadius(dp(activity, 999));
            idxBg.setColor(palette.softPrimaryBg);
            tvIndex.setBackground(idxBg);
            badgeRow.addView(tvIndex);

            TextView tvHost = new TextView(activity);
            tvHost.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvHost.setText(host);
            tvHost.setTextSize(13.8f);
            tvHost.setTypeface(null, Typeface.BOLD);
            tvHost.setTextColor(palette.textPrimary);
            tvHost.setSingleLine(true);
            tvHost.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams hostLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            hostLp.setMarginStart(dp(activity, 8));
            tvHost.setLayoutParams(hostLp);
            badgeRow.addView(tvHost);
            infoCol.addView(badgeRow);

            TextView tvPreview = new TextView(activity);
            tvPreview.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            tvPreview.setText(preview);
            tvPreview.setTextSize(11.8f);
            tvPreview.setTextColor(palette.textSecondary);
            tvPreview.setMaxLines(2);
            tvPreview.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            prevLp.topMargin = dp(activity, 5);
            tvPreview.setLayoutParams(prevLp);
            infoCol.addView(tvPreview);

            row.addView(infoCol);

            MaterialButton btnOpen = new MaterialButton(activity);
            btnOpen.setTag(AppThemeStyler.TAG_KEEP_STYLE);
            btnOpen.setText("打开网页 ↗");
            btnOpen.setAllCaps(false);
            btnOpen.setTextSize(12f);
            btnOpen.setTypeface(null, Typeface.BOLD);
            btnOpen.setInsetTop(0);
            btnOpen.setInsetBottom(0);
            btnOpen.setMinWidth(0);
            btnOpen.setMinimumWidth(0);
            btnOpen.setMinHeight(dp(activity, 34));
            btnOpen.setMinimumHeight(dp(activity, 34));
            btnOpen.setPadding(dp(activity, 11), dp(activity, 6), dp(activity, 11), dp(activity, 6));
            btnOpen.setCornerRadius(dp(activity, 12));
            btnOpen.setElevation(0f);
            btnOpen.setStateListAnimator(null);
            btnOpen.setBackgroundTintList(ColorStateList.valueOf(palette.softPrimaryBg));
            btnOpen.setTextColor(accent);
            btnOpen.setStrokeWidth(Math.max(1, dp(activity, 1)));
            btnOpen.setStrokeColor(ColorStateList.valueOf(withAlpha(palette.primary, palette.isDark ? 120 : 84)));
            UiMotionHelper.attachSpringPress(btnOpen);

            View.OnClickListener openAction = v -> {
                UiMotionHelper.tick(v);
                dialog.dismiss();
                PilgrimSheetUiKit.openExternalUrl(activity, url);
            };
            btnOpen.setOnClickListener(openAction);
            card.setOnClickListener(openAction);
            UiMotionHelper.attachSpringPress(card);

            row.addView(btnOpen);
            card.addView(row);
            listContainer.addView(card);
        }

        AppThemeStyler.applyToBottomSheet(activity, root);
        AppThemeStyler.presentBottomSheet(dialog, root);
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static void appendLink(SpannableStringBuilder body, int start, int end, String label, String url) {
        String site = publisher(url);
        if (site.isEmpty() || !label.equals("来源 · " + site)) return;
        body.setSpan(new ClickableSpan() {
            @Override public void onClick(View view) {
                if (view.getContext() instanceof Activity)
                    PilgrimSheetUiKit.openExternalUrl((Activity)view.getContext(), url);
                else {
                    try {
                        view.getContext().startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (RuntimeException ignored) { }
                }
            }
        }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    static void enable(TextView view) {
        CharSequence text = view.getText();
        if (text instanceof Spanned && ((Spanned) text).getSpans(0, text.length(), ClickableSpan.class).length > 0)
            view.setMovementMethod(LinkMovementMethod.getInstance());
    }
}
