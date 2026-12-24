package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class MobileIntegrationS1Test {

    @Test
    public void manifestRegistersShareTargetsAndQuickSettingsTile() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        PackageManager pm = context.getPackageManager();

        Intent imageShare = new Intent(Intent.ACTION_SEND);
        imageShare.setType("image/jpeg");
        imageShare.setPackage(context.getPackageName());
        List<ResolveInfo> imageTargets = pm.queryIntentActivities(imageShare, 0);
        assertFalseEmpty(imageTargets);

        Intent textShare = new Intent(Intent.ACTION_SEND);
        textShare.setType("text/plain");
        textShare.setPackage(context.getPackageName());
        List<ResolveInfo> textTargets = pm.queryIntentActivities(textShare, 0);
        assertFalseEmpty(textTargets);

        ServiceInfo tileInfo = pm.getServiceInfo(
                new ComponentName(context, PilgrimQuickTileService.class),
                0
        );
        assertNotNull(tileInfo);
        assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", tileInfo.permission);
    }

    @Test
    public void settingsDisplaysS1MobileIntegrationSwitches() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(activity -> {
                View card = activity.findViewById(R.id.cardSettingsMobileIntegration);
                View shareRow = activity.findViewById(R.id.rowShareAutoIdentify);
                View screenshotRow = activity.findViewById(R.id.rowScreenshotBanner);
                assertNotNull(card);
                assertNotNull(shareRow);
                assertNotNull(screenshotRow);
                assertEquals(View.VISIBLE, card.getVisibility());
                assertEquals(View.VISIBLE, shareRow.getVisibility());
                assertEquals(View.VISIBLE, screenshotRow.getVisibility());

                TextView shareTitle = shareRow.findViewById(R.id.tvSettingTitle);
                TextView screenshotTitle = screenshotRow.findViewById(R.id.tvSettingTitle);
                assertEquals("系统分享自动识图", shareTitle.getText().toString());
                assertEquals("前景截屏快速载入", screenshotTitle.getText().toString());
            });
        }
    }

    @Test
    public void agentActivityPrefillsSharedTextPromptWithoutAutoSending() {
        Context context = ApplicationProvider.getApplicationContext();
        Intent intent = new Intent(context, AgentAssistantActivity.class);
        intent.putExtra(AgentAssistantActivity.EXTRA_INITIAL_TAB, AgentAssistantActivity.TAB_PILGRIM);
        intent.putExtra(AgentAssistantActivity.EXTRA_PREFILL_PROMPT, "台场彩虹大桥怎么去最顺路");

        try (ActivityScenario<AgentAssistantActivity> scenario = ActivityScenario.launch(intent)) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                EditText input = activity.findViewById(R.id.etAgentInput);
                assertNotNull(input);
                assertEquals("台场彩虹大桥怎么去最顺路", input.getText().toString());
            });
        }
    }

    @Test
    public void sharedImageIntentLoadsPreviewAndShowsConfirmBanner() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        ShareIntentHelper.setAutoIdentifyOnShareEnabled(
                context.getSharedPreferences(TourManagementBackendConfig.PREFS_NAME, Context.MODE_PRIVATE),
                false
        );

        File testFile = new File(MainMediaBitmapHelper.getPrivateCaptureDirectory(context), "s1_share_fixture.jpg");
        Bitmap bmp = Bitmap.createBitmap(320, 200, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.rgb(59, 130, 246));
        try (FileOutputStream fos = new FileOutputStream(testFile)) {
            bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos);
        } finally {
            bmp.recycle();
        }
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
            android.os.SystemClock.sleep(900L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                View banner = activity.findViewById(R.id.cardShareConfirmBanner);
                assertNotNull(banner);
                assertEquals(View.VISIBLE, banner.getVisibility());
                TextView title = activity.findViewById(R.id.tvShareBannerTitle);
                assertEquals("已从系统分享载入图片", title.getText().toString());
            });
        } finally {
            MainMediaBitmapHelper.deleteFileQuietly(testFile);
        }
    }

    private static void assertFalseEmpty(List<ResolveInfo> list) {
        assertNotNull(list);
        assertTrue("Expected at least one matching intent target", !list.isEmpty());
    }
}
