package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class PilgrimPassportHelperTest {

    @Test
    public void computeStats_emptyAndNullList_returnsZeroedStats() {
        PilgrimPassportHelper.PassportStats nullStats = PilgrimPassportHelper.computeStats(null);
        assertTrue(nullStats.isEmpty());
        assertEquals(0, nullStats.totalCheckIns);
        assertEquals(0, nullStats.uniqueWorksCount);
        assertEquals(0, nullStats.uniqueLocationsCount);
        assertEquals(0, nullStats.animeCount);
        assertEquals(0, nullStats.domesticCount);
        assertEquals(0L, nullStats.latestTimestamp);
        assertEquals("", nullStats.latestDateLabel);
        assertEquals("", nullStats.latestTitle);
        assertTrue(nullStats.topWorks.isEmpty());

        PilgrimPassportHelper.PassportStats emptyStats =
                PilgrimPassportHelper.computeStats(Collections.emptyList());
        assertTrue(emptyStats.isEmpty());
        assertEquals(0, emptyStats.totalCheckIns);
        assertTrue(emptyStats.topWorks.isEmpty());
    }

    @Test
    public void computeStats_mixedAnimeAndDomestic_countsBreakdownAndLatestCorrectly() {
        PilgrimRecord animeRef = buildRecord(
                "你的名字",
                "东京都新宿区须贺神社",
                "经典阶梯分镜",
                "https://example.com/ref.jpg",
                1700000000000L
        );
        PilgrimRecord animeOverseas = buildRecord(
                "灌篮高手",
                "神奈川县镰仓高校前",
                "海边电车路口",
                null,
                1735689600000L // 2025-01-01 UTC
        );
        PilgrimRecord domesticSpot = buildRecord(
                "杭州西湖",
                "浙江杭州断桥残雪",
                "国内经典风景导览",
                null,
                1710000000000L
        );
        PilgrimRecord domesticByDesc = buildRecord(
                "江南水乡",
                "古镇河畔",
                "国内古镇景区漫步指南",
                null,
                1705000000000L
        );

        PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(
                Arrays.asList(animeRef, domesticSpot, animeOverseas, domesticByDesc)
        );

        assertFalse(stats.isEmpty());
        assertEquals(4, stats.totalCheckIns);
        assertEquals(2, stats.animeCount);
        assertEquals(2, stats.domesticCount);
        assertEquals(4, stats.uniqueWorksCount);
        assertEquals(4, stats.uniqueLocationsCount);
        assertEquals(1735689600000L, stats.latestTimestamp);
        assertEquals("灌篮高手", stats.latestTitle);
        assertFalse(stats.latestDateLabel.isEmpty());
    }

    @Test
    public void computeStats_deduplicatesWorksAndLocationsCaseInsensitivelyAndTrims() {
        PilgrimRecord first = buildRecord("  LoveLive!  ", " 东京台场 ", "巡礼", null, 1700000000000L);
        PilgrimRecord second = buildRecord("lovelive!", "东京台场", "圣地打卡", null, 1700086400000L);
        PilgrimRecord third = buildRecord("LoveLive!", "  东京秋叶原 ", "动漫圣地", null, 1700172800000L);

        PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(
                Arrays.asList(first, second, third)
        );

        assertEquals(3, stats.totalCheckIns);
        assertEquals(1, stats.uniqueWorksCount);
        assertEquals(2, stats.uniqueLocationsCount);
        assertEquals(1, stats.topWorks.size());
        assertEquals("LoveLive!", stats.topWorks.get(0).workName);
        assertEquals(3, stats.topWorks.get(0).count);
        assertEquals(1.0f, stats.topWorks.get(0).progressRatio, 0.0001f);
    }

    @Test
    public void computeStats_ordersTopWorksByFrequencyThenLatestTimestampAndRespectsCap() {
        List<PilgrimRecord> records = Arrays.asList(
                buildRecord("孤独摇滚", "下北泽 SHELTER", "圣地", null, 1000L),
                buildRecord("你的名字", "须贺神社", "圣地", null, 2000L),
                buildRecord("孤独摇滚", "江之岛", "圣地", null, 3000L),
                buildRecord("孤独摇滚", "下北泽站", "圣地", null, 4000L),
                buildRecord("你的名字", "飞騨古川", "圣地", null, 5000L),
                buildRecord("吹响吧上低音号", "宇治桥", "圣地", null, 7000L),
                buildRecord("轻音少女", "丰乡小学", "圣地", null, 6000L)
        );

        PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(records, 3);

        assertEquals(7, stats.totalCheckIns);
        assertEquals(4, stats.uniqueWorksCount);
        assertEquals(3, stats.topWorks.size());

        assertEquals("孤独摇滚", stats.topWorks.get(0).workName);
        assertEquals(3, stats.topWorks.get(0).count);
        assertEquals(3f / 7f, stats.topWorks.get(0).progressRatio, 0.0001f);

        assertEquals("你的名字", stats.topWorks.get(1).workName);
        assertEquals(2, stats.topWorks.get(1).count);
        assertEquals(2f / 7f, stats.topWorks.get(1).progressRatio, 0.0001f);

        // Tie between 吹响吧上低音号 (ts 7000) and 轻音少女 (ts 6000): newer timestamp wins
        assertEquals("吹响吧上低音号", stats.topWorks.get(2).workName);
        assertEquals(1, stats.topWorks.get(2).count);
        assertEquals(1f / 7f, stats.topWorks.get(2).progressRatio, 0.0001f);
    }

    @Test
    public void computeStats_nullElementsAndBlankFieldsAreHandledSafely() {
        PilgrimRecord blankRecord = new PilgrimRecord();
        blankRecord.animeName = "   ";
        blankRecord.locationName = null;
        blankRecord.description = "";
        blankRecord.timestamp = 0L;

        PilgrimRecord locationOnly = new PilgrimRecord();
        locationOnly.animeName = null;
        locationOnly.locationName = " 镰仓海岸 ";
        locationOnly.description = null;
        locationOnly.timestamp = -10L;

        List<PilgrimRecord> records = new ArrayList<>();
        records.add(null);
        records.add(blankRecord);
        records.add(locationOnly);
        records.add(null);

        PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(records);

        assertFalse(stats.isEmpty());
        assertEquals(2, stats.totalCheckIns);
        assertEquals(0, stats.uniqueWorksCount);
        assertEquals(1, stats.uniqueLocationsCount);
        assertEquals(0L, stats.latestTimestamp);
        assertEquals("", stats.latestDateLabel);
        assertTrue(stats.topWorks.isEmpty());
    }

    @Test
    public void clampLightboxScale_clampsWithinValidRange() {
        assertEquals(PilgrimPassportHelper.LIGHTBOX_MIN_SCALE,
                PilgrimPassportHelper.clampLightboxScale(Float.NaN), 0.0001f);
        assertEquals(PilgrimPassportHelper.LIGHTBOX_MIN_SCALE,
                PilgrimPassportHelper.clampLightboxScale(0.4f), 0.0001f);
        assertEquals(1.8f,
                PilgrimPassportHelper.clampLightboxScale(1.8f), 0.0001f);
        assertEquals(PilgrimPassportHelper.LIGHTBOX_MAX_SCALE,
                PilgrimPassportHelper.clampLightboxScale(5.5f), 0.0001f);
    }

    private static PilgrimRecord buildRecord(
            String animeName,
            String locationName,
            String description,
            String referenceImageUrl,
            long timestamp
    ) {
        PilgrimRecord record = new PilgrimRecord();
        record.animeName = animeName;
        record.locationName = locationName;
        record.description = description;
        record.referenceImageUrl = referenceImageUrl;
        record.timestamp = timestamp;
        return record;
    }
}
