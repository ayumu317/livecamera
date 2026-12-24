package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.CalendarContract;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(AndroidJUnit4.class)
public class MobileIntegrationS3Test {

    @Test
    public void departureNotificationReceiverIsRegisteredPrivate() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        PackageManager pm = context.getPackageManager();
        ActivityInfo receiverInfo = pm.getReceiverInfo(
                new ComponentName(context, DepartureNotificationReceiver.class),
                0
        );
        assertNotNull("Expected DepartureNotificationReceiver in manifest", receiverInfo);
        assertFalse("DepartureNotificationReceiver must not be exported", receiverInfo.exported);
    }

    @Test
    public void calendarExportIntentCarriesTitleLocationAndStops() {
        List<DepartureNotificationHelper.StopEntry> stops = Arrays.asList(
                new DepartureNotificationHelper.StopEntry(
                        "id:101", "台场海滨公园", "东京都港区台场1-4", 35.6308, 139.7765, true
                ),
                new DepartureNotificationHelper.StopEntry(
                        "id:102", "DiverCity 东京广场", "东京都江东区青海1-1-10", 35.6251, 139.7755, true
                )
        );

        Intent intent = TravelCalendarExportHelper.buildInsertEventIntent(
                "台场圣地巡礼",
                "东京·台场",
                "2026-12-24",
                "2026-12-25",
                "虹咲学园一日巡礼路线",
                stops
        );
        assertNotNull(intent);
        assertEquals(Intent.ACTION_INSERT, intent.getAction());
        assertEquals(CalendarContract.Events.CONTENT_URI, intent.getData());

        String title = intent.getStringExtra(CalendarContract.Events.TITLE);
        assertNotNull(title);
        assertTrue("Expected calendar title to contain plan name, got: " + title, title.contains("台场圣地巡礼"));

        String location = intent.getStringExtra(CalendarContract.Events.EVENT_LOCATION);
        assertNotNull(location);
        assertTrue(
                "Expected calendar location to contain first stop or destination, got: " + location,
                location.contains("台场海滨公园") || location.contains("东京·台场")
        );

        String description = intent.getStringExtra(CalendarContract.Events.DESCRIPTION);
        assertNotNull(description);
        assertTrue("Expected destination in description, got: " + description,
                description.contains("东京·台场"));
        assertTrue("Expected numbered stop 1 in description, got: " + description,
                description.contains("1.") && description.contains("台场海滨公园"));
        assertTrue("Expected numbered stop 2 in description, got: " + description,
                description.contains("2.") && description.contains("DiverCity 东京广场"));
    }

    @Test
    public void sharedGpsExifPhotoShowsPhotoExifBannerOnHome() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        ShareIntentHelper.setAutoIdentifyOnShareEnabled(
                context.getSharedPreferences(TourManagementBackendConfig.PREFS_NAME, Context.MODE_PRIVATE),
                false
        );

        File testFile = new File(
                MainMediaBitmapHelper.getPrivateCaptureDirectory(context),
                "s3_exif_share_fixture.jpg"
        );
        Bitmap bmp = Bitmap.createBitmap(320, 200, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.rgb(91, 108, 255));
        try (FileOutputStream fos = new FileOutputStream(testFile)) {
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos);
        } finally {
            bmp.recycle();
        }

        ExifInterface exif = new ExifInterface(testFile.getAbsolutePath());
        exif.setLatLong(35.6251, 139.7755);
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:24 14:20:05");
        exif.saveAttributes();

        Uri fixtureUri = FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                testFile
        );

        Intent shareIntent = new Intent(context, MainActivity.class);
        shareIntent.setAction(Intent.ACTION_SEND);
        shareIntent.setType("image/jpeg");
        shareIntent.putExtra(Intent.EXTRA_STREAM, fixtureUri);
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(shareIntent)) {
            long deadline = SystemClock.uptimeMillis() + 5000L;
            AtomicBoolean bothVisible = new AtomicBoolean(false);
            while (SystemClock.uptimeMillis() < deadline && !bothVisible.get()) {
                SystemClock.sleep(150L);
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                scenario.onActivity(activity -> {
                    View shareBanner = activity.findViewById(R.id.cardShareConfirmBanner);
                    View exifBanner = activity.findViewById(R.id.cardPhotoExifBanner);
                    if (shareBanner != null && exifBanner != null
                            && shareBanner.getVisibility() == View.VISIBLE
                            && exifBanner.getVisibility() == View.VISIBLE) {
                        bothVisible.set(true);
                    }
                });
            }

            scenario.onActivity(activity -> {
                View shareBanner = activity.findViewById(R.id.cardShareConfirmBanner);
                View exifBanner = activity.findViewById(R.id.cardPhotoExifBanner);
                TextView exifSub = activity.findViewById(R.id.tvPhotoExifSub);
                assertNotNull(shareBanner);
                assertNotNull(exifBanner);
                assertNotNull(exifSub);
                assertEquals(View.VISIBLE, shareBanner.getVisibility());
                assertEquals(View.VISIBLE, exifBanner.getVisibility());
                String subText = exifSub.getText().toString();
                assertTrue("Expected latitude 35.6251 in tvPhotoExifSub, got: " + subText,
                        subText.contains("35.6251"));
                assertTrue("Expected EXIF capture time in tvPhotoExifSub, got: " + subText,
                        subText.contains("2026-12-24 14:20"));
            });
        } finally {
            MainMediaBitmapHelper.deleteFileQuietly(testFile);
        }
    }
}
