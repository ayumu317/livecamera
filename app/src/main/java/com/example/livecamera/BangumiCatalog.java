package com.example.livecamera;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.util.Locale;

final class BangumiCatalog {
    static final int SCHEMA_VERSION = 1;
    private static final String TAG = "BangumiCatalog";
    private static final Object INSTALL_LOCK = new Object();
    private final File catalog;

    BangumiCatalog(Context context) {
        this(new File(context.getNoBackupFilesDir(), "bangumi-catalog"));
    }

    BangumiCatalog(File directory) {
        catalog = new File(directory, "bangumi-anime.sqlite");
    }

    Integer findSubjectId(String title) {
        String key = Normalizer.normalize(title, Normalizer.Form.NFKC).trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty() || !catalog.isFile()) {
            return null;
        }
        try (SQLiteDatabase db = open(catalog);
             Cursor rows = db.rawQuery("SELECT id FROM anime WHERE name_key = ? OR name_cn_key = ? LIMIT 2",
                     new String[]{key, key})) {
            if (rows.moveToFirst()) {
                int subjectId = rows.getInt(0);
                if (!rows.moveToNext()) {
                    return subjectId;
                }
            }
        } catch (SQLiteException e) {
            Log.w(TAG, "Bangumi Archive search failed", e);
        }
        return null;
    }

    AnitabiApiClient.BangumiSubjectInfo findSubject(int subjectId) {
        if (!catalog.isFile()) {
            return null;
        }
        try (SQLiteDatabase db = open(catalog);
             Cursor row = db.rawQuery("SELECT name, name_cn, summary, date, platform FROM anime WHERE id = ?",
                     new String[]{String.valueOf(subjectId)})) {
            if (row.moveToFirst()) {
                return new AnitabiApiClient.BangumiSubjectInfo(
                        row.getString(0), row.getString(1), row.getString(2), row.getString(3), row.getString(4));
            }
        } catch (SQLiteException e) {
            Log.w(TAG, "Bangumi Archive lookup failed", e);
        }
        return null;
    }

    String installedVersion() {
        if (catalog.isFile()) {
            try (SQLiteDatabase db = open(catalog)) {
                return readVersion(db);
            } catch (SQLiteException e) {
                Log.w(TAG, "Unable to read installed Bangumi snapshot", e);
            }
        }
        return "";
    }

    File createStagingFile() throws IOException {
        File directory = catalog.getParentFile();
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Unable to create Bangumi catalog directory");
        }
        return File.createTempFile("bangumi-", ".tmp", directory);
    }

    boolean install(File candidate, String expectedVersion) throws IOException {
        try (SQLiteDatabase db = open(candidate);
             Cursor check = db.rawQuery("PRAGMA quick_check", null);
             Cursor count = db.rawQuery("SELECT (SELECT count(*) FROM anime), anime_count FROM snapshot", null)) {
            if (!expectedVersion.equals(readVersion(db)) || !check.moveToFirst() || !"ok".equals(check.getString(0))
                    || !count.moveToFirst() || count.getLong(0) <= 0 || count.getLong(0) != count.getLong(1)) {
                throw new IOException("Invalid Bangumi SQLite snapshot");
            }
        } catch (SQLiteException e) {
            throw new IOException("Invalid Bangumi SQLite snapshot", e);
        }

        synchronized (INSTALL_LOCK) {
            if (expectedVersion.compareTo(installedVersion()) <= 0) {
                return false;
            }
            try {
                Os.rename(candidate.getPath(), catalog.getPath());
            } catch (ErrnoException e) {
                throw new IOException("Unable to install Bangumi catalog", e);
            }
        }
        return true;
    }

    private static String readVersion(SQLiteDatabase db) {
        if (db.getVersion() == SCHEMA_VERSION) {
            try (Cursor row = db.rawQuery("SELECT created_at FROM snapshot", null)) {
                if (row.moveToFirst()) {
                    String version = row.getString(0);
                    if (version != null && version.matches("[0-9]{8}T[0-9]{6}Z")) {
                        return version;
                    }
                }
            }
        }
        return "";
    }

    private static SQLiteDatabase open(File file) {
        return SQLiteDatabase.openDatabase(file.getPath(), null,
                SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS, db -> { });
    }
}
