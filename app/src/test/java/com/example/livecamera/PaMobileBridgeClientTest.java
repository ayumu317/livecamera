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
}
