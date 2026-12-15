package br.com.identidadeoffroad.launcher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock

/**
 * Guarda o estado de "acabou de ligar" para o launcher saber quando tocar a abertura.
 * - Ligou do zero (boot): o processo nasce agora, então a primeira tela toca a abertura.
 * - Central que "dorme" com a chave (ACC): ao acordar a tela depois de 2+ minutos apagada,
 *   tratamos como uma nova partida.
 */
class App : Application() {

    companion object {
        /** true quando a próxima vez que a tela inicial aparecer deve tocar a abertura. */
        @Volatile var startupPending = true
        private var screenOffAt = 0L
        private const val SLEEP_AS_NEW_START_MS = 2 * 60 * 1000L
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_SCREEN_OFF -> screenOffAt = SystemClock.elapsedRealtime()
                    Intent.ACTION_SCREEN_ON -> {
                        val off = screenOffAt
                        if (off > 0 && SystemClock.elapsedRealtime() - off > SLEEP_AS_NEW_START_MS) {
                            startupPending = true
                            // traz a tela inicial para frente, que vai tocar a abertura
                            c.startActivity(Intent(c, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                        }
                    }
                }
            }
        }, filter)
    }
}
