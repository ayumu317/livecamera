package com.example.livecamera;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Pure JVM unit tests for {@link PilgrimEvidenceCardHelper}.
 */
public class PilgrimEvidenceCardHelperTest {

    @Test
    public void classify_sceneRelationWithValidSubject_returnsSceneVerified() {
        PilgrimEvidenceCardHelper.EvidenceTier tier =
                PilgrimEvidenceCardHelper.classify("scene", "page_checked", 4201);
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.SCENE_VERIFIED, tier);
        assertEquals("剧集分镜证据", tier.label);
        assertEquals("✦ 剧集分镜证据", tier.chipText());

        AnimeCandidateGroups.Work work = new AnimeCandidateGroups.Work(
                "轻音少女", "けいおん!", Collections.emptyList(),
                1424, "scene", 5, "丰乡小学旧校舍", "cross_checked",
                Collections.singletonList("https://www.example.org/ep5")
        );
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.SCENE_VERIFIED,
                PilgrimEvidenceCardHelper.classify(work));
    }

    @Test
    public void classify_officialRelationsWithValidSubject_returnsEventOfficial() {
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.EVENT_OFFICIAL,
                PilgrimEvidenceCardHelper.classify("live", "", 101));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.EVENT_OFFICIAL,
                PilgrimEvidenceCardHelper.classify("collaboration", "snippet", 102));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.EVENT_OFFICIAL,
                PilgrimEvidenceCardHelper.classify("  PILGRIMAGE  ", "", 103));
        assertEquals("官方演出 / 联名", PilgrimEvidenceCardHelper.EvidenceTier.EVENT_OFFICIAL.label);
    }

    @Test
    public void classify_verifiedPublicSourcesWithValidSubject_returnsPublicCrossChecked() {
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PUBLIC_CROSS_CHECKED,
                PilgrimEvidenceCardHelper.classify("web_search", "cross_checked", 5000));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PUBLIC_CROSS_CHECKED,
                PilgrimEvidenceCardHelper.classify("web_search", "page_checked", 5001));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PUBLIC_CROSS_CHECKED,
                PilgrimEvidenceCardHelper.classify("web_search", "point_match", 5002));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PUBLIC_CROSS_CHECKED,
                PilgrimEvidenceCardHelper.classify("", "", 5003));
        assertEquals("多源地标资料", PilgrimEvidenceCardHelper.EvidenceTier.PUBLIC_CROSS_CHECKED.label);
    }

    @Test
    public void classify_missingSubjectOrPendingClue_returnsPendingClue() {
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PENDING_CLUE,
                PilgrimEvidenceCardHelper.classify("scene", "cross_checked", 0));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PENDING_CLUE,
                PilgrimEvidenceCardHelper.classify("live", "page_checked", -5));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PENDING_CLUE,
                PilgrimEvidenceCardHelper.classify("web_search", "snippet", 200));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PENDING_CLUE,
                PilgrimEvidenceCardHelper.classify("web_search", "", 200));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PENDING_CLUE,
                PilgrimEvidenceCardHelper.classify(null, null, 0));
        assertEquals(PilgrimEvidenceCardHelper.EvidenceTier.PENDING_CLUE,
                PilgrimEvidenceCardHelper.classify(null));
        assertEquals("线索待核实", PilgrimEvidenceCardHelper.EvidenceTier.PENDING_CLUE.label);
    }

    @Test
    public void extractHostBadges_deduplicatesAndFiltersUnsafeUrls() {
        List<String> urls = Arrays.asList(
                "https://www.screenpilgrimage.com/ja/title/hoshi/",
                "https://screenpilgrimage.com/ja/title/other/",
                "https://anime-tourism.jp/spot/123",
                "http://insecure.example.org/page",
                "https://secret@private.example.org/a",
                "https://host.example.org:8443/a",
                "file:///tmp/local",
                "",
                null
        );
        List<String> badges = PilgrimEvidenceCardHelper.extractHostBadges(urls);
        assertEquals(Arrays.asList("screenpilgrimage.com", "anime-tourism.jp"), badges);
        assertTrue(PilgrimEvidenceCardHelper.extractHostBadges(null).isEmpty());
        assertTrue(PilgrimEvidenceCardHelper.extractHostBadges(Collections.emptyList()).isEmpty());
        assertEquals("", PilgrimEvidenceCardHelper.extractHostBadge(null));
    }

    @Test
    public void formatSourcePillCaption_preservesResearchLinksCaptionContract() {
        List<String> single = Collections.singletonList("https://www.example.org/spot/1");
        String singleCaption = PilgrimEvidenceCardHelper.formatSourcePillCaption(single);
        assertEquals("✦ 查看来源 · example.org ↗", singleCaption);
        assertTrue(singleCaption.contains(ResearchLinks.caption(single)));

        List<String> multi = Arrays.asList(
                "https://example.org/1",
                "https://other.jp/2",
                "https://third.net/3"
        );
        String multiCaption = PilgrimEvidenceCardHelper.formatSourcePillCaption(multi);
        assertEquals("✦ 查看 3 条来源 ↗", multiCaption);
        assertTrue(multiCaption.contains(ResearchLinks.caption(multi)));

        assertEquals("", PilgrimEvidenceCardHelper.formatSourcePillCaption(null));
        assertEquals("", PilgrimEvidenceCardHelper.formatSourcePillCaption(Collections.emptyList()));
    }

    @Test
    public void formatUrlPreview_sanitizesPathAndRejectsUnsafeUrls() {
        assertEquals(
                "screenpilgrimage.com/ja/title/hoshi",
                PilgrimEvidenceCardHelper.formatUrlPreview("https://www.screenpilgrimage.com/ja/title/hoshi/?ref=1#top")
        );
        assertEquals(
                "example.org",
                PilgrimEvidenceCardHelper.formatUrlPreview("https://example.org/")
        );
        String veryLong = PilgrimEvidenceCardHelper.formatUrlPreview(
                "https://example.org/very/long/pilgrimage/evidence/path/that/exceeds/fifty/six/characters/easily"
        );
        assertTrue(veryLong.endsWith("…"));
        assertTrue(veryLong.length() <= 56);
        assertEquals("", PilgrimEvidenceCardHelper.formatUrlPreview("http://example.org/plain"));
        assertEquals("", PilgrimEvidenceCardHelper.formatUrlPreview("https://user:pass@example.org/p"));
        assertEquals("", PilgrimEvidenceCardHelper.formatUrlPreview(null));
    }

    @Test
    public void extractEndpointHost_handlesHttpHttpsWithoutLeakingCredentials() {
        assertEquals("opencode.ai",
                PilgrimEvidenceCardHelper.extractEndpointHost("https://opencode.ai/zen/go/v1"));
        assertEquals("api.deepseek.com",
                PilgrimEvidenceCardHelper.extractEndpointHost("https://www.api.deepseek.com/v1"));
        assertEquals("127.0.0.1",
                PilgrimEvidenceCardHelper.extractEndpointHost("http://127.0.0.1:8080/v1"));
        String host = PilgrimEvidenceCardHelper.extractEndpointHost("https://secret-key@api.example.com/v1");
        assertEquals("api.example.com", host);
        assertFalse(host.contains("secret"));
        assertEquals("", PilgrimEvidenceCardHelper.extractEndpointHost("ftp://files.example.com"));
        assertEquals("", PilgrimEvidenceCardHelper.extractEndpointHost("not a url"));
        assertEquals("", PilgrimEvidenceCardHelper.extractEndpointHost(null));
    }
}
