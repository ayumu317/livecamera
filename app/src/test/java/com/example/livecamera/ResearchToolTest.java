package com.example.livecamera;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Collections;
import java.util.List;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import static org.junit.Assert.*;

public class ResearchToolTest {
    @Test public void lookupOnlySendsNamedPublicPlaceAndFocus() throws Exception {
        try (MockWebServer server=new MockWebServer()) {
            server.start();
            server.enqueue(new MockResponse().setBody("{\"success\":true,\"data\":{\"reply\":\"资料 [来源 · example.org](https://example.org/place)\"}}"));
            TourAgentApiClient c=new TourAgentApiClient(null,server.url("/").toString());
            PilgrimageResearchTool tool=new PilgrimageResearchTool(c,"私有上下文，神田明神有哪些动画？","",null,
                new TourAgentApiClient.StreamCallback(){
                    public boolean routeActive(){return false;}
                    public void onStage(String s){}
                    public void onDelta(String s){}
                    public void onComplete(TourAgentModels.AgentTurnResult result){}
                    public void onFailure(Exception error){throw new AssertionError(error);}
                    public void onCard(TourAgentModels.AgentCard card){}
                });
            JsonObject args=new JsonObject();
            args.addProperty("place","神田明神");
            args.addProperty("focus","scenes");
            assertTrue(tool.execute(args).contains("example.org"));
            okhttp3.mockwebserver.RecordedRequest req=server.takeRequest();
            assertEquals("/api/app/agent/research",req.getPath());
            assertEquals(args,JsonParser.parseString(req.getBody().readUtf8()));
            assertTrue(tool.references().contains("来源 · example.org"));
            assertFalse(PilgrimageResearchTool.accepts("神田明神","别处","东京站"));
            assertFalse(PilgrimageResearchTool.accepts("我家神社","我家神社",""));
            assertEquals("",ResearchLinks.publisher("http://example.org/a"));
            assertEquals("",ResearchLinks.publisher("https://account@example.org/"));
        }
    }

    @Test public void directTurnCanRequestWebEvidenceWithoutAnyWriteTools() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(new MockResponse().setHeader("Content-Type","application/json").setBody(
                    "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"tool_calls\":[{\"id\":\"call_1\",\"type\":\"function\",\"function\":{\"name\":\"search_pilgrimage_web\",\"arguments\":\"{\\\"place\\\":\\\"神田明神\\\",\\\"focus\\\":\\\"scenes\\\"}\"}}]},\"finish_reason\":\"tool_calls\"}]}"));
            server.enqueue(new MockResponse().setBody("{\"success\":true,\"data\":{\"reply\":\"地点关联 [来源 · example.org](https://example.org/1)\"}}"));
            server.enqueue(new MockResponse().setHeader("Content-Type","application/json")
                    .setBody("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"找到公开资料\"},\"finish_reason\":\"stop\"}]}"));
            TourAgentApiClient client = new TourAgentApiClient(null, server.url("/").toString());
            AgentModelSettings.ResolvedEndpoint ep = new AgentModelSettings.ResolvedEndpoint(
                    AgentModelSettings.PROVIDER_OPENCODE_GO, "test model", server.url("/v1").toString(),
                    "model", AgentModelSettings.PROTOCOL_OPENAI_CHAT, "test-only", "medium", true,false,300000);
            java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.atomic.AtomicReference<String> result = new java.util.concurrent.atomic.AtomicReference<>();
            client.sendMessageWithEndpoint("turn","神田明神有哪些作品？","",Collections.emptyList(),
                    TourAgentModels.AgentContextSnapshot.empty(),null,null,false,null,"anon",ep,null,
                    new TourAgentApiClient.StreamCallback() {
                        public boolean routeActive(){return false;}
                        public void onStage(String label) {}
                        public void onDelta(String text) {}
                        public void onCard(TourAgentModels.AgentCard card) {}
                        public void onComplete(TourAgentModels.AgentTurnResult answer) {result.set(answer.reply);done.countDown();}
                        public void onFailure(Exception e) {result.set(e.toString());done.countDown();}
                    });
            assertTrue(done.await(12,java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(result.get(),result.get().contains("找到公开资料") && result.get().contains("https://example.org/1"));
            JsonObject first=JsonParser.parseString(server.takeRequest().getBody().readUtf8()).getAsJsonObject();
            assertEquals(1,first.getAsJsonArray("tools").size());
            assertEquals("/api/app/agent/research",server.takeRequest().getPath());
            assertTrue(server.takeRequest().getBody().readUtf8().contains("地点关联"));
        }
    }

    @Test public void lateMatchesKeepCorrectionsAndDoNotPromoteScenes() {
        AnimeCandidateGroups.Work manual=new AnimeCandidateGroups.Work("lovelive","",Collections.emptyList());
        JsonObject data=JsonParser.parseString("{\"anime_candidates\":[{\"name_cn\":\"冬日\",\"landmark_relation\":\"web_search\",\"bangumi_subject_id\":54,\"research_status\":\"cross_checked\",\"landmark_source_url\":\"https://example.org/page\",\"research_links\":[\"https://example.org/page\",\"https://other.org/show\",\"file:///tmp/f\"]}]}").getAsJsonObject();
        List<AnimeCandidateGroups.Work> hits=AnimeCandidateGroups.parse(data);
        List<AnimeCandidateGroups.Work> r=AnimeCandidateGroups.mergeResearch(Collections.singletonList(manual),hits,"lovelive");
        r=AnimeCandidateGroups.mergeResearch(r,hits,"lovelive");
        assertEquals(2,r.size());
        assertSame(manual,r.get(0));
        assertEquals(2,r.get(1).sources.size());
        assertTrue(r.get(1).landmarkEvidenceLabel().contains("多来源"));
        assertFalse(r.get(1).hasLandmarkSceneEvidence());
    }
}
