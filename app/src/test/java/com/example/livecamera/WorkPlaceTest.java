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
        assertEquals(2, Arrays.stream(rows).filter(r -> r.matches("", "335579")).count());
        assertFalse(Arrays.stream(rows).anyMatch(r -> r.matches("京都","虹咲")));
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
