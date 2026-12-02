package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.example.NexcoreContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val orchestrator = NexcoreContainer.getOrchestrator(context.applicationContext)
                val autoStart = orchestrator.repository.getAutoStartBootSnapshot()
                if (autoStart && Settings.canDrawOverlays(context)) {
                    orchestrator.startFloatingHud()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
