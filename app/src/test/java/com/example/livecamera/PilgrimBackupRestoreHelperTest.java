package com.example.livecamera;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class PilgrimBackupRestoreHelperTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void fullZipExportAndRestoreRoundTrip_preservesRecordsAndBinaryPhotos() throws Exception {
        PilgrimRecord first = createRecord(
                "你的名字。",
                "须贺神社阶梯",
                "黄昏光影与电影海报高度一致",
                "file:///mock/photo_suga.jpg",
                "https://cdn.example.com/ref/suga.jpg",
                1715000100000L
        );
        PilgrimRecord second = createRecord(
                "灌篮高手",
                "镰仓高校前站道口",
                "电车经过瞬间抓拍",
                "file:///mock/photo_kamakura.jpg",
                "https://cdn.example.com/ref/kamakura.jpg",
                1715000200000L
        );
        PilgrimRecord thirdNoPhoto = createRecord(
                "孤独摇滚！",
                "下北泽 SHELTER",
                "纯文字巡礼备忘",
                "",
                "",
                1715000300000L
        );

        byte[] photoBytes1 = new byte[] {
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x11, 0x22
        };
        byte[] photoBytes2 = new byte[] {
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0x7A, 0x7B, 0x7C, 0x7D, 0x7E, 0x7F
        };
        Map<String, byte[]> mockPhotos = new HashMap<>();
        mockPhotos.put(first.localImageUri, photoBytes1);
        mockPhotos.put(second.localImageUri, photoBytes2);

        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        long exportTime = 1715000500000L;
        PilgrimBackupRestoreHelper.ExportSummary exportSummary =
                PilgrimBackupRestoreHelper.exportToZipStream(
                        Arrays.asList(first, second, thirdNoPhoto),
                        zipBuffer,
                        uri -> {
                            byte[] data = mockPhotos.get(uri);
                            return data == null ? null : new ByteArrayInputStream(data);
                        },
                        exportTime
                );

        assertEquals(3, exportSummary.recordCount);
        assertEquals(2, exportSummary.photoCount);
        assertEquals(exportTime, exportSummary.exportedAtMs);

        File restoreDir = tempFolder.newFolder("diary_images");
        List<PilgrimRecord> inserted = new ArrayList<>();
        PilgrimBackupRestoreHelper.RestoreSummary restoreSummary =
                PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                        new ByteArrayInputStream(zipBuffer.toByteArray()),
                        Collections.emptyList(),
                        restoreDir,
                        inserted::add,
                        null
                );

        assertEquals(3, restoreSummary.totalInArchive);
        assertEquals(3, restoreSummary.importedCount);
        assertEquals(0, restoreSummary.skippedDuplicates);
        assertEquals(2, restoreSummary.restoredPhotoCount);
        assertEquals(3, inserted.size());

        PilgrimRecord restored1 = inserted.get(0);
        assertEquals(first.animeName, restored1.animeName);
        assertEquals(first.locationName, restored1.locationName);
        assertEquals(first.description, restored1.description);
        assertEquals(first.referenceImageUrl, restored1.referenceImageUrl);
        assertEquals(first.timestamp, restored1.timestamp);
        assertTrue(restored1.localImageUri.startsWith("file://"));
        File restoredFile1 = new File(restored1.localImageUri.substring("file://".length()));
        assertTrue(restoredFile1.getName().startsWith("diary_restore_" + first.timestamp + "_0"));
        assertTrue(restoredFile1.getName().endsWith(".jpg"));
        assertArrayEquals(photoBytes1, readFileBytes(restoredFile1));

        PilgrimRecord restored2 = inserted.get(1);
        assertEquals(second.animeName, restored2.animeName);
        assertEquals(second.locationName, restored2.locationName);
        assertTrue(restored2.localImageUri.startsWith("file://"));
        File restoredFile2 = new File(restored2.localImageUri.substring("file://".length()));
        assertArrayEquals(photoBytes2, readFileBytes(restoredFile2));

        PilgrimRecord restored3 = inserted.get(2);
        assertEquals(thirdNoPhoto.animeName, restored3.animeName);
        assertEquals("", restored3.localImageUri);
    }

    @Test
    public void repeatedImport_deduplicatesExistingAndInArchiveDuplicates() throws Exception {
        PilgrimRecord rec1 = createRecord(
                "Your Name",
                "Suga Shrine",
                "desc 1",
                "file:///mock/a.jpg",
                "",
                1716000001000L
        );
        PilgrimRecord rec2 = createRecord(
                "Slam Dunk",
                "Kamakura Crossing",
                "desc 2",
                "",
                "",
                1716000002000L
        );

        ByteArrayOutputStream zipBuffer = new ByteArrayOutputStream();
        PilgrimBackupRestoreHelper.exportToZipStream(
                Arrays.asList(rec1, rec2),
                zipBuffer,
                uri -> new ByteArrayInputStream(new byte[] {1, 2, 3, 4}),
                1716000099000L
        );

        File restoreDir = tempFolder.newFolder("dedupe_photos");
        List<PilgrimRecord> dbRecords = new ArrayList<>();

        PilgrimBackupRestoreHelper.RestoreSummary firstRun =
                PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                        new ByteArrayInputStream(zipBuffer.toByteArray()),
                        dbRecords,
                        restoreDir,
                        dbRecords::add,
                        null
                );
        assertEquals(2, firstRun.importedCount);
        assertEquals(0, firstRun.skippedDuplicates);
        assertEquals(1, firstRun.restoredPhotoCount);

        List<PilgrimRecord> secondRunInserted = new ArrayList<>();
        PilgrimBackupRestoreHelper.RestoreSummary secondRun =
                PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                        new ByteArrayInputStream(zipBuffer.toByteArray()),
                        dbRecords,
                        restoreDir,
                        secondRunInserted::add,
                        null
                );
        assertEquals(0, secondRun.importedCount);
        assertEquals(2, secondRun.skippedDuplicates);
        assertEquals(0, secondRun.restoredPhotoCount);
        assertEquals(2, secondRun.totalInArchive);
        assertTrue(secondRunInserted.isEmpty());

        // Also verify case/whitespace-insensitive in-archive duplicate suppression
        String jsonWithInternalDupes = "["
                + "{\"animeName\":\"  Your Name \",\"locationName\":\"suga shrine\",\"timestamp\":1716000005000},"
                + "{\"animeName\":\"your name\",\"locationName\":\"SUGA SHRINE\",\"timestamp\":1716000005000}"
                + "]";
        List<PilgrimRecord> internalDupeInserted = new ArrayList<>();
        PilgrimBackupRestoreHelper.RestoreSummary internalDupeSummary =
                PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                        new ByteArrayInputStream(jsonWithInternalDupes.getBytes(StandardCharsets.UTF_8)),
                        Collections.emptyList(),
                        restoreDir,
                        internalDupeInserted::add,
                        null
                );
        assertEquals(2, internalDupeSummary.totalInArchive);
        assertEquals(1, internalDupeSummary.importedCount);
        assertEquals(1, internalDupeSummary.skippedDuplicates);
        assertEquals(1, internalDupeInserted.size());
    }

    @Test
    public void rawJsonObjectAndLegacyArray_restoreSuccessfully() throws Exception {
        File restoreDir = tempFolder.newFolder("json_restore");

        // 1. Raw manifest JSON object with UTF-8 BOM
        String manifestJson = "\uFEFF{"
                + "\"formatVersion\": 1,"
                + "\"exportedAtMs\": 1717000000000,"
                + "\"recordCount\": 1,"
                + "\"records\": ["
                + "  {"
                + "    \"animeName\": \"凉宫春日的忧郁\","
                + "    \"locationName\": \"西宫北高校\","
                + "    \"description\": \"上坡路经典视角\","
                + "    \"referenceImageUrl\": \"https://example.com/haruhi.jpg\","
                + "    \"timestamp\": 1717000001000,"
                + "    \"imageEntryName\": \"\""
                + "  }"
                + "]"
                + "}";
        List<PilgrimRecord> fromObject = new ArrayList<>();
        PilgrimBackupRestoreHelper.RestoreSummary objSummary =
                PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                        new ByteArrayInputStream(manifestJson.getBytes(StandardCharsets.UTF_8)),
                        Collections.emptyList(),
                        restoreDir,
                        fromObject::add,
                        null
                );
        assertEquals(1, objSummary.importedCount);
        assertEquals(0, objSummary.skippedDuplicates);
        assertEquals(1, objSummary.totalInArchive);
        assertEquals("凉宫春日的忧郁", fromObject.get(0).animeName);
        assertEquals("西宫北高校", fromObject.get(0).locationName);

        // 2. Legacy raw JSON array (both snake_case from existing diary export and camelCase)
        String legacyArrayJson = "["
                + "  {"
                + "    \"id\": 42,"
                + "    \"anime_name\": \"轻音少女\","
                + "    \"location_name\": \"丰乡小学旧校舍\","
                + "    \"description\": \"音乐室茶桌\","
                + "    \"reference_image_url\": \"https://example.com/kon.jpg\","
                + "    \"timestamp\": 1717000002000"
                + "  },"
                + "  {"
                + "    \"animeName\": \"吹响吧！上低音号\","
                + "    \"locationName\": \"宇治桥\","
                + "    \"description\": \"傍晚河风\","
                + "    \"timestamp\": 1717000003000"
                + "  }"
                + "]";
        List<PilgrimRecord> fromArray = new ArrayList<>();
        PilgrimBackupRestoreHelper.RestoreSummary arrSummary =
                PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                        new ByteArrayInputStream(legacyArrayJson.getBytes(StandardCharsets.UTF_8)),
                        fromObject,
                        restoreDir,
                        fromArray::add,
                        null
                );
        assertEquals(2, arrSummary.totalInArchive);
        assertEquals(2, arrSummary.importedCount);
        assertEquals(0, arrSummary.skippedDuplicates);
        assertEquals("轻音少女", fromArray.get(0).animeName);
        assertEquals("丰乡小学旧校舍", fromArray.get(0).locationName);
        assertEquals("https://example.com/kon.jpg", fromArray.get(0).referenceImageUrl);
        assertEquals("吹响吧！上低音号", fromArray.get(1).animeName);
        assertEquals("宇治桥", fromArray.get(1).locationName);
    }

    @Test
    public void zipSlipTraversalEntries_areSafelyRejectedAndSkipped() throws Exception {
        File parentDir = tempFolder.newFolder("sandbox_parent");
        File targetPhotoDir = new File(parentDir, "diary_images");

        ByteArrayOutputStream maliciousZip = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(maliciousZip)) {
            writeZipEntry(zos, "../evil.jpg", "malicious1".getBytes(StandardCharsets.UTF_8));
            writeZipEntry(zos, "/abs.jpg", "malicious2".getBytes(StandardCharsets.UTF_8));
            writeZipEntry(zos, "images/../../pwn.jpg", "malicious3".getBytes(StandardCharsets.UTF_8));
            writeZipEntry(zos, "images/photo_safe.jpg", new byte[] {9, 8, 7, 6});

            String manifest = "{"
                    + "\"formatVersion\":1,"
                    + "\"exportedAtMs\":1718000000000,"
                    + "\"recordCount\":2,"
                    + "\"records\":["
                    + "  {\"animeName\":\"EvilTest\",\"locationName\":\"SpotA\",\"timestamp\":1718000001000,\"imageEntryName\":\"../evil.jpg\"},"
                    + "  {\"animeName\":\"SafeTest\",\"locationName\":\"SpotB\",\"timestamp\":1718000002000,\"imageEntryName\":\"images/photo_safe.jpg\"}"
                    + "]}";
            writeZipEntry(zos, PilgrimBackupRestoreHelper.MANIFEST_ENTRY_NAME, manifest.getBytes(StandardCharsets.UTF_8));
        }

        List<PilgrimRecord> inserted = new ArrayList<>();
        PilgrimBackupRestoreHelper.RestoreSummary summary =
                PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                        new ByteArrayInputStream(maliciousZip.toByteArray()),
                        Collections.emptyList(),
                        targetPhotoDir,
                        inserted::add,
                        file -> "custom://" + file.getName()
                );

        assertEquals(2, summary.importedCount);
        assertEquals(1, summary.restoredPhotoCount);
        assertFalse(new File(parentDir, "evil.jpg").exists());
        assertFalse(new File(parentDir, "pwn.jpg").exists());
        assertEquals("", inserted.get(0).localImageUri);
        assertTrue(inserted.get(1).localImageUri.startsWith("custom://diary_restore_"));

        File[] filesInTarget = targetPhotoDir.listFiles();
        assertTrue(filesInTarget != null && filesInTarget.length == 1);
        assertArrayEquals(new byte[] {9, 8, 7, 6}, readFileBytes(filesInTarget[0]));
    }

    @Test
    public void filenameSafetyDedupeKeyAndCorruptArchiveHandling() throws Exception {
        long sampleMs = 1715000000000L;
        String expectedDate = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date(sampleMs));
        String filename = PilgrimBackupRestoreHelper.buildDefaultBackupFilename(sampleMs);
        assertEquals("pilgrim-diary-backup-" + expectedDate + ".zip", filename);

        assertTrue(PilgrimBackupRestoreHelper.isSafeZipEntryName("manifest.json"));
        assertTrue(PilgrimBackupRestoreHelper.isSafeZipEntryName("images/photo_0.jpg"));
        assertTrue(PilgrimBackupRestoreHelper.isSafeZipEntryName("images/nested/frame-1.png"));

        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName(null));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName(""));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("   "));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("../evil.jpg"));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("/abs.jpg"));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("\\abs.jpg"));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("images/../../pwn.jpg"));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("images\\photo_0.jpg"));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("C:photo_0.jpg"));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("images/bad\0name.jpg"));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("images/bad\nname.jpg"));
        assertFalse(PilgrimBackupRestoreHelper.isSafeZipEntryName("."));

        assertEquals(
                "12345|kimi no na wa|tokyo",
                PilgrimBackupRestoreHelper.buildDedupeKey(12345L, "  Kimi no Na wa ", " TOKYO ")
        );
        assertEquals("0||", PilgrimBackupRestoreHelper.buildDedupeKey(null));

        File restoreDir = tempFolder.newFolder("corrupt_tests");

        // Empty stream throws IOException
        expectIoException(() -> PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                new ByteArrayInputStream(new byte[0]),
                Collections.emptyList(),
                restoreDir,
                r -> { },
                null
        ));

        // Corrupt non-JSON / non-ZIP bytes throws IOException
        expectIoException(() -> PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                new ByteArrayInputStream("not-a-zip-or-json{{{".getBytes(StandardCharsets.UTF_8)),
                Collections.emptyList(),
                restoreDir,
                r -> { },
                null
        ));

        // ZIP missing manifest.json throws IOException
        ByteArrayOutputStream zipWithoutManifest = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(zipWithoutManifest)) {
            writeZipEntry(zos, "images/photo_0.jpg", new byte[] {1, 2, 3});
        }
        expectIoException(() -> PilgrimBackupRestoreHelper.restoreFromZipOrJsonStream(
                new ByteArrayInputStream(zipWithoutManifest.toByteArray()),
                Collections.emptyList(),
                restoreDir,
                r -> { },
                null
        ));

        // Export tolerates photo opener IOException gracefully
        PilgrimRecord brokenPhotoRecord = createRecord(
                "Frieren",
                "Aureole",
                "note",
                "file:///missing.jpg",
                "",
                1719000000000L
        );
        ByteArrayOutputStream resilientZip = new ByteArrayOutputStream();
        PilgrimBackupRestoreHelper.ExportSummary exportSummary =
                PilgrimBackupRestoreHelper.exportToZipStream(
                        Collections.singletonList(brokenPhotoRecord),
                        resilientZip,
                        uri -> {
                            throw new IOException("simulated missing photo");
                        },
                        1719000001000L
                );
        assertEquals(1, exportSummary.recordCount);
        assertEquals(0, exportSummary.photoCount);
    }

    private interface IoAction {
        void run() throws IOException;
    }

    private static void expectIoException(IoAction action) {
        try {
            action.run();
            fail("Expected IOException");
        } catch (IOException expected) {
            // Expected
        }
    }

    private static PilgrimRecord createRecord(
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

    private static void writeZipEntry(ZipOutputStream zos, String name, byte[] content) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        zos.putNextEntry(entry);
        zos.write(content);
        zos.closeEntry();
    }

    private static byte[] readFileBytes(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = fis.read(buf)) != -1) {
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }
}
