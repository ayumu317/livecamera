package com.example.livecamera;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * HTTP + SSE client for Personal Agent Stage C read-only mobile bridge (/api/app/agent/pa/v1).
 *
 * Protocol invariants:
 * - Every request sends Authorization: Bearer <account-token>.
 * - JSON POST bodies contain exact whitelisted keys only (no extraneous properties).
 * - /tasks, /tasks/{id}, and /events send X-PA-Device-Session obtained via P-256 challenge/session.
 * - On 401 DEVICE_SESSION_REQUIRED, automatically re-challenges once; if challenge itself returns
 *   DEVICE_SESSION_REQUIRED, reports revocation so the UI clears state and prompts re-pairing.
 * - /events enforces strict per-connection seq starting at 0, ignores : keepalive comments, replaces
 *   the full task view on snapshot/item, and signals reconnect on seq gaps or drops.
 */
public final class PaMobileBridgeClient {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final String APP_USER_AGENT = "LiveCamera-LBS-Android/" + BuildConfig.VERSION_NAME;

    private final OkHttpClient restClient;
    private final OkHttpClient sseClient;
    private final Gson gson = new Gson();
    private final String baseUrl;

    private final Object sessionLock = new Object();
    @Nullable private String cachedSessionDeviceId;
    @Nullable private PaMobileModels.PaDeviceSession cachedSession;
    @Nullable private String inFlightSessionDeviceId;
    @Nullable private List<ApiCallback<PaMobileModels.PaDeviceSession>> inFlightSessionWaiters;

    public interface ApiCallback<T> {
        void onSuccess(@NonNull T data);

        void onFailure(@NonNull Exception error);
    }

    public interface EventStreamListener {
        void onConnected();

        void onSnapshot(@NonNull PaMobileModels.PaTasksSnapshot snapshot, long seq);

        void onDisconnected(@Nullable Exception error, boolean shouldReconnect);

        void onDeviceRevoked(@NonNull PaMobileModels.PaApiException error);

        void onLoginRequired(@NonNull PaMobileModels.PaApiException error);
    }

    public interface StreamHandle {
        void close();

        boolean isClosed();
    }

    public PaMobileBridgeClient(@NonNull Context context) {
        this(context, new PaDeviceKeyStore(context).resolveRelayBaseUrl(context));
    }

    public PaMobileBridgeClient(@Nullable Context context, @Nullable String baseUrl) {
        this.baseUrl = TourManagementBackendConfig.normalizeBaseUrl(baseUrl);
        OkHttpClient sharedBase = SitesHttpClientFactory.create(context, false);
        this.restClient = sharedBase.newBuilder()
                .retryOnConnectionFailure(true)
                .build();
        this.sseClient = sharedBase.newBuilder()
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .callTimeout(0, TimeUnit.MILLISECONDS)
                .retryOnConnectionFailure(false)
                .build();
    }

    public void clearCachedDeviceSession() {
        synchronized (sessionLock) {
            cachedSessionDeviceId = null;
            cachedSession = null;
        }
    }

    private void invalidateCachedSessionIfMatches(@NonNull String deviceId, @NonNull String failedSessionValue) {
        synchronized (sessionLock) {
            if (deviceId.equals(cachedSessionDeviceId)
                    && cachedSession != null
                    && failedSessionValue.equals(cachedSession.deviceSession)) {
                cachedSessionDeviceId = null;
                cachedSession = null;
            }
        }
    }

    @NonNull
    public static String newRequestId() {
        return UUID.randomUUID().toString().toLowerCase(Locale.US);
    }

    public void createEnrollmentTicket(
            @NonNull String accountCred,
            @NonNull ApiCallback<PaMobileModels.EnrollmentTicket> callback
    ) {
        if (isBlank(accountCred)) {
            callback.onFailure(new PaMobileModels.PaApiException(401, PaMobileModels.ERR_LOGIN_REQUIRED, null));
            return;
        }
        HttpUrl url = endpoint("enrollment-ticket");
        if (url == null) {
            callback.onFailure(new IllegalStateException("服务地址未配置"));
            return;
        }
        Request req = baseRequest(url, accountCred)
                .post(RequestBody.create("{}", JSON))
                .build();
        restClient.newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                callback.onFailure(new IOException("生成登记票据失败，请检查网络", e));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String raw = readBody(res);
                    if (!res.isSuccessful()) {
                        callback.onFailure(parseApiError(res.code(), raw));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    PaMobileModels.EnrollmentTicket ticket = PaMobileModels.EnrollmentTicket.fromJson(obj);
                    if (ticket == null) {
                        callback.onFailure(new IOException("服务端未返回有效登记票据"));
                        return;
                    }
                    callback.onSuccess(ticket);
                } catch (Exception e) {
                    callback.onFailure(e);
                }
            }
        });
    }

    @Nullable
    private PaMobileModels.PaDeviceSession getUsableCachedSessionLocked(@NonNull String deviceId) {
        if (cachedSession != null
                && deviceId.equals(cachedSessionDeviceId)
                && cachedSession.isUsable(System.currentTimeMillis())) {
            return cachedSession;
        }
        return null;
    }

    private void cacheSession(@NonNull String deviceId, @NonNull PaMobileModels.PaDeviceSession session) {
        synchronized (sessionLock) {
            cachedSessionDeviceId = deviceId;
            cachedSession = session;
        }
    }

    public void pairDevice(
            @NonNull String accountToken,
            @NonNull String pairingCode,
            @NonNull String deviceLabel,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull ApiCallback<String> callback
    ) {
        if (isBlank(accountToken)) {
            callback.onFailure(new PaMobileModels.PaApiException(401, PaMobileModels.ERR_LOGIN_REQUIRED, null));
            return;
        }
        String cleanCode = pairingCode.trim();
        String cleanLabel = PaMobileModels.truncateUtf8Label(deviceLabel, 80);
        String publicKeyB64;
        try {
            publicKeyB64 = signer.getPublicKeySpkiBase64Url();
        } catch (Exception e) {
            callback.onFailure(new PaMobileModels.PaApiException(400, PaMobileModels.ERR_INVALID_DEVICE_KEY, null));
            return;
        }

        HttpUrl url = endpoint("pair");
        if (url == null) {
            callback.onFailure(new IllegalStateException("服务地址未配置"));
            return;
        }

        JsonObject body = new JsonObject();
        body.addProperty("code", cleanCode);
        body.addProperty("label", cleanLabel);
        body.addProperty("publicKey", publicKeyB64);

        Request req = baseRequest(url, accountToken)
                .post(RequestBody.create(gson.toJson(body), JSON))
                .build();

        restClient.newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                callback.onFailure(new IOException("网络暂时不稳定，无法完成配对", e));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String raw = readBody(res);
                    if (!res.isSuccessful()) {
                        callback.onFailure(parseApiError(res.code(), raw));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    String deviceId = PaMobileModels.optString(obj, "deviceId");
                    if (deviceId.isEmpty()) {
                        callback.onFailure(new IOException("服务端未返回设备编号"));
                        return;
                    }
                    clearCachedDeviceSession();
                    callback.onSuccess(deviceId);
                } catch (Exception e) {
                    callback.onFailure(e);
                }
            }
        });
    }

    public void listDevices(
            @NonNull String accountToken,
            @NonNull ApiCallback<List<PaMobileModels.PaPairedDevice>> callback
    ) {
        if (isBlank(accountToken)) {
            callback.onFailure(new PaMobileModels.PaApiException(401, PaMobileModels.ERR_LOGIN_REQUIRED, null));
            return;
        }
        HttpUrl url = endpoint("devices");
        if (url == null) {
            callback.onFailure(new IllegalStateException("服务地址未配置"));
            return;
        }

        Request req = baseRequest(url, accountToken).get().build();
        restClient.newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                callback.onFailure(new IOException("读取已配对设备失败，请检查网络", e));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String raw = readBody(res);
                    if (!res.isSuccessful()) {
                        callback.onFailure(parseApiError(res.code(), raw));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    List<PaMobileModels.PaPairedDevice> list = new ArrayList<>();
                    if (obj.has("devices") && obj.get("devices").isJsonArray()) {
                        JsonArray arr = obj.getAsJsonArray("devices");
                        for (JsonElement el : arr) {
                            if (el != null && el.isJsonObject()) {
                                PaMobileModels.PaPairedDevice item = PaMobileModels.PaPairedDevice.fromJson(el.getAsJsonObject());
                                if (item != null) list.add(item);
                            }
                        }
                    }
                    callback.onSuccess(list);
                } catch (Exception e) {
                    callback.onFailure(e);
                }
            }
        });
    }

    public void revokeDevice(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull ApiCallback<Boolean> callback
    ) {
        if (isBlank(accountToken)) {
            callback.onFailure(new PaMobileModels.PaApiException(401, PaMobileModels.ERR_LOGIN_REQUIRED, null));
            return;
        }
        HttpUrl url = endpoint("devices/" + deviceId.trim());
        if (url == null) {
            callback.onFailure(new IllegalStateException("服务地址未配置"));
            return;
        }

        Request req = baseRequest(url, accountToken).delete().build();
        restClient.newCall(req).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                callback.onFailure(new IOException("撤销设备失败，请检查网络", e));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String raw = readBody(res);
                    if (!res.isSuccessful()) {
                        callback.onFailure(parseApiError(res.code(), raw));
                        return;
                    }
                    synchronized (sessionLock) {
                        if (deviceId.trim().equals(cachedSessionDeviceId)) {
                            cachedSessionDeviceId = null;
                            cachedSession = null;
                        }
                    }
                    callback.onSuccess(Boolean.TRUE);
                } catch (Exception e) {
                    callback.onFailure(e);
                }
            }
        });
    }

    public void ensureDeviceSession(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            boolean forceRefresh,
            @NonNull ApiCallback<PaMobileModels.PaDeviceSession> callback
    ) {
        if (isBlank(accountToken)) {
            callback.onFailure(new PaMobileModels.PaApiException(401, PaMobileModels.ERR_LOGIN_REQUIRED, null));
            return;
        }
        final String cleanId = deviceId.trim();
        PaMobileModels.PaDeviceSession reusable = null;
        boolean startNewHandshake = false;
        synchronized (sessionLock) {
            if (!forceRefresh) {
                reusable = getUsableCachedSessionLocked(cleanId);
            }
            if (reusable == null) {
                if (inFlightSessionWaiters != null && cleanId.equals(inFlightSessionDeviceId)) {
                    inFlightSessionWaiters.add(callback);
                } else {
                    if (forceRefresh && cleanId.equals(cachedSessionDeviceId)) {
                        cachedSessionDeviceId = null;
                        cachedSession = null;
                    }
                    inFlightSessionDeviceId = cleanId;
                    inFlightSessionWaiters = new ArrayList<>();
                    inFlightSessionWaiters.add(callback);
                    startNewHandshake = true;
                }
            }
        }
        if (reusable != null) {
            callback.onSuccess(reusable);
            return;
        }
        if (!startNewHandshake) {
            return;
        }
        requestChallengeAndSign(accountToken, cleanId, signer, new ApiCallback<PaMobileModels.PaDeviceSession>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.PaDeviceSession session) {
                List<ApiCallback<PaMobileModels.PaDeviceSession>> waiters;
                synchronized (sessionLock) {
                    cachedSessionDeviceId = cleanId;
                    cachedSession = session;
                    waiters = inFlightSessionWaiters;
                    inFlightSessionDeviceId = null;
                    inFlightSessionWaiters = null;
                }
                if (waiters != null) {
                    for (ApiCallback<PaMobileModels.PaDeviceSession> waiter : waiters) {
                        waiter.onSuccess(session);
                    }
                }
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                List<ApiCallback<PaMobileModels.PaDeviceSession>> waiters;
                synchronized (sessionLock) {
                    waiters = inFlightSessionWaiters;
                    inFlightSessionDeviceId = null;
                    inFlightSessionWaiters = null;
                }
                if (waiters != null) {
                    for (ApiCallback<PaMobileModels.PaDeviceSession> waiter : waiters) {
                        waiter.onFailure(error);
                    }
                }
            }
        });
    }

    private void requestChallengeAndSign(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull ApiCallback<PaMobileModels.PaDeviceSession> callback
    ) {
        HttpUrl challengeUrl = endpoint("devices/" + deviceId + "/challenge");
        if (challengeUrl == null) {
            callback.onFailure(new IllegalStateException("服务地址未配置"));
            return;
        }
        Request challengeReq = baseRequest(challengeUrl, accountToken)
                .post(RequestBody.create("{}", JSON))
                .build();

        restClient.newCall(challengeReq).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                callback.onFailure(new IOException("无法与桌面 PA 联机服务握手", e));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                String challenge;
                try (Response res = response) {
                    String raw = readBody(res);
                    if (!res.isSuccessful()) {
                        callback.onFailure(parseApiError(res.code(), raw));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    challenge = PaMobileModels.optString(obj, "challenge");
                    if (challenge.isEmpty()) {
                        callback.onFailure(new IOException("握手响应缺少挑战值"));
                        return;
                    }
                } catch (Exception e) {
                    callback.onFailure(e);
                    return;
                }

                String signature;
                try {
                    signature = signer.signProofBase64Url(deviceId, challenge);
                } catch (Exception e) {
                    callback.onFailure(new PaMobileModels.PaApiException(400, PaMobileModels.ERR_INVALID_DEVICE_PROOF, null));
                    return;
                }

                exchangeSignedChallengeForSession(accountToken, deviceId, challenge, signature, callback);
            }
        });
    }

    private void exchangeSignedChallengeForSession(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull String challenge,
            @NonNull String signature,
            @NonNull ApiCallback<PaMobileModels.PaDeviceSession> callback
    ) {
        HttpUrl sessionUrl = endpoint("devices/" + deviceId + "/session");
        if (sessionUrl == null) {
            callback.onFailure(new IllegalStateException("服务地址未配置"));
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("challenge", challenge);
        body.addProperty("signature", signature);

        Request sessionReq = baseRequest(sessionUrl, accountToken)
                .post(RequestBody.create(gson.toJson(body), JSON))
                .build();

        restClient.newCall(sessionReq).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (call.isCanceled()) return;
                callback.onFailure(new IOException("建立设备连接会话失败", e));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String raw = readBody(res);
                    if (!res.isSuccessful()) {
                        callback.onFailure(parseApiError(res.code(), raw));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    String sessionValue = PaMobileModels.optString(obj, "deviceSession");
                    String expiresAt = PaMobileModels.optString(obj, "expiresAt");
                    if (sessionValue.isEmpty()) {
                        callback.onFailure(new IOException("服务端未返回设备会话凭证"));
                        return;
                    }
                    PaMobileModels.PaDeviceSession session = new PaMobileModels.PaDeviceSession(
                            sessionValue, expiresAt, PaMobileModels.parseIsoTimestampMs(expiresAt)
                    );
                    cacheSession(deviceId, session);
                    callback.onSuccess(session);
                } catch (Exception e) {
                    callback.onFailure(e);
                }
            }
        });
    }

    public void fetchTasks(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull ApiCallback<PaMobileModels.PaTasksSnapshot> callback
    ) {
        fetchTasksInternal(accountToken, deviceId.trim(), signer, false, callback);
    }

    private void fetchTasksInternal(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            boolean alreadyRetried,
            @NonNull ApiCallback<PaMobileModels.PaTasksSnapshot> callback
    ) {
        ensureDeviceSession(accountToken, deviceId, signer, false, new ApiCallback<PaMobileModels.PaDeviceSession>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.PaDeviceSession session) {
                HttpUrl url = endpoint("tasks");
                if (url == null) {
                    callback.onFailure(new IllegalStateException("服务地址未配置"));
                    return;
                }
                Request req = baseRequest(url, accountToken)
                        .header(PaMobileModels.HEADER_DEVICE_SESSION, session.deviceSession)
                        .get()
                        .build();
                restClient.newCall(req).enqueue(new Callback() {
                    @Override
                    public void onFailure(@NonNull Call call, @NonNull IOException e) {
                        if (call.isCanceled()) return;
                        callback.onFailure(new IOException("刷新桌面任务列表失败，请检查网络", e));
                    }

                    @Override
                    public void onResponse(@NonNull Call call, @NonNull Response response) {
                        try (Response res = response) {
                            String raw = readBody(res);
                            if (!res.isSuccessful()) {
                                PaMobileModels.PaApiException apiErr = parseApiError(res.code(), raw);
                                if (!alreadyRetried && apiErr.isDeviceSessionRequired()) {
                                    invalidateCachedSessionIfMatches(deviceId, session.deviceSession);
                                    fetchTasksInternal(accountToken, deviceId, signer, true, callback);
                                    return;
                                }
                                callback.onFailure(apiErr);
                                return;
                            }
                            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                            callback.onSuccess(PaMobileModels.PaTasksSnapshot.fromJson(obj));
                        } catch (Exception e) {
                            callback.onFailure(e);
                        }
                    }
                });
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                callback.onFailure(error);
            }
        });
    }

    public void fetchTaskDetail(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull String taskId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull ApiCallback<PaMobileModels.PaTaskProjection> callback
    ) {
        fetchTaskDetailInternal(accountToken, deviceId.trim(), taskId.trim(), signer, false, callback);
    }

    private void fetchTaskDetailInternal(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull String taskId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            boolean alreadyRetried,
            @NonNull ApiCallback<PaMobileModels.PaTaskProjection> callback
    ) {
        ensureDeviceSession(accountToken, deviceId, signer, false, new ApiCallback<PaMobileModels.PaDeviceSession>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.PaDeviceSession session) {
                HttpUrl url = endpoint("tasks/" + taskId);
                if (url == null) {
                    callback.onFailure(new IllegalStateException("服务地址未配置"));
                    return;
                }
                Request req = baseRequest(url, accountToken)
                        .header(PaMobileModels.HEADER_DEVICE_SESSION, session.deviceSession)
                        .get()
                        .build();
                restClient.newCall(req).enqueue(new Callback() {
                    @Override
                    public void onFailure(@NonNull Call call, @NonNull IOException e) {
                        if (call.isCanceled()) return;
                        callback.onFailure(new IOException("读取任务详情失败，请检查网络", e));
                    }

                    @Override
                    public void onResponse(@NonNull Call call, @NonNull Response response) {
                        try (Response res = response) {
                            String raw = readBody(res);
                            if (!res.isSuccessful()) {
                                PaMobileModels.PaApiException apiErr = parseApiError(res.code(), raw);
                                if (!alreadyRetried && apiErr.isDeviceSessionRequired()) {
                                    invalidateCachedSessionIfMatches(deviceId, session.deviceSession);
                                    fetchTaskDetailInternal(accountToken, deviceId, taskId, signer, true, callback);
                                    return;
                                }
                                callback.onFailure(apiErr);
                                return;
                            }
                            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                            PaMobileModels.PaTaskProjection detail = PaMobileModels.PaTaskProjection.fromJson(obj);
                            if (detail == null) {
                                callback.onFailure(new IOException("任务详情数据格式异常"));
                                return;
                            }
                            callback.onSuccess(detail);
                        } catch (Exception e) {
                            callback.onFailure(e);
                        }
                    }
                });
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                callback.onFailure(error);
            }
        });
    }

    private interface JsonResponseParser<T> {
        @Nullable
        T parse(@NonNull JsonObject root) throws Exception;
    }

    public void getManagement(
            @NonNull String accountCred,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull ApiCallback<PaMobileModels.ManagementSnapshot> callback
    ) {
        executeDeviceSessionRequest(
                accountCred,
                deviceId.trim(),
                signer,
                "GET",
                "management",
                null,
                "读取桌面管理控制项失败，请检查网络",
                "管理控制数据格式异常",
                PaMobileModels.ManagementSnapshot::fromJson,
                false,
                callback
        );
    }

    public void submitAction(
            @NonNull String accountCred,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull String requestId,
            @NonNull String kind,
            @NonNull JsonObject payloadJson,
            @NonNull ApiCallback<PaMobileModels.MobileActionRecord> callback
    ) {
        JsonObject body = new JsonObject();
        body.addProperty("requestId", requestId.trim());
        body.addProperty("kind", kind.trim());
        body.add("payload", payloadJson);

        executeDeviceSessionRequest(
                accountCred,
                deviceId.trim(),
                signer,
                "POST",
                "actions",
                gson.toJson(body),
                "提交操作到桌面端失败，请检查网络",
                "操作回执数据格式异常",
                PaMobileModels.MobileActionRecord::fromJson,
                false,
                callback
        );
    }

    public void submitAnswerAction(
            @NonNull String accountCred,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull String requestId,
            @NonNull String taskId,
            @NonNull String inputId,
            @NonNull String questionId,
            @NonNull String answer,
            @NonNull ApiCallback<PaMobileModels.MobileActionRecord> callback
    ) {
        JsonObject payload = new JsonObject();
        payload.addProperty("taskId", taskId.trim());
        payload.addProperty("inputId", inputId.trim());
        payload.addProperty("questionId", questionId.trim());
        payload.addProperty("answer", answer.trim());
        submitAction(accountCred, deviceId, signer, requestId, PaMobileModels.ACTION_KIND_ANSWER, payload, callback);
    }

    public void submitStopAction(
            @NonNull String accountCred,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull String requestId,
            @NonNull String taskId,
            @NonNull String inputId,
            @NonNull ApiCallback<PaMobileModels.MobileActionRecord> callback
    ) {
        JsonObject payload = new JsonObject();
        payload.addProperty("taskId", taskId.trim());
        payload.addProperty("inputId", inputId.trim());
        submitAction(accountCred, deviceId, signer, requestId, PaMobileModels.ACTION_KIND_STOP, payload, callback);
    }

    public void submitApproveAction(
            @NonNull String accountCred,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull String requestId,
            @NonNull String taskId,
            @NonNull String inputId,
            @NonNull String approvalId,
            @NonNull String previewHash,
            boolean accept,
            @NonNull ApiCallback<PaMobileModels.MobileActionRecord> callback
    ) {
        JsonObject payload = new JsonObject();
        payload.addProperty("taskId", taskId.trim());
        payload.addProperty("inputId", inputId.trim());
        payload.addProperty("approvalId", approvalId.trim());
        payload.addProperty("previewHash", previewHash.trim());
        payload.addProperty("decision", accept ? PaMobileModels.DECISION_ACCEPT : PaMobileModels.DECISION_REJECT);
        submitAction(accountCred, deviceId, signer, requestId, PaMobileModels.ACTION_KIND_APPROVE, payload, callback);
    }

    public void submitDispatchAction(
            @NonNull String accountCred,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull String requestId,
            @NonNull String profileId,
            @NonNull String profileHash,
            @NonNull String text,
            boolean localCommit,
            @NonNull ApiCallback<PaMobileModels.MobileActionRecord> callback
    ) {
        JsonObject payload = new JsonObject();
        payload.addProperty("profileId", profileId.trim());
        payload.addProperty("profileHash", profileHash.trim());
        payload.addProperty("text", text.trim());
        payload.addProperty("localCommit", localCommit);
        submitAction(accountCred, deviceId, signer, requestId, PaMobileModels.ACTION_KIND_DISPATCH, payload, callback);
    }

    public void getAction(
            @NonNull String accountCred,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull String requestId,
            @NonNull ApiCallback<PaMobileModels.MobileActionRecord> callback
    ) {
        executeDeviceSessionRequest(
                accountCred,
                deviceId.trim(),
                signer,
                "GET",
                "actions/" + requestId.trim(),
                null,
                "查询操作状态失败，请检查网络",
                "操作状态数据格式异常",
                PaMobileModels.MobileActionRecord::fromJson,
                false,
                callback
        );
    }

    public void confirmAction(
            @NonNull String accountCred,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull String requestId,
            @NonNull String previewHash,
            @NonNull ApiCallback<PaMobileModels.MobileActionRecord> callback
    ) {
        JsonObject body = new JsonObject();
        body.addProperty("previewHash", previewHash.trim());

        executeDeviceSessionRequest(
                accountCred,
                deviceId.trim(),
                signer,
                "POST",
                "actions/" + requestId.trim() + "/confirm",
                gson.toJson(body),
                "确认派单预览失败，请检查网络",
                "确认回执数据格式异常",
                PaMobileModels.MobileActionRecord::fromJson,
                false,
                callback
        );
    }

    private <T> void executeDeviceSessionRequest(
            @NonNull String accountCred,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull String method,
            @NonNull String relativePath,
            @Nullable String jsonBody,
            @NonNull String networkErrorText,
            @NonNull String malformedErrorText,
            @NonNull JsonResponseParser<T> parser,
            boolean alreadyRetried,
            @NonNull ApiCallback<T> callback
    ) {
        ensureDeviceSession(accountCred, deviceId, signer, false, new ApiCallback<PaMobileModels.PaDeviceSession>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.PaDeviceSession session) {
                HttpUrl url = endpoint(relativePath);
                if (url == null) {
                    callback.onFailure(new IllegalStateException("服务地址未配置"));
                    return;
                }
                Request.Builder builder = baseRequest(url, accountCred)
                        .header(PaMobileModels.HEADER_DEVICE_SESSION, session.deviceSession);
                if ("POST".equals(method)) {
                    builder.post(RequestBody.create(jsonBody == null ? "{}" : jsonBody, JSON));
                } else {
                    builder.get();
                }
                restClient.newCall(builder.build()).enqueue(new Callback() {
                    @Override
                    public void onFailure(@NonNull Call call, @NonNull IOException e) {
                        if (call.isCanceled()) return;
                        callback.onFailure(new IOException(networkErrorText, e));
                    }

                    @Override
                    public void onResponse(@NonNull Call call, @NonNull Response response) {
                        try (Response res = response) {
                            String raw = readBody(res);
                            if (!res.isSuccessful()) {
                                PaMobileModels.PaApiException apiErr = parseApiError(res.code(), raw);
                                if (!alreadyRetried && apiErr.isDeviceSessionRequired()) {
                                    invalidateCachedSessionIfMatches(deviceId, session.deviceSession);
                                    executeDeviceSessionRequest(
                                            accountCred,
                                            deviceId,
                                            signer,
                                            method,
                                            relativePath,
                                            jsonBody,
                                            networkErrorText,
                                            malformedErrorText,
                                            parser,
                                            true,
                                            callback
                                    );
                                    return;
                                }
                                callback.onFailure(apiErr);
                                return;
                            }
                            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                            T parsed = parser.parse(obj);
                            if (parsed == null) {
                                callback.onFailure(new IOException(malformedErrorText));
                                return;
                            }
                            callback.onSuccess(parsed);
                        } catch (Exception e) {
                            callback.onFailure(e);
                        }
                    }
                });
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                callback.onFailure(error);
            }
        });
    }

    @NonNull
    public StreamHandle openEventStream(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            @NonNull EventStreamListener listener
    ) {
        AtomicBoolean closed = new AtomicBoolean(false);
        AtomicReference<Call> activeCallRef = new AtomicReference<>();
        StreamHandle handle = new StreamHandle() {
            @Override
            public void close() {
                if (closed.compareAndSet(false, true)) {
                    Call c = activeCallRef.getAndSet(null);
                    if (c != null) c.cancel();
                }
            }

            @Override
            public boolean isClosed() {
                return closed.get();
            }
        };

        connectSseInternal(accountToken, deviceId.trim(), signer, false, closed, activeCallRef, listener);
        return handle;
    }

    private void connectSseInternal(
            @NonNull String accountToken,
            @NonNull String deviceId,
            @NonNull PaDeviceKeyStore.DeviceSigner signer,
            boolean alreadyRetried,
            @NonNull AtomicBoolean closed,
            @NonNull AtomicReference<Call> activeCallRef,
            @NonNull EventStreamListener listener
    ) {
        if (closed.get()) return;
        ensureDeviceSession(accountToken, deviceId, signer, false, new ApiCallback<PaMobileModels.PaDeviceSession>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.PaDeviceSession session) {
                if (closed.get()) return;
                HttpUrl url = endpoint("events");
                if (url == null) {
                    listener.onDisconnected(new IllegalStateException("服务地址未配置"), false);
                    return;
                }
                Request req = new Request.Builder()
                        .url(url)
                        .header("User-Agent", APP_USER_AGENT)
                        .header("Accept", "text/event-stream")
                        .header("Cache-Control", "no-store")
                        .header("Authorization", "Bearer " + accountToken.trim())
                        .header(PaMobileModels.HEADER_DEVICE_SESSION, session.deviceSession)
                        .get()
                        .build();

                Call call = sseClient.newCall(req);
                activeCallRef.set(call);
                call.enqueue(new Callback() {
                    @Override
                    public void onFailure(@NonNull Call c, @NonNull IOException e) {
                        activeCallRef.compareAndSet(c, null);
                        if (closed.get() || c.isCanceled()) return;
                        listener.onDisconnected(e, true);
                    }

                    @Override
                    public void onResponse(@NonNull Call c, @NonNull Response response) {
                        try (Response res = response) {
                            if (closed.get()) return;
                            if (!res.isSuccessful()) {
                                String raw = readBody(res);
                                PaMobileModels.PaApiException apiErr = parseApiError(res.code(), raw);
                                if (apiErr.isLoginRequired()) {
                                    listener.onLoginRequired(apiErr);
                                    return;
                                }
                                if (apiErr.isDeviceSessionRequired()) {
                                    invalidateCachedSessionIfMatches(deviceId, session.deviceSession);
                                    if (!alreadyRetried) {
                                        connectSseInternal(accountToken, deviceId, signer, true, closed, activeCallRef, listener);
                                        return;
                                    }
                                    listener.onDeviceRevoked(apiErr);
                                    return;
                                }
                                listener.onDisconnected(apiErr, res.code() >= 500 || res.code() == 429);
                                return;
                            }
                            ResponseBody body = res.body();
                            if (body == null) {
                                listener.onDisconnected(new IOException("空事件流"), true);
                                return;
                            }
                            listener.onConnected();
                            readStageCSseLoop(body, closed, listener);
                        } catch (Exception e) {
                            if (!closed.get()) {
                                listener.onDisconnected(e, true);
                            }
                        } finally {
                            activeCallRef.compareAndSet(c, null);
                        }
                    }
                });
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                if (closed.get()) return;
                if (error instanceof PaMobileModels.PaApiException) {
                    PaMobileModels.PaApiException apiErr = (PaMobileModels.PaApiException) error;
                    if (apiErr.isLoginRequired()) {
                        listener.onLoginRequired(apiErr);
                        return;
                    }
                    if (apiErr.isDeviceSessionRequired()) {
                        clearCachedDeviceSession();
                        listener.onDeviceRevoked(apiErr);
                        return;
                    }
                }
                listener.onDisconnected(error, true);
            }
        });
    }

    /**
     * Parses Stage C SSE frames with strict per-connection sequence checks starting from 0.
     * Any sequence gap stops reading and requests a fresh handshake (snapshot rebuild).
     */
    private void readStageCSseLoop(
            @NonNull ResponseBody body,
            @NonNull AtomicBoolean closed,
            @NonNull EventStreamListener listener
    ) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(body.byteStream(), StandardCharsets.UTF_8));
        String eventName = "";
        StringBuilder dataBuf = new StringBuilder();
        long expectedSeq = 0L;

        String line;
        while (!closed.get() && (line = reader.readLine()) != null) {
            if (line.isEmpty()) {
                if (dataBuf.length() > 0) {
                    String payload = dataBuf.toString().trim();
                    dataBuf.setLength(0);
                    String ev = eventName;
                    eventName = "";

                    if (!"snapshot".equals(ev) && !"item".equals(ev)) {
                        continue;
                    }
                    JsonObject obj = JsonParser.parseString(payload).getAsJsonObject();
                    if (!obj.has("seq") || obj.get("seq").isJsonNull()) {
                        listener.onDisconnected(new IOException("事件流缺少序号"), true);
                        return;
                    }
                    long seq = obj.get("seq").getAsLong();
                    if (seq != expectedSeq) {
                        // Sequence gap detected: abort and re-handshake for fresh snapshot
                        listener.onDisconnected(new IOException("事件流序号跳变，正在重新同步"), true);
                        return;
                    }
                    if ("snapshot".equals(ev) && seq != 0L) {
                        listener.onDisconnected(new IOException("首帧序号异常"), true);
                        return;
                    }
                    if ("item".equals(ev)) {
                        String op = PaMobileModels.optString(obj, "op");
                        if (!"replace".equals(op)) {
                            continue;
                        }
                    }
                    expectedSeq++;
                    PaMobileModels.PaTasksSnapshot snapshot = PaMobileModels.PaTasksSnapshot.fromJson(obj);
                    listener.onSnapshot(snapshot, seq);
                } else {
                    eventName = "";
                }
                continue;
            }
            if (line.startsWith(":")) {
                // Keepalive comment: ignore without touching expectedSeq
                continue;
            }
            if (line.startsWith("event:")) {
                eventName = line.substring(6).trim();
            } else if (line.startsWith("data:")) {
                if (dataBuf.length() > 0) dataBuf.append('\n');
                dataBuf.append(line.substring(5).trim());
            }
        }
        if (!closed.get()) {
            // Server closed the stream (e.g. session expired, revoked, or server restart)
            listener.onDisconnected(null, true);
        }
    }

    @Nullable
    private HttpUrl endpoint(@NonNull String relativePath) {
        if (baseUrl.isEmpty()) return null;
        String cleanRel = relativePath.startsWith("/") ? relativePath.substring(1) : relativePath;
        return HttpUrl.parse(baseUrl + "/" + PaMobileModels.MOBILE_API_PREFIX + "/" + cleanRel);
    }

    @NonNull
    private Request.Builder baseRequest(@NonNull HttpUrl url, @NonNull String accountToken) {
        return new Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + accountToken.trim());
    }

    @NonNull
    private static String readBody(@NonNull Response res) throws IOException {
        ResponseBody body = res.body();
        return body == null ? "" : body.string();
    }

    @NonNull
    private static PaMobileModels.PaApiException parseApiError(int httpStatus, @Nullable String rawBody) {
        String code = "";
        if (rawBody != null && !rawBody.trim().isEmpty()) {
            try {
                JsonElement el = JsonParser.parseString(rawBody);
                if (el.isJsonObject()) {
                    JsonObject root = el.getAsJsonObject();
                    if (root.has("error") && root.get("error").isJsonObject()) {
                        code = PaMobileModels.optString(root.getAsJsonObject("error"), "code");
                    } else {
                        code = PaMobileModels.optString(root, "code");
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return new PaMobileModels.PaApiException(httpStatus, code, PaMobileModels.mapErrorMessage(httpStatus, code));
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }
}
