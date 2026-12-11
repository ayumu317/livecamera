package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class TourInfoApiClientCreatePlanTest {

    private MockWebServer server;
    private TourInfoApiClient client;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        client = new TourInfoApiClient(server.url("/").toString());
    }

    @After
    public void tearDown() throws Exception {
        if (client != null) {
            client.cancelAll();
        }
        if (server != null) {
            server.shutdown();
        }
    }

    @Test
    public void createTravelPlan_postsExpectedJsonWithDefaultPendingStatusAndParses201CodeZeroEnvelope() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(201)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":0,\"message\":\"创建成功\",\"data\":{\"id\":42,\"plan_name\":\"镰仓江之电三日巡礼\",\"destination_name\":\"日本镰仓\",\"travel_days\":3,\"travel_status\":\"pending\",\"destination_summary\":\"沿江之电拍日落\",\"description\":\"沿江之电拍日落\"}}"));

        TourInfoApiClient.TravelPlanCreatePayload payload = new TourInfoApiClient.TravelPlanCreatePayload()
                .planName("  镰仓江之电三日巡礼  ")
                .destinationName("  日本镰仓 ")
                .travelDays(3)
                .destinationSummary("沿江之电拍日落")
                .description("沿江之电拍日落");

        TourTravelPlanResult created = awaitSuccess(
                callback -> client.createTravelPlan(payload, "token-create-plan", callback)
        );
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);

        assertNotNull(request);
        assertEquals("POST", request.getMethod());
        assertEquals("/api/admin/travel-plans", request.getPath());
        assertEquals("Bearer token-create-plan", request.getHeader("Authorization"));

        JsonObject sent = JsonParser.parseString(request.getBody().readUtf8()).getAsJsonObject();
        assertEquals("镰仓江之电三日巡礼", sent.get("plan_name").getAsString());
        assertEquals("日本镰仓", sent.get("destination_name").getAsString());
        assertEquals("pending", sent.get("travel_status").getAsString());
        assertEquals(3, sent.get("travel_days").getAsInt());
        assertEquals("沿江之电拍日落", sent.get("destination_summary").getAsString());
        assertEquals("沿江之电拍日落", sent.get("description").getAsString());

        assertNotNull(created);
        assertEquals(42, created.getId());
        assertEquals("镰仓江之电三日巡礼", created.getPlanName());
        assertEquals("日本镰仓", created.getDestinationName());
        assertEquals(3, created.getTravelDays());
        assertEquals("pending", created.getTravelStatus());
        assertEquals("沿江之电拍日落", created.getDestinationSummary());
    }

    @Test
    public void createTravelPlan_handlesSuccessTrueEnvelopeAndOptionalStartDate() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"code\":201,\"message\":\"created\",\"data\":{\"id\":55,\"plan_name\":\"京都吹响巡礼\",\"destination_name\":\"宇治\",\"start_date\":\"2026-05-01\",\"travel_days\":2,\"travel_status\":\"pending\"}}"));

        TourInfoApiClient.TravelPlanCreatePayload payload = new TourInfoApiClient.TravelPlanCreatePayload()
                .put("plan_name", "京都吹响巡礼")
                .put("destination_name", "宇治")
                .startDate("2026-05-01")
                .travelDays(2);

        TourTravelPlanResult created = awaitSuccess(
                callback -> client.createTravelPlan(payload, "token-uji", callback)
        );
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);

        assertNotNull(request);
        assertEquals("POST", request.getMethod());
        assertEquals("/api/admin/travel-plans", request.getPath());
        assertEquals("Bearer token-uji", request.getHeader("Authorization"));

        JsonObject sent = JsonParser.parseString(request.getBody().readUtf8()).getAsJsonObject();
        assertEquals("pending", sent.get("travel_status").getAsString());
        assertEquals("2026-05-01", sent.get("start_date").getAsString());
        assertEquals(2, sent.get("travel_days").getAsInt());
        assertFalse(sent.has("destination_summary"));

        assertNotNull(created);
        assertEquals(55, created.getId());
        assertEquals("京都吹响巡礼", created.getPlanName());
        assertEquals("宇治", created.getDestinationName());
        assertEquals("2026-05-01", created.getStartDate());
        assertEquals(2, created.getTravelDays());
        assertEquals("pending", created.getTravelStatus());
    }

    @Test
    public void createTravelPlan_rejectsMissingTokenOrRequiredFieldsBeforeNetwork() throws Exception {
        TourInfoApiClient.TravelPlanCreatePayload validPayload = new TourInfoApiClient.TravelPlanCreatePayload()
                .planName("东京巡礼")
                .destinationName("东京");
        Exception tokenError = awaitFailure(callback -> client.createTravelPlan(validPayload, "  ", callback));
        assertTrue(tokenError instanceof IllegalArgumentException);

        TourInfoApiClient.TravelPlanCreatePayload missingName = new TourInfoApiClient.TravelPlanCreatePayload()
                .destinationName("东京");
        Exception nameError = awaitFailure(callback -> client.createTravelPlan(missingName, "token-1", callback));
        assertTrue(nameError instanceof IllegalArgumentException);

        TourInfoApiClient.TravelPlanCreatePayload missingDest = new TourInfoApiClient.TravelPlanCreatePayload()
                .planName("东京巡礼");
        Exception destError = awaitFailure(callback -> client.createTravelPlan(missingDest, "token-1", callback));
        assertTrue(destError instanceof IllegalArgumentException);

        assertEquals(0, server.getRequestCount());
    }

    @Test
    public void createTravelPlan_handlesNonZeroCodeBusinessErrorAndHttp401Error() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":400,\"message\":\"计划名称不能为空\",\"data\":null}"));

        TourInfoApiClient.TravelPlanCreatePayload payload = new TourInfoApiClient.TravelPlanCreatePayload()
                .planName("测试计划")
                .destinationName("东京");
        Exception bizError = awaitFailure(callback -> client.createTravelPlan(payload, "token-1", callback));
        assertTrue(bizError instanceof IllegalStateException);
        assertEquals("计划名称不能为空", bizError.getMessage());

        server.enqueue(new MockResponse()
                .setResponseCode(401)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"code\":401,\"message\":\"登录已过期\"}"));

        Exception authError = awaitFailure(callback -> client.createTravelPlan(payload, "expired-token", callback));
        assertTrue(authError instanceof IOException);
        assertEquals("登录已过期", authError.getMessage());
    }

    private TourTravelPlanResult awaitSuccess(ClientCall call) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<TourTravelPlanResult> data = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        call.invoke(new TourInfoApiClient.ApiCallback<TourTravelPlanResult>() {
            @Override
            public void onSuccess(TourTravelPlanResult value) {
                data.set(value);
                latch.countDown();
            }

            @Override
            public void onFailure(Exception exception) {
                error.set(exception);
                latch.countDown();
            }
        });
        assertTrue("callback timed out", latch.await(5, TimeUnit.SECONDS));
        if (error.get() != null) {
            fail("expected success but got failure: " + error.get().getMessage());
        }
        return data.get();
    }

    private Exception awaitFailure(ClientCall call) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Exception> error = new AtomicReference<>();
        call.invoke(new TourInfoApiClient.ApiCallback<TourTravelPlanResult>() {
            @Override
            public void onSuccess(TourTravelPlanResult value) {
                latch.countDown();
            }

            @Override
            public void onFailure(Exception exception) {
                error.set(exception);
                latch.countDown();
            }
        });
        assertTrue("callback timed out", latch.await(5, TimeUnit.SECONDS));
        assertNotNull("expected failure callback", error.get());
        return error.get();
    }

    private interface ClientCall {
        void invoke(TourInfoApiClient.ApiCallback<TourTravelPlanResult> callback);
    }
}
