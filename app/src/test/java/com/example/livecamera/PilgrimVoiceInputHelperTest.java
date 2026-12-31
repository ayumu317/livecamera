package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.speech.RecognizerIntent;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

public class PilgrimVoiceInputHelperTest {

    @Test
    public void createDictationIntentAndPromptHintResolutionUseDefaultAndCustomPrompts() {
        assertNotNull(PilgrimVoiceInputHelper.createDictationIntent(null));
        assertNotNull(PilgrimVoiceInputHelper.createDictationIntent("说出想记录的巡礼心得"));

        assertEquals(
                "请说出想查询的圣地、作品或行程需求",
                PilgrimVoiceInputHelper.resolvePromptHint(null)
        );
        assertEquals(
                "请说出想查询的圣地、作品或行程需求",
                PilgrimVoiceInputHelper.resolvePromptHint("   \n\t  ")
        );
        assertEquals(
                "请说出你的巡礼笔记",
                PilgrimVoiceInputHelper.resolvePromptHint("  请说出你的巡礼笔记  ")
        );
    }

    @Test
    public void extractBestTranscriptHandlesNullEmptyAndWhitespaceCandidates() {
        assertNull(PilgrimVoiceInputHelper.extractBestTranscript(null));
        assertNull(PilgrimVoiceInputHelper.selectBestTranscript(null));
        assertNull(PilgrimVoiceInputHelper.selectBestTranscript(Collections.emptyList()));
        assertNull(PilgrimVoiceInputHelper.selectBestTranscript(Arrays.asList(null, "", "   ", "\t\n")));

        assertEquals(
                "镰仓高校前",
                PilgrimVoiceInputHelper.selectBestTranscript(Arrays.asList("   ", "  镰仓高校前  ", "江之岛"))
        );

        Intent fakeIntent = new Intent() {
            @Override
            public ArrayList<String> getStringArrayListExtra(String name) {
                if (RecognizerIntent.EXTRA_RESULTS.equals(name)) {
                    return new ArrayList<>(Arrays.asList("", "  下北泽 SHELTER ", "下北泽"));
                }
                return null;
            }
        };
        assertEquals("下北泽 SHELTER", PilgrimVoiceInputHelper.extractBestTranscript(fakeIntent));
    }

    @Test
    public void mergeTranscriptWithDraftReturnsTrimmedTranscriptWhenDraftIsBlank() {
        assertEquals("", PilgrimVoiceInputHelper.mergeTranscriptWithDraft(null, null));
        assertEquals("", PilgrimVoiceInputHelper.mergeTranscriptWithDraft("   ", "   "));
        assertEquals(
                "镰仓高校前一日巡礼",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft(null, "  镰仓高校前一日巡礼  ")
        );
        assertEquals(
                "孤独摇滚 下北泽",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("  \n\t ", " 孤独摇滚 下北泽 ")
        );
    }

    @Test
    public void mergeTranscriptWithDraftPreservesDraftWhenTranscriptIsBlank() {
        assertEquals(
                "想去镰仓高校前看夕阳",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("想去镰仓高校前看夕阳", null)
        );
        assertEquals(
                "想去镰仓高校前看夕阳",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("想去镰仓高校前看夕阳", "   ")
        );
        assertEquals(
                "Day 1 Shinjuku ",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("Day 1 Shinjuku ", "")
        );
    }

    @Test
    public void mergeTranscriptWithDraftOmitsSpaceAfterCjkPunctuationAndBeforePunctuation() {
        assertEquals(
                "镰仓高校前，下午去江之岛",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("镰仓高校前，", "  下午去江之岛 ")
        );
        assertEquals(
                "今天打卡了须贺神社。光影很美",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("今天打卡了须贺神社。", "光影很美")
        );
        assertEquals(
                "镰仓高校前，想去江之岛",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("镰仓高校前", "，想去江之岛")
        );
        assertEquals(
                "（镰仓高校前",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("（", "镰仓高校前")
        );
    }

    @Test
    public void mergeTranscriptWithDraftInsertsSingleSpaceAtAsciiWordAndPhraseBoundaries() {
        assertEquals(
                "Kamakura Station",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("Kamakura", "Station")
        );
        assertEquals(
                "Kamakura Station",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("Kamakura   ", "  Station ")
        );
        assertEquals(
                "Day 1 Shibuya",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("Day 1", "Shibuya")
        );
        assertEquals(
                "镰仓高校前 江之岛",
                PilgrimVoiceInputHelper.mergeTranscriptWithDraft("镰仓高校前", "江之岛")
        );
    }

    @Test
    public void isVoiceInputAvailableReturnsFalseSafelyWithoutHandler() {
        assertFalse(PilgrimVoiceInputHelper.isVoiceInputAvailable(null));

        ContextWrapper nullPmContext = new ContextWrapper(null) {
            @Override
            public PackageManager getPackageManager() {
                return null;
            }
        };
        assertFalse(PilgrimVoiceInputHelper.isVoiceInputAvailable(nullPmContext));
    }
}
