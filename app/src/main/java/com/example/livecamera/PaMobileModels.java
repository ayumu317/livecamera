package com.example.livecamera;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Immutable wire models, 10-phase product mapping, error translation, and RFC 4648 base64url
 * helpers for Personal Agent Stage C read-only mobile bridge (/api/app/agent/pa/v1).
 */
public final class PaMobileModels {

    public static final String MOBILE_API_PREFIX = "api/app/agent/pa/v1";
    public static final String PROOF_PREFIX = "pa-mobile-device-session-v1";
    public static final String HEADER_DEVICE_SESSION = "X-PA-Device-Session";

    public static final String PHASE_OBSERVED = "observed";
    public static final String PHASE_QUEUED = "queued";
    public static final String PHASE_RUNNING = "running";
    public static final String PHASE_RETRY_WAIT = "retry_wait";
    public static final String PHASE_WAITING_REVIEW = "waiting_review";
    public static final String PHASE_WAITING_RELEASE = "waiting_release";
    public static final String PHASE_COMPLETED = "completed";
    public static final String PHASE_FAILED = "failed";
    public static final String PHASE_INTERRUPTED = "interrupted";
    public static final String PHASE_CANCELLED = "cancelled";

    public static final String ERR_LOGIN_REQUIRED = "LOGIN_REQUIRED";
    public static final String ERR_DEVICE_SESSION_REQUIRED = "DEVICE_SESSION_REQUIRED";
    public static final String ERR_PAIR_UNAVAILABLE = "PAIR_UNAVAILABLE";
    public static final String ERR_NOT_FOUND = "NOT_FOUND";
    public static final String ERR_PC_OFFLINE = "PC_OFFLINE";
    public static final String ERR_ALREADY_PAIRED = "ALREADY_PAIRED";
    public static final String ERR_DEVICE_LIMIT = "DEVICE_LIMIT";
    public static final String ERR_PAIR_LIMIT = "PAIR_LIMIT";
    public static final String ERR_INVALID_PAIR_REQUEST = "INVALID_PAIR_REQUEST";
    public static final String ERR_INVALID_DEVICE_KEY = "INVALID_DEVICE_KEY";
    public static final String ERR_INVALID_DEVICE_PROOF = "INVALID_DEVICE_PROOF";

    private static final char[] B64URL_ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_".toCharArray();

    private PaMobileModels() {
    }

    /**
     * Exact signing payload required by Stage C relay (UTF-8, no trailing newline).
     */
    @NonNull
    public static String buildProofMessage(@NonNull String deviceId, @NonNull String challenge) {
        return PROOF_PREFIX + "\n" + deviceId + "\n" + challenge;
    }

    @NonNull
    public static byte[] buildProofBytes(@NonNull String deviceId, @NonNull String challenge) {
        return buildProofMessage(deviceId, challenge).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Pure-Java RFC 4648 unpadded Base64URL encoder (works identically on Android API 24+ and JVM tests).
     */
    @NonNull
    public static String base64UrlEncode(@NonNull byte[] input) {
        if (input.length == 0) return "";
        StringBuilder out = new StringBuilder((input.length * 4 + 2) / 3);
        int i = 0;
        while (i < input.length) {
            int b0 = input[i++] & 0xFF;
            boolean hasB1 = i < input.length;
            int b1 = hasB1 ? (input[i++] & 0xFF) : 0;
            boolean hasB2 = i < input.length;
            int b2 = hasB2 ? (input[i++] & 0xFF) : 0;

            out.append(B64URL_ALPHABET[b0 >>> 2]);
            out.append(B64URL_ALPHABET[((b0 & 0x03) << 4) | (b1 >>> 4)]);
            if (hasB1) {
                out.append(B64URL_ALPHABET[((b1 & 0x0F) << 2) | (b2 >>> 6)]);
            }
            if (hasB2) {
                out.append(B64URL_ALPHABET[b2 & 0x3F]);
            }
        }
        return out.toString();
    }

    @NonNull
    public static byte[] base64UrlDecode(@NonNull String raw) {
        if (raw.isEmpty()) return new byte[0];
        int[] table = new int[128];
        Arrays.fill(table, -1);
        for (int i = 0; i < B64URL_ALPHABET.length; i++) {
            table[B64URL_ALPHABET[i]] = i;
        }
        int len = raw.length();
        while (len > 0 && raw.charAt(len - 1) == '=') {
            len--;
        }
        int outLen = (len * 3) / 4;
        byte[] out = new byte[outLen];
        int outPos = 0;
        int i = 0;
        while (i < len) {
            int c0 = lookup(raw.charAt(i++), table);
            int c1 = i < len ? lookup(raw.charAt(i++), table) : 0;
            int c2 = i < len ? lookup(raw.charAt(i++), table) : -1;
            int c3 = i < len ? lookup(raw.charAt(i++), table) : -1;
            if (outPos < outLen) {
                out[outPos++] = (byte) ((c0 << 2) | (c1 >>> 4));
            }
            if (c2 >= 0 && outPos < outLen) {
                out[outPos++] = (byte) (((c1 & 0x0F) << 4) | (c2 >>> 2));
            }
            if (c3 >= 0 && outPos < outLen) {
                out[outPos++] = (byte) (((c2 & 0x03) << 6) | c3);
            }
        }
        return out;
    }

    private static int lookup(char ch, int[] table) {
        if (ch >= table.length || table[ch] < 0) {
            throw new IllegalArgumentException("Invalid base64url character: " + ch);
        }
        return table[ch];
    }

    public enum PhaseTone {
        NEUTRAL,
        ACTIVE,
        WAITING,
        SUCCESS,
        DANGER
    }

    public static final class PhaseMeta {
        @NonNull public final String phase;
        @NonNull public final String label;
        @NonNull public final String description;
        @NonNull public final PhaseTone tone;
        /** 1 = queued/received, 2 = running/retry, 3 = review/release/done, 0 = stopped/failed */
        public final int stepIndex;

        PhaseMeta(
                @NonNull String phase,
                @NonNull String label,
                @NonNull String description,
                @NonNull PhaseTone tone,
                int stepIndex
        ) {
            this.phase = phase;
            this.label = label;
            this.description = description;
            this.tone = tone;
            this.stepIndex = stepIndex;
        }
    }

    @NonNull
    public static PhaseMeta describePhase(@Nullable String rawPhase, boolean resultAvailable) {
        String phase = rawPhase == null ? "" : rawPhase.trim();
        switch (phase) {
            case PHASE_OBSERVED:
                return new PhaseMeta(phase, "已收到任务", "桌面端已记录任务，准备进入队列", PhaseTone.NEUTRAL, 1);
            case PHASE_QUEUED:
                return new PhaseMeta(phase, "排队等待中", "正在等待桌面端安排执行", PhaseTone.NEUTRAL, 1);
            case PHASE_RUNNING:
                return new PhaseMeta(phase, "桌面整理中", "桌面端正在持续处理此任务", PhaseTone.ACTIVE, 2);
            case PHASE_RETRY_WAIT:
                return new PhaseMeta(phase, "稍后自动重试", "遇到临时波动，桌面端将自动继续", PhaseTone.WAITING, 2);
            case PHASE_WAITING_REVIEW:
                return new PhaseMeta(phase, "待桌面验收", "阶段结果已就绪，请先在电脑端验收", PhaseTone.WAITING, 3);
            case PHASE_WAITING_RELEASE:
                return new PhaseMeta(phase, "待桌面确认交付", "已通过验收，等待电脑端确认发送正文", PhaseTone.WAITING, 3);
            case PHASE_COMPLETED:
                return new PhaseMeta(
                        phase,
                        "已完成",
                        resultAvailable ? "桌面端已确认交付正文，点击即可查看" : "任务已完成，等待桌面端确认发送正文",
                        PhaseTone.SUCCESS,
                        3
                );
            case PHASE_FAILED:
                return new PhaseMeta(phase, "执行未完成", "桌面端处理时出现异常，请回电脑查看详情", PhaseTone.DANGER, 0);
            case PHASE_INTERRUPTED:
                return new PhaseMeta(phase, "执行已中断", "任务曾在桌面端中断，可在电脑端恢复继续", PhaseTone.DANGER, 0);
            case PHASE_CANCELLED:
                return new PhaseMeta(phase, "已取消", "该任务已在桌面端取消", PhaseTone.NEUTRAL, 0);
            default:
                return new PhaseMeta(phase, "状态同步中", "正在等待桌面端更新最新状态", PhaseTone.NEUTRAL, 1);
        }
    }

    public static final class PaTaskProjection {
        @NonNull public final String id;
        @NonNull public final String title;
        @NonNull public final String phase;
        @NonNull public final String updatedAt;
        public final boolean resultAvailable;
        @Nullable public final String result;

        public PaTaskProjection(
                @NonNull String id,
                @NonNull String title,
                @NonNull String phase,
                @NonNull String updatedAt,
                boolean resultAvailable,
                @Nullable String result
        ) {
            this.id = id;
            this.title = title;
            this.phase = phase;
            this.updatedAt = updatedAt;
            this.resultAvailable = resultAvailable;
            this.result = result;
        }

        @NonNull
        public PhaseMeta phaseMeta() {
            return describePhase(phase, resultAvailable);
        }

        @Nullable
        public static PaTaskProjection fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String id = optString(obj, "id");
            if (id.isEmpty()) return null;
            String title = optString(obj, "title");
            String phase = optString(obj, "phase");
            String updatedAt = optString(obj, "updatedAt");
            boolean resultAvailable = obj.has("resultAvailable")
                    && !obj.get("resultAvailable").isJsonNull()
                    && obj.get("resultAvailable").getAsBoolean();
            String result = null;
            if (obj.has("result") && !obj.get("result").isJsonNull()) {
                result = obj.get("result").getAsString();
            }
            return new PaTaskProjection(id, title, phase, updatedAt, resultAvailable, result);
        }
    }

    public static final class PaTasksSnapshot {
        public final boolean online;
        @Nullable public final Long revision;
        @NonNull public final List<PaTaskProjection> tasks;

        public PaTasksSnapshot(
                boolean online,
                @Nullable Long revision,
                @Nullable List<PaTaskProjection> tasks
        ) {
            this.online = online;
            this.revision = revision;
            this.tasks = tasks == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(tasks));
        }

        @NonNull
        public static PaTasksSnapshot offline() {
            return new PaTasksSnapshot(false, null, Collections.emptyList());
        }

        @NonNull
        public static PaTasksSnapshot fromJson(@NonNull JsonObject obj) {
            boolean online = obj.has("online")
                    && !obj.get("online").isJsonNull()
                    && obj.get("online").getAsBoolean();
            Long revision = null;
            if (obj.has("revision") && !obj.get("revision").isJsonNull()) {
                try {
                    revision = obj.get("revision").getAsLong();
                } catch (Exception ignored) {
                }
            }
            List<PaTaskProjection> list = new ArrayList<>();
            if (obj.has("tasks") && obj.get("tasks").isJsonArray()) {
                JsonArray arr = obj.getAsJsonArray("tasks");
                for (JsonElement el : arr) {
                    if (el != null && el.isJsonObject()) {
                        PaTaskProjection item = PaTaskProjection.fromJson(el.getAsJsonObject());
                        if (item != null) {
                            list.add(item);
                        }
                    }
                }
            }
            return new PaTasksSnapshot(online, revision, list);
        }
    }

    public static final class PaPairedDevice {
        @NonNull public final String deviceId;
        @NonNull public final String label;
        @NonNull public final String boundAt;

        public PaPairedDevice(@NonNull String deviceId, @NonNull String label, @NonNull String boundAt) {
            this.deviceId = deviceId;
            this.label = label;
            this.boundAt = boundAt;
        }

        @Nullable
        public static PaPairedDevice fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String id = optString(obj, "deviceId");
            if (id.isEmpty()) return null;
            return new PaPairedDevice(id, optString(obj, "label"), optString(obj, "boundAt"));
        }
    }

    public static final class PaDeviceSession {
        @NonNull public final String deviceSession;
        @NonNull public final String expiresAt;
        public final long expiresAtMs;

        public PaDeviceSession(@NonNull String deviceSession, @NonNull String expiresAt, long expiresAtMs) {
            this.deviceSession = deviceSession;
            this.expiresAt = expiresAt;
            this.expiresAtMs = expiresAtMs;
        }

        public boolean isUsable(long nowMs) {
            if (deviceSession.isEmpty()) return false;
            if (expiresAtMs <= 0L) return true;
            // Refresh proactively 30 seconds before expiry
            return expiresAtMs - 30_000L > nowMs;
        }
    }

    public static final class PaApiException extends Exception {
        public final int httpStatus;
        @NonNull public final String errorCode;

        public PaApiException(int httpStatus, @Nullable String errorCode, @Nullable String userMessage) {
            super(userMessage == null || userMessage.trim().isEmpty()
                    ? mapErrorMessage(httpStatus, errorCode)
                    : userMessage.trim());
            this.httpStatus = httpStatus;
            this.errorCode = errorCode == null ? "" : errorCode.trim();
        }

        public boolean isLoginRequired() {
            return httpStatus == 401 && ERR_LOGIN_REQUIRED.equals(errorCode);
        }

        public boolean isDeviceSessionRequired() {
            return httpStatus == 401 && ERR_DEVICE_SESSION_REQUIRED.equals(errorCode);
        }

        public boolean isPcOffline() {
            return httpStatus == 503 && ERR_PC_OFFLINE.equals(errorCode);
        }
    }

    @NonNull
    public static String mapErrorMessage(int httpStatus, @Nullable String rawCode) {
        String code = rawCode == null ? "" : rawCode.trim();
        switch (code) {
            case ERR_LOGIN_REQUIRED:
                return "请先登录巡礼账号后再连接你的桌面 PA";
            case ERR_DEVICE_SESSION_REQUIRED:
                return "本机配对状态已失效或已被撤销，请重新配对";
            case ERR_PAIR_UNAVAILABLE:
                return "配对码无效、已过期或不属于当前账号，请在电脑端重新生成";
            case ERR_NOT_FOUND:
                return "当前账号暂未开通桌面 PA 联机或该任务已停止分享";
            case ERR_PC_OFFLINE:
                return "你的桌面 PA 当前离线，暂无法读取任务正文";
            case ERR_ALREADY_PAIRED:
                return "本机已配对过该桌面 PA，可直接同步或先撤销旧绑定";
            case ERR_DEVICE_LIMIT:
                return "已达到可配对设备上限，请先撤销不再使用的设备";
            case ERR_PAIR_LIMIT:
                return "配对操作过于频繁，请稍后再试";
            case ERR_INVALID_PAIR_REQUEST:
                return "配对码或设备名称格式不正确，请核对后重试";
            case ERR_INVALID_DEVICE_KEY:
            case ERR_INVALID_DEVICE_PROOF:
                return "本机安全校验未通过，请尝试重新配对";
            default:
                if (httpStatus == 401) return "身份状态已失效，请重新登录或重新配对";
                if (httpStatus == 404) return "桌面 PA 联机服务暂未就绪或当前账号尚未绑定";
                if (httpStatus == 429) return "请求过于频繁，请稍后再试";
                if (httpStatus == 503) return "你的桌面 PA 当前离线，请稍后再试";
                if (httpStatus >= 500) return "联机服务暂时繁忙，请稍后重试";
                return "连接桌面 PA 失败，请检查网络后重试";
        }
    }

    public static long parseIsoTimestampMs(@Nullable String iso) {
        if (iso == null || iso.trim().isEmpty()) return 0L;
        String trimmed = iso.trim();
        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX"
        };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat fmt = new SimpleDateFormat(pattern, Locale.US);
                fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date d = fmt.parse(trimmed);
                if (d != null) return d.getTime();
            } catch (Exception ignored) {
            }
        }
        return 0L;
    }

    @NonNull
    public static String formatDisplayTime(@Nullable String iso) {
        long ms = parseIsoTimestampMs(iso);
        if (ms <= 0L) return "";
        SimpleDateFormat localFmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        return localFmt.format(new Date(ms));
    }

    @NonNull
    public static String truncateUtf8Label(@Nullable String raw, int maxBytes) {
        String clean = raw == null ? "" : raw.trim();
        if (clean.isEmpty()) return "Android 设备";
        byte[] bytes = clean.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) return clean;
        StringBuilder sb = new StringBuilder();
        int used = 0;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            int charBytes = String.valueOf(c).getBytes(StandardCharsets.UTF_8).length;
            if (used + charBytes > maxBytes) break;
            sb.append(c);
            used += charBytes;
        }
        String res = sb.toString().trim();
        return res.isEmpty() ? "Android 设备" : res;
    }

    @NonNull
    static String optString(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return "";
        try {
            return obj.get(key).getAsString().trim();
        } catch (Exception ignored) {
            return "";
        }
    }
}
