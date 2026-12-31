package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Dedicated settings store for the Pilgrimage Agent's LLM channel (OpenCode Go + Custom 3rd-party models)
 * and 6-stop Codex-style reasoning effort slider.
 * Intentionally isolated from VisionSettings so image recognition models and Agent chat models
 * remain independent until future unification.
 */
public final class AgentModelSettings {

    public static final String PREFS_NAME = "livecamera_agent_settings";

    public static final String PROVIDER_OPENCODE_GO = "opencode-go";
    public static final String PROVIDER_CUSTOM = "custom";

    public static final String PROTOCOL_OPENAI_CHAT = "openai-chat";
    public static final String PROTOCOL_OPENAI_RESPONSES = "openai-responses";
    public static final String PROTOCOL_ANTHROPIC_MESSAGES = "anthropic-messages";

    public static final String DEFAULT_OPENCODE_MODEL_ID = "deepseek-v4.1-flash";
    public static final String DEFAULT_EFFORT = "low";
    public static final int DEFAULT_EFFORT_INDEX = 2;
    public static final int DEFAULT_CONTEXT_WINDOW_TOKENS = 300_000;
    public static final int MIN_CONTEXT_WINDOW_TOKENS = 16_000;
    public static final int MAX_CONTEXT_WINDOW_TOKENS = 2_000_000;

    public static final String[] EFFORT_VALUES = {
            "none", "minimal", "low", "medium", "high", "xhigh"
    };
    public static final String[] EFFORT_LABELS = {
            "轻度", "低", "中", "高", "Max", "Ultra"
    };
    public static final String[] EFFORT_DESCRIPTIONS = {
            "极速直出 · 轻度思考，适合简单问答",
            "轻量推理 · 低延迟响应",
            "均衡思考 · 日常巡礼问答推荐",
            "深度推理 · 适合多站点路线与镜头考据",
            "Max 深度推演 · 复杂行程全景编排",
            "Ultra 极限星穹思考 · 最强多维推演"
    };
    public static final int[] EFFORT_ACCENT_COLORS = {
            0xFF0EA5E9, // 轻度: 冰晴天蓝
            0xFF2563EB, // 低: 晴空电蓝
            0xFF4666F6, // 中: 星穹靛蓝
            0xFF6D28D9, // 高: 极光紫罗兰
            0xFF9333EA, // Max: 霓虹幻紫
            0xFFC026D3  // Ultra: 星云樱紫
    };
    public static final int[] EFFORT_ACCENT_COLORS_DARK = {
            0xFF38BDF8, // 轻度: 星夜天蓝
            0xFF60A5FA, // 低: 星夜电蓝
            0xFF818CF8, // 中: 星夜靛蓝
            0xFFA78BFA, // 高: 星夜紫罗兰
            0xFFC084FC, // Max: 星夜霓虹紫
            0xFFE879F9  // Ultra: 星夜樱紫
    };

    private static final String KEY_ACTIVE_PROVIDER = "agent_active_provider";
    private static final String KEY_ACTIVE_MODEL_ID = "agent_active_model_id";
    private static final String KEY_ACTIVE_CUSTOM_ID = "agent_active_custom_id";
    private static final String KEY_REASONING_EFFORT = "agent_reasoning_effort";
    private static final String KEY_ULTRA_FAST = "agent_ultra_fast_enabled";
    private static final String KEY_CONTEXT_WINDOW_TOKENS = "agent_context_window_tokens";
    private static final String KEY_AUTO_COMPACT_ENABLED = "agent_auto_compact_enabled";
    private static final String KEY_AUTO_COMPACT_THRESHOLD = "agent_auto_compact_threshold";
    private static final String KEY_APP_TAKEOVER_ENABLED = "agent_app_takeover_enabled";
    private static final String KEY_SHOW_REASONING_CHAIN = "agent_show_reasoning_chain";
    private static final String KEY_ADVANCED_DIRECT_ENABLED = "agent_advanced_direct_enabled";
    private static final String KEY_OPENCODE_BASE_OVERRIDE = "agent_opencode_base_url";
    private static final String KEY_OPENCODE_CRED_OVERRIDE = "agent_opencode_credential";
    private static final String KEY_OPENCODE_CACHED_MODELS = "agent_opencode_cached_models";
    private static final String KEY_CHANNEL_CACHED_MODELS_PREFIX = "agent_channel_models_";
    private static final String KEY_CUSTOM_MODELS = "agent_custom_models_json";
    private static final String KEY_LEGACY_OPENCODE_MIGRATED = "agent_legacy_opencode_migrated";

    private static final Gson GSON = new Gson();
    private final SharedPreferences prefs;

    public static final class ModelOption {
        @NonNull public final String id;
        @NonNull public final String label;
        @NonNull public final String subtitle;
        @NonNull public final String protocol;
        public final boolean supportsReasoning;

        public ModelOption(
                @NonNull String id,
                @NonNull String label,
                @NonNull String subtitle,
                @NonNull String protocol,
                boolean supportsReasoning
        ) {
            this.id = id;
            this.label = label;
            this.subtitle = subtitle;
            this.protocol = protocol;
            this.supportsReasoning = supportsReasoning;
        }
    }

    public static final class CustomModelProfile {
        @NonNull public final String id;
        @NonNull public final String label;
        @NonNull public final String baseUrl;
        @NonNull public final String modelId;
        @NonNull public final String protocol;
        @NonNull public final String credential;
        public final boolean supportsReasoning;

        public CustomModelProfile(
                @Nullable String id,
                @NonNull String label,
                @NonNull String baseUrl,
                @NonNull String modelId,
                @Nullable String protocol,
                @Nullable String credential,
                boolean supportsReasoning
        ) {
            String cleanId = id == null ? "" : id.trim();
            this.id = cleanId.isEmpty() ? "custom_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10) : cleanId;
            this.label = label.trim();
            this.baseUrl = trimTrailingSlash(baseUrl);
            this.modelId = modelId.trim();
            String p = protocol == null ? "" : protocol.trim();
            this.protocol = (PROTOCOL_OPENAI_RESPONSES.equals(p) || PROTOCOL_ANTHROPIC_MESSAGES.equals(p))
                    ? p
                    : PROTOCOL_OPENAI_CHAT;
            this.credential = credential == null ? "" : credential.trim();
            this.supportsReasoning = supportsReasoning;
        }

        String channelName() {
            try {
                String host = java.net.URI.create(baseUrl).getHost();
                if ("opencode.ai".equalsIgnoreCase(host)) return "OpenCode";
                if ("api.deepseek.com".equalsIgnoreCase(host)) return "DeepSeek";
                if (host != null) return host;
            } catch (IllegalArgumentException ignored) {
                // Never display an unparsed endpoint, which could include credentials.
            }
            return "自定义渠道";
        }

        @NonNull
        public JsonObject toJson() {
            JsonObject obj = new JsonObject();
            obj.addProperty("id", id);
            obj.addProperty("label", label);
            obj.addProperty("base_url", baseUrl);
            obj.addProperty("model_id", modelId);
            obj.addProperty("protocol", protocol);
            obj.addProperty("credential", credential);
            obj.addProperty("supports_reasoning", supportsReasoning);
            return obj;
        }

        @Nullable
        public static CustomModelProfile fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String label = TourAgentModels.optString(obj, "label");
            String baseUrl = TourAgentModels.optString(obj, "base_url");
            String modelId = TourAgentModels.optString(obj, "model_id");
            if (label.isEmpty() || baseUrl.isEmpty() || modelId.isEmpty()) return null;
            return new CustomModelProfile(
                    TourAgentModels.optString(obj, "id"),
                    label,
                    baseUrl,
                    modelId,
                    TourAgentModels.optString(obj, "protocol"),
                    TourAgentModels.optString(obj, "credential"),
                    !obj.has("supports_reasoning") || TourAgentModels.optBoolean(obj, "supports_reasoning")
            );
        }
    }

    public static final class ResolvedEndpoint {
        @NonNull public final String providerType;
        @NonNull public final String displayLabel;
        @NonNull public final String baseUrl;
        @NonNull public final String modelId;
        @NonNull public final String protocol;
        @NonNull public final String credential;
        @NonNull public final String reasoningEffort;
        public final boolean supportsReasoning;
        public final boolean ultraFast;
        public final int contextWindowTokens;

        ResolvedEndpoint(
                @NonNull String providerType,
                @NonNull String displayLabel,
                @NonNull String baseUrl,
                @NonNull String modelId,
                @NonNull String protocol,
                @NonNull String credential,
                @NonNull String reasoningEffort,
                boolean supportsReasoning,
                boolean ultraFast,
                int contextWindowTokens
        ) {
            this.providerType = providerType;
            this.displayLabel = displayLabel;
            this.baseUrl = baseUrl;
            this.modelId = modelId;
            this.protocol = protocol;
            this.credential = credential;
            this.reasoningEffort = reasoningEffort;
            this.supportsReasoning = supportsReasoning;
            this.ultraFast = ultraFast;
            this.contextWindowTokens = Math.max(MIN_CONTEXT_WINDOW_TOKENS,
                    Math.min(MAX_CONTEXT_WINDOW_TOKENS, contextWindowTokens));
        }

        public boolean isReady() {
            return !baseUrl.isEmpty() && !modelId.isEmpty() && !credential.isEmpty();
        }
    }

    public AgentModelSettings(@NonNull Context context) {
        this(context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
    }

    AgentModelSettings(@NonNull SharedPreferences prefs) {
        this.prefs = prefs;
        migrateLegacyOpenCodeConfigIfNeeded();
    }

    /**
     * One-time seamless migration: moves any previously configured legacy OpenCode Go credential
     * into the unified Custom Third-Party Model list so existing users keep working without re-entering keys.
     */
    private void migrateLegacyOpenCodeConfigIfNeeded() {
        if (prefs.getBoolean(KEY_LEGACY_OPENCODE_MIGRATED, false)) {
            return;
        }
        String legacyCred = getOpenCodeCredential();
        if (!legacyCred.isEmpty()) {
            String legacyBase = getOpenCodeBaseUrl();
            String legacyModelId = getActiveOpenCodeModelId();
            List<CustomModelProfile> existing = new ArrayList<>(getCustomProfiles());
            CustomModelProfile matched = null;
            for (CustomModelProfile p : existing) {
                if (p.baseUrl.equalsIgnoreCase(legacyBase) && p.modelId.equalsIgnoreCase(legacyModelId)) {
                    matched = p;
                    break;
                }
            }
            if (matched == null) {
                String label = prettifyModelLabel(legacyModelId);
                for (ModelOption opt : getOpenCodeRecommendedModels()) {
                    if (opt.id.equals(legacyModelId)) {
                        label = opt.label;
                        break;
                    }
                }
                matched = new CustomModelProfile(
                        "custom_migrated_direct",
                        label,
                        legacyBase,
                        legacyModelId,
                        PROTOCOL_OPENAI_CHAT,
                        legacyCred,
                        true
                );
                existing.add(0, matched);
                saveCustomProfiles(existing);
            }
            if (!PROVIDER_CUSTOM.equals(prefs.getString(KEY_ACTIVE_PROVIDER, PROVIDER_CUSTOM))
                    || getActiveCustomProfileId().isEmpty()) {
                selectCustomProfile(matched.id);
            }
        }
        prefs.edit().putBoolean(KEY_LEGACY_OPENCODE_MIGRATED, true).apply();
    }

    @NonNull
    public List<ModelOption> getOpenCodeRecommendedModels() {
        Map<String, ModelOption> map = new LinkedHashMap<>();
        addBuiltin(map, "deepseek-v4.1-flash", "DeepSeek V4.1 Flash", "推荐默认 · 快速响应与清晰推理", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "deepseek-v4-pro", "DeepSeek V4 Pro", "深度规划 · 复杂巡礼路线与考据", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "kimi-k3.1-pro", "Kimi K3.1 Pro", "长文游记整理 · 细节还原", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "kimi-k3", "Kimi K3", "均衡长文本对话", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "glm-5.3", "GLM 5.3", "中文理解与推理均衡", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "glm-5.3-flash", "GLM 5.3 Flash", "轻量极速回答", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "qwen4-max", "Qwen 4 Max", "地理百科与路线规划强项", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "qwen3.8-max", "Qwen 3.8 Max", "高准确中文问答", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "minimax-m3", "MiniMax M3", "自然叙事与旅行攻略感", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "gpt-6-luna", "GPT-6 Luna", "通用逻辑与结构化整理", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "claude-haiku-5-5", "Claude Haiku 5.5", "轻巧流畅对话", PROTOCOL_OPENAI_CHAT, false);
        addBuiltin(map, "gemini-4-argon", "Gemini 4 Argon", "多视角信息综合", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "grok-4.7", "Grok 4.7", "敏捷推理", PROTOCOL_OPENAI_CHAT, true);
        addBuiltin(map, "mimo-v2.6-pro", "MiMo V2.6 Pro", "轻量推理模型", PROTOCOL_OPENAI_CHAT, true);

        // Merge any freshly discovered OpenCode Go models cached from /models
        String cachedJson = prefs.getString(KEY_OPENCODE_CACHED_MODELS, "");
        if (cachedJson != null && !cachedJson.trim().isEmpty()) {
            try {
                JsonElement el = JsonParser.parseString(cachedJson);
                if (el.isJsonArray()) {
                    for (JsonElement item : el.getAsJsonArray()) {
                        if (!item.isJsonPrimitive()) continue;
                        String id = item.getAsString().trim();
                        if (id.isEmpty() || map.containsKey(id) || isEmbeddingOrNonChatModel(id)) continue;
                        map.put(id, new ModelOption(id, prettifyModelLabel(id), "渠道可用模型", PROTOCOL_OPENAI_CHAT, true));
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return new ArrayList<>(map.values());
    }

    /**
     * Returns selectable models within the same third-party channel (baseUrl).
     * Merges any live-fetched /models cache for this baseUrl with built-in recommended models when applicable.
     */
    @NonNull
    public List<ModelOption> getChannelModelOptions(@NonNull String baseUrl) {
        String normalized = trimTrailingSlash(baseUrl);
        Map<String, ModelOption> map = new LinkedHashMap<>();
        boolean matchesDefaultCatalog = !normalized.isEmpty()
                && (normalized.equalsIgnoreCase(getOpenCodeBaseUrl())
                || normalized.toLowerCase(Locale.US).contains("opencode.ai"));
        if (matchesDefaultCatalog) {
            for (ModelOption opt : getOpenCodeRecommendedModels()) {
                map.put(opt.id, opt);
            }
        }
        String cachedJson = prefs.getString(channelModelsCacheKey(normalized), "");
        if (cachedJson != null && !cachedJson.trim().isEmpty()) {
            try {
                JsonElement el = JsonParser.parseString(cachedJson);
                if (el.isJsonArray()) {
                    for (JsonElement item : el.getAsJsonArray()) {
                        if (!item.isJsonPrimitive()) continue;
                        String id = item.getAsString().trim();
                        if (id.isEmpty() || map.containsKey(id) || isEmbeddingOrNonChatModel(id)) continue;
                        map.put(id, new ModelOption(id, prettifyModelLabel(id), "渠道可用模型", PROTOCOL_OPENAI_CHAT, true));
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return new ArrayList<>(map.values());
    }

    List<ModelOption> modelsForProfile(CustomModelProfile profile) {
        List<ModelOption> options = getChannelModelOptions(profile.baseUrl);
        if (!profile.modelId.isEmpty()) {
            options.removeIf(option -> option.id.equalsIgnoreCase(profile.modelId));
            options.add(0, new ModelOption(profile.modelId,
                    profile.label.isEmpty() ? profile.modelId : profile.label,
                    "渠道默认", profile.protocol, profile.supportsReasoning));
        }
        return options;
    }

    public void saveDiscoveredChannelModels(@NonNull String baseUrl, @NonNull List<String> modelIds) {
        String normalized = trimTrailingSlash(baseUrl);
        if (normalized.isEmpty()) return;
        JsonArray arr = new JsonArray();
        for (String id : modelIds) {
            if (id != null && !id.trim().isEmpty() && !isEmbeddingOrNonChatModel(id.trim())) {
                arr.add(id.trim());
            }
        }
        String json = GSON.toJson(arr);
        SharedPreferences.Editor editor = prefs.edit().putString(channelModelsCacheKey(normalized), json);
        if (normalized.equalsIgnoreCase(getOpenCodeBaseUrl())
                || normalized.toLowerCase(Locale.US).contains("opencode.ai")) {
            editor.putString(KEY_OPENCODE_CACHED_MODELS, json);
        }
        editor.apply();
    }

    @Nullable
    public CustomModelProfile switchCustomProfileModel(
            @NonNull String profileId,
            @NonNull String newModelId,
            @Nullable String newLabel
    ) {
        String cleanModelId = newModelId.trim();
        if (cleanModelId.isEmpty()) return null;
        List<CustomModelProfile> current = new ArrayList<>(getCustomProfiles());
        for (int i = 0; i < current.size(); i++) {
            CustomModelProfile p = current.get(i);
            if (p.id.equals(profileId)) {
                String resolvedLabel = (newLabel != null && !newLabel.trim().isEmpty())
                        ? newLabel.trim()
                        : prettifyModelLabel(cleanModelId);
                CustomModelProfile updated = new CustomModelProfile(
                        p.id,
                        resolvedLabel,
                        p.baseUrl,
                        cleanModelId,
                        p.protocol,
                        p.credential,
                        p.supportsReasoning
                );
                current.set(i, updated);
                saveCustomProfiles(current);
                selectCustomProfile(updated.id);
                return updated;
            }
        }
        return null;
    }

    @NonNull
    private static String channelModelsCacheKey(@NonNull String normalizedBaseUrl) {
        return KEY_CHANNEL_CACHED_MODELS_PREFIX + Integer.toHexString(normalizedBaseUrl.toLowerCase(Locale.US).hashCode());
    }

    public void saveDiscoveredOpenCodeModels(@NonNull List<String> modelIds) {
        JsonArray arr = new JsonArray();
        for (String id : modelIds) {
            if (id != null && !id.trim().isEmpty() && !isEmbeddingOrNonChatModel(id.trim())) {
                arr.add(id.trim());
            }
        }
        prefs.edit().putString(KEY_OPENCODE_CACHED_MODELS, GSON.toJson(arr)).apply();
    }

    @NonNull
    public String getActiveProvider() {
        String p = prefs.getString(KEY_ACTIVE_PROVIDER, PROVIDER_OPENCODE_GO);
        return PROVIDER_CUSTOM.equals(p) ? PROVIDER_CUSTOM : PROVIDER_OPENCODE_GO;
    }

    @NonNull
    public String getActiveOpenCodeModelId() {
        String id = prefs.getString(KEY_ACTIVE_MODEL_ID, DEFAULT_OPENCODE_MODEL_ID);
        return (id == null || id.trim().isEmpty()) ? DEFAULT_OPENCODE_MODEL_ID : id.trim();
    }

    @NonNull
    public String getActiveCustomProfileId() {
        String id = prefs.getString(KEY_ACTIVE_CUSTOM_ID, "");
        return id == null ? "" : id.trim();
    }

    public void selectOpenCodeModel(@NonNull String modelId) {
        prefs.edit()
                .putString(KEY_ACTIVE_PROVIDER, PROVIDER_OPENCODE_GO)
                .putString(KEY_ACTIVE_MODEL_ID, modelId.trim())
                .apply();
    }

    public void selectCustomProfile(@NonNull String customProfileId) {
        prefs.edit()
                .putString(KEY_ACTIVE_PROVIDER, PROVIDER_CUSTOM)
                .putString(KEY_ACTIVE_CUSTOM_ID, customProfileId.trim())
                .apply();
    }

    @NonNull
    public String getReasoningEffort() {
        String value = prefs.getString(KEY_REASONING_EFFORT, DEFAULT_EFFORT);
        for (String allowed : EFFORT_VALUES) {
            if (allowed.equals(value)) return value;
        }
        return DEFAULT_EFFORT;
    }

    public int getReasoningEffortIndex() {
        return effortIndexForValue(getReasoningEffort());
    }

    public static int effortIndexForValue(@Nullable String effort) {
        if (effort != null) {
            for (int i = 0; i < EFFORT_VALUES.length; i++) {
                if (EFFORT_VALUES[i].equals(effort)) return i;
            }
        }
        return DEFAULT_EFFORT_INDEX; // low ("中")
    }

    public void setReasoningEffortByIndex(int index) {
        int clamped = Math.max(0, Math.min(EFFORT_VALUES.length - 1, index));
        prefs.edit().putString(KEY_REASONING_EFFORT, EFFORT_VALUES[clamped]).apply();
    }

    public void resetReasoningEffort() {
        prefs.edit()
                .putString(KEY_REASONING_EFFORT, DEFAULT_EFFORT)
                .putBoolean(KEY_ULTRA_FAST, false)
                .apply();
    }

    public boolean isUltraFastEnabled() {
        return prefs.getBoolean(KEY_ULTRA_FAST, false);
    }

    public void setUltraFastEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ULTRA_FAST, enabled).apply();
    }

    public int getContextWindowTokens() {
        int raw = prefs.getInt(KEY_CONTEXT_WINDOW_TOKENS, DEFAULT_CONTEXT_WINDOW_TOKENS);
        return Math.max(MIN_CONTEXT_WINDOW_TOKENS, Math.min(MAX_CONTEXT_WINDOW_TOKENS, raw));
    }

    public void setContextWindowTokens(int tokens) {
        int clamped = Math.max(MIN_CONTEXT_WINDOW_TOKENS, Math.min(MAX_CONTEXT_WINDOW_TOKENS, tokens));
        prefs.edit().putInt(KEY_CONTEXT_WINDOW_TOKENS, clamped).apply();
    }

    @NonNull
    public String getContextWindowDisplayLabel() {
        int tokens = getContextWindowTokens();
        if (tokens >= 1_000_000 && tokens % 1_000_000 == 0) {
            return (tokens / 1_000_000) + "M";
        }
        return (tokens / 1_000) + "K";
    }

    public boolean isShowReasoningChainEnabled() {
        return prefs.getBoolean(KEY_SHOW_REASONING_CHAIN, true);
    }

    public void setShowReasoningChainEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SHOW_REASONING_CHAIN, enabled).apply();
    }

    public boolean isAutoCompactEnabled() {
        return prefs.getBoolean(KEY_AUTO_COMPACT_ENABLED, true);
    }

    public void setAutoCompactEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_COMPACT_ENABLED, enabled).apply();
    }

    public int getAutoCompactThresholdPercent() {
        int raw = prefs.getInt(KEY_AUTO_COMPACT_THRESHOLD, 80);
        return Math.max(50, Math.min(95, raw));
    }

    public void setAutoCompactThresholdPercent(int percent) {
        int clamped = Math.max(50, Math.min(95, percent));
        prefs.edit().putInt(KEY_AUTO_COMPACT_THRESHOLD, clamped).apply();
    }

    public boolean isAppTakeoverEnabled() {
        return prefs.getBoolean(KEY_APP_TAKEOVER_ENABLED, true);
    }

    public void setAppTakeoverEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_APP_TAKEOVER_ENABLED, enabled).apply();
    }

    /**
     * Defaults to false so Pilgrimage Assistant routes through the Xunli server by default.
     * Users can explicitly enable advanced self-configured direct models in AgentSettingsActivity.
     */
    public boolean isAdvancedDirectModelEnabled() {
        return prefs.getBoolean(KEY_ADVANCED_DIRECT_ENABLED, false);
    }

    public void setAdvancedDirectModelEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_ADVANCED_DIRECT_ENABLED, enabled).apply();
    }

    @Nullable
    public ResolvedEndpoint resolveEffectiveDirectEndpoint() {
        if (!isAdvancedDirectModelEnabled()) {
            return null;
        }
        ResolvedEndpoint ep = resolveActiveEndpoint();
        return ep.isReady() ? ep : null;
    }

    /**
     * Resolves a ready configured direct endpoint (OpenCode Go or Custom) regardless of the
     * explicit direct-mode switch, used only as an automatic live-model fallback when the
     * Xunli cloud /api/app/agent/chat endpoint returns 404 (not deployed yet).
     */
    @Nullable
    public ResolvedEndpoint resolveFallbackDirectEndpoint() {
        ResolvedEndpoint ep = resolveActiveEndpoint();
        return ep.isReady() ? ep : null;
    }

    public static int effortAccentColorForIndex(int index) {
        return effortAccentColorForIndex(index, false);
    }

    public static int effortAccentColorForIndex(int index, boolean isDark) {
        int[] palette = isDark ? EFFORT_ACCENT_COLORS_DARK : EFFORT_ACCENT_COLORS;
        int clamped = Math.max(0, Math.min(palette.length - 1, index));
        return palette[clamped];
    }

    @NonNull
    public static String effortLabelForIndex(int index) {
        int clamped = Math.max(0, Math.min(EFFORT_LABELS.length - 1, index));
        return EFFORT_LABELS[clamped];
    }

    @NonNull
    public String getReasoningEffortLabel() {
        return effortLabelForIndex(getReasoningEffortIndex());
    }

    @NonNull
    public String getOpenCodeBaseUrl() {
        String override = prefs.getString(KEY_OPENCODE_BASE_OVERRIDE, "");
        if (override != null && !override.trim().isEmpty()) {
            return trimTrailingSlash(override);
        }
        String built = BuildConfig.OPENCODE_GO_BASE_URL;
        return (built == null || built.trim().isEmpty())
                ? "https://opencode.ai/zen/go/v1"
                : trimTrailingSlash(built);
    }

    @NonNull
    public String getOpenCodeCredential() {
        String override = prefs.getString(KEY_OPENCODE_CRED_OVERRIDE, "");
        if (override != null && !override.trim().isEmpty()) {
            return override.trim();
        }
        return BuildConfig.OPENCODE_GO_API_KEY == null ? "" : BuildConfig.OPENCODE_GO_API_KEY.trim();
    }

    public void saveOpenCodeOverride(@Nullable String baseUrl, @Nullable String credential) {
        SharedPreferences.Editor editor = prefs.edit();
        if (baseUrl != null) editor.putString(KEY_OPENCODE_BASE_OVERRIDE, trimTrailingSlash(baseUrl));
        if (credential != null) editor.putString(KEY_OPENCODE_CRED_OVERRIDE, credential.trim());
        editor.apply();
    }

    public void clearOpenCodeOverride() {
        prefs.edit()
                .remove(KEY_OPENCODE_BASE_OVERRIDE)
                .remove(KEY_OPENCODE_CRED_OVERRIDE)
                .apply();
    }

    @NonNull
    public String getOpenCodeKeyStatusLabel() {
        String override = prefs.getString(KEY_OPENCODE_CRED_OVERRIDE, "");
        if (override != null && !override.trim().isEmpty()) {
            return "已配置自定义覆盖密钥（" + maskCredential(override) + "）";
        }
        String built = BuildConfig.OPENCODE_GO_API_KEY == null ? "" : BuildConfig.OPENCODE_GO_API_KEY.trim();
        if (!built.isEmpty()) {
            return "已配置本机 OpenCode Go 密钥（" + maskCredential(built) + "）";
        }
        return "未配置密钥（点击设置）";
    }

    @NonNull
    public List<CustomModelProfile> getCustomProfiles() {
        String raw = prefs.getString(KEY_CUSTOM_MODELS, "");
        if (raw == null || raw.trim().isEmpty()) return Collections.emptyList();
        List<CustomModelProfile> list = new ArrayList<>();
        try {
            JsonElement el = JsonParser.parseString(raw);
            if (el.isJsonArray()) {
                for (JsonElement item : el.getAsJsonArray()) {
                    if (item.isJsonObject()) {
                        CustomModelProfile parsed = CustomModelProfile.fromJson(item.getAsJsonObject());
                        if (parsed != null) list.add(parsed);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void upsertCustomProfile(@NonNull CustomModelProfile profile) {
        List<CustomModelProfile> current = new ArrayList<>(getCustomProfiles());
        boolean replaced = false;
        for (int i = 0; i < current.size(); i++) {
            if (current.get(i).id.equals(profile.id)) {
                current.set(i, profile);
                replaced = true;
                break;
            }
        }
        if (!replaced) current.add(profile);
        saveCustomProfiles(current);
    }

    public void deleteCustomProfile(@NonNull String profileId) {
        List<CustomModelProfile> current = new ArrayList<>(getCustomProfiles());
        current.removeIf(p -> p.id.equals(profileId));
        saveCustomProfiles(current);
        if (profileId.equals(getActiveCustomProfileId())) {
            String nextId = current.isEmpty() ? "" : current.get(0).id;
            prefs.edit()
                    .putString(KEY_ACTIVE_PROVIDER, PROVIDER_CUSTOM)
                    .putString(KEY_ACTIVE_CUSTOM_ID, nextId)
                    .apply();
        }
    }

    @Nullable
    CustomModelProfile resolveCustomProfile(List<CustomModelProfile> profiles) {
        String customId = getActiveCustomProfileId();
        CustomModelProfile chosen = null;
        if (!customId.isEmpty()) {
            for (CustomModelProfile profile : profiles) {
                if (profile.id.equals(customId)) {
                    chosen = profile;
                    break;
                }
            }
        }
        if (chosen == null && !profiles.isEmpty()) {
            for (CustomModelProfile profile : profiles) {
                if (!profile.baseUrl.isEmpty() && !profile.modelId.isEmpty() && !profile.credential.isEmpty()) {
                    chosen = profile;
                    break;
                }
            }
            if (chosen == null) {
                chosen = profiles.get(0);
            }
        }
        return chosen;
    }

    @NonNull
    public ResolvedEndpoint resolveActiveEndpoint() {
        String effort = getReasoningEffort();
        boolean ultraFast = isUltraFastEnabled();
        int contextWindow = getContextWindowTokens();
        CustomModelProfile chosen = resolveCustomProfile(getCustomProfiles());
        if (chosen != null) {
            return new ResolvedEndpoint(
                    PROVIDER_CUSTOM,
                    chosen.label,
                    chosen.baseUrl,
                    chosen.modelId,
                    chosen.protocol,
                    chosen.credential,
                    effort,
                    chosen.supportsReasoning,
                    ultraFast,
                    contextWindow
            );
        }
        return new ResolvedEndpoint(
                PROVIDER_CUSTOM,
                "未配置第三方模型",
                "",
                "",
                PROTOCOL_OPENAI_CHAT,
                "",
                effort,
                true,
                ultraFast,
                contextWindow
        );
    }

    private void saveCustomProfiles(@NonNull List<CustomModelProfile> list) {
        JsonArray arr = new JsonArray();
        for (CustomModelProfile p : list) arr.add(p.toJson());
        prefs.edit().putString(KEY_CUSTOM_MODELS, GSON.toJson(arr)).apply();
    }

    private static void addBuiltin(
            @NonNull Map<String, ModelOption> map,
            @NonNull String id,
            @NonNull String label,
            @NonNull String subtitle,
            @NonNull String protocol,
            boolean supportsReasoning
    ) {
        map.put(id, new ModelOption(id, label, subtitle, protocol, supportsReasoning));
    }

    private static boolean isEmbeddingOrNonChatModel(@NonNull String id) {
        String lower = id.toLowerCase(Locale.US);
        return lower.contains("embedding")
                || lower.contains("transcribe")
                || lower.contains("image")
                || lower.contains("video")
                || lower.contains("live-")
                || lower.contains("decision");
    }

    @NonNull
    static String prettifyModelLabel(@NonNull String id) {
        String[] parts = id.split("-");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            if (part.equalsIgnoreCase("gpt") || part.equalsIgnoreCase("glm")) {
                sb.append(part.toUpperCase(Locale.US));
            } else {
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return sb.length() == 0 ? id : sb.toString();
    }

    @NonNull
    static String maskCredential(@Nullable String raw) {
        if (raw == null) return "未设置";
        String s = raw.trim();
        if (s.length() <= 8) return "••••";
        return s.substring(0, 5) + "•••" + s.substring(s.length() - 3);
    }

    @NonNull
    private static String trimTrailingSlash(@Nullable String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }
}
