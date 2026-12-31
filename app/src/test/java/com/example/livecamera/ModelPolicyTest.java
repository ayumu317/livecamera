package com.example.livecamera;

import static org.junit.Assert.*;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

public class ModelPolicyTest {
    @Test public void providerErrorsAreActionableAndDontEchoPrivateDetails() {
        assertTrue(ModelPolicy.error("Your OpenCode Go subscription has ended. private",403).contains("订阅"));
        assertFalse(ModelPolicy.error("private",403).contains("private"));
        assertTrue(ModelPolicy.error("",401).contains("认证"));
        assertTrue(ModelPolicy.error("",403).contains("权限"));
        assertTrue(ModelPolicy.error("Insufficient Balance",403).contains("余额"));
        assertTrue(ModelPolicy.error("insufficient_quota",429).contains("额度"));
        assertTrue(ModelPolicy.error("",429).contains("受限"));
        assertTrue(ModelPolicy.error("",504).contains("超时"));
        assertTrue(ModelPolicy.network(new java.net.SocketTimeoutException()).contains("超时"));
    }

    @Test public void localBadgeSurvivesRestoreWithoutEnteringWireHistory() {
        TourAgentModels.AgentChatMessage msg = new TourAgentModels.AgentChatMessage(false,"ok",null,"custom","本次备用 · DS");
        AgentSessionStore.SavedSession saved = new AgentSessionStore.SavedSession(
                "session","test","","",false,"","","",0,0,null,Collections.singletonList(msg));
        TourAgentModels.AgentChatMessage restored = AgentSessionStore.SavedSession.fromJson(saved.toJsonObject()).messages.get(0);
        assertEquals(msg.localBadge, restored.localBadge);
        assertFalse(restored.toJsonObject().has("local_badge"));
    }

    @Test public void limitedOnceThenStopAndRespectLongOrPermanentLimits() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            OkHttpClient client = ModelPolicy.retryFirstChat(new OkHttpClient());
            Request req = new Request.Builder().url(server.url("/chat")).build();
            for (int i=0; i<2; i++) server.enqueue(limited());
            server.enqueue(limited().setHeader("Retry-After","60"));
            server.enqueue(limited().setBody("insufficient_quota"));
            server.enqueue(new MockResponse().setResponseCode(403));
            for (int code : new int[]{429,429,429,403}) {
                try (Response r = client.newCall(req).execute()) { assertEquals(code, r.code()); }
            }
            assertEquals(5, server.getRequestCount());
        }
    }

    @Test public void terminalTransportIsRetriedBeforeAnyResponseIsExposed() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        OkHttpClient transport = new OkHttpClient.Builder().addInterceptor(chain ->
                new Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(calls.incrementAndGet() == 1 ? 429 : 200).message("fixture")
                        .header("Retry-After","0").body(okhttp3.ResponseBody.create("", null)).build()).build();
        Request request = new Request.Builder().url("https://example.invalid/chat").build();
        try (Response res = ModelPolicy.retryFirstChat(transport).newCall(request).execute()) {
            assertEquals(200, res.code());
            assertEquals(2, calls.get());
        }
    }

    @Test public void cancellationDuringBackoffDoesNotResend() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(limited().setHeader("Retry-After", "3"));
            CountDownLatch done = new CountDownLatch(1);
            okhttp3.Call call = ModelPolicy.retryFirstChat(new OkHttpClient()).newCall(
                    new Request.Builder().url(server.url("/chat")).build());
            call.enqueue(new okhttp3.Callback() {
                public void onFailure(okhttp3.Call c, java.io.IOException e) { done.countDown(); }
                public void onResponse(okhttp3.Call c, Response r) { r.close(); }
            });
            assertNotNull(server.takeRequest(2,TimeUnit.SECONDS));
            call.cancel();
            assertTrue(done.await(2,TimeUnit.SECONDS));
            assertEquals(1,server.getRequestCount());
        }
    }

    private MockResponse limited() {
        return new MockResponse().setResponseCode(429).setHeader("Retry-After","0");
    }

    @Test public void initialRetryKeepsEndpointAndToolRoundNeverReplays() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(limited());
            server.enqueue(new MockResponse().setHeader("Content-Type","application/json").setBody(
                    "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"tool_calls\":[{\"id\":\"t\",\"type\":\"function\","
                    + "\"function\":{\"name\":\"lookup\",\"arguments\":\"{}\"}}]},\"finish_reason\":\"tool_calls\"}]}"));
            server.enqueue(limited());
            server.enqueue(new MockResponse().setResponseCode(403));
            AgentModelSettings.ResolvedEndpoint ep = new AgentModelSettings.ResolvedEndpoint(
                    "custom","Pro", server.url("/v1").toString(),"same","openai-chat","demo","low",false,false,64000);
            CountDownLatch done = new CountDownLatch(1);
            AtomicInteger count = new AtomicInteger();
            AtomicReference<Exception> error = new AtomicReference<>();
            JsonArray schema = new JsonArray();
            schema.add(new JsonObject());
            new OpenCodeDirectClient(null).streamChatWithTools(ep,"session","sys","test", Collections.emptyList(),
                    schema, (name,args) -> {count.incrementAndGet(); return "{}";},
                    new OpenCodeDirectClient.ChatStreamCallback() {
                        public void onContentDelta(String text) {}
                        public void onReasoningDelta(String text) {}
                        public void onComplete(String reasoning,String content,String model) { done.countDown(); }
                        public void onFailure(Exception ex) {error.set(ex);done.countDown();}
                    });
            assertTrue(done.await(6,TimeUnit.SECONDS));
            assertNotNull(error.get());
            assertTrue(error.get().getMessage().contains("受限"));
            assertEquals(1,count.get());
            assertEquals(3,server.getRequestCount());
            assertEquals(server.takeRequest().getBody().readUtf8(),server.takeRequest().getBody().readUtf8());
        }
    }
}
