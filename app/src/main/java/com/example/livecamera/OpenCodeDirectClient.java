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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
                    String clean = DsmlToolCallParser.stripOnly(fullContent).trim();
                    if (clean.isEmpty()) {
                        callback.onFailure(new IOException("模型返回摘要为空"));
                    } else {
                        callback.onSuccess(clean);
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
                            text = DsmlToolCallParser.stripOnly(
                                    readRawString(choice.getAsJsonObject("message"), "content")
                            ).trim();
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
                    final boolean needLeadingSeparator = accumulatedContent.length() > 0;
                    final boolean[] separatorInserted = new boolean[]{false};
                    ChatStreamCallback roundCallback = new ChatStreamCallback() {
                        @Override
                        public void onReasoningDelta(@NonNull String reasoningChunk) {
                            callback.onReasoningDelta(reasoningChunk);
                        }

                        @Override
                        public void onContentDelta(@NonNull String contentChunk) {
                            if (contentChunk.isEmpty()) return;
                            if (needLeadingSeparator && !separatorInserted[0]) {
                                separatorInserted[0] = true;
                                String sep = computeParagraphSeparator(accumulatedContent, contentChunk);
                                if (!sep.isEmpty()) {
                                    callback.onContentDelta(sep);
                                }
                            }
                            callback.onContentDelta(contentChunk);
                        }

                        @Override
                        public void onComplete(@NonNull String fullReasoning, @NonNull String fullContent, @NonNull String resolvedModel) {
                            callback.onComplete(fullReasoning, fullContent, resolvedModel);
                        }

                        @Override
                        public void onFailure(@NonNull Exception error) {
                            callback.onFailure(error);
                        }
                    };

                    String ct = res.header("Content-Type", "");
                    ParsedRoundResult parsed = (ct != null && ct.toLowerCase(Locale.US).contains("text/event-stream"))
                            ? parseOpenAiSseRound(resBody, endpoint.modelId, roundCallback)
                            : parseOpenAiJsonRound(resBody.string(), endpoint.modelId, roundCallback);

                    if (!parsed.reasoning.isEmpty()) {
                        if (accumulatedReasoning.length() > 0) accumulatedReasoning.append("\n");
                        accumulatedReasoning.append(parsed.reasoning);
                    }
                    String cleanRoundContent = parsed.content.trim();
                    if (!cleanRoundContent.isEmpty()) {
                        if (accumulatedContent.length() > 0) {
                            String sep = computeParagraphSeparator(accumulatedContent, cleanRoundContent);
                            if (!sep.isEmpty()) accumulatedContent.append(sep);
                        }
                        accumulatedContent.append(cleanRoundContent);
                    }

                    if (!parsed.toolCalls.isEmpty() && toolExecutor != null && round < MAX_TOOL_ROUNDS) {
                        JsonArray nextMessages = conversationMessages.deepCopy();
                        JsonObject assistantTurn = new JsonObject();
                        assistantTurn.addProperty("role", "assistant");
                        if (!cleanRoundContent.isEmpty()) {
                            assistantTurn.addProperty("content", cleanRoundContent);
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
                        if (!parsed.reasoning.isEmpty()) assistantTurn.addProperty("reasoning_content", parsed.reasoning);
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

                    String finalContent = !cleanRoundContent.isEmpty()
                            ? cleanRoundContent
                            : accumulatedContent.toString().trim();
                    callback.onComplete(
                            accumulatedReasoning.toString().trim(),
                            finalContent,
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
                    text = DsmlToolCallParser.stripOnly(text).trim();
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
                    String c = DsmlToolCallParser.stripOnly(content.toString()).trim();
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
        DsmlStreamFilter streamFilter = new DsmlStreamFilter();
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
                    String safeDelta = streamFilter.feed(cChunk);
                    if (!safeDelta.isEmpty()) {
                        callback.onContentDelta(safeDelta);
                    }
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
        String trailingDelta = streamFilter.flush();
        if (!trailingDelta.isEmpty()) {
            callback.onContentDelta(trailingDelta);
        }
        DsmlToolCallParser.Result dsmlResult = DsmlToolCallParser.extractAndStrip(content.toString());
        List<PendingToolCall> validCalls = new ArrayList<>();
        int seq = 0;
        for (PendingToolCall tc : toolCallMap.values()) {
            if (tc.name.isEmpty()) continue;
            if (tc.id.isEmpty()) tc.id = "call_" + (++seq);
            validCalls.add(tc);
        }
        if (validCalls.isEmpty() && !dsmlResult.calls.isEmpty()) {
            appendDsmlPendingCalls(dsmlResult.calls, validCalls);
        }
        return new ParsedRoundResult(reasoning.toString().trim(), dsmlResult.cleanContent, resolvedModel, validCalls);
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
        DsmlToolCallParser.Result dsmlResult = DsmlToolCallParser.extractAndStrip(content);
        if (validCalls.isEmpty() && !dsmlResult.calls.isEmpty()) {
            appendDsmlPendingCalls(dsmlResult.calls, validCalls);
        }
        if (!reasoning.isEmpty()) callback.onReasoningDelta(reasoning);
        if (!dsmlResult.cleanContent.trim().isEmpty()) callback.onContentDelta(dsmlResult.cleanContent);
        return new ParsedRoundResult(reasoning, dsmlResult.cleanContent, resolvedModel, validCalls);
    }

    private static void appendDsmlPendingCalls(
            @NonNull List<DsmlToolCallParser.ParsedDsmlCall> extracted,
            @NonNull List<PendingToolCall> target
    ) {
        int dsmlSeq = 0;
        for (DsmlToolCallParser.ParsedDsmlCall dc : extracted) {
            if (dc.name.isEmpty()) continue;
            PendingToolCall tc = new PendingToolCall();
            tc.id = "dsml_call_" + (++dsmlSeq);
            tc.name = dc.name;
            tc.arguments.append(dc.argumentsJson);
            target.add(tc);
        }
    }

    @NonNull
    static String computeParagraphSeparator(@NonNull CharSequence previous, @NonNull CharSequence next) {
        if (previous.length() == 0 || next.length() == 0) return "";
        int trailingNewlines = 0;
        for (int i = previous.length() - 1; i >= 0; i--) {
            char c = previous.charAt(i);
            if (c == '\n') {
                trailingNewlines++;
                if (trailingNewlines >= 2) break;
            } else if (c == '\r' || c == ' ' || c == '\t') {
                continue;
            } else {
                break;
            }
        }
        int leadingNewlines = 0;
        for (int i = 0; i < next.length(); i++) {
            char c = next.charAt(i);
            if (c == '\n') {
                leadingNewlines++;
                if (leadingNewlines >= 2) break;
            } else if (c == '\r' || c == ' ' || c == '\t') {
                continue;
            } else {
                break;
            }
        }
        int needed = Math.max(0, 2 - (trailingNewlines + leadingNewlines));
        if (needed == 2) return "\n\n";
        if (needed == 1) return "\n";
        return "";
    }

    /**
     * Parses and strips leaked DeepSeek DSML markup (fullwidth {@code ｜} or ASCII {@code |})
     * and {@code <tool_call>} JSON blocks from model text content.
     */
    static final class DsmlToolCallParser {

        private static final String BAR = "[\\uFF5C|]";

        private static final Pattern BLOCK_START_PATTERN = Pattern.compile(
                "<\\s*(/?)\\s*" + BAR + "\\s*DSML\\s*" + BAR + "\\s*([a-zA-Z_]+)\\b([^>]*)>"
                        + "|<\\s*(/?)\\s*tool_call\\b([^>]*)>",
                Pattern.CASE_INSENSITIVE
        );
        private static final Pattern CALLS_CLOSE_PATTERN = Pattern.compile(
                "</\\s*" + BAR + "\\s*DSML\\s*" + BAR + "\\s*(?:function_)?calls\\s*>",
                Pattern.CASE_INSENSITIVE
        );
        private static final Pattern INVOKE_OPEN_PATTERN = Pattern.compile(
                "<\\s*" + BAR + "\\s*DSML\\s*" + BAR + "\\s*invoke\\b([^>]*)>",
                Pattern.CASE_INSENSITIVE
        );
        private static final Pattern INVOKE_CLOSE_PATTERN = Pattern.compile(
                "</\\s*" + BAR + "\\s*DSML\\s*" + BAR + "\\s*invoke\\s*>",
                Pattern.CASE_INSENSITIVE
        );
        private static final Pattern PARAM_OPEN_PATTERN = Pattern.compile(
                "<\\s*" + BAR + "\\s*DSML\\s*" + BAR + "\\s*parameter\\b([^>]*)>",
                Pattern.CASE_INSENSITIVE
        );
        private static final Pattern PARAM_CLOSE_PATTERN = Pattern.compile(
                "</\\s*" + BAR + "\\s*DSML\\s*" + BAR + "\\s*parameter\\s*>",
                Pattern.CASE_INSENSITIVE
        );
        private static final Pattern TOOL_CALL_CLOSE_PATTERN = Pattern.compile(
                "</\\s*tool_call\\s*>",
                Pattern.CASE_INSENSITIVE
        );
        static final Pattern TRAILING_INCOMPLETE_PATTERN = Pattern.compile(
                "<\\s*(?:/\\s*)?(?:" + BAR + "\\s*(?:D(?:S(?:M(?:L[\\s\\S]*)?)?)?)?|tool_call\\b[\\s\\S]*)$",
                Pattern.CASE_INSENSITIVE
        );
        private static final Pattern ATTR_NAME_PATTERN = Pattern.compile(
                "\\bname\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')",
                Pattern.CASE_INSENSITIVE
        );
        private static final Pattern ATTR_STRING_PATTERN = Pattern.compile(
                "\\bstring\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')",
                Pattern.CASE_INSENSITIVE
        );
        private static final Pattern JSON_NUMBER_PATTERN = Pattern.compile(
                "^-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?$"
        );
        private static final Pattern MULTI_NEWLINE_PATTERN = Pattern.compile(
                "\\r?\\n[ \\t]*\\r?\\n(?:[ \\t]*\\r?\\n)+"
        );

        static final class ParsedDsmlCall {
            @NonNull final String name;
            @NonNull final String argumentsJson;

            ParsedDsmlCall(@NonNull String name, @NonNull String argumentsJson) {
                this.name = name;
                this.argumentsJson = argumentsJson;
            }
        }

        static final class Result {
            @NonNull final String cleanContent;
            @NonNull final List<ParsedDsmlCall> calls;

            Result(@NonNull String cleanContent, @NonNull List<ParsedDsmlCall> calls) {
                this.cleanContent = cleanContent;
                this.calls = calls;
            }
        }

        private DsmlToolCallParser() {
        }

        @NonNull
        static String stripOnly(@Nullable String rawContent) {
            if (rawContent == null || rawContent.isEmpty()) return "";
            return extractAndStrip(rawContent).cleanContent;
        }

        @NonNull
        static Result extractAndStrip(@NonNull String rawContent) {
            if (rawContent.isEmpty() || rawContent.indexOf('<') < 0) {
                return new Result(rawContent, Collections.emptyList());
            }
            StringBuilder visible = new StringBuilder(rawContent.length());
            List<ParsedDsmlCall> calls = new ArrayList<>();
            boolean strippedAny = false;
            int cursor = 0;
            Matcher m = BLOCK_START_PATTERN.matcher(rawContent);

            while (cursor < rawContent.length() && m.find(cursor)) {
                int start = m.start();
                int end = m.end();
                if (start > cursor) {
                    visible.append(rawContent, cursor, start);
                }
                strippedAny = true;

                if (m.group(2) != null) {
                    boolean isClosing = "/".equals(m.group(1));
                    String tagName = m.group(2).toLowerCase(Locale.US);
                    String attrs = m.group(3) == null ? "" : m.group(3);
                    boolean isSelfClosing = attrs.trim().endsWith("/");

                    if (isClosing) {
                        cursor = end;
                    } else if ("calls".equals(tagName) || "function_calls".equals(tagName)) {
                        if (isSelfClosing) {
                            cursor = end;
                        } else {
                            Matcher closeMatcher = CALLS_CLOSE_PATTERN.matcher(rawContent);
                            if (closeMatcher.find(end)) {
                                parseInvokesInside(rawContent.substring(end, closeMatcher.start()), calls);
                                cursor = closeMatcher.end();
                            } else {
                                parseInvokesInside(rawContent.substring(end), calls);
                                cursor = rawContent.length();
                            }
                        }
                    } else if ("invoke".equals(tagName)) {
                        String toolName = extractAttribute(ATTR_NAME_PATTERN, attrs);
                        if (isSelfClosing) {
                            if (!toolName.isEmpty()) {
                                calls.add(new ParsedDsmlCall(toolName, "{}"));
                            }
                            cursor = end;
                        } else {
                            Matcher closeMatcher = INVOKE_CLOSE_PATTERN.matcher(rawContent);
                            if (closeMatcher.find(end)) {
                                if (!toolName.isEmpty()) {
                                    JsonObject args = parseParameters(rawContent.substring(end, closeMatcher.start()));
                                    calls.add(new ParsedDsmlCall(toolName, args.toString()));
                                }
                                cursor = closeMatcher.end();
                            } else {
                                cursor = rawContent.length();
                            }
                        }
                    } else if ("parameter".equals(tagName)) {
                        if (isSelfClosing) {
                            cursor = end;
                        } else {
                            Matcher closeMatcher = PARAM_CLOSE_PATTERN.matcher(rawContent);
                            cursor = closeMatcher.find(end) ? closeMatcher.end() : rawContent.length();
                        }
                    } else {
                        cursor = end;
                    }
                } else {
                    boolean isClosing = "/".equals(m.group(4));
                    String attrs = m.group(5) == null ? "" : m.group(5);
                    boolean isSelfClosing = attrs.trim().endsWith("/");
                    if (isClosing || isSelfClosing) {
                        cursor = end;
                    } else {
                        Matcher closeMatcher = TOOL_CALL_CLOSE_PATTERN.matcher(rawContent);
                        if (closeMatcher.find(end)) {
                            parseToolCallJson(rawContent.substring(end, closeMatcher.start()), calls);
                            cursor = closeMatcher.end();
                        } else {
                            cursor = rawContent.length();
                        }
                    }
                }
            }

            if (cursor < rawContent.length()) {
                String tail = rawContent.substring(cursor);
                Matcher trailing = TRAILING_INCOMPLETE_PATTERN.matcher(tail);
                if (trailing.find()) {
                    visible.append(tail, 0, trailing.start());
                    strippedAny = true;
                } else {
                    visible.append(tail);
                }
            }

            if (!strippedAny) {
                return new Result(rawContent, Collections.emptyList());
            }
            String cleaned = MULTI_NEWLINE_PATTERN.matcher(visible.toString()).replaceAll("\n\n").trim();
            return new Result(cleaned, Collections.unmodifiableList(calls));
        }

        private static void parseInvokesInside(@NonNull String body, @NonNull List<ParsedDsmlCall> out) {
            Matcher openMatcher = INVOKE_OPEN_PATTERN.matcher(body);
            int pos = 0;
            while (pos < body.length() && openMatcher.find(pos)) {
                String attrs = openMatcher.group(1) == null ? "" : openMatcher.group(1);
                String toolName = extractAttribute(ATTR_NAME_PATTERN, attrs);
                boolean isSelfClosing = attrs.trim().endsWith("/");
                int afterOpen = openMatcher.end();
                if (isSelfClosing) {
                    if (!toolName.isEmpty()) {
                        out.add(new ParsedDsmlCall(toolName, "{}"));
                    }
                    pos = afterOpen;
                    continue;
                }
                Matcher closeMatcher = INVOKE_CLOSE_PATTERN.matcher(body);
                if (!closeMatcher.find(afterOpen)) {
                    break;
                }
                if (!toolName.isEmpty()) {
                    JsonObject args = parseParameters(body.substring(afterOpen, closeMatcher.start()));
                    out.add(new ParsedDsmlCall(toolName, args.toString()));
                }
                pos = closeMatcher.end();
            }
        }

        @NonNull
        private static JsonObject parseParameters(@NonNull String invokeBody) {
            JsonObject args = new JsonObject();
            Matcher openMatcher = PARAM_OPEN_PATTERN.matcher(invokeBody);
            int pos = 0;
            while (pos < invokeBody.length() && openMatcher.find(pos)) {
                String attrs = openMatcher.group(1) == null ? "" : openMatcher.group(1);
                String name = extractAttribute(ATTR_NAME_PATTERN, attrs);
                String stringAttr = extractAttribute(ATTR_STRING_PATTERN, attrs);
                boolean isSelfClosing = attrs.trim().endsWith("/");
                int afterOpen = openMatcher.end();
                if (isSelfClosing) {
                    if (!name.isEmpty()) {
                        args.addProperty(name, "");
                    }
                    pos = afterOpen;
                    continue;
                }
                Matcher closeMatcher = PARAM_CLOSE_PATTERN.matcher(invokeBody);
                if (!closeMatcher.find(afterOpen)) {
                    break;
                }
                if (!name.isEmpty()) {
                    String rawValue = invokeBody.substring(afterOpen, closeMatcher.start());
                    addDsmlParameter(args, name, rawValue, stringAttr);
                }
                pos = closeMatcher.end();
            }
            return args;
        }

        private static void addDsmlParameter(
                @NonNull JsonObject args,
                @NonNull String name,
                @NonNull String rawValue,
                @NonNull String stringAttr
        ) {
            if ("true".equalsIgnoreCase(stringAttr)) {
                args.addProperty(name, rawValue);
                return;
            }
            String trimmed = rawValue.trim();
            boolean explicitNonString = "false".equalsIgnoreCase(stringAttr);
            if (!trimmed.isEmpty()) {
                boolean looksLikeJsonTyped =
                        (trimmed.startsWith("[") && trimmed.endsWith("]"))
                                || (trimmed.startsWith("{") && trimmed.endsWith("}"))
                                || "true".equals(trimmed)
                                || "false".equals(trimmed)
                                || "null".equals(trimmed)
                                || JSON_NUMBER_PATTERN.matcher(trimmed).matches();
                if (explicitNonString || looksLikeJsonTyped) {
                    try {
                        JsonElement el = JsonParser.parseString(trimmed);
                        if (el != null && (el.isJsonArray() || el.isJsonObject() || el.isJsonNull()
                                || (el.isJsonPrimitive() && (el.getAsJsonPrimitive().isNumber()
                                || el.getAsJsonPrimitive().isBoolean()
                                || (explicitNonString && trimmed.startsWith("\"") && trimmed.endsWith("\"")))))) {
                            args.add(name, el);
                            return;
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
            args.addProperty(name, rawValue);
        }

        private static void parseToolCallJson(@NonNull String rawJson, @NonNull List<ParsedDsmlCall> out) {
            String trimmed = rawJson.trim();
            if (trimmed.isEmpty()) return;
            try {
                JsonElement el = JsonParser.parseString(trimmed);
                if (!el.isJsonObject()) return;
                JsonObject obj = el.getAsJsonObject();
                JsonObject target = obj;
                if (!obj.has("name") && obj.has("function") && obj.get("function").isJsonObject()) {
                    target = obj.getAsJsonObject("function");
                }
                String name = TourAgentModels.optString(target, "name");
                if (name.isEmpty()) return;
                JsonElement argsEl = target.has("arguments") ? target.get("arguments")
                        : (target.has("parameters") ? target.get("parameters") : null);
                String argsJson = "{}";
                if (argsEl != null && !argsEl.isJsonNull()) {
                    if (argsEl.isJsonObject()) {
                        argsJson = argsEl.toString();
                    } else if (argsEl.isJsonPrimitive() && argsEl.getAsJsonPrimitive().isString()) {
                        String str = argsEl.getAsString().trim();
                        if (!str.isEmpty()) {
                            try {
                                JsonElement parsedArgs = JsonParser.parseString(str);
                                if (parsedArgs.isJsonObject()) {
                                    argsJson = parsedArgs.toString();
                                }
                            } catch (Exception ignored) {
                            }
                        }
                    }
                }
                out.add(new ParsedDsmlCall(name, argsJson));
            } catch (Exception ignored) {
            }
        }

        @NonNull
        private static String extractAttribute(@NonNull Pattern pattern, @Nullable String attrs) {
            if (attrs == null || attrs.isEmpty()) return "";
            Matcher m = pattern.matcher(attrs);
            if (!m.find()) return "";
            String val = m.group(1) != null ? m.group(1) : m.group(2);
            return val == null ? "" : val.trim();
        }

        static boolean matchesCloseTag(@NonNull String candidate, @NonNull String expectedTag) {
            if ("tool_call".equals(expectedTag)) {
                return TOOL_CALL_CLOSE_PATTERN.matcher(candidate).matches();
            }
            if ("calls".equals(expectedTag) || "function_calls".equals(expectedTag)) {
                return CALLS_CLOSE_PATTERN.matcher(candidate).matches();
            }
            if ("invoke".equals(expectedTag)) {
                return INVOKE_CLOSE_PATTERN.matcher(candidate).matches();
            }
            if ("parameter".equals(expectedTag)) {
                return PARAM_CLOSE_PATTERN.matcher(candidate).matches();
            }
            return true;
        }
    }

    /**
     * Incremental streaming filter that lets normal prose flow immediately, briefly holds
     * ambiguous {@code <} prefixes until disambiguated, and suppresses DSML / {@code <tool_call>}
     * markup blocks from live {@link ChatStreamCallback#onContentDelta(String)} emissions.
     */
    static final class DsmlStreamFilter {
        private static final int MODE_NORMAL = 0;
        private static final int MODE_MAYBE_TAG = 1;
        private static final int MODE_SUPPRESS_OPEN_TAG = 2;
        private static final int MODE_SUPPRESS_BODY = 3;

        private static final int CLASS_NOT_A_TAG = 0;
        private static final int CLASS_PREFIX = 1;
        private static final int CLASS_CONFIRMED_DSML = 2;
        private static final int CLASS_CONFIRMED_TOOL_CALL = 3;

        private int mode = MODE_NORMAL;
        private final StringBuilder holdBuffer = new StringBuilder();
        private final StringBuilder openTagBuffer = new StringBuilder();
        private final StringBuilder closeTagBuffer = new StringBuilder();
        private String expectedCloseTag = "";

        @NonNull
        String feed(@Nullable String chunk) {
            if (chunk == null || chunk.isEmpty()) return "";
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < chunk.length(); i++) {
                char c = chunk.charAt(i);
                if (mode == MODE_NORMAL) {
                    if (c == '<') {
                        mode = MODE_MAYBE_TAG;
                        holdBuffer.setLength(0);
                        holdBuffer.append(c);
                    } else {
                        out.append(c);
                    }
                } else if (mode == MODE_MAYBE_TAG) {
                    holdBuffer.append(c);
                    evaluateHoldBuffer(out);
                } else if (mode == MODE_SUPPRESS_OPEN_TAG) {
                    openTagBuffer.append(c);
                    if (c == '>') {
                        finishSuppressedOpenTag();
                    } else if (openTagBuffer.length() > 512) {
                        openTagBuffer.setLength(0);
                        expectedCloseTag = "calls";
                        mode = MODE_SUPPRESS_BODY;
                    }
                } else {
                    if (c == '<') {
                        closeTagBuffer.setLength(0);
                        closeTagBuffer.append(c);
                    } else if (closeTagBuffer.length() > 0) {
                        closeTagBuffer.append(c);
                        if (c == '>') {
                            if (DsmlToolCallParser.matchesCloseTag(closeTagBuffer.toString(), expectedCloseTag)) {
                                closeTagBuffer.setLength(0);
                                expectedCloseTag = "";
                                mode = MODE_NORMAL;
                            } else {
                                closeTagBuffer.setLength(0);
                            }
                        } else if (closeTagBuffer.length() > 80) {
                            closeTagBuffer.setLength(0);
                        }
                    }
                }
            }
            return out.toString();
        }

        @NonNull
        String flush() {
            String out = "";
            if (mode == MODE_MAYBE_TAG && holdBuffer.length() > 0) {
                String pending = holdBuffer.toString();
                if (!DsmlToolCallParser.TRAILING_INCOMPLETE_PATTERN.matcher(pending).matches()) {
                    out = pending;
                }
            }
            mode = MODE_NORMAL;
            holdBuffer.setLength(0);
            openTagBuffer.setLength(0);
            closeTagBuffer.setLength(0);
            expectedCloseTag = "";
            return out;
        }

        private void evaluateHoldBuffer(@NonNull StringBuilder out) {
            while (mode == MODE_MAYBE_TAG && holdBuffer.length() > 0) {
                int cls = classifyHoldBuffer(holdBuffer);
                if (cls == CLASS_PREFIX) {
                    return;
                }
                if (cls == CLASS_CONFIRMED_DSML || cls == CLASS_CONFIRMED_TOOL_CALL) {
                    openTagBuffer.setLength(0);
                    openTagBuffer.append(holdBuffer);
                    holdBuffer.setLength(0);
                    mode = MODE_SUPPRESS_OPEN_TAG;
                    if (openTagBuffer.length() > 0
                            && openTagBuffer.charAt(openTagBuffer.length() - 1) == '>') {
                        finishSuppressedOpenTag();
                    }
                    return;
                }
                out.append(holdBuffer.charAt(0));
                int nextLt = -1;
                for (int j = 1; j < holdBuffer.length(); j++) {
                    if (holdBuffer.charAt(j) == '<') {
                        nextLt = j;
                        break;
                    }
                }
                if (nextLt < 0) {
                    if (holdBuffer.length() > 1) {
                        out.append(holdBuffer, 1, holdBuffer.length());
                    }
                    holdBuffer.setLength(0);
                    mode = MODE_NORMAL;
                    return;
                }
                if (nextLt > 1) {
                    out.append(holdBuffer, 1, nextLt);
                }
                holdBuffer.delete(0, nextLt);
            }
        }

        private void finishSuppressedOpenTag() {
            String tag = openTagBuffer.toString();
            openTagBuffer.setLength(0);
            Matcher m = DsmlToolCallParser.BLOCK_START_PATTERN.matcher(tag);
            if (!m.matches()) {
                mode = MODE_NORMAL;
                expectedCloseTag = "";
                return;
            }
            if (m.group(2) != null) {
                boolean isClosing = "/".equals(m.group(1));
                String tagName = m.group(2).toLowerCase(Locale.US);
                String attrs = m.group(3) == null ? "" : m.group(3);
                boolean isSelfClosing = attrs.trim().endsWith("/");
                if (isClosing || isSelfClosing) {
                    mode = MODE_NORMAL;
                    expectedCloseTag = "";
                } else if ("calls".equals(tagName) || "function_calls".equals(tagName)
                        || "invoke".equals(tagName) || "parameter".equals(tagName)) {
                    expectedCloseTag = tagName;
                    closeTagBuffer.setLength(0);
                    mode = MODE_SUPPRESS_BODY;
                } else {
                    mode = MODE_NORMAL;
                    expectedCloseTag = "";
                }
            } else {
                boolean isClosing = "/".equals(m.group(4));
                String attrs = m.group(5) == null ? "" : m.group(5);
                boolean isSelfClosing = attrs.trim().endsWith("/");
                if (isClosing || isSelfClosing) {
                    mode = MODE_NORMAL;
                    expectedCloseTag = "";
                } else {
                    expectedCloseTag = "tool_call";
                    closeTagBuffer.setLength(0);
                    mode = MODE_SUPPRESS_BODY;
                }
            }
        }

        private static int classifyHoldBuffer(@NonNull CharSequence buf) {
            int len = buf.length();
            if (len == 0 || buf.charAt(0) != '<') return CLASS_NOT_A_TAG;
            int i = 1;
            while (i < len && (buf.charAt(i) == ' ' || buf.charAt(i) == '\t')) i++;
            if (i == len) return CLASS_PREFIX;
            if (buf.charAt(i) == '/') {
                i++;
                while (i < len && (buf.charAt(i) == ' ' || buf.charAt(i) == '\t')) i++;
                if (i == len) return CLASS_PREFIX;
            }
            char first = buf.charAt(i);
            if (first == '|' || first == '\uFF5C') {
                i++;
                while (i < len && (buf.charAt(i) == ' ' || buf.charAt(i) == '\t')) i++;
                if (i == len) return CLASS_PREFIX;
                final String dsml = "DSML";
                for (int k = 0; k < dsml.length(); k++) {
                    if (i == len) return CLASS_PREFIX;
                    if (Character.toUpperCase(buf.charAt(i)) != dsml.charAt(k)) {
                        return CLASS_NOT_A_TAG;
                    }
                    i++;
                }
                while (i < len && (buf.charAt(i) == ' ' || buf.charAt(i) == '\t')) i++;
                if (i == len) return CLASS_PREFIX;
                char secondBar = buf.charAt(i);
                if (secondBar == '|' || secondBar == '\uFF5C') {
                    return CLASS_CONFIRMED_DSML;
                }
                return CLASS_NOT_A_TAG;
            }
            if (first == 't' || first == 'T') {
                final String tc = "tool_call";
                for (int k = 0; k < tc.length(); k++) {
                    if (i == len) return CLASS_PREFIX;
                    if (Character.toLowerCase(buf.charAt(i)) != tc.charAt(k)) {
                        return CLASS_NOT_A_TAG;
                    }
                    i++;
                }
                if (i == len) return CLASS_PREFIX;
                char after = buf.charAt(i);
                if (after == '>' || after == '/' || Character.isWhitespace(after)) {
                    return CLASS_CONFIRMED_TOOL_CALL;
                }
                return CLASS_NOT_A_TAG;
            }
            return CLASS_NOT_A_TAG;
        }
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
