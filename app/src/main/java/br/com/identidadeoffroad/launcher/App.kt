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
        @Volatile var startupPending = false
        private var screenOffAt = 0L
        private const val SLEEP_AS_NEW_START_MS = 15 * 60 * 1000L // tela apagada 15 min = carro desligado
        /** depois de uma abertura, nenhuma outra por 3 min (o Android manda vários avisos ao ligar) */
        private const val NO_REPEAT_MS = 3 * 60 * 1000L

        /** número da partida (o Android conta cada vez que liga); se não houver, usa a hora em que ligou */
        private fun bootStamp(c: Context): Long = try {
            android.provider.Settings.Global.getInt(c.contentResolver, android.provider.Settings.Global.BOOT_COUNT).toLong() * 1000
        } catch (_: Throwable) { (System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 60_000L }

        /** Pede a abertura, a não ser que ela já tenha rodado há pouco nesta mesma partida. */
        /**
         * Ligou do zero (wake = false): só se ainda não houve abertura desde que a central ligou.
         * Acordou do "sono" da chave (wake = true): de novo, desde que a última tenha sido há mais de 3 min.
         */
        fun requestStartup(c: Context, wake: Boolean = false) {
            val p = c.getSharedPreferences("launcher", Context.MODE_PRIVATE)
            val sameBoot = Math.abs(p.getLong("introBoot", -9) - bootStamp(c)) <= 1
            val recent = SystemClock.elapsedRealtime() - p.getLong("introAt", -NO_REPEAT_MS * 2) < NO_REPEAT_MS
            if (!sameBoot || (wake && !recent)) startupPending = true
        }

        /** Anota que a abertura começou agora. */
        fun markStartup(c: Context) {
            startupPending = false
            c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
                .putLong("introBoot", bootStamp(c)).putLong("introAt", SystemClock.elapsedRealtime()).commit()
        }
    }

    override fun onCreate() {
        super.onCreate()
        requestStartup(this)
        // guarda o erro se o app fechar sozinho, para mostrar na próxima vez que abrir
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
                getSharedPreferences("launcher", MODE_PRIVATE).edit()
                    .putString("lastCrash", sw.toString().take(3000)).commit()
            } catch (_: Throwable) { }
            previous?.uncaughtException(t, e)
        }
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
                            requestStartup(c, wake = true)
                            if (!startupPending) return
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
