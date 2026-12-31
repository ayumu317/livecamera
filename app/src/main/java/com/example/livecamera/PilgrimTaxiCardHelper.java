package com.example.livecamera;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * High-contrast offline taxi / wayfinding card ("问路大字卡") with zero-permission native TTS.
 * Pure payload & share-text helpers are JVM-testable without Android dependencies.
 */
public final class PilgrimTaxiCardHelper {

    private static final String TAG = "PilgrimTaxiCard";

    public static final String FALLBACK_DESTINATION = "目的地待补充";
    public static final String JP_POLITE_PHRASE = "すみません、ここへ行きたいです";
    public static final String JP_POLITE_TRANSLATION = "打扰了，我想去这里";
    public static final String CN_POLITE_PHRASE = "您好，请问这里怎么走？谢谢！";
    public static final String CN_POLITE_TRANSLATION = "向路人、站务或司机出示此大字卡片";

    private static final double JAPAN_MIN_LAT = 24.0;
    private static final double JAPAN_MAX_LAT = 46.0;
    private static final double JAPAN_MIN_LNG = 128.0;
    private static final double JAPAN_MAX_LNG = 146.0;

    private static final float BOOSTED_SCREEN_BRIGHTNESS = 0.92f;
    private static final String SPEAK_BUTTON_IDLE_LABEL = "🔊 语音播报";
    private static final String SPEAK_BUTTON_ACTIVE_LABEL = "⏹ 停止播报";
    private static final String UTTERANCE_ID = "pilgrim_taxi_card_speech";

    private static final String[] STRONG_JAPAN_KEYWORDS = {
            "日本", "东京", "東京", "京都", "大阪", "镰仓", "鎌倉",
            "秋叶原", "秋葉原", "台场", "台場", "新宿", "涩谷", "渋谷",
            "江之岛", "江ノ島", "江之島", "北海道", "名古屋", "福冈", "福岡",
            "神户", "神戸", "奈良", "箱根", "横滨", "横浜", "札幌",
            "冲绳", "沖繩", "沖縄", "宇治", "浅草", "淺草", "池袋",
            "原宿", "银座", "銀座", "下北泽", "下北沢", "吉祥寺", "上野",
            "品川", "羽田", "成田", "神奈川", "静冈", "静岡", "滋贺", "滋賀",
            "岐阜", "飞騨", "飛騨", "轻井泽", "軽井沢", "富士", "駅",
            "東京都", "京都府", "大阪府"
    };

    private static final String[] SOFT_JAPAN_KEYWORDS = {
            "区", "丁目", "番地"
    };

    private static final String[] MAINLAND_CHINA_KEYWORDS = {
            "中国", "省", "自治区",
            "北京", "上海", "广州", "深圳", "杭州", "潮州", "南京", "苏州",
            "成都", "重庆", "武汉", "西安", "厦门", "青岛", "长沙", "天津",
            "沈阳", "哈尔滨", "大连", "济南", "郑州", "福州", "宁波", "无锡",
            "昆明", "贵阳", "海口", "三亚", "拉萨", "乌鲁木齐", "呼和浩特",
            "太原", "石家庄", "合肥", "南昌", "南宁", "兰州", "银川", "西宁",
            "长春", "牡丹江", "延吉", "佳木斯", "鸡西",
            "广东", "浙江", "江苏", "福建", "四川", "湖北", "湖南", "山东",
            "河南", "河北", "山西", "陕西", "安徽", "江西", "广西", "云南",
            "贵州", "海南", "甘肃", "青海", "黑龙江", "吉林", "辽宁",
            "内蒙古", "新疆", "西藏", "宁夏",
            "香港", "澳门", "台湾", "台北", "高雄",
            "汕头", "揭阳", "佛山", "东莞", "珠海", "中山", "惠州",
            "温州", "嘉兴", "绍兴", "金华", "台州", "泉州", "漳州",
            "南通", "常州", "扬州", "徐州", "烟台", "潍坊", "洛阳",
            "桂林", "丽江", "大理"
    };

    private PilgrimTaxiCardHelper() {
    }

    public static final class TaxiCardPayload {
        @NonNull
        public final String primaryDestination;
        @NonNull
        public final String secondaryLabel;
        @NonNull
        public final String addressLine;
        @NonNull
        public final String coordinatesLabel;
        @NonNull
        public final String politePhrase;
        @NonNull
        public final String politePhraseTranslation;
        @NonNull
        public final String ttsText;
        @NonNull
        public final String fallbackChineseTtsText;
        public final boolean isJapaneseLocale;

        public TaxiCardPayload(
                @NonNull String primaryDestination,
                @NonNull String secondaryLabel,
                @NonNull String addressLine,
                @NonNull String coordinatesLabel,
                @NonNull String politePhrase,
                @NonNull String politePhraseTranslation,
                @NonNull String ttsText,
                boolean isJapaneseLocale
        ) {
            this(
                    primaryDestination,
                    secondaryLabel,
                    addressLine,
                    coordinatesLabel,
                    politePhrase,
                    politePhraseTranslation,
                    ttsText,
                    buildChineseTtsText(
                            primaryDestination == null ? FALLBACK_DESTINATION : primaryDestination,
                            secondaryLabel == null ? "" : secondaryLabel
                    ),
                    isJapaneseLocale
            );
        }

        public TaxiCardPayload(
                @NonNull String primaryDestination,
                @NonNull String secondaryLabel,
                @NonNull String addressLine,
                @NonNull String coordinatesLabel,
                @NonNull String politePhrase,
                @NonNull String politePhraseTranslation,
                @NonNull String ttsText,
                @NonNull String fallbackChineseTtsText,
                boolean isJapaneseLocale
        ) {
            this.primaryDestination = primaryDestination == null ? FALLBACK_DESTINATION : primaryDestination;
            this.secondaryLabel = secondaryLabel == null ? "" : secondaryLabel;
            this.addressLine = addressLine == null ? "" : addressLine;
            this.coordinatesLabel = coordinatesLabel == null ? "" : coordinatesLabel;
            this.politePhrase = politePhrase == null ? CN_POLITE_PHRASE : politePhrase;
            this.politePhraseTranslation = politePhraseTranslation == null ? CN_POLITE_TRANSLATION : politePhraseTranslation;
            this.ttsText = ttsText == null ? "" : ttsText;
            this.fallbackChineseTtsText = fallbackChineseTtsText == null ? "" : fallbackChineseTtsText;
            this.isJapaneseLocale = isJapaneseLocale;
        }
    }

    @NonNull
    public static TaxiCardPayload buildPayload(
            @Nullable String placeName,
            @Nullable String address,
            @Nullable String animeOrSubtitle,
            @Nullable Double latitude,
            @Nullable Double longitude
    ) {
        String cleanedPlace = cleanSingleLine(placeName);
        String primaryDestination = cleanedPlace.isEmpty() ? FALLBACK_DESTINATION : cleanedPlace;

        String cleanedSubtitle = cleanSingleLine(animeOrSubtitle);
        String secondaryLabel = cleanedSubtitle.equalsIgnoreCase(primaryDestination)
                ? ""
                : cleanedSubtitle;

        String cleanedAddress = cleanSingleLine(address);
        String addressLine = (cleanedAddress.equalsIgnoreCase(primaryDestination)
                || (!secondaryLabel.isEmpty() && cleanedAddress.equalsIgnoreCase(secondaryLabel)))
                ? ""
                : cleanedAddress;

        boolean hasValidCoords = TravelDepartureHelper.isValidCoordinatePair(latitude, longitude);
        String coordinatesLabel = hasValidCoords
                ? formatCoordinates(latitude, longitude)
                : "";

        String combinedText = cleanedPlace + " " + cleanedAddress + " " + cleanedSubtitle;
        boolean isJapaneseLocale = detectJapaneseLocale(
                hasValidCoords,
                latitude,
                longitude,
                combinedText
        );

        String politePhrase = isJapaneseLocale ? JP_POLITE_PHRASE : CN_POLITE_PHRASE;
        String politePhraseTranslation = isJapaneseLocale ? JP_POLITE_TRANSLATION : CN_POLITE_TRANSLATION;
        String fallbackChineseTtsText = buildChineseTtsText(primaryDestination, secondaryLabel);
        String ttsText;
        if (FALLBACK_DESTINATION.equals(primaryDestination)) {
            ttsText = isJapaneseLocale ? JP_POLITE_PHRASE : "您好，请问这里怎么走？谢谢";
        } else {
            ttsText = isJapaneseLocale
                    ? "すみません、" + primaryDestination + " へ行きたいです"
                    : "您好，请问去" + primaryDestination + "怎么走？谢谢";
        }

        return new TaxiCardPayload(
                primaryDestination,
                secondaryLabel,
                addressLine,
                coordinatesLabel,
                politePhrase,
                politePhraseTranslation,
                ttsText,
                fallbackChineseTtsText,
                isJapaneseLocale
        );
    }

    @NonNull
    public static String buildShareableText(@NonNull TaxiCardPayload payload) {
        StringBuilder sb = new StringBuilder();
        if (!payload.politePhrase.isEmpty()) {
            sb.append(payload.politePhrase);
        }
        appendShareLine(sb, "目的地：", payload.primaryDestination);
        appendShareLine(sb, "备注：", payload.secondaryLabel);
        appendShareLine(sb, "地址：", payload.addressLine);
        appendShareLine(sb, "坐标：", payload.coordinatesLabel);
        return sb.toString();
    }

    @Nullable
    public static Dialog show(@NonNull AppCompatActivity activity, @NonNull TaxiCardPayload payload) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return null;
        }

        final Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(false);

        final int bgCanvas = Color.parseColor("#FAFCFF");
        final int cardSurface = Color.parseColor("#FFFFFF");
        final int indigoPrimary = Color.parseColor("#5B6CFF");
        final int indigoButtonFill = Color.parseColor("#4758EB");
        final int indigoSoft = Color.parseColor("#ECEFFF");
        final int borderColor = Color.parseColor("#DCE3FA");
        final int emeraldText = Color.parseColor("#0F7B58");
        final int emeraldBg = Color.parseColor("#E3F9F3");
        final int emeraldStroke = Color.parseColor("#86EFAC");
        final int crimsonStop = Color.parseColor("#D92D20");
        final int textHero = Color.parseColor("#111827");
        final int textInk = Color.parseColor("#181D31");
        final int textSubtitle = Color.parseColor("#475569");
        final int textAddress = Color.parseColor("#334155");
        final int textMuted = Color.parseColor("#56627F");

        final LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bgCanvas);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        final int baseHorizontalPad = dp(activity, 16);
        final int baseVerticalPad = dp(activity, 12);
        root.setPadding(baseHorizontalPad, baseVerticalPad, baseHorizontalPad, baseVerticalPad);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets systemBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            v.setPadding(
                    baseHorizontalPad + systemBars.left,
                    baseVerticalPad + systemBars.top,
                    baseHorizontalPad + systemBars.right,
                    baseVerticalPad + systemBars.bottom
            );
            return insets;
        });

        // --- Top header bar ---
        LinearLayout headerBar = new LinearLayout(activity);
        headerBar.setOrientation(LinearLayout.HORIZONTAL);
        headerBar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        headerLp.bottomMargin = dp(activity, 14);

        MaterialButton btnClose = createHeaderButton(
                activity,
                "关闭",
                cardSurface,
                textInk,
                borderColor
        );
        UiMotionHelper.attachSpringPress(btnClose);
        btnClose.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            dialog.dismiss();
        });
        headerBar.addView(btnClose);

        LinearLayout pillSlot = new LinearLayout(activity);
        pillSlot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams pillSlotLp = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
        );
        pillSlotLp.setMarginStart(dp(activity, 8));
        pillSlotLp.setMarginEnd(dp(activity, 8));

        TextView tvOfflinePill = new TextView(activity);
        tvOfflinePill.setText("✦ 问路大字卡 · 离线可用");
        tvOfflinePill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvOfflinePill.setTypeface(Typeface.DEFAULT_BOLD);
        tvOfflinePill.setTextColor(emeraldText);
        tvOfflinePill.setSingleLine(true);
        tvOfflinePill.setGravity(Gravity.CENTER);
        tvOfflinePill.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setShape(GradientDrawable.RECTANGLE);
        pillBg.setCornerRadius(dp(activity, 999));
        pillBg.setColor(emeraldBg);
        pillBg.setStroke(Math.max(1, dp(activity, 1)), emeraldStroke);
        tvOfflinePill.setBackground(pillBg);
        pillSlot.addView(tvOfflinePill);
        headerBar.addView(pillSlot, pillSlotLp);

        MaterialButton btnShare = createHeaderButton(
                activity,
                "分享",
                indigoSoft,
                indigoButtonFill,
                borderColor
        );
        UiMotionHelper.attachSpringPress(btnShare);
        btnShare.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            sharePayload(activity, payload);
        });
        headerBar.addView(btnShare);

        root.addView(headerBar, headerLp);

        // --- Main scrollable content ---
        ScrollView scrollView = new ScrollView(activity);
        scrollView.setFillViewport(true);
        scrollView.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scrollView.setVerticalScrollBarEnabled(false);

        LinearLayout scrollContent = new LinearLayout(activity);
        scrollContent.setOrientation(LinearLayout.VERTICAL);
        scrollContent.setGravity(Gravity.CENTER_VERTICAL);
        scrollContent.setPadding(0, dp(activity, 4), 0, dp(activity, 16));

        // Main high-contrast card
        LinearLayout mainCard = new LinearLayout(activity);
        mainCard.setOrientation(LinearLayout.VERTICAL);
        mainCard.setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 24));
        GradientDrawable mainCardBg = new GradientDrawable();
        mainCardBg.setShape(GradientDrawable.RECTANGLE);
        mainCardBg.setCornerRadius(dp(activity, 24));
        mainCardBg.setColor(cardSurface);
        mainCardBg.setStroke(Math.max(1, dp(activity, 1)), borderColor);
        mainCard.setBackground(mainCardBg);

        // Top accent bar inside card
        View accentBar = new View(activity);
        GradientDrawable accentDrawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {indigoPrimary, emeraldText}
        );
        accentDrawable.setCornerRadius(dp(activity, 999));
        accentBar.setBackground(accentDrawable);
        LinearLayout.LayoutParams accentLp = new LinearLayout.LayoutParams(
                dp(activity, 56),
                dp(activity, 4)
        );
        accentLp.bottomMargin = dp(activity, 16);
        mainCard.addView(accentBar, accentLp);

        // Destination semantic eyebrow
        TextView tvEyebrow = new TextView(activity);
        tvEyebrow.setText(payload.isJapaneseLocale ? "目的地 · 行き先" : "目的地");
        tvEyebrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvEyebrow.setTypeface(Typeface.DEFAULT_BOLD);
        tvEyebrow.setTextColor(indigoPrimary);
        LinearLayout.LayoutParams eyebrowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        eyebrowLp.bottomMargin = dp(activity, 6);
        mainCard.addView(tvEyebrow, eyebrowLp);

        // Giant bold destination (34sp, textIsSelectable=true, #111827)
        TextView tvDestination = new TextView(activity);
        tvDestination.setText(payload.primaryDestination);
        tvDestination.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f);
        tvDestination.setTypeface(Typeface.DEFAULT_BOLD);
        tvDestination.setTextColor(textHero);
        tvDestination.setTextIsSelectable(true);
        tvDestination.setLineSpacing(dp(activity, 4), 1.0f);
        mainCard.addView(tvDestination, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        // Secondary subtitle (16sp, #475569)
        if (!payload.secondaryLabel.isEmpty()) {
            TextView tvSecondary = new TextView(activity);
            tvSecondary.setText(payload.secondaryLabel);
            tvSecondary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            tvSecondary.setTextColor(textSubtitle);
            tvSecondary.setTextIsSelectable(true);
            tvSecondary.setLineSpacing(dp(activity, 2), 1.0f);
            LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            secLp.topMargin = dp(activity, 10);
            mainCard.addView(tvSecondary, secLp);
        }

        // Address line (15sp, #334155)
        if (!payload.addressLine.isEmpty()) {
            TextView tvAddress = new TextView(activity);
            tvAddress.setText(payload.addressLine);
            tvAddress.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            tvAddress.setTextColor(textAddress);
            tvAddress.setTextIsSelectable(true);
            tvAddress.setLineSpacing(dp(activity, 3), 1.0f);
            LinearLayout.LayoutParams addrLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            addrLp.topMargin = dp(activity, 10);
            mainCard.addView(tvAddress, addrLp);
        }

        // Monospace coordinate pill if present
        if (!payload.coordinatesLabel.isEmpty()) {
            TextView tvCoords = new TextView(activity);
            tvCoords.setText(payload.coordinatesLabel);
            tvCoords.setTypeface(Typeface.MONOSPACE);
            tvCoords.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            tvCoords.setTextColor(indigoButtonFill);
            tvCoords.setTextIsSelectable(true);
            tvCoords.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));
            GradientDrawable coordBg = new GradientDrawable();
            coordBg.setShape(GradientDrawable.RECTANGLE);
            coordBg.setCornerRadius(dp(activity, 10));
            coordBg.setColor(Color.parseColor("#F4F7FF"));
            coordBg.setStroke(Math.max(1, dp(activity, 1)), borderColor);
            tvCoords.setBackground(coordBg);
            LinearLayout.LayoutParams coordLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            coordLp.topMargin = dp(activity, 12);
            mainCard.addView(tvCoords, coordLp);
        }

        // Frosted rounded phrase card
        LinearLayout phraseCard = new LinearLayout(activity);
        phraseCard.setOrientation(LinearLayout.VERTICAL);
        phraseCard.setGravity(Gravity.CENTER_HORIZONTAL);
        phraseCard.setPadding(dp(activity, 18), dp(activity, 20), dp(activity, 18), dp(activity, 20));
        GradientDrawable phraseBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {Color.parseColor("#F4F7FF"), indigoSoft}
        );
        phraseBg.setCornerRadius(dp(activity, 20));
        phraseBg.setStroke(Math.max(1, dp(activity, 1)), borderColor);
        phraseCard.setBackground(phraseBg);
        LinearLayout.LayoutParams phraseCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        phraseCardLp.topMargin = dp(activity, 22);

        TextView tvPolitePhrase = new TextView(activity);
        tvPolitePhrase.setText(payload.politePhrase);
        tvPolitePhrase.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f);
        tvPolitePhrase.setTypeface(Typeface.DEFAULT_BOLD);
        tvPolitePhrase.setTextColor(textInk);
        tvPolitePhrase.setGravity(Gravity.CENTER_HORIZONTAL);
        tvPolitePhrase.setTextIsSelectable(true);
        tvPolitePhrase.setLineSpacing(dp(activity, 4), 1.0f);
        phraseCard.addView(tvPolitePhrase, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        TextView tvPoliteTranslation = new TextView(activity);
        tvPoliteTranslation.setText(payload.politePhraseTranslation);
        tvPoliteTranslation.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvPoliteTranslation.setTextColor(textMuted);
        tvPoliteTranslation.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams transLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        transLp.topMargin = dp(activity, 8);
        phraseCard.addView(tvPoliteTranslation, transLp);

        mainCard.addView(phraseCard, phraseCardLp);

        // Subtle inline TTS status hint (hidden until needed)
        TextView tvTtsStatus = new TextView(activity);
        tvTtsStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvTtsStatus.setTextColor(textMuted);
        tvTtsStatus.setGravity(Gravity.CENTER_HORIZONTAL);
        tvTtsStatus.setVisibility(View.GONE);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusLp.topMargin = dp(activity, 12);
        mainCard.addView(tvTtsStatus, statusLp);

        // Primary filled button: TTS playback
        MaterialButton btnSpeak = new MaterialButton(activity);
        btnSpeak.setText(SPEAK_BUTTON_IDLE_LABEL);
        btnSpeak.setAllCaps(false);
        btnSpeak.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        btnSpeak.setTypeface(Typeface.DEFAULT_BOLD);
        btnSpeak.setTextColor(Color.WHITE);
        btnSpeak.setBackgroundTintList(ColorStateList.valueOf(indigoButtonFill));
        btnSpeak.setRippleColor(ColorStateList.valueOf(Color.argb(48, 255, 255, 255)));
        btnSpeak.setCornerRadius(dp(activity, 16));
        btnSpeak.setInsetTop(0);
        btnSpeak.setInsetBottom(0);
        btnSpeak.setMinHeight(dp(activity, 52));
        btnSpeak.setMinimumHeight(dp(activity, 52));
        btnSpeak.setElevation(0f);
        UiMotionHelper.attachSpringPress(btnSpeak);
        LinearLayout.LayoutParams speakLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 52)
        );
        speakLp.topMargin = dp(activity, 20);
        mainCard.addView(btnSpeak, speakLp);

        // Secondary outlined button: Copy address
        MaterialButton btnCopy = new MaterialButton(
                activity,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
        );
        btnCopy.setText("复制地址");
        btnCopy.setAllCaps(false);
        btnCopy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        btnCopy.setTypeface(Typeface.DEFAULT_BOLD);
        btnCopy.setTextColor(textInk);
        btnCopy.setBackgroundTintList(ColorStateList.valueOf(cardSurface));
        btnCopy.setStrokeWidth(Math.max(1, dp(activity, 1)));
        btnCopy.setStrokeColor(ColorStateList.valueOf(borderColor));
        btnCopy.setRippleColor(ColorStateList.valueOf(Color.argb(32, 91, 108, 255)));
        btnCopy.setCornerRadius(dp(activity, 16));
        btnCopy.setInsetTop(0);
        btnCopy.setInsetBottom(0);
        btnCopy.setMinHeight(dp(activity, 48));
        btnCopy.setMinimumHeight(dp(activity, 48));
        UiMotionHelper.attachSpringPress(btnCopy);
        btnCopy.setOnClickListener(v -> {
            UiMotionHelper.tick(v);
            copyToClipboard(activity, buildShareableText(payload));
            Toast.makeText(activity, "已复制目的地信息", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 48)
        );
        copyLp.topMargin = dp(activity, 10);
        mainCard.addView(btnCopy, copyLp);

        scrollContent.addView(mainCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        scrollView.addView(scrollContent, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        dialog.setContentView(root);

        // Configure full-screen window, light status bar icons, and temporary brightness boost
        final Window dialogWindow = dialog.getWindow();
        final Window activityWindow = activity.getWindow();
        final float originalActivityBrightness = activityWindow != null
                ? activityWindow.getAttributes().screenBrightness
                : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;

        if (dialogWindow != null) {
            dialogWindow.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            );
            WindowManager.LayoutParams params = dialogWindow.getAttributes();
            params.screenBrightness = BOOSTED_SCREEN_BRIGHTNESS;
            dialogWindow.setAttributes(params);

            View decorView = dialogWindow.getDecorView();
            if (decorView != null) {
                WindowInsetsControllerCompat controller =
                        WindowCompat.getInsetsController(dialogWindow, decorView);
                controller.setAppearanceLightStatusBars(true);
                controller.setAppearanceLightNavigationBars(true);
            }
        }

        // --- Zero-permission native TextToSpeech lifecycle ---
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AtomicReference<TextToSpeech> ttsRef = new AtomicReference<>();
        final AtomicBoolean ttsReady = new AtomicBoolean(false);
        final AtomicBoolean ttsInitFailed = new AtomicBoolean(false);
        final AtomicBoolean isSpeaking = new AtomicBoolean(false);
        final AtomicBoolean pendingSpeak = new AtomicBoolean(false);
        final AtomicBoolean keepStatusHintOnDone = new AtomicBoolean(false);
        final AtomicBoolean dismissed = new AtomicBoolean(false);

        final Runnable updateSpeakButtonUi = () -> {
            if (dismissed.get()) {
                return;
            }
            if (isSpeaking.get()) {
                btnSpeak.setText(SPEAK_BUTTON_ACTIVE_LABEL);
                btnSpeak.setBackgroundTintList(ColorStateList.valueOf(crimsonStop));
            } else {
                btnSpeak.setText(SPEAK_BUTTON_IDLE_LABEL);
                btnSpeak.setBackgroundTintList(ColorStateList.valueOf(indigoButtonFill));
            }
            UiMotionHelper.pulseMorph(btnSpeak);
        };

        final Runnable startSpeaking = () -> {
            if (dismissed.get()) {
                return;
            }
            TextToSpeech engine = ttsRef.get();
            if (engine == null || !ttsReady.get()) {
                showTtsMissingHint(activity, tvTtsStatus, payload.isJapaneseLocale);
                return;
            }
            try {
                String textToSpeak = payload.ttsText;
                boolean usedChineseFallback = false;

                if (payload.isJapaneseLocale) {
                    int jpResult = trySetLocale(engine, Locale.JAPAN);
                    if (isLocaleUnavailable(jpResult)) {
                        int fallbackResult = trySetChineseOrDefaultLocale(engine);
                        if (isLocaleUnavailable(fallbackResult)) {
                            showTtsMissingHint(activity, tvTtsStatus, true);
                            return;
                        }
                        textToSpeak = payload.fallbackChineseTtsText.isEmpty()
                                ? payload.ttsText
                                : payload.fallbackChineseTtsText;
                        usedChineseFallback = true;
                    }
                } else {
                    int cnResult = trySetChineseOrDefaultLocale(engine);
                    if (isLocaleUnavailable(cnResult)) {
                        showTtsMissingHint(activity, tvTtsStatus, false);
                        return;
                    }
                }

                engine.setSpeechRate(0.92f);
                int speakCode = engine.speak(
                        textToSpeak,
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        UTTERANCE_ID
                );
                if (speakCode == TextToSpeech.SUCCESS) {
                    isSpeaking.set(true);
                    keepStatusHintOnDone.set(usedChineseFallback);
                    if (usedChineseFallback) {
                        tvTtsStatus.setText("未安装日语语音包，已自动改用中文播报");
                        tvTtsStatus.setTextColor(Color.parseColor("#9A5400"));
                        tvTtsStatus.setVisibility(View.VISIBLE);
                    } else {
                        tvTtsStatus.setText(payload.isJapaneseLocale
                                ? "正在用日语播报，可面向路人、站务或司机播放…"
                                : "正在播报目的地，可面向路人、站务或司机播放…");
                        tvTtsStatus.setTextColor(emeraldText);
                        tvTtsStatus.setVisibility(View.VISIBLE);
                    }
                    updateSpeakButtonUi.run();
                } else {
                    isSpeaking.set(false);
                    updateSpeakButtonUi.run();
                    showTtsMissingHint(activity, tvTtsStatus, payload.isJapaneseLocale);
                }
            } catch (Exception e) {
                isSpeaking.set(false);
                updateSpeakButtonUi.run();
                showTtsMissingHint(activity, tvTtsStatus, payload.isJapaneseLocale);
            }
        };

        final Context ttsAppContext = activity.getApplicationContext();
        final UtteranceProgressListener utteranceListener = new UtteranceProgressListener() {
            @Override
            public void onStart(String utteranceId) {
                mainHandler.post(() -> {
                    if (dismissed.get()) {
                        return;
                    }
                    isSpeaking.set(true);
                    updateSpeakButtonUi.run();
                });
            }

            @Override
            public void onDone(String utteranceId) {
                mainHandler.post(() -> {
                    if (dismissed.get()) {
                        return;
                    }
                    isSpeaking.set(false);
                    if (!keepStatusHintOnDone.get()) {
                        tvTtsStatus.setVisibility(View.GONE);
                    }
                    updateSpeakButtonUi.run();
                });
            }

            @Override
            @Deprecated
            public void onError(String utteranceId) {
                handleTtsError();
            }

            @Override
            public void onError(String utteranceId, int errorCode) {
                handleTtsError();
            }

            @Override
            public void onStop(String utteranceId, boolean interrupted) {
                mainHandler.post(() -> {
                    if (dismissed.get()) {
                        return;
                    }
                    isSpeaking.set(false);
                    tvTtsStatus.setVisibility(View.GONE);
                    updateSpeakButtonUi.run();
                });
            }

            private void handleTtsError() {
                mainHandler.post(() -> {
                    if (dismissed.get()) {
                        return;
                    }
                    isSpeaking.set(false);
                    updateSpeakButtonUi.run();
                    showTtsMissingHint(activity, tvTtsStatus, payload.isJapaneseLocale);
                });
            }
        };

        initTaxiCardTts(
                ttsAppContext,
                null,
                mainHandler,
                ttsRef,
                ttsReady,
                ttsInitFailed,
                pendingSpeak,
                dismissed,
                utteranceListener,
                startSpeaking,
                () -> showTtsMissingHint(activity, tvTtsStatus, payload.isJapaneseLocale)
        );

        btnSpeak.setOnClickListener(v -> {
            if (isSpeaking.get()) {
                UiMotionHelper.tick(v);
                TextToSpeech engine = ttsRef.get();
                if (engine != null) {
                    try {
                        engine.stop();
                    } catch (Exception ignored) {
                    }
                }
                isSpeaking.set(false);
                tvTtsStatus.setVisibility(View.GONE);
                updateSpeakButtonUi.run();
                return;
            }

            UiMotionHelper.confirm(v);
            if (ttsInitFailed.get()) {
                showTtsMissingHint(activity, tvTtsStatus, payload.isJapaneseLocale);
                return;
            }
            if (!ttsReady.get()) {
                pendingSpeak.set(true);
                tvTtsStatus.setText("正在唤醒离线语音引擎…");
                tvTtsStatus.setTextColor(textMuted);
                tvTtsStatus.setVisibility(View.VISIBLE);
                return;
            }
            startSpeaking.run();
        });

        dialog.setOnDismissListener(d -> {
            dismissed.set(true);
            isSpeaking.set(false);
            pendingSpeak.set(false);
            TextToSpeech activeTts = ttsRef.getAndSet(null);
            shutdownTtsSafely(activeTts);

            if (dialogWindow != null) {
                WindowManager.LayoutParams params = dialogWindow.getAttributes();
                params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
                dialogWindow.setAttributes(params);
            }
            if (activityWindow != null && !activity.isDestroyed()) {
                WindowManager.LayoutParams actParams = activityWindow.getAttributes();
                actParams.screenBrightness = originalActivityBrightness;
                activityWindow.setAttributes(actParams);
            }
        });

        dialog.show();
        UiMotionHelper.springPopIn(mainCard, 0L);
        return dialog;
    }

    private static boolean detectJapaneseLocale(
            boolean hasValidCoords,
            @Nullable Double latitude,
            @Nullable Double longitude,
            @NonNull String combinedText
    ) {
        boolean hasKana = containsJapaneseKana(combinedText);
        boolean hasStrongJapan = containsAny(combinedText, STRONG_JAPAN_KEYWORDS);
        boolean hasMainlandChina = containsAny(combinedText, MAINLAND_CHINA_KEYWORDS);

        if (hasValidCoords && latitude != null && longitude != null) {
            boolean insideJapanBox = latitude >= JAPAN_MIN_LAT
                    && latitude <= JAPAN_MAX_LAT
                    && longitude >= JAPAN_MIN_LNG
                    && longitude <= JAPAN_MAX_LNG;
            if (!insideJapanBox) {
                return false;
            }
            // Northeast Mainland China (e.g. Heilongjiang/Jilin) overlaps 41-46°N, 128-135°E.
            return !hasMainlandChina || hasKana || hasStrongJapan;
        }

        if (hasKana || hasStrongJapan) {
            return true;
        }
        if (hasMainlandChina) {
            return false;
        }
        return containsAny(combinedText, SOFT_JAPAN_KEYWORDS);
    }

    private static boolean containsJapaneseKana(@NonNull String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch >= '\u3040' && ch <= '\u30FF') {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAny(@NonNull String text, @NonNull String[] keywords) {
        if (text.isEmpty()) {
            return false;
        }
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    private static String formatCoordinates(double latitude, double longitude) {
        String latDir = latitude >= 0.0 ? "N" : "S";
        String lngDir = longitude >= 0.0 ? "E" : "W";
        return String.format(
                Locale.US,
                "%.4f°%s, %.4f°%s",
                Math.abs(latitude),
                latDir,
                Math.abs(longitude),
                lngDir
        );
    }

    @NonNull
    private static String cleanSingleLine(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        return trimmed.replaceAll("\\s+", " ");
    }

    private static void appendShareLine(
            @NonNull StringBuilder sb,
            @NonNull String prefix,
            @NonNull String value
    ) {
        if (value.isEmpty()) {
            return;
        }
        if (sb.length() > 0) {
            sb.append('\n');
        }
        sb.append(prefix).append(value);
    }

    @NonNull
    private static MaterialButton createHeaderButton(
            @NonNull Context context,
            @NonNull String label,
            int fillColor,
            int textColor,
            int strokeColor
    ) {
        MaterialButton button = new MaterialButton(
                context,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
        );
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(textColor);
        button.setBackgroundTintList(ColorStateList.valueOf(fillColor));
        button.setStrokeWidth(Math.max(1, dp(context, 1)));
        button.setStrokeColor(ColorStateList.valueOf(strokeColor));
        button.setCornerRadius(dp(context, 999));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(context, 38));
        button.setMinimumHeight(dp(context, 38));
        button.setPadding(dp(context, 14), 0, dp(context, 14), 0);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(context, 38)
        ));
        return button;
    }

    private static void sharePayload(@NonNull AppCompatActivity activity, @NonNull TaxiCardPayload payload) {
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_SUBJECT, payload.primaryDestination);
        sendIntent.putExtra(Intent.EXTRA_TEXT, buildShareableText(payload));
        try {
            activity.startActivity(Intent.createChooser(sendIntent, "分享问路大字卡"));
        } catch (ActivityNotFoundException e) {
            copyToClipboard(activity, buildShareableText(payload));
            Toast.makeText(activity, "已复制目的地信息", Toast.LENGTH_SHORT).show();
        }
    }

    private static void copyToClipboard(@NonNull Context context, @NonNull String text) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("问路大字卡", text));
        }
    }

    @NonNull
    private static String buildChineseTtsText(
            @NonNull String primaryDestination,
            @NonNull String secondaryLabel
    ) {
        if (FALLBACK_DESTINATION.equals(primaryDestination)) {
            return "您好，请问这里怎么走？谢谢";
        }
        String chineseTarget = primaryDestination;
        if (containsJapaneseKana(primaryDestination)
                && !secondaryLabel.isEmpty()
                && !containsJapaneseKana(secondaryLabel)) {
            chineseTarget = secondaryLabel;
        }
        return "您好，请问去" + chineseTarget + "怎么走？谢谢";
    }

    private static boolean isLocaleUnavailable(int resultCode) {
        return resultCode == TextToSpeech.LANG_MISSING_DATA
                || resultCode == TextToSpeech.LANG_NOT_SUPPORTED;
    }

    private static int trySetLocale(@NonNull TextToSpeech engine, @NonNull Locale locale) {
        int availability = engine.isLanguageAvailable(locale);
        if (isLocaleUnavailable(availability)) {
            return availability;
        }
        return engine.setLanguage(locale);
    }

    private static int trySetChineseOrDefaultLocale(@NonNull TextToSpeech engine) {
        int simplified = trySetLocale(engine, Locale.SIMPLIFIED_CHINESE);
        if (!isLocaleUnavailable(simplified)) {
            return simplified;
        }
        int chinese = trySetLocale(engine, Locale.CHINESE);
        if (!isLocaleUnavailable(chinese)) {
            return chinese;
        }
        return trySetLocale(engine, Locale.getDefault());
    }

    private static void showTtsMissingHint(
            @NonNull Context context,
            @NonNull TextView statusView,
            boolean isJapaneseLocale
    ) {
        String hint = isJapaneseLocale
                ? "当前设备未就绪语音包，可直接向路人、站务或司机展示此大字卡片"
                : "当前设备未就绪中文语音包，可直接向路人、站务或司机展示此大字卡片";
        statusView.setText(hint);
        statusView.setTextColor(Color.parseColor("#9A5400"));
        statusView.setVisibility(View.VISIBLE);
        Toast.makeText(context, hint, Toast.LENGTH_SHORT).show();
    }

    private static void initTaxiCardTts(
            @NonNull Context appContext,
            @Nullable String explicitEnginePackage,
            @NonNull Handler mainHandler,
            @NonNull AtomicReference<TextToSpeech> ttsRef,
            @NonNull AtomicBoolean ttsReady,
            @NonNull AtomicBoolean ttsInitFailed,
            @NonNull AtomicBoolean pendingSpeak,
            @NonNull AtomicBoolean dismissed,
            @NonNull UtteranceProgressListener utteranceListener,
            @NonNull Runnable onReadySpeak,
            @NonNull Runnable onFailedHint
    ) {
        final TextToSpeech[] holder = new TextToSpeech[1];
        TextToSpeech.OnInitListener listener = status -> mainHandler.post(() -> {
            TextToSpeech created = holder[0];
            if (dismissed.get()) {
                shutdownTtsSafely(created);
                shutdownTtsSafely(ttsRef.getAndSet(null));
                return;
            }
            if (status == TextToSpeech.SUCCESS && created != null) {
                ttsRef.set(created);
                PilgrimAudioGuideHelper.configureSpeechAudioAttributes(created);
                created.setOnUtteranceProgressListener(utteranceListener);
                ttsReady.set(true);
                if (pendingSpeak.getAndSet(false)) {
                    onReadySpeak.run();
                }
                return;
            }

            ttsRef.compareAndSet(created, null);
            shutdownTtsSafely(created);

            if (explicitEnginePackage == null) {
                List<String> discovered = PilgrimAudioGuideHelper.discoverTtsEnginePackages(appContext);
                String fallbackEngine = PilgrimAudioGuideHelper.selectFallbackEnginePackage(discovered, null);
                if (fallbackEngine != null) {
                    Log.w(TAG, "Default TaxiCard TTS init failed (status=" + status
                            + "); retrying explicit fallback engine=" + fallbackEngine);
                    initTaxiCardTts(
                            appContext,
                            fallbackEngine,
                            mainHandler,
                            ttsRef,
                            ttsReady,
                            ttsInitFailed,
                            pendingSpeak,
                            dismissed,
                            utteranceListener,
                            onReadySpeak,
                            onFailedHint
                    );
                    return;
                }
            }

            Log.w(TAG, "TaxiCard TTS init failed (status=" + status
                    + ", engine=" + (explicitEnginePackage == null ? "<default>" : explicitEnginePackage) + ")");
            ttsInitFailed.set(true);
            if (pendingSpeak.getAndSet(false)) {
                onFailedHint.run();
            }
        });

        try {
            TextToSpeech engine = (explicitEnginePackage == null || explicitEnginePackage.isEmpty())
                    ? new TextToSpeech(appContext, listener)
                    : new TextToSpeech(appContext, listener, explicitEnginePackage);
            holder[0] = engine;
            ttsRef.set(engine);
        } catch (Exception e) {
            Log.w(TAG, "Unable to construct TaxiCard TTS (engine="
                    + (explicitEnginePackage == null ? "<default>" : explicitEnginePackage) + ")", e);
            mainHandler.post(() -> {
                if (dismissed.get()) {
                    return;
                }
                if (explicitEnginePackage == null) {
                    List<String> discovered = PilgrimAudioGuideHelper.discoverTtsEnginePackages(appContext);
                    String fallbackEngine = PilgrimAudioGuideHelper.selectFallbackEnginePackage(discovered, null);
                    if (fallbackEngine != null) {
                        initTaxiCardTts(
                                appContext,
                                fallbackEngine,
                                mainHandler,
                                ttsRef,
                                ttsReady,
                                ttsInitFailed,
                                pendingSpeak,
                                dismissed,
                                utteranceListener,
                                onReadySpeak,
                                onFailedHint
                        );
                        return;
                    }
                }
                ttsInitFailed.set(true);
                if (pendingSpeak.getAndSet(false)) {
                    onFailedHint.run();
                }
            });
        }
    }

    private static void shutdownTtsSafely(@Nullable TextToSpeech engine) {
        if (engine == null) {
            return;
        }
        try {
            engine.stop();
        } catch (Exception ignored) {
        }
        try {
            engine.shutdown();
        } catch (Exception ignored) {
        }
    }

    private static int dp(@NonNull Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
