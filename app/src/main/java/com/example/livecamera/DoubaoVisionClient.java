package com.example.livecamera;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class DoubaoVisionClient {

    private static final String IDENTIFY_PATH = "api/app/vision/identify";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient httpClient;
    @Nullable
    private final SitesApiSupport sitesApiSupport;
    @Nullable private final VisionSettings visionSettings;

    /**
     * Kept for local unit-test/source compatibility. Network calls require the Context constructor.
     */
    public DoubaoVisionClient() {
        this(null, newHttpClient());
    }

    public DoubaoVisionClient(@NonNull Context context) {
        this(new SitesApiSupport(context), SitesHttpClientFactory.create(context, true),
                new VisionSettings(context));
    }

    DoubaoVisionClient(
            @Nullable SitesApiSupport sitesApiSupport,
            @NonNull OkHttpClient httpClient
    ) {
        this(sitesApiSupport, httpClient, null);
    }

    private DoubaoVisionClient(@Nullable SitesApiSupport sitesApiSupport, @NonNull OkHttpClient httpClient,
            @Nullable VisionSettings visionSettings) {
        this.sitesApiSupport = sitesApiSupport;
        this.httpClient = httpClient;
        this.visionSettings = visionSettings;
    }

    private static OkHttpClient newHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(75, TimeUnit.SECONDS)
                .writeTimeout(75, TimeUnit.SECONDS)
                .build();
    }

    public interface Callback {
        void onSuccess(String responseBody);

        default void onSuccess(RecognitionResponse response) {
            onSuccess(response == null ? "" : response.businessJson);
        }

        void onFailure(Exception e);
    }

    public static final class RecognitionResponse {
        public final String businessJson;
        @Nullable
        public final UsageStats usageStats;
        @Nullable
        public final String usageEventId;
        @Nullable public final String modelName;
        @Nullable public final String imageFingerprint;
        @Nullable public final String actualModelLabel;
        public final boolean fallbackUsed;
        @Nullable public final String fallbackReason;

        RecognitionResponse(String businessJson, @Nullable UsageStats usageStats) {
            this(businessJson, usageStats, null);
        }

        RecognitionResponse(
                String businessJson,
                @Nullable UsageStats usageStats,
                @Nullable String usageEventId
        ) {
            this(businessJson, usageStats, usageEventId, null);
        }

        RecognitionResponse(String businessJson, @Nullable UsageStats usageStats,
                @Nullable String usageEventId, @Nullable String modelName) {
            this(businessJson, usageStats, usageEventId, modelName, null);
        }

        RecognitionResponse(String businessJson, @Nullable UsageStats usageStats,
                @Nullable String usageEventId, @Nullable String modelName, @Nullable String imageFingerprint) {
            this(businessJson, usageStats, usageEventId, modelName, imageFingerprint, modelName, false, null);
        }

        RecognitionResponse(
                String businessJson,
                @Nullable UsageStats usageStats,
                @Nullable String usageEventId,
                @Nullable String modelName,
                @Nullable String imageFingerprint,
                @Nullable String actualModelLabel,
                boolean fallbackUsed,
                @Nullable String fallbackReason
        ) {
            this.businessJson = businessJson;
            this.usageStats = usageStats;
            this.usageEventId = usageEventId;
            this.modelName = modelName;
            this.imageFingerprint = imageFingerprint;
            this.actualModelLabel = isBlank(actualModelLabel) ? modelName : actualModelLabel;
            this.fallbackUsed = fallbackUsed;
            this.fallbackReason = isBlank(fallbackReason) ? null : fallbackReason;
        }
    }

    public static final class UsageStats {
        public final int inputTokens;
        public final int outputTokens;
        public final int totalTokens;
        public final int cachedInputTokens;

        UsageStats(int inputTokens, int outputTokens, int totalTokens, int cachedInputTokens) {
            this.inputTokens = inputTokens;
            this.outputTokens = outputTokens;
            this.totalTokens = totalTokens;
            this.cachedInputTokens = cachedInputTokens;
        }

        public boolean hasUsage() {
            return inputTokens > 0 || outputTokens > 0 || totalTokens > 0;
        }
    }

    public static final class RecognitionResult {
        public final boolean hasDomesticDecision;
        public final boolean isDomestic;
        public final String locationName;
        public final List<String> animeNames;
        public final String description;
        public final double confidence;
        public final String reason;
        public final String rawJsonText;

        RecognitionResult(
                boolean hasDomesticDecision,
                boolean isDomestic,
                String locationName,
                List<String> animeNames,
                String description,
                double confidence,
                String reason,
                String rawJsonText
        ) {
            this.hasDomesticDecision = hasDomesticDecision;
            this.isDomestic = isDomestic;
            this.locationName = locationName;
            this.animeNames = animeNames;
            this.description = description;
            this.confidence = confidence;
            this.reason = reason;
            this.rawJsonText = rawJsonText;
        }
    }

    public void identifyLocation(
            String base64Image,
            @Nullable double[] gpsLatLng,
            Callback callback
    ) {
        identifyLocation(base64Image, gpsLatLng, "auto", callback);
    }

    public void identifyLocation(
            String base64Image,
            @Nullable double[] gpsLatLng,
            String mode,
            Callback callback
    ) {
        String normalizedMode = mode == null
                ? "auto"
                : mode.trim().toLowerCase(Locale.ROOT);
        if (!"anime".equals(normalizedMode)
                && !"domestic".equals(normalizedMode)
                && !"auto".equals(normalizedMode)) {
            normalizedMode = "auto";
        }
        sendRecognitionRequest(
                base64Image,
                gpsLatLng,
                normalizedMode,
                null,
                null,
                callback
        );
    }

    public void recognizeDomesticTravel(
            String base64Image,
            @Nullable double[] gpsLatLng,
            Callback callback
    ) {
        sendRecognitionRequest(
                base64Image,
                gpsLatLng,
                "domestic",
                null,
                null,
                callback
        );
    }

    public void recognizeAnimePilgrimage(
            String base64Image,
            @Nullable double[] gpsLatLng,
            Callback callback
    ) {
        sendRecognitionRequest(
                base64Image,
                gpsLatLng,
                "anime",
                null,
                null,
                callback
        );
    }

    public void identifyAnimeWithUserWork(
            String base64Image,
            @Nullable double[] gpsLatLng,
            String userAnimeName,
            Callback callback
    ) {
        identifyAnimeWithUserWork(base64Image, gpsLatLng, userAnimeName, null, callback);
    }

    public void identifyAnimeWithUserWork(
            String base64Image,
            @Nullable double[] gpsLatLng,
            String userAnimeName,
            @Nullable String userLocationHint,
            Callback callback
    ) {
        sendRecognitionRequest(
                base64Image,
                gpsLatLng,
                "anime_with_work",
                userAnimeName,
                userLocationHint,
                callback
        );
    }

    private void sendRecognitionRequest(
            String base64Image,
            @Nullable double[] gpsLatLng,
            @NonNull String mode,
            @Nullable String userAnimeName,
            @Nullable String userLocationHint,
            @Nullable Callback callback
    ) {
        if (callback == null) {
            return;
        }
        if (isBlank(base64Image)) {
            callback.onFailure(new IllegalArgumentException("图片内容为空，无法识别"));
            return;
        }
        if (sitesApiSupport == null) {
            callback.onFailure(new IllegalStateException(
                    "DoubaoVisionClient 需要 Context 才能访问 Sites 识别网关"
            ));
            return;
        }

        final HttpUrl url;
        try {
            url = sitesApiSupport.newUrlBuilder(IDENTIFY_PATH).build();
        } catch (Exception exception) {
            callback.onFailure(exception);
            return;
        }

        JSONObject requestJson = new JSONObject();
        try {
            requestJson.put("base64_image", base64Image.trim());
            requestJson.put("mode", mode);
            if (visionSettings != null) visionSettings.applyTo(requestJson);
            if (gpsLatLng != null
                    && gpsLatLng.length >= 2
                    && Double.isFinite(gpsLatLng[0])
                    && Double.isFinite(gpsLatLng[1])) {
                JSONArray gps = new JSONArray();
                gps.put(gpsLatLng[0]);
                gps.put(gpsLatLng[1]);
                requestJson.put("gps_lat_lng", gps);
            }
            if (!isBlank(userAnimeName)) {
                requestJson.put("user_anime_name", userAnimeName.trim());
            }
            if (!isBlank(userLocationHint)) {
                requestJson.put("user_location_hint", userLocationHint.trim());
            }
            com.google.gson.JsonObject identity = new com.google.gson.JsonObject();
            sitesApiSupport.addIdentity(identity);
            requestJson.put("device_id", identity.get("device_id").getAsString());
            requestJson.put("app_user_id", identity.get("app_user_id").getAsString());
        } catch (Exception exception) {
            callback.onFailure(new IllegalStateException("识别请求参数构造失败", exception));
            return;
        }

        Request request = sitesApiSupport.newRequestBuilder(url)
                .header("Content-Type", "application/json")
                .post(RequestBody.create(requestJson.toString(), JSON))
                .build();
        httpClient.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException exception) {
                callback.onFailure(new IOException(SitesNetworkFailure.isProxyConnectionFailure(exception)
                        ? "代理连接失败，请检查手机的 VPN 或代理连接后重试"
                        : exception instanceof java.io.InterruptedIOException
                        ? "识别连接超时，请稍后重试；重复提交前请确认上一请求状态"
                        : exception instanceof java.net.UnknownHostException
                        ? "无法解析识别服务地址，请检查当前网络或 VPN 的 DNS 设置"
                        : "无法连接识别服务，请检查当前网络或 VPN 连接", exception));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response closeableResponse = response) {
                    String responseBody = closeableResponse.body() != null
                            ? closeableResponse.body().string()
                            : "";
                    if (!closeableResponse.isSuccessful()) {
                        if (closeableResponse.code() == 403
                                && closeableResponse.header("Content-Type", "").contains("text/html")) {
                            callback.onFailure(new IOException("识别服务被安全网关拒绝（HTTP 403）；已开启 VPN 仍失败时需检查服务入口"));
                        } else {
                            callback.onFailure(SitesApiSupport.httpError(closeableResponse.code(), responseBody));
                        }
                        return;
                    }
                    sitesApiSupport.captureAnonymousSession(closeableResponse);
                    callback.onSuccess(parseGatewayResponse(responseBody));
                } catch (Exception exception) {
                    callback.onFailure(exception);
                }
            }
        });
    }

    static RecognitionResponse parseGatewayResponse(@Nullable String responseBody) throws Exception {
        String dataText = SitesApiSupport.unwrapData(responseBody);
        if (isBlank(dataText)) {
            throw new IOException("Sites 识别网关未返回结果");
        }
        JSONObject data = new JSONObject(dataText);
        String businessJson = cleanJsonText(firstNonBlank(
                jsonValueAsText(data.opt("cleaned_json")),
                jsonValueAsText(data.opt("result")),
                looksLikeBusinessJson(data) ? data.toString() : ""
        ));
        if (isBlank(businessJson)) {
            throw new IOException("Sites 识别网关未返回可解析的业务 JSON");
        }
        String usageEventId = firstNonBlank(
                data.optString("usage_event_id", ""),
                data.optJSONObject("usage") != null
                        ? data.optJSONObject("usage").optString("usage_event_id", "")
                        : ""
        );
        String rawModel = data.optString("model", null);
        String actualLabel = firstNonBlank(
                data.optString("actual_model_label", ""),
                data.optString("model_label", ""),
                data.optString("actual_model", ""),
                rawModel == null ? "" : rawModel
        );
        boolean fallbackUsed = data.optBoolean("fallback_used", false)
                || data.optBoolean("used_fallback", false)
                || data.optBoolean("degraded", false)
                || "fallback".equalsIgnoreCase(data.optString("model_tier", ""));
        String fallbackReason = firstNonBlank(
                data.optString("fallback_reason", ""),
                data.optString("degrade_reason", ""),
                fallbackUsed ? "主识图模型限流（429），已自动切换备用模型完成识别" : ""
        );
        return new RecognitionResponse(
                businessJson,
                extractUsageStats(data),
                isBlank(usageEventId) ? null : usageEventId,
                rawModel,
                data.optString("image_fingerprint", null),
                isBlank(actualLabel) ? null : actualLabel,
                fallbackUsed,
                isBlank(fallbackReason) ? null : fallbackReason
        );
    }

    @Nullable
    static UsageStats extractUsageStats(JSONObject root) {
        if (root == null) {
            return null;
        }
        JSONObject usage = root.optJSONObject("usage");
        if (usage == null) {
            JSONObject data = root.optJSONObject("data");
            usage = data != null ? data.optJSONObject("usage") : null;
        }
        if (usage == null) {
            return null;
        }
        int inputTokens = firstPositiveInt(
                usage.optInt("input_tokens", 0),
                usage.optInt("prompt_tokens", 0)
        );
        int outputTokens = firstPositiveInt(
                usage.optInt("output_tokens", 0),
                usage.optInt("completion_tokens", 0)
        );
        int totalTokens = firstPositiveInt(
                usage.optInt("total_tokens", 0),
                inputTokens + outputTokens
        );
        int cachedInputTokens = firstPositiveInt(
                usage.optInt("cached_input_tokens", 0),
                usage.optInt("cached_tokens", 0)
        );
        JSONObject inputDetails = usage.optJSONObject("input_tokens_details");
        if (inputDetails == null) {
            inputDetails = usage.optJSONObject("prompt_tokens_details");
        }
        if (inputDetails != null) {
            cachedInputTokens = firstPositiveInt(
                    inputDetails.optInt("cached_tokens", 0),
                    cachedInputTokens
            );
        }
        UsageStats result = new UsageStats(
                inputTokens,
                outputTokens,
                totalTokens,
                cachedInputTokens
        );
        return result.hasUsage() ? result : null;
    }

    public void cancelAll() {
        httpClient.dispatcher().cancelAll();
    }

    private static int firstPositiveInt(int... values) {
        if (values != null) {
            for (int value : values) {
                if (value > 0) {
                    return value;
                }
            }
        }
        return 0;
    }

    @NonNull
    private static String jsonValueAsText(@Nullable Object value) {
        if (value == null || value == JSONObject.NULL) {
            return "";
        }
        if (value instanceof JSONObject || value instanceof JSONArray) {
            return value.toString();
        }
        return String.valueOf(value);
    }

    @NonNull
    private static String cleanJsonText(@Nullable String raw) {
        if (raw == null) {
            return "";
        }
        String text = raw.trim()
                .replaceFirst("^```json\\s*", "")
                .replaceFirst("^```\\s*", "")
                .replaceFirst("\\s*```$", "")
                .trim();
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            text = text.substring(start, end + 1);
        }
        try {
            return new JSONObject(text).toString();
        } catch (Exception ignored) {
            return text;
        }
    }

    private static boolean looksLikeBusinessJson(@Nullable JSONObject object) {
        return object != null
                && (object.has("is_domestic")
                || object.has("anime_names")
                || object.has("location_name")
                || object.has("description"));
    }

    @NonNull
    private static String firstNonBlank(String... values) {
        if (values != null) {
            for (String value : values) {
                if (!isBlank(value)) {
                    return value.trim();
                }
            }
        }
        return "";
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }
}
