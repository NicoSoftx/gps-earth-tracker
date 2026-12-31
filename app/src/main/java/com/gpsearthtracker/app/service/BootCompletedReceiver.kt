package com.gpsearthtracker.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.gpsearthtracker.app.data.ConfigRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Reinicia el servicio GPS automáticamente cuando el teléfono termina de encenderse,
 * siempre y cuando el usuario haya activado esa opción en la configuración.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = ConfigRepository(context.applicationContext)
                val config = repo.getCurrentConfig()
                if (config.autoStartOnBoot) {
                    GpsTrackingService.startService(context.applicationContext)
                }
            } catch (_: Exception) {
                // Evitar fallos si Android restringe el inicio o falta algún permiso
            } finally {
                pendingResult.finish()
            }
        }
    }
}
