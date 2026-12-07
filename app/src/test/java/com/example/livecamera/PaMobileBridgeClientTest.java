package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/**
 * End-to-end wire contract tests for Personal Agent Stage C read-only mobile bridge
 * matching D:/codex/pa/.work/mobile-stage-c-20261130/checkout/lib/mobile/{protocol,relay}.js.
 */
public class PaMobileBridgeClientTest {

    private static final String DEMO_CREDENTIAL = "xunli_account_bearer_demo_value";
    private static final String DEMO_DEVICE_ID = "11111111-2222-4333-8444-555555555555";
    private static final String DEMO_CODE_43 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijk012345";
    private static final String DEMO_CHALLENGE_43 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefg";
    private static final String DEMO_SESSION_43 = "zyxwvutsrqponmlkjihgfedcba9876543210ABCDEFG";

    private MockWebServer server;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
    }

    @After
    public void tearDown() throws Exception {
        if (server != null) {
            server.shutdown();
        }
    }

    @Test
    public void pairDevice_sendsExactThreeKeysAndValidP256SpkiPublicKey() throws Exception {
        PaDeviceKeyStore.InMemoryP256Signer signer = new PaDeviceKeyStore.InMemoryP256Signer();
        server.enqueue(new MockResponse()
                .setResponseCode(201)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"deviceId\":\"" + DEMO_DEVICE_ID + "\"}"));

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> deviceIdRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();

        client.pairDevice(DEMO_CREDENTIAL, DEMO_CODE_43, "OnePlus PJZ110", signer, new PaMobileBridgeClient.ApiCallback<String>() {
            @Override
            public void onSuccess(@NonNull String data) {
                deviceIdRef.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                errRef.set(error);
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errRef.get());
        assertEquals(DEMO_DEVICE_ID, deviceIdRef.get());

        RecordedRequest req = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(req);
        assertEquals("POST", req.getMethod());
        assertEquals("/api/app/agent/pa/v1/pair", req.getPath());
        assertEquals("Bearer " + DEMO_CREDENTIAL, req.getHeader("Authorization"));
        assertTrue(req.getHeader("Content-Type").startsWith("application/json"));

        JsonObject body = JsonParser.parseString(req.getBody().readUtf8()).getAsJsonObject();
        assertEquals(3, body.size());
        assertEquals(DEMO_CODE_43, body.get("code").getAsString());
        assertEquals("OnePlus PJZ110", body.get("label").getAsString());
        String pubKeyB64 = body.get("publicKey").getAsString();
        assertTrue("SPKI base64url must match relay regex: " + pubKeyB64,
                pubKeyB64.matches("^[A-Za-z0-9_-]{100,180}$"));

        // Verify public key decodes cleanly as X.509 SPKI EC key
        PublicKey parsed = KeyFactory.getInstance("EC")
                .generatePublic(new X509EncodedKeySpec(PaMobileModels.base64UrlDecode(pubKeyB64)));
        assertEquals("EC", parsed.getAlgorithm());
    }

    @Test
    public void fetchTasks_performsChallengeEcdsaProofSessionAndParsesProjection() throws Exception {
        PaDeviceKeyStore.InMemoryP256Signer signer = new PaDeviceKeyStore.InMemoryP256Signer();

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"challenge\":\"" + DEMO_CHALLENGE_43 + "\",\"expiresAt\":\"2099-01-01T00:01:00.000Z\"}"));
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"deviceSession\":\"" + DEMO_SESSION_43 + "\",\"expiresAt\":\"2099-01-01T00:15:00.000Z\"}"));
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"online\":true,\"revision\":8,\"tasks\":[{\"id\":\"task-abc-1\",\"title\":\"东京巡礼总结\",\"phase\":\"completed\",\"updatedAt\":\"2026-11-30T07:00:00.000Z\",\"resultAvailable\":true}]}"));

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<PaMobileModels.PaTasksSnapshot> snapRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();

        client.fetchTasks(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, new PaMobileBridgeClient.ApiCallback<PaMobileModels.PaTasksSnapshot>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.PaTasksSnapshot data) {
                snapRef.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                errRef.set(error);
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errRef.get());
        PaMobileModels.PaTasksSnapshot snap = snapRef.get();
        assertNotNull(snap);
        assertTrue(snap.online);
        assertEquals(Long.valueOf(8L), snap.revision);
        assertEquals(1, snap.tasks.size());
        assertEquals("task-abc-1", snap.tasks.get(0).id);
        assertTrue(snap.tasks.get(0).resultAvailable);

        // Request 1: challenge ({} exact empty object)
        RecordedRequest r1 = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("/api/app/agent/pa/v1/devices/" + DEMO_DEVICE_ID + "/challenge", r1.getPath());
        assertEquals("{}", r1.getBody().readUtf8().trim());

        // Request 2: session with real verifiable ECDSA DER signature
        RecordedRequest r2 = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("/api/app/agent/pa/v1/devices/" + DEMO_DEVICE_ID + "/session", r2.getPath());
        JsonObject sessionReq = JsonParser.parseString(r2.getBody().readUtf8()).getAsJsonObject();
        assertEquals(2, sessionReq.size());
        assertEquals(DEMO_CHALLENGE_43, sessionReq.get("challenge").getAsString());
        String sigB64 = sessionReq.get("signature").getAsString();
        assertTrue("DER ECDSA signature base64url must match relay regex: " + sigB64,
                sigB64.matches("^[A-Za-z0-9_-]{80,110}$"));

        PublicKey pub = KeyFactory.getInstance("EC")
                .generatePublic(new X509EncodedKeySpec(PaMobileModels.base64UrlDecode(signer.getPublicKeySpkiBase64Url())));
        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(pub);
        verifier.update(("pa-mobile-device-session-v1\n" + DEMO_DEVICE_ID + "\n" + DEMO_CHALLENGE_43)
                .getBytes(StandardCharsets.UTF_8));
        assertTrue("ECDSA signature must verify against exact Stage C proof string",
                verifier.verify(PaMobileModels.base64UrlDecode(sigB64)));

        // Request 3: GET /tasks with X-PA-Device-Session header
        RecordedRequest r3 = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("/api/app/agent/pa/v1/tasks", r3.getPath());
        assertEquals(DEMO_SESSION_43, r3.getHeader("X-PA-Device-Session"));
    }

    @Test
    public void fetchTaskDetail_handlesUnreleasedNullAndPcOffline503AndSessionRetry() throws Exception {
        PaDeviceKeyStore.InMemoryP256Signer signer = new PaDeviceKeyStore.InMemoryP256Signer();

        // Initial session handshake
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"challenge\":\"" + DEMO_CHALLENGE_43 + "\",\"expiresAt\":\"2099-01-01T00:01:00.000Z\"}"));
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"deviceSession\":\"" + DEMO_SESSION_43 + "\",\"expiresAt\":\"2099-01-01T00:15:00.000Z\"}"));
        // First /tasks/task-1 returns 401 DEVICE_SESSION_REQUIRED -> triggers single automatic re-challenge
        server.enqueue(new MockResponse().setResponseCode(401).setHeader("Content-Type", "application/json")
                .setBody("{\"ok\":false,\"error\":{\"code\":\"DEVICE_SESSION_REQUIRED\"}}"));
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"challenge\":\"" + DEMO_CHALLENGE_43 + "\",\"expiresAt\":\"2099-01-01T00:02:00.000Z\"}"));
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"deviceSession\":\"" + DEMO_SESSION_43 + "\",\"expiresAt\":\"2099-01-01T00:16:00.000Z\"}"));
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"id\":\"task-1\",\"title\":\"待交付任务\",\"phase\":\"waiting_release\",\"updatedAt\":\"2026-11-30T07:05:00.000Z\",\"resultAvailable\":false,\"result\":null}"));
        // Second call returns 503 PC_OFFLINE
        server.enqueue(new MockResponse().setResponseCode(503).setHeader("Content-Type", "application/json")
                .setBody("{\"ok\":false,\"error\":{\"code\":\"PC_OFFLINE\"}}"));

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());

        CountDownLatch l1 = new CountDownLatch(1);
        AtomicReference<PaMobileModels.PaTaskProjection> d1 = new AtomicReference<>();
        AtomicReference<Exception> e1 = new AtomicReference<>();
        client.fetchTaskDetail(DEMO_CREDENTIAL, DEMO_DEVICE_ID, "task-1", signer, new PaMobileBridgeClient.ApiCallback<PaMobileModels.PaTaskProjection>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.PaTaskProjection data) {
                d1.set(data);
                l1.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                e1.set(error);
                l1.countDown();
            }
        });
        assertTrue(l1.await(5, TimeUnit.SECONDS));
        assertNull(e1.get());
        assertNotNull(d1.get());
        assertFalse(d1.get().resultAvailable);
        assertNull(d1.get().result);

        CountDownLatch l2 = new CountDownLatch(1);
        AtomicReference<Exception> e2 = new AtomicReference<>();
        client.fetchTaskDetail(DEMO_CREDENTIAL, DEMO_DEVICE_ID, "task-1", signer, new PaMobileBridgeClient.ApiCallback<PaMobileModels.PaTaskProjection>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.PaTaskProjection data) {
                l2.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                e2.set(error);
                l2.countDown();
            }
        });
        assertTrue(l2.await(5, TimeUnit.SECONDS));
        assertTrue(e2.get() instanceof PaMobileModels.PaApiException);
        assertTrue(((PaMobileModels.PaApiException) e2.get()).isPcOffline());
    }

    @Test
    public void openEventStream_parsesSnapshotKeepaliveReplaceAndDetectsSeqGap() throws Exception {
        PaDeviceKeyStore.InMemoryP256Signer signer = new PaDeviceKeyStore.InMemoryP256Signer();

        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"challenge\":\"" + DEMO_CHALLENGE_43 + "\",\"expiresAt\":\"2099-01-01T00:01:00.000Z\"}"));
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"deviceSession\":\"" + DEMO_SESSION_43 + "\",\"expiresAt\":\"2099-01-01T00:15:00.000Z\"}"));

        String sseStream = ""
                + "id: 0\n"
                + "event: snapshot\n"
                + "data: {\"seq\":0,\"online\":true,\"revision\":4,\"tasks\":[{\"id\":\"task-a\",\"title\":\"任务A\",\"phase\":\"running\",\"updatedAt\":\"2026-11-30T07:00:00.000Z\",\"resultAvailable\":false}]}\n\n"
                + ": keepalive\n\n"
                + "id: 1\n"
                + "event: item\n"
                + "data: {\"seq\":1,\"op\":\"replace\",\"online\":false,\"revision\":null,\"tasks\":[]}\n\n"
                + "id: 5\n"
                + "event: item\n"
                + "data: {\"seq\":5,\"op\":\"replace\",\"online\":true,\"revision\":9,\"tasks\":[]}\n\n";

        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream; charset=utf-8")
                .setBody(sseStream));

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());
        List<PaMobileModels.PaTasksSnapshot> snapshots = new ArrayList<>();
        CountDownLatch disconnectLatch = new CountDownLatch(1);
        AtomicBoolean reconnectRequested = new AtomicBoolean(false);

        PaMobileBridgeClient.StreamHandle handle = client.openEventStream(
                DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, new PaMobileBridgeClient.EventStreamListener() {
                    @Override
                    public void onConnected() {
                    }

                    @Override
                    public void onSnapshot(@NonNull PaMobileModels.PaTasksSnapshot snapshot, long seq) {
                        snapshots.add(snapshot);
                    }

                    @Override
                    public void onDisconnected(@Nullable Exception error, boolean shouldReconnect) {
                        reconnectRequested.set(shouldReconnect);
                        disconnectLatch.countDown();
                    }

                    @Override
                    public void onDeviceRevoked(@NonNull PaMobileModels.PaApiException error) {
                    }

                    @Override
                    public void onLoginRequired(@NonNull PaMobileModels.PaApiException error) {
                    }
                });

        assertTrue(disconnectLatch.await(5, TimeUnit.SECONDS));
        handle.close();

        assertEquals(2, snapshots.size());
        assertTrue(snapshots.get(0).online);
        assertEquals(1, snapshots.get(0).tasks.size());
        assertFalse(snapshots.get(1).online);
        assertEquals(0, snapshots.get(1).tasks.size());
        assertTrue("Sequence gap seq=5 after seq=1 must trigger reconnect", reconnectRequested.get());
    }

    @Test
    public void listAndRevokeDevices_parseAndDeleteCleanly() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"devices\":[{\"deviceId\":\"" + DEMO_DEVICE_ID + "\",\"label\":\"我的手机\",\"boundAt\":\"2026-11-30T07:00:00.000Z\"}]}"));
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"ok\":true}"));

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());

        CountDownLatch l1 = new CountDownLatch(1);
        AtomicReference<List<PaMobileModels.PaPairedDevice>> devicesRef = new AtomicReference<>();
        client.listDevices(DEMO_CREDENTIAL, new PaMobileBridgeClient.ApiCallback<List<PaMobileModels.PaPairedDevice>>() {
            @Override
            public void onSuccess(@NonNull List<PaMobileModels.PaPairedDevice> data) {
                devicesRef.set(data);
                l1.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                l1.countDown();
            }
        });
        assertTrue(l1.await(5, TimeUnit.SECONDS));
        assertNotNull(devicesRef.get());
        assertEquals(1, devicesRef.get().size());
        assertEquals("我的手机", devicesRef.get().get(0).label);

        CountDownLatch l2 = new CountDownLatch(1);
        AtomicBoolean revoked = new AtomicBoolean(false);
        client.revokeDevice(DEMO_CREDENTIAL, DEMO_DEVICE_ID, new PaMobileBridgeClient.ApiCallback<Boolean>() {
            @Override
            public void onSuccess(@NonNull Boolean data) {
                revoked.set(Boolean.TRUE.equals(data));
                l2.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                l2.countDown();
            }
        });
        assertTrue(l2.await(5, TimeUnit.SECONDS));
        assertTrue(revoked.get());

        server.takeRequest(2, TimeUnit.SECONDS); // GET /devices
        RecordedRequest delReq = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("DELETE", delReq.getMethod());
        assertEquals("/api/app/agent/pa/v1/devices/" + DEMO_DEVICE_ID, delReq.getPath());
    }

    @Test
    public void describePhase_coversAllTenPhasesWithDeEngineeredCopy() {
        List<String> allPhases = Arrays.asList(
                "observed", "queued", "running", "retry_wait", "waiting_review",
                "waiting_release", "completed", "failed", "interrupted", "cancelled"
        );
        for (String p : allPhases) {
            PaMobileModels.PhaseMeta meta = PaMobileModels.describePhase(p, "completed".equals(p));
            assertFalse(meta.label.isEmpty());
            assertFalse(meta.description.isEmpty());
            String combined = meta.label + meta.description;
            assertFalse(combined.contains("SQLite"));
            assertFalse(combined.contains("ECDSA"));
            assertFalse(combined.contains("Bearer"));
            assertFalse(combined.contains("SSE"));
        }
        PaMobileModels.PhaseMeta completedNoResult = PaMobileModels.describePhase("completed", false);
        assertTrue(completedNoResult.description.contains("等待桌面端确认发送正文"));
        PaMobileModels.PhaseMeta completedWithResult = PaMobileModels.describePhase("completed", true);
        assertTrue(completedWithResult.description.contains("已确认交付正文"));
    }

    @Test
    public void base64Url_roundTripsArbitraryBytesWithoutPadding() {
        byte[] sample = new byte[]{0, 1, 2, (byte) 0xFB, (byte) 0xFF, 42, 99, 127, (byte) 0x80};
        String encoded = PaMobileModels.base64UrlEncode(sample);
        assertFalse(encoded.contains("="));
        assertFalse(encoded.contains("+"));
        assertFalse(encoded.contains("/"));
        byte[] decoded = PaMobileModels.base64UrlDecode(encoded);
        assertTrue(Arrays.equals(sample, decoded));
    }

    private static final String DEMO_TICKET_43 = "TICKETabcdefghijklmnopqrstuvwxyz0123456789_";
    private static final String DEMO_REQUEST_ID = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee";
    private static final String DEMO_INPUT_ID = "12345678-1234-4123-8123-123456789abc";
    private static final String DEMO_QUESTION_ID = "22222222-3333-4444-8555-666666666666";
    private static final String DEMO_APPROVAL_ID = "33333333-4444-4555-8666-777777777777";
    private static final String DEMO_HASH_64 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String DEMO_PREVIEW_HASH_64 = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210";
    private static final String DEMO_BASELINE_OLD = "1111111111111111111111111111111111111111";
    private static final String DEMO_BASELINE_NEW = "2222222222222222222222222222222222222222";

    private void enqueueSessionHandshake() {
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"challenge\":\"" + DEMO_CHALLENGE_43 + "\",\"expiresAt\":\"2099-01-01T00:01:00.000Z\"}"));
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"deviceSession\":\"" + DEMO_SESSION_43 + "\",\"expiresAt\":\"2099-01-01T00:15:00.000Z\"}"));
    }

    @Test
    public void createEnrollmentTicket_sendsEmptyJsonWithAccountAuthAndParsesTicket() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(201)
                .setHeader("Content-Type", "application/json")
                .setBody("{\"ticket\":\"" + DEMO_TICKET_43 + "\",\"expiresAt\":\"2099-01-01T00:05:00.000Z\"}"));

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<PaMobileModels.EnrollmentTicket> ticketRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();

        client.createEnrollmentTicket(DEMO_CREDENTIAL, new PaMobileBridgeClient.ApiCallback<PaMobileModels.EnrollmentTicket>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.EnrollmentTicket data) {
                ticketRef.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                errRef.set(error);
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errRef.get());
        PaMobileModels.EnrollmentTicket ticket = ticketRef.get();
        assertNotNull(ticket);
        assertEquals(DEMO_TICKET_43, ticket.ticket);
        assertEquals("2099-01-01T00:05:00.000Z", ticket.expiresAt);
        assertTrue(ticket.expiresAtMs > 0L);
        assertFalse(ticket.isExpired(1_000L));

        RecordedRequest req = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(req);
        assertEquals("POST", req.getMethod());
        assertEquals("/api/app/agent/pa/v1/enrollment-ticket", req.getPath());
        assertEquals("Bearer " + DEMO_CREDENTIAL, req.getHeader("Authorization"));
        assertNull(req.getHeader("X-PA-Device-Session"));
        assertEquals("{}", req.getBody().readUtf8().trim());
    }

    @Test
    public void getManagement_parsesOnlineProjectsTasksControlsAndNeedsReplanActions() throws Exception {
        PaDeviceKeyStore.InMemoryP256Signer signer = new PaDeviceKeyStore.InMemoryP256Signer();
        enqueueSessionHandshake();

        String mgmtBody = "{"
                + "\"online\":true,"
                + "\"projects\":[{"
                + "\"id\":\"sample-project\","
                + "\"label\":\"示例项目\","
                + "\"profileHash\":\"" + DEMO_HASH_64 + "\","
                + "\"baseline\":\"" + DEMO_BASELINE_OLD + "\","
                + "\"path\":\"settings.json\","
                + "\"verify\":\"json-contract-v1\","
                + "\"localCommit\":true"
                + "}],"
                + "\"tasks\":[{"
                + "\"taskId\":\"task-alpha-1\","
                + "\"inputId\":\"" + DEMO_INPUT_ID + "\","
                + "\"stop\":true,"
                + "\"question\":{\"id\":\"" + DEMO_QUESTION_ID + "\",\"text\":\"是否继续更新配置？\"},"
                + "\"approval\":{\"id\":\"" + DEMO_APPROVAL_ID + "\",\"hash\":\"" + DEMO_PREVIEW_HASH_64 + "\","
                + "\"preview\":{\"action\":\"额外核对当前文件\",\"resource\":\"示例项目\",\"command\":\"json-contract-v1\","
                + "\"impact\":\"只读核对 settings.json\",\"baseline\":\"" + DEMO_BASELINE_OLD + "\",\"localCommit\":false}}"
                + "}],"
                + "\"actions\":[{"
                + "\"id\":\"" + DEMO_REQUEST_ID + "\","
                + "\"kind\":\"dispatch\","
                + "\"status\":\"needs_replan\","
                + "\"expiresAt\":\"2099-01-01T00:30:00.000Z\","
                + "\"preview\":{"
                + "\"action\":\"修复隔离仓库中的一个 JSON 文件\","
                + "\"resource\":\"示例项目\","
                + "\"command\":\"json-contract-v1\","
                + "\"impact\":\"需重新核对文件 settings.json。旧基线 " + DEMO_BASELINE_OLD + "，原仓 HEAD " + DEMO_BASELINE_NEW + "，隔离分支 HEAD " + DEMO_BASELINE_OLD + "。\","
                + "\"baseline\":\"" + DEMO_BASELINE_NEW + "\","
                + "\"localCommit\":true"
                + "},"
                + "\"previewHash\":null,"
                + "\"result\":null,"
                + "\"reason\":\"PROJECT_SCOPE_CHANGED\""
                + "}]"
                + "}";

        server.enqueue(new MockResponse().setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(mgmtBody));

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<PaMobileModels.ManagementSnapshot> snapRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();

        client.getManagement(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, new PaMobileBridgeClient.ApiCallback<PaMobileModels.ManagementSnapshot>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.ManagementSnapshot data) {
                snapRef.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                errRef.set(error);
                latch.countDown();
            }
        });

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull(errRef.get());
        PaMobileModels.ManagementSnapshot snap = snapRef.get();
        assertNotNull(snap);
        assertTrue(snap.online);

        assertEquals(1, snap.projects.size());
        PaMobileModels.AuthorizedProject proj = snap.projects.get(0);
        assertEquals("sample-project", proj.id);
        assertEquals("示例项目", proj.label);
        assertEquals(DEMO_HASH_64, proj.profileHash);
        assertEquals(DEMO_BASELINE_OLD, proj.baseline);
        assertEquals("settings.json", proj.path);
        assertEquals("json-contract-v1", proj.verify);
        assertTrue(proj.localCommit);
        assertEquals("11111111", proj.shortBaseline());

        assertEquals(1, snap.tasks.size());
        PaMobileModels.TaskControlItem task = snap.tasks.get(0);
        assertEquals("task-alpha-1", task.taskId);
        assertEquals(DEMO_INPUT_ID, task.inputId);
        assertTrue(task.stop);
        assertNotNull(task.question);
        assertEquals(DEMO_QUESTION_ID, task.question.questionId);
        assertEquals("是否继续更新配置？", task.question.text);
        assertNotNull(task.approval);
        assertEquals(DEMO_APPROVAL_ID, task.approval.approvalId);
        assertEquals(DEMO_PREVIEW_HASH_64, task.approval.previewHash);
        assertNotNull(task.approval.preview);
        assertEquals("json-contract-v1", task.approval.preview.command);
        assertEquals(1, task.approvals.size());

        assertEquals(1, snap.actions.size());
        PaMobileModels.MobileActionRecord act = snap.actions.get(0);
        assertEquals(DEMO_REQUEST_ID, act.requestId);
        assertEquals("dispatch", act.kind);
        assertEquals("needs_replan", act.status);
        assertTrue(act.needsReplan());
        assertFalse(act.isInProgress());
        assertEquals("项目基线已变化，请重选范围", act.stageLabel());
        assertEquals(DEMO_BASELINE_OLD, act.oldBaseline);
        assertEquals(DEMO_BASELINE_NEW, act.newBaseline);
        assertNotNull(act.baselineDiff);
        assertTrue(act.baselineDiff.contains(DEMO_BASELINE_OLD));
        assertEquals("PROJECT_SCOPE_CHANGED", act.reason);

        server.takeRequest(2, TimeUnit.SECONDS); // challenge
        server.takeRequest(2, TimeUnit.SECONDS); // session
        RecordedRequest mgmtReq = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("GET", mgmtReq.getMethod());
        assertEquals("/api/app/agent/pa/v1/management", mgmtReq.getPath());
        assertEquals("Bearer " + DEMO_CREDENTIAL, mgmtReq.getHeader("Authorization"));
        assertEquals(DEMO_SESSION_43, mgmtReq.getHeader("X-PA-Device-Session"));
    }

    @Test
    public void submitActions_sendExactOnlyKeysPayloadsForAllFourKinds() throws Exception {
        PaDeviceKeyStore.InMemoryP256Signer signer = new PaDeviceKeyStore.InMemoryP256Signer();
        enqueueSessionHandshake();

        for (String kind : Arrays.asList("answer", "stop", "approve", "dispatch")) {
            String status = "dispatch".equals(kind) ? "waiting_pc" : "ready";
            server.enqueue(new MockResponse().setResponseCode(200)
                    .setHeader("Content-Type", "application/json")
                    .setBody("{\"id\":\"" + DEMO_REQUEST_ID + "\",\"kind\":\"" + kind + "\",\"status\":\"" + status + "\","
                            + "\"expiresAt\":\"2099-01-01T00:30:00.000Z\",\"preview\":null,\"previewHash\":null,\"result\":null,\"reason\":null}"));
        }

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());

        // 1. answer
        PaMobileModels.MobileActionRecord answerRec = awaitCall(cb ->
                client.submitAnswerAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer,
                        DEMO_REQUEST_ID, "task-1", DEMO_INPUT_ID, DEMO_QUESTION_ID, "确认按方案一执行", cb));
        assertEquals("answer", answerRec.kind);
        assertEquals("ready", answerRec.status);

        // 2. stop
        PaMobileModels.MobileActionRecord stopRec = awaitCall(cb ->
                client.submitStopAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer,
                        DEMO_REQUEST_ID, "task-1", DEMO_INPUT_ID, cb));
        assertEquals("stop", stopRec.kind);

        // 3. approve (reject)
        PaMobileModels.MobileActionRecord approveRec = awaitCall(cb ->
                client.submitApproveAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer,
                        DEMO_REQUEST_ID, "task-1", DEMO_INPUT_ID, DEMO_APPROVAL_ID, DEMO_PREVIEW_HASH_64, false, cb));
        assertEquals("approve", approveRec.kind);

        // 4. dispatch
        PaMobileModels.MobileActionRecord dispatchRec = awaitCall(cb ->
                client.submitDispatchAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer,
                        DEMO_REQUEST_ID, "sample-project", DEMO_HASH_64, "把 limit 修正为 8", true, cb));
        assertEquals("dispatch", dispatchRec.kind);
        assertEquals("waiting_pc", dispatchRec.status);
        assertTrue(dispatchRec.isInProgress());

        server.takeRequest(2, TimeUnit.SECONDS); // challenge
        server.takeRequest(2, TimeUnit.SECONDS); // session

        // Verify exact JSON keys for answer
        RecordedRequest rAnswer = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("POST", rAnswer.getMethod());
        assertEquals("/api/app/agent/pa/v1/actions", rAnswer.getPath());
        JsonObject bAnswer = JsonParser.parseString(rAnswer.getBody().readUtf8()).getAsJsonObject();
        assertEquals(3, bAnswer.size());
        assertEquals(DEMO_REQUEST_ID, bAnswer.get("requestId").getAsString());
        assertEquals("answer", bAnswer.get("kind").getAsString());
        JsonObject pAnswer = bAnswer.getAsJsonObject("payload");
        assertEquals(4, pAnswer.size());
        assertEquals("task-1", pAnswer.get("taskId").getAsString());
        assertEquals(DEMO_INPUT_ID, pAnswer.get("inputId").getAsString());
        assertEquals(DEMO_QUESTION_ID, pAnswer.get("questionId").getAsString());
        assertEquals("确认按方案一执行", pAnswer.get("answer").getAsString());

        // Verify exact JSON keys for stop
        RecordedRequest rStop = server.takeRequest(2, TimeUnit.SECONDS);
        JsonObject bStop = JsonParser.parseString(rStop.getBody().readUtf8()).getAsJsonObject();
        assertEquals(3, bStop.size());
        assertEquals("stop", bStop.get("kind").getAsString());
        JsonObject pStop = bStop.getAsJsonObject("payload");
        assertEquals(2, pStop.size());
        assertEquals("task-1", pStop.get("taskId").getAsString());
        assertEquals(DEMO_INPUT_ID, pStop.get("inputId").getAsString());

        // Verify exact JSON keys for approve
        RecordedRequest rApprove = server.takeRequest(2, TimeUnit.SECONDS);
        JsonObject bApprove = JsonParser.parseString(rApprove.getBody().readUtf8()).getAsJsonObject();
        assertEquals(3, bApprove.size());
        assertEquals("approve", bApprove.get("kind").getAsString());
        JsonObject pApprove = bApprove.getAsJsonObject("payload");
        assertEquals(5, pApprove.size());
        assertEquals("task-1", pApprove.get("taskId").getAsString());
        assertEquals(DEMO_INPUT_ID, pApprove.get("inputId").getAsString());
        assertEquals(DEMO_APPROVAL_ID, pApprove.get("approvalId").getAsString());
        assertEquals(DEMO_PREVIEW_HASH_64, pApprove.get("previewHash").getAsString());
        assertEquals("reject", pApprove.get("decision").getAsString());

        // Verify exact JSON keys for dispatch
        RecordedRequest rDispatch = server.takeRequest(2, TimeUnit.SECONDS);
        JsonObject bDispatch = JsonParser.parseString(rDispatch.getBody().readUtf8()).getAsJsonObject();
        assertEquals(3, bDispatch.size());
        assertEquals("dispatch", bDispatch.get("kind").getAsString());
        JsonObject pDispatch = bDispatch.getAsJsonObject("payload");
        assertEquals(4, pDispatch.size());
        assertEquals("sample-project", pDispatch.get("profileId").getAsString());
        assertEquals(DEMO_HASH_64, pDispatch.get("profileHash").getAsString());
        assertEquals("把 limit 修正为 8", pDispatch.get("text").getAsString());
        assertTrue(pDispatch.get("localCommit").getAsBoolean());
    }

    @Test
    public void dispatchLifecycle_waitingPcToRequiresConfirmationToAppliedWithReceipt() throws Exception {
        PaDeviceKeyStore.InMemoryP256Signer signer = new PaDeviceKeyStore.InMemoryP256Signer();
        enqueueSessionHandshake();

        // 1. GET /actions/{id} -> waiting_pc
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"id\":\"" + DEMO_REQUEST_ID + "\",\"kind\":\"dispatch\",\"status\":\"waiting_pc\","
                        + "\"expiresAt\":\"2099-01-01T00:30:00.000Z\",\"preview\":null,\"previewHash\":null,\"result\":null,\"reason\":null}"));
        // 2. GET /actions/{id} -> requires_confirmation with preview + previewHash
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"id\":\"" + DEMO_REQUEST_ID + "\",\"kind\":\"dispatch\",\"status\":\"requires_confirmation\","
                        + "\"expiresAt\":\"2099-01-01T00:30:00.000Z\","
                        + "\"preview\":{\"action\":\"修复隔离仓库中的单个文件\",\"resource\":\"示例项目\",\"command\":\"json-contract-v1\","
                        + "\"impact\":\"只改 settings.json，不推送不发布\",\"baseline\":\"" + DEMO_BASELINE_OLD + "\",\"localCommit\":true},"
                        + "\"previewHash\":\"" + DEMO_PREVIEW_HASH_64 + "\",\"result\":null,\"reason\":null}"));
        // 3. POST /actions/{id}/confirm -> ready
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"id\":\"" + DEMO_REQUEST_ID + "\",\"kind\":\"dispatch\",\"status\":\"ready\","
                        + "\"expiresAt\":\"2099-01-01T00:30:00.000Z\","
                        + "\"preview\":{\"action\":\"修复隔离仓库中的单个文件\",\"resource\":\"示例项目\",\"command\":\"json-contract-v1\","
                        + "\"impact\":\"只改 settings.json，不推送不发布\",\"baseline\":\"" + DEMO_BASELINE_OLD + "\",\"localCommit\":true},"
                        + "\"previewHash\":\"" + DEMO_PREVIEW_HASH_64 + "\",\"result\":null,\"reason\":null}"));
        // 4. GET /actions/{id} -> applied with receipt
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"id\":\"" + DEMO_REQUEST_ID + "\",\"kind\":\"dispatch\",\"status\":\"applied\","
                        + "\"expiresAt\":\"2099-01-01T00:30:00.000Z\","
                        + "\"preview\":{\"action\":\"修复隔离仓库中的单个文件\",\"resource\":\"示例项目\",\"command\":\"json-contract-v1\","
                        + "\"impact\":\"只改 settings.json，不推送不发布\",\"baseline\":\"" + DEMO_BASELINE_OLD + "\",\"localCommit\":true},"
                        + "\"previewHash\":\"" + DEMO_PREVIEW_HASH_64 + "\","
                        + "\"result\":{\"ok\":true,\"code\":\"DISPATCHED\",\"taskId\":\"task-remote-42\"},\"reason\":null}"));

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());

        PaMobileModels.MobileActionRecord s1 = awaitCall(cb ->
                client.getAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, DEMO_REQUEST_ID, cb));
        assertEquals("waiting_pc", s1.status);
        assertEquals("等待电脑", s1.stageLabel());
        assertTrue(s1.isInProgress());
        assertFalse(s1.needsConfirmation());

        PaMobileModels.MobileActionRecord s2 = awaitCall(cb ->
                client.getAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, DEMO_REQUEST_ID, cb));
        assertEquals("requires_confirmation", s2.status);
        assertEquals("请重新确认", s2.stageLabel());
        assertTrue(s2.needsConfirmation());
        assertFalse(s2.isInProgress());
        assertEquals(DEMO_PREVIEW_HASH_64, s2.previewHash);
        assertNotNull(s2.preview);
        assertEquals("示例项目", s2.preview.resource);
        assertTrue(s2.preview.localCommit);

        PaMobileModels.MobileActionRecord s3 = awaitCall(cb ->
                client.confirmAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, DEMO_REQUEST_ID, DEMO_PREVIEW_HASH_64, cb));
        assertEquals("ready", s3.status);
        assertEquals("电脑处理中", s3.stageLabel());
        assertTrue(s3.isInProgress());

        PaMobileModels.MobileActionRecord s4 = awaitCall(cb ->
                client.getAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, DEMO_REQUEST_ID, cb));
        assertEquals("applied", s4.status);
        assertEquals("已经应用", s4.stageLabel());
        assertTrue(s4.isTerminal());
        assertFalse(s4.isInProgress());
        assertNotNull(s4.receipt);
        assertTrue(s4.receipt.ok);
        assertEquals("DISPATCHED", s4.receipt.code);
        assertEquals("task-remote-42", s4.receipt.taskId);

        server.takeRequest(2, TimeUnit.SECONDS); // challenge
        server.takeRequest(2, TimeUnit.SECONDS); // session
        RecordedRequest g1 = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("GET", g1.getMethod());
        assertEquals("/api/app/agent/pa/v1/actions/" + DEMO_REQUEST_ID, g1.getPath());
        server.takeRequest(2, TimeUnit.SECONDS); // g2
        RecordedRequest confirmReq = server.takeRequest(2, TimeUnit.SECONDS);
        assertEquals("POST", confirmReq.getMethod());
        assertEquals("/api/app/agent/pa/v1/actions/" + DEMO_REQUEST_ID + "/confirm", confirmReq.getPath());
        JsonObject confirmBody = JsonParser.parseString(confirmReq.getBody().readUtf8()).getAsJsonObject();
        assertEquals(1, confirmBody.size());
        assertEquals(DEMO_PREVIEW_HASH_64, confirmBody.get("previewHash").getAsString());
    }

    @Test
    public void managementErrors_handles409CodesAndSingle401AutoRechallenge() throws Exception {
        PaDeviceKeyStore.InMemoryP256Signer signer = new PaDeviceKeyStore.InMemoryP256Signer();

        // 1. Single 401 DEVICE_SESSION_REQUIRED auto-rechallenge on GET /management
        enqueueSessionHandshake();
        server.enqueue(new MockResponse().setResponseCode(401).setHeader("Content-Type", "application/json")
                .setBody("{\"ok\":false,\"error\":{\"code\":\"DEVICE_SESSION_REQUIRED\"}}"));
        enqueueSessionHandshake();
        server.enqueue(new MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("{\"online\":false,\"projects\":[],\"tasks\":[],\"actions\":[]}"));

        // 2. Four HTTP 409 conflict codes on management/action endpoints
        String[] conflictCodes = {
                PaMobileModels.ERR_PREVIEW_CHANGED,
                PaMobileModels.ERR_CONTROL_NOT_CURRENT,
                PaMobileModels.ERR_PROJECT_SCOPE_CHANGED,
                PaMobileModels.ERR_REQUEST_ID_CONFLICT
        };
        for (String code : conflictCodes) {
            server.enqueue(new MockResponse().setResponseCode(409).setHeader("Content-Type", "application/json")
                    .setBody("{\"ok\":false,\"error\":{\"code\":\"" + code + "\"}}"));
        }

        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());

        PaMobileModels.ManagementSnapshot snap = awaitCall(cb ->
                client.getManagement(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, cb));
        assertFalse(snap.online);

        PaMobileModels.PaApiException e1 = awaitActionError(cb ->
                client.confirmAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, DEMO_REQUEST_ID, DEMO_PREVIEW_HASH_64, cb));
        assertEquals(409, e1.httpStatus);
        assertEquals(PaMobileModels.ERR_PREVIEW_CHANGED, e1.errorCode);
        assertTrue(e1.isConflict());
        assertTrue(e1.isPreviewChanged());
        assertFalse(e1.userMessage.isEmpty());

        PaMobileModels.PaApiException e2 = awaitActionError(cb ->
                client.submitStopAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, DEMO_REQUEST_ID, "task-1", DEMO_INPUT_ID, cb));
        assertEquals(409, e2.httpStatus);
        assertEquals(PaMobileModels.ERR_CONTROL_NOT_CURRENT, e2.errorCode);
        assertTrue(e2.isControlNotCurrent());

        PaMobileModels.PaApiException e3 = awaitActionError(cb ->
                client.submitDispatchAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer,
                        DEMO_REQUEST_ID, "sample-project", DEMO_HASH_64, "fix", false, cb));
        assertEquals(409, e3.httpStatus);
        assertEquals(PaMobileModels.ERR_PROJECT_SCOPE_CHANGED, e3.errorCode);
        assertTrue(e3.isProjectScopeChanged());

        PaMobileModels.PaApiException e4 = awaitActionError(cb ->
                client.submitStopAction(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, DEMO_REQUEST_ID, "task-1", DEMO_INPUT_ID, cb));
        assertEquals(409, e4.httpStatus);
        assertEquals(PaMobileModels.ERR_REQUEST_ID_CONFLICT, e4.errorCode);
        assertTrue(e4.isRequestIdConflict());
    }

    @Test
    public void actionStageAndFriendlyErrorCopy_isDeEngineeredAndAccurate() {
        assertEquals("等待电脑", PaMobileModels.actionStageLabel("waiting_pc"));
        assertEquals("请重新确认", PaMobileModels.actionStageLabel("requires_confirmation"));
        assertEquals("电脑处理中", PaMobileModels.actionStageLabel("ready"));
        assertEquals("电脑处理中", PaMobileModels.actionStageLabel("applying"));
        assertEquals("已经应用", PaMobileModels.actionStageLabel("applied"));
        assertEquals("项目基线已变化，请重选范围", PaMobileModels.actionStageLabel("needs_replan"));
        assertEquals("已过期", PaMobileModels.actionStageLabel("expired"));
        assertEquals("设备授权已撤销", PaMobileModels.actionStageLabel("revoked"));
        assertEquals("已拒绝", PaMobileModels.actionStageLabel("rejected"));

        assertTrue(PaMobileModels.isActionInProgress("waiting_pc"));
        assertTrue(PaMobileModels.isActionInProgress("ready"));
        assertTrue(PaMobileModels.isActionInProgress("applying"));
        assertFalse(PaMobileModels.isActionInProgress("requires_confirmation"));
        assertFalse(PaMobileModels.isActionInProgress("applied"));
        assertTrue(PaMobileModels.isActionNeedsConfirmation("requires_confirmation"));
        assertTrue(PaMobileModels.isActionNeedsReplan("needs_replan"));

        String generatedId = PaMobileBridgeClient.newRequestId();
        assertTrue("Generated requestId must match relay lowercase UUID regex: " + generatedId,
                generatedId.matches("^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$"));

        List<String> errorCodes = Arrays.asList(
                PaMobileModels.ERR_PREVIEW_CHANGED,
                PaMobileModels.ERR_CONTROL_NOT_CURRENT,
                PaMobileModels.ERR_PROJECT_SCOPE_CHANGED,
                PaMobileModels.ERR_REQUEST_ID_CONFLICT,
                PaMobileModels.ERR_ENROLLMENT_TICKET_INVALID,
                PaMobileModels.ERR_ENROLLMENT_TICKET_REQUIRED,
                PaMobileModels.ERR_DEVICE_LIMIT_REACHED,
                PaMobileModels.ERR_PC_RECONFIRM_REQUIRED,
                PaMobileModels.ERR_LOCAL_COMMIT_NOT_ALLOWED,
                PaMobileModels.ERR_ACTION_QUEUE_FULL,
                PaMobileModels.ERR_INSTALLATION_ALREADY_BOUND
        );
        List<String> forbidden = Arrays.asList(
                "SQLite", "ECDSA", "SSE", "Bearer", "Nonce", "JSON", "API", "HTTP", "SHA-1", "UUID"
        );
        for (String code : errorCodes) {
            String msg = PaMobileModels.friendlyError(code, "");
            assertFalse("Error message should not be empty for " + code, msg.isEmpty());
            for (String term : forbidden) {
                assertFalse("Copy for " + code + " must not expose " + term + ": " + msg, msg.contains(term));
            }
        }
    }

    private interface CallbackInvoker<T> {
        void invoke(PaMobileBridgeClient.ApiCallback<T> callback);
    }

    private <T> T awaitCall(CallbackInvoker<T> invoker) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> resultRef = new AtomicReference<>();
        AtomicReference<Exception> errRef = new AtomicReference<>();
        invoker.invoke(new PaMobileBridgeClient.ApiCallback<T>() {
            @Override
            public void onSuccess(@NonNull T data) {
                resultRef.set(data);
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                errRef.set(error);
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertNull("Unexpected error: " + errRef.get(), errRef.get());
        assertNotNull(resultRef.get());
        return resultRef.get();
    }

    private PaMobileModels.PaApiException awaitActionError(
            CallbackInvoker<PaMobileModels.MobileActionRecord> invoker
    ) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Exception> errRef = new AtomicReference<>();
        invoker.invoke(new PaMobileBridgeClient.ApiCallback<PaMobileModels.MobileActionRecord>() {
            @Override
            public void onSuccess(@NonNull PaMobileModels.MobileActionRecord data) {
                latch.countDown();
            }

            @Override
            public void onFailure(@NonNull Exception error) {
                errRef.set(error);
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertTrue("Expected PaApiException but got: " + errRef.get(),
                errRef.get() instanceof PaMobileModels.PaApiException);
        return (PaMobileModels.PaApiException) errRef.get();
    }

    @Test
    public void ensureDeviceSession_coalescesConcurrentHandshakesIntoSingleChallenge() throws Exception {
        enqueueSessionHandshake();
        PaMobileBridgeClient client = new PaMobileBridgeClient(null, server.url("/").toString());
        PaDeviceKeyStore.InMemoryP256Signer signer = new PaDeviceKeyStore.InMemoryP256Signer();

        CountDownLatch latch = new CountDownLatch(3);
        List<String> receivedSessions = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        List<Exception> errors = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        PaMobileBridgeClient.ApiCallback<PaMobileModels.PaDeviceSession> cb =
                new PaMobileBridgeClient.ApiCallback<PaMobileModels.PaDeviceSession>() {
                    @Override
                    public void onSuccess(@NonNull PaMobileModels.PaDeviceSession data) {
                        receivedSessions.add(data.deviceSession);
                        latch.countDown();
                    }

                    @Override
                    public void onFailure(@NonNull Exception error) {
                        errors.add(error);
                        latch.countDown();
                    }
                };

        client.ensureDeviceSession(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, false, cb);
        client.ensureDeviceSession(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, false, cb);
        client.ensureDeviceSession(DEMO_CREDENTIAL, DEMO_DEVICE_ID, signer, false, cb);

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertTrue("Expected no errors but got: " + errors, errors.isEmpty());
        assertEquals(3, receivedSessions.size());
        for (String s : receivedSessions) {
            assertEquals(DEMO_SESSION_43, s);
        }
        assertEquals(2, server.getRequestCount());
    }
}
