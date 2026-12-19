package com.example.livecamera;

import com.google.gson.Gson;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class WorkPlaceTest {
    private WorkPlace[] entries() throws Exception {
        return new Gson().fromJson(new String(Files.readAllBytes(
                Paths.get("src/main/assets/work_places.json")), "UTF-8"), WorkPlace[].class);
    }

    @Test public void filterByAliasAreaAndId() throws Exception {
        WorkPlace[] rows = entries();
        assertTrue(Arrays.stream(rows).anyMatch(r -> r.matches("东京","lovelive") && r.id == 49294));
        assertTrue(Arrays.stream(rows).anyMatch(r -> r.matches("东京","虹咲学园学园偶像同好会")));
        assertEquals(3, Arrays.stream(rows).filter(r -> r.matches("", "335579")).count());
        assertFalse(Arrays.stream(rows).anyMatch(r -> r.matches("京都","虹咲")));
    }

    @Test public void preferSameEpisodeOnlyAtSamePlace() throws Exception {
        WorkPlace[] rows=entries();
        SceneMatch station=new SceneMatch(rows,"328609","东京下北泽站");
        SceneMatch venue=new SceneMatch(rows,"296659","东京 Big Sight");
        assertEquals(0,venue.score("東京ビッグサイト駅ホーム","","","1"));
        assertEquals(1,venue.score("4s6dzr90z","2F 会議棟下","","",""));
        assertEquals(0,new SceneMatch(rows,"335579","东京 Big Sight").score("4s6dzr90z","2F 会議棟下","","",""));
        assertEquals(2,station.score("下北沢駅前","","","1"));
        assertEquals(2,station.score("下北沢駅","","","第01話"));
        assertEquals(1,station.score("下北沢駅","","","3"));
        assertEquals(0,station.score("下北沢SHELTER","","","1"));
        assertEquals(0,new SceneMatch(rows,"296659","大阪城音乐厅").score("大阪城ホール","","","1"));
        assertEquals(0,new SceneMatch(rows,"335579","东京彩虹大桥").score("レインボーブリッジ","","","1"));
        assertEquals(2,new SceneMatch(rows,"296659","东京 Big Sight").score("東京ビッグサイト","","","1"));
        assertEquals(0,new SceneMatch(rows,"296659","东京 Big Sight").score("国際展示場駅","","","1"));
    }

    @Test public void evidenceRemainsPlaceSpecific() throws Exception {
        for (WorkPlace r : entries()) {
            assertTrue(r.url.startsWith("https://"));
            assertFalse(r.query.isEmpty());
            if (r.kind == null) assertTrue(r.evidence().contains("待核实"));
            if (r.id == 335579 && r.place.contains("大桥")) assertEquals("联名活动",r.evidence());
            if (r.id == 49294) assertTrue(r.evidence().contains("第2集"));
        }
    }
}
