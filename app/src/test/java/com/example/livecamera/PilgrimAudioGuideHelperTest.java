package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ActivityNotFoundException;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

public class PilgrimAudioGuideHelperTest {

    @Test
    public void sanitizeForSpeechHandlesNullBlankAndPlainText() {
        assertEquals("", PilgrimAudioGuideHelper.sanitizeForSpeech(null));
        assertEquals("", PilgrimAudioGuideHelper.sanitizeForSpeech(""));
        assertEquals("", PilgrimAudioGuideHelper.sanitizeForSpeech("   \n\t  \r\n "));
        assertEquals(
                "镰仓高校前是灌篮高手经典巡礼机位。",
                PilgrimAudioGuideHelper.sanitizeForSpeech("  镰仓高校前是灌篮高手经典巡礼机位。  ")
        );
    }

    @Test
    public void sanitizeForSpeechStripsFencedCodeBlocksAndMarkdownSyntax() {
        String markdown = ""
                + "# 镰仓巡礼导览\n"
                + "> **重点提示**：建议使用 `江之电一日券`。\n"
                + "```json\n"
                + "{\"spot\": \"kamakura\", \"lat\": 35.3067}\n"
                + "```\n"
                + "- *上午* 打卡 __镰仓高校前__\n"
                + "* ~~跳过排队~~ 步行前往江之岛\n"
                + "---\n"
                + "### 注意事项\n"
                + "注意电车通行安全";

        String cleaned = PilgrimAudioGuideHelper.sanitizeForSpeech(markdown);

        assertFalse(cleaned.contains("```"));
        assertFalse(cleaned.contains("\"spot\""));
        assertFalse(cleaned.contains("35.3067"));
        assertFalse(cleaned.contains("#"));
        assertFalse(cleaned.contains("**"));
        assertFalse(cleaned.contains("__"));
        assertFalse(cleaned.contains("~~"));
        assertFalse(cleaned.contains("`"));
        assertFalse(cleaned.contains("---"));

        assertTrue(cleaned.contains("镰仓巡礼导览"));
        assertTrue(cleaned.contains("重点提示"));
        assertTrue(cleaned.contains("江之电一日券"));
        assertTrue(cleaned.contains("上午 打卡 镰仓高校前"));
        assertTrue(cleaned.contains("跳过排队 步行前往江之岛"));
        assertTrue(cleaned.contains("注意事项，注意电车通行安全"));
    }

    @Test
    public void sanitizeForSpeechConvertsMarkdownLinksAndStripsBareUrls() {
        String input = "参考 [Anitabi 地图](https://www.anitabi.cn/map?bangumiId=296659) 和 "
                + "官网(https://example.com/guide?day=1) 或 http://maps.example.org/spot 获取坐标";

        String cleaned = PilgrimAudioGuideHelper.sanitizeForSpeech(input);

        assertTrue(cleaned.contains("Anitabi 地图"));
        assertTrue(cleaned.contains("官网"));
        assertTrue(cleaned.contains("获取坐标"));
        assertFalse(cleaned.contains("http://"));
        assertFalse(cleaned.contains("https://"));
        assertFalse(cleaned.contains("anitabi.cn"));
        assertFalse(cleaned.contains("()"));
        assertFalse(cleaned.contains("["));
        assertFalse(cleaned.contains("]"));
    }

    @Test
    public void sanitizeForSpeechCollapsesWhitespaceAndNewlinesIntoCleanPauses() {
        String multiline = "第一站   镰仓高校前\n\n\n第二站\t\t江之岛展望灯台。\n第三站 稻村崎看日落";
        String cleaned = PilgrimAudioGuideHelper.sanitizeForSpeech(multiline);

        assertEquals("第一站 镰仓高校前，第二站 江之岛展望灯台。第三站 稻村崎看日落", cleaned);
        assertFalse(cleaned.contains("。，"));
        assertFalse(cleaned.contains("，，"));
    }

    @Test
    public void sanitizeForSpeechTrimsCleanlyToMaxSpeechChars() {
        StringBuilder sentences = new StringBuilder();
        for (int i = 0; i < 120; i++) {
            sentences.append("这是第").append(i).append("段圣地巡礼语音导览解说内容。");
        }
        String cleaned = PilgrimAudioGuideHelper.sanitizeForSpeech(sentences.toString());
        assertTrue(cleaned.length() <= PilgrimAudioGuideHelper.MAX_SPEECH_CHARS);
        assertTrue(cleaned.length() > PilgrimAudioGuideHelper.MAX_SPEECH_CHARS - 120);
        assertTrue(cleaned.endsWith("。"));

        StringBuilder unbroken = new StringBuilder();
        for (int i = 0; i < 1500; i++) {
            unbroken.append('巡');
        }
        String hardClamped = PilgrimAudioGuideHelper.sanitizeForSpeech(unbroken.toString());
        assertEquals(PilgrimAudioGuideHelper.MAX_SPEECH_CHARS, hardClamped.length());
    }

    @Test
    public void nextSpeedCyclesThroughAllStepsAndHandlesEdgeValues() {
        assertEquals(3, PilgrimAudioGuideHelper.SPEED_STEPS.length);
        assertEquals(1.25f, PilgrimAudioGuideHelper.nextSpeed(1.0f), 0.001f);
        assertEquals(1.5f, PilgrimAudioGuideHelper.nextSpeed(1.25f), 0.001f);
        assertEquals(1.0f, PilgrimAudioGuideHelper.nextSpeed(1.5f), 0.001f);

        assertEquals(1.0f, PilgrimAudioGuideHelper.nextSpeed(0.5f), 0.001f);
        assertEquals(1.0f, PilgrimAudioGuideHelper.nextSpeed(2.0f), 0.001f);
        assertEquals(1.0f, PilgrimAudioGuideHelper.nextSpeed(Float.NaN), 0.001f);
    }

    @Test
    public void formatSpeedLabelFormatsStandardAndFallbackSpeeds() {
        assertEquals("1.0x", PilgrimAudioGuideHelper.formatSpeedLabel(1.0f));
        assertEquals("1.25x", PilgrimAudioGuideHelper.formatSpeedLabel(1.25f));
        assertEquals("1.5x", PilgrimAudioGuideHelper.formatSpeedLabel(1.5f));
        assertEquals("1.0x", PilgrimAudioGuideHelper.formatSpeedLabel(0f));
        assertEquals("1.0x", PilgrimAudioGuideHelper.formatSpeedLabel(Float.NaN));
        assertEquals("1.75x", PilgrimAudioGuideHelper.formatSpeedLabel(1.75f));
    }

    @Test
    public void detectPreferredLocaleDistinguishesChineseAndJapaneseKana() {
        assertEquals(
                Locale.SIMPLIFIED_CHINESE,
                PilgrimAudioGuideHelper.detectPreferredLocale("镰仓高校前是灌篮高手经典巡礼圣地")
        );
        assertEquals(
                Locale.SIMPLIFIED_CHINESE,
                PilgrimAudioGuideHelper.detectPreferredLocale("动漫の圣地巡礼攻略指南")
        );
        assertEquals(
                Locale.JAPAN,
                PilgrimAudioGuideHelper.detectPreferredLocale("鎌倉高校前の踏切はとても綺麗です")
        );
        assertEquals(
                Locale.JAPAN,
                PilgrimAudioGuideHelper.detectPreferredLocale("ありがとうございます")
        );
    }

    @Test
    public void openSystemTtsSettingsFallsBackAcrossSettingsIntents() {
        assertNotNull(PilgrimAudioGuideHelper.createSystemTtsSettingsIntent());
        assertEquals(3, PilgrimAudioGuideHelper.createSystemTtsFallbackIntents().size());
        assertFalse(PilgrimAudioGuideHelper.openSystemTtsSettings(null));

        AtomicInteger attemptsFailFirstTwo = new AtomicInteger(0);
        ContextWrapper fallbackContext = new ContextWrapper(null) {
            @Override
            public void startActivity(Intent intent) {
                int attempt = attemptsFailFirstTwo.incrementAndGet();
                if (attempt <= 2) {
                    throw new ActivityNotFoundException("Not available");
                }
            }
        };
        assertTrue(PilgrimAudioGuideHelper.openSystemTtsSettings(fallbackContext));
        assertEquals(3, attemptsFailFirstTwo.get());

        AtomicInteger attemptsFailAll = new AtomicInteger(0);
        ContextWrapper unavailableContext = new ContextWrapper(null) {
            @Override
            public void startActivity(Intent intent) {
                attemptsFailAll.incrementAndGet();
                throw new ActivityNotFoundException("None available");
            }
        };
        assertFalse(PilgrimAudioGuideHelper.openSystemTtsSettings(unavailableContext));
        assertEquals(3, attemptsFailAll.get());
    }

    @Test
    public void selectFallbackEnginePackagePrioritizesGoogleTtsAndSkipsAlreadyTried() {
        assertNull(PilgrimAudioGuideHelper.selectFallbackEnginePackage(null, null));
        assertNull(PilgrimAudioGuideHelper.selectFallbackEnginePackage(Collections.emptyList(), null));
        assertNull(PilgrimAudioGuideHelper.selectFallbackEnginePackage(Arrays.asList(null, "", "   "), null));

        assertEquals(
                "com.google.android.tts",
                PilgrimAudioGuideHelper.selectFallbackEnginePackage(
                        Arrays.asList("com.coloros.tts", "com.google.android.tts", "com.iflytek.speechsuite"),
                        null
                )
        );
        assertEquals(
                "com.coloros.tts",
                PilgrimAudioGuideHelper.selectFallbackEnginePackage(
                        Arrays.asList("com.coloros.tts", "com.google.android.tts", "com.iflytek.speechsuite"),
                        "com.google.android.tts"
                )
        );
        assertEquals(
                "com.iflytek.speechsuite",
                PilgrimAudioGuideHelper.selectFallbackEnginePackage(
                        Arrays.asList("   ", "com.coloros.tts", " com.iflytek.speechsuite "),
                        "com.coloros.tts"
                )
        );
        assertNull(
                PilgrimAudioGuideHelper.selectFallbackEnginePackage(
                        Collections.singletonList("com.google.android.tts"),
                        "com.google.android.tts"
                )
        );
    }

    @Test
    public void discoverTtsEnginePackagesReturnsEmptySafelyForNullContextOrMissingPm() {
        assertTrue(PilgrimAudioGuideHelper.discoverTtsEnginePackages(null).isEmpty());

        ContextWrapper nullPmContext = new ContextWrapper(null) {
            @Override
            public PackageManager getPackageManager() {
                return null;
            }
        };
        assertTrue(PilgrimAudioGuideHelper.discoverTtsEnginePackages(nullPmContext).isEmpty());
    }
}
