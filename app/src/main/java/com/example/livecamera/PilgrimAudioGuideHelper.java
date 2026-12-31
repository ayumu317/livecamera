package com.example.livecamera;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioAttributes;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Zero-permission Android TextToSpeech audio guide helper, Markdown-to-speech sanitizer,
 * system TTS settings launcher, and lifecycle-safe {@link AudioGuidePlayer}.
 */
public final class PilgrimAudioGuideHelper {

    private static final String TAG = "PilgrimAudioGuide";

    public static final float[] SPEED_STEPS = {1.0f, 1.25f, 1.5f};
    public static final int MAX_SPEECH_CHARS = 1200;

    static final String ACTION_SYSTEM_TTS_SETTINGS = "com.android.settings.TTS_SETTINGS";
    public static final String PREFERRED_GOOGLE_TTS_ENGINE = "com.google.android.tts";

    private static final float SPEED_EPSILON = 0.01f;
    private static final int CLEAN_BREAK_WINDOW = 120;

    private static final Pattern BARE_URL_PATTERN = Pattern.compile(
            "https?://[^\\s\\u4e00-\\u9fff\\u3000-\\u303f\\u3040-\\u30ff\\uff00-\\uffef<>()\\[\\]\"']+"
    );
    private static final Pattern EMPTY_PARENS_PATTERN = Pattern.compile("\\(\\s*\\)|（\\s*）|\\[\\s*\\]");
    private static final Pattern HORIZONTAL_RULE_PATTERN = Pattern.compile("^\\s*([-*_])(?:\\s*\\1){2,}\\s*$");
    private static final Pattern TABLE_SEPARATOR_PATTERN = Pattern.compile("^\\s*\\|?(?:\\s*:?-{2,}:?\\s*\\|)+\\s*:?-{2,}:?\\s*\\|?\\s*$");
    private static final Pattern HEADING_PREFIX_PATTERN = Pattern.compile("^\\s*#{1,6}\\s+");
    private static final Pattern BLOCKQUOTE_PREFIX_PATTERN = Pattern.compile("^\\s*(?:>\\s*)+");
    private static final Pattern BULLET_PREFIX_PATTERN = Pattern.compile("^\\s*[-*+•](?:\\s+\\[[ xX]\\])?\\s+");
    private static final Pattern BOLD_DOUBLE_STAR_PATTERN = Pattern.compile("\\*\\*([^*\\n]+)\\*\\*");
    private static final Pattern BOLD_DOUBLE_UNDER_PATTERN = Pattern.compile("__([^_\\n]+)__");
    private static final Pattern STRIKE_PATTERN = Pattern.compile("~~([^~\\n]+)~~");
    private static final Pattern ITALIC_STAR_PATTERN = Pattern.compile("\\*([^*\\s][^*\\n]*?[^*\\s]|[^*\\s])\\*");
    private static final Pattern ITALIC_UNDER_PATTERN = Pattern.compile("(?<![A-Za-z0-9])_([^_\\s][^_\\n]*?[^_\\s]|[^_\\s])_(?![A-Za-z0-9])");
    private static final Pattern INLINE_CODE_PATTERN = Pattern.compile("`([^`\\n]+)`");
    private static final Pattern HORIZONTAL_SPACE_PATTERN = Pattern.compile("[ \\t\\f\\u00A0]+");
    private static final Pattern MULTI_PAUSE_PATTERN = Pattern.compile("，{2,}");

    public interface StateListener {
        void onPlaybackStateChanged(
                boolean playing,
                @Nullable String activeKey,
                float speed,
                @Nullable String statusHint
        );
    }

    private PilgrimAudioGuideHelper() {
    }

    /**
     * Strips Markdown syntax, fenced code blocks, links, bare URLs, and extra whitespace so the
     * resulting text reads naturally through Android {@link TextToSpeech}.
     */
    @NonNull
    public static String sanitizeForSpeech(@Nullable String rawMarkdownOrText) {
        if (rawMarkdownOrText == null || rawMarkdownOrText.trim().isEmpty()) {
            return "";
        }

        String withoutFences = stripFencedCodeBlocks(rawMarkdownOrText);
        String[] rawLines = withoutFences.split("\\r?\\n|\\r");
        StringBuilder joined = new StringBuilder();

        for (String rawLine : rawLines) {
            if (rawLine == null) {
                continue;
            }
            if (HORIZONTAL_RULE_PATTERN.matcher(rawLine).matches()
                    || TABLE_SEPARATOR_PATTERN.matcher(rawLine).matches()) {
                continue;
            }

            String cleanedLine = cleanSingleLine(rawLine);
            if (cleanedLine.isEmpty()) {
                continue;
            }

            if (joined.length() > 0) {
                char prevEnd = joined.charAt(joined.length() - 1);
                char nextStart = cleanedLine.charAt(0);
                if (isPauseOrTerminalPunctuation(prevEnd)) {
                    if (isAsciiAlnum(nextStart) && prevEnd < 128) {
                        joined.append(' ');
                    }
                } else if (!isPauseOrTerminalPunctuation(nextStart)) {
                    joined.append('，');
                }
            }
            joined.append(cleanedLine);
        }

        String normalized = MULTI_PAUSE_PATTERN.matcher(joined.toString()).replaceAll("，");
        normalized = trimPauseAndWhitespace(normalized);
        if (normalized.isEmpty()) {
            return "";
        }
        return clampToMaxSpeechLength(normalized, MAX_SPEECH_CHARS);
    }

    /**
     * Cycles playback speed across {@link #SPEED_STEPS}: 1.0x -> 1.25x -> 1.5x -> 1.0x.
     */
    public static float nextSpeed(float currentSpeed) {
        if (Float.isNaN(currentSpeed) || Float.isInfinite(currentSpeed)) {
            return SPEED_STEPS[0];
        }
        for (int i = 0; i < SPEED_STEPS.length; i++) {
            if (Math.abs(currentSpeed - SPEED_STEPS[i]) < SPEED_EPSILON) {
                return SPEED_STEPS[(i + 1) % SPEED_STEPS.length];
            }
        }
        for (float step : SPEED_STEPS) {
            if (step > currentSpeed + SPEED_EPSILON) {
                return step;
            }
        }
        return SPEED_STEPS[0];
    }

    /**
     * Formats playback speed into a concise chip label: "1.0x", "1.25x", "1.5x".
     */
    @NonNull
    public static String formatSpeedLabel(float speed) {
        if (Float.isNaN(speed) || Float.isInfinite(speed) || speed <= 0f) {
            return "1.0x";
        }
        if (Math.abs(speed - 1.0f) < SPEED_EPSILON) {
            return "1.0x";
        }
        if (Math.abs(speed - 1.25f) < SPEED_EPSILON) {
            return "1.25x";
        }
        if (Math.abs(speed - 1.5f) < SPEED_EPSILON) {
            return "1.5x";
        }
        String formatted = String.format(Locale.US, "%.2f", speed);
        if (formatted.endsWith("0")) {
            formatted = formatted.substring(0, formatted.length() - 1);
        }
        return formatted + "x";
    }

    @NonNull
    public static Intent createSystemTtsSettingsIntent() {
        return new Intent(ACTION_SYSTEM_TTS_SETTINGS);
    }

    @NonNull
    static List<Intent> createSystemTtsFallbackIntents() {
        List<Intent> intents = new ArrayList<>(3);
        intents.add(createSystemTtsSettingsIntent());
        intents.add(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        intents.add(new Intent(Settings.ACTION_SETTINGS));
        return intents;
    }

    /**
     * Launches Android system TTS settings, falling back to Accessibility Settings and general
     * Settings if a device lacks a dedicated TTS settings activity.
     */
    public static boolean openSystemTtsSettings(@NonNull Context context) {
        if (context == null) {
            return false;
        }
        boolean needsNewTask = !(context instanceof Activity);
        for (Intent candidate : createSystemTtsFallbackIntents()) {
            if (needsNewTask) {
                candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            try {
                context.startActivity(candidate);
                return true;
            } catch (ActivityNotFoundException | SecurityException e) {
                Log.w(TAG, "Unable to launch settings intent: " + candidate.getAction(), e);
            }
        }
        return false;
    }

    /**
     * Picks the best fallback TTS engine package from discovered installed engines, prioritizing
     * Google Speech Recognition &amp; Synthesis ({@code com.google.android.tts}) if installed and
     * not yet tried, otherwise returning the first non-blank engine not yet tried.
     */
    @Nullable
    public static String selectFallbackEnginePackage(
            @Nullable List<String> installedEngines,
            @Nullable String alreadyTriedEngine
    ) {
        if (installedEngines == null || installedEngines.isEmpty()) {
            return null;
        }
        String tried = alreadyTriedEngine == null ? "" : alreadyTriedEngine.trim();
        String firstCandidate = null;
        for (String rawEngine : installedEngines) {
            if (rawEngine == null) {
                continue;
            }
            String candidate = rawEngine.trim();
            if (candidate.isEmpty() || candidate.equals(tried)) {
                continue;
            }
            if (PREFERRED_GOOGLE_TTS_ENGINE.equals(candidate)) {
                return candidate;
            }
            if (firstCandidate == null) {
                firstCandidate = candidate;
            }
        }
        return firstCandidate;
    }

    /**
     * Discovers installed Android TTS engine packages visible via {@code <queries>}.
     */
    @NonNull
    public static List<String> discoverTtsEnginePackages(@NonNull Context context) {
        if (context == null) {
            return Collections.emptyList();
        }
        PackageManager packageManager = context.getPackageManager();
        if (packageManager == null) {
            return Collections.emptyList();
        }
        try {
            Intent queryIntent = new Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE);
            List<ResolveInfo> services = packageManager.queryIntentServices(queryIntent, 0);
            if (services == null || services.isEmpty()) {
                return Collections.emptyList();
            }
            Set<String> packages = new LinkedHashSet<>();
            for (ResolveInfo info : services) {
                if (info != null && info.serviceInfo != null && info.serviceInfo.packageName != null) {
                    String pkg = info.serviceInfo.packageName.trim();
                    if (!pkg.isEmpty()) {
                        packages.add(pkg);
                    }
                }
            }
            return new ArrayList<>(packages);
        } catch (Exception e) {
            Log.w(TAG, "Unable to query installed TTS engines", e);
            return Collections.emptyList();
        }
    }

    static void configureSpeechAudioAttributes(@NonNull TextToSpeech engine) {
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build();
            engine.setAudioAttributes(attributes);
        } catch (Exception e) {
            Log.w(TAG, "Unable to apply speech AudioAttributes", e);
        }
    }

    /**
     * Picks {@link Locale#JAPAN} when the text is overwhelmingly Japanese kana, otherwise defaults
     * to {@link Locale#SIMPLIFIED_CHINESE}.
     */
    @NonNull
    static Locale detectPreferredLocale(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return Locale.SIMPLIFIED_CHINESE;
        }
        int kanaCount = 0;
        int hanCount = 0;
        int latinCount = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (isJapaneseKana(ch)) {
                kanaCount++;
            } else if (isHanIdeograph(ch)) {
                hanCount++;
            } else if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')) {
                latinCount++;
            }
        }
        int scriptTotal = kanaCount + hanCount + latinCount;
        if (kanaCount >= 2 && hanCount == 0 && latinCount == 0) {
            return Locale.JAPAN;
        }
        if (kanaCount >= 4 && scriptTotal > 0 && kanaCount * 4 >= scriptTotal) {
            return Locale.JAPAN;
        }
        return Locale.SIMPLIFIED_CHINESE;
    }

    @NonNull
    private static String stripFencedCodeBlocks(@NonNull String input) {
        String[] lines = input.split("\\r?\\n|\\r", -1);
        StringBuilder out = new StringBuilder(input.length());
        boolean inFence = false;
        char fenceChar = 0;
        int fenceLength = 0;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();
            if (!inFence) {
                int detectedLen = countLeadingFence(trimmed, '`');
                char detectedChar = '`';
                if (detectedLen < 3) {
                    detectedLen = countLeadingFence(trimmed, '~');
                    detectedChar = '~';
                }
                if (detectedLen >= 3) {
                    inFence = true;
                    fenceChar = detectedChar;
                    fenceLength = detectedLen;
                    if (out.length() > 0) {
                        out.append('\n');
                    }
                    continue;
                }
                out.append(line);
                if (i + 1 < lines.length) {
                    out.append('\n');
                }
            } else {
                int closingLen = countLeadingFence(trimmed, fenceChar);
                if (closingLen >= fenceLength && trimmed.substring(closingLen).trim().isEmpty()) {
                    inFence = false;
                    fenceChar = 0;
                    fenceLength = 0;
                }
            }
        }
        return out.toString();
    }

    private static int countLeadingFence(@NonNull String trimmed, char fenceChar) {
        int count = 0;
        while (count < trimmed.length() && trimmed.charAt(count) == fenceChar) {
            count++;
        }
        return count;
    }

    @NonNull
    private static String cleanSingleLine(@NonNull String rawLine) {
        String line = rawLine.trim();
        if (line.isEmpty()) {
            return "";
        }
        line = BLOCKQUOTE_PREFIX_PATTERN.matcher(line).replaceFirst("");
        line = HEADING_PREFIX_PATTERN.matcher(line).replaceFirst("");
        line = BULLET_PREFIX_PATTERN.matcher(line).replaceFirst("");

        // Convert simple Markdown table row pipes into clean speech pauses.
        if (line.indexOf('|') >= 0) {
            if (line.startsWith("|")) {
                line = line.substring(1);
            }
            if (line.endsWith("|")) {
                line = line.substring(0, line.length() - 1);
            }
            line = line.replace("|", "，");
        }

        line = replaceMarkdownLinks(line);
        line = BARE_URL_PATTERN.matcher(line).replaceAll("");
        line = EMPTY_PARENS_PATTERN.matcher(line).replaceAll("");

        line = INLINE_CODE_PATTERN.matcher(line).replaceAll("$1");
        line = BOLD_DOUBLE_STAR_PATTERN.matcher(line).replaceAll("$1");
        line = BOLD_DOUBLE_UNDER_PATTERN.matcher(line).replaceAll("$1");
        line = STRIKE_PATTERN.matcher(line).replaceAll("$1");
        line = ITALIC_STAR_PATTERN.matcher(line).replaceAll("$1");
        line = ITALIC_UNDER_PATTERN.matcher(line).replaceAll("$1");

        // Strip any remaining dangling inline formatting characters.
        line = line.replace("`", "").replace("**", "").replace("__", "").replace("~~", "");
        line = HORIZONTAL_SPACE_PATTERN.matcher(line).replaceAll(" ").trim();
        line = MULTI_PAUSE_PATTERN.matcher(line).replaceAll("，");
        return trimPauseAndWhitespace(line);
    }

    /**
     * Linear single-pass converter for Markdown links {@code [text](url)} and images
     * {@code ![alt](url)} without backtracking regexes.
     */
    @NonNull
    private static String replaceMarkdownLinks(@NonNull String input) {
        if (input.indexOf('[') < 0 || input.indexOf("](") < 0) {
            return input;
        }
        StringBuilder sb = new StringBuilder(input.length());
        int idx = 0;
        int len = input.length();
        while (idx < len) {
            boolean isImage = input.charAt(idx) == '!' && idx + 1 < len && input.charAt(idx + 1) == '[';
            int bracketStart = isImage ? idx + 1 : idx;
            if (input.charAt(bracketStart) == '[') {
                int bracketEnd = input.indexOf(']', bracketStart + 1);
                if (bracketEnd > bracketStart && bracketEnd + 1 < len && input.charAt(bracketEnd + 1) == '(') {
                    int parenEnd = findMatchingClosingParen(input, bracketEnd + 1);
                    if (parenEnd > bracketEnd + 1) {
                        String label = input.substring(bracketStart + 1, bracketEnd).trim();
                        sb.append(label);
                        idx = parenEnd + 1;
                        continue;
                    }
                }
            }
            sb.append(input.charAt(idx));
            idx++;
        }
        return sb.toString();
    }

    private static int findMatchingClosingParen(@NonNull String text, int openParenIdx) {
        int depth = 0;
        for (int i = openParenIdx; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '(') {
                depth++;
            } else if (ch == ')') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    @NonNull
    private static String clampToMaxSpeechLength(@NonNull String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        int searchFloor = Math.max(0, maxChars - CLEAN_BREAK_WINDOW);
        for (int i = maxChars - 1; i >= searchFloor; i--) {
            char ch = text.charAt(i);
            if (isSentenceEndPunctuation(ch)) {
                return trimPauseAndWhitespace(text.substring(0, i + 1));
            }
        }
        for (int i = maxChars - 1; i >= searchFloor; i--) {
            char ch = text.charAt(i);
            if (ch == '，' || ch == ',' || ch == '、' || ch == ' ') {
                String candidate = trimPauseAndWhitespace(text.substring(0, i));
                if (!candidate.isEmpty()) {
                    return candidate;
                }
            }
        }
        return trimPauseAndWhitespace(text.substring(0, maxChars));
    }

    @NonNull
    private static String trimPauseAndWhitespace(@NonNull String input) {
        int start = 0;
        int end = input.length();
        while (start < end && isTrimmableEdgeChar(input.charAt(start))) {
            start++;
        }
        while (end > start && isTrimmableEdgeChar(input.charAt(end - 1))) {
            end--;
        }
        return input.substring(start, end);
    }

    private static boolean isTrimmableEdgeChar(char ch) {
        return Character.isWhitespace(ch) || ch == '，' || ch == '\u3000';
    }

    private static boolean isPauseOrTerminalPunctuation(char ch) {
        return isSentenceEndPunctuation(ch)
                || ch == '，' || ch == ',' || ch == '：' || ch == ':' || ch == '、';
    }

    private static boolean isSentenceEndPunctuation(char ch) {
        return ch == '。' || ch == '！' || ch == '？' || ch == '；' || ch == '…'
                || ch == '.' || ch == '!' || ch == '?' || ch == ';';
    }

    private static boolean isAsciiAlnum(char ch) {
        return (ch >= 'A' && ch <= 'Z')
                || (ch >= 'a' && ch <= 'z')
                || (ch >= '0' && ch <= '9');
    }

    private static boolean isJapaneseKana(char ch) {
        return (ch >= '\u3040' && ch <= '\u309F')
                || (ch >= '\u30A0' && ch <= '\u30FF')
                || (ch >= '\uFF66' && ch <= '\uFF9D');
    }

    private static boolean isHanIdeograph(char ch) {
        return ch >= '\u4E00' && ch <= '\u9FFF';
    }

    /**
     * Reusable lifecycle-safe audio guide player backed by Android {@link TextToSpeech}.
     * Lazily allocates {@link TextToSpeech} on first {@link #toggleSpeak(String, String)} call.
     */
    public static final class AudioGuidePlayer {

        @NonNull
        private final Context appContext;
        @Nullable
        private final StateListener listener;
        @NonNull
        private final Handler mainHandler;

        @Nullable
        private TextToSpeech tts;
        private boolean initializing;
        private boolean ready;
        private boolean playing;
        @Nullable
        private String activeKey;
        @Nullable
        private String activeCleanText;
        @Nullable
        private String activeUtteranceId;
        @Nullable
        private String pendingKey;
        @Nullable
        private String pendingCleanText;
        private float currentSpeed = SPEED_STEPS[0];
        private int utteranceCounter;
        private int initGeneration;

        public AudioGuidePlayer(@NonNull Context context, @Nullable StateListener listener) {
            Context resolved = context.getApplicationContext();
            this.appContext = resolved != null ? resolved : context;
            this.listener = listener;
            this.mainHandler = new Handler(Looper.getMainLooper());
        }

        public void toggleSpeak(@NonNull String itemKey, @Nullable String rawText) {
            if (activeKey != null && activeKey.equals(itemKey) && (playing || initializing)) {
                stop();
                return;
            }

            String cleanText = sanitizeForSpeech(rawText);
            if (cleanText.isEmpty()) {
                notifyState(playing, activeKey, currentSpeed, "暂无可朗读内容");
                return;
            }

            if (tts == null) {
                startInitializationAndQueue(itemKey, cleanText);
                return;
            }

            if (initializing || !ready) {
                pendingKey = itemKey;
                pendingCleanText = cleanText;
                activeKey = itemKey;
                activeCleanText = cleanText;
                notifyState(true, itemKey, currentSpeed, "正在准备语音导览…");
                return;
            }

            speakNow(itemKey, cleanText);
        }

        public float cycleSpeed() {
            currentSpeed = nextSpeed(currentSpeed);
            if (tts != null && ready) {
                try {
                    tts.setSpeechRate(currentSpeed);
                } catch (Exception e) {
                    Log.w(TAG, "Unable to update speech rate", e);
                }
            }
            if (playing && activeKey != null && activeCleanText != null && tts != null && ready) {
                speakNow(activeKey, activeCleanText);
            } else {
                notifyState(playing, activeKey, currentSpeed, null);
            }
            return currentSpeed;
        }

        public boolean isPlaying() {
            return playing;
        }

        @Nullable
        public String getActiveKey() {
            return activeKey;
        }

        public float getCurrentSpeed() {
            return currentSpeed;
        }

        public void stop() {
            playing = false;
            activeKey = null;
            activeCleanText = null;
            activeUtteranceId = null;
            pendingKey = null;
            pendingCleanText = null;
            if (tts != null) {
                try {
                    tts.stop();
                } catch (Exception e) {
                    Log.w(TAG, "Unable to stop TTS playback", e);
                }
            }
            notifyState(false, null, currentSpeed, null);
        }

        public void release() {
            initGeneration++;
            TextToSpeech existing = tts;
            tts = null;
            initializing = false;
            ready = false;
            boolean hadActiveState = playing || activeKey != null;
            playing = false;
            activeKey = null;
            activeCleanText = null;
            activeUtteranceId = null;
            pendingKey = null;
            pendingCleanText = null;
            if (existing != null) {
                shutdownEngineSafely(existing);
            }
            if (hadActiveState) {
                notifyState(false, null, currentSpeed, null);
            }
        }

        private void startInitializationAndQueue(@NonNull String itemKey, @NonNull String cleanText) {
            initializing = true;
            ready = false;
            pendingKey = itemKey;
            pendingCleanText = cleanText;
            activeKey = itemKey;
            activeCleanText = cleanText;
            notifyState(true, itemKey, currentSpeed, "正在准备语音导览…");

            List<String> triedEngines = new ArrayList<>();
            triedEngines.add("<default>");
            initializeEngine(null, triedEngines);
        }

        private void initializeEngine(
                @Nullable String explicitEnginePackage,
                @NonNull List<String> triedEngines
        ) {
            final int generation = ++initGeneration;
            initializing = true;
            ready = false;

            final TextToSpeech[] holder = new TextToSpeech[1];
            TextToSpeech.OnInitListener initListener = status -> mainHandler.post(() ->
                    handleEngineInitResult(
                            generation,
                            holder[0],
                            explicitEnginePackage,
                            triedEngines,
                            status
                    )
            );

            try {
                TextToSpeech engine = (explicitEnginePackage == null || explicitEnginePackage.isEmpty())
                        ? new TextToSpeech(appContext, initListener)
                        : new TextToSpeech(appContext, initListener, explicitEnginePackage);
                holder[0] = engine;
                tts = engine;
            } catch (Exception e) {
                Log.w(TAG, "Unable to construct TextToSpeech (engine="
                        + (explicitEnginePackage == null ? "<default>" : explicitEnginePackage)
                        + ", tried=" + triedEngines + ")", e);
                mainHandler.post(() -> handleEngineInitResult(
                        generation,
                        null,
                        explicitEnginePackage,
                        triedEngines,
                        TextToSpeech.ERROR
                ));
            }
        }

        private void handleEngineInitResult(
                int generation,
                @Nullable TextToSpeech created,
                @Nullable String explicitEnginePackage,
                @NonNull List<String> triedEngines,
                int status
        ) {
            if (generation != initGeneration || (created != null && tts != null && tts != created)) {
                shutdownEngineSafely(created);
                return;
            }
            if (status == TextToSpeech.SUCCESS && created != null) {
                initializing = false;
                ready = true;
                tts = created;
                configureSpeechAudioAttributes(created);
                attachUtteranceListener(created);
                String queuedKey = pendingKey;
                String queuedText = pendingCleanText;
                pendingKey = null;
                pendingCleanText = null;
                if (queuedKey != null && queuedText != null) {
                    speakNow(queuedKey, queuedText);
                }
                return;
            }

            tts = null;
            shutdownEngineSafely(created);

            if (explicitEnginePackage == null) {
                List<String> discovered = discoverTtsEnginePackages(appContext);
                String fallbackEngine = selectFallbackEnginePackage(discovered, null);
                if (fallbackEngine != null) {
                    triedEngines.add(fallbackEngine);
                    Log.w(TAG, "Default TTS init failed (status=" + status
                            + "); retrying explicit fallback engine=" + fallbackEngine
                            + " from discovered=" + discovered);
                    initializeEngine(fallbackEngine, triedEngines);
                    return;
                }
                Log.w(TAG, "Default TTS init failed (status=" + status
                        + "); no fallback engines discovered; tried=" + triedEngines);
            } else {
                Log.w(TAG, "Explicit TTS init failed (status=" + status
                        + ", engine=" + explicitEnginePackage
                        + ", tried=" + triedEngines + ")");
            }

            initializing = false;
            ready = false;
            playing = false;
            activeKey = null;
            activeCleanText = null;
            activeUtteranceId = null;
            pendingKey = null;
            pendingCleanText = null;
            notifyState(false, null, currentSpeed, "语音引擎不可用，请在系统 TTS 设置中检查");
        }

        private static void shutdownEngineSafely(@Nullable TextToSpeech engine) {
            if (engine == null) {
                return;
            }
            try {
                engine.stop();
            } catch (Exception e) {
                Log.w(TAG, "Unable to stop TTS during shutdown", e);
            }
            try {
                engine.shutdown();
            } catch (Exception e) {
                Log.w(TAG, "Unable to shut down TTS", e);
            }
        }

        private void attachUtteranceListener(@NonNull TextToSpeech engine) {
            engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String utteranceId) {
                    postToMain(() -> {
                        if (utteranceId == null || !utteranceId.equals(activeUtteranceId)) {
                            return;
                        }
                        playing = true;
                        notifyState(true, activeKey, currentSpeed, null);
                    });
                }

                @Override
                public void onDone(String utteranceId) {
                    postToMain(() -> {
                        if (utteranceId == null || !utteranceId.equals(activeUtteranceId)) {
                            return;
                        }
                        playing = false;
                        activeKey = null;
                        activeCleanText = null;
                        activeUtteranceId = null;
                        notifyState(false, null, currentSpeed, null);
                    });
                }

                @Override
                @Deprecated
                public void onError(String utteranceId) {
                    handleUtteranceError(utteranceId);
                }

                @Override
                public void onError(String utteranceId, int errorCode) {
                    handleUtteranceError(utteranceId);
                }

                @Override
                public void onStop(String utteranceId, boolean interrupted) {
                    if (interrupted) {
                        return;
                    }
                    postToMain(() -> {
                        if (utteranceId == null || !utteranceId.equals(activeUtteranceId)) {
                            return;
                        }
                        playing = false;
                        activeKey = null;
                        activeCleanText = null;
                        activeUtteranceId = null;
                        notifyState(false, null, currentSpeed, null);
                    });
                }
            });
        }

        private void handleUtteranceError(@Nullable String utteranceId) {
            postToMain(() -> {
                if (utteranceId == null || !utteranceId.equals(activeUtteranceId)) {
                    return;
                }
                playing = false;
                activeKey = null;
                activeCleanText = null;
                activeUtteranceId = null;
                notifyState(false, null, currentSpeed, "语音播报失败，请在系统设置中检查 TTS 语音包");
            });
        }

        private void speakNow(@NonNull String itemKey, @NonNull String cleanText) {
            TextToSpeech engine = tts;
            if (engine == null || !ready) {
                startInitializationAndQueue(itemKey, cleanText);
                return;
            }
            try {
                applyLanguageWithFallback(engine, detectPreferredLocale(cleanText));
                engine.setSpeechRate(currentSpeed);
                String utteranceId = "pilgrim_guide_" + (++utteranceCounter);
                activeKey = itemKey;
                activeCleanText = cleanText;
                activeUtteranceId = utteranceId;
                playing = true;
                int result = engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId);
                if (result == TextToSpeech.ERROR) {
                    playing = false;
                    activeKey = null;
                    activeCleanText = null;
                    activeUtteranceId = null;
                    notifyState(false, null, currentSpeed, "语音播报启动失败，请检查系统 TTS 设置");
                } else {
                    notifyState(true, itemKey, currentSpeed, null);
                }
            } catch (Exception e) {
                Log.w(TAG, "Unable to speak audio guide", e);
                playing = false;
                activeKey = null;
                activeCleanText = null;
                activeUtteranceId = null;
                notifyState(false, null, currentSpeed, "语音播报失败，请检查系统 TTS 设置");
            }
        }

        private void applyLanguageWithFallback(@NonNull TextToSpeech engine, @NonNull Locale preferred) {
            int langStatus = engine.setLanguage(preferred);
            if (langStatus == TextToSpeech.LANG_MISSING_DATA || langStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
                if (!Locale.SIMPLIFIED_CHINESE.equals(preferred)) {
                    langStatus = engine.setLanguage(Locale.SIMPLIFIED_CHINESE);
                }
                if (langStatus == TextToSpeech.LANG_MISSING_DATA || langStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.getDefault());
                }
            }
        }

        private void postToMain(@NonNull Runnable action) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                action.run();
            } else {
                mainHandler.post(action);
            }
        }

        private void notifyState(
                boolean isPlaying,
                @Nullable String key,
                float speed,
                @Nullable String statusHint
        ) {
            if (listener == null) {
                return;
            }
            postToMain(() -> listener.onPlaybackStateChanged(isPlaying, key, speed, statusHint));
        }
    }
}
