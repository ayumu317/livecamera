package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PilgrimTaxiCardHelperTest {

    @Test
    public void tokyoCoordinates_detectsJapaneseLocaleFormatsCoordsAndBuildsUniversalSpeech() {
        PilgrimTaxiCardHelper.TaxiCardPayload payload = PilgrimTaxiCardHelper.buildPayload(
                "東京ビッグサイト",
                "東京都江東区有明3-11-1",
                "Love Live! 虹咲学园",
                35.6297,
                139.7939
        );

        assertTrue(payload.isJapaneseLocale);
        assertEquals("東京ビッグサイト", payload.primaryDestination);
        assertEquals("Love Live! 虹咲学园", payload.secondaryLabel);
        assertEquals("東京都江東区有明3-11-1", payload.addressLine);
        assertEquals("35.6297°N, 139.7939°E", payload.coordinatesLabel);
        assertEquals("すみません、ここへ行きたいです", payload.politePhrase);
        assertEquals("打扰了，我想去这里", payload.politePhraseTranslation);
        assertEquals("すみません、東京ビッグサイト へ行きたいです", payload.ttsText);
        // Primary has kana -> Chinese fallback prefers non-kana secondaryLabel
        assertEquals("您好，请问去Love Live! 虹咲学园怎么走？谢谢", payload.fallbackChineseTtsText);
    }

    @Test
    public void japaneseKanaAndKeywordsWithoutCoords_detectsJapaneseLocaleAndSmartFallback() {
        PilgrimTaxiCardHelper.TaxiCardPayload kanaOnly = PilgrimTaxiCardHelper.buildPayload(
                "渋谷スクランブル交差点",
                null,
                null,
                null,
                null
        );
        assertTrue(kanaOnly.isJapaneseLocale);
        assertEquals("", kanaOnly.coordinatesLabel);
        assertEquals("すみません、ここへ行きたいです", kanaOnly.politePhrase);
        assertEquals("すみません、渋谷スクランブル交差点 へ行きたいです", kanaOnly.ttsText);
        // No Chinese secondaryLabel -> falls back cleanly to primaryDestination
        assertEquals("您好，请问去渋谷スクランブル交差点怎么走？谢谢", kanaOnly.fallbackChineseTtsText);

        PilgrimTaxiCardHelper.TaxiCardPayload chineseJapanCity = PilgrimTaxiCardHelper.buildPayload(
                "镰仓高校前站",
                "江之岛电铁沿线",
                "灌篮高手",
                null,
                null
        );
        assertTrue(chineseJapanCity.isJapaneseLocale);
        assertEquals("すみません、镰仓高校前站 へ行きたいです", chineseJapanCity.ttsText);
        // Primary is already Chinese (no kana) -> keeps primary place name instead of anime subtitle
        assertEquals("您好，请问去镰仓高校前站怎么走？谢谢", chineseJapanCity.fallbackChineseTtsText);

        PilgrimTaxiCardHelper.TaxiCardPayload stationKeyword = PilgrimTaxiCardHelper.buildPayload(
                "秋叶原駅",
                "",
                "",
                null,
                null
        );
        assertTrue(stationKeyword.isJapaneseLocale);
    }

    @Test
    public void domesticHangzhouAndChaozhou_detectsChineseLocaleWithAndWithoutCoords() {
        // Chaozhou with coordinates
        PilgrimTaxiCardHelper.TaxiCardPayload chaozhouWithCoords = PilgrimTaxiCardHelper.buildPayload(
                "广济桥",
                "广东省潮州市湘桥区环城东路",
                "潮州古城巡礼",
                23.6618,
                116.6524
        );
        assertFalse(chaozhouWithCoords.isJapaneseLocale);
        assertEquals("广济桥", chaozhouWithCoords.primaryDestination);
        assertEquals("23.6618°N, 116.6524°E", chaozhouWithCoords.coordinatesLabel);
        assertEquals("您好，请问这里怎么走？谢谢！", chaozhouWithCoords.politePhrase);
        assertEquals("向路人、站务或司机出示此大字卡片", chaozhouWithCoords.politePhraseTranslation);
        assertEquals("您好，请问去广济桥怎么走？谢谢", chaozhouWithCoords.ttsText);
        assertEquals("您好，请问去广济桥怎么走？谢谢", chaozhouWithCoords.fallbackChineseTtsText);

        // Hangzhou without coordinates (contains "区" in 西湖区, must still stay Chinese)
        PilgrimTaxiCardHelper.TaxiCardPayload hangzhouNoCoords = PilgrimTaxiCardHelper.buildPayload(
                "西湖断桥残雪",
                "浙江省杭州市西湖区北山街",
                null,
                null,
                null
        );
        assertFalse(hangzhouNoCoords.isJapaneseLocale);
        assertEquals("", hangzhouNoCoords.coordinatesLabel);
        assertEquals("您好，请问这里怎么走？谢谢！", hangzhouNoCoords.politePhrase);
        assertEquals("您好，请问去西湖断桥残雪怎么走？谢谢", hangzhouNoCoords.ttsText);

        // Chaozhou without coordinates (contains "区" in 湘桥区, must stay Chinese)
        PilgrimTaxiCardHelper.TaxiCardPayload chaozhouNoCoords = PilgrimTaxiCardHelper.buildPayload(
                "牌坊街",
                "广东省潮州市湘桥区太平路",
                "",
                null,
                null
        );
        assertFalse(chaozhouNoCoords.isJapaneseLocale);
    }

    @Test
    public void northeastChinaCoordsInsideJapanBox_excludedByMainlandKeywords() {
        PilgrimTaxiCardHelper.TaxiCardPayload mudanjiang = PilgrimTaxiCardHelper.buildPayload(
                "牡丹江站",
                "黑龙江省牡丹江市西安区",
                null,
                44.5880,
                129.6080
        );
        assertFalse(mudanjiang.isJapaneseLocale);
        assertEquals("44.5880°N, 129.6080°E", mudanjiang.coordinatesLabel);
        assertEquals("您好，请问这里怎么走？谢谢！", mudanjiang.politePhrase);
    }

    @Test
    public void duplicateSubtitleAndAddressAndNullBlankSafety_handlesEdgeCasesCleanly() {
        // Duplicate subtitle (with extra whitespace & casing) is deduplicated to empty
        PilgrimTaxiCardHelper.TaxiCardPayload deduped = PilgrimTaxiCardHelper.buildPayload(
                "  Akihabara  UDX ",
                "  Chiyoda-ku, Tokyo  ",
                "akihabara udx",
                35.7005,
                139.7726
        );
        assertEquals("Akihabara UDX", deduped.primaryDestination);
        assertEquals("", deduped.secondaryLabel);
        assertEquals("Chiyoda-ku, Tokyo", deduped.addressLine);

        // Duplicate address matching primaryDestination or secondaryLabel is deduplicated to empty
        PilgrimTaxiCardHelper.TaxiCardPayload dupAddressPrimary = PilgrimTaxiCardHelper.buildPayload(
                "東京ビッグサイト",
                "  東京ビッグサイト ",
                "东京国际展示场",
                null,
                null
        );
        assertEquals("東京ビッグサイト", dupAddressPrimary.primaryDestination);
        assertEquals("东京国际展示场", dupAddressPrimary.secondaryLabel);
        assertEquals("", dupAddressPrimary.addressLine);
        assertEquals("您好，请问去东京国际展示场怎么走？谢谢", dupAddressPrimary.fallbackChineseTtsText);
        assertFalse(PilgrimTaxiCardHelper.buildShareableText(dupAddressPrimary).contains("地址："));

        PilgrimTaxiCardHelper.TaxiCardPayload dupAddressSecondary = PilgrimTaxiCardHelper.buildPayload(
                "广济桥",
                "  潮州古城 ",
                "潮州古城",
                null,
                null
        );
        assertEquals("广济桥", dupAddressSecondary.primaryDestination);
        assertEquals("潮州古城", dupAddressSecondary.secondaryLabel);
        assertEquals("", dupAddressSecondary.addressLine);

        // All null / blank inputs fall back safely without throwing
        PilgrimTaxiCardHelper.TaxiCardPayload blankPayload = PilgrimTaxiCardHelper.buildPayload(
                "   ",
                null,
                "\t\n",
                0.0,
                0.0
        );
        assertEquals("目的地待补充", blankPayload.primaryDestination);
        assertEquals("", blankPayload.secondaryLabel);
        assertEquals("", blankPayload.addressLine);
        assertEquals("", blankPayload.coordinatesLabel);
        assertFalse(blankPayload.isJapaneseLocale);
        assertEquals("您好，请问这里怎么走？谢谢", blankPayload.ttsText);
        assertEquals("您好，请问这里怎么走？谢谢", blankPayload.fallbackChineseTtsText);

        // Invalid NaN / out-of-range coordinates produce empty coordinatesLabel
        PilgrimTaxiCardHelper.TaxiCardPayload invalidCoords = PilgrimTaxiCardHelper.buildPayload(
                "测试点",
                null,
                null,
                Double.NaN,
                190.0
        );
        assertEquals("", invalidCoords.coordinatesLabel);

        // Southern & Western hemisphere formatting
        PilgrimTaxiCardHelper.TaxiCardPayload southWest = PilgrimTaxiCardHelper.buildPayload(
                "Machu Picchu",
                "Cusco, Peru",
                null,
                -13.1631,
                -72.5450
        );
        assertFalse(southWest.isJapaneseLocale);
        assertEquals("13.1631°S, 72.5450°W", southWest.coordinatesLabel);
    }

    @Test
    public void buildShareableText_formatsFullAndMinimalPayloadsCleanly() {
        PilgrimTaxiCardHelper.TaxiCardPayload fullPayload = PilgrimTaxiCardHelper.buildPayload(
                "東京ビッグサイト",
                "東京都江東区有明3-11-1",
                "虹咲学园圣地",
                35.6297,
                139.7939
        );
        String fullText = PilgrimTaxiCardHelper.buildShareableText(fullPayload);
        String expectedFull = "すみません、ここへ行きたいです\n"
                + "目的地：東京ビッグサイト\n"
                + "备注：虹咲学园圣地\n"
                + "地址：東京都江東区有明3-11-1\n"
                + "坐标：35.6297°N, 139.7939°E";
        assertEquals(expectedFull, fullText);

        PilgrimTaxiCardHelper.TaxiCardPayload minimalPayload = PilgrimTaxiCardHelper.buildPayload(
                "广济桥",
                null,
                "广济桥",
                null,
                null
        );
        String minimalText = PilgrimTaxiCardHelper.buildShareableText(minimalPayload);
        String expectedMinimal = "您好，请问这里怎么走？谢谢！\n"
                + "目的地：广济桥";
        assertEquals(expectedMinimal, minimalText);
        assertFalse(minimalText.contains("备注："));
        assertFalse(minimalText.contains("地址："));
        assertFalse(minimalText.contains("坐标："));
        assertTrue(minimalText.endsWith("广济桥"));
    }
}
