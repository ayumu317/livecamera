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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Immutable wire models, 10-phase product mapping, mobile management state helpers, error
 * translation, and RFC 4648 base64url helpers for Personal Agent mobile bridge
 * (/api/app/agent/pa/v1).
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

    public static final String ACTION_KIND_ANSWER = "answer";
    public static final String ACTION_KIND_STOP = "stop";
    public static final String ACTION_KIND_APPROVE = "approve";
    public static final String ACTION_KIND_DISPATCH = "dispatch";

    public static final String DECISION_ACCEPT = "accept";
    public static final String DECISION_REJECT = "reject";

    public static final String ACTION_STATUS_WAITING_PC = "waiting_pc";
    public static final String ACTION_STATUS_REQUIRES_CONFIRMATION = "requires_confirmation";
    public static final String ACTION_STATUS_READY = "ready";
    public static final String ACTION_STATUS_APPLYING = "applying";
    public static final String ACTION_STATUS_APPLIED = "applied";
    public static final String ACTION_STATUS_NEEDS_REPLAN = "needs_replan";
    public static final String ACTION_STATUS_EXPIRED = "expired";
    public static final String ACTION_STATUS_REVOKED = "revoked";
    public static final String ACTION_STATUS_REJECTED = "rejected";

    public static final String ERR_LOGIN_REQUIRED = "LOGIN_REQUIRED";
    public static final String ERR_DEVICE_SESSION_REQUIRED = "DEVICE_SESSION_REQUIRED";
    public static final String ERR_PAIR_UNAVAILABLE = "PAIR_UNAVAILABLE";
    public static final String ERR_NOT_FOUND = "NOT_FOUND";
    public static final String ERR_PC_OFFLINE = "PC_OFFLINE";
    public static final String ERR_ALREADY_PAIRED = "ALREADY_PAIRED";
    public static final String ERR_DEVICE_LIMIT = "DEVICE_LIMIT";
    public static final String ERR_DEVICE_LIMIT_REACHED = "DEVICE_LIMIT_REACHED";
    public static final String ERR_PAIR_LIMIT = "PAIR_LIMIT";
    public static final String ERR_INVALID_PAIR_REQUEST = "INVALID_PAIR_REQUEST";
    public static final String ERR_INVALID_DEVICE_KEY = "INVALID_DEVICE_KEY";
    public static final String ERR_INVALID_DEVICE_PROOF = "INVALID_DEVICE_PROOF";

    public static final String ERR_PREVIEW_CHANGED = "PREVIEW_CHANGED";
    public static final String ERR_CONTROL_NOT_CURRENT = "CONTROL_NOT_CURRENT";
    public static final String ERR_PROJECT_SCOPE_CHANGED = "PROJECT_SCOPE_CHANGED";
    public static final String ERR_REQUEST_ID_CONFLICT = "REQUEST_ID_CONFLICT";
    public static final String ERR_PC_RECONFIRM_REQUIRED = "PC_RECONFIRM_REQUIRED";
    public static final String ERR_LOCAL_COMMIT_NOT_ALLOWED = "LOCAL_COMMIT_NOT_ALLOWED";
    public static final String ERR_ACTION_QUEUE_FULL = "ACTION_QUEUE_FULL";
    public static final String ERR_INVALID_ACTION = "INVALID_ACTION";
    public static final String ERR_INVALID_CONFIRMATION = "INVALID_CONFIRMATION";
    public static final String ERR_INSTALLATION_ALREADY_BOUND = "INSTALLATION_ALREADY_BOUND";
    public static final String ERR_INSTALLATION_ALREADY_CLAIMED = "INSTALLATION_ALREADY_CLAIMED";
    public static final String ERR_ENROLLMENT_TICKET_REQUIRED = "ENROLLMENT_TICKET_REQUIRED";
    public static final String ERR_ENROLLMENT_TICKET_INVALID = "ENROLLMENT_TICKET_INVALID";
    public static final String ERR_PROJECT_BRANCH_BUSY = "PROJECT_BRANCH_BUSY";
    public static final String ERR_BASELINE_CHANGED = "BASELINE_CHANGED";
    public static final String ERR_SOURCE_FILE_CHANGED = "SOURCE_FILE_CHANGED";
    public static final String ERR_PC_RECONNECTED = "PC_RECONNECTED";
    public static final String ERR_REQUEST_EXPIRED = "REQUEST_EXPIRED";
    public static final String ERR_DEVICE_REVOKED = "DEVICE_REVOKED";
    public static final String ERR_DESKTOP_REFUSED = "DESKTOP_REFUSED";

    private static final Pattern OLD_BASELINE_PATTERN =
            Pattern.compile("旧基线\\s+([a-f0-9]{40})");
    private static final Pattern SOURCE_HEAD_PATTERN =
            Pattern.compile("原仓\\s+HEAD\\s+([a-f0-9]{40})");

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

    public static final class EnrollmentTicket {
        @NonNull public final String ticket;
        @NonNull public final String expiresAt;
        public final long expiresAtMs;

        public EnrollmentTicket(@NonNull String ticket, @NonNull String expiresAt, long expiresAtMs) {
            this.ticket = ticket;
            this.expiresAt = expiresAt;
            this.expiresAtMs = expiresAtMs;
        }

        public boolean isExpired(long nowMs) {
            return expiresAtMs > 0L && expiresAtMs <= nowMs;
        }

        @Nullable
        public static EnrollmentTicket fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String ticket = optString(obj, "ticket");
            if (ticket.isEmpty()) return null;
            String expiresAt = optString(obj, "expiresAt");
            return new EnrollmentTicket(ticket, expiresAt, parseIsoTimestampMs(expiresAt));
        }
    }

    public static final class AuthorizedProject {
        @NonNull public final String id;
        @NonNull public final String label;
        @NonNull public final String profileHash;
        @NonNull public final String baseline;
        @NonNull public final String path;
        @NonNull public final String verify;
        public final boolean localCommit;

        public AuthorizedProject(
                @NonNull String id,
                @NonNull String label,
                @NonNull String profileHash,
                @NonNull String baseline,
                @NonNull String path,
                @NonNull String verify,
                boolean localCommit
        ) {
            this.id = id;
            this.label = label;
            this.profileHash = profileHash;
            this.baseline = baseline;
            this.path = path;
            this.verify = verify;
            this.localCommit = localCommit;
        }

        @NonNull
        public String shortBaseline() {
            return shortCommitHash(baseline);
        }

        @Nullable
        public static AuthorizedProject fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String id = optString(obj, "id");
            if (id.isEmpty()) return null;
            String label = optString(obj, "label");
            String profileHash = optString(obj, "profileHash");
            String baseline = optString(obj, "baseline");
            String path = optString(obj, "path");
            String verify = optString(obj, "verify");
            boolean localCommit = optBoolean(obj, "localCommit");
            return new AuthorizedProject(id, label, profileHash, baseline, path, verify, localCommit);
        }
    }

    public static final class ActionPreview {
        @NonNull public final String action;
        @NonNull public final String resource;
        @NonNull public final String command;
        @NonNull public final String impact;
        @Nullable public final String baseline;
        public final boolean localCommit;
        @Nullable public final String oldBaseline;
        @Nullable public final String newBaseline;

        public ActionPreview(
                @NonNull String action,
                @NonNull String resource,
                @NonNull String command,
                @NonNull String impact,
                @Nullable String baseline,
                boolean localCommit,
                @Nullable String oldBaseline,
                @Nullable String newBaseline
        ) {
            this.action = action;
            this.resource = resource;
            this.command = command;
            this.impact = impact;
            this.baseline = baseline;
            this.localCommit = localCommit;
            this.oldBaseline = oldBaseline;
            this.newBaseline = newBaseline;
        }

        @Nullable
        public static ActionPreview fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String action = optString(obj, "action");
            String resource = optString(obj, "resource");
            String command = optString(obj, "command");
            String impact = optString(obj, "impact");
            String baseline = optNullableString(obj, "baseline");
            boolean localCommit = optBoolean(obj, "localCommit");
            String oldBaseline = optNullableString(obj, "oldBaseline");
            String newBaseline = optNullableString(obj, "newBaseline");

            if (oldBaseline == null && !impact.isEmpty()) {
                Matcher oldMatcher = OLD_BASELINE_PATTERN.matcher(impact);
                if (oldMatcher.find()) {
                    oldBaseline = oldMatcher.group(1);
                }
            }
            if (newBaseline == null && !impact.isEmpty()) {
                Matcher headMatcher = SOURCE_HEAD_PATTERN.matcher(impact);
                if (headMatcher.find()) {
                    newBaseline = headMatcher.group(1);
                }
            }
            if (newBaseline == null && oldBaseline != null && baseline != null && !baseline.equals(oldBaseline)) {
                newBaseline = baseline;
            }
            if (action.isEmpty() && resource.isEmpty() && command.isEmpty() && impact.isEmpty()) {
                return null;
            }
            return new ActionPreview(action, resource, command, impact, baseline, localCommit, oldBaseline, newBaseline);
        }
    }

    public static final class TaskQuestion {
        @NonNull public final String questionId;
        @Nullable public final String key;
        @NonNull public final String text;

        public TaskQuestion(@NonNull String questionId, @Nullable String key, @NonNull String text) {
            this.questionId = questionId;
            this.key = key;
            this.text = text;
        }

        @Nullable
        public static TaskQuestion fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String qid = optString(obj, "id");
            if (qid.isEmpty()) qid = optString(obj, "questionId");
            if (qid.isEmpty()) return null;
            String key = optNullableString(obj, "key");
            String text = optString(obj, "text");
            return new TaskQuestion(qid, key, text);
        }
    }

    public static final class TaskApproval {
        @NonNull public final String approvalId;
        @NonNull public final String previewHash;
        @Nullable public final ActionPreview preview;

        public TaskApproval(
                @NonNull String approvalId,
                @NonNull String previewHash,
                @Nullable ActionPreview preview
        ) {
            this.approvalId = approvalId;
            this.previewHash = previewHash;
            this.preview = preview;
        }

        @Nullable
        public static TaskApproval fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String aid = optString(obj, "id");
            if (aid.isEmpty()) aid = optString(obj, "approvalId");
            if (aid.isEmpty()) return null;
            String hash = optString(obj, "hash");
            if (hash.isEmpty()) hash = optString(obj, "previewHash");
            ActionPreview preview = ActionPreview.fromJson(optObject(obj, "preview"));
            return new TaskApproval(aid, hash, preview);
        }
    }

    public static final class TaskControlItem {
        @NonNull public final String taskId;
        @NonNull public final String inputId;
        public final boolean stop;
        @Nullable public final TaskQuestion question;
        @Nullable public final TaskApproval approval;
        @NonNull public final List<TaskApproval> approvals;

        public TaskControlItem(
                @NonNull String taskId,
                @NonNull String inputId,
                boolean stop,
                @Nullable TaskQuestion question,
                @Nullable TaskApproval approval,
                @Nullable List<TaskApproval> approvals
        ) {
            this.taskId = taskId;
            this.inputId = inputId;
            this.stop = stop;
            this.question = question;
            List<TaskApproval> resolved = new ArrayList<>();
            if (approvals != null) {
                for (TaskApproval item : approvals) {
                    if (item != null) resolved.add(item);
                }
            }
            if (resolved.isEmpty() && approval != null) {
                resolved.add(approval);
            }
            this.approvals = Collections.unmodifiableList(resolved);
            this.approval = approval != null ? approval : (resolved.isEmpty() ? null : resolved.get(0));
        }

        public boolean hasInteractiveControl() {
            return stop || question != null || approval != null;
        }

        @Nullable
        public static TaskControlItem fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String taskId = optString(obj, "taskId");
            if (taskId.isEmpty()) return null;
            String inputId = optString(obj, "inputId");
            boolean stop = optBoolean(obj, "stop");
            TaskQuestion question = TaskQuestion.fromJson(optObject(obj, "question"));
            TaskApproval singleApproval = TaskApproval.fromJson(optObject(obj, "approval"));
            List<TaskApproval> approvalList = new ArrayList<>();
            if (obj.has("approvals") && obj.get("approvals").isJsonArray()) {
                JsonArray arr = obj.getAsJsonArray("approvals");
                for (JsonElement el : arr) {
                    if (el != null && el.isJsonObject()) {
                        TaskApproval parsed = TaskApproval.fromJson(el.getAsJsonObject());
                        if (parsed != null) approvalList.add(parsed);
                    }
                }
            }
            return new TaskControlItem(taskId, inputId, stop, question, singleApproval, approvalList);
        }
    }

    public static final class ActionReceipt {
        public final boolean ok;
        @NonNull public final String code;
        @Nullable public final String taskId;
        @Nullable public final String message;

        public ActionReceipt(
                boolean ok,
                @NonNull String code,
                @Nullable String taskId,
                @Nullable String message
        ) {
            this.ok = ok;
            this.code = code;
            this.taskId = taskId;
            this.message = message;
        }

        @NonNull
        public String displayMessage() {
            if (message != null && !message.isEmpty()) return message;
            switch (code) {
                case "DISPATCHED":
                    return "电脑端已接收派单并创建任务";
                case "ANSWERED":
                    return "已将回答提交给电脑端任务";
                case "STOPPED":
                    return "已通知电脑端停止该任务";
                case "APPROVED":
                    return "已批准该项额外核对";
                case "DECLINED":
                    return "已拒绝该项额外核对";
                default:
                    return ok ? "电脑端已应用该操作" : friendlyError(code, "电脑端未能应用该操作");
            }
        }

        @Nullable
        public static ActionReceipt fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            boolean ok = optBoolean(obj, "ok");
            String code = optString(obj, "code");
            String taskId = optNullableString(obj, "taskId");
            String message = optNullableString(obj, "message");
            if (code.isEmpty() && taskId == null && message == null && !obj.has("ok")) {
                return null;
            }
            return new ActionReceipt(ok, code, taskId, message);
        }
    }

    public static final class MobileActionRecord {
        @NonNull public final String requestId;
        @NonNull public final String kind;
        @NonNull public final String status;
        @NonNull public final String expiresAt;
        public final long expiresAtMs;
        @NonNull public final String createdAt;
        @NonNull public final String updatedAt;
        @Nullable public final ActionPreview preview;
        @Nullable public final String previewHash;
        @Nullable public final ActionReceipt receipt;
        @Nullable public final String reason;
        @Nullable public final String oldBaseline;
        @Nullable public final String newBaseline;
        @Nullable public final String baselineDiff;

        public MobileActionRecord(
                @NonNull String requestId,
                @NonNull String kind,
                @NonNull String status,
                @NonNull String expiresAt,
                long expiresAtMs,
                @NonNull String createdAt,
                @NonNull String updatedAt,
                @Nullable ActionPreview preview,
                @Nullable String previewHash,
                @Nullable ActionReceipt receipt,
                @Nullable String reason,
                @Nullable String oldBaseline,
                @Nullable String newBaseline,
                @Nullable String baselineDiff
        ) {
            this.requestId = requestId;
            this.kind = kind;
            this.status = status;
            this.expiresAt = expiresAt;
            this.expiresAtMs = expiresAtMs;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
            this.preview = preview;
            this.previewHash = previewHash;
            this.receipt = receipt;
            this.reason = reason;
            this.oldBaseline = oldBaseline;
            this.newBaseline = newBaseline;
            this.baselineDiff = baselineDiff;
        }

        public boolean isInProgress() {
            return isActionInProgress(status);
        }

        public boolean needsConfirmation() {
            return isActionNeedsConfirmation(status);
        }

        public boolean needsReplan() {
            return isActionNeedsReplan(status);
        }

        public boolean isTerminal() {
            return isActionTerminal(status);
        }

        @NonNull
        public String stageLabel() {
            return actionStageLabel(status);
        }

        @NonNull
        public PhaseTone stageTone() {
            return actionStageTone(status);
        }

        @NonNull
        public String friendlyReason() {
            if (reason == null || reason.isEmpty()) return "";
            return friendlyError(reason, "");
        }

        @Nullable
        public static MobileActionRecord fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String reqId = optString(obj, "id");
            if (reqId.isEmpty()) reqId = optString(obj, "requestId");
            if (reqId.isEmpty()) return null;
            String kind = optString(obj, "kind");
            String status = optString(obj, "status");
            String expiresAt = optString(obj, "expiresAt");
            String createdAt = optString(obj, "createdAt");
            String updatedAt = optString(obj, "updatedAt");
            ActionPreview preview = ActionPreview.fromJson(optObject(obj, "preview"));
            String previewHash = optNullableString(obj, "previewHash");
            ActionReceipt receipt = ActionReceipt.fromJson(optObject(obj, "result"));
            if (receipt == null) {
                receipt = ActionReceipt.fromJson(optObject(obj, "receipt"));
            }
            String reason = optNullableString(obj, "reason");
            String oldBaseline = optNullableString(obj, "oldBaseline");
            if (oldBaseline == null && preview != null) {
                oldBaseline = preview.oldBaseline;
            }
            String newBaseline = optNullableString(obj, "newBaseline");
            if (newBaseline == null && preview != null) {
                newBaseline = preview.newBaseline;
            }
            String baselineDiff = optNullableString(obj, "baselineDiff");
            if (baselineDiff == null && ACTION_STATUS_NEEDS_REPLAN.equals(status)
                    && preview != null && !preview.impact.isEmpty()) {
                baselineDiff = preview.impact;
            }
            return new MobileActionRecord(
                    reqId,
                    kind,
                    status,
                    expiresAt,
                    parseIsoTimestampMs(expiresAt),
                    createdAt,
                    updatedAt,
                    preview,
                    previewHash,
                    receipt,
                    reason,
                    oldBaseline,
                    newBaseline,
                    baselineDiff
            );
        }
    }

    public static final class ManagementSnapshot {
        public final boolean online;
        @NonNull public final List<AuthorizedProject> projects;
        @NonNull public final List<TaskControlItem> tasks;
        @NonNull public final List<MobileActionRecord> actions;
        @Nullable public final Long revision;
        @Nullable public final Long epoch;
        @NonNull public final String observedAt;

        public ManagementSnapshot(
                boolean online,
                @Nullable List<AuthorizedProject> projects,
                @Nullable List<TaskControlItem> tasks,
                @Nullable List<MobileActionRecord> actions,
                @Nullable Long revision,
                @Nullable Long epoch,
                @Nullable String observedAt
        ) {
            this.online = online;
            this.projects = projects == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(projects));
            this.tasks = tasks == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(tasks));
            this.actions = actions == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(actions));
            this.revision = revision;
            this.epoch = epoch;
            this.observedAt = observedAt == null ? "" : observedAt.trim();
        }

        @NonNull
        public static ManagementSnapshot offline() {
            return new ManagementSnapshot(
                    false,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyList(),
                    null,
                    null,
                    ""
            );
        }

        @Nullable
        public TaskControlItem findTaskControl(@Nullable String taskId) {
            if (taskId == null || taskId.isEmpty()) return null;
            for (TaskControlItem item : tasks) {
                if (taskId.equals(item.taskId)) return item;
            }
            return null;
        }

        @Nullable
        public AuthorizedProject findProject(@Nullable String projectId) {
            if (projectId == null || projectId.isEmpty()) return null;
            for (AuthorizedProject item : projects) {
                if (projectId.equals(item.id)) return item;
            }
            return null;
        }

        @Nullable
        public MobileActionRecord findAction(@Nullable String requestId) {
            if (requestId == null || requestId.isEmpty()) return null;
            for (MobileActionRecord item : actions) {
                if (requestId.equals(item.requestId)) return item;
            }
            return null;
        }

        public boolean hasActiveActions() {
            for (MobileActionRecord action : actions) {
                if (action.isInProgress()) return true;
            }
            return false;
        }

        @NonNull
        public static ManagementSnapshot fromJson(@NonNull JsonObject obj) {
            boolean online = optBoolean(obj, "online");
            List<AuthorizedProject> projectList = new ArrayList<>();
            if (obj.has("projects") && obj.get("projects").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("projects")) {
                    if (el != null && el.isJsonObject()) {
                        AuthorizedProject item = AuthorizedProject.fromJson(el.getAsJsonObject());
                        if (item != null) projectList.add(item);
                    }
                }
            }
            List<TaskControlItem> taskList = new ArrayList<>();
            if (obj.has("tasks") && obj.get("tasks").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("tasks")) {
                    if (el != null && el.isJsonObject()) {
                        TaskControlItem item = TaskControlItem.fromJson(el.getAsJsonObject());
                        if (item != null) taskList.add(item);
                    }
                }
            }
            List<MobileActionRecord> actionList = new ArrayList<>();
            if (obj.has("actions") && obj.get("actions").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("actions")) {
                    if (el != null && el.isJsonObject()) {
                        MobileActionRecord item = MobileActionRecord.fromJson(el.getAsJsonObject());
                        if (item != null) actionList.add(item);
                    }
                }
            }
            Long revision = optNullableLong(obj, "revision");
            Long epoch = optNullableLong(obj, "epoch");
            String observedAt = optString(obj, "observedAt");
            return new ManagementSnapshot(online, projectList, taskList, actionList, revision, epoch, observedAt);
        }
    }

    @NonNull
    public static String actionStageLabel(@Nullable String rawStatus) {
        String status = rawStatus == null ? "" : rawStatus.trim();
        switch (status) {
            case ACTION_STATUS_WAITING_PC:
                return "等待电脑";
            case ACTION_STATUS_REQUIRES_CONFIRMATION:
                return "请重新确认";
            case ACTION_STATUS_READY:
            case ACTION_STATUS_APPLYING:
                return "电脑处理中";
            case ACTION_STATUS_APPLIED:
                return "已经应用";
            case ACTION_STATUS_NEEDS_REPLAN:
                return "项目基线已变化，请重选范围";
            case ACTION_STATUS_EXPIRED:
                return "已过期";
            case ACTION_STATUS_REVOKED:
                return "设备授权已撤销";
            case ACTION_STATUS_REJECTED:
                return "已拒绝";
            default:
                return "状态同步中";
        }
    }

    @NonNull
    public static PhaseTone actionStageTone(@Nullable String rawStatus) {
        String status = rawStatus == null ? "" : rawStatus.trim();
        switch (status) {
            case ACTION_STATUS_WAITING_PC:
            case ACTION_STATUS_REQUIRES_CONFIRMATION:
                return PhaseTone.WAITING;
            case ACTION_STATUS_READY:
            case ACTION_STATUS_APPLYING:
                return PhaseTone.ACTIVE;
            case ACTION_STATUS_APPLIED:
                return PhaseTone.SUCCESS;
            case ACTION_STATUS_NEEDS_REPLAN:
            case ACTION_STATUS_REVOKED:
            case ACTION_STATUS_REJECTED:
                return PhaseTone.DANGER;
            case ACTION_STATUS_EXPIRED:
            default:
                return PhaseTone.NEUTRAL;
        }
    }

    public static boolean isActionInProgress(@Nullable String rawStatus) {
        String status = rawStatus == null ? "" : rawStatus.trim();
        return ACTION_STATUS_WAITING_PC.equals(status)
                || ACTION_STATUS_READY.equals(status)
                || ACTION_STATUS_APPLYING.equals(status)
                || "pending".equals(status);
    }

    public static boolean isActionNeedsConfirmation(@Nullable String rawStatus) {
        String status = rawStatus == null ? "" : rawStatus.trim();
        return ACTION_STATUS_REQUIRES_CONFIRMATION.equals(status);
    }

    public static boolean isActionNeedsReplan(@Nullable String rawStatus) {
        String status = rawStatus == null ? "" : rawStatus.trim();
        return ACTION_STATUS_NEEDS_REPLAN.equals(status);
    }

    public static boolean isActionTerminal(@Nullable String rawStatus) {
        String status = rawStatus == null ? "" : rawStatus.trim();
        return ACTION_STATUS_APPLIED.equals(status)
                || ACTION_STATUS_NEEDS_REPLAN.equals(status)
                || ACTION_STATUS_EXPIRED.equals(status)
                || ACTION_STATUS_REVOKED.equals(status)
                || ACTION_STATUS_REJECTED.equals(status);
    }

    @NonNull
    public static String shortCommitHash(@Nullable String rawHash) {
        if (rawHash == null) return "";
        String trimmed = rawHash.trim();
        return trimmed.length() > 8 ? trimmed.substring(0, 8) : trimmed;
    }

    public static final class PaApiException extends Exception {
        public final int httpStatus;
        @NonNull public final String errorCode;
        @NonNull public final String userMessage;

        public PaApiException(int httpStatus, @Nullable String errorCode, @Nullable String userMessage) {
            this(httpStatus, errorCode, resolveExceptionMessage(httpStatus, errorCode, userMessage), true);
        }

        private PaApiException(int httpStatus, @Nullable String errorCode, @NonNull String resolvedMessage, boolean ignored) {
            super(resolvedMessage);
            this.httpStatus = httpStatus;
            this.errorCode = errorCode == null ? "" : errorCode.trim();
            this.userMessage = resolvedMessage;
        }

        @NonNull
        private static String resolveExceptionMessage(
                int httpStatus,
                @Nullable String errorCode,
                @Nullable String userMessage
        ) {
            return userMessage == null || userMessage.trim().isEmpty()
                    ? mapErrorMessage(httpStatus, errorCode)
                    : userMessage.trim();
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

        public boolean isConflict() {
            return httpStatus == 409;
        }

        public boolean isPreviewChanged() {
            return ERR_PREVIEW_CHANGED.equals(errorCode);
        }

        public boolean isControlNotCurrent() {
            return ERR_CONTROL_NOT_CURRENT.equals(errorCode);
        }

        public boolean isProjectScopeChanged() {
            return ERR_PROJECT_SCOPE_CHANGED.equals(errorCode);
        }

        public boolean isRequestIdConflict() {
            return ERR_REQUEST_ID_CONFLICT.equals(errorCode);
        }

        public boolean isInstallationAlreadyBound() {
            return ERR_INSTALLATION_ALREADY_BOUND.equals(errorCode);
        }
    }

    @NonNull
    public static String friendlyError(@Nullable String rawCode, @Nullable String fallback) {
        String mapped = mapKnownErrorCode(rawCode);
        if (mapped != null) return mapped;
        if (fallback != null && !fallback.trim().isEmpty()) {
            return fallback.trim();
        }
        return "操作未能完成，请稍后重试";
    }

    @Nullable
    private static String mapKnownErrorCode(@Nullable String rawCode) {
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
            case ERR_DEVICE_LIMIT_REACHED:
                return "已达到可配对设备上限，请先撤销不再使用的设备";
            case ERR_PAIR_LIMIT:
                return "配对操作过于频繁，请稍后再试";
            case ERR_INVALID_PAIR_REQUEST:
                return "配对码或设备名称格式不正确，请核对后重试";
            case ERR_INVALID_DEVICE_KEY:
            case ERR_INVALID_DEVICE_PROOF:
                return "本机安全校验未通过，请尝试重新配对";
            case ERR_PREVIEW_CHANGED:
                return "电脑端操作预览已变化，请刷新后重新核对并确认";
            case ERR_CONTROL_NOT_CURRENT:
                return "该任务控制项已过期或任务状态已变化，请刷新后重试";
            case ERR_PROJECT_SCOPE_CHANGED:
                return "项目授权范围或基线已变化，请在电脑端核对后重选范围";
            case ERR_REQUEST_ID_CONFLICT:
                return "本次操作编号与历史记录冲突，请重新发起操作";
            case ERR_PC_RECONFIRM_REQUIRED:
                return "电脑端连接已重新建立，请等待最新预览后再次确认";
            case ERR_LOCAL_COMMIT_NOT_ALLOWED:
                return "该项目未开启本地提交授权，请取消勾选后再试";
            case ERR_ACTION_QUEUE_FULL:
                return "当前排队操作过多，请等待部分操作完成后再试";
            case ERR_INVALID_ACTION:
                return "操作内容不完整或格式不符合要求，请检查后重试";
            case ERR_INVALID_CONFIRMATION:
                return "确认信息无效，请刷新最新预览后重试";
            case ERR_INSTALLATION_ALREADY_BOUND:
                return "当前账号已关联过电脑端，请直接在电脑端生成配对码添加设备";
            case ERR_INSTALLATION_ALREADY_CLAIMED:
                return "该电脑端正在被其他账号登记，请稍后再试";
            case ERR_ENROLLMENT_TICKET_REQUIRED:
            case ERR_ENROLLMENT_TICKET_INVALID:
                return "登记票据无效或已过期，请在手机端重新生成登记票据";
            case ERR_PROJECT_BRANCH_BUSY:
                return "该项目隔离分支已有进行中的任务，请等待完成后再派单";
            case ERR_BASELINE_CHANGED:
                return "项目基线已变化，请回电脑端核对后重新选择范围";
            case ERR_SOURCE_FILE_CHANGED:
                return "目标文件已在电脑端发生改动，请核对后重新派单";
            case ERR_PC_RECONNECTED:
                return "电脑端已重新连接，本次操作已重置，请等待最新预览";
            case ERR_REQUEST_EXPIRED:
                return "该操作等待超时已过期，请重新发起";
            case ERR_DEVICE_REVOKED:
                return "设备授权已被撤销，请重新配对后再操作";
            case ERR_DESKTOP_REFUSED:
                return "电脑端未能接受该操作，请回电脑查看任务状态";
            default:
                return null;
        }
    }

    @NonNull
    public static String mapErrorMessage(int httpStatus, @Nullable String rawCode) {
        String mapped = mapKnownErrorCode(rawCode);
        if (mapped != null) return mapped;
        if (httpStatus == 401) return "身份状态已失效，请重新登录或重新配对";
        if (httpStatus == 404) return "桌面 PA 联机服务暂未就绪或当前账号尚未绑定";
        if (httpStatus == 409) return "当前操作状态已变化，请刷新后重试";
        if (httpStatus == 429) return "请求过于频繁，请稍后再试";
        if (httpStatus == 503) return "你的桌面 PA 当前离线，请稍后再试";
        if (httpStatus >= 500) return "联机服务暂时繁忙，请稍后重试";
        return "连接桌面 PA 失败，请检查网络后重试";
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

    @Nullable
    static String optNullableString(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return null;
        try {
            String value = obj.get(key).getAsString().trim();
            return value.isEmpty() ? null : value;
        } catch (Exception ignored) {
            return null;
        }
    }

    static boolean optBoolean(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return false;
        try {
            return obj.get(key).getAsBoolean();
        } catch (Exception ignored) {
            return false;
        }
    }

    @Nullable
    static Long optNullableLong(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return null;
        try {
            return obj.get(key).getAsLong();
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    static JsonObject optObject(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull() || !obj.get(key).isJsonObject()) return null;
        return obj.getAsJsonObject(key);
    }
}
