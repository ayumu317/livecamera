package com.example.livecamera;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.ByteString;

final class BangumiCatalogUpdater {
    private static final String REPO = "ayumu317/livecamera";
    private static final String TAG = "bangumi-catalog";
    private static final String RELEASE_URL = "https://api.github.com/repos/" + REPO + "/releases/tags/" + TAG;
    private static final String DOWNLOAD_URL = "https://github.com/" + REPO + "/releases/download/" + TAG + "/";
    private static final Pattern ASSET_NAME = Pattern.compile(
            "bangumi-anime-v" + BangumiCatalog.SCHEMA_VERSION + "-([0-9]{8}T[0-9]{6}Z)\\.sqlite\\.gz");
    private static final long MAX_METADATA_BYTES = 2L * 1024 * 1024;
    private static final long MAX_DOWNLOAD_BYTES = 64L * 1024 * 1024;
    private static final long MAX_DATABASE_BYTES = 128L * 1024 * 1024;

    private final BangumiCatalog catalog;
    private final OkHttpClient http;

    BangumiCatalogUpdater(BangumiCatalog catalog, OkHttpClient http) {
        this.catalog = catalog;
        this.http = http;
    }

    boolean update() throws IOException {
        Asset asset = latestAsset();
        String version = asset.version();
        if (version.compareTo(catalog.installedVersion()) <= 0) {
            return false;
        }

        File gzip = catalog.createStagingFile();
        try {
            download(asset, gzip);
            File database = catalog.createStagingFile();
            try {
                try (GZIPInputStream unpacked = new GZIPInputStream(new FileInputStream(gzip))) {
                    copy(unpacked, database, MAX_DATABASE_BYTES);
                }
                return catalog.install(database, version);
            } finally {
                database.delete();
            }
        } finally {
            gzip.delete();
        }
    }

    private Asset latestAsset() throws IOException {
        Request request = new Request.Builder().url(RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "LiveCamera-LBS-BangumiCatalog")
                .build();
        try (Response response = http.newCall(request).execute()) {
            ResponseBody body = requireBody(response);
            if (body.source().request(MAX_METADATA_BYTES + 1)) {
                throw new IOException("Bangumi release metadata exceeds size limit");
            }
            Release release = new Gson().fromJson(body.string(), Release.class);
            Asset newest = null;
            if (release != null && release.assets != null) {
                for (Asset asset : release.assets) {
                    if (asset != null && asset.isUsable() && (newest == null || asset.name.compareTo(newest.name) > 0)) {
                        newest = asset;
                    }
                }
            }
            if (newest == null) {
                throw new IOException("No compatible Bangumi catalog found");
            }
            return newest;
        } catch (JsonParseException e) {
            throw new IOException("Invalid Bangumi release metadata", e);
        }
    }

    private void download(Asset asset, File target) throws IOException {
        Request request = new Request.Builder().url(DOWNLOAD_URL + asset.name)
                .header("Accept-Encoding", "identity").build();
        MessageDigest sha256;
        try {
            sha256 = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        try (Response response = http.newCall(request).execute();
             DigestInputStream stream = new DigestInputStream(requireBody(response).byteStream(), sha256)) {
            long size = copy(stream, target, asset.size);
            if (size != asset.size || !("sha256:" + ByteString.of(sha256.digest()).hex()).equals(asset.digest)) {
                throw new IOException("Bangumi catalog size or SHA-256 mismatch");
            }
        }
    }

    private static ResponseBody requireBody(Response response) throws IOException {
        ResponseBody body = response.body();
        if (!response.isSuccessful() || body == null) {
            throw new IOException("Bangumi catalog download returned HTTP " + response.code());
        }
        return body;
    }

    private static long copy(InputStream source, File target, long limit) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        long total = 0;
        try (FileOutputStream output = new FileOutputStream(target)) {
            int read;
            while ((read = source.read(buffer)) != -1) {
                total += read;
                if (total > limit || Thread.currentThread().isInterrupted()) {
                    throw new IOException("Bangumi catalog transfer exceeded limit or was interrupted");
                }
                output.write(buffer, 0, read);
            }
            output.getFD().sync();
        }
        return total;
    }

    private static final class Release {
        List<Asset> assets;
    }

    private static final class Asset {
        String name;
        long size;
        String digest;
        String state;
        @SerializedName("browser_download_url") String downloadUrl;

        String version() {
            if (name != null) {
                Matcher match = ASSET_NAME.matcher(name);
                if (match.matches()) {
                    return match.group(1);
                }
            }
            return "";
        }

        boolean isUsable() {
            return "uploaded".equals(state) && !version().isEmpty() && (DOWNLOAD_URL + name).equals(downloadUrl)
                    && size > 0 && size <= MAX_DOWNLOAD_BYTES && digest != null && digest.matches("sha256:[a-f0-9]{64}");
        }
    }
}
