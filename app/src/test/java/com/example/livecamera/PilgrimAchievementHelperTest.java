package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public class PilgrimAchievementHelperTest {

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final TimeZone TOKYO = TimeZone.getTimeZone("Asia/Tokyo");
    private static final TimeZone SHANGHAI = TimeZone.getTimeZone("Asia/Shanghai");

    @Test
    public void evaluate_emptyAndNullList_returnsZeroProgressAndApprenticeRank() {
        PilgrimAchievementHelper.AchievementSummary nullSummary =
                PilgrimAchievementHelper.evaluate(null, UTC);
        assertEquals(0, nullSummary.unlockedCount);
        assertEquals(PilgrimAchievementHelper.TOTAL_STAMPS, nullSummary.totalCount);
        assertEquals(12, nullSummary.achievements.size());
        assertEquals(0, nullSummary.completionPercent);
        assertEquals("见习巡礼官", nullSummary.rankTitle);

        for (PilgrimAchievementHelper.StampAchievement stamp : nullSummary.achievements) {
            assertFalse("Expected locked: " + stamp.id, stamp.unlocked);
            assertEquals(0, stamp.currentProgress);
            assertEquals(0L, stamp.unlockedTimestamp);
            assertEquals("", stamp.formattedUnlockDate);
            assertEquals(0f, stamp.progressFraction, 0.0001f);
            assertEquals(2, stamp.kanjiSeal.length());
            assertNotNull(stamp.shape);
            assertNotNull(stamp.defaultCardStyle);
        }

        PilgrimAchievementHelper.AchievementSummary emptySummary =
                PilgrimAchievementHelper.evaluate(Collections.emptyList(), UTC);
        assertEquals(0, emptySummary.unlockedCount);
        assertEquals(12, emptySummary.totalCount);
        assertEquals("见习巡礼官", emptySummary.rankTitle);
    }

    @Test
    public void evaluate_allFiveStampShapesAndFourCardStyles_areCoveredWithDistinctLabels() {
        PilgrimAchievementHelper.AchievementSummary summary =
                PilgrimAchievementHelper.evaluate(Collections.emptyList(), UTC);
        Map<String, PilgrimAchievementHelper.StampAchievement> byId = indexById(summary);

        // Verify all 5 StampShape values are used across the 12 achievements
        EnumSet<PilgrimAchievementHelper.StampShape> usedShapes =
                EnumSet.noneOf(PilgrimAchievementHelper.StampShape.class);
        EnumSet<PilgrimAchievementHelper.CardStyle> usedCardStyles =
                EnumSet.noneOf(PilgrimAchievementHelper.CardStyle.class);

        for (PilgrimAchievementHelper.StampAchievement stamp : summary.achievements) {
            usedShapes.add(stamp.shape);
            usedCardStyles.add(stamp.defaultCardStyle);
        }

        assertEquals(
                EnumSet.allOf(PilgrimAchievementHelper.StampShape.class),
                usedShapes
        );
        assertEquals(
                EnumSet.allOf(PilgrimAchievementHelper.CardStyle.class),
                usedCardStyles
        );

        // Verify specific shape & default card style mappings
        assertEquals(PilgrimAchievementHelper.StampShape.CIRCULAR_SHRINE, byId.get("first_step").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.CIRCULAR_SHRINE, byId.get("three_spots").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.SQUARE_HANKO, byId.get("work_devotee").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.SQUARE_HANKO, byId.get("photo_archivist").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.SQUARE_HANKO, byId.get("reference_matcher").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.OCTAGON_STATION, byId.get("overseas_pilgrim").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.OCTAGON_STATION, byId.get("ten_spots").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.PETAL_SAKURA, byId.get("multi_works").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.PETAL_SAKURA, byId.get("dual_world").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.DIAMOND_CREST, byId.get("night_owl").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.DIAMOND_CREST, byId.get("golden_hunter").shape);
        assertEquals(PilgrimAchievementHelper.StampShape.DIAMOND_CREST, byId.get("domestic_explorer").shape);

        assertEquals(PilgrimAchievementHelper.CardStyle.MIDNIGHT_GOLD, byId.get("night_owl").defaultCardStyle);
        assertEquals(PilgrimAchievementHelper.CardStyle.MIDNIGHT_GOLD, byId.get("golden_hunter").defaultCardStyle);
        assertEquals(PilgrimAchievementHelper.CardStyle.JR_TICKET, byId.get("overseas_pilgrim").defaultCardStyle);
        assertEquals(PilgrimAchievementHelper.CardStyle.JR_TICKET, byId.get("ten_spots").defaultCardStyle);
        assertEquals(PilgrimAchievementHelper.CardStyle.SAKURA_GLASS, byId.get("multi_works").defaultCardStyle);
        assertEquals(PilgrimAchievementHelper.CardStyle.SAKURA_GLASS, byId.get("dual_world").defaultCardStyle);
        assertEquals(PilgrimAchievementHelper.CardStyle.WASHI_GOSHUIN, byId.get("first_step").defaultCardStyle);

        // Verify all 5 shapes and 4 card styles have unique non-blank labels
        Set<String> shapeLabels = new HashSet<>();
        for (PilgrimAchievementHelper.StampShape shape : PilgrimAchievementHelper.StampShape.values()) {
            assertFalse(shape.displayLabel.trim().isEmpty());
            assertTrue("Duplicate shape label: " + shape.displayLabel, shapeLabels.add(shape.displayLabel));
        }
        assertEquals(5, shapeLabels.size());

        Set<String> styleLabels = new HashSet<>();
        for (PilgrimAchievementHelper.CardStyle style : PilgrimAchievementHelper.CardStyle.values()) {
            assertFalse(style.displayLabel.trim().isEmpty());
            assertTrue("Duplicate style label: " + style.displayLabel, styleLabels.add(style.displayLabel));
            assertTrue("Expected hex swatch for " + style, style.swatchHex.startsWith("#"));
        }
        assertEquals(4, styleLabels.size());
    }

    @Test
    public void evaluate_singleNightOverseasRecordWithRefAndPhoto_unlocksExpectedStamps() {
        long ts = epochMillis(TOKYO, 2025, Calendar.MAY, 12, 21, 30);
        PilgrimRecord record = buildRecord(
                "你的名字",
                "东京都新宿区须贺神社",
                "经典阶梯圣地巡礼",
                "content://media/external/images/101",
                "https://example.com/yourname_ref.jpg",
                ts
        );

        PilgrimAchievementHelper.AchievementSummary summary =
                PilgrimAchievementHelper.evaluate(Collections.singletonList(record), TOKYO);
        Map<String, PilgrimAchievementHelper.StampAchievement> byId = indexById(summary);

        assertEquals(4, summary.unlockedCount);
        assertEquals(33, summary.completionPercent);
        assertEquals("圣地探索家", summary.rankTitle);

        assertTrue(byId.get("first_step").unlocked);
        assertEquals("2025.05.12", byId.get("first_step").formattedUnlockDate);
        assertEquals(ts, byId.get("first_step").unlockedTimestamp);

        assertTrue(byId.get("overseas_pilgrim").unlocked);
        assertTrue(byId.get("night_owl").unlocked);
        assertTrue(byId.get("reference_matcher").unlocked);

        assertFalse(byId.get("domestic_explorer").unlocked);
        assertFalse(byId.get("golden_hunter").unlocked);
        assertFalse(byId.get("dual_world").unlocked);
        assertEquals(1, byId.get("dual_world").currentProgress);
        assertEquals(0.5f, byId.get("dual_world").progressFraction, 0.0001f);

        assertFalse(byId.get("photo_archivist").unlocked);
        assertEquals(1, byId.get("photo_archivist").currentProgress);
        assertEquals(0.2f, byId.get("photo_archivist").progressFraction, 0.0001f);
    }

    @Test
    public void evaluate_singleGoldenDomesticRecord_unlocksDomesticAndGoldenHunter() {
        long ts = epochMillis(SHANGHAI, 2025, Calendar.OCTOBER, 3, 6, 15);
        PilgrimRecord record = buildRecord(
                "杭州西湖",
                "浙江杭州断桥残雪",
                "国内经典景点晨光漫步",
                null,
                null,
                ts
        );

        PilgrimAchievementHelper.AchievementSummary summary =
                PilgrimAchievementHelper.evaluate(Collections.singletonList(record), SHANGHAI);
        Map<String, PilgrimAchievementHelper.StampAchievement> byId = indexById(summary);

        assertEquals(3, summary.unlockedCount);
        assertEquals(25, summary.completionPercent);
        assertEquals("圣地探索家", summary.rankTitle);

        assertTrue(byId.get("first_step").unlocked);
        assertTrue(byId.get("domestic_explorer").unlocked);
        assertTrue(byId.get("golden_hunter").unlocked);
        assertEquals("2025.10.03", byId.get("golden_hunter").formattedUnlockDate);

        assertFalse(byId.get("overseas_pilgrim").unlocked);
        assertFalse(byId.get("night_owl").unlocked);
        assertFalse(byId.get("dual_world").unlocked);
        assertEquals(1, byId.get("dual_world").currentProgress);
        assertFalse(byId.get("reference_matcher").unlocked);
    }

    @Test
    public void evaluate_multiWorksWorkDevoteeAndDualWorld_deduplicatesCaseInsensitivelyAndReachesMasterRank() {
        long t1 = epochMillis(UTC, 2025, Calendar.MARCH, 1, 10, 0);
        long t2 = epochMillis(UTC, 2025, Calendar.MARCH, 2, 11, 0);
        long t3 = epochMillis(UTC, 2025, Calendar.MARCH, 3, 12, 0);
        long t4 = epochMillis(UTC, 2025, Calendar.MARCH, 4, 13, 0);
        long t5 = epochMillis(UTC, 2025, Calendar.MARCH, 5, 14, 0);

        List<PilgrimRecord> records = Arrays.asList(
                buildRecord("  LoveLive! ", "东京秋叶原", "动漫圣地", null, null, t1),
                buildRecord("lovelive!", "东京台场", "巡礼", null, null, t2),
                buildRecord("LoveLive!", "东京神田明神", "圣地", null, null, t3),
                buildRecord("孤独摇滚", "东京下北泽", "番剧取景地", null, null, t4),
                buildRecord("江南古镇", "浙江杭州西湖", "国内景点导览", null, null, t5)
        );

        PilgrimAchievementHelper.AchievementSummary summary =
                PilgrimAchievementHelper.evaluate(records, UTC);
        Map<String, PilgrimAchievementHelper.StampAchievement> byId = indexById(summary);

        assertEquals(7, summary.unlockedCount);
        assertEquals("高阶巡礼师", summary.rankTitle);

        assertTrue(byId.get("multi_works").unlocked);
        assertEquals(3, byId.get("multi_works").currentProgress);
        assertEquals("2025.03.05", byId.get("multi_works").formattedUnlockDate);

        assertTrue(byId.get("work_devotee").unlocked);
        assertEquals(3, byId.get("work_devotee").currentProgress);
        assertEquals("2025.03.03", byId.get("work_devotee").formattedUnlockDate);

        assertTrue(byId.get("dual_world").unlocked);
        assertEquals(2, byId.get("dual_world").currentProgress);
        assertEquals("2025.03.05", byId.get("dual_world").formattedUnlockDate);

        assertFalse(byId.get("ten_spots").unlocked);
        assertFalse(byId.get("night_owl").unlocked);
        assertFalse(byId.get("golden_hunter").unlocked);
        assertFalse(byId.get("photo_archivist").unlocked);
        assertFalse(byId.get("reference_matcher").unlocked);
    }

    @Test
    public void evaluate_fullTwelveStampsUnlocked_reachesHallOfFameRank() {
        List<PilgrimRecord> records = new ArrayList<>();
        records.add(buildRecord(
                "你的名字", "东京须贺神社", "圣地巡礼",
                "content://photo/1", "https://example.com/ref1.jpg",
                epochMillis(TOKYO, 2025, Calendar.JANUARY, 1, 20, 15)
        ));
        records.add(buildRecord(
                "你的名字", "东京国立新美术馆", "圣地巡礼",
                "content://photo/2", null,
                epochMillis(TOKYO, 2025, Calendar.JANUARY, 2, 17, 30)
        ));
        records.add(buildRecord(
                "你的名字", "岐阜飞騨古川站", "动漫圣地",
                "content://photo/3", null,
                epochMillis(TOKYO, 2025, Calendar.JANUARY, 3, 12, 0)
        ));
        records.add(buildRecord(
                "灌篮高手", "神奈川镰仓高校前", "圣地",
                "content://photo/4", null,
                epochMillis(TOKYO, 2025, Calendar.JANUARY, 4, 10, 0)
        ));
        records.add(buildRecord(
                "江南风景", "浙江杭州西湖", "国内景点导览",
                "content://photo/5", null,
                epochMillis(TOKYO, 2025, Calendar.JANUARY, 5, 11, 0)
        ));
        for (int i = 6; i <= 10; i++) {
            records.add(buildRecord(
                    "京都漫游",
                    "京都鸭川 #" + i,
                    "动漫圣地巡礼",
                    null,
                    null,
                    epochMillis(TOKYO, 2025, Calendar.JANUARY, i, 13, 0)
            ));
        }

        PilgrimAchievementHelper.AchievementSummary summary =
                PilgrimAchievementHelper.evaluate(records, TOKYO);

        assertEquals(12, summary.unlockedCount);
        assertEquals(12, summary.totalCount);
        assertEquals(100, summary.completionPercent);
        assertEquals("殿堂级制霸者", summary.rankTitle);

        for (PilgrimAchievementHelper.StampAchievement stamp : summary.achievements) {
            assertTrue("Expected unlocked: " + stamp.id, stamp.unlocked);
            assertEquals(1.0f, stamp.progressFraction, 0.0001f);
            assertFalse("Expected non-empty date: " + stamp.id, stamp.formattedUnlockDate.isEmpty());
        }
    }

    @Test
    public void evaluate_timezoneHourBoundaries_areDeterministicAndExact() {
        assertTimeFlags(UTC, 0, 0, true, false);
        assertTimeFlags(UTC, 4, 59, true, false);
        assertTimeFlags(UTC, 5, 0, false, false);
        assertTimeFlags(UTC, 5, 29, false, false);
        assertTimeFlags(UTC, 5, 30, false, true);
        assertTimeFlags(UTC, 8, 0, false, true);
        assertTimeFlags(UTC, 8, 1, false, false);
        assertTimeFlags(UTC, 15, 59, false, false);
        assertTimeFlags(UTC, 16, 0, false, true);
        assertTimeFlags(UTC, 18, 59, false, true);
        assertTimeFlags(UTC, 19, 0, true, true);
        assertTimeFlags(UTC, 19, 1, true, false);
        assertTimeFlags(UTC, 23, 59, true, false);

        long tenUtc = epochMillis(UTC, 2025, Calendar.JUNE, 15, 10, 0);
        PilgrimRecord single = buildRecord("孤独摇滚", "东京下北泽", "巡礼", null, null, tenUtc);

        Map<String, PilgrimAchievementHelper.StampAchievement> utcMap =
                indexById(PilgrimAchievementHelper.evaluate(Collections.singletonList(single), UTC));
        assertFalse(utcMap.get("night_owl").unlocked);
        assertFalse(utcMap.get("golden_hunter").unlocked);

        Map<String, PilgrimAchievementHelper.StampAchievement> tokyoMap =
                indexById(PilgrimAchievementHelper.evaluate(Collections.singletonList(single), TOKYO));
        assertTrue(tokyoMap.get("night_owl").unlocked);
        assertTrue(tokyoMap.get("golden_hunter").unlocked);
    }

    @Test
    public void evaluate_nullAndCorruptRecords_handledSafelyWithoutCrash() {
        PilgrimRecord zeroTsBlank = new PilgrimRecord();
        zeroTsBlank.animeName = "   ";
        zeroTsBlank.locationName = null;
        zeroTsBlank.description = "";
        zeroTsBlank.localImageUri = "  ";
        zeroTsBlank.referenceImageUrl = "";
        zeroTsBlank.timestamp = 0L;

        PilgrimRecord negativeTs = new PilgrimRecord();
        negativeTs.animeName = null;
        negativeTs.locationName = "日本镰仓";
        negativeTs.description = null;
        negativeTs.localImageUri = null;
        negativeTs.referenceImageUrl = "   ";
        negativeTs.timestamp = -50000L;

        List<PilgrimRecord> corruptList = new ArrayList<>();
        corruptList.add(null);
        corruptList.add(zeroTsBlank);
        corruptList.add(null);
        corruptList.add(negativeTs);

        PilgrimAchievementHelper.AchievementSummary summary =
                PilgrimAchievementHelper.evaluate(corruptList, UTC);
        Map<String, PilgrimAchievementHelper.StampAchievement> byId = indexById(summary);

        assertEquals(2, summary.unlockedCount);
        assertEquals("见习巡礼官", summary.rankTitle);

        assertTrue(byId.get("first_step").unlocked);
        assertEquals(2, byId.get("first_step").currentProgress);
        assertEquals(0L, byId.get("first_step").unlockedTimestamp);
        assertEquals("", byId.get("first_step").formattedUnlockDate);

        assertEquals(0, byId.get("multi_works").currentProgress);
        assertEquals(0, byId.get("work_devotee").currentProgress);
        assertEquals(0, byId.get("photo_archivist").currentProgress);
        assertEquals(0, byId.get("reference_matcher").currentProgress);
        assertFalse(byId.get("night_owl").unlocked);
        assertFalse(byId.get("golden_hunter").unlocked);
    }

    @Test
    public void evaluate_reverseChronologicalInput_recordsExactThresholdUnlockDates() {
        long day1 = epochMillis(UTC, 2025, Calendar.APRIL, 1, 12, 0);
        long day2 = epochMillis(UTC, 2025, Calendar.APRIL, 10, 12, 0);
        long day3 = epochMillis(UTC, 2025, Calendar.APRIL, 20, 12, 0);

        List<PilgrimRecord> newestFirst = Arrays.asList(
                buildRecord("作品C", "浙江杭州西湖", "国内景点", null, null, day3),
                buildRecord("作品B", "东京秋叶原", "动漫圣地", null, null, day2),
                buildRecord("作品A", "东京新宿", "动漫圣地", null, null, day1)
        );

        PilgrimAchievementHelper.AchievementSummary summary =
                PilgrimAchievementHelper.evaluate(newestFirst, UTC);
        Map<String, PilgrimAchievementHelper.StampAchievement> byId = indexById(summary);

        assertEquals("2025.04.01", byId.get("first_step").formattedUnlockDate);
        assertEquals(day1, byId.get("first_step").unlockedTimestamp);
        assertEquals("2025.04.20", byId.get("three_spots").formattedUnlockDate);
        assertEquals(day3, byId.get("three_spots").unlockedTimestamp);
        assertEquals("2025.04.20", byId.get("dual_world").formattedUnlockDate);
        assertEquals(day3, byId.get("dual_world").unlockedTimestamp);
    }

    private static void assertTimeFlags(
            TimeZone tz,
            int hour,
            int minute,
            boolean expectNight,
            boolean expectGolden
    ) {
        long ts = epochMillis(tz, 2025, Calendar.JULY, 10, hour, minute);
        PilgrimRecord record = buildRecord("测试番", "东京涉谷", "圣地", null, null, ts);
        Map<String, PilgrimAchievementHelper.StampAchievement> byId =
                indexById(PilgrimAchievementHelper.evaluate(Collections.singletonList(record), tz));
        assertEquals(
                "night_owl mismatch at " + hour + ":" + minute,
                expectNight,
                byId.get("night_owl").unlocked
        );
        assertEquals(
                "golden_hunter mismatch at " + hour + ":" + minute,
                expectGolden,
                byId.get("golden_hunter").unlocked
        );
    }

    private static Map<String, PilgrimAchievementHelper.StampAchievement> indexById(
            PilgrimAchievementHelper.AchievementSummary summary
    ) {
        Map<String, PilgrimAchievementHelper.StampAchievement> map = new HashMap<>();
        for (PilgrimAchievementHelper.StampAchievement item : summary.achievements) {
            assertNotNull(item.id);
            map.put(item.id, item);
        }
        return map;
    }

    private static long epochMillis(TimeZone tz, int year, int month, int day, int hour, int minute) {
        Calendar cal = Calendar.getInstance(tz);
        cal.clear();
        cal.set(year, month, day, hour, minute, 0);
        return cal.getTimeInMillis();
    }

    private static PilgrimRecord buildRecord(
            String animeName,
            String locationName,
            String description,
            String localImageUri,
            String referenceImageUrl,
            long timestamp
    ) {
        PilgrimRecord record = new PilgrimRecord();
        record.animeName = animeName;
        record.locationName = locationName;
        record.description = description;
        record.localImageUri = localImageUri;
        record.referenceImageUrl = referenceImageUrl;
        record.timestamp = timestamp;
        return record;
    }
}
