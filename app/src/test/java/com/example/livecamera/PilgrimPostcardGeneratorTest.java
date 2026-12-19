package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.livecamera.PilgrimPostcardGenerator.PostcardOptions;
import com.example.livecamera.PilgrimPostcardGenerator.PostcardTemplate;
import com.example.livecamera.PilgrimPostcardGenerator.RecordMode;
import com.example.livecamera.PilgrimPostcardGenerator.ResolvedCardContent;

import org.junit.Test;

public class PilgrimPostcardGeneratorTest {

    @Test
    public void templateEnumDefinesFourDistinctStylesAndSafeKeyLookup() {
        PostcardTemplate[] values = PostcardTemplate.values();
        assertEquals(4, values.length);
        assertEquals(PostcardTemplate.SKY_POLAROID, values[0]);
        assertEquals(PostcardTemplate.FILM_TICKET, values[1]);
        assertEquals(PostcardTemplate.JAPAN_STAMP, values[2]);
        assertEquals(PostcardTemplate.STARLIGHT_DARK, values[3]);

        assertEquals("晴空拍立得", PostcardTemplate.SKY_POLAROID.displayName);
        assertEquals("胶片票根", PostcardTemplate.FILM_TICKET.displayName);
        assertEquals("日系集章车票", PostcardTemplate.JAPAN_STAMP.displayName);
        assertEquals("星夜黑金", PostcardTemplate.STARLIGHT_DARK.displayName);

        assertEquals(PostcardTemplate.FILM_TICKET, PostcardTemplate.fromKey("film_ticket"));
        assertEquals(PostcardTemplate.JAPAN_STAMP, PostcardTemplate.fromKey("JAPAN_STAMP"));
        assertEquals(PostcardTemplate.STARLIGHT_DARK, PostcardTemplate.fromKey(" starlight_dark "));
        assertEquals(PostcardTemplate.SKY_POLAROID, PostcardTemplate.fromKey(null));
        assertEquals(PostcardTemplate.SKY_POLAROID, PostcardTemplate.fromKey(""));
        assertEquals(PostcardTemplate.SKY_POLAROID, PostcardTemplate.fromKey("unknown_style"));
    }

    @Test
    public void postcardOptionsDefaultsAndCopyBuildersWorkCleanly() {
        PostcardOptions defaults = PostcardOptions.defaults();
        assertEquals(PostcardTemplate.SKY_POLAROID, defaults.template);
        assertEquals(AppThemeStyler.THEME_DEFAULT, defaults.themeKey);
        assertTrue(defaults.showLocation);
        assertTrue(defaults.showCommentary);
        assertTrue(defaults.showDate);

        PostcardOptions updated = defaults
                .withTemplate(PostcardTemplate.JAPAN_STAMP)
                .withThemeKey("MINT")
                .withShowLocation(false)
                .withShowCommentary(false)
                .withShowDate(false);

        assertEquals(PostcardTemplate.JAPAN_STAMP, updated.template);
        assertEquals(AppThemeStyler.THEME_MINT, updated.themeKey);
        assertFalse(updated.showLocation);
        assertFalse(updated.showCommentary);
        assertFalse(updated.showDate);

        // Original remains immutable
        assertEquals(PostcardTemplate.SKY_POLAROID, defaults.template);
        assertTrue(defaults.showLocation);

        // Invalid theme key normalizes to default
        assertEquals(AppThemeStyler.THEME_DEFAULT, PilgrimPostcardGenerator.normalizeThemeKey(null));
        assertEquals(AppThemeStyler.THEME_DEFAULT, PilgrimPostcardGenerator.normalizeThemeKey("neon_invalid"));
        assertEquals(AppThemeStyler.THEME_DARK, PilgrimPostcardGenerator.normalizeThemeKey("dark"));
        assertEquals(AppThemeStyler.THEME_WARM, PilgrimPostcardGenerator.normalizeThemeKey(" warm "));
        assertEquals(AppThemeStyler.THEME_SYSTEM, PilgrimPostcardGenerator.normalizeThemeKey("system"));
    }

    @Test
    public void recordModeResolvesCleanChineseBadgesWithoutEnglishJargon() {
        PilgrimRecord animeRecord = new PilgrimRecord();
        animeRecord.animeName = "孤独摇滚！";
        animeRecord.locationName = "东京下北泽 SHELTER";
        animeRecord.description = "动画经典演出现场取景地。";
        animeRecord.referenceImageUrl = "https://image.anitabi.cn/points/328609/sample.jpg";

        ResolvedCardContent animeContent = PilgrimPostcardGenerator.resolveContent(animeRecord, PostcardOptions.defaults());
        assertEquals(RecordMode.ANIME_PILGRIMAGE, animeContent.mode);
        assertEquals("✦ 巡礼纪念卡", animeContent.badgeText);
        assertEquals("巡礼済", animeContent.stampKanji);
        assertNoLegacyEnglishJargon(animeContent);

        PilgrimRecord domesticRecord = new PilgrimRecord();
        domesticRecord.animeName = "杭州西湖";
        domesticRecord.locationName = "浙江杭州";
        domesticRecord.description = "国内湖畔风景导览。";

        ResolvedCardContent domesticContent = PilgrimPostcardGenerator.resolveContent(domesticRecord, PostcardOptions.defaults());
        assertEquals(RecordMode.DOMESTIC_TRAVEL, domesticContent.mode);
        assertEquals("✦ 旅行纪念卡", domesticContent.badgeText);
        assertEquals("旅途済", domesticContent.stampKanji);
        assertNoLegacyEnglishJargon(domesticContent);

        PilgrimRecord spotCheckinRecord = new PilgrimRecord();
        spotCheckinRecord.animeName = "";
        spotCheckinRecord.locationName = "江之岛灯塔展望台";
        spotCheckinRecord.description = "傍晚海风与落日。";

        ResolvedCardContent checkinContent = PilgrimPostcardGenerator.resolveContent(spotCheckinRecord, PostcardOptions.defaults());
        assertEquals(RecordMode.SPOT_CHECKIN, checkinContent.mode);
        assertEquals("✦ 圣地打卡", checkinContent.badgeText);
        assertEquals("打卡済", checkinContent.stampKanji);
        assertEquals("江之岛灯塔展望台", checkinContent.title);
        assertNoLegacyEnglishJargon(checkinContent);
    }

    @Test
    public void missingAndBlankFieldsUseSafeFallbacksAndRespectToggles() {
        ResolvedCardContent nullContent = PilgrimPostcardGenerator.resolveContent(null, null);
        assertEquals(RecordMode.ANIME_PILGRIMAGE, nullContent.mode);
        assertEquals("圣地巡礼记录", nullContent.title);
        assertEquals("现实取景坐标", nullContent.location);
        assertFalse(nullContent.description.isEmpty());
        assertEquals(PilgrimPostcardGenerator.FALLBACK_DATE_LABEL, nullContent.dateTimeText);
        assertEquals(PilgrimPostcardGenerator.FALLBACK_DATE_LABEL, nullContent.shortDateText);
        assertNotNull(nullContent.frameNumber);
        assertNotNull(nullContent.ticketSerial);

        PilgrimRecord blankRecord = new PilgrimRecord();
        blankRecord.id = 12L;
        blankRecord.animeName = "   ";
        blankRecord.locationName = "\t ";
        blankRecord.description = "";
        blankRecord.timestamp = 0L;

        PostcardOptions hiddenFields = PostcardOptions.defaults()
                .withShowLocation(false)
                .withShowCommentary(false)
                .withShowDate(false);
        ResolvedCardContent hiddenContent = PilgrimPostcardGenerator.resolveContent(blankRecord, hiddenFields);
        assertEquals("圣地巡礼记录", hiddenContent.title);
        assertEquals("", hiddenContent.location);
        assertEquals("", hiddenContent.description);
        assertEquals("", hiddenContent.dateTimeText);
        assertEquals("", hiddenContent.shortDateText);
        assertEquals("FRAME 13A", hiddenContent.frameNumber);
        assertEquals("NO.1012", hiddenContent.ticketSerial);

        String formattedDate = PilgrimPostcardGenerator.formatShortDate(1789800000000L);
        assertTrue(formattedDate.matches("\\d{4}\\.\\d{2}\\.\\d{2}"));
    }

    private static void assertNoLegacyEnglishJargon(ResolvedCardContent content) {
        String combined = (content.badgeText + " "
                + content.title + " "
                + content.location + " "
                + content.description + " "
                + content.dateTimeText + " "
                + content.stampBanner + " "
                + content.footerText + " "
                + content.photoPlaceholder).toUpperCase(java.util.Locale.ROOT);
        assertFalse(combined.contains("LIVECAMERA"));
        assertFalse(combined.contains("LBS SCENE MATCHER"));
        assertFalse(combined.contains("PILGRIMAGE LOG"));
        assertFalse(combined.contains("ANIME PILGRIMAGE MEMORY"));
    }
}
