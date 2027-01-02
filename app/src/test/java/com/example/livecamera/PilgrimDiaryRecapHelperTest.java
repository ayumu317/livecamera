package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class PilgrimDiaryRecapHelperTest {

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final TimeZone SHANGHAI = TimeZone.getTimeZone("Asia/Shanghai");

    @Test
    public void buildRecap_nullEmptyAndNullElementsOnly_returnsSafeEmptySummary() {
        PilgrimDiaryRecapHelper.RecapSummary fromNull =
                PilgrimDiaryRecapHelper.buildRecap(null, UTC);
        assertEmptySummary(fromNull);

        PilgrimDiaryRecapHelper.RecapSummary fromEmpty =
                PilgrimDiaryRecapHelper.buildRecap(Collections.emptyList(), UTC);
        assertEmptySummary(fromEmpty);

        List<PilgrimRecord> onlyNulls = new ArrayList<>();
        onlyNulls.add(null);
        onlyNulls.add(null);
        PilgrimDiaryRecapHelper.RecapSummary fromNulls =
                PilgrimDiaryRecapHelper.buildRecap(onlyNulls, UTC);
        assertEmptySummary(fromNulls);
    }

    @Test
    public void buildRecap_topFiveWorksRankingAndAlphabeticalTieBreaking_isDeterministic() {
        long ts = utcMillis(2026, 6, 10, 12, 0);
        List<PilgrimRecord> records = Arrays.asList(
                record("虹咲学园", "东京台场", "圣地巡礼", "content://p/1", null, ts),
                record("虹咲学园", "东京有明", "圣地巡礼", "content://p/2", null, ts),
                record("虹咲学园", "东京国际展示场", "圣地巡礼", "content://p/3", null, ts),
                record("Bocchi", "东京下北泽", "番剧", null, null, ts),
                record("bocchi", "东京代代木", "番剧", null, null, ts),
                record("Alpha", "东京秋叶原", "动漫", null, null, ts),
                record("alpha", "东京新宿", "动漫", null, null, ts),
                record("Charlie", "京都鸭川", "动漫", null, null, ts),
                record("Delta", "镰仓高校前", "动漫", null, null, ts),
                record("Echo", "江之岛", "动漫", null, null, ts)
        );

        PilgrimDiaryRecapHelper.RecapSummary summary =
                PilgrimDiaryRecapHelper.buildRecap(records, UTC);

        assertEquals(10, summary.totalRecords);
        assertEquals(6, summary.uniqueWorksCount);
        assertEquals(5, summary.topWorks.size());

        // Ranked desc by count, then asc by name (case-insensitive)
        assertEquals("虹咲学园", summary.topWorks.get(0).name);
        assertEquals(3, summary.topWorks.get(0).count);
        assertEquals(0.30f, summary.topWorks.get(0).shareFraction, 0.001f);

        assertEquals("Alpha", summary.topWorks.get(1).name);
        assertEquals(2, summary.topWorks.get(1).count);
        assertEquals(0.20f, summary.topWorks.get(1).shareFraction, 0.001f);

        assertEquals("Bocchi", summary.topWorks.get(2).name);
        assertEquals(2, summary.topWorks.get(2).count);
        assertEquals(0.20f, summary.topWorks.get(2).shareFraction, 0.001f);

        assertEquals("Charlie", summary.topWorks.get(3).name);
        assertEquals(1, summary.topWorks.get(3).count);
        assertEquals(0.10f, summary.topWorks.get(3).shareFraction, 0.001f);

        assertEquals("Delta", summary.topWorks.get(4).name);
        assertEquals(1, summary.topWorks.get(4).count);
        assertEquals(0.10f, summary.topWorks.get(4).shareFraction, 0.001f);

        assertEquals("已收录 10 枚巡礼足迹 · 最常重访《虹咲学园》", summary.headlineLabel);
    }

    @Test
    public void buildRecap_photoReferenceAndGeoRates_computedAccurately() {
        long ts = utcMillis(2026, 8, 15, 9, 0);
        List<PilgrimRecord> records = Arrays.asList(
                record("你的名字", "东京须贺神社", "坐标 35.6852, 139.7224 经典阶梯",
                        "content://photo/1", "https://img.example.com/ref1.jpg", ts),
                record("孤独摇滚", "东京下北泽", "LiveHouse 35.6619, 139.6682",
                        "content://photo/2", "", ts),
                record("灌篮高手", "镰仓高校前", "无效坐标 0.0000, 0.0000 与越界 95.1234, 139.1234",
                        "content://photo/3", null, ts),
                record("吹响上低音号", "京都宇治", "只有文字没有图",
                        "  ", "   ", ts)
        );

        PilgrimDiaryRecapHelper.RecapSummary summary =
                PilgrimDiaryRecapHelper.buildRecap(records, UTC);

        assertEquals(4, summary.totalRecords);
        assertEquals(3, summary.photoCount);
        assertEquals(1, summary.referenceMatchedCount);
        assertEquals(2, summary.geoTaggedCount);
        assertEquals(75, summary.photoRatePercent);
        assertEquals(25, summary.referenceRatePercent);
    }

    @Test
    public void buildRecap_timezoneAwareMonthlyBucketing_keepsLatestSixChronologically() {
        // 2025-11-30 18:30 UTC == 2025-12-01 02:30 Asia/Shanghai
        long boundaryTs = utcMillis(2025, 11, 30, 18, 30);

        List<PilgrimRecord> records = Arrays.asList(
                record("作品A", "东京", "巡礼", null, null, utcMillis(2025, 9, 10, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2025, 10, 10, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, boundaryTs),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2026, 1, 5, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2026, 1, 18, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2026, 2, 14, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2026, 4, 2, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2026, 4, 8, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2026, 4, 19, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2026, 4, 25, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2026, 5, 1, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, utcMillis(2026, 6, 3, 10, 0)),
                record("作品A", "东京", "巡礼", null, null, 0L)
        );

        // In UTC, active months are: 2025-09, 2025-10, 2025-11, 2026-01, 2026-02, 2026-04, 2026-05, 2026-06 (8 months)
        // Last 6 chronologically: 2025-11, 2026-01, 2026-02, 2026-04, 2026-05, 2026-06
        PilgrimDiaryRecapHelper.RecapSummary utcSummary =
                PilgrimDiaryRecapHelper.buildRecap(records, UTC);
        assertEquals(6, utcSummary.recentMonths.size());
        assertEquals("2025-11", utcSummary.recentMonths.get(0).yearMonth);
        assertEquals("25.11", utcSummary.recentMonths.get(0).shortLabel);
        assertEquals(1, utcSummary.recentMonths.get(0).count);
        assertEquals(0.25f, utcSummary.recentMonths.get(0).intensityFraction, 0.001f);

        assertEquals("2026-01", utcSummary.recentMonths.get(1).yearMonth);
        assertEquals(2, utcSummary.recentMonths.get(1).count);
        assertEquals(0.50f, utcSummary.recentMonths.get(1).intensityFraction, 0.001f);

        assertEquals("2026-04", utcSummary.recentMonths.get(3).yearMonth);
        assertEquals(4, utcSummary.recentMonths.get(3).count);
        assertEquals(1.00f, utcSummary.recentMonths.get(3).intensityFraction, 0.001f);

        assertEquals("2026-06", utcSummary.recentMonths.get(5).yearMonth);
        assertEquals("26.06", utcSummary.recentMonths.get(5).shortLabel);

        // In Asia/Shanghai, boundaryTs falls into 2025-12 instead of 2025-11
        PilgrimDiaryRecapHelper.RecapSummary shanghaiSummary =
                PilgrimDiaryRecapHelper.buildRecap(records, SHANGHAI);
        assertEquals(6, shanghaiSummary.recentMonths.size());
        assertEquals("2025-12", shanghaiSummary.recentMonths.get(0).yearMonth);
        assertEquals("25.12", shanghaiSummary.recentMonths.get(0).shortLabel);
    }

    @Test
    public void resolveGridMetaBadge_followsStrictPriorityAndCoordinateValidation() {
        assertEquals("", PilgrimDiaryRecapHelper.resolveGridMetaBadge(null));

        // 1) Reference image wins over coordinates and local photo
        PilgrimRecord allThree = record(
                "虹咲学园", "东京台场", "35.6298, 139.7753",
                "content://photo/1", "https://example.com/ref.jpg", 1000L
        );
        assertEquals("◎ 同框", PilgrimDiaryRecapHelper.resolveGridMetaBadge(allThree));
        assertEquals("◎ 同框", PilgrimDiaryRecapHelper.resolveGridMetaBadge(allThree, 35.6298, 139.7753));

        // 2) Valid coordinates win over local photo when no reference image
        PilgrimRecord geoAndPhoto = record(
                "虹咲学园", "东京台场", "实拍于 35.6298, 139.7753",
                "content://photo/2", "", 1000L
        );
        assertEquals("📍 坐标", PilgrimDiaryRecapHelper.resolveGridMetaBadge(geoAndPhoto));

        // Explicit valid coordinates passed in overload also trigger geo badge
        PilgrimRecord photoWithExplicitCoords = record(
                "虹咲学园", "东京台场", "海风很舒服",
                "content://photo/3", null, 1000L
        );
        assertEquals("📍 坐标", PilgrimDiaryRecapHelper.resolveGridMetaBadge(
                photoWithExplicitCoords, 35.6895, 139.6917
        ));

        // Invalid coordinates (0,0 or out of bounds) fall through to local photo badge
        PilgrimRecord invalidCoordsWithPhoto = record(
                "虹咲学园", "东京台场", "0.0000, 0.0000 / 91.5000, 181.2000",
                "content://photo/4", null, 1000L
        );
        assertEquals("✦ 实拍", PilgrimDiaryRecapHelper.resolveGridMetaBadge(invalidCoordsWithPhoto));
        assertEquals("✦ 实拍", PilgrimDiaryRecapHelper.resolveGridMetaBadge(
                invalidCoordsWithPhoto, 0.0, 0.0
        ));

        // 3) Local photo only
        PilgrimRecord photoOnly = record(
                "虹咲学园", "东京台场", "普通文字日记",
                "file:///diary_001.jpg", "   ", 1000L
        );
        assertEquals("✦ 实拍", PilgrimDiaryRecapHelper.resolveGridMetaBadge(photoOnly));

        // 4) None of the above -> empty string
        PilgrimRecord textOnly = record(
                "虹咲学园", "东京台场", "2026.12.24 散步记录",
                "", null, 1000L
        );
        assertEquals("", PilgrimDiaryRecapHelper.resolveGridMetaBadge(textOnly));
    }

    @Test
    public void buildRecap_domesticVsAnimeSplit_matchesPassportClassification() {
        long ts = utcMillis(2026, 10, 5, 14, 0);
        List<PilgrimRecord> records = Arrays.asList(
                record("杭州西湖", "浙江杭州断桥", "国内景点导览", "content://p/1", null, ts),
                record("外滩夜景", "上海市外滩", "景区散步", null, null, ts),
                record("孤独摇滚", "东京下北泽", "动漫圣地巡礼", "content://p/2", null, ts),
                record("你的名字", "日本新宿", "分镜复刻", "content://p/3", "https://example.com/ref.jpg", ts),
                record("铃芽之旅", "京都站", "巡礼记录", null, null, ts)
        );

        PilgrimDiaryRecapHelper.RecapSummary summary =
                PilgrimDiaryRecapHelper.buildRecap(records, UTC);

        assertEquals(5, summary.totalRecords);
        assertEquals(3, summary.animeCount);
        assertEquals(2, summary.domesticCount);
        assertEquals(5, summary.uniqueWorksCount);
        assertFalse(summary.isEmpty());
    }

    private static void assertEmptySummary(PilgrimDiaryRecapHelper.RecapSummary summary) {
        assertTrue(summary.isEmpty());
        assertEquals(0, summary.totalRecords);
        assertEquals(0, summary.animeCount);
        assertEquals(0, summary.domesticCount);
        assertEquals(0, summary.uniqueWorksCount);
        assertEquals(0, summary.photoCount);
        assertEquals(0, summary.referenceMatchedCount);
        assertEquals(0, summary.geoTaggedCount);
        assertEquals(0, summary.photoRatePercent);
        assertEquals(0, summary.referenceRatePercent);
        assertTrue(summary.topWorks.isEmpty());
        assertTrue(summary.recentMonths.isEmpty());
        assertFalse(summary.headlineLabel.trim().isEmpty());
    }

    private static PilgrimRecord record(
            String animeName,
            String locationName,
            String description,
            String localImageUri,
            String referenceImageUrl,
            long timestamp
    ) {
        PilgrimRecord r = new PilgrimRecord();
        r.animeName = animeName;
        r.locationName = locationName;
        r.description = description;
        r.localImageUri = localImageUri;
        r.referenceImageUrl = referenceImageUrl;
        r.timestamp = timestamp;
        return r;
    }

    private static long utcMillis(int year, int month1Based, int day, int hour, int minute) {
        Calendar cal = Calendar.getInstance(UTC, Locale.US);
        cal.clear();
        cal.set(year, month1Based - 1, day, hour, minute, 0);
        return cal.getTimeInMillis();
    }
}
