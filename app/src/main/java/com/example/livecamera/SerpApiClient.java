package com.example.livecamera;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class SerpApiClient {

    private static final String IMAGE_SEARCH_PATH = "api/app/metadata/serpapi/image";

    private final OkHttpClient okHttpClient;
    @Nullable
    private final SitesApiSupport sitesApiSupport;
    @Nullable
    private volatile String lastUsageEventId;

    /**
     * Kept for unit-test/source compatibility. Network calls require the Context constructor.
     */
    public SerpApiClient() {
        this((SitesApiSupport) null);
    }

    public SerpApiClient(@NonNull Context context) {
        this(new SitesApiSupport(context));
    }

    SerpApiClient(@Nullable SitesApiSupport sitesApiSupport) {
        this.sitesApiSupport = sitesApiSupport;
        this.okHttpClient = new OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    public interface Callback {
        void onSuccess(String imageUrl);

        void onFailure(Exception e);
    }

    @Nullable
    public String getLastUsageEventId() {
        return lastUsageEventId;
    }

    public void fetchFallbackImage(String animeName, String locationName, Callback callback) {
        fetchImageByQuery(buildQuery(animeName, locationName), callback);
    }

    public void fetchImageByQuery(String query, Callback callback) {
        lastUsageEventId = null;
        if (callback == null) {
            return;
        }
        String safeQuery = query == null ? "" : query.trim();
        if (isBlank(safeQuery)) {
            callback.onFailure(new IllegalArgumentException("SerpApi 搜图关键词为空"));
            return;
        }
        if (sitesApiSupport == null) {
            callback.onFailure(new IllegalStateException(
                    "SerpApiClient 需要 Context 才能访问 Sites 图片搜索网关"
            ));
            return;
        }

        final HttpUrl requestUrl;
        try {
            requestUrl = sitesApiSupport.addIdentity(
                            sitesApiSupport.newUrlBuilder(IMAGE_SEARCH_PATH)
                    )
                    .addQueryParameter("query", safeQuery)
                    .build();
        } catch (Exception exception) {
            callback.onFailure(exception);
            return;
        }

        Request request = sitesApiSupport.newRequestBuilder(requestUrl)
                .get()
                .build();
        okHttpClient.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException exception) {
                callback.onFailure(new IOException("全网搜图失败，请检查网络后重试", exception));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (ResponseBody responseBody = response.body()) {
                    String body = responseBody != null ? responseBody.string() : "";
                    if (!response.isSuccessful()) {
                        callback.onFailure(SitesApiSupport.httpError(response.code(), body));
                        return;
                    }
                    try {
                        ImageSearchResult result = parseGatewayResult(body);
                        if (isBlank(result.imageUrl)) {
                            callback.onFailure(new IOException("全网未搜到可用参考图"));
                            return;
                        }
                        lastUsageEventId = result.usageEventId;
                        callback.onSuccess(result.imageUrl);
                    } catch (Exception exception) {
                        callback.onFailure(exception);
                    }
                }
            }
        });
    }

    @NonNull
    static ImageSearchResult parseGatewayResult(@Nullable String body) throws IOException {
        JsonElement data = SitesApiSupport.unwrapDataElement(body);
        if (data == null || !data.isJsonObject()) {
            throw new IOException("Sites 图片搜索响应格式错误");
        }
        JsonObject object = data.getAsJsonObject();
        String imageUrl = getString(object, "image_url");
        if (isBlank(imageUrl)) {
            imageUrl = parseLegacyImageUrl(object);
        }
        return new ImageSearchResult(imageUrl, extractUsageEventId(object));
    }

    @NonNull
    private static String parseLegacyImageUrl(@NonNull JsonObject rootObject) {
        if (!rootObject.has("images_results")
                || !rootObject.get("images_results").isJsonArray()) {
            return "";
        }
        JsonArray imagesResults = rootObject.getAsJsonArray("images_results");
        if (imagesResults.isEmpty()) {
            return "";
        }
        JsonElement firstItem = imagesResults.get(0);
        if (firstItem == null || !firstItem.isJsonObject()) {
            return "";
        }
        JsonObject imageObject = firstItem.getAsJsonObject();
        String original = getString(imageObject, "original");
        return !isBlank(original) ? original : getString(imageObject, "thumbnail");
    }

    @Nullable
    private static String extractUsageEventId(@NonNull JsonObject object) {
        String direct = getString(object, "usage_event_id");
        if (!isBlank(direct)) {
            return direct;
        }
        if (!object.has("usage") || !object.get("usage").isJsonObject()) {
            return null;
        }
        String nested = getString(object.getAsJsonObject("usage"), "usage_event_id");
        return isBlank(nested) ? null : nested;
    }

    @NonNull
    private String buildQuery(String animeName, String locationName) {
        String safeAnimeName = animeName == null ? "" : animeName.trim();
        String safeLocationName = locationName == null ? "" : locationName.trim();
        return (safeAnimeName + " " + safeLocationName + " 聖地巡礼").trim();
    }

    @NonNull
    private static String getString(@Nullable JsonObject jsonObject, @Nullable String key) {
        if (jsonObject == null
                || key == null
                || !jsonObject.has(key)
                || jsonObject.get(key).isJsonNull()) {
            return "";
        }
        try {
            return jsonObject.get(key).getAsString().trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    static final class ImageSearchResult {
        final String imageUrl;
        @Nullable
        final String usageEventId;

        ImageSearchResult(@Nullable String imageUrl, @Nullable String usageEventId) {
            this.imageUrl = imageUrl == null ? "" : imageUrl;
            this.usageEventId = usageEventId;
        }
    }
}
