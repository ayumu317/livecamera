package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Intent;

import org.junit.Test;

public class ExternalClueIntentHelperTest {

    @Test
    public void parseProcessTextCleansWhitespaceClampsAndDetectsLinks() {
        assertEquals("", ExternalClueIntentHelper.parseProcessText(null));
        assertEquals("", ExternalClueIntentHelper.parseProcessText("   \n\t  "));

        String plainPrompt = ExternalClueIntentHelper.parseProcessText("  镰仓高校前\n  灌篮高手   平交道  ");
        assertTrue(plainPrompt.contains("镰仓高校前 灌篮高手 平交道"));
        assertTrue(plainPrompt.contains("圣地巡礼"));

        String linkPrompt = ExternalClueIntentHelper.parseProcessText("https://www.anitabi.cn/map?bangumiId=296659");
        assertTrue(linkPrompt.contains("链接"));
        assertTrue(linkPrompt.contains("https://www.anitabi.cn/map?bangumiId=296659"));

        StringBuilder longInput = new StringBuilder();
        for (int i = 0; i < 450; i++) {
            longInput.append('A');
        }
        String clamped = ExternalClueIntentHelper.cleanAndClamp(longInput.toString(), ExternalClueIntentHelper.MAX_CLUE_CHARS);
        assertEquals(ExternalClueIntentHelper.MAX_CLUE_CHARS, clamped.length());
        assertTrue(clamped.endsWith("…"));

        String clampedPrompt = ExternalClueIntentHelper.parseProcessText(longInput.toString());
        assertTrue(clampedPrompt.contains("…"));
        assertTrue(clampedPrompt.length() < 430);
    }

    @Test
    public void parseGeoUriStringSupportsCoordsLabelZoomAndEncodedCjk() {
        ExternalClueIntentHelper.GeoClue plainCoords =
                ExternalClueIntentHelper.parseGeoUriString("geo:35.3067,139.5005");
        assertNotNull(plainCoords);
        assertTrue(plainCoords.hasCoordinates);
        assertEquals(35.3067, plainCoords.latitude, 0.0001);
        assertEquals(139.5005, plainCoords.longitude, 0.0001);
        assertEquals("", plainCoords.label);
        assertTrue(plainCoords.prompt.contains("35.30670, 139.50050"));

        ExternalClueIntentHelper.GeoClue coordsAndEncodedLabel =
                ExternalClueIntentHelper.parseGeoUriString(
                        "geo:35.3067,139.5005?q=35.3067,139.5005(%E9%8E%8C%E5%80%89%E9%AB%98%E6%A0%A1%E5%89%8D)"
                );
        assertNotNull(coordsAndEncodedLabel);
        assertTrue(coordsAndEncodedLabel.hasCoordinates);
        assertEquals(35.3067, coordsAndEncodedLabel.latitude, 0.0001);
        assertEquals(139.5005, coordsAndEncodedLabel.longitude, 0.0001);
        assertEquals("鎌倉高校前", coordsAndEncodedLabel.label);
        assertTrue(coordsAndEncodedLabel.prompt.contains("鎌倉高校前"));
        assertTrue(coordsAndEncodedLabel.prompt.contains("35.30670, 139.50050"));

        ExternalClueIntentHelper.GeoClue placeOnlyZeroCoords =
                ExternalClueIntentHelper.parseGeoUriString("geo:0,0?q=Shinjuku+Station");
        assertNotNull(placeOnlyZeroCoords);
        assertFalse(placeOnlyZeroCoords.hasCoordinates);
        assertEquals("Shinjuku Station", placeOnlyZeroCoords.label);
        assertEquals("Shinjuku Station", placeOnlyZeroCoords.rawQuery);
        assertTrue(placeOnlyZeroCoords.prompt.contains("Shinjuku Station"));

        ExternalClueIntentHelper.GeoClue zeroBaseWithQueryCoords =
                ExternalClueIntentHelper.parseGeoUriString(
                        "geo:0,0?q=35.6586,139.7454(%E4%B8%9C%E4%BA%AC%E5%A1%94)"
                );
        assertNotNull(zeroBaseWithQueryCoords);
        assertTrue(zeroBaseWithQueryCoords.hasCoordinates);
        assertEquals(35.6586, zeroBaseWithQueryCoords.latitude, 0.0001);
        assertEquals(139.7454, zeroBaseWithQueryCoords.longitude, 0.0001);
        assertEquals("东京塔", zeroBaseWithQueryCoords.label);

        ExternalClueIntentHelper.GeoClue zoomAndQueryLabel =
                ExternalClueIntentHelper.parseGeoUriString(
                        "geo:35.6812,139.7671?z=17&q=%E6%9D%B1%E4%BA%AC%E9%A7%85"
                );
        assertNotNull(zoomAndQueryLabel);
        assertTrue(zoomAndQueryLabel.hasCoordinates);
        assertEquals(35.6812, zoomAndQueryLabel.latitude, 0.0001);
        assertEquals(139.7671, zoomAndQueryLabel.longitude, 0.0001);
        assertEquals("東京駅", zoomAndQueryLabel.label);
    }

    @Test
    public void parseGeoUriStringRejectsMalformedAndOutOfRangeCoords() {
        assertNull(ExternalClueIntentHelper.parseGeoUriString(null));
        assertNull(ExternalClueIntentHelper.parseGeoUriString(""));
        assertNull(ExternalClueIntentHelper.parseGeoUriString("https://maps.google.com/?q=35.3,139.5"));
        assertNull(ExternalClueIntentHelper.parseGeoUriString("geo:"));
        assertNull(ExternalClueIntentHelper.parseGeoUriString("geo:0,0"));
        assertNull(ExternalClueIntentHelper.parseGeoUriString("geo:NaN,139.5"));
        assertNull(ExternalClueIntentHelper.parseGeoUriString("geo:Infinity,139.5"));
        assertNull(ExternalClueIntentHelper.parseGeoUriString("geo:95.0,139.5"));
        assertNull(ExternalClueIntentHelper.parseGeoUriString("geo:35.0,185.0"));
        assertNull(ExternalClueIntentHelper.parseGeoUriString("geo:abc,def"));

        // Invalid base coords should be ignored while keeping a valid query label
        ExternalClueIntentHelper.GeoClue fallbackLabel =
                ExternalClueIntentHelper.parseGeoUriString("geo:999,999?q=%E7%A7%8B%E5%8F%B6%E5%8E%9F");
        assertNotNull(fallbackLabel);
        assertFalse(fallbackLabel.hasCoordinates);
        assertEquals("秋叶原", fallbackLabel.label);
    }

    @Test
    public void parseIntentFieldsRespectsHandledFlagAndMapsProcessTextAndGeo() {
        ExternalClueIntentHelper.ExternalIntentResult handled =
                ExternalClueIntentHelper.parseIntentFields(
                        true,
                        Intent.ACTION_PROCESS_TEXT,
                        "江之岛展望灯台",
                        null
                );
        assertEquals(ExternalClueIntentHelper.ExternalIntentResult.Kind.NONE, handled.kind);

        ExternalClueIntentHelper.ExternalIntentResult processTextResult =
                ExternalClueIntentHelper.parseIntentFields(
                        false,
                        Intent.ACTION_PROCESS_TEXT,
                        "江之岛展望灯台",
                        null
                );
        assertEquals(ExternalClueIntentHelper.ExternalIntentResult.Kind.PROCESS_TEXT, processTextResult.kind);
        assertTrue(processTextResult.prefillPrompt.contains("江之岛展望灯台"));
        assertFalse(processTextResult.hasCoordinates);
        assertFalse(processTextResult.sourceSummary.isEmpty());

        ExternalClueIntentHelper.ExternalIntentResult geoResult =
                ExternalClueIntentHelper.parseIntentFields(
                        false,
                        Intent.ACTION_VIEW,
                        null,
                        "geo:35.3067,139.5005?q=35.3067,139.5005(%E9%8E%8C%E5%80%89%E9%AB%98%E6%A0%A1%E5%89%8D)"
                );
        assertEquals(ExternalClueIntentHelper.ExternalIntentResult.Kind.GEO_URI, geoResult.kind);
        assertTrue(geoResult.hasCoordinates);
        assertEquals(35.3067, geoResult.latitude, 0.0001);
        assertEquals(139.5005, geoResult.longitude, 0.0001);
        assertEquals("鎌倉高校前", geoResult.contextLocationName);
        assertTrue(geoResult.sourceSummary.contains("鎌倉高校前"));

        ExternalClueIntentHelper.ExternalIntentResult nonGeoView =
                ExternalClueIntentHelper.parseIntentFields(
                        false,
                        Intent.ACTION_VIEW,
                        null,
                        "https://example.com"
                );
        assertEquals(ExternalClueIntentHelper.ExternalIntentResult.Kind.NONE, nonGeoView.kind);

        assertEquals(
                ExternalClueIntentHelper.ExternalIntentResult.Kind.NONE,
                ExternalClueIntentHelper.parseIntent(null).kind
        );
    }

    @Test
    public void parseClipboardClueRecognizesAllPlatformsGeoCoordsAndPlainText() {
        assertNull(ExternalClueIntentHelper.parseClipboardClue(null));
        assertNull(ExternalClueIntentHelper.parseClipboardClue("   \n\t "));

        ExternalClueIntentHelper.ClipboardClue anitabi =
                ExternalClueIntentHelper.parseClipboardClue("https://www.anitabi.cn/map?bangumiId=296659");
        assertNotNull(anitabi);
        assertEquals("Anitabi 巡礼地图", anitabi.sourceLabel);
        assertEquals("https://www.anitabi.cn/map?bangumiId=296659", anitabi.detectedUrl);
        assertTrue(anitabi.prefillPrompt.contains("Anitabi"));

        ExternalClueIntentHelper.ClipboardClue googleShort =
                ExternalClueIntentHelper.parseClipboardClue("https://maps.app.goo.gl/abc123XYZ");
        assertNotNull(googleShort);
        assertEquals("Google 地图", googleShort.sourceLabel);
        assertEquals("https://maps.app.goo.gl/abc123XYZ", googleShort.detectedUrl);

        ExternalClueIntentHelper.ClipboardClue googleWithCoords =
                ExternalClueIntentHelper.parseClipboardClue(
                        "https://www.google.com/maps/place/Tokyo/@35.681236,139.767125,17z"
                );
        assertNotNull(googleWithCoords);
        assertEquals("Google 地图", googleWithCoords.sourceLabel);
        assertTrue(googleWithCoords.hasCoordinates);
        assertEquals(35.681236, googleWithCoords.latitude, 0.0001);
        assertEquals(139.767125, googleWithCoords.longitude, 0.0001);

        ExternalClueIntentHelper.ClipboardClue amap =
                ExternalClueIntentHelper.parseClipboardClue("高德分享 https://surl.amap.com/demo123 看看这个点");
        assertNotNull(amap);
        assertEquals("高德地图", amap.sourceLabel);
        assertEquals("https://surl.amap.com/demo123", amap.detectedUrl);

        ExternalClueIntentHelper.ClipboardClue baidu =
                ExternalClueIntentHelper.parseClipboardClue("https://map.baidu.com/poi/test");
        assertNotNull(baidu);
        assertEquals("百度地图", baidu.sourceLabel);

        ExternalClueIntentHelper.ClipboardClue apple =
                ExternalClueIntentHelper.parseClipboardClue("https://maps.apple.com/?ll=35.3067,139.5005&q=Kamakura");
        assertNotNull(apple);
        assertEquals("Apple 地图", apple.sourceLabel);
        assertTrue(apple.hasCoordinates);
        assertEquals(35.3067, apple.latitude, 0.0001);
        assertEquals(139.5005, apple.longitude, 0.0001);

        ExternalClueIntentHelper.ClipboardClue xhsShort =
                ExternalClueIntentHelper.parseClipboardClue("镰仓必去打卡点 http://xhslink.com/a/abc123 复制打开小红书");
        assertNotNull(xhsShort);
        assertEquals("小红书", xhsShort.sourceLabel);
        assertEquals("http://xhslink.com/a/abc123", xhsShort.detectedUrl);

        ExternalClueIntentHelper.ClipboardClue xhsWeb =
                ExternalClueIntentHelper.parseClipboardClue("https://www.xiaohongshu.com/explore/123456");
        assertNotNull(xhsWeb);
        assertEquals("小红书", xhsWeb.sourceLabel);

        ExternalClueIntentHelper.ClipboardClue biliShort =
                ExternalClueIntentHelper.parseClipboardClue("【圣地巡礼】 https://b23.tv/BV1xx411c7mD");
        assertNotNull(biliShort);
        assertEquals("Bilibili", biliShort.sourceLabel);
        assertEquals("https://b23.tv/BV1xx411c7mD", biliShort.detectedUrl);

        ExternalClueIntentHelper.ClipboardClue biliWeb =
                ExternalClueIntentHelper.parseClipboardClue("https://www.bilibili.com/video/BV1xx411c7mD");
        assertNotNull(biliWeb);
        assertEquals("Bilibili", biliWeb.sourceLabel);

        ExternalClueIntentHelper.ClipboardClue geoClip =
                ExternalClueIntentHelper.parseClipboardClue("geo:35.3067,139.5005?q=35.3067,139.5005(Kamakura)");
        assertNotNull(geoClip);
        assertEquals("地图坐标", geoClip.sourceLabel);
        assertTrue(geoClip.hasCoordinates);
        assertEquals("Kamakura", geoClip.displayPreview);

        ExternalClueIntentHelper.ClipboardClue rawCoords =
                ExternalClueIntentHelper.parseClipboardClue("35.3067, 139.5005");
        assertNotNull(rawCoords);
        assertEquals("经纬度坐标", rawCoords.sourceLabel);
        assertTrue(rawCoords.hasCoordinates);
        assertEquals(35.3067, rawCoords.latitude, 0.0001);
        assertEquals(139.5005, rawCoords.longitude, 0.0001);

        ExternalClueIntentHelper.ClipboardClue plainPlace =
                ExternalClueIntentHelper.parseClipboardClue("孤独摇滚 下北泽 SHELTER");
        assertNotNull(plainPlace);
        assertEquals("地点文本", plainPlace.sourceLabel);
        assertFalse(plainPlace.hasCoordinates);
        assertEquals("", plainPlace.detectedUrl);
        assertTrue(plainPlace.prefillPrompt.contains("孤独摇滚 下北泽 SHELTER"));
    }
}
