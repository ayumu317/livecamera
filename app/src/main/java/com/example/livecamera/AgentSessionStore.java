package com.example.livecamera;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;

/**
 * Account-isolated local persistence store for AI Agent conversation sessions and custom projects.
 *
 * <p>Each account maps to an isolated JSON file under {@code filesDir/agent_sessions/} named
 * {@code sessions_<sha256HexPrefix(normalizedUserId, 16)>.json}. Auth credentials and secrets
 * are never written by this store.
 */
public final class AgentSessionStore {

    public static final String STORAGE_SUBDIR = "agent_sessions";
    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_SESSIONS_PER_ACCOUNT = 60;
    public static final int MAX_PROJECT_NAME_LENGTH = 24;
    public static final int MAX_SESSION_TITLE_LENGTH = 40;
    public static final int MAX_AUTO_TITLE_LENGTH = 24;
    public static final int MAX_PREVIEW_LENGTH = 80;
    public static final String DEFAULT_SESSION_TITLE = "新对话";
    public static final String DEFAULT_PROJECT_NAME = "未命名项目";

    public static final List<String> PROJECT_COLOR_PALETTE = Collections.unmodifiableList(Arrays.asList(
            "#4666F6",
            "#059669",
            "#D97706",
            "#DB2777",
            "#7C3AED",
            "#0284C7"
    ));

    private static final Gson GSON = new Gson();
    private static final Comparator<SavedSession> SESSION_SORT_ORDER = (a, b) -> {
        if (a.pinned != b.pinned) {
            return a.pinned ? -1 : 1;
        }
        int cmpUpdated = b.updatedAtIso.compareTo(a.updatedAtIso);
        if (cmpUpdated != 0) {
            return cmpUpdated;
        }
        int cmpCreated = b.createdAtIso.compareTo(a.createdAtIso);
        if (cmpCreated != 0) {
            return cmpCreated;
        }
        return a.sessionId.compareTo(b.sessionId);
    };

    private final File storageDir;
    private final Object ioLock = new Object();

    public AgentSessionStore(@NonNull Context context) {
        this(new File(context.getApplicationContext().getFilesDir(), STORAGE_SUBDIR));
    }

    public AgentSessionStore(@NonNull File storageDir) {
        this.storageDir = storageDir;
    }

    public static final class AgentProject {
        @NonNull public final String id;
        @NonNull public final String name;
        @NonNull public final String colorHex;
        @NonNull public final String createdAtIso;
        @NonNull public final String updatedAtIso;

        public AgentProject(
                @NonNull String id,
                @NonNull String name,
                @Nullable String colorHex,
                @Nullable String createdAtIso,
                @Nullable String updatedAtIso
        ) {
            String now = nowIsoUtc();
            this.id = safeText(id);
            this.name = normalizeProjectName(name);
            this.colorHex = normalizeColorHex(colorHex, 0);
            String created = safeText(createdAtIso);
            String updated = safeText(updatedAtIso);
            this.createdAtIso = created.isEmpty() ? now : created;
            this.updatedAtIso = updated.isEmpty() ? this.createdAtIso : updated;
        }

        @NonNull
        public AgentProject withName(@NonNull String newName) {
            return new AgentProject(id, newName, colorHex, createdAtIso, nowIsoUtc());
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("id", id);
            obj.addProperty("name", name);
            obj.addProperty("color_hex", colorHex);
            obj.addProperty("created_at", createdAtIso);
            obj.addProperty("updated_at", updatedAtIso);
            return obj;
        }

        @Nullable
        public static AgentProject fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String id = TourAgentModels.optString(obj, "id");
            String name = TourAgentModels.optString(obj, "name");
            if (id.isEmpty() || name.isEmpty()) return null;
            return new AgentProject(
                    id,
                    name,
                    TourAgentModels.optString(obj, "color_hex"),
                    TourAgentModels.optString(obj, "created_at"),
                    TourAgentModels.optString(obj, "updated_at")
            );
        }
    }

    public static final class SavedSession {
        @NonNull public final String sessionId;
        @NonNull public final String title;
        @NonNull public final String projectId;
        @NonNull public final String previewText;
        public final boolean pinned;
        @NonNull public final String createdAtIso;
        @NonNull public final String updatedAtIso;
        @NonNull public final String compressedSummary;
        public final int foldedTurnCount;
        public final int compressionCount;
        @NonNull public final TourAgentModels.AgentContextSnapshot contextSnapshot;
        @NonNull public final List<TourAgentModels.AgentChatMessage> messages;

        public SavedSession(
                @Nullable String sessionId,
                @Nullable String title,
                @Nullable String projectId,
                @Nullable String previewText,
                boolean pinned,
                @Nullable String createdAtIso,
                @Nullable String updatedAtIso,
                @Nullable String compressedSummary,
                int foldedTurnCount,
                int compressionCount,
                @Nullable TourAgentModels.AgentContextSnapshot contextSnapshot,
                @Nullable List<TourAgentModels.AgentChatMessage> messages
        ) {
            String now = nowIsoUtc();
            TourAgentModels.AgentContextSnapshot safeCtx =
                    contextSnapshot == null ? TourAgentModels.AgentContextSnapshot.empty() : contextSnapshot;
            List<TourAgentModels.AgentChatMessage> safeMessages = new ArrayList<>();
            if (messages != null) {
                for (TourAgentModels.AgentChatMessage msg : messages) {
                    if (msg != null) safeMessages.add(msg);
                }
            }
            String cleanId = safeText(sessionId);
            this.sessionId = cleanId.isEmpty() ? generateId("sess_") : cleanId;
            String cleanTitle = normalizeSessionTitle(title);
            this.title = cleanTitle.isEmpty() ? deriveAutoTitle(safeCtx, safeMessages) : cleanTitle;
            this.projectId = safeText(projectId);
            String cleanPreview = truncateText(collapseWhitespace(safeText(previewText)), MAX_PREVIEW_LENGTH);
            this.previewText = cleanPreview.isEmpty() ? derivePreviewText(safeMessages) : cleanPreview;
            this.pinned = pinned;
            String created = safeText(createdAtIso);
            String updated = safeText(updatedAtIso);
            this.createdAtIso = created.isEmpty() ? now : created;
            this.updatedAtIso = updated.isEmpty() ? this.createdAtIso : updated;
            this.compressedSummary = safeText(compressedSummary);
            this.foldedTurnCount = Math.max(0, foldedTurnCount);
            this.compressionCount = Math.max(0, compressionCount);
            this.contextSnapshot = safeCtx;
            this.messages = Collections.unmodifiableList(safeMessages);
        }

        @NonNull
        public SavedSession withTitle(@Nullable String newTitle) {
            String clean = normalizeSessionTitle(newTitle);
            return new SavedSession(
                    sessionId,
                    clean.isEmpty() ? title : clean,
                    projectId,
                    previewText,
                    pinned,
                    createdAtIso,
                    updatedAtIso,
                    compressedSummary,
                    foldedTurnCount,
                    compressionCount,
                    contextSnapshot,
                    messages
            );
        }

        @NonNull
        public SavedSession withProjectId(@Nullable String newProjectId) {
            return new SavedSession(
                    sessionId,
                    title,
                    safeText(newProjectId),
                    previewText,
                    pinned,
                    createdAtIso,
                    updatedAtIso,
                    compressedSummary,
                    foldedTurnCount,
                    compressionCount,
                    contextSnapshot,
                    messages
            );
        }

        @NonNull
        public SavedSession withPinned(boolean newPinned) {
            return new SavedSession(
                    sessionId,
                    title,
                    projectId,
                    previewText,
                    newPinned,
                    createdAtIso,
                    updatedAtIso,
                    compressedSummary,
                    foldedTurnCount,
                    compressionCount,
                    contextSnapshot,
                    messages
            );
        }

        @NonNull
        public JsonObject toJsonObject() {
            JsonObject obj = new JsonObject();
            obj.addProperty("session_id", sessionId);
            obj.addProperty("title", title);
            if (!projectId.isEmpty()) obj.addProperty("project_id", projectId);
            if (!previewText.isEmpty()) obj.addProperty("preview_text", previewText);
            if (pinned) obj.addProperty("pinned", true);
            obj.addProperty("created_at", createdAtIso);
            obj.addProperty("updated_at", updatedAtIso);
            if (!compressedSummary.isEmpty()) obj.addProperty("compressed_summary", compressedSummary);
            if (foldedTurnCount > 0) obj.addProperty("folded_turn_count", foldedTurnCount);
            if (compressionCount > 0) obj.addProperty("compression_count", compressionCount);
            obj.add("context_snapshot", contextSnapshot.toJsonObject());
            if (!messages.isEmpty()) {
                JsonArray arr = new JsonArray();
                for (TourAgentModels.AgentChatMessage msg : messages) {
                    if (msg != null) {
                        JsonObject entry = msg.toJsonObject();
                        if (!msg.localBadge.isEmpty()) entry.addProperty("local_badge", msg.localBadge);
                        arr.add(entry);
                    }
                }
                obj.add("messages", arr);
            }
            return obj;
        }

        @Nullable
        public static SavedSession fromJson(@Nullable JsonObject obj) {
            if (obj == null) return null;
            String sessionId = TourAgentModels.optString(obj, "session_id");
            if (sessionId.isEmpty()) return null;
            TourAgentModels.AgentContextSnapshot snapshot = TourAgentModels.AgentContextSnapshot.empty();
            if (obj.has("context_snapshot") && obj.get("context_snapshot").isJsonObject()) {
                snapshot = TourAgentModels.AgentContextSnapshot.fromJsonObject(obj.getAsJsonObject("context_snapshot"));
            }
            List<TourAgentModels.AgentChatMessage> msgs = new ArrayList<>();
            if (obj.has("messages") && obj.get("messages").isJsonArray()) {
                for (JsonElement el : obj.getAsJsonArray("messages")) {
                    if (el.isJsonObject()) {
                        TourAgentModels.AgentChatMessage parsed =
                                TourAgentModels.AgentChatMessage.fromJson(el.getAsJsonObject());
                        if (parsed != null) msgs.add(new TourAgentModels.AgentChatMessage(parsed.fromUser,
                                parsed.text, parsed.cards, parsed.mode, TourAgentModels.optString(el.getAsJsonObject(), "local_badge")));
                    }
                }
            }
            Integer folded = TourAgentModels.optInt(obj, "folded_turn_count");
            Integer compressions = TourAgentModels.optInt(obj, "compression_count");
            return new SavedSession(
                    sessionId,
                    TourAgentModels.optString(obj, "title"),
                    TourAgentModels.optString(obj, "project_id"),
                    TourAgentModels.optString(obj, "preview_text"),
                    TourAgentModels.optBoolean(obj, "pinned"),
                    TourAgentModels.optString(obj, "created_at"),
                    TourAgentModels.optString(obj, "updated_at"),
                    TourAgentModels.optString(obj, "compressed_summary"),
                    folded == null ? 0 : folded,
                    compressions == null ? 0 : compressions,
                    snapshot,
                    msgs
            );
        }
    }

    // ---- Projects CRUD ----

    @NonNull
    public List<AgentProject> listProjects(@Nullable String appUserId) {
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            return Collections.unmodifiableList(new ArrayList<>(data.projects));
        }
    }

    @NonNull
    public AgentProject createProject(
            @Nullable String appUserId,
            @NonNull String name,
            @Nullable String colorHex
    ) {
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            String cleanName = normalizeProjectName(name);
            for (AgentProject existing : data.projects) {
                if (existing.name.equalsIgnoreCase(cleanName)) {
                    return existing;
                }
            }
            String resolvedColor = normalizeColorHex(colorHex, data.projects.size());
            String now = nowIsoUtc();
            AgentProject created = new AgentProject(generateId("proj_"), cleanName, resolvedColor, now, now);
            data.projects.add(created);
            writeAccountData(appUserId, data);
            return created;
        }
    }

    public boolean renameProject(
            @Nullable String appUserId,
            @NonNull String projectId,
            @NonNull String newName
    ) {
        String cleanId = safeText(projectId);
        String cleanName = truncateText(collapseWhitespace(safeText(newName)), MAX_PROJECT_NAME_LENGTH);
        if (cleanId.isEmpty() || cleanName.isEmpty()) return false;
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            int targetIdx = -1;
            for (int i = 0; i < data.projects.size(); i++) {
                AgentProject p = data.projects.get(i);
                if (p.id.equals(cleanId)) {
                    targetIdx = i;
                } else if (p.name.equalsIgnoreCase(cleanName)) {
                    return false;
                }
            }
            if (targetIdx < 0) return false;
            data.projects.set(targetIdx, data.projects.get(targetIdx).withName(cleanName));
            writeAccountData(appUserId, data);
            return true;
        }
    }

    public boolean deleteProject(@Nullable String appUserId, @NonNull String projectId) {
        String cleanId = safeText(projectId);
        if (cleanId.isEmpty()) return false;
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            boolean removed = false;
            for (int i = data.projects.size() - 1; i >= 0; i--) {
                if (data.projects.get(i).id.equals(cleanId)) {
                    data.projects.remove(i);
                    removed = true;
                }
            }
            if (!removed) return false;
            // Move all sessions belonging to the deleted project back to unassigned ("") without deleting them.
            for (int i = 0; i < data.sessions.size(); i++) {
                SavedSession session = data.sessions.get(i);
                if (cleanId.equals(session.projectId)) {
                    data.sessions.set(i, session.withProjectId(""));
                }
            }
            writeAccountData(appUserId, data);
            return true;
        }
    }

    @Nullable
    public AgentProject findProject(@Nullable String appUserId, @Nullable String projectId) {
        String cleanId = safeText(projectId);
        if (cleanId.isEmpty()) return null;
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            for (AgentProject p : data.projects) {
                if (p.id.equals(cleanId)) return p;
            }
            return null;
        }
    }

    // ---- Sessions CRUD ----

    @NonNull
    public List<SavedSession> listSessions(@Nullable String appUserId) {
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            List<SavedSession> sorted = new ArrayList<>(data.sessions);
            Collections.sort(sorted, SESSION_SORT_ORDER);
            return Collections.unmodifiableList(sorted);
        }
    }

    @NonNull
    public List<SavedSession> filterSessions(
            @Nullable String appUserId,
            @Nullable String projectFilter,
            @Nullable String query
    ) {
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            Map<String, String> projectNameById = new HashMap<>();
            for (AgentProject p : data.projects) {
                projectNameById.put(p.id, p.name);
            }
            List<SavedSession> sorted = new ArrayList<>(data.sessions);
            Collections.sort(sorted, SESSION_SORT_ORDER);

            String normQuery = safeText(query).toLowerCase(Locale.ROOT);
            List<SavedSession> result = new ArrayList<>();
            for (SavedSession s : sorted) {
                if (projectFilter != null) {
                    String trimmedFilter = projectFilter.trim();
                    if (trimmedFilter.isEmpty()) {
                        if (!s.projectId.isEmpty()) continue;
                    } else {
                        if (!trimmedFilter.equals(s.projectId)) continue;
                    }
                }
                if (!normQuery.isEmpty() && !matchesQuery(s, projectNameById.get(s.projectId), normQuery)) {
                    continue;
                }
                result.add(s);
            }
            return Collections.unmodifiableList(result);
        }
    }

    @Nullable
    public SavedSession getSession(@Nullable String appUserId, @NonNull String sessionId) {
        String cleanId = safeText(sessionId);
        if (cleanId.isEmpty()) return null;
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            for (SavedSession s : data.sessions) {
                if (s.sessionId.equals(cleanId)) return s;
            }
            return null;
        }
    }

    @NonNull
    public SavedSession saveOrUpdateSession(
            @Nullable String appUserId,
            @NonNull SavedSession session
    ) {
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            int existingIdx = -1;
            for (int i = 0; i < data.sessions.size(); i++) {
                if (data.sessions.get(i).sessionId.equals(session.sessionId)) {
                    existingIdx = i;
                    break;
                }
            }
            if (existingIdx >= 0) {
                data.sessions.set(existingIdx, session);
            } else {
                data.sessions.add(session);
            }
            Collections.sort(data.sessions, SESSION_SORT_ORDER);
            while (data.sessions.size() > MAX_SESSIONS_PER_ACCOUNT) {
                data.sessions.remove(data.sessions.size() - 1);
            }
            writeAccountData(appUserId, data);
            return session;
        }
    }

    public boolean assignSessionToProject(
            @Nullable String appUserId,
            @NonNull String sessionId,
            @Nullable String projectId
    ) {
        String cleanSessionId = safeText(sessionId);
        if (cleanSessionId.isEmpty()) return false;
        String cleanProjectId = safeText(projectId);
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            if (!cleanProjectId.isEmpty()) {
                boolean exists = false;
                for (AgentProject p : data.projects) {
                    if (p.id.equals(cleanProjectId)) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) return false;
            }
            for (int i = 0; i < data.sessions.size(); i++) {
                SavedSession existing = data.sessions.get(i);
                if (existing.sessionId.equals(cleanSessionId)) {
                    data.sessions.set(i, existing.withProjectId(cleanProjectId));
                    writeAccountData(appUserId, data);
                    return true;
                }
            }
            return false;
        }
    }

    public boolean renameSession(
            @Nullable String appUserId,
            @NonNull String sessionId,
            @NonNull String newTitle
    ) {
        String cleanSessionId = safeText(sessionId);
        String cleanTitle = normalizeSessionTitle(newTitle);
        if (cleanSessionId.isEmpty() || cleanTitle.isEmpty()) return false;
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            for (int i = 0; i < data.sessions.size(); i++) {
                SavedSession existing = data.sessions.get(i);
                if (existing.sessionId.equals(cleanSessionId)) {
                    data.sessions.set(i, existing.withTitle(cleanTitle));
                    writeAccountData(appUserId, data);
                    return true;
                }
            }
            return false;
        }
    }

    public boolean toggleSessionPinned(
            @Nullable String appUserId,
            @NonNull String sessionId
    ) {
        String cleanSessionId = safeText(sessionId);
        if (cleanSessionId.isEmpty()) return false;
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            for (int i = 0; i < data.sessions.size(); i++) {
                SavedSession existing = data.sessions.get(i);
                if (existing.sessionId.equals(cleanSessionId)) {
                    data.sessions.set(i, existing.withPinned(!existing.pinned));
                    writeAccountData(appUserId, data);
                    return true;
                }
            }
            return false;
        }
    }

    public boolean deleteSession(@Nullable String appUserId, @NonNull String sessionId) {
        String cleanSessionId = safeText(sessionId);
        if (cleanSessionId.isEmpty()) return false;
        synchronized (ioLock) {
            AccountData data = readAccountData(appUserId);
            boolean removed = false;
            for (int i = data.sessions.size() - 1; i >= 0; i--) {
                if (data.sessions.get(i).sessionId.equals(cleanSessionId)) {
                    data.sessions.remove(i);
                    removed = true;
                }
            }
            if (!removed) return false;
            writeAccountData(appUserId, data);
            return true;
        }
    }

    @NonNull
    public static String deriveAutoTitle(
            @Nullable TourAgentModels.AgentContextSnapshot ctx,
            @NonNull List<TourAgentModels.AgentChatMessage> messages
    ) {
        for (TourAgentModels.AgentChatMessage msg : messages) {
            if (msg != null && msg.fromUser) {
                String candidate = stripTrailingPunctuation(collapseWhitespace(safeText(msg.text)));
                if (!candidate.isEmpty()) {
                    return truncateWithEllipsis(candidate, MAX_AUTO_TITLE_LENGTH);
                }
            }
        }
        if (ctx != null) {
            if (!ctx.animeName.isEmpty() && !ctx.locationName.isEmpty()) {
                return truncateWithEllipsis("《" + ctx.animeName + "》" + ctx.locationName, MAX_AUTO_TITLE_LENGTH);
            }
            if (!ctx.animeName.isEmpty()) {
                return truncateWithEllipsis("《" + ctx.animeName + "》巡礼对话", MAX_AUTO_TITLE_LENGTH);
            }
            if (!ctx.locationName.isEmpty()) {
                return truncateWithEllipsis(ctx.locationName + " 巡礼", MAX_AUTO_TITLE_LENGTH);
            }
            if (!ctx.travelPlanTitle.isEmpty()) {
                return truncateWithEllipsis(ctx.travelPlanTitle, MAX_AUTO_TITLE_LENGTH);
            }
        }
        for (TourAgentModels.AgentChatMessage msg : messages) {
            if (msg != null) {
                String candidate = stripTrailingPunctuation(collapseWhitespace(safeText(msg.text)));
                if (!candidate.isEmpty()) {
                    return truncateWithEllipsis(candidate, MAX_AUTO_TITLE_LENGTH);
                }
            }
        }
        return DEFAULT_SESSION_TITLE;
    }

    // ---- Internal Storage Helpers ----

    @NonNull
    File resolveAccountFile(@Nullable String appUserId) {
        String normalizedUserId = safeText(appUserId);
        if (normalizedUserId.isEmpty()) {
            normalizedUserId = TourAuthSession.LOCAL_APP_USER_ID;
        }
        String hashPrefix = PaDeviceKeyStore.sha256HexPrefix(normalizedUserId, 16);
        return new File(storageDir, "sessions_" + hashPrefix + ".json");
    }

    @NonNull
    private AccountData readAccountData(@Nullable String appUserId) {
        File file = resolveAccountFile(appUserId);
        if (!file.isFile()) {
            return new AccountData();
        }
        String raw = readUtf8File(file);
        if (raw.isEmpty()) {
            return new AccountData();
        }
        AccountData data = new AccountData();
        try {
            JsonElement el = JsonParser.parseString(raw);
            if (!el.isJsonObject()) return data;
            JsonObject root = el.getAsJsonObject();
            if (root.has("projects") && root.get("projects").isJsonArray()) {
                for (JsonElement item : root.getAsJsonArray("projects")) {
                    if (item.isJsonObject()) {
                        AgentProject project = AgentProject.fromJson(item.getAsJsonObject());
                        if (project != null) data.projects.add(project);
                    }
                }
            }
            if (root.has("sessions") && root.get("sessions").isJsonArray()) {
                for (JsonElement item : root.getAsJsonArray("sessions")) {
                    if (item.isJsonObject()) {
                        SavedSession session = SavedSession.fromJson(item.getAsJsonObject());
                        if (session != null) data.sessions.add(session);
                    }
                }
            }
        } catch (Exception ignored) {
            return new AccountData();
        }
        return data;
    }

    private void writeAccountData(@Nullable String appUserId, @NonNull AccountData data) {
        if (!storageDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            storageDir.mkdirs();
        }
        JsonObject root = new JsonObject();
        root.addProperty("version", SCHEMA_VERSION);
        JsonArray projectsArr = new JsonArray();
        for (AgentProject p : data.projects) {
            projectsArr.add(p.toJsonObject());
        }
        root.add("projects", projectsArr);
        JsonArray sessionsArr = new JsonArray();
        for (SavedSession s : data.sessions) {
            sessionsArr.add(s.toJsonObject());
        }
        root.add("sessions", sessionsArr);

        File target = resolveAccountFile(appUserId);
        atomicWriteUtf8(target, GSON.toJson(root));
    }

    private void atomicWriteUtf8(@NonNull File target, @NonNull String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        File tmp = new File(storageDir, target.getName() + ".tmp." + UUID.randomUUID().toString().substring(0, 8));
        try {
            writeBytesSync(tmp, bytes);
            boolean renamed = tmp.renameTo(target);
            if (!renamed) {
                // Fallback to direct overwrite (e.g. Windows when destination already exists).
                writeBytesSync(target, bytes);
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        } catch (IOException ignored) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    private static void writeBytesSync(@NonNull File file, @NonNull byte[] bytes) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(file, false)) {
            fos.write(bytes);
            fos.flush();
            try {
                fos.getFD().sync();
            } catch (Exception ignored) {
            }
        }
    }

    @NonNull
    private static String readUtf8File(@NonNull File file) {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) >= 0) {
                if (n > 0) baos.write(buf, 0, n);
            }
            return new String(baos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return "";
        }
    }

    private static boolean matchesQuery(
            @NonNull SavedSession session,
            @Nullable String projectName,
            @NonNull String normQuery
    ) {
        if (session.title.toLowerCase(Locale.ROOT).contains(normQuery)) return true;
        if (session.previewText.toLowerCase(Locale.ROOT).contains(normQuery)) return true;
        if (projectName != null && projectName.toLowerCase(Locale.ROOT).contains(normQuery)) return true;
        if (!session.compressedSummary.isEmpty()
                && session.compressedSummary.toLowerCase(Locale.ROOT).contains(normQuery)) {
            return true;
        }
        for (TourAgentModels.AgentChatMessage msg : session.messages) {
            if (msg != null && msg.text.toLowerCase(Locale.ROOT).contains(normQuery)) {
                return true;
            }
        }
        return false;
    }

    @NonNull
    private static String derivePreviewText(@NonNull List<TourAgentModels.AgentChatMessage> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            TourAgentModels.AgentChatMessage msg = messages.get(i);
            if (msg == null) continue;
            String line = collapseWhitespace(safeText(msg.text));
            if (!line.isEmpty()) {
                return truncateWithEllipsis(line, MAX_PREVIEW_LENGTH);
            }
            for (TourAgentModels.AgentCard card : msg.cards) {
                if (card == null) continue;
                String cardHint = collapseWhitespace(safeText(card.title));
                if (cardHint.isEmpty()) cardHint = collapseWhitespace(safeText(card.summary));
                if (!cardHint.isEmpty()) {
                    return truncateWithEllipsis(cardHint, MAX_PREVIEW_LENGTH);
                }
            }
        }
        return "";
    }

    @NonNull
    private static String normalizeProjectName(@Nullable String raw) {
        String clean = truncateText(collapseWhitespace(safeText(raw)), MAX_PROJECT_NAME_LENGTH);
        return clean.isEmpty() ? DEFAULT_PROJECT_NAME : clean;
    }

    @NonNull
    private static String normalizeSessionTitle(@Nullable String raw) {
        return truncateText(collapseWhitespace(safeText(raw)), MAX_SESSION_TITLE_LENGTH);
    }

    @NonNull
    private static String normalizeColorHex(@Nullable String raw, int fallbackIndex) {
        String clean = safeText(raw);
        if (clean.matches("^#[0-9a-fA-F]{6}$") || clean.matches("^#[0-9a-fA-F]{8}$")) {
            return clean.toUpperCase(Locale.US);
        }
        int idx = Math.floorMod(fallbackIndex, PROJECT_COLOR_PALETTE.size());
        return PROJECT_COLOR_PALETTE.get(idx);
    }

    @NonNull
    private static String generateId(@NonNull String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    @NonNull
    private static String safeText(@Nullable String value) {
        return value == null ? "" : value.trim();
    }

    @NonNull
    private static String collapseWhitespace(@NonNull String value) {
        if (value.isEmpty()) return "";
        return value.replaceAll("[\\r\\n\\t]+", " ").replaceAll(" {2,}", " ").trim();
    }

    @NonNull
    private static String stripTrailingPunctuation(@NonNull String value) {
        int end = value.length();
        while (end > 0) {
            char ch = value.charAt(end - 1);
            if (ch == '？' || ch == '?' || ch == '。' || ch == '.'
                    || ch == '！' || ch == '!' || ch == '，' || ch == ',') {
                end--;
            } else {
                break;
            }
        }
        return value.substring(0, end).trim();
    }

    @NonNull
    private static String truncateText(@NonNull String value, int maxLen) {
        if (value.length() <= maxLen) return value;
        return value.substring(0, maxLen).trim();
    }

    @NonNull
    private static String truncateWithEllipsis(@NonNull String value, int maxLen) {
        if (value.length() <= maxLen) return value;
        if (maxLen <= 1) return value.substring(0, Math.max(0, maxLen));
        return value.substring(0, maxLen - 1).trim() + "…";
    }

    @NonNull
    private static String nowIsoUtc() {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        return fmt.format(new Date());
    }

    private static final class AccountData {
        final List<AgentProject> projects = new ArrayList<>();
        final List<SavedSession> sessions = new ArrayList<>();
    }
}
