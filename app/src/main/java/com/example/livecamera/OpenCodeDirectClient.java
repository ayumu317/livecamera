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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
 * Direct streaming LLM client supporting OpenCode Go channel and user-defined third-party
 * OpenAI-compatible / Responses / Anthropic-compatible model endpoints.
 */
public final class OpenCodeDirectClient {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final String APP_USER_AGENT = "LiveCamera-LBS-Android/" + BuildConfig.VERSION_NAME;

    private final OkHttpClient httpClient;
    private final Gson gson = new Gson();

    public interface ModelsCallback {
        void onSuccess(@NonNull List<String> modelIds);

        void onFailure(@NonNull Exception error);
    }

    public interface ChatStreamCallback {
        void onReasoningDelta(@NonNull String reasoningChunk);

        void onContentDelta(@NonNull String contentChunk);

        void onComplete(@NonNull String fullReasoning, @NonNull String fullContent, @NonNull String resolvedModel);

        void onFailure(@NonNull Exception error);
    }

    public interface ToolExecutor {
        @NonNull
        String executeTool(@NonNull String toolName, @NonNull JsonObject arguments);
    }

    public interface SingleCompletionCallback {
        void onSuccess(@NonNull String text);

        void onFailure(@NonNull Exception error);
    }

    private static final int MAX_TOOL_ROUNDS = 4;

    private static final class PendingToolCall {
        String id = "";
        String name = "";
        final StringBuilder arguments = new StringBuilder();
    }

    public OpenCodeDirectClient(@Nullable Context context) {
        this.httpClient = SitesHttpClientFactory.create(context, true);
    }

    public void fetchModels(
            @NonNull String baseUrl,
            @NonNull String credential,
            @NonNull String sessionId,
            @NonNull ModelsCallback callback
    ) {
        HttpUrl url = buildPathUrl(baseUrl, "models");
        if (url == null) {
            callback.onFailure(new IllegalArgumentException("模型服务地址格式不正确"));
            return;
        }
        Request.Builder req = new Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + credential.trim())
                .get();
        if (isOpenCodeUrl(baseUrl)) {
            req.header("x-opencode-session", sessionId);
        }

        httpClient.newCall(req.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!call.isCanceled()) callback.onFailure(e);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String body = res.body() == null ? "" : res.body().string();
                    if (!res.isSuccessful()) {
                        callback.onFailure(new IOException("获取模型列表失败（HTTP " + res.code() + "）"));
                        return;
                    }
                    JsonElement el = JsonParser.parseString(body);
                    List<String> ids = new ArrayList<>();
                    if (el.isJsonObject() && el.getAsJsonObject().has("data")
                            && el.getAsJsonObject().get("data").isJsonArray()) {
                        for (JsonElement item : el.getAsJsonObject().getAsJsonArray("data")) {
                            if (item.isJsonObject()) {
                                String id = TourAgentModels.optString(item.getAsJsonObject(), "id");
                                if (!id.isEmpty()) ids.add(id);
                            }
                        }
                    }
                    callback.onSuccess(ids);
                } catch (Exception e) {
                    callback.onFailure(e);
                }
            }
        });
    }

    public void streamChat(
            @NonNull AgentModelSettings.ResolvedEndpoint endpoint,
            @NonNull String sessionId,
            @NonNull String systemPrompt,
            @NonNull String userPrompt,
            @NonNull List<TourAgentModels.AgentChatMessage> history,
            @NonNull ChatStreamCallback callback
    ) {
        streamChatWithTools(endpoint, sessionId, systemPrompt, userPrompt, history, null, null, callback);
    }

    public void streamChatWithTools(
            @NonNull AgentModelSettings.ResolvedEndpoint endpoint,
            @NonNull String sessionId,
            @NonNull String systemPrompt,
            @NonNull String userPrompt,
            @NonNull List<TourAgentModels.AgentChatMessage> history,
            @Nullable JsonArray toolsSchema,
            @Nullable ToolExecutor toolExecutor,
            @NonNull ChatStreamCallback callback
    ) {
        if (AgentModelSettings.PROTOCOL_ANTHROPIC_MESSAGES.equals(endpoint.protocol)) {
            executeAnthropicMessages(endpoint, sessionId, systemPrompt, userPrompt, history, callback);
            return;
        }
        if (AgentModelSettings.PROTOCOL_OPENAI_RESPONSES.equals(endpoint.protocol)) {
            executeOpenAiResponses(endpoint, sessionId, systemPrompt, userPrompt, history, callback);
            return;
        }
        JsonArray msgs = buildInitialOpenAiMessages(endpoint, systemPrompt, userPrompt, history);
        boolean useTools = toolsSchema != null && toolsSchema.size() > 0 && toolExecutor != null;
        executeOpenAiChatLoop(
                endpoint,
                sessionId,
                msgs,
                toolsSchema,
                toolExecutor,
                true,
                useTools,
                0,
                new StringBuilder(),
                new StringBuilder(),
                callback
        );
    }

    public void completeSinglePrompt(
            @NonNull AgentModelSettings.ResolvedEndpoint endpoint,
            @NonNull String sessionId,
            @NonNull String systemPrompt,
            @NonNull String userPrompt,
            @NonNull SingleCompletionCallback callback
    ) {
        if (!endpoint.isReady()) {
            callback.onFailure(new IllegalStateException("模型未配置"));
            return;
        }
        if (AgentModelSettings.PROTOCOL_ANTHROPIC_MESSAGES.equals(endpoint.protocol)
                || AgentModelSettings.PROTOCOL_OPENAI_RESPONSES.equals(endpoint.protocol)) {
            streamChat(endpoint, sessionId, systemPrompt, userPrompt, java.util.Collections.emptyList(), new ChatStreamCallback() {
                @Override
                public void onReasoningDelta(@NonNull String reasoningChunk) {
                }

                @Override
                public void onContentDelta(@NonNull String contentChunk) {
                }

                @Override
                public void onComplete(@NonNull String fullReasoning, @NonNull String fullContent, @NonNull String resolvedModel) {
                    if (fullContent.trim().isEmpty()) {
                        callback.onFailure(new IOException("模型返回摘要为空"));
                    } else {
                        callback.onSuccess(fullContent.trim());
                    }
                }

                @Override
                public void onFailure(@NonNull Exception error) {
                    callback.onFailure(error);
                }
            });
            return;
        }
        HttpUrl url = buildPathUrl(endpoint.baseUrl, "chat/completions");
        if (url == null) {
            callback.onFailure(new IllegalArgumentException("接口 Base URL 格式不正确"));
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("model", endpoint.modelId);
        body.addProperty("stream", false);
        body.addProperty("max_tokens", 2048);
        JsonArray msgs = new JsonArray();
        JsonObject sys = new JsonObject();
        sys.addProperty("role", "system");
        sys.addProperty("content", systemPrompt);
        msgs.add(sys);
        JsonObject usr = new JsonObject();
        usr.addProperty("role", "user");
        usr.addProperty("content", userPrompt);
        msgs.add(usr);
        body.add("messages", msgs);

        Request.Builder req = new Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + endpoint.credential)
                .post(RequestBody.create(gson.toJson(body), JSON));
        if (isOpenCodeUrl(endpoint.baseUrl)) {
            req.header("x-opencode-session", sessionId);
        }
        httpClient.newCall(req.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!call.isCanceled()) callback.onFailure(e);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String raw = res.body() == null ? "" : res.body().string();
                    if (!res.isSuccessful()) {
                        callback.onFailure(new IOException(extractFriendlyError(raw, res.code())));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    String text = "";
                    if (obj.has("choices") && obj.get("choices").isJsonArray() && obj.getAsJsonArray("choices").size() > 0) {
                        JsonObject choice = obj.getAsJsonArray("choices").get(0).getAsJsonObject();
                        if (choice.has("message") && choice.get("message").isJsonObject()) {
                            text = readRawString(choice.getAsJsonObject("message"), "content").trim();
                        }
                    }
                    if (text.isEmpty()) {
                        callback.onFailure(new IOException("模型返回摘要为空"));
                    } else {
                        callback.onSuccess(text);
                    }
                } catch (Exception e) {
                    if (!call.isCanceled()) callback.onFailure(e);
                }
            }
        });
    }

    public void cancelAll() {
        httpClient.dispatcher().cancelAll();
    }

    @NonNull
    private JsonArray buildInitialOpenAiMessages(
            @NonNull AgentModelSettings.ResolvedEndpoint endpoint,
            @NonNull String systemPrompt,
            @NonNull String userPrompt,
            @NonNull List<TourAgentModels.AgentChatMessage> history
    ) {
        JsonArray msgs = new JsonArray();
        JsonObject sys = new JsonObject();
        sys.addProperty("role", "system");
        sys.addProperty("content", systemPrompt);
        msgs.add(sys);

        List<TourAgentModels.AgentChatMessage> budgetedHistory = trimHistoryToBudget(
                history,
                systemPrompt,
                userPrompt,
                endpoint.contextWindowTokens
        );
        for (TourAgentModels.AgentChatMessage turn : budgetedHistory) {
            JsonObject m = new JsonObject();
            m.addProperty("role", turn.fromUser ? "user" : "assistant");
            m.addProperty("content", turn.text);
            msgs.add(m);
        }
        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", userPrompt);
        msgs.add(userMsg);
        return msgs;
    }

    private void executeOpenAiChatLoop(
            @NonNull AgentModelSettings.ResolvedEndpoint endpoint,
            @NonNull String sessionId,
            @NonNull JsonArray conversationMessages,
            @Nullable JsonArray toolsSchema,
            @Nullable ToolExecutor toolExecutor,
            boolean includeReasoningEffort,
            boolean includeTools,
            int round,
            @NonNull StringBuilder accumulatedReasoning,
            @NonNull StringBuilder accumulatedContent,
            @NonNull ChatStreamCallback callback
    ) {
        HttpUrl url = buildPathUrl(endpoint.baseUrl, "chat/completions");
        if (url == null) {
            callback.onFailure(new IllegalArgumentException("接口 Base URL 格式不正确"));
            return;
        }

        JsonObject body = new JsonObject();
        body.addProperty("model", endpoint.modelId);
        body.addProperty("stream", true);
        body.addProperty("max_tokens", 4096);
        if (includeReasoningEffort
                && endpoint.supportsReasoning
                && !"none".equals(endpoint.reasoningEffort)) {
            body.addProperty("reasoning_effort", endpoint.reasoningEffort);
        }
        body.add("messages", conversationMessages);
        if (includeTools && toolsSchema != null && toolsSchema.size() > 0 && round < MAX_TOOL_ROUNDS) {
            body.add("tools", toolsSchema);
            body.addProperty("tool_choice", "auto");
        }
        if (endpoint.ultraFast && includeReasoningEffort) {
            body.addProperty("service_tier", "priority");
        }

        Request.Builder req = new Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "text/event-stream, application/json")
                .header("Authorization", "Bearer " + endpoint.credential)
                .post(RequestBody.create(gson.toJson(body), JSON));
        if (isOpenCodeUrl(endpoint.baseUrl)) {
            req.header("x-opencode-session", sessionId);
        }

        httpClient.newCall(req.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!call.isCanceled()) {
                    callback.onFailure(new IOException("模型服务连接失败，请检查网络或配置", e));
                }
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    int code = res.code();
                    if ((code == 400 || code == 422) && accumulatedContent.length() == 0) {
                        if (includeReasoningEffort
                                && (endpoint.ultraFast || (endpoint.supportsReasoning && !"none".equals(endpoint.reasoningEffort)))) {
                            executeOpenAiChatLoop(
                                    endpoint, sessionId, conversationMessages, toolsSchema, toolExecutor,
                                    false, includeTools, round, accumulatedReasoning, accumulatedContent, callback
                            );
                            return;
                        }
                        if (includeTools && round == 0) {
                            executeOpenAiChatLoop(
                                    endpoint, sessionId, conversationMessages, null, null,
                                    false, false, round, accumulatedReasoning, accumulatedContent, callback
                            );
                            return;
                        }
                    }
                    ResponseBody resBody = res.body();
                    if (!res.isSuccessful() || resBody == null) {
                        String rawErr = resBody == null ? "" : resBody.string();
                        callback.onFailure(new IOException(extractFriendlyError(rawErr, code)));
                        return;
                    }
                    String ct = res.header("Content-Type", "");
                    ParsedRoundResult parsed = (ct != null && ct.toLowerCase(Locale.US).contains("text/event-stream"))
                            ? parseOpenAiSseRound(resBody, endpoint.modelId, callback)
                            : parseOpenAiJsonRound(resBody.string(), endpoint.modelId, callback);

                    if (!parsed.reasoning.isEmpty()) {
                        if (accumulatedReasoning.length() > 0) accumulatedReasoning.append("\n");
                        accumulatedReasoning.append(parsed.reasoning);
                    }
                    if (!parsed.content.isEmpty()) {
                        accumulatedContent.append(parsed.content);
                    }

                    if (!parsed.toolCalls.isEmpty() && toolExecutor != null && round < MAX_TOOL_ROUNDS) {
                        JsonArray nextMessages = conversationMessages.deepCopy();
                        JsonObject assistantTurn = new JsonObject();
                        assistantTurn.addProperty("role", "assistant");
                        if (!parsed.content.isEmpty()) {
                            assistantTurn.addProperty("content", parsed.content);
                        } else {
                            assistantTurn.add("content", com.google.gson.JsonNull.INSTANCE);
                        }
                        JsonArray tcArr = new JsonArray();
                        for (PendingToolCall tc : parsed.toolCalls) {
                            JsonObject tcObj = new JsonObject();
                            tcObj.addProperty("id", tc.id);
                            tcObj.addProperty("type", "function");
                            JsonObject fnObj = new JsonObject();
                            fnObj.addProperty("name", tc.name);
                            fnObj.addProperty("arguments", tc.arguments.length() == 0 ? "{}" : tc.arguments.toString());
                            tcObj.add("function", fnObj);
                            tcArr.add(tcObj);
                        }
                        assistantTurn.add("tool_calls", tcArr);
                        nextMessages.add(assistantTurn);

                        for (PendingToolCall tc : parsed.toolCalls) {
                            JsonObject argObj = new JsonObject();
                            String rawArgs = tc.arguments.toString().trim();
                            if (!rawArgs.isEmpty()) {
                                try {
                                    JsonElement el = JsonParser.parseString(rawArgs);
                                    if (el.isJsonObject()) argObj = el.getAsJsonObject();
                                } catch (Exception ignored) {
                                }
                            }
                            String toolOut = toolExecutor.executeTool(tc.name, argObj);
                            JsonObject toolMsg = new JsonObject();
                            toolMsg.addProperty("role", "tool");
                            toolMsg.addProperty("tool_call_id", tc.id);
                            toolMsg.addProperty("name", tc.name);
                            toolMsg.addProperty("content", toolOut);
                            nextMessages.add(toolMsg);
                        }
                        executeOpenAiChatLoop(
                                endpoint,
                                sessionId,
                                nextMessages,
                                toolsSchema,
                                toolExecutor,
                                includeReasoningEffort,
                                includeTools,
                                round + 1,
                                accumulatedReasoning,
                                accumulatedContent,
                                callback
                        );
                        return;
                    }

                    callback.onComplete(
                            accumulatedReasoning.toString().trim(),
                            accumulatedContent.toString().trim(),
                            parsed.resolvedModel
                    );
                } catch (Exception e) {
                    if (!call.isCanceled()) callback.onFailure(e);
                }
            }
        });
    }

    private void executeOpenAiResponses(
            @NonNull AgentModelSettings.ResolvedEndpoint endpoint,
            @NonNull String sessionId,
            @NonNull String systemPrompt,
            @NonNull String userPrompt,
            @NonNull List<TourAgentModels.AgentChatMessage> history,
            @NonNull ChatStreamCallback callback
    ) {
        HttpUrl url = buildPathUrl(endpoint.baseUrl, "responses");
        if (url == null) {
            callback.onFailure(new IllegalArgumentException("接口 Base URL 格式不正确"));
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("model", endpoint.modelId);
        body.addProperty("max_output_tokens", 4096);
        if (endpoint.supportsReasoning && !"none".equals(endpoint.reasoningEffort)) {
            JsonObject reasoning = new JsonObject();
            reasoning.addProperty("effort", endpoint.reasoningEffort);
            body.add("reasoning", reasoning);
        }
        JsonArray input = new JsonArray();
        JsonObject sys = new JsonObject();
        sys.addProperty("role", "system");
        sys.addProperty("content", systemPrompt);
        input.add(sys);
        int start = Math.max(0, history.size() - 6);
        for (int i = start; i < history.size(); i++) {
            TourAgentModels.AgentChatMessage turn = history.get(i);
            if (turn.text.isEmpty()) continue;
            JsonObject m = new JsonObject();
            m.addProperty("role", turn.fromUser ? "user" : "assistant");
            m.addProperty("content", turn.text);
            input.add(m);
        }
        JsonObject u = new JsonObject();
        u.addProperty("role", "user");
        u.addProperty("content", userPrompt);
        input.add(u);
        body.add("input", input);

        Request.Builder req = new Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + endpoint.credential)
                .post(RequestBody.create(gson.toJson(body), JSON));
        if (isOpenCodeUrl(endpoint.baseUrl)) {
            req.header("x-opencode-session", sessionId);
        }

        httpClient.newCall(req.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!call.isCanceled()) callback.onFailure(e);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String raw = res.body() == null ? "" : res.body().string();
                    if (!res.isSuccessful()) {
                        callback.onFailure(new IOException(extractFriendlyError(raw, res.code())));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    String text = TourAgentModels.optString(obj, "output_text");
                    if (text.isEmpty() && obj.has("output") && obj.get("output").isJsonArray()) {
                        StringBuilder sb = new StringBuilder();
                        for (JsonElement el : obj.getAsJsonArray("output")) {
                            if (!el.isJsonObject()) continue;
                            JsonObject item = el.getAsJsonObject();
                            if (item.has("content") && item.get("content").isJsonArray()) {
                                for (JsonElement c : item.getAsJsonArray("content")) {
                                    if (c.isJsonObject()) {
                                        String part = TourAgentModels.optString(c.getAsJsonObject(), "text");
                                        if (!part.isEmpty()) sb.append(part);
                                    }
                                }
                            }
                        }
                        text = sb.toString().trim();
                    }
                    if (!text.isEmpty()) callback.onContentDelta(text);
                    String model = TourAgentModels.optString(obj, "model");
                    callback.onComplete("", text, model.isEmpty() ? endpoint.modelId : model);
                } catch (Exception e) {
                    if (!call.isCanceled()) callback.onFailure(e);
                }
            }
        });
    }

    private void executeAnthropicMessages(
            @NonNull AgentModelSettings.ResolvedEndpoint endpoint,
            @NonNull String sessionId,
            @NonNull String systemPrompt,
            @NonNull String userPrompt,
            @NonNull List<TourAgentModels.AgentChatMessage> history,
            @NonNull ChatStreamCallback callback
    ) {
        HttpUrl url = buildPathUrl(endpoint.baseUrl, "messages");
        if (url == null) {
            callback.onFailure(new IllegalArgumentException("接口 Base URL 格式不正确"));
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("model", endpoint.modelId);
        body.addProperty("max_tokens", 1400);
        body.addProperty("system", systemPrompt);

        JsonArray msgs = new JsonArray();
        int start = Math.max(0, history.size() - 6);
        for (int i = start; i < history.size(); i++) {
            TourAgentModels.AgentChatMessage turn = history.get(i);
            if (turn.text.isEmpty()) continue;
            JsonObject m = new JsonObject();
            m.addProperty("role", turn.fromUser ? "user" : "assistant");
            m.addProperty("content", turn.text);
            msgs.add(m);
        }
        JsonObject u = new JsonObject();
        u.addProperty("role", "user");
        u.addProperty("content", userPrompt);
        msgs.add(u);
        body.add("messages", msgs);

        Request.Builder req = new Request.Builder()
                .url(url)
                .header("User-Agent", APP_USER_AGENT)
                .header("Accept", "application/json")
                .header("x-api-key", endpoint.credential)
                .header("Authorization", "Bearer " + endpoint.credential)
                .header("anthropic-version", "2023-06-01")
                .post(RequestBody.create(gson.toJson(body), JSON));
        if (isOpenCodeUrl(endpoint.baseUrl)) {
            req.header("x-opencode-session", sessionId);
        }

        httpClient.newCall(req.build()).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (!call.isCanceled()) callback.onFailure(e);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (Response res = response) {
                    String raw = res.body() == null ? "" : res.body().string();
                    if (!res.isSuccessful()) {
                        callback.onFailure(new IOException(extractFriendlyError(raw, res.code())));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    StringBuilder reasoning = new StringBuilder();
                    StringBuilder content = new StringBuilder();
                    if (obj.has("content") && obj.get("content").isJsonArray()) {
                        for (JsonElement el : obj.getAsJsonArray("content")) {
                            if (!el.isJsonObject()) continue;
                            JsonObject part = el.getAsJsonObject();
                            String type = TourAgentModels.optString(part, "type");
                            if ("thinking".equals(type)) {
                                reasoning.append(TourAgentModels.optString(part, "thinking"));
                            } else if ("text".equals(type)) {
                                content.append(TourAgentModels.optString(part, "text"));
                            }
                        }
                    }
                    String r = reasoning.toString().trim();
                    String c = content.toString().trim();
                    if (!r.isEmpty()) callback.onReasoningDelta(r);
                    if (!c.isEmpty()) callback.onContentDelta(c);
                    String model = TourAgentModels.optString(obj, "model");
                    callback.onComplete(r, c, model.isEmpty() ? endpoint.modelId : model);
                } catch (Exception e) {
                    if (!call.isCanceled()) callback.onFailure(e);
                }
            }
        });
    }

    private static final class ParsedRoundResult {
        @NonNull final String reasoning;
        @NonNull final String content;
        @NonNull final String resolvedModel;
        @NonNull final List<PendingToolCall> toolCalls;

        ParsedRoundResult(
                @NonNull String reasoning,
                @NonNull String content,
                @NonNull String resolvedModel,
                @NonNull List<PendingToolCall> toolCalls
        ) {
            this.reasoning = reasoning;
            this.content = content;
            this.resolvedModel = resolvedModel;
            this.toolCalls = toolCalls;
        }
    }

    @NonNull
    private ParsedRoundResult parseOpenAiSseRound(
            @NonNull ResponseBody body,
            @NonNull String fallbackModel,
            @NonNull ChatStreamCallback callback
    ) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(body.byteStream(), StandardCharsets.UTF_8)
        );
        StringBuilder reasoning = new StringBuilder();
        StringBuilder content = new StringBuilder();
        String resolvedModel = fallbackModel;
        Map<Integer, PendingToolCall> toolCallMap = new LinkedHashMap<>();

        String line;
        while ((line = reader.readLine()) != null) {
            if (!line.startsWith("data:")) continue;
            String data = line.substring(5).trim();
            if (data.isEmpty() || "[DONE]".equals(data)) continue;
            try {
                JsonElement parsed = JsonParser.parseString(data);
                if (!parsed.isJsonObject()) continue;
                JsonObject chunk = parsed.getAsJsonObject();
                String m = TourAgentModels.optString(chunk, "model");
                if (!m.isEmpty()) resolvedModel = m;
                if (!chunk.has("choices") || !chunk.get("choices").isJsonArray()) continue;
                JsonArray choices = chunk.getAsJsonArray("choices");
                if (choices.size() == 0 || !choices.get(0).isJsonObject()) continue;
                JsonObject choice = choices.get(0).getAsJsonObject();
                JsonObject delta = choice.has("delta") && choice.get("delta").isJsonObject()
                        ? choice.getAsJsonObject("delta")
                        : null;
                if (delta == null) continue;

                String rChunk = readRawString(delta, "reasoning_content");
                if (rChunk.isEmpty()) rChunk = readRawString(delta, "reasoning");
                if (!rChunk.isEmpty()) {
                    reasoning.append(rChunk);
                    callback.onReasoningDelta(rChunk);
                }

                String cChunk = readRawString(delta, "content");
                if (!cChunk.isEmpty()) {
                    content.append(cChunk);
                    callback.onContentDelta(cChunk);
                }

                if (delta.has("tool_calls") && delta.get("tool_calls").isJsonArray()) {
                    for (JsonElement tcEl : delta.getAsJsonArray("tool_calls")) {
                        if (!tcEl.isJsonObject()) continue;
                        JsonObject tcObj = tcEl.getAsJsonObject();
                        Integer idxObj = TourAgentModels.optInt(tcObj, "index");
                        int idx = idxObj == null ? toolCallMap.size() : idxObj;
                        PendingToolCall acc = toolCallMap.get(idx);
                        if (acc == null) {
                            acc = new PendingToolCall();
                            toolCallMap.put(idx, acc);
                        }
                        String id = TourAgentModels.optString(tcObj, "id");
                        if (!id.isEmpty()) acc.id = id;
                        if (tcObj.has("function") && tcObj.get("function").isJsonObject()) {
                            JsonObject fn = tcObj.getAsJsonObject("function");
                            String name = TourAgentModels.optString(fn, "name");
                            if (!name.isEmpty()) acc.name = name;
                            String argChunk = readRawString(fn, "arguments");
                            if (!argChunk.isEmpty()) acc.arguments.append(argChunk);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        List<PendingToolCall> validCalls = new ArrayList<>();
        int seq = 0;
        for (PendingToolCall tc : toolCallMap.values()) {
            if (tc.name.isEmpty()) continue;
            if (tc.id.isEmpty()) tc.id = "call_" + (++seq);
            validCalls.add(tc);
        }
        return new ParsedRoundResult(reasoning.toString().trim(), content.toString(), resolvedModel, validCalls);
    }

    @NonNull
    private ParsedRoundResult parseOpenAiJsonRound(
            @NonNull String raw,
            @NonNull String fallbackModel,
            @NonNull ChatStreamCallback callback
    ) throws IOException {
        JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
        String resolvedModel = TourAgentModels.optString(obj, "model");
        if (resolvedModel.isEmpty()) resolvedModel = fallbackModel;
        String reasoning = "";
        String content = "";
        List<PendingToolCall> validCalls = new ArrayList<>();
        if (obj.has("choices") && obj.get("choices").isJsonArray() && obj.getAsJsonArray("choices").size() > 0) {
            JsonObject choice = obj.getAsJsonArray("choices").get(0).getAsJsonObject();
            JsonObject msg = choice.has("message") && choice.get("message").isJsonObject()
                    ? choice.getAsJsonObject("message")
                    : null;
            if (msg != null) {
                reasoning = readRawString(msg, "reasoning_content").trim();
                if (reasoning.isEmpty()) reasoning = readRawString(msg, "reasoning").trim();
                content = readRawString(msg, "content");
                if (msg.has("tool_calls") && msg.get("tool_calls").isJsonArray()) {
                    int seq = 0;
                    for (JsonElement tcEl : msg.getAsJsonArray("tool_calls")) {
                        if (!tcEl.isJsonObject()) continue;
                        JsonObject tcObj = tcEl.getAsJsonObject();
                        PendingToolCall tc = new PendingToolCall();
                        tc.id = TourAgentModels.optString(tcObj, "id");
                        if (tc.id.isEmpty()) tc.id = "call_" + (++seq);
                        if (tcObj.has("function") && tcObj.get("function").isJsonObject()) {
                            JsonObject fn = tcObj.getAsJsonObject("function");
                            tc.name = TourAgentModels.optString(fn, "name");
                            tc.arguments.append(readRawString(fn, "arguments"));
                        }
                        if (!tc.name.isEmpty()) validCalls.add(tc);
                    }
                }
            }
        }
        if (!reasoning.isEmpty()) callback.onReasoningDelta(reasoning);
        if (!content.trim().isEmpty()) callback.onContentDelta(content);
        return new ParsedRoundResult(reasoning, content, resolvedModel, validCalls);
    }

    @NonNull
    private static String readRawString(@NonNull JsonObject obj, @NonNull String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return "";
        try {
            return obj.get(key).getAsString();
        } catch (Exception ignored) {
            return "";
        }
    }

    @NonNull
    static List<TourAgentModels.AgentChatMessage> trimHistoryToBudget(
            @NonNull List<TourAgentModels.AgentChatMessage> history,
            @NonNull String systemPrompt,
            @NonNull String userPrompt,
            int contextWindowTokens
    ) {
        int safeWindow = Math.max(AgentModelSettings.MIN_CONTEXT_WINDOW_TOKENS, contextWindowTokens);
        int reserved = estimateTokens(systemPrompt) + estimateTokens(userPrompt) + 2048;
        int remaining = Math.max(0, safeWindow - reserved);
        List<TourAgentModels.AgentChatMessage> keptReversed = new ArrayList<>();
        for (int i = history.size() - 1; i >= 0; i--) {
            TourAgentModels.AgentChatMessage turn = history.get(i);
            if (turn == null || turn.text.isEmpty()) continue;
            int cost = estimateTokens(turn.text) + 12;
            if (cost > remaining) break;
            remaining -= cost;
            keptReversed.add(turn);
        }
        java.util.Collections.reverse(keptReversed);
        return keptReversed;
    }

    static int estimateTokens(@Nullable String text) {
        if (text == null || text.isEmpty()) return 0;
        int cjk = 0;
        int other = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) > 0x7F) cjk++;
            else other++;
        }
        return (cjk + 1) / 2 + (other + 3) / 4;
    }

    @Nullable
    static HttpUrl buildPathUrl(@NonNull String baseUrl, @NonNull String suffix) {
        String clean = baseUrl.trim();
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        HttpUrl parsed = HttpUrl.parse(clean);
        if (parsed == null) return null;
        return parsed.newBuilder().addPathSegments(suffix).build();
    }

    private static boolean isOpenCodeUrl(@NonNull String baseUrl) {
        return baseUrl.toLowerCase(Locale.US).contains("opencode.ai");
    }

    @NonNull
    private static String extractFriendlyError(@Nullable String raw, int statusCode) {
        if (statusCode == 401 || statusCode == 403) {
            return "模型密钥无效或权限不足，请在模型设置中核对密钥";
        }
        if (statusCode == 429) {
            return "当前模型频道请求繁忙，请稍候片刻或切换其他模型";
        }
        if (raw != null && !raw.trim().isEmpty()) {
            try {
                JsonElement el = JsonParser.parseString(raw);
                if (el.isJsonObject()) {
                    JsonObject obj = el.getAsJsonObject();
                    if (obj.has("error") && obj.get("error").isJsonObject()) {
                        String msg = TourAgentModels.optString(obj.getAsJsonObject("error"), "message");
                        if (!msg.isEmpty()) return "模型返回提示：" + msg;
                    }
                    String msg = TourAgentModels.optString(obj, "message");
                    if (!msg.isEmpty()) return "模型返回提示：" + msg;
                }
            } catch (Exception ignored) {
            }
        }
        return "模型响应异常（HTTP " + statusCode + "），请切换模型或稍后重试";
    }
}
