package com.example.livecamera;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Pure JVM-testable ZIP/JSON backup & restore engine for Pilgrim Diary records and local photos,
 * paired with Android Storage Access Framework (SAF) convenience wrappers.
 */
public final class PilgrimBackupRestoreHelper {

    public static final int BACKUP_FORMAT_VERSION = 1;
    public static final String MANIFEST_ENTRY_NAME = "manifest.json";
    public static final String IMAGES_DIR_PREFIX = "images/";
    public static final String MIME_TYPE_ZIP = "application/zip";
    public static final String[] OPEN_BACKUP_MIME_TYPES = new String[] {
            "application/zip",
            "application/json",
            "application/octet-stream",
            "*/*"
    };
    public static final int MAX_ZIP_ENTRIES = 1000;
    public static final long MAX_SINGLE_ENTRY_BYTES = 25L * 1024L * 1024L;

    private static final int IO_BUFFER_SIZE = 8192;
    private static final String RESTORE_PHOTO_DIR_NAME = "diary_images";

    public static final class ExportSummary {
        public final int recordCount;
        public final int photoCount;
        public final long exportedAtMs;

        public ExportSummary(int recordCount, int photoCount, long exportedAtMs) {
            this.recordCount = Math.max(0, recordCount);
            this.photoCount = Math.max(0, photoCount);
            this.exportedAtMs = Math.max(0L, exportedAtMs);
        }
    }

    public static final class RestoreSummary {
        public final int importedCount;
        public final int skippedDuplicates;
        public final int restoredPhotoCount;
        public final int totalInArchive;

        public RestoreSummary(
                int importedCount,
                int skippedDuplicates,
                int restoredPhotoCount,
                int totalInArchive
        ) {
            this.importedCount = Math.max(0, importedCount);
            this.skippedDuplicates = Math.max(0, skippedDuplicates);
            this.restoredPhotoCount = Math.max(0, restoredPhotoCount);
            this.totalInArchive = Math.max(0, totalInArchive);
        }
    }

    public static final class LocalDiaryBackupStats {
        public final int totalRecords;
        public final int localPhotoCount;

        public LocalDiaryBackupStats(int totalRecords, int localPhotoCount) {
            this.totalRecords = Math.max(0, totalRecords);
            this.localPhotoCount = Math.max(0, localPhotoCount);
        }
    }

    public interface ImageStreamOpener {
        @Nullable
        InputStream open(@NonNull String localImageUri) throws IOException;
    }

    public interface RecordInserter {
        void insert(@NonNull PilgrimRecord record);
    }

    public interface FileUriFormatter {
        @NonNull
        String format(@NonNull File file);
    }

    private static final class ParsedArchiveRecord {
        @NonNull final String animeName;
        @NonNull final String locationName;
        @NonNull final String description;
        @NonNull final String referenceImageUrl;
        final long timestamp;
        @NonNull final String imageEntryName;

        ParsedArchiveRecord(
                @NonNull String animeName,
                @NonNull String locationName,
                @NonNull String description,
                @NonNull String referenceImageUrl,
                long timestamp,
                @NonNull String imageEntryName
        ) {
            this.animeName = animeName;
            this.locationName = locationName;
            this.description = description;
            this.referenceImageUrl = referenceImageUrl;
            this.timestamp = timestamp;
            this.imageEntryName = imageEntryName;
        }
    }

    private PilgrimBackupRestoreHelper() {
    }

    @NonNull
    public static String buildDefaultBackupFilename(long nowMs) {
        long safeTime = Math.max(0L, nowMs);
        SimpleDateFormat formatter = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US);
        return "pilgrim-diary-backup-" + formatter.format(new Date(safeTime)) + ".zip";
    }

    @NonNull
    public static String buildDedupeKey(@Nullable PilgrimRecord record) {
        if (record == null) {
            return buildDedupeKey(0L, null, null);
        }
        return buildDedupeKey(record.timestamp, record.animeName, record.locationName);
    }

    @NonNull
    public static String buildDedupeKey(
            long timestamp,
            @Nullable String animeName,
            @Nullable String locationName
    ) {
        String normalizedAnime = safeTrim(animeName).toLowerCase(Locale.ROOT);
        String normalizedLocation = safeTrim(locationName).toLowerCase(Locale.ROOT);
        return timestamp + "|" + normalizedAnime + "|" + normalizedLocation;
    }

    public static boolean isSafeZipEntryName(@Nullable String entryName) {
        if (entryName == null || entryName.trim().isEmpty()) {
            return false;
        }
        if (entryName.startsWith("/") || entryName.startsWith("\\")) {
            return false;
        }
        if (entryName.equals(".") || entryName.startsWith("./")) {
            return false;
        }
        if (entryName.contains("..") || entryName.contains(":") || entryName.contains("\\")) {
            return false;
        }
        for (int i = 0; i < entryName.length(); i++) {
            char ch = entryName.charAt(i);
            if (ch < 0x20 || ch == 0x7F) {
                return false;
            }
        }
        return true;
    }

    @NonNull
    public static ExportSummary exportToZipStream(
            @Nullable List<PilgrimRecord> records,
            @NonNull OutputStream outputStream,
            @Nullable ImageStreamOpener photoOpener,
            long nowMs
    ) throws IOException {
        long safeExportedAtMs = Math.max(0L, nowMs);
        List<PilgrimRecord> validRecords = new ArrayList<>();
        if (records != null) {
            for (PilgrimRecord record : records) {
                if (record != null) {
                    validRecords.add(record);
                }
            }
        }

        ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(outputStream, IO_BUFFER_SIZE));
        JsonArray recordsArray = new JsonArray();
        int photoCount = 0;

        for (int idx = 0; idx < validRecords.size(); idx++) {
            PilgrimRecord record = validRecords.get(idx);
            String imageEntryName = "";
            String localImageUri = safeTrim(record.localImageUri);
            if (photoOpener != null && !localImageUri.isEmpty()) {
                byte[] photoBytes = readPhotoBytesSafely(photoOpener, localImageUri);
                if (photoBytes != null && photoBytes.length > 0) {
                    String candidateEntry = IMAGES_DIR_PREFIX + "photo_" + idx + ".jpg";
                    ZipEntry imageEntry = new ZipEntry(candidateEntry);
                    imageEntry.setTime(safeExportedAtMs);
                    zos.putNextEntry(imageEntry);
                    zos.write(photoBytes);
                    zos.closeEntry();
                    imageEntryName = candidateEntry;
                    photoCount++;
                }
            }

            JsonObject item = new JsonObject();
            item.addProperty("animeName", safeTrim(record.animeName));
            item.addProperty("locationName", safeTrim(record.locationName));
            item.addProperty("description", record.description == null ? "" : record.description);
            item.addProperty("referenceImageUrl", safeTrim(record.referenceImageUrl));
            item.addProperty("timestamp", record.timestamp);
            item.addProperty("imageEntryName", imageEntryName);
            recordsArray.add(item);
        }

        JsonObject manifest = new JsonObject();
        manifest.addProperty("formatVersion", BACKUP_FORMAT_VERSION);
        manifest.addProperty("exportedAtMs", safeExportedAtMs);
        manifest.addProperty("recordCount", validRecords.size());
        manifest.add("records", recordsArray);

        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        byte[] manifestBytes = gson.toJson(manifest).getBytes(StandardCharsets.UTF_8);

        ZipEntry manifestEntry = new ZipEntry(MANIFEST_ENTRY_NAME);
        manifestEntry.setTime(safeExportedAtMs);
        zos.putNextEntry(manifestEntry);
        zos.write(manifestBytes);
        zos.closeEntry();

        zos.finish();
        zos.flush();

        return new ExportSummary(validRecords.size(), photoCount, safeExportedAtMs);
    }

    @NonNull
    public static RestoreSummary restoreFromZipOrJsonStream(
            @NonNull InputStream inputStream,
            @Nullable List<PilgrimRecord> existingRecords,
            @NonNull File targetPhotoDir,
            @NonNull RecordInserter inserter,
            @Nullable FileUriFormatter uriFormatter
    ) throws IOException {
        FileUriFormatter effectiveFormatter = uriFormatter != null
                ? uriFormatter
                : file -> "file://" + file.getAbsolutePath();

        Set<String> seenKeys = new HashSet<>();
        if (existingRecords != null) {
            for (PilgrimRecord existing : existingRecords) {
                if (existing != null) {
                    seenKeys.add(buildDedupeKey(existing));
                }
            }
        }

        PushbackInputStream pushback = new PushbackInputStream(
                new BufferedInputStream(inputStream, IO_BUFFER_SIZE),
                4
        );
        byte[] header = new byte[4];
        int headerRead = readUpTo(pushback, header, 4);
        if (headerRead <= 0) {
            throw new IOException("Backup stream is empty");
        }
        pushback.unread(header, 0, headerRead);

        if (isZipHeader(header, headerRead)) {
            return restoreFromZipStream(pushback, seenKeys, targetPhotoDir, inserter, effectiveFormatter);
        }
        return restoreFromRawJsonStream(pushback, seenKeys, inserter);
    }

    @NonNull
    public static LocalDiaryBackupStats inspectLocalStats(@NonNull Context context) {
        List<PilgrimRecord> records = AppDatabase.getInstance(context)
                .pilgrimDao()
                .getAllRecordsByNewest();
        if (records == null || records.isEmpty()) {
            return new LocalDiaryBackupStats(0, 0);
        }
        int totalRecords = 0;
        int localPhotoCount = 0;
        for (PilgrimRecord record : records) {
            if (record == null) {
                continue;
            }
            totalRecords++;
            if (isReadableLocalPhoto(context, record.localImageUri)) {
                localPhotoCount++;
            }
        }
        return new LocalDiaryBackupStats(totalRecords, localPhotoCount);
    }

    @NonNull
    public static ExportSummary exportToUri(
            @NonNull Context context,
            @NonNull Uri targetUri
    ) throws IOException {
        List<PilgrimRecord> records = AppDatabase.getInstance(context)
                .pilgrimDao()
                .getAllRecordsByNewest();
        ContentResolver resolver = context.getContentResolver();
        if (resolver == null) {
            throw new IOException("ContentResolver unavailable");
        }
        try (OutputStream outputStream = resolver.openOutputStream(targetUri, "w")) {
            if (outputStream == null) {
                throw new IOException("Unable to open target URI for backup export");
            }
            return exportToZipStream(
                    records,
                    outputStream,
                    buildAndroidPhotoOpener(context),
                    System.currentTimeMillis()
            );
        }
    }

    @NonNull
    public static RestoreSummary restoreFromUri(
            @NonNull Context context,
            @NonNull Uri sourceUri
    ) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        if (resolver == null) {
            throw new IOException("ContentResolver unavailable");
        }
        PilgrimDao dao = AppDatabase.getInstance(context).pilgrimDao();
        List<PilgrimRecord> existingRecords = dao.getAllRecordsByNewest();
        File photoDir = new File(context.getFilesDir(), RESTORE_PHOTO_DIR_NAME);

        RestoreSummary summary;
        try (InputStream inputStream = resolver.openInputStream(sourceUri)) {
            if (inputStream == null) {
                throw new IOException("Unable to open backup source URI");
            }
            summary = restoreFromZipOrJsonStream(
                    inputStream,
                    existingRecords,
                    photoDir,
                    dao::insert,
                    file -> Uri.fromFile(file).toString()
            );
        }

        List<PilgrimRecord> updatedRecords = dao.getAllRecordsByNewest();
        syncWidgetsAfterRestore(context, updatedRecords);
        return summary;
    }

    @NonNull
    private static RestoreSummary restoreFromZipStream(
            @NonNull InputStream zipStream,
            @NonNull Set<String> seenKeys,
            @NonNull File targetPhotoDir,
            @NonNull RecordInserter inserter,
            @NonNull FileUriFormatter uriFormatter
    ) throws IOException {
        Map<String, File> stagedImages = new LinkedHashMap<>();
        String manifestJson = null;
        String stagingRunPrefix = ".restore_stage_" + UUID.randomUUID().toString().replace("-", "") + "_";
        int entryCount = 0;
        int stagedSeq = 0;

        try (ZipInputStream zis = new ZipInputStream(zipStream)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new IOException("Backup archive exceeds maximum entry count: " + MAX_ZIP_ENTRIES);
                }

                String entryName = entry.getName();
                if (!isSafeZipEntryName(entryName)) {
                    zis.closeEntry();
                    continue;
                }
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }

                long declaredSize = entry.getSize();
                if (declaredSize > MAX_SINGLE_ENTRY_BYTES) {
                    throw new IOException("Backup entry exceeds maximum allowed size: " + entryName);
                }

                if (MANIFEST_ENTRY_NAME.equals(entryName)) {
                    byte[] bytes = readBoundedBytes(zis, MAX_SINGLE_ENTRY_BYTES, entryName);
                    manifestJson = new String(bytes, StandardCharsets.UTF_8);
                } else if (entryName.startsWith(IMAGES_DIR_PREFIX) && entryName.length() > IMAGES_DIR_PREFIX.length()) {
                    ensureDirectoryExists(targetPhotoDir);
                    File stagedFile = new File(targetPhotoDir, stagingRunPrefix + (stagedSeq++) + ".tmp");
                    ensureChildInsideDir(targetPhotoDir, stagedFile);
                    long written = copyBoundedToFile(zis, stagedFile, MAX_SINGLE_ENTRY_BYTES, entryName);
                    if (written > 0L) {
                        File previous = stagedImages.put(entryName, stagedFile);
                        if (previous != null) {
                            deleteQuietly(previous);
                        }
                    } else {
                        deleteQuietly(stagedFile);
                    }
                }
                zis.closeEntry();
            }

            if (manifestJson == null || manifestJson.trim().isEmpty()) {
                throw new IOException("Backup archive is missing " + MANIFEST_ENTRY_NAME);
            }

            List<ParsedArchiveRecord> parsedRecords = parseBackupJson(manifestJson);
            return importParsedRecords(
                    parsedRecords,
                    seenKeys,
                    stagedImages,
                    targetPhotoDir,
                    inserter,
                    uriFormatter
            );
        } finally {
            for (File staged : stagedImages.values()) {
                deleteQuietly(staged);
            }
        }
    }

    @NonNull
    private static RestoreSummary restoreFromRawJsonStream(
            @NonNull InputStream jsonStream,
            @NonNull Set<String> seenKeys,
            @NonNull RecordInserter inserter
    ) throws IOException {
        byte[] bytes = readBoundedBytes(jsonStream, MAX_SINGLE_ENTRY_BYTES, "backup.json");
        String jsonText = new String(bytes, StandardCharsets.UTF_8);
        List<ParsedArchiveRecord> parsedRecords = parseBackupJson(jsonText);
        return importParsedRecords(
                parsedRecords,
                seenKeys,
                null,
                null,
                inserter,
                file -> "file://" + file.getAbsolutePath()
        );
    }

    @NonNull
    private static RestoreSummary importParsedRecords(
            @NonNull List<ParsedArchiveRecord> parsedRecords,
            @NonNull Set<String> seenKeys,
            @Nullable Map<String, File> stagedImages,
            @Nullable File targetPhotoDir,
            @NonNull RecordInserter inserter,
            @NonNull FileUriFormatter uriFormatter
    ) throws IOException {
        Map<String, Integer> imageRefCounts = new HashMap<>();
        if (stagedImages != null && !stagedImages.isEmpty()) {
            for (ParsedArchiveRecord rec : parsedRecords) {
                if (!rec.imageEntryName.isEmpty() && isSafeZipEntryName(rec.imageEntryName)) {
                    Integer current = imageRefCounts.get(rec.imageEntryName);
                    imageRefCounts.put(rec.imageEntryName, current == null ? 1 : current + 1);
                }
            }
        }

        int importedCount = 0;
        int skippedDuplicates = 0;
        int restoredPhotoCount = 0;
        int totalInArchive = parsedRecords.size();

        for (int i = 0; i < parsedRecords.size(); i++) {
            ParsedArchiveRecord parsed = parsedRecords.get(i);
            String dedupeKey = buildDedupeKey(parsed.timestamp, parsed.animeName, parsed.locationName);
            if (seenKeys.contains(dedupeKey)) {
                skippedDuplicates++;
                continue;
            }
            seenKeys.add(dedupeKey);

            String restoredLocalImageUri = "";
            if (stagedImages != null
                    && targetPhotoDir != null
                    && !parsed.imageEntryName.isEmpty()
                    && isSafeZipEntryName(parsed.imageEntryName)) {
                File stagedFile = stagedImages.get(parsed.imageEntryName);
                if (stagedFile != null && stagedFile.isFile() && stagedFile.length() > 0L) {
                    ensureDirectoryExists(targetPhotoDir);
                    File finalFile = resolveUniqueRestorePhotoFile(targetPhotoDir, parsed.timestamp, i);
                    ensureChildInsideDir(targetPhotoDir, finalFile);
                    Integer refs = imageRefCounts.get(parsed.imageEntryName);
                    boolean moveDirectly = refs != null && refs <= 1;
                    materializePhotoFile(stagedFile, finalFile, moveDirectly);
                    restoredLocalImageUri = uriFormatter.format(finalFile);
                    restoredPhotoCount++;
                }
            }

            PilgrimRecord record = new PilgrimRecord();
            record.animeName = parsed.animeName;
            record.locationName = parsed.locationName;
            record.description = parsed.description;
            record.referenceImageUrl = parsed.referenceImageUrl;
            record.localImageUri = restoredLocalImageUri;
            record.timestamp = parsed.timestamp;

            inserter.insert(record);
            importedCount++;
        }

        return new RestoreSummary(importedCount, skippedDuplicates, restoredPhotoCount, totalInArchive);
    }

    @NonNull
    private static List<ParsedArchiveRecord> parseBackupJson(@NonNull String rawJson) throws IOException {
        String cleaned = stripUtf8Bom(rawJson).trim();
        if (cleaned.isEmpty()) {
            throw new IOException("Backup JSON content is empty");
        }

        JsonElement root;
        try {
            root = JsonParser.parseString(cleaned);
        } catch (JsonParseException | IllegalStateException e) {
            throw new IOException("Invalid backup JSON format", e);
        }
        if (root == null || root.isJsonNull()) {
            throw new IOException("Backup JSON root is null");
        }

        JsonArray recordsArray;
        if (root.isJsonObject()) {
            JsonObject obj = root.getAsJsonObject();
            JsonElement recordsElem = obj.get("records");
            if (recordsElem == null || !recordsElem.isJsonArray()) {
                throw new IOException("Backup manifest JSON missing 'records' array");
            }
            recordsArray = recordsElem.getAsJsonArray();
        } else if (root.isJsonArray()) {
            recordsArray = root.getAsJsonArray();
        } else {
            throw new IOException("Unsupported backup JSON root type");
        }

        List<ParsedArchiveRecord> result = new ArrayList<>(recordsArray.size());
        for (int i = 0; i < recordsArray.size(); i++) {
            JsonElement elem = recordsArray.get(i);
            if (elem == null || !elem.isJsonObject()) {
                continue;
            }
            JsonObject item = elem.getAsJsonObject();
            String animeName = readFirstString(item, "animeName", "anime_name");
            String locationName = readFirstString(item, "locationName", "location_name");
            String description = readFirstStringRaw(item, "description");
            String referenceImageUrl = readFirstString(item, "referenceImageUrl", "reference_image_url");
            long timestamp = readFirstLong(item, "timestamp");
            String imageEntryName = readFirstString(item, "imageEntryName", "image_entry_name");
            result.add(new ParsedArchiveRecord(
                    animeName,
                    locationName,
                    description,
                    referenceImageUrl,
                    timestamp,
                    imageEntryName
            ));
        }
        return result;
    }

    @NonNull
    private static ImageStreamOpener buildAndroidPhotoOpener(@NonNull Context context) {
        return localImageUri -> openLocalPhotoStream(context, localImageUri);
    }

    @Nullable
    private static InputStream openLocalPhotoStream(
            @NonNull Context context,
            @Nullable String rawUri
    ) throws IOException {
        String cleaned = safeTrim(rawUri);
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.startsWith("/")) {
            File file = new File(cleaned);
            if (file.isFile() && file.canRead() && file.length() > 0L) {
                return new FileInputStream(file);
            }
            return null;
        }
        Uri parsed;
        try {
            parsed = Uri.parse(cleaned);
        } catch (RuntimeException ignored) {
            return null;
        }
        String scheme = parsed.getScheme();
        if ("file".equalsIgnoreCase(scheme)) {
            String path = parsed.getPath();
            if (path == null || path.trim().isEmpty()) {
                return null;
            }
            File file = new File(path);
            if (file.isFile() && file.canRead() && file.length() > 0L) {
                return new FileInputStream(file);
            }
            return null;
        }
        if ("content".equalsIgnoreCase(scheme)) {
            ContentResolver resolver = context.getContentResolver();
            if (resolver == null) {
                return null;
            }
            try {
                return resolver.openInputStream(parsed);
            } catch (SecurityException | IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    private static boolean isReadableLocalPhoto(@NonNull Context context, @Nullable String rawUri) {
        String cleaned = safeTrim(rawUri);
        if (cleaned.isEmpty()) {
            return false;
        }
        if (cleaned.startsWith("/")) {
            File file = new File(cleaned);
            return file.isFile() && file.canRead() && file.length() > 0L;
        }
        Uri parsed;
        try {
            parsed = Uri.parse(cleaned);
        } catch (RuntimeException ignored) {
            return false;
        }
        String scheme = parsed.getScheme();
        if ("file".equalsIgnoreCase(scheme)) {
            String path = parsed.getPath();
            if (path == null || path.trim().isEmpty()) {
                return false;
            }
            File file = new File(path);
            return file.isFile() && file.canRead() && file.length() > 0L;
        }
        if ("content".equalsIgnoreCase(scheme)) {
            try (InputStream in = openLocalPhotoStream(context, cleaned)) {
                return in != null;
            } catch (IOException | RuntimeException ignored) {
                return false;
            }
        }
        return false;
    }

    private static void syncWidgetsAfterRestore(
            @NonNull Context context,
            @Nullable List<PilgrimRecord> records
    ) {
        try {
            PilgrimPassportHelper.PassportStats stats = PilgrimPassportHelper.computeStats(records);
            PilgrimRecord latestRecord = null;
            if (records != null) {
                for (PilgrimRecord item : records) {
                    if (item == null) {
                        continue;
                    }
                    if (latestRecord == null || item.timestamp > latestRecord.timestamp) {
                        latestRecord = item;
                    }
                }
            }
            String latestLocation = latestRecord == null ? "" : safeTrim(latestRecord.locationName);
            String latestPhotoUri = latestRecord == null ? "" : safeTrim(latestRecord.localImageUri);
            PilgrimWidgetStateHelper.saveDiarySummarySnapshot(
                    context,
                    stats.totalCheckIns,
                    stats.uniqueWorksCount,
                    stats.latestTitle,
                    latestLocation,
                    latestPhotoUri,
                    stats.latestTimestamp
            );
            PilgrimPolaroidWidgetHelper.savePolaroidEntries(context, records);
            PilgrimAppWidgetProvider.requestRefresh(context);
        } catch (Exception ignored) {
            // Never disrupt backup restore if home widgets fail to refresh
        }
    }

    @Nullable
    private static byte[] readPhotoBytesSafely(
            @NonNull ImageStreamOpener opener,
            @NonNull String localImageUri
    ) {
        try (InputStream in = opener.open(localImageUri)) {
            if (in == null) {
                return null;
            }
            return readBoundedBytes(in, MAX_SINGLE_ENTRY_BYTES, localImageUri);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    @NonNull
    private static byte[] readBoundedBytes(
            @NonNull InputStream inputStream,
            long maxBytes,
            @NonNull String label
    ) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[IO_BUFFER_SIZE];
        long total = 0L;
        int read;
        while ((read = inputStream.read(chunk)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IOException("Backup entry exceeds maximum size (" + maxBytes + " bytes): " + label);
            }
            buffer.write(chunk, 0, read);
        }
        return buffer.toByteArray();
    }

    private static long copyBoundedToFile(
            @NonNull InputStream inputStream,
            @NonNull File targetFile,
            long maxBytes,
            @NonNull String label
    ) throws IOException {
        byte[] chunk = new byte[IO_BUFFER_SIZE];
        long total = 0L;
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(targetFile), IO_BUFFER_SIZE)) {
            int read;
            while ((read = inputStream.read(chunk)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IOException("Backup entry exceeds maximum size (" + maxBytes + " bytes): " + label);
                }
                out.write(chunk, 0, read);
            }
            out.flush();
        } catch (IOException e) {
            deleteQuietly(targetFile);
            throw e;
        }
        return total;
    }

    private static void materializePhotoFile(
            @NonNull File stagedFile,
            @NonNull File finalFile,
            boolean moveDirectly
    ) throws IOException {
        if (moveDirectly && stagedFile.renameTo(finalFile)) {
            return;
        }
        try (InputStream in = new BufferedInputStream(new FileInputStream(stagedFile), IO_BUFFER_SIZE);
             OutputStream out = new BufferedOutputStream(new FileOutputStream(finalFile), IO_BUFFER_SIZE)) {
            byte[] chunk = new byte[IO_BUFFER_SIZE];
            int read;
            while ((read = in.read(chunk)) != -1) {
                out.write(chunk, 0, read);
            }
            out.flush();
        }
    }

    @NonNull
    private static File resolveUniqueRestorePhotoFile(
            @NonNull File targetPhotoDir,
            long timestamp,
            int index
    ) {
        long safeTs = Math.max(0L, timestamp);
        String baseName = "diary_restore_" + safeTs + "_" + Math.max(0, index);
        File candidate = new File(targetPhotoDir, baseName + ".jpg");
        int collisionCounter = 1;
        while (candidate.exists()) {
            candidate = new File(targetPhotoDir, baseName + "_" + collisionCounter + ".jpg");
            collisionCounter++;
        }
        return candidate;
    }

    private static void ensureDirectoryExists(@NonNull File dir) throws IOException {
        if (dir.exists()) {
            if (!dir.isDirectory()) {
                throw new IOException("Target photo path is not a directory: " + dir.getAbsolutePath());
            }
            return;
        }
        if (!dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Unable to create photo directory: " + dir.getAbsolutePath());
        }
    }

    private static void ensureChildInsideDir(@NonNull File parentDir, @NonNull File childFile) throws IOException {
        String parentCanonical = parentDir.getCanonicalPath();
        String childCanonical = childFile.getCanonicalPath();
        String expectedPrefix = parentCanonical.endsWith(File.separator)
                ? parentCanonical
                : parentCanonical + File.separator;
        if (!childCanonical.startsWith(expectedPrefix)) {
            throw new IOException("Unsafe photo destination outside target directory");
        }
    }

    private static boolean isZipHeader(@NonNull byte[] header, int length) {
        if (length < 4) {
            return false;
        }
        if (header[0] != 0x50 || header[1] != 0x4B) {
            return false;
        }
        boolean localHeader = (header[2] == 0x03 && header[3] == 0x04);
        boolean emptyArchive = (header[2] == 0x05 && header[3] == 0x06);
        return localHeader || emptyArchive;
    }

    private static int readUpTo(@NonNull InputStream inputStream, @NonNull byte[] buffer, int maxLen)
            throws IOException {
        int total = 0;
        while (total < maxLen) {
            int read = inputStream.read(buffer, total, maxLen - total);
            if (read == -1) {
                break;
            }
            total += read;
        }
        return total;
    }

    @NonNull
    private static String stripUtf8Bom(@NonNull String text) {
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            return text.substring(1);
        }
        return text;
    }

    @NonNull
    private static String readFirstString(@NonNull JsonObject obj, @NonNull String... keys) {
        for (String key : keys) {
            JsonElement elem = obj.get(key);
            if (elem != null && !elem.isJsonNull() && elem.isJsonPrimitive()) {
                try {
                    return safeTrim(elem.getAsString());
                } catch (RuntimeException ignored) {
                    // Try next key
                }
            }
        }
        return "";
    }

    @NonNull
    private static String readFirstStringRaw(@NonNull JsonObject obj, @NonNull String... keys) {
        for (String key : keys) {
            JsonElement elem = obj.get(key);
            if (elem != null && !elem.isJsonNull() && elem.isJsonPrimitive()) {
                try {
                    String val = elem.getAsString();
                    return val == null ? "" : val;
                } catch (RuntimeException ignored) {
                    // Try next key
                }
            }
        }
        return "";
    }

    private static long readFirstLong(@NonNull JsonObject obj, @NonNull String... keys) {
        for (String key : keys) {
            JsonElement elem = obj.get(key);
            if (elem != null && !elem.isJsonNull() && elem.isJsonPrimitive()) {
                try {
                    return elem.getAsLong();
                } catch (RuntimeException ignored) {
                    // Try next key
                }
            }
        }
        return 0L;
    }

    private static void deleteQuietly(@Nullable File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @NonNull
    private static String safeTrim(@Nullable String value) {
        return value == null ? "" : value.trim();
    }
}
