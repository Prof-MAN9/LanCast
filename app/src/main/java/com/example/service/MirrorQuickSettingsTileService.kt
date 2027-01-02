package com.example.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.example.MainActivity
import com.example.R

/**
 * Quick Settings tile to start or stop LanCast screen mirroring from the notification shade.
 * Android requires MediaProjection permission from an Activity when starting, so tapping while
 * inactive launches MainActivity with EXTRA_REQUEST_START_MIRROR=true.
 */
@RequiresApi(Build.VERSION_CODES.N)
class MirrorQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val isCapturing = ScreenCaptureService.captureTelemetry.value.isCapturing
        if (isCapturing) {
            startService(ScreenCaptureService.buildStopIntent(this))
            refreshTile(forceActive = false)
        } else {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_REQUEST_START_MIRROR, true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = PendingIntent.getActivity(
                    this,
                    4109,
                    intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                startActivityAndCollapse(pending)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(intent)
            }
        }
    }

    private fun refreshTile(forceActive: Boolean? = null) {
        val tile = qsTile ?: return
        val active = forceActive ?: ScreenCaptureService.captureTelemetry.value.isCapturing
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.qs_tile_mirror_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (active) {
                if (ScreenCaptureService.privacyPaused) "Paused" else "Live"
            } else {
                "Tap to start"
            }
        }
        tile.updateTile()
    }
}
