package com.example.livecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Environment;
import android.util.Base64;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Pure/context-only image file, EXIF, decoding, downscaling, and compression utilities
 * extracted from {@link MainActivity}.
 */
final class MainMediaBitmapHelper {

    private static final String TAG = "MainActivity";
    private static final String DEBUG_TAG = "TOUR_DEBUG";

    static final int MAX_IMAGE_EDGE = 1024;
    static final int JPEG_QUALITY = 80;
    static final String PRIVATE_CAPTURE_DIR_NAME = "livecamera_captures";
    static final String PRIVATE_DIARY_DIR_NAME = "livecamera_diary";
    static final String CACHE_CAPTURE_DIR_NAME = "images";

    static final class TempPhotoCapture {
        final File file;
        final Uri uri;

        TempPhotoCapture(@NonNull File file, @NonNull Uri uri) {
            this.file = file;
            this.uri = uri;
        }
    }

    private MainMediaBitmapHelper() {
    }

    @NonNull
    static TempPhotoCapture createTempPhotoCapture(@NonNull Context context) throws IOException {
        File imageDir = getPrivateCaptureDirectory(context);
        File file = File.createTempFile("camera_", ".jpg", imageDir);
        Uri uri = FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                file
        );
        return new TempPhotoCapture(file, uri);
    }

    @NonNull
    static File getPrivateCaptureDirectory(@NonNull Context context) throws IOException {
        File externalPicturesDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        if (externalPicturesDir != null) {
            File privateImageDir = new File(externalPicturesDir, PRIVATE_CAPTURE_DIR_NAME);
            if (ensureDirectoryReady(privateImageDir)) {
                ensureNoMediaFile(privateImageDir);
                return privateImageDir;
            }
            Log.w(TAG, "Unable to prepare app-specific external image directory, falling back to cache");
        }

        File cacheImageDir = new File(context.getCacheDir(), CACHE_CAPTURE_DIR_NAME);
        if (ensureDirectoryReady(cacheImageDir)) {
            ensureNoMediaFile(cacheImageDir);
            return cacheImageDir;
        }
        throw new IOException("Unable to create private image directory");
    }

    @NonNull
    static File getPrivateDiaryImageDirectory(@NonNull Context context) throws IOException {
        File externalPicturesDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        if (externalPicturesDir != null) {
            File privateDiaryDir = new File(externalPicturesDir, PRIVATE_DIARY_DIR_NAME);
            if (ensureDirectoryReady(privateDiaryDir)) {
                ensureNoMediaFile(privateDiaryDir);
                return privateDiaryDir;
            }
            Log.w(TAG, "Unable to prepare app-specific diary image directory, falling back to internal files");
        }

        File internalDiaryDir = new File(context.getFilesDir(), PRIVATE_DIARY_DIR_NAME);
        if (ensureDirectoryReady(internalDiaryDir)) {
            ensureNoMediaFile(internalDiaryDir);
            return internalDiaryDir;
        }
        throw new IOException("Unable to create diary image directory");
    }

    @Nullable
    static File resolveCapturedImageFile(@NonNull Context context, @Nullable String fileName) {
        if (isBlank(fileName)) {
            return null;
        }
        File externalPicturesDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        if (externalPicturesDir != null) {
            File privateImageFile = new File(new File(externalPicturesDir, PRIVATE_CAPTURE_DIR_NAME), fileName);
            if (privateImageFile.exists()) {
                return privateImageFile;
            }
        }
        File cacheImageFile = new File(new File(context.getCacheDir(), CACHE_CAPTURE_DIR_NAME), fileName);
        if (cacheImageFile.exists()) {
            return cacheImageFile;
        }
        return cacheImageFile;
    }

    static boolean ensureDirectoryReady(@Nullable File directory) {
        if (directory == null) {
            return false;
        }
        return directory.exists() ? directory.isDirectory() : directory.mkdirs();
    }

    static void ensureNoMediaFile(@Nullable File directory) {
        if (directory == null || !directory.isDirectory()) {
            return;
        }
        File noMediaFile = new File(directory, ".nomedia");
        if (noMediaFile.exists()) {
            return;
        }
        try {
            if (!noMediaFile.createNewFile()) {
                Log.w(TAG, "Unable to create .nomedia in " + directory.getAbsolutePath());
            }
        } catch (IOException e) {
            Log.w(TAG, "Failed to create .nomedia in " + directory.getAbsolutePath(), e);
        }
    }

    @NonNull
    static String createPersistentDiaryImageCopy(
            @NonNull Context context,
            @Nullable String sourceUriString,
            long timestamp
    ) {
        if (isBlank(sourceUriString)) {
            return "";
        }
        Uri sourceUri;
        try {
            sourceUri = Uri.parse(sourceUriString);
        } catch (Exception e) {
            Log.w(TAG, "Invalid diary image uri, keeping original value");
            return sourceUriString;
        }

        try {
            File diaryDir = getPrivateDiaryImageDirectory(context);
            File targetFile = new File(
                    diaryDir,
                    "diary_" + timestamp + "_" + Math.abs(sourceUriString.hashCode()) + ".jpg"
            );
            try (InputStream inputStream = context.getContentResolver().openInputStream(sourceUri);
                 FileOutputStream outputStream = new FileOutputStream(targetFile)) {
                if (inputStream == null) {
                    Log.w(TAG, "Unable to open source image for diary copy: " + sourceUri.getScheme());
                    return sourceUriString;
                }
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                }
            }
            Log.d(DEBUG_TAG, "diary image copied to private storage");
            return Uri.fromFile(targetFile).toString();
        } catch (Exception e) {
            Log.w(TAG, "Unable to copy diary image, keeping original uri", e);
            return sourceUriString;
        }
    }

    static void deleteFileQuietly(@Nullable File file) {
        if (file == null) {
            return;
        }
        try {
            if (file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to delete temp camera file", e);
        }
    }

    @Nullable
    static String saveBitmapToCachePng(
            @NonNull Context context,
            @NonNull Bitmap bitmap,
            @NonNull String fileName
    ) {
        try {
            File imgDir = new File(context.getCacheDir(), CACHE_CAPTURE_DIR_NAME);
            if (imgDir.exists() || imgDir.mkdirs()) {
                File refFile = new File(imgDir, fileName);
                try (FileOutputStream fos = new FileOutputStream(refFile)) {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
                    fos.flush();
                    return refFile.getAbsolutePath();
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to cache bitmap to " + fileName, e);
        }
        return null;
    }

    static boolean canOpenImageUri(@NonNull Context context, @Nullable Uri imageUri) {
        if (imageUri == null) {
            return false;
        }
        try (InputStream inputStream = context.getContentResolver().openInputStream(imageUri)) {
            boolean readable = inputStream != null;
            Log.d(TAG, "Image uri readable=" + readable + ", uri=" + imageUri);
            return readable;
        } catch (Exception e) {
            Log.e(TAG, "Unable to open image uri for preview: " + imageUri, e);
            return false;
        }
    }

    static void logUriInfo(@NonNull String event, @Nullable Uri uri) {
        if (uri == null) {
            Log.w(TAG, event + ": uri=null");
            return;
        }
        Log.d(TAG, event + ": uri=" + uri
                + ", scheme=" + uri.getScheme()
                + ", authority=" + uri.getAuthority()
                + ", path=" + uri.getPath());
    }

    @Nullable
    static double[] getGpsFromUri(@NonNull Context context, @Nullable Uri uri) {
        if (uri == null) {
            return null;
        }
        try (InputStream inputStream = context.getContentResolver().openInputStream(uri)) {
            if (inputStream == null) {
                return null;
            }
            ExifInterface exifInterface = new ExifInterface(inputStream);
            float[] latLng = new float[2];
            if (!exifInterface.getLatLong(latLng)) {
                return null;
            }
            double[] gpsLatLng = new double[] { latLng[0], latLng[1] };
            Log.d(DEBUG_TAG, "读取到照片GPS: lat=" + gpsLatLng[0] + ", lng=" + gpsLatLng[1]);
            return gpsLatLng;
        } catch (Exception e) {
            Log.w(DEBUG_TAG, "读取照片GPS失败", e);
            return null;
        }
    }

    @NonNull
    static String compressImageToBase64(@NonNull Context context, @NonNull Uri imageUri) throws IOException {
        Bitmap bitmap = decodeScaledBitmap(context, imageUri, MAX_IMAGE_EDGE);
        Bitmap rotatedBitmap = applyExifRotation(context, imageUri, bitmap);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        boolean compressed = rotatedBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, outputStream);
        if (!compressed) {
            if (rotatedBitmap != bitmap) {
                rotatedBitmap.recycle();
            }
            bitmap.recycle();
            throw new IOException("图片压缩失败");
        }

        byte[] imageBytes = outputStream.toByteArray();
        if (rotatedBitmap != bitmap) {
            rotatedBitmap.recycle();
        }
        bitmap.recycle();
        return Base64.encodeToString(imageBytes, Base64.NO_WRAP);
    }

    @NonNull
    static Bitmap decodeScaledBitmap(
            @NonNull Context context,
            @NonNull Uri imageUri,
            int maxEdge
    ) throws IOException {
        BitmapFactory.Options boundsOptions = new BitmapFactory.Options();
        boundsOptions.inJustDecodeBounds = true;
        decodeBitmapStream(context, imageUri, boundsOptions);

        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            throw new IOException("无法读取图片尺寸");
        }

        BitmapFactory.Options decodeOptions = new BitmapFactory.Options();
        decodeOptions.inPreferredConfig = Bitmap.Config.ARGB_8888;
        decodeOptions.inSampleSize = calculateInSampleSize(boundsOptions.outWidth, boundsOptions.outHeight, maxEdge);
        Bitmap decodedBitmap = decodeBitmapStream(context, imageUri, decodeOptions);
        if (decodedBitmap == null) {
            throw new IOException("无法解码图片");
        }

        int longestEdge = Math.max(decodedBitmap.getWidth(), decodedBitmap.getHeight());
        if (longestEdge <= maxEdge) {
            return decodedBitmap;
        }

        float scale = (float) maxEdge / (float) longestEdge;
        int scaledWidth = Math.max(1, Math.round(decodedBitmap.getWidth() * scale));
        int scaledHeight = Math.max(1, Math.round(decodedBitmap.getHeight() * scale));
        Bitmap scaledBitmap = Bitmap.createScaledBitmap(decodedBitmap, scaledWidth, scaledHeight, true);
        if (scaledBitmap != decodedBitmap) {
            decodedBitmap.recycle();
        }
        return scaledBitmap;
    }

    @Nullable
    static Bitmap decodeBitmapStream(
            @NonNull Context context,
            @NonNull Uri imageUri,
            @NonNull BitmapFactory.Options options
    ) throws IOException {
        InputStream inputStream = context.getContentResolver().openInputStream(imageUri);
        if (inputStream == null) {
            throw new IOException("无法打开图片流");
        }
        try (InputStream stream = inputStream) {
            return BitmapFactory.decodeStream(stream, null, options);
        }
    }

    static int calculateInSampleSize(int width, int height, int maxEdge) {
        int inSampleSize = 1;
        int longestEdge = Math.max(width, height);
        while (longestEdge / inSampleSize > maxEdge * 2) {
            inSampleSize *= 2;
        }
        return Math.max(1, inSampleSize);
    }

    @NonNull
    static Bitmap applyExifRotation(
            @NonNull Context context,
            @NonNull Uri imageUri,
            @NonNull Bitmap bitmap
    ) {
        try (InputStream inputStream = context.getContentResolver().openInputStream(imageUri)) {
            if (inputStream == null) {
                return bitmap;
            }
            ExifInterface exifInterface = new ExifInterface(inputStream);
            int orientation = exifInterface.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );
            int rotationDegrees = exifToDegrees(orientation);
            if (rotationDegrees == 0) {
                return bitmap;
            }

            Matrix matrix = new Matrix();
            matrix.postRotate(rotationDegrees);
            return Bitmap.createBitmap(
                    bitmap,
                    0,
                    0,
                    bitmap.getWidth(),
                    bitmap.getHeight(),
                    matrix,
                    true
            );
        } catch (Exception ignored) {
            return bitmap;
        }
    }

    static int exifToDegrees(int orientation) {
        if (orientation == ExifInterface.ORIENTATION_ROTATE_90) {
            return 90;
        }
        if (orientation == ExifInterface.ORIENTATION_ROTATE_180) {
            return 180;
        }
        if (orientation == ExifInterface.ORIENTATION_ROTATE_270) {
            return 270;
        }
        return 0;
    }

    @NonNull
    static String extractFileNameFromUri(@Nullable Uri uri) {
        if (uri == null || uri.getLastPathSegment() == null) {
            return "";
        }
        String lastPath = uri.getLastPathSegment();
        int separatorIndex = lastPath.lastIndexOf('/');
        if (separatorIndex >= 0 && separatorIndex < lastPath.length() - 1) {
            return lastPath.substring(separatorIndex + 1);
        }
        return lastPath;
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }
}
