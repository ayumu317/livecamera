package com.example.livecamera;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure, unit-testable helper for Agent Workspace:
 * 1) Aggregates thinking text + multi-step tool/stage trace items into concise Chinese DESIGN.md
 *    Trace summary headers and clean per-step badge labels without leaking raw API/JSON noise.
 * 2) Safely normalizes and resolves optional carried-photo thumbnail URIs from scene/diary context.
 */
public final class AgentTraceSummaryHelper {

    public enum StepStatus {
        RUNNING,
        COMPLETED,
        FAILED
    }

    public static final class TraceStep {
        @NonNull public final String rawLabel;
        @NonNull public final String displayLabel;
        @NonNull public final String badgeLabel;
        @NonNull public final StepStatus status;

        public TraceStep(
                @Nullable String rawLabel,
                @Nullable String displayLabel,
                @Nullable String badgeLabel,
                @NonNull StepStatus status
        ) {
            this.rawLabel = safeTrim(rawLabel);
            String cleaned = safeTrim(displayLabel);
            this.displayLabel = cleaned.isEmpty() ? sanitizeStepLabel(this.rawLabel, status) : cleaned;
            String badge = safeTrim(badgeLabel);
            this.badgeLabel = badge.isEmpty() ? resolveStepBadge(this.rawLabel, status) : badge;
            this.status = status;
        }

        @NonNull
        public static TraceStep fromRaw(@Nullable String rawLabel, @NonNull StepStatus status) {
            String raw = safeTrim(rawLabel);
            String display = sanitizeStepLabel(raw, status);
            String badge = resolveStepBadge(raw.isEmpty() ? display : raw, status);
            return new TraceStep(raw, display, badge, status);
        }

        @NonNull
        public TraceStep withStatus(@NonNull StepStatus nextStatus) {
            if (this.status == nextStatus) {
                return this;
            }
            return fromRaw(this.rawLabel.isEmpty() ? this.displayLabel : this.rawLabel, nextStatus);
        }
    }

    public static final class TraceSummary {
        public final boolean visible;
        public final boolean active;
        public final boolean hasError;
        public final boolean hasThinking;
        public final int totalSteps;
        public final int runningSteps;
        public final int completedSteps;
        public final int failedSteps;
        @NonNull public final String headerText;
        @NonNull public final String countBadgeText;
        @NonNull public final String thinkingText;
        @NonNull public final List<TraceStep> steps;

        public TraceSummary(
                boolean visible,
                boolean active,
                boolean hasError,
                boolean hasThinking,
                int totalSteps,
                int runningSteps,
                int completedSteps,
                int failedSteps,
                @NonNull String headerText,
                @NonNull String countBadgeText,
                @NonNull String thinkingText,
                @NonNull List<TraceStep> steps
        ) {
            this.visible = visible;
            this.active = active;
            this.hasError = hasError;
            this.hasThinking = hasThinking;
            this.totalSteps = totalSteps;
            this.runningSteps = runningSteps;
            this.completedSteps = completedSteps;
            this.failedSteps = failedSteps;
            this.headerText = headerText;
            this.countBadgeText = countBadgeText;
            this.thinkingText = thinkingText;
            this.steps = Collections.unmodifiableList(new ArrayList<>(steps));
        }

        @NonNull
        public static TraceSummary empty() {
            return new TraceSummary(
                    false,
                    false,
                    false,
                    false,
                    0,
                    0,
                    0,
                    0,
                    "",
                    "",
                    "",
                    Collections.emptyList()
            );
        }
    }

    private static final Pattern PATTERN_JSON_BRACE = Pattern.compile("\\{[^{}]*\\}");
    private static final Pattern PATTERN_JSON_BRACKET = Pattern.compile("\\[[^\\[\\]]*\\]");
    private static final Pattern PATTERN_XML_TAG = Pattern.compile("<[^>]{1,160}>");
    private static final Pattern PATTERN_URL = Pattern.compile("https?://\\S+");
    private static final Pattern PATTERN_API_PATH = Pattern.compile("(?<![A-Za-z0-9_])/api/[A-Za-z0-9_./-]+");
    private static final Pattern PATTERN_HTTP_CODE = Pattern.compile("\\bHTTP\\s*\\d{3}\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PATTERN_JAVA_EXCEPTION = Pattern.compile("\\b(?:java|javax|android|okhttp3|com\\.example)\\.[A-Za-z0-9_.]+Exception\\b:?");
    private static final Pattern PATTERN_KV_NOISE = Pattern.compile("\\b[a-z_]{3,28}\\s*=\\s*[^\\s,，;；]+");
    private static final Pattern PATTERN_WHITESPACE = Pattern.compile("\\s+");
    private static final Pattern PATTERN_SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*:.*");

    private static final String[] CONTEXT_PHOTO_JSON_KEYS = {
            "photo_uri",
            "local_photo_uri",
            "local_image_uri",
            "image_uri",
            "photo_path",
            "local_image_path",
            "thumbnail_uri",
            "image_url"
    };

    private AgentTraceSummaryHelper() {
    }

    @NonNull
    public static TraceSummary summarize(
            @Nullable String thinkingText,
            boolean thinkingActive,
            @Nullable List<TraceStep> rawSteps,
            boolean turnCompleted
    ) {
        return summarize(thinkingText, thinkingActive, 0L, rawSteps, turnCompleted);
    }

    @NonNull
    public static TraceSummary summarize(
            @Nullable String thinkingText,
            boolean thinkingActive,
            long thinkingElapsedMs,
            @Nullable List<TraceStep> rawSteps,
            boolean turnCompleted
    ) {
        String cleanThinking = safeTrim(thinkingText);
        boolean hasThinking = !cleanThinking.isEmpty();

        List<TraceStep> normalizedSteps = new ArrayList<>();
        if (rawSteps != null) {
            for (TraceStep step : rawSteps) {
                if (step == null) {
                    continue;
                }
                StepStatus effectiveStatus = (turnCompleted && step.status == StepStatus.RUNNING)
                        ? StepStatus.COMPLETED
                        : step.status;
                TraceStep cleanStep = step.status == effectiveStatus ? step : step.withStatus(effectiveStatus);
                if (!cleanStep.displayLabel.isEmpty()) {
                    normalizedSteps.add(cleanStep);
                }
            }
        }

        boolean effectiveThinkingActive = !turnCompleted && thinkingActive;
        int totalSteps = normalizedSteps.size();
        int runningSteps = 0;
        int completedSteps = 0;
        int failedSteps = 0;
        int lastRunningIndex = -1;
        for (int i = 0; i < totalSteps; i++) {
            StepStatus st = normalizedSteps.get(i).status;
            if (st == StepStatus.RUNNING) {
                runningSteps++;
                lastRunningIndex = i;
            } else if (st == StepStatus.FAILED) {
                failedSteps++;
            } else {
                completedSteps++;
            }
        }

        if (!hasThinking && !effectiveThinkingActive && totalSteps == 0) {
            return TraceSummary.empty();
        }

        boolean isActive = !turnCompleted && (effectiveThinkingActive || runningSteps > 0);
        boolean hasError = failedSteps > 0;
        String headerText;
        String countBadgeText;

        if (isActive) {
            if (totalSteps == 0) {
                headerText = "思考中…";
                countBadgeText = "思考中";
            } else if (runningSteps == 0 && effectiveThinkingActive) {
                headerText = completedSteps > 0
                        ? ("思考中（已完成 " + completedSteps + " 步检索）…")
                        : "思考中…";
                countBadgeText = "思考中";
            } else {
                int stepIdx = lastRunningIndex >= 0 ? lastRunningIndex : (totalSteps - 1);
                int stepNumber = stepIdx + 1;
                String activeAction = buildActiveHeaderAction(normalizedSteps.get(stepIdx));
                headerText = activeAction + "（第 " + stepNumber + " 步）…";
                countBadgeText = "第 " + stepNumber + " 步";
            }
        } else {
            if (totalSteps == 0) {
                if (thinkingElapsedMs >= 200L) {
                    headerText = String.format(Locale.US, "已完成深度思考（%.1fs）", thinkingElapsedMs / 1000.0);
                } else {
                    headerText = "已完成深度思考";
                }
                countBadgeText = "思考";
            } else if (hasThinking) {
                if (failedSteps > 0) {
                    headerText = completedSteps > 0
                            ? ("已思考并完成 " + completedSteps + " 步检索（" + failedSteps + " 步异常）")
                            : ("已思考 · " + failedSteps + " 步调用异常");
                    countBadgeText = failedSteps + " 项异常";
                } else {
                    headerText = "已思考并完成 " + totalSteps + " 步检索";
                    countBadgeText = totalSteps + " 步";
                }
            } else {
                if (failedSteps > 0) {
                    headerText = completedSteps > 0
                            ? ("已完成 " + completedSteps + " 步工具调用（" + failedSteps + " 步异常）")
                            : (failedSteps + " 步工具调用异常");
                    countBadgeText = failedSteps + " 项异常";
                } else {
                    headerText = "已完成 " + totalSteps + " 步工具调用";
                    countBadgeText = totalSteps + " 步";
                }
            }
        }

        return new TraceSummary(
                true,
                isActive,
                hasError,
                hasThinking,
                totalSteps,
                runningSteps,
                completedSteps,
                failedSteps,
                headerText,
                countBadgeText,
                cleanThinking,
                normalizedSteps
        );
    }

    @NonNull
    public static String sanitizeStepLabel(@Nullable String rawStage, @NonNull StepStatus status) {
        String raw = safeTrim(rawStage);
        if (raw.isEmpty()) {
            return "";
        }

        String knownToolLabel = mapKnownInternalToolLabel(raw);
        String cleaned;
        if (!knownToolLabel.isEmpty()) {
            cleaned = knownToolLabel;
        } else {
            cleaned = stripInternalNoise(raw);
        }

        if (cleaned.isEmpty()) {
            cleaned = status == StepStatus.FAILED ? "辅助检索" : "检索圣地与行程";
        }

        if (status == StepStatus.COMPLETED) {
            if (cleaned.startsWith("正在")) {
                cleaned = "已" + cleaned.substring(2);
            }
        } else if (status == StepStatus.FAILED) {
            if (cleaned.startsWith("正在")) {
                cleaned = cleaned.substring(2).trim();
            }
            if (!cleaned.contains("失败")
                    && !cleaned.contains("异常")
                    && !cleaned.contains("超时")
                    && !cleaned.contains("未能完成")) {
                cleaned = cleaned + "（未能完成）";
            }
        }
        return cleaned;
    }

    @NonNull
    public static String resolveStepBadge(@Nullable String rawOrCleanLabel, @NonNull StepStatus status) {
        String lower = safeTrim(rawOrCleanLabel).toLowerCase(Locale.ROOT);
        if (lower.contains("propose_add")
                || lower.contains("travel_plan")
                || lower.contains("待出行")
                || lower.contains("行程")
                || lower.contains("路线")
                || lower.contains("提案")
                || lower.contains("route")) {
            return "行程规划";
        }
        if (lower.contains("pilgrim_diary")
                || lower.contains("diary")
                || lower.contains("手帐")
                || lower.contains("日记")
                || lower.contains("打卡")) {
            return "巡礼手帐";
        }
        if (lower.contains("navigate_app")
                || lower.contains("app_preference")
                || lower.contains("get_app_state")
                || lower.contains("接管")
                || lower.contains("偏好")
                || lower.contains("实时状态")
                || lower.contains("应用")) {
            return "应用联动";
        }
        if (lower.contains("search_anime_spots")
                || lower.contains("anitabi")
                || lower.contains("机位")
                || lower.contains("圣地")
                || lower.contains("地标")
                || lower.contains("spot")) {
            return "圣地检索";
        }
        if (lower.contains("自动切换")
                || lower.contains("直连")
                || lower.contains("云端")
                || lower.contains("模型")
                || lower.contains("fallback")) {
            return "通道切换";
        }
        if (lower.contains("思考") || lower.contains("reason")) {
            return "深度思考";
        }
        if (status == StepStatus.FAILED) {
            return "异常";
        }
        if (lower.contains("检索") || lower.contains("查询") || lower.contains("读取") || lower.contains("核对")) {
            return "信息检索";
        }
        return "步骤";
    }

    public static boolean looksLikeFailureStage(@Nullable String rawStage) {
        String raw = safeTrim(rawStage);
        if (raw.isEmpty()) {
            return false;
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("自动切换")) {
            return false;
        }
        return lower.contains("失败")
                || lower.contains("异常")
                || lower.contains("超时")
                || lower.contains("出错")
                || lower.contains("failed")
                || lower.contains("timeout")
                || lower.contains("error");
    }

    /**
     * Safely normalizes an optional image URI or local file path for thumbnail display.
     * Returns empty string if input is null, blank, malformed, or uses an unsafe/unsupported scheme.
     */
    @NonNull
    public static String normalizeThumbnailUri(@Nullable String rawUri) {
        String candidate = safeTrim(rawUri);
        if (candidate.length() >= 2
                && ((candidate.startsWith("\"") && candidate.endsWith("\""))
                || (candidate.startsWith("'") && candidate.endsWith("'")))) {
            candidate = candidate.substring(1, candidate.length() - 1).trim();
        }
        if (candidate.isEmpty()) {
            return "";
        }
        String lower = candidate.toLowerCase(Locale.ROOT);
        if ("null".equals(lower) || "none".equals(lower) || "undefined".equals(lower)) {
            return "";
        }
        for (int i = 0; i < candidate.length(); i++) {
            char ch = candidate.charAt(i);
            if (ch < 0x20 || ch == 0x7F) {
                return "";
            }
        }
        if (containsPathTraversal(candidate)) {
            return "";
        }

        if (lower.startsWith("content://")) {
            String rest = candidate.substring("content://".length()).trim();
            return rest.isEmpty() || rest.startsWith("/") ? "" : candidate;
        }
        if (lower.startsWith("android.resource://")) {
            String rest = candidate.substring("android.resource://".length()).trim();
            return rest.isEmpty() || rest.startsWith("/") ? "" : candidate;
        }
        if (lower.startsWith("file://")) {
            String rest = candidate.substring("file://".length()).trim();
            if (rest.isEmpty() || "/".equals(rest)) {
                return "";
            }
            if (rest.startsWith("/")) {
                return "file://" + rest;
            }
            return "";
        }
        if (lower.startsWith("file:/")) {
            String rest = candidate.substring("file:".length()).trim();
            if (rest.length() <= 1) {
                return "";
            }
            return "file://" + rest;
        }
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            int schemeEnd = candidate.indexOf("://");
            String rest = candidate.substring(schemeEnd + 3).trim();
            if (rest.isEmpty() || rest.startsWith("/") || rest.startsWith(".") || rest.contains(" ")) {
                return "";
            }
            int slashIdx = rest.indexOf('/');
            String host = slashIdx >= 0 ? rest.substring(0, slashIdx) : rest;
            return host.isEmpty() ? "" : candidate;
        }
        if (candidate.startsWith("/")) {
            if (candidate.length() <= 1 || candidate.startsWith("//")) {
                return "";
            }
            return "file://" + candidate;
        }
        if (PATTERN_SCHEME.matcher(candidate).matches()) {
            return "";
        }
        return "";
    }

    /**
     * Resolves an optional photo thumbnail URI from an explicit carried URI string or context snapshot.
     */
    @NonNull
    public static String resolveContextThumbnailUri(
            @Nullable TourAgentModels.AgentContextSnapshot context,
            @Nullable String explicitUri
    ) {
        String normalizedExplicit = normalizeThumbnailUri(explicitUri);
        if (!normalizedExplicit.isEmpty()) {
            return normalizedExplicit;
        }
        if (context == null) {
            return "";
        }
        if (context.sceneEvidence != null) {
            String fromEvidence = normalizeThumbnailUri(context.sceneEvidence.imageUrl);
            if (!fromEvidence.isEmpty()) {
                return fromEvidence;
            }
        }
        for (TourAgentModels.AgentStopItem stop : context.existingStops) {
            if (stop == null) {
                continue;
            }
            String fromStop = normalizeThumbnailUri(stop.imageUrl);
            if (!fromStop.isEmpty()) {
                return fromStop;
            }
        }
        return "";
    }

    /**
     * Extracts an optional photo thumbnail URI from serialized context JSON (if present).
     */
    @NonNull
    public static String extractThumbnailUriFromContextJson(@Nullable String rawContextJson) {
        String trimmed = safeTrim(rawContextJson);
        if (trimmed.isEmpty()) {
            return "";
        }
        try {
            JsonElement parsed = JsonParser.parseString(trimmed);
            if (!parsed.isJsonObject()) {
                return "";
            }
            JsonObject obj = parsed.getAsJsonObject();
            for (String key : CONTEXT_PHOTO_JSON_KEYS) {
                String value = optJsonString(obj, key);
                String normalized = normalizeThumbnailUri(value);
                if (!normalized.isEmpty()) {
                    return normalized;
                }
            }
            if (obj.has("scene_evidence") && obj.get("scene_evidence").isJsonObject()) {
                String evidenceImg = normalizeThumbnailUri(
                        optJsonString(obj.getAsJsonObject("scene_evidence"), "image_url")
                );
                if (!evidenceImg.isEmpty()) {
                    return evidenceImg;
                }
            }
            if (obj.has("diary_entries") && obj.get("diary_entries").isJsonArray()) {
                JsonArray diaries = obj.getAsJsonArray("diary_entries");
                for (JsonElement item : diaries) {
                    if (!item.isJsonObject()) {
                        continue;
                    }
                    JsonObject dObj = item.getAsJsonObject();
                    for (String key : CONTEXT_PHOTO_JSON_KEYS) {
                        String normalized = normalizeThumbnailUri(optJsonString(dObj, key));
                        if (!normalized.isEmpty()) {
                            return normalized;
                        }
                    }
                }
            }
            if (obj.has("existing_stops") && obj.get("existing_stops").isJsonArray()) {
                JsonArray stops = obj.getAsJsonArray("existing_stops");
                for (JsonElement item : stops) {
                    if (!item.isJsonObject()) {
                        continue;
                    }
                    String normalized = normalizeThumbnailUri(optJsonString(item.getAsJsonObject(), "image_url"));
                    if (!normalized.isEmpty()) {
                        return normalized;
                    }
                }
            }
        } catch (Exception ignored) {
            return "";
        }
        return "";
    }

    @NonNull
    private static String buildActiveHeaderAction(@NonNull TraceStep step) {
        String label = safeTrim(step.displayLabel);
        if (label.isEmpty() || "检索圣地与行程".equals(label) || "辅助检索".equals(label)) {
            return "正在检索圣地与行程";
        }
        if (label.startsWith("正在")) {
            return truncateQuietly(label, 18);
        }
        if (label.startsWith("已") || label.contains("暂未开放")) {
            return "正在检索圣地与行程";
        }
        return truncateQuietly("正在" + label, 18);
    }

    @NonNull
    private static String mapKnownInternalToolLabel(@NonNull String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("search_anime_spots")) {
            return "正在检索圣地机位";
        }
        if (lower.contains("list_pilgrim_diary")) {
            return "正在读取巡礼手帐";
        }
        if (lower.contains("list_travel_plans")) {
            return "正在读取待出行计划";
        }
        if (lower.contains("get_app_state")) {
            return "正在同步应用实时状态";
        }
        if (lower.contains("propose_add_spots_to_plan")) {
            return "正在生成行程更新提案";
        }
        if (lower.contains("navigate_app_screen")) {
            return "正在联动应用页面";
        }
        if (lower.contains("update_app_preference")) {
            return "正在更新应用偏好设置";
        }
        if (lower.contains("save_pilgrim_diary_note")) {
            return "正在写入本地巡礼手帐";
        }
        return "";
    }

    @NonNull
    private static String stripInternalNoise(@NonNull String raw) {
        String text = raw;
        text = PATTERN_XML_TAG.matcher(text).replaceAll(" ");
        // Strip nested JSON blocks conservatively (up to 3 passes)
        for (int pass = 0; pass < 3; pass++) {
            String next = PATTERN_JSON_BRACE.matcher(text).replaceAll(" ");
            next = PATTERN_JSON_BRACKET.matcher(next).replaceAll(" ");
            if (next.equals(text)) {
                break;
            }
            text = next;
        }
        text = PATTERN_URL.matcher(text).replaceAll(" ");
        text = PATTERN_API_PATH.matcher(text).replaceAll(" ");
        text = PATTERN_HTTP_CODE.matcher(text).replaceAll(" ");
        text = PATTERN_JAVA_EXCEPTION.matcher(text).replaceAll(" ");
        text = PATTERN_KV_NOISE.matcher(text).replaceAll(" ");
        text = PATTERN_WHITESPACE.matcher(text).replaceAll(" ").trim();

        while (text.endsWith("…") || text.endsWith("...") || text.endsWith(":") || text.endsWith("：")) {
            if (text.endsWith("...")) {
                text = text.substring(0, text.length() - 3).trim();
            } else {
                text = text.substring(0, text.length() - 1).trim();
            }
        }
        while (text.startsWith(":") || text.startsWith("：") || text.startsWith("-") || text.startsWith("·")) {
            text = text.substring(1).trim();
        }
        if (looksPurelyTechnicalAscii(text)) {
            return "";
        }
        return text;
    }

    private static boolean looksPurelyTechnicalAscii(@NonNull String text) {
        if (text.isEmpty()) {
            return true;
        }
        boolean hasCjk = false;
        boolean hasUnderscoreOrBrace = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch >= 0x4E00 && ch <= 0x9FFF) {
                hasCjk = true;
                break;
            }
            if (ch == '_' || ch == '{' || ch == '}' || ch == '[' || ch == ']') {
                hasUnderscoreOrBrace = true;
            }
        }
        return !hasCjk && hasUnderscoreOrBrace;
    }

    private static boolean containsPathTraversal(@NonNull String uri) {
        return uri.contains("/../")
                || uri.endsWith("/..")
                || uri.contains("\\..\\")
                || uri.endsWith("\\..");
    }

    @NonNull
    private static String truncateQuietly(@NonNull String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        return text.substring(0, Math.max(1, maxChars)).trim();
    }

    @NonNull
    private static String optJsonString(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key) == null || obj.get(key).isJsonNull()) {
            return "";
        }
        try {
            if (obj.get(key).isJsonPrimitive()) {
                return safeTrim(obj.get(key).getAsString());
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    @NonNull
    private static String safeTrim(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
