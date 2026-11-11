package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;

import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Shared request identity and response-envelope handling for the Sites gateway.
 */
public final class SitesApiSupport {

    private final String baseUrl;
    private final TourAuthSession authSession;
    private final TrialAccessManager trialAccessManager;
    @Nullable private final SharedPreferences anonymousSession;

    public SitesApiSupport(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        this.baseUrl = TourManagementBackendConfig.resolveBaseUrl(appContext);
        this.authSession = new TourAuthSession(appContext);
        this.trialAccessManager = new TrialAccessManager(appContext);
        this.anonymousSession = appContext.getSharedPreferences("location_anonymous_session", Context.MODE_PRIVATE);
    }

    SitesApiSupport(
            @Nullable String baseUrl,
            @Nullable TourAuthSession authSession,
            @Nullable TrialAccessManager trialAccessManager
    ) {
        this.baseUrl = TourManagementBackendConfig.normalizeBaseUrl(baseUrl);
        this.authSession = authSession;
        this.trialAccessManager = trialAccessManager;
        this.anonymousSession = null;
    }

    @NonNull
    public HttpUrl.Builder newUrlBuilder(@NonNull String relativePath) {
        HttpUrl parsedBaseUrl = HttpUrl.parse(baseUrl);
        if (parsedBaseUrl == null) {
            throw new IllegalStateException(
                    "SITES_BASE_URL 未配置，请先为当前构建配置 Sites 服务地址"
            );
        }
        String normalizedPath = relativePath.trim();
        while (normalizedPath.startsWith("/")) {
            normalizedPath = normalizedPath.substring(1);
        }
        HttpUrl.Builder builder = parsedBaseUrl.newBuilder();
        if (!normalizedPath.isEmpty()) {
            builder.addPathSegments(normalizedPath);
        }
        return builder;
    }

    public void addAnonymousSession(@NonNull Request.Builder builder) {
        HttpUrl url = builder.build().url();
        if (anonymousSession == null || !isBackendUrl(url)
                || !origin(url).equals(anonymousSession.getString("origin", ""))) return;
        String anonymousCredential = anonymousSession.getString("token", "");
        if (!isBlank(anonymousCredential)) builder.header("X-Anonymous-Token", anonymousCredential);
    }

    @NonNull
    public HttpUrl.Builder addIdentity(@NonNull HttpUrl.Builder builder) {
        return builder
                .addQueryParameter("device_id", getDeviceId())
                .addQueryParameter("app_user_id", getAppUserId());
    }

    public void addIdentity(@NonNull JsonObject body) {
        body.addProperty("device_id", getDeviceId());
        body.addProperty("app_user_id", getAppUserId());
    }

    @NonNull
    public Request.Builder newRequestBuilder(@NonNull HttpUrl url) {
        Request.Builder builder = new Request.Builder()
                .url(url)
                .header("Accept", "application/json");
        String sessionCredential = authSession != null ? authSession.getToken() : "";
        if (!isBlank(sessionCredential) && authSession.isLoggedIn()) {
            builder.header("Authorization", "Bearer " + sessionCredential.trim());
        } else if (anonymousSession != null && isBackendUrl(url)) {
            addAnonymousSession(builder);
        }
        return builder;
    }

    public void captureAnonymousSession(@NonNull Response response) {
        if (anonymousSession == null || !response.isSuccessful() || !isBackendUrl(response.request().url())) return;
        String anonymousCredential = response.header("X-Anonymous-Token", "");
        if (!isBlank(anonymousCredential)) anonymousSession.edit().putString("token", anonymousCredential)
                .putString("origin", origin(response.request().url())).apply();
    }

    private static String origin(HttpUrl url) { return url.scheme() + "://" + url.host() + ":" + url.port(); }

    private boolean isBackendUrl(HttpUrl url) {
        HttpUrl backend = HttpUrl.parse(baseUrl);
        return backend != null && backend.scheme().equals(url.scheme())
                && backend.host().equals(url.host()) && backend.port() == url.port();
    }

    @NonNull
    public String getDeviceId() {
        return trialAccessManager != null ? trialAccessManager.getDeviceId() : "";
    }

    @NonNull
    public String getAppUserId() {
        return authSession != null
                ? authSession.getCurrentAppUserId()
                : TourAuthSession.LOCAL_APP_USER_ID;
    }

    @NonNull
    public static String unwrapData(@Nullable String responseBody) throws IOException {
        JsonElement data = unwrapDataElement(responseBody);
        if (data == null || data.isJsonNull()) {
            return "";
        }
        if (data.isJsonPrimitive() && data.getAsJsonPrimitive().isString()) {
            return data.getAsString();
        }
        return data.toString();
    }

    @NonNull
    public static JsonElement unwrapDataElement(@Nullable String responseBody) throws IOException {
        if (isBlank(responseBody)) {
            throw new IOException("Sites 接口返回为空");
        }
        try {
            JsonElement parsed = JsonParser.parseString(responseBody);
            if (!parsed.isJsonObject()) {
                return parsed;
            }
            JsonObject root = parsed.getAsJsonObject();
            if (!root.has("success")) {
                return root;
            }
            if (!getBoolean(root, "success")) {
                throw new IOException(firstNonBlank(
                        getString(root, "message"),
                        getString(root, "error"),
                        getString(root, "code"),
                        "Sites 请求失败"
                ));
            }
            return root.has("data") ? root.get("data") : root;
        } catch (IOException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IOException("Sites 响应格式错误", exception);
        }
    }

    @NonNull
    public static IOException httpError(int statusCode, @Nullable String responseBody) {
        String message = "";
        try {
            JsonElement parsed = JsonParser.parseString(responseBody == null ? "" : responseBody);
            if (parsed.isJsonObject()) {
                JsonObject root = parsed.getAsJsonObject();
                message = firstNonBlank(
                        getString(root, "message"),
                        getString(root, "error"),
                        getString(root, "code")
                );
            }
        } catch (Exception ignored) {
            // Do not include an arbitrary upstream body in the client-visible error.
        }
        if (isBlank(message)) {
            message = "Sites 请求失败（HTTP " + statusCode + "）";
        }
        return new IOException(message);
    }

    private static boolean getBoolean(@NonNull JsonObject object, @NonNull String key) {
        try {
            return object.has(key) && !object.get(key).isJsonNull() && object.get(key).getAsBoolean();
        } catch (Exception ignored) {
            return false;
        }
    }

    @NonNull
    private static String getString(@NonNull JsonObject object, @NonNull String key) {
        try {
            return object.has(key) && !object.get(key).isJsonNull()
                    ? object.get(key).getAsString().trim()
                    : "";
        } catch (Exception ignored) {
            return "";
        }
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
