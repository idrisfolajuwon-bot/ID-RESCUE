package com.idlabs.idrisvoice

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings shortcut that opens the floating IDRIS orb. */
class IdrisQuickSettingsTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = "IDRIS"
            icon = Icon.createWithResource(this@IdrisQuickSettingsTile, R.drawable.ic_launcher_foreground)
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val serviceIntent = Intent(this, IdrisWakeWordService::class.java)
            .setAction(IdrisWakeWordService.ACTION_SHOW_ORB)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            qsTile?.apply {
                state = Tile.STATE_ACTIVE
                updateTile()
            }
        } catch (_: Exception) {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        }
    }
}
