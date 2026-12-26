package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public class MediaStoreSaveHelperTest {

    @Test
    public void albumConstantsUseUnifiedChinesePilgrimCameraFolder() {
        assertEquals("巡礼相机", MediaStoreSaveHelper.ALBUM_FOLDER_NAME);
        assertEquals("Pictures/巡礼相机", MediaStoreSaveHelper.ALBUM_RELATIVE_PATH);
        assertFalse(MediaStoreSaveHelper.ALBUM_RELATIVE_PATH.contains("PilgrimCamera"));
    }

    @Test
    public void sanitizeFileNamePrefixHandlesNullBlankChineseAndUnsafePathChars() {
        assertEquals("pilgrim_export", MediaStoreSaveHelper.sanitizeFileNamePrefix(null));
        assertEquals("pilgrim_export", MediaStoreSaveHelper.sanitizeFileNamePrefix(""));
        assertEquals("pilgrim_export", MediaStoreSaveHelper.sanitizeFileNamePrefix("   \t  "));
        assertEquals("pilgrim_export", MediaStoreSaveHelper.sanitizeFileNamePrefix("///...***???"));

        assertEquals("pilgrim_long", MediaStoreSaveHelper.sanitizeFileNamePrefix("pilgrim_long"));
        assertEquals("pilgrim_long", MediaStoreSaveHelper.sanitizeFileNamePrefix("  pilgrim_long.PNG "));
        assertEquals("孤独摇滚_下北泽", MediaStoreSaveHelper.sanitizeFileNamePrefix("孤独摇滚 / 下北泽"));

        String sanitizedTraversal = MediaStoreSaveHelper.sanitizeFileNamePrefix("../../bad:path*name?.png");
        assertEquals("bad_path_name", sanitizedTraversal);
        assertFalse(sanitizedTraversal.contains("/"));
        assertFalse(sanitizedTraversal.contains(".."));
        assertFalse(sanitizedTraversal.contains(":"));
    }

    @Test
    public void sanitizeFileNamePrefixTruncatesLongInputsCleanlyWithoutTrailingSeparators() {
        String longInput = "pilgrim_diary_long_export_1234567890_extra_tail";
        String sanitized = MediaStoreSaveHelper.sanitizeFileNamePrefix(longInput);
        assertTrue(sanitized.length() <= 32);
        assertFalse(sanitized.endsWith("_"));
        assertFalse(sanitized.endsWith("-"));
    }

    @Test
    public void buildExportDisplayNameFormatsDeterministicTimestampedPngName() {
        TimeZone shanghai = TimeZone.getTimeZone("Asia/Shanghai");
        Calendar cal = Calendar.getInstance(shanghai);
        cal.clear();
        cal.set(2026, Calendar.DECEMBER, 25, 15, 35, 0);
        long fixedTimestamp = cal.getTimeInMillis();

        String explicitTzName = MediaStoreSaveHelper.buildExportDisplayName(
                "pilgrim_long",
                fixedTimestamp,
                shanghai
        );
        assertEquals("pilgrim_long_20261225_153500.png", explicitTzName);

        String defaultTzName = MediaStoreSaveHelper.buildExportDisplayName(
                "  巡礼路书 / 镰仓  ",
                fixedTimestamp
        );
        assertTrue(defaultTzName.startsWith("巡礼路书_镰仓_"));
        assertTrue(defaultTzName.matches("^巡礼路书_镰仓_\\d{8}_\\d{6}\\.png$"));

        String fallbackZeroTs = MediaStoreSaveHelper.buildExportDisplayName(null, 0L);
        assertTrue(fallbackZeroTs.matches("^pilgrim_export_\\d{8}_\\d{6}\\.png$"));
    }
}
