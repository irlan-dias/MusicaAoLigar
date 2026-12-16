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
        App.startupPending = true
        val open = Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        val h = Handler(Looper.getMainLooper())
        // abre agora e de novo depois de alguns segundos, caso a tela de fábrica abra por cima
        for (delay in longArrayOf(0L, 4000L, 9000L)) {
            h.postDelayed({ try { c.startActivity(open) } catch (_: Throwable) { } }, delay)
        }
    }
}
