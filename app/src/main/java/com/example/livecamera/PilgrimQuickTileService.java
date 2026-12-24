package com.example.livecamera;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import androidx.annotation.RequiresApi;

/**
 * Android Quick Settings Tile ("巡礼识图") allowing one-tap camera launch from
 * the notification shade on Android 7.0+ (API 24+, matching app minSdk).
 */
@RequiresApi(api = Build.VERSION_CODES.N)
public class PilgrimQuickTileService extends TileService {

    private static final int REQUEST_CODE_QUICK_TILE = 4101;

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTileAppearance();
    }

    @Override
    public void onTileAdded() {
        super.onTileAdded();
        updateTileAppearance();
    }

    @Override
    public void onClick() {
        super.onClick();
        Intent launchIntent = ShareIntentHelper.buildQuickLaunchIntent(
                this,
                ShareIntentHelper.TARGET_CAMERA,
                0
        );
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            PendingIntent pendingIntent = PendingIntent.getActivity(
                    this,
                    REQUEST_CODE_QUICK_TILE,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            startActivityAndCollapse(pendingIntent);
        } else {
            launchLegacyActivityAndCollapse(launchIntent);
        }
    }

    @SuppressWarnings("deprecation")
    private void launchLegacyActivityAndCollapse(Intent launchIntent) {
        startActivityAndCollapse(launchIntent);
    }

    private void updateTileAppearance() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        tile.setState(Tile.STATE_INACTIVE);
        tile.setLabel(getString(R.string.qs_tile_pilgrim_label));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.setSubtitle(getString(R.string.qs_tile_pilgrim_subtitle));
        }
        tile.updateTile();
    }
}
