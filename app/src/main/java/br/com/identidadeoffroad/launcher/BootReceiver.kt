package br.com.identidadeoffroad.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/**
 * Reforço para centrais que, ao ligar, abrem a tela inicial de fábrica mesmo com outro launcher
 * escolhido: assim que o Android termina de ligar, trazemos a nossa tela inicial para a frente
 * (com a abertura). Para o Android 10+ permitir isso, o app precisa da permissão
 * "Sobrepor a outros apps", que o próprio launcher pede na primeira vez.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        App.requestStartup(c)
        // só traz a tela inicial uma vez, e só quando a central acabou de ligar
        if (!App.startupPending) return
        val open = Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        Handler(Looper.getMainLooper()).postDelayed({ try { c.startActivity(open) } catch (_: Throwable) { } }, 1500)
    }
}
