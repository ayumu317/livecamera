package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPOutputStream;

import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.ByteString;

@RunWith(AndroidJUnit4.class)
public class BangumiCatalogUpdateTest {
    @Test
    public void runningAppAdoptsNewSnapshotAndKeepsPriorDataOnFailure() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File directory = new File(context.getCacheDir(), "bangumi-test-" + UUID.randomUUID());
        BangumiCatalog catalog = new BangumiCatalog(directory);
        Snapshot first = fixture(catalog, "20261024T210413Z", "初版作品");
        Snapshot second = fixture(catalog, "20261124T210413Z", "改名作品");
        AtomicReference<Snapshot> remote = new AtomicReference<>(first);
        AtomicInteger downloads = new AtomicInteger();
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain -> {
            Snapshot snapshot = remote.get();
            boolean metadata = chain.request().url().host().equals("api.github.com");
            if (!metadata) {
                downloads.incrementAndGet();
                assertEquals(snapshot.name, chain.request().url().pathSegments().get(5));
            }
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK")
                    .body(metadata ? ResponseBody.create(snapshot.metadata(), null)
                            : ResponseBody.create(snapshot.bytes, null))
                    .build();
        }).build();

        BangumiCatalogUpdater updater = new BangumiCatalogUpdater(catalog, http);
        assertTrue(updater.update());
        assertEquals(Integer.valueOf(8), catalog.findSubjectId("初版作品"));
        assertFalse(updater.update());
        assertEquals(1, downloads.get());

        remote.set(new Snapshot(second.version, second.bytes, first.digest));
        try {
            updater.update();
            fail("Expected a digest mismatch");
        } catch (IOException e) {
            assertTrue(e.getMessage().contains("SHA-256"));
        }
        assertEquals(first.version, catalog.installedVersion());
        assertEquals("初版作品", catalog.findSubject(8).getName());

        remote.set(new Snapshot("20261224T210413Z", second.bytes, second.digest));
        try {
            updater.update();
            fail("Expected a SQLite snapshot version mismatch");
        } catch (IOException e) {
            assertTrue(e.getMessage().contains("Invalid Bangumi SQLite snapshot"));
        }
        assertEquals(first.version, catalog.installedVersion());

        remote.set(second);
        assertTrue(updater.update());
        assertEquals("改名作品", catalog.findSubject(8).getName());
        assertNull(catalog.findSubjectId("初版作品"));
        assertEquals(Integer.valueOf(8), catalog.findSubjectId("改名作品"));

        remote.set(first);
        assertFalse(updater.update());
        assertEquals(second.version, catalog.installedVersion());
        assertEquals(4, downloads.get());
    }

    private Snapshot fixture(BangumiCatalog catalog, String version, String title) throws IOException {
        File file = catalog.createStagingFile();
        try {
            try (SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file, null)) {
                db.setVersion(BangumiCatalog.SCHEMA_VERSION);
                db.execSQL("CREATE TABLE snapshot (created_at TEXT, anime_count INTEGER)");
                db.execSQL("INSERT INTO snapshot VALUES (?, 1)", new Object[]{version});
                db.execSQL("CREATE TABLE anime (id INTEGER PRIMARY KEY, name TEXT, name_cn TEXT, summary TEXT,"
                        + " date TEXT, platform TEXT, name_key TEXT, name_cn_key TEXT)");
                db.execSQL("INSERT INTO anime VALUES (8, ?, '', NULL, NULL, NULL, ?, '')", new Object[]{title, title});
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (FileInputStream source = new FileInputStream(file); GZIPOutputStream output = new GZIPOutputStream(bytes)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = source.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                }
            }
            byte[] compressed = bytes.toByteArray();
            return new Snapshot(version, compressed, "sha256:" + ByteString.of(compressed).sha256().hex());
        } finally {
            file.delete();
        }
    }

    private static final class Snapshot {
        final String version;
        final String name;
        final byte[] bytes;
        final String digest;

        Snapshot(String version, byte[] bytes, String digest) {
            this.version = version;
            this.name = "bangumi-anime-v1-" + version + ".sqlite.gz";
            this.bytes = bytes;
            this.digest = digest;
        }

        String metadata() {
            JsonObject asset = new JsonObject();
            asset.addProperty("name", name);
            asset.addProperty("state", "uploaded");
            asset.addProperty("size", bytes.length);
            asset.addProperty("digest", digest);
            asset.addProperty("browser_download_url",
                    "https://github.com/ayumu317/livecamera/releases/download/bangumi-catalog/" + name);
            JsonArray assets = new JsonArray();
            assets.add(asset);
            JsonObject release = new JsonObject();
            release.add("assets", assets);
            return release.toString();
        }
    }
}
