package com.example.livecamera;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;


import java.io.IOException;
import java.lang.reflect.Type;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

public class TourInfoApiClient {

    private static final String TAG = "TourInfoApiClient";
    private static final String DEFAULT_BASE_URL = BuildConfig.MANAGEMENT_BASE_URL;
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final String APP_USER_AGENT = "LiveCamera-LBS-Android/" + BuildConfig.VERSION_NAME;

    private final OkHttpClient httpClient;
    private final Gson gson;
    private final String baseUrl;
    @Nullable private final SitesApiSupport anonymousSupport;

    public TourInfoApiClient() {
        this(DEFAULT_BASE_URL);
    }

    public TourInfoApiClient(@Nullable String baseUrl) {
        this(null, baseUrl);
    }

    public TourInfoApiClient(@Nullable Context context, @Nullable String baseUrl) {
        this.baseUrl = normalizeBaseUrl(baseUrl);
        this.gson = new Gson();
        this.httpClient = newHttpClient(context);
        this.anonymousSupport = context == null ? null : new SitesApiSupport(context);
    }

    @NonNull
    private static OkHttpClient newHttpClient(@Nullable Context context) {
        return SitesHttpClientFactory.create(context, false);
    }

    public interface ApiCallback<T> {
        void onSuccess(T data);

        void onFailure(@NonNull Exception exception);
    }

    public static final class RecognitionRecordPayload {
        private final Map<String, Object> values = new LinkedHashMap<>();

        public RecognitionRecordPayload put(String key, @Nullable Object value) {
            values.put(key, value);
            return this;
        }
    }

    public static final class CorrectionPayload {
        private final Map<String, Object> values = new LinkedHashMap<>();

        public CorrectionPayload put(String key, @Nullable Object value) {
            values.put(key, value);
            return this;
        }
    }

    public static final class RouteFavoritePayload {
        private final Map<String, Object> values = new LinkedHashMap<>();

        public RouteFavoritePayload put(String key, @Nullable Object value) {
            values.put(key, value);
            return this;
        }
    }

    public static final class TravelPlacePayload {
        private final Map<String, Object> values = new LinkedHashMap<>();

        public TravelPlacePayload put(String key, @Nullable Object value) {
            values.put(key, value);
            return this;
        }
    }

    public static final class TravelPlanCreatePayload {
        private final Map<String, Object> values = new LinkedHashMap<>();

        @NonNull
        public TravelPlanCreatePayload put(String key, @Nullable Object value) {
            if (!isBlank(key) && value != null) {
                values.put(key, value);
            }
            return this;
        }

        @NonNull
        public TravelPlanCreatePayload planName(@Nullable String planName) {
            if (!isBlank(planName)) {
                values.put("plan_name", planName.trim());
            }
            return this;
        }

        @NonNull
        public TravelPlanCreatePayload destinationName(@Nullable String destinationName) {
            if (!isBlank(destinationName)) {
                values.put("destination_name", destinationName.trim());
            }
            return this;
        }

        @NonNull
        public TravelPlanCreatePayload travelStatus(@Nullable String travelStatus) {
            if (!isBlank(travelStatus)) {
                values.put("travel_status", travelStatus.trim());
            }
            return this;
        }

        @NonNull
        public TravelPlanCreatePayload startDate(@Nullable String startDate) {
            if (!isBlank(startDate)) {
                values.put("start_date", startDate.trim());
            }
            return this;
        }

        @NonNull
        public TravelPlanCreatePayload travelDays(int travelDays) {
            if (travelDays > 0) {
                values.put("travel_days", travelDays);
            }
            return this;
        }

        @NonNull
        public TravelPlanCreatePayload destinationSummary(@Nullable String destinationSummary) {
            if (!isBlank(destinationSummary)) {
                values.put("destination_summary", destinationSummary.trim());
            }
            return this;
        }

        @NonNull
        public TravelPlanCreatePayload description(@Nullable String description) {
            if (!isBlank(description)) {
                values.put("description", description.trim());
            }
            return this;
        }
    }

    public static final class ProfilePayload {
        private final Map<String, Object> values = new LinkedHashMap<>();

        public ProfilePayload put(String key, @Nullable Object value) {
            values.put(key, value);
            return this;
        }
    }

    public static final class CredentialChangePayload {
        private final Map<String, Object> values = new LinkedHashMap<>();

        public CredentialChangePayload put(String key, @Nullable Object value) {
            values.put(key, value);
            return this;
        }
    }

    void revokeSession(@NonNull String token, @NonNull Runnable failed) {
        HttpUrl url = requireBaseUrl().addPathSegments("api/auth/logout").build();
        executePost(url, new LinkedHashMap<>(), Object.class, token, new ApiCallback<Object>() {
            public void onSuccess(Object ignored) {}
            public void onFailure(Exception error) {
                if (!(error instanceof Unauthenticated)) failed.run();
            }
        });
    }

    static final class Unauthenticated extends IOException {
        Unauthenticated(String message) { super(message); }
    }

    public void login(
            @Nullable String username,
            @Nullable String password,
            @Nullable ApiCallback<TourAuthResult> callback
    ) {
        if (isBlank(username) || isBlank(password)) {
            notifyFailure(callback, new IllegalArgumentException("username or password is empty"));
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("username", username.trim());
        payload.put("password", password);
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/auth/login")
                .build();
        executePost(url, payload, TourAuthResult.class, callback);
    }

    public void register(
            @Nullable String username,
            @Nullable String password,
            @Nullable String confirmPassword,
            @Nullable ApiCallback<TourAuthResult> callback
    ) {
        if (isBlank(username) || isBlank(password)) {
            notifyFailure(callback, new IllegalArgumentException("username or password is empty"));
            return;
        }
        if (!isBlank(confirmPassword) && !password.equals(confirmPassword)) {
            notifyFailure(callback, new IllegalArgumentException("password confirmation does not match"));
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("username", username.trim());
        payload.put("password", password);
        payload.put("nickname", username.trim());
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/auth/register")
                .build();
        executePost(url, payload, TourAuthResult.class, callback);
    }

    public void me(@Nullable String token, @Nullable ApiCallback<TourAuthResult> callback) {
        if (isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("token is empty"));
            return;
        }
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/auth/me")
                .build();
        executeGet(url, TourAuthResult.class, token, callback);
    }

    public void getProfile(@Nullable String token, @Nullable ApiCallback<TourAuthResult> callback) {
        if (isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("token is empty"));
            return;
        }
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/auth/profile")
                .build();
        executeGet(url, TourAuthResult.class, token, callback);
    }

    public void updateProfile(
            @NonNull ProfilePayload payload,
            @Nullable String token,
            @Nullable ApiCallback<TourAuthResult> callback
    ) {
        if (isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("token is empty"));
            return;
        }
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/auth/profile")
                .build();
        executePut(url, payload.values, TourAuthResult.class, token, callback);
    }

    public void changePassword(
            @Nullable String oldCredential,
            @Nullable String newCredential,
            @Nullable String confirmCredential,
            @Nullable String token,
            @Nullable ApiCallback<Void> callback
    ) {
        if (isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("token is empty"));
            return;
        }
        if (isBlank(oldCredential) || isBlank(newCredential)) {
            notifyFailure(callback, new IllegalArgumentException("credential is empty"));
            return;
        }
        CredentialChangePayload payload = new CredentialChangePayload()
                .put("old_" + "password", oldCredential)
                .put("new_" + "password", newCredential)
                .put("confirm_" + "password", isBlank(confirmCredential) ? newCredential : confirmCredential);
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/auth/change-password")
                .build();
        executePost(url, payload.values, Void.class, token, callback);
    }

    public void matchTheme(@Nullable String keyword, @Nullable ApiCallback<List<TourThemeMatchResult>> callback) {
        matchTheme(keyword, null, callback);
    }

    public void matchTheme(
            @Nullable String keyword,
            @Nullable String token,
            @Nullable ApiCallback<List<TourThemeMatchResult>> callback
    ) {
        if (isBlank(keyword)) {
            notifyFailure(callback, new IllegalArgumentException("keyword is empty"));
            return;
        }
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/app/theme/match")
                .addQueryParameter("keyword", keyword.trim())
                .build();
        Type type = new TypeToken<List<TourThemeMatchResult>>() { }.getType();
        executeGet(url, type, token, callback);
    }

    public void getRecognitionAssist(
            @Nullable String keyword,
            @Nullable String appUserId,
            @Nullable ApiCallback<TourRecognitionAssistResponse> callback
    ) {
        getRecognitionAssist(keyword, appUserId, null, callback);
    }

    void getVisionOptions(ApiCallback<VisionSettings.Catalog> callback) {
        HttpUrl url = requireBaseUrl().addPathSegments("api/app/vision/options").build();
        executeGet(url, VisionSettings.Catalog.class, null, callback);
    }

    public void getRecognitionAssist(
            @Nullable String keyword,
            @Nullable String appUserId,
            @Nullable String token,
            @Nullable ApiCallback<TourRecognitionAssistResponse> callback
    ) {
        if (isBlank(keyword)) {
            notifyFailure(callback, new IllegalArgumentException("keyword is empty"));
            return;
        }
        HttpUrl.Builder builder = requireBaseUrl()
                .addPathSegments("api/app/recognition/assist")
                .addQueryParameter("keyword", keyword.trim());
        if (!isBlank(appUserId)) {
            builder.addQueryParameter("app_user_id", appUserId.trim());
        }
        executeGet(builder.build(), TourRecognitionAssistResponse.class, token, callback);
    }

    public void getTrialStatus(
            @Nullable String deviceId,
            @Nullable String feature,
            @Nullable String token,
            @Nullable ApiCallback<TourTrialAccessResult> callback
    ) {
        if (isBlank(deviceId) && isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("deviceId is empty"));
            return;
        }
        HttpUrl.Builder builder = requireBaseUrl()
                .addPathSegments("api/app/trial/status")
                .addQueryParameter("feature", isBlank(feature) ? TrialAccessManager.FEATURE_RECOGNITION : feature.trim());
        if (!isBlank(deviceId)) {
            builder.addQueryParameter("device_id", deviceId.trim());
        }
        executeGet(builder.build(), TourTrialAccessResult.class, token, callback);
    }

    public void consumeTrial(
            @Nullable String deviceId,
            @Nullable String feature,
            @Nullable String token,
            @Nullable ApiCallback<TourTrialAccessResult> callback
    ) {
        if (isBlank(deviceId) && isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("deviceId is empty"));
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("device_id", isBlank(deviceId) ? "" : deviceId.trim());
        payload.put("feature", isBlank(feature) ? TrialAccessManager.FEATURE_RECOGNITION : feature.trim());
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/app/trial/consume")
                .build();
        executePost(url, payload, TourTrialAccessResult.class, token, callback);
    }

    public void createRecognitionRecord(
            @NonNull RecognitionRecordPayload payload,
            @Nullable ApiCallback<TourRecognitionRecordResult> callback
    ) {
        createRecognitionRecord(payload, null, callback);
    }

    public void createRecognitionRecord(
            @NonNull RecognitionRecordPayload payload,
            @Nullable String token,
            @Nullable ApiCallback<TourRecognitionRecordResult> callback
    ) {
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/app/recognition/record")
                .build();
        Type type = TourRecognitionRecordResult.class;
        executePost(url, payload.values, type, token, callback);
    }

    public void submitCorrection(@NonNull CorrectionPayload payload, @Nullable ApiCallback<Void> callback) {
        submitCorrection(payload, null, callback);
    }

    public void submitCorrection(
            @NonNull CorrectionPayload payload,
            @Nullable String token,
            @Nullable ApiCallback<Void> callback
    ) {
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/app/correction/submit")
                .build();
        executePost(url, payload.values, Void.class, token, callback);
    }

    public void getRecognitionCost(int recognitionId, @Nullable ApiCallback<TourRecognitionCostResult> callback) {
        getRecognitionCost(recognitionId, null, callback);
    }

    public void getRecognitionCost(
            int recognitionId,
            @Nullable String token,
            @Nullable ApiCallback<TourRecognitionCostResult> callback
    ) {
        if (recognitionId <= 0) {
            notifyFailure(callback, new IllegalArgumentException("recognitionId is invalid"));
            return;
        }
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/app/recognition/cost/" + recognitionId)
                .build();
        executeGet(url, TourRecognitionCostResult.class, token, callback);
    }

    public void getLocationDetail(
            int locationId,
            @Nullable ApiCallback<TourLocationDetailResult> callback
    ) {
        getLocationDetail(locationId, null, callback);
    }

    public void getLocationDetail(
            int locationId,
            @Nullable String token,
            @Nullable ApiCallback<TourLocationDetailResult> callback
    ) {
        if (locationId <= 0) {
            notifyFailure(callback, new IllegalArgumentException("locationId is invalid"));
            return;
        }
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/app/location/detail/" + locationId)
                .build();
        executeGet(url, TourLocationDetailResult.class, token, callback);
    }

    public void favoriteRoute(
            @NonNull RouteFavoritePayload payload,
            @Nullable ApiCallback<TourFavoriteRouteResult> callback
    ) {
        favoriteRoute(payload, null, callback);
    }

    public void favoriteRoute(
            @NonNull RouteFavoritePayload payload,
            @Nullable String token,
            @Nullable ApiCallback<TourFavoriteRouteResult> callback
    ) {
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/app/route/favorite")
                .build();
        executePost(url, payload.values, TourFavoriteRouteResult.class, token, callback);
    }

    void listFavoriteRoutes(String token, ApiCallback<JsonObject> callback) {
        if (isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("login required"));
            return;
        }
        HttpUrl url = requireBaseUrl().addPathSegments("api/admin/favorite-routes")
                .addQueryParameter("page", "1").addQueryParameter("page_size", "30").build();
        executeGet(url, JsonObject.class, token, callback);
    }

    public void listTravelPlans(
            int page,
            int pageSize,
            @Nullable String token,
            @Nullable ApiCallback<TourTravelPlanPageResult> callback
    ) {
        if (isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("token is empty"));
            return;
        }
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/admin/travel-plans")
                .addQueryParameter("page", String.valueOf(Math.max(page, 1)))
                .addQueryParameter("page_size", String.valueOf(Math.max(pageSize, 1)))
                .build();
        executeGet(url, TourTravelPlanPageResult.class, token, callback);
    }

    void listPendingPlans(TourAuthSession auth, ApiCallback<List<TourTravelPlanResult>> callback) {
        fetchPlanPage(auth, auth.getToken(), 1, new LinkedHashMap<>(), callback);
    }

    private void fetchPlanPage(TourAuthSession auth, String token, int page,
                               Map<Integer, TourTravelPlanResult> plans,
                               ApiCallback<List<TourTravelPlanResult>> callback) {
        listTravelPlans(page, 100, token, new ApiCallback<TourTravelPlanPageResult>() {
            @Override public void onSuccess(TourTravelPlanPageResult result) {
                if (result == null || result.getItems() == null || !token.equals(auth.getToken())) {
                    callback.onFailure(new IOException("行程列表不可用或账号已切换"));
                    return;
                }
                for (TourTravelPlanResult plan : result.getItems()) {
                    if (auth.ownsTravelPlan(plan) && TourAgentApiClient.isTravelPlanWritableStatus(plan.getTravelStatus())) {
                        plans.put(plan.getId(), plan);
                    }
                }
                if (!result.getItems().isEmpty() && page * 100 < result.getTotal()) {
                    fetchPlanPage(auth, token, page + 1, plans, callback);
                } else {
                    callback.onSuccess(new java.util.ArrayList<>(plans.values()));
                }
            }

            @Override public void onFailure(@NonNull Exception error) {
                callback.onFailure(error);
            }
        });
    }

    public void getTravelPlanOverview(
            int planId,
            @Nullable String token,
            @Nullable ApiCallback<TourTravelPlanOverviewResult> callback
    ) {
        getTravelPlanOverview(planId, token, false, callback);
    }

    void getTravelPlanOverview(int planId, String token, boolean forChange,
                               ApiCallback<TourTravelPlanOverviewResult> callback) {
        if (planId <= 0) {
            notifyFailure(callback, new IllegalArgumentException("planId is invalid"));
            return;
        }
        if (isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("token is empty"));
            return;
        }
        HttpUrl.Builder url = requireBaseUrl().addPathSegments("api/admin/travel-plans/" + planId + "/overview");
        if (forChange) url.addQueryParameter("for_change", "1");
        executeGet(url.build(), TourTravelPlanOverviewResult.class, token, callback);
    }

    public void addPlaceToTravelPlan(
            int planId,
            @NonNull TravelPlacePayload payload,
            @Nullable String token,
            @Nullable ApiCallback<TourTravelAttractionResult> callback
    ) {
        if (planId <= 0) {
            notifyFailure(callback, new IllegalArgumentException("planId is invalid"));
            return;
        }
        if (isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("token is empty"));
            return;
        }
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/admin/travel-plans/" + planId + "/attractions/from-place")
                .build();
        executePost(url, payload.values, TourTravelAttractionResult.class, token, callback);
    }

    static final class PlanConflict extends IOException { }

    static final class FieldRateLimit extends IOException { }

    void queryTripField(JsonObject payload, String token, ApiCallback<JsonObject> callback) {
        String operation = payload.has("tool") ? "field" : "preview";
        HttpUrl url = requireBaseUrl().addPathSegments("api/app/agent/routes/" + operation).build();
        Request request = addCommonHeaders(new Request.Builder().url(url)
                .post(RequestBody.create(payload.toString(), JSON)));
        // Transit leg N+1 depends on N's arrival, so four provider timeouts
        // can exceed the normal 15 second read timeout. Keep all other calls unchanged.
        OkHttpClient transport = "transport".equals(TravelFieldQuery.str(payload,"tool"))
                ? httpClient.newBuilder().readTimeout(32, java.util.concurrent.TimeUnit.SECONDS)
                        .callTimeout(35, java.util.concurrent.TimeUnit.SECONDS).build() : httpClient;
        enqueue(transport, addAuthHeader(request.newBuilder(), token).build(), JsonObject.class, callback);
    }

    void routeCopyAction(String proposalId, JsonObject body, String token, ApiCallback<JsonObject> callback) {
        HttpUrl.Builder url = requireBaseUrl().addPathSegments("api/app/agent/actions");
        if (proposalId == null) url.addPathSegment("prepare");
        else url.addPathSegment(proposalId).addPathSegment("confirm");
        Request request = addCommonHeaders(new Request.Builder().url(url.build())
                .post(RequestBody.create(body.toString(), JSON)));
        enqueue(addAuthHeader(request.newBuilder(), token).build(), JsonObject.class, callback);
    }

    void applyPlanChange(TourTravelPlanOverviewResult data, String action, Map<String, Object> fields,
                         String token, ApiCallback<Void> callback) {
        Map<String, Object> body = new LinkedHashMap<>(fields);
        body.put("plan_id", data.getPlan().getId());
        body.put("version", data.getChangeVersion());
        body.put("action", action);
        HttpUrl url = requireBaseUrl().addPathSegments("api/app/agent/plan-changes").build();
        executePost(url, body, Void.class, token, callback);
    }

    void editTravelPlan(int id, TravelPlanEdit edit, String token, ApiCallback<TourTravelPlanResult> callback) {
        HttpUrl url = requireBaseUrl().addPathSegments("api/admin/travel-plans/" + id).build();
        executePut(url, edit.changes, TourTravelPlanResult.class, token, callback);
    }

    public void deleteTravelPlan(int planId, String token, ApiCallback<Void> callback) {
        deleteTravelRecord("travel-plans", planId, token, callback);
    }

    public void deleteTravelStop(int stopId, String token, ApiCallback<Void> callback) {
        deleteTravelRecord("travel-attractions", stopId, token, callback);
    }

    private void deleteTravelRecord(String resource, int id, String token, ApiCallback<Void> callback) {
        if (id <= 0 || isBlank(token)) {
            notifyFailure(callback, new IllegalArgumentException("请登录后选择有效的行程记录"));
            return;
        }
        HttpUrl url = requireBaseUrl().addPathSegments("api/admin/" + resource + "/" + id).build();
        Request request = addCommonHeaders(new Request.Builder().url(url).delete());
        enqueue(addAuthHeader(request.newBuilder(), token).build(), Void.class, callback);
    }

    public void createTravelPlan(
            @NonNull TravelPlanCreatePayload payload,
            @NonNull String authToken,
            @NonNull ApiCallback<TourTravelPlanResult> callback
    ) {
        if (isBlank(authToken)) {
            notifyFailure(callback, new IllegalArgumentException("token is empty"));
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : payload.values.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            Object value = entry.getValue();
            if (value instanceof String) {
                String trimmed = ((String) value).trim();
                if (!trimmed.isEmpty()) {
                    body.put(entry.getKey(), trimmed);
                }
            } else {
                body.put(entry.getKey(), value);
            }
        }
        String planName = body.get("plan_name") instanceof String ? (String) body.get("plan_name") : null;
        String destinationName = body.get("destination_name") instanceof String
                ? (String) body.get("destination_name")
                : null;
        if (isBlank(planName)) {
            notifyFailure(callback, new IllegalArgumentException("plan_name is empty"));
            return;
        }
        if (isBlank(destinationName)) {
            notifyFailure(callback, new IllegalArgumentException("destination_name is empty"));
            return;
        }
        Object rawStatus = body.get("travel_status");
        if (!(rawStatus instanceof String) || isBlank((String) rawStatus)) {
            body.put("travel_status", "pending");
        }
        Object rawDays = body.get("travel_days");
        if (rawDays instanceof Number && ((Number) rawDays).intValue() <= 0) {
            body.remove("travel_days");
        }
        HttpUrl url = requireBaseUrl()
                .addPathSegments("api/admin/travel-plans")
                .build();
        executePost(url, body, TourTravelPlanResult.class, authToken, callback);
    }

    public void cancelAll() {
        httpClient.dispatcher().cancelAll();
    }

    private <T> void executeGet(
            @NonNull HttpUrl url,
            @NonNull Type dataType,
            @Nullable ApiCallback<T> callback
    ) {
        executeGet(url, dataType, null, callback);
    }

    private <T> void executeGet(
            @NonNull HttpUrl url,
            @NonNull Type dataType,
            @Nullable String token,
            @Nullable ApiCallback<T> callback
    ) {
        Request request = addCommonHeaders(new Request.Builder().url(url).get());
        request = addAuthHeader(request.newBuilder(), token).build();
        enqueue(request, dataType, callback);
    }

    private <T> void executePost(
            @NonNull HttpUrl url,
            @NonNull Map<String, Object> payload,
            @NonNull Type dataType,
            @Nullable ApiCallback<T> callback
    ) {
        executePost(url, payload, dataType, null, callback);
    }

    private <T> void executePost(
            @NonNull HttpUrl url,
            @NonNull Map<String, Object> payload,
            @NonNull Type dataType,
            @Nullable String token,
            @Nullable ApiCallback<T> callback
    ) {
        RequestBody requestBody = RequestBody.create(gson.toJson(payload), JSON);
        Request request = addCommonHeaders(new Request.Builder().url(url).post(requestBody));
        request = addAuthHeader(request.newBuilder(), token).build();
        enqueue(request, dataType, callback);
    }

    private <T> void executePut(
            @NonNull HttpUrl url,
            @NonNull Map<String, Object> payload,
            @NonNull Type dataType,
            @Nullable String token,
            @Nullable ApiCallback<T> callback
    ) {
        RequestBody requestBody = RequestBody.create(gson.toJson(payload), JSON);
        Request request = addCommonHeaders(new Request.Builder().url(url).put(requestBody));
        request = addAuthHeader(request.newBuilder(), token).build();
        enqueue(request, dataType, callback);
    }

    private Request addCommonHeaders(@NonNull Request.Builder builder) {
        if (anonymousSupport != null) anonymousSupport.addAnonymousSession(builder);
        return builder
                .header("Accept", "application/json")
                .header("User-Agent", APP_USER_AGENT)
                .header("X-Client-Platform", "android")
                .build();
    }

    private Request.Builder addAuthHeader(@NonNull Request.Builder builder, @Nullable String token) {
        if (!isBlank(token)) {
            builder.header("Authorization", "Bearer " + token.trim());
        }
        return builder;
    }

    private <T> void enqueue(
            @NonNull Request request,
            @NonNull Type dataType,
            @Nullable ApiCallback<T> callback
    ) {
        enqueue(httpClient, request, dataType, callback);
    }

    private <T> void enqueue(OkHttpClient client, Request request, Type dataType, @Nullable ApiCallback<T> callback) {
        client.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                notifyFailure(callback, e);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response closeable = response) {
                    if (BuildConfig.DEBUG && "/api/auth/login".equals(request.url().encodedPath())) {
                        Log.w(TAG, "Login response host=" + request.url().host()
                                + ", status=" + closeable.code());
                    }
                    if (!closeable.isSuccessful()) {
                        String body = closeable.body() != null ? closeable.body().string() : "";
                        Log.w(TAG, "HTTP failure host=" + request.url().host()
                                + ", method=" + request.method()
                                + ", path=" + request.url().encodedPath()
                                + ", status=" + closeable.code()
                                + ", server=" + safeHeader(closeable, "Server")
                                + ", contentType=" + safeHeader(closeable, "Content-Type")
                                + ", cfRay=" + safeHeader(closeable, "CF-Ray")
                                + ", bodyLength=" + body.length()
                                + ", bodyKind=" + classifyResponseBody(body));
                        String message = isCloudflareHtmlBlock(closeable)
                                ? "服务连接被安全网关拦截，请稍后重试"
                                : parseErrorMessage(body, closeable.code());
                        if (closeable.code() == 429 && request.url().encodedPath().startsWith("/api/app/agent/routes/")) {
                            notifyFailure(callback, new FieldRateLimit());
                            return;
                        }
                        if (closeable.code() == 409 && "/api/app/agent/plan-changes".equals(request.url().encodedPath())) {
                            notifyFailure(callback, new PlanConflict());
                            return;
                        }
                        notifyFailure(callback, closeable.code() == 401
                                ? new Unauthenticated(message) : new IOException(message));
                        return;
                    }
                    if (anonymousSupport != null) anonymousSupport.captureAnonymousSession(closeable);
                    String body = closeable.body() != null ? closeable.body().string() : "";
                    notifySuccess(callback, parseData(body, dataType));
                } catch (Exception e) {
                    notifyFailure(callback, e);
                }
            }
        });
    }

    private boolean isCloudflareHtmlBlock(@NonNull Response response) {
        String server = response.header("Server");
        String contentType = response.header("Content-Type");
        return response.code() == 403
                && server != null
                && server.toLowerCase().contains("cloudflare")
                && contentType != null
                && contentType.toLowerCase().contains("text/html");
    }

    @NonNull
    private String safeHeader(@NonNull Response response, @NonNull String name) {
        String value = response.header(name);
        return isBlank(value) ? "-" : value;
    }

    @NonNull
    private String classifyResponseBody(@Nullable String body) {
        if (isBlank(body)) {
            return "empty";
        }
        String trimmed = body.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return "json";
        }
        if (trimmed.startsWith("<!DOCTYPE") || trimmed.startsWith("<html") || trimmed.startsWith("<HTML")) {
            return "html";
        }
        return "text";
    }

    @SuppressWarnings("unchecked")
    private <T> T parseData(@NonNull String responseBody, @NonNull Type dataType) {
        JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();
        boolean success;
        if (root.has("success") && !root.get("success").isJsonNull()) {
            success = root.get("success").getAsBoolean();
        } else if (root.has("code") && root.get("code").isJsonPrimitive()
                && root.get("code").getAsJsonPrimitive().isNumber()) {
            int code = root.get("code").getAsInt();
            success = code == 0 || (code >= 200 && code < 300);
        } else {
            success = true;
        }
        if (!success) {
            String message = (root.has("message") && !root.get("message").isJsonNull())
                    ? root.get("message").getAsString()
                    : "management backend error";
            throw new IllegalStateException(message);
        }
        if (dataType == Void.class) {
            return null;
        }
        JsonElement data = root.get("data");
        if (data == null || data.isJsonNull()) {
            return null;
        }
        return (T) gson.fromJson(data, dataType);
    }

    private String parseErrorMessage(@Nullable String responseBody, int httpCode) {
        if (!isBlank(responseBody)) {
            try {
                JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();
                if (root.has("message") && !root.get("message").isJsonNull()) {
                    String message = root.get("message").getAsString();
                    if (!isBlank(message)) {
                        return message;
                    }
                }
            } catch (Exception ignored) {
                // Fall back to the HTTP status below when the backend returns non-JSON.
            }
        }
        return "HTTP " + httpCode;
    }

    private HttpUrl.Builder requireBaseUrl() {
        HttpUrl parsed = HttpUrl.parse(baseUrl);
        if (parsed == null) {
            throw new IllegalStateException("Invalid management backend base url: " + baseUrl);
        }
        return parsed.newBuilder();
    }

    private String normalizeBaseUrl(@Nullable String value) {
        if (isBlank(value)) {
            return DEFAULT_BASE_URL;
        }
        String normalized = value.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    private <T> void notifySuccess(@Nullable ApiCallback<T> callback, @Nullable T data) {
        if (callback != null) {
            callback.onSuccess(data);
        }
    }

    private void notifyFailure(@Nullable ApiCallback<?> callback, @NonNull Exception exception) {
        Log.d(TAG, "optional management backend request failed: " + exception.getMessage(), exception);
        if (callback != null) {
            callback.onFailure(exception);
        }
    }
}
