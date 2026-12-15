package br.com.identidadeoffroad.launcher

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService

/**
 * Serviço vazio: só existe para o Android deixar o launcher ler a música que está tocando
 * (MediaSessionManager.getActiveSessions exige um NotificationListener liberado).
 */
class MediaListener : NotificationListenerService() {
    companion object {
        fun component(c: Context) = ComponentName(c, MediaListener::class.java)

        fun isAllowed(c: Context): Boolean {
            val flat = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
            val me = component(c)
            return flat.split(":").any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
