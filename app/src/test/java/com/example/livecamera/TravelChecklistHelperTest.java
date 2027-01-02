package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class TravelChecklistHelperTest {

    @Test
    public void buildDefaultItemsAndSyncWithStops_seedsGearAndDeduplicatesStops() {
        List<DepartureNotificationHelper.StopEntry> stops = Arrays.asList(
                new DepartureNotificationHelper.StopEntry("s1", "下北泽 SHELTER", "世田谷区", 35.6616, 139.6666, true),
                new DepartureNotificationHelper.StopEntry("s2", "东京国际展示场", "江东区", 35.6298, 139.7942, true),
                new DepartureNotificationHelper.StopEntry("s1", "下北泽 SHELTER", "世田谷区", 35.6616, 139.6666, true)
        );
        List<TravelChecklistHelper.ChecklistItem> seeded = TravelChecklistHelper.buildDefaultItems(stops);
        TravelChecklistHelper.ChecklistProgress progress = TravelChecklistHelper.computeProgress(seeded);

        assertEquals(5, progress.preTripTotal);
        assertEquals(2, progress.shotTotal);
        assertEquals(7, progress.totalCount);
        assertEquals(0, progress.checkedCount);

        // Adding a 3rd stop appends only the new shot item and preserves check states
        List<TravelChecklistHelper.ChecklistItem> toggled =
                TravelChecklistHelper.toggleItem(seeded, seeded.get(0).id);
        List<DepartureNotificationHelper.StopEntry> expandedStops = Arrays.asList(
                stops.get(0),
                stops.get(1),
                new DepartureNotificationHelper.StopEntry("s3", "镰仓高校前", "镰仓市", 35.3067, 139.5005, true)
        );
        List<TravelChecklistHelper.ChecklistItem> synced =
                TravelChecklistHelper.syncWithStops(toggled, expandedStops);

        assertEquals(8, synced.size());
        assertTrue(synced.get(0).checked);
        assertEquals(3, TravelChecklistHelper.computeProgress(synced).shotTotal);
    }

    @Test
    public void addToggleRemoveAndJsonRoundTrip_preservesAllFields() {
        List<TravelChecklistHelper.ChecklistItem> list = TravelChecklistHelper.buildDefaultItems(null);
        list = TravelChecklistHelper.addCustomItem(list, TravelChecklistHelper.CATEGORY_SHOT, "补拍黄昏逆光剪影", 1_760_000_000_000L);
        assertEquals(6, list.size());

        TravelChecklistHelper.ChecklistItem added = list.get(5);
        assertTrue(added.custom);
        assertEquals(TravelChecklistHelper.CATEGORY_SHOT, added.category);
        assertEquals("补拍黄昏逆光剪影", added.title);

        list = TravelChecklistHelper.toggleItem(list, added.id);
        String json = TravelChecklistHelper.serialize(list);
        List<TravelChecklistHelper.ChecklistItem> restored = TravelChecklistHelper.deserialize(json);

        assertEquals(6, restored.size());
        assertTrue(restored.get(5).checked);
        assertEquals("补拍黄昏逆光剪影", restored.get(5).title);

        List<TravelChecklistHelper.ChecklistItem> removed = TravelChecklistHelper.removeItem(restored, added.id);
        assertEquals(5, removed.size());
        assertFalse(TravelChecklistHelper.deserialize("invalid-json").size() > 0);
    }

    @Test
    public void notificationSuffixAndToolbarBadge_formatCleanly() {
        TravelChecklistHelper.ChecklistProgress empty =
                new TravelChecklistHelper.ChecklistProgress(0, 0, 0, 0, 0, 0);
        assertEquals("", TravelChecklistHelper.formatNotificationSuffix(empty));
        assertEquals("行前清单", TravelChecklistHelper.formatToolbarBadgeText(empty));

        TravelChecklistHelper.ChecklistProgress partial =
                new TravelChecklistHelper.ChecklistProgress(3, 7, 2, 5, 1, 2);
        assertEquals("清单 3/7", TravelChecklistHelper.formatNotificationSuffix(partial));
        assertEquals("清单 3/7", TravelChecklistHelper.formatToolbarBadgeText(partial));
        assertEquals(43, partial.percent);

        TravelChecklistHelper.ChecklistProgress done =
                new TravelChecklistHelper.ChecklistProgress(7, 7, 5, 5, 2, 2);
        assertTrue(done.isAllDone());
        assertEquals("清单已全清 ✓", TravelChecklistHelper.formatNotificationSuffix(done));
        assertEquals("✓ 清单全齐", TravelChecklistHelper.formatToolbarBadgeText(done));
    }
}
