// Portions adapted from Orbit Assistant 0.8.5.0. SPDX-License-Identifier: MPL-2.0
package com.example.hub

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.ui.overlay.AssistantOverlayActivity

// Port of OrbitRoutineTileService for the Omni panel. Always wait for explicit approval.
class RoutineTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.label = "Omni"
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = Hub(this).pinned()?.title ?: "Сценарии"
        tile.state = Tile.STATE_INACTIVE
        tile.updateTile()
    }
    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { open() } else open()
    }
    @Suppress("DEPRECATION")
    private fun open() {
        val intent = Intent(this, AssistantOverlayActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("tile", true)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(
            this, 710, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        else startActivityAndCollapse(intent)
    }
}

// External intents only stage drafts. They never trigger device actions.
class Incoming : android.app.Activity() {
    override fun onCreate(state: android.os.Bundle?) {
        super.onCreate(state)
        val next = Intent(this, AssistantOverlayActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val input = intent
        when (input.action) {
            Intent.ACTION_PROCESS_TEXT, Intent.ACTION_SEND -> {
                val key = if (input.action == Intent.ACTION_SEND) Intent.EXTRA_TEXT else Intent.EXTRA_PROCESS_TEXT
                val text = runCatching { input.getCharSequenceExtra(key)?.take(6000)?.toString() }.getOrNull()
                if (text.isNullOrBlank()) { finish(); return }
                next.putExtra("shared", text)
            }
            Intent.ACTION_ASSIST, Intent.ACTION_VOICE_COMMAND -> {
                if (Build.VERSION.SDK_INT >= 29 &&
                    getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT) != true
                ) { finish(); return }
                next.putExtra("assist", Build.VERSION.SDK_INT >= 29)
            }
            else -> { finish(); return }
        }
        if (getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == false)
            startActivity(next)
        finish()
    }
}
