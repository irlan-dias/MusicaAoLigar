package br.com.identidadeoffroad.launcher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import java.util.Calendar
import kotlin.random.Random

/**
 * O bonequinho escondido atrás da janela do player.
 * Os vídeos já vêm com posição, escala e os trechos em que ele passa na frente da janela;
 * aqui só se decide QUANDO cada um entra e ONDE fica na tela.
 *
 * Medidas dos vídeos em "pixels da simulação" (tela 1280x720): dx/dy são a posição do canto
 * do vídeo em relação à borda esquerda da janela do player (x) e ao topo do dock (y).
 */
class Avatar(
    private val act: Activity,
    private val root: FrameLayout,
    private val player: View,
    private val dock: View
) {
    data class Speech(val text: String, val from: Int, val to: Int)

    data class Clip(val res: Int, val dx: Int, val dy: Int, val w: Int, val h: Int, val ms: Int,
                    val balloonFrom: Int = -1, val balloonTo: Int = -1)

    companion object {
        /** altura da janela do player na simulação, usada como régua de escala */
        private const val SIM_CARD_H = 438f

        val CLIPS = linkedMapOf(
            "av_01_parou" to Clip(R.raw.av_01_parou, -369, -424, 384, 432, 7166, 3517, 5667),
            "av_02a_guitarra" to Clip(R.raw.av_02a_guitarra, -326, -486, 464, 496, 7041),
            "av_02b_cabeca" to Clip(R.raw.av_02b_cabeca, -427, -402, 480, 408, 7458),
            "av_02c_bateria" to Clip(R.raw.av_02c_bateria, -657, -449, 736, 456, 7333),
            "av_02d_sinal" to Clip(R.raw.av_02d_sinal, -535, -411, 544, 416, 7750),
            "av_02e_joinha" to Clip(R.raw.av_02e_joinha, -338, -461, 352, 472, 7291),
            "av_03_toque" to Clip(R.raw.av_03_toque, -349, -441, 384, 448, 6625),
            "av_07_pausa" to Clip(R.raw.av_07_pausa, -470, -479, 480, 488, 7208),
            "av_09_noite" to Clip(R.raw.av_09_noite, -536, -457, 544, 464, 6208),
            "av_10_passeio" to Clip(R.raw.av_10_passeio, -536, -396, 544, 416, 9208),
            "av_11_tchau" to Clip(R.raw.av_11_tchau, -453, -477, 464, 488, 7083),
            "av_12_rock_joelhos" to Clip(R.raw.av_12_rock_joelhos, -552, -435, 560, 448, 7916),
            "av_13_thrash_chifres" to Clip(R.raw.av_13_thrash_chifres, -649, -429, 656, 440, 7375),
            "av_14_thrash_socando" to Clip(R.raw.av_14_thrash_socando, -521, -424, 528, 432, 7625),
            "av_15_thrash_bateria" to Clip(R.raw.av_15_thrash_bateria, -690, -444, 704, 448, 7750),
            "av_16_thrash_airguitar" to Clip(R.raw.av_16_thrash_airguitar, -528, -479, 544, 488, 7666),
            "av_17_thrash_vocal" to Clip(R.raw.av_17_thrash_vocal, -528, -441, 544, 448, 7583),
            "av_18_prog_maestro" to Clip(R.raw.av_18_prog_maestro, -690, -427, 704, 432, 7833),
            "av_19_prog_teclado" to Clip(R.raw.av_19_prog_teclado, -672, -469, 688, 480, 7916),
            "av_20_prog_compasso" to Clip(R.raw.av_20_prog_compasso, -551, -433, 560, 440, 7541),
            "av_21_prog_viajando" to Clip(R.raw.av_21_prog_viajando, -574, -438, 592, 448, 8000),
            "av_22_prog_andamento" to Clip(R.raw.av_22_prog_andamento, -632, -444, 640, 448, 7583),
            "av_23_mpb_violao" to Clip(R.raw.av_23_mpb_violao, -409, -456, 416, 464, 7500),
            "av_24_mpb_peito" to Clip(R.raw.av_24_mpb_peito, -380, -451, 384, 456, 7541),
            "av_25_mpb_dedos" to Clip(R.raw.av_25_mpb_dedos, -447, -453, 464, 464, 7791),
            "av_26_mpb_ombros" to Clip(R.raw.av_26_mpb_ombros, -667, -456, 672, 464, 7791),
            "av_27_mpb_palmas" to Clip(R.raw.av_27_mpb_palmas, -676, -436, 688, 440, 7666),
            "av_28_reggae_paz" to Clip(R.raw.av_28_reggae_paz, -571, -456, 576, 464, 8000),
            "av_29_reggae_contratempo" to Clip(R.raw.av_29_reggae_contratempo, -571, -469, 576, 480, 8000),
            "av_30_reggae_maos" to Clip(R.raw.av_30_reggae_maos, -606, -433, 624, 440, 8000),
            "av_31_reggae_punho" to Clip(R.raw.av_31_reggae_punho, -557, -458, 576, 464, 8000),
            "av_32_reggae_voltinha" to Clip(R.raw.av_32_reggae_voltinha, -580, -442, 592, 456, 8000),
            "av_33_reggae_paz2" to Clip(R.raw.av_33_reggae_paz2, -561, -442, 576, 456, 8000),
        )

        val NAMES = mapOf(
            "av_01_parou" to "O carro parou (balão)",
            "av_02a_guitarra" to "Rock: guitarra",
            "av_02b_cabeca" to "Rock: batendo cabeça",
            "av_02c_bateria" to "Rock: bateria",
            "av_02d_sinal" to "Rock: sinal do rock",
            "av_02e_joinha" to "Joinha e piscada",
            "av_03_toque" to "Tocou nele (susto)",
            "av_07_pausa" to "Pausou a música",
            "av_09_noite" to "Noite (sono)",
            "av_10_passeio" to "Passeio pela tela",
            "av_11_tchau" to "Tchauzinho",
            "av_12_rock_joelhos" to "Rock: deslize de joelhos",
            "av_13_thrash_chifres" to "Thrash: chifrinhos",
            "av_14_thrash_socando" to "Thrash: socando o ar",
            "av_15_thrash_bateria" to "Thrash: bateria",
            "av_16_thrash_airguitar" to "Thrash: air guitar",
            "av_17_thrash_vocal" to "Thrash: vocal gutural",
            "av_18_prog_maestro" to "Progressivo: maestro",
            "av_19_prog_teclado" to "Progressivo: teclado",
            "av_20_prog_compasso" to "Progressivo: compasso",
            "av_21_prog_viajando" to "Progressivo: viajando",
            "av_22_prog_andamento" to "Progressivo: mudança de andamento",
            "av_23_mpb_violao" to "MPB: violão",
            "av_24_mpb_peito" to "MPB: mão no peito",
            "av_25_mpb_dedos" to "MPB: estalando os dedos",
            "av_26_mpb_ombros" to "MPB: ombros",
            "av_27_mpb_palmas" to "MPB: palmas",
            "av_28_reggae_paz" to "Reggae: paz e amor",
            "av_29_reggae_contratempo" to "Reggae: contratempo",
            "av_30_reggae_maos" to "Reggae: mãos abertas",
            "av_31_reggae_punho" to "Reggae: punho",
            "av_32_reggae_voltinha" to "Reggae: voltinha",
            "av_33_reggae_paz2" to "Reggae: paz e amor 2",
        )

        /** gestos de cada estilo de música; estilo sem vídeos próprios usa os gestos neutros */
        private val STYLES = mapOf(
            Genre.ROCK to listOf("av_02a_guitarra", "av_02b_cabeca", "av_02c_bateria", "av_02d_sinal", "av_12_rock_joelhos"),
            Genre.METAL to listOf("av_13_thrash_chifres", "av_14_thrash_socando", "av_15_thrash_bateria", "av_16_thrash_airguitar", "av_17_thrash_vocal"),
            Genre.PROG to listOf("av_18_prog_maestro", "av_19_prog_teclado", "av_20_prog_compasso", "av_21_prog_viajando", "av_22_prog_andamento"),
            Genre.MPB to listOf("av_23_mpb_violao", "av_24_mpb_peito", "av_25_mpb_dedos", "av_26_mpb_ombros", "av_27_mpb_palmas"),
            Genre.REGGAE to listOf("av_28_reggae_paz", "av_29_reggae_contratempo", "av_30_reggae_maos", "av_31_reggae_punho", "av_32_reggae_voltinha", "av_33_reggae_paz2"),
        )
        private val NEUTRAL = listOf("av_02e_joinha", "av_11_tchau")
        private val PHRASES = listOf("Ué, o que\naconteceu?", "Por que\nparamos?", "Já\nchegamos?", "Acabou\na trilha?")
        /** excesso de velocidade: duas falas seguidas sobre o vídeo do "carro parou" */
        private val SPEEDING = listOf(Speech("Devagar,\nIrlan!", 2200, 4300), Speech("Olha o limite\nde velocidade", 4500, 6800))
        private const val SPEEDING_MS = 5_000L          // acima do limite há 5 s
        private const val SPEEDING_COOLDOWN = 300_000L  // no máximo a cada 5 min

        private const val GAP_MS = 15_000L          // intervalo mínimo entre aparições automáticas
        private const val STOP_MS = 8_000L          // parado há 8 s
        private const val STOP_COOLDOWN = 600_000L  // "carro parou" no máximo a cada 10 min
    }

    private val ui = Handler(Looper.getMainLooper())
    private var view: AlphaVideoView? = null
    private var current: String? = null
    private var active = false
    private var lastEnd = 0L
    private val bags = HashMap<String, MutableList<String>>()
    private var lastDance: String? = null
    private var nextRandom = 0L
    private var lastParou = -STOP_COOLDOWN
    private var moving = false
    private var stillSince = 0L
    var musicPlaying = false

    private val now get() = SystemClock.elapsedRealtime()

    // ------------------------------------------------------------ ligação com a tela inicial

    fun setActive(on: Boolean) {
        if (active == on) return
        active = on
        if (on) {
            SpeedMonitor.add(act, speed)
            ui.post(randomTick)
        } else {
            stop()
            SpeedMonitor.remove(speed)
            redSince = 0; stillSince = 0
            ui.removeCallbacks(randomTick)
        }
    }

    /** música nova: dança conforme o estilo que o agente descobriu */
    fun onTrackChanged(style: String) {
        if (!musicPlaying) return
        val list = STYLES[style] ?: NEUTRAL
        val bag = bags.getOrPut(style) { mutableListOf() }
        if (bag.isEmpty()) { bag.addAll(list.shuffled()); if (bag.size > 1 && bag[0] == lastDance) bag.add(bag.removeAt(0)) }
        val id = bag.removeAt(0); lastDance = id
        play(id)
    }

    fun onPaused() {
        ui.postDelayed({ if (!musicPlaying) play("av_07_pausa") }, 1500)
    }

    fun onPlayingChanged(playing: Boolean) {
        musicPlaying = playing
        if (playing && nextRandom == 0L) scheduleRandom()
    }

    // ------------------------------------------------------------ tocar um gesto

    /** force = ignora o intervalo mínimo (toque, menu de teste, ligar) */
    fun play(id: String, force: Boolean = false, speech: List<Speech>? = null) {
        val clip = CLIPS[id] ?: return
        if (!active || player.width == 0) return
        if (current != null) { if (!force) return; stop() }
        if (!force && now - lastEnd < GAP_MS) return

        val rl = IntArray(2); root.getLocationInWindow(rl)
        val pl = IntArray(2); player.getLocationInWindow(pl)
        val dl = IntArray(2); dock.getLocationInWindow(dl)
        val k = player.height / SIM_CARD_H
        val ax = pl[0] - rl[0]           // borda esquerda da janela do player
        val ay = dl[1] - rl[1]           // topo do dock
        val lp = FrameLayout.LayoutParams((clip.w * k).toInt(), (clip.h * k).toInt())
        lp.leftMargin = ax + (clip.dx * k).toInt()
        lp.topMargin = ay + (clip.dy * k).toInt()

        current = id
        var self: AlphaVideoView? = null
        val v = AlphaVideoView(act, clip.res, object : AlphaVideoView.Listener {
            override fun onStarted() {
                when {
                    speech != null -> speech.forEach { showBalloon(ax, ay, k, it.text, it.from, it.to) }
                    clip.balloonFrom >= 0 -> showBalloon(ax, ay, k, PHRASES.random(), clip.balloonFrom, clip.balloonTo)
                }
            }
            override fun onEnded() { val me = self; ui.post { if (view === me) removeView() } }
            override fun onTap(rawX: Float, rawY: Float): Boolean {
                // só conta como toque nele se for na parte visível (fora da janela do player)
                val sx = IntArray(2); player.getLocationOnScreen(sx)
                if (rawX >= sx[0] || current == "av_03_toque") return false
                ui.post { play("av_03_toque", force = true) }
                return true
            }
        })
        self = v
        view = v
        // entra logo antes da tela de abertura (que fica por último no layout)
        root.addView(v, (root.childCount - 1).coerceAtLeast(0), lp)
        // segurança: se o vídeo travar, some depois do tempo dele + 3 s
        val mine = v
        ui.postDelayed({ if (view === mine) mine.finish() }, clip.ms + 3000L)
    }

    fun stop() {
        view?.finish()
        removeView()
    }

    private fun removeView() {
        val v = view ?: return
        view = null
        if (current != null) lastEnd = now
        current = null
        try { root.removeView(v) } catch (_: Throwable) { }
        for (b in balloons) { b.animate().cancel(); try { root.removeView(b) } catch (_: Throwable) { } }
        balloons.clear()
    }

    // ------------------------------------------------------------ balão do "carro parou"

    private val balloons = mutableListOf<Balloon>()

    private fun showBalloon(ax: Int, ay: Int, k: Float, text: String, from: Int, to: Int) {
        val b = Balloon(act, text, k)
        // ponta do rabinho perto da cabeça dele: ponto (448, 128) da simulação
        val tipX = ax + ((448 - 690) * k).toInt()
        val tipY = ay + ((128 - 491) * k).toInt()
        val margin = (8 * k).toInt()
        // o balão fica à esquerda/acima da ponta, mas nunca sai da tela
        var left = (tipX - b.tipOffsetX()).toInt()
        left = left.coerceIn(margin, (root.width - b.viewW - margin).coerceAtLeast(margin))
        b.tailX = (tipX - left).toFloat()
        val top = (tipY - b.viewH).coerceAtLeast(margin)
        val lp = FrameLayout.LayoutParams(b.viewW, b.viewH)
        lp.leftMargin = left; lp.topMargin = top
        b.pivotX = b.tailX; b.pivotY = b.viewH.toFloat()
        b.scaleX = 0f; b.scaleY = 0f
        root.addView(b, (root.childCount - 1).coerceAtLeast(0), lp)
        balloons.add(b)
        ui.postDelayed({
            if (b in balloons) b.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(OvershootInterpolator(2f)).start()
        }, from.toLong())
        ui.postDelayed({
            if (b in balloons) b.animate().scaleX(0f).scaleY(0f).setDuration(120).withEndAction {
                balloons.remove(b); try { root.removeView(b) } catch (_: Throwable) { }
            }.start()
        }, to.toLong() - 120)
    }

    /** Balão de fala com o texto em linhas (quebra com \n), borda vermelha e rabinho apontando para ele. */
    private class Balloon(ctx: Context, text: String, private val k: Float) : View(ctx) {
        private val lines = text.split("\n")
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#15161A"); textSize = 28f * k; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0202B"); style = Paint.Style.STROKE; strokeWidth = 4f * k; strokeJoin = Paint.Join.ROUND
        }
        private val pad = 20f * k
        private val lineH = 32f * k
        private val tail = 30f * k
        private val edge = 4f * k
        private val boxW = (lines.maxOf { txt.measureText(it) } + 2 * pad)
        private val boxH = lines.size * lineH + 1.1f * pad
        val viewW = (boxW + 2 * edge).toInt()
        val viewH = (boxH + tail + 2 * edge).toInt()
        /** posição x da ponta do rabinho dentro do balão */
        var tailX = boxW - 22f * k
            set(v) { field = v.coerceIn(edge + 34f * k, edge + boxW - 14f * k); invalidate() }
        fun tipOffsetX() = edge + boxW - 22f * k

        override fun onDraw(c: Canvas) {
            val box = Path().apply {
                addRoundRect(android.graphics.RectF(edge, edge, edge + boxW, edge + boxH), 22f * k, 22f * k, Path.Direction.CW)
            }
            val bottom = edge + boxH
            val tri = Path().apply {
                moveTo(tailX - 28f * k, bottom - 6f * k); lineTo(tailX - 8f * k, bottom - 6f * k)
                lineTo(tailX, bottom + tail - 2f * k); close()
            }
            box.op(tri, Path.Op.UNION)
            c.drawPath(box, fill); c.drawPath(box, stroke)
            val fm = txt.fontMetrics
            val textTop = edge + (boxH - lines.size * lineH) / 2f
            lines.forEachIndexed { i, l ->
                val base = textTop + i * lineH + (lineH - (fm.descent - fm.ascent)) / 2f - fm.ascent
                c.drawText(l, edge + boxW / 2f, base, txt)
            }
        }
    }

    // ------------------------------------------------------------ aparições aleatórias com música

    private fun scheduleRandom() { nextRandom = now + Random.nextLong(60_000, 240_000) }

    private val randomTick = object : Runnable {
        override fun run() {
            if (active && musicPlaying && nextRandom != 0L && now >= nextRandom && current == null) {
                val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val night = h >= 22 || h < 5
                val id = when {
                    night && Random.nextBoolean() -> "av_09_noite"
                    Random.nextBoolean() -> "av_11_tchau"
                    else -> "av_10_passeio"
                }
                play(id)
                scheduleRandom()
            }
            ui.postDelayed(this, 5000)
        }
    }

    // ------------------------------------------------------------ carro parou / excesso de velocidade

    fun hasLocation() = SpeedMonitor.hasPermission(act)

    private var redSince = 0L
    private var lastSpeeding = -SPEEDING_COOLDOWN

    private val speed = SpeedMonitor.Listener { kmh, limit, _ ->
        val v = kmh ?: return@Listener
        // carro parou: andou acima de ~15 km/h e ficou parado 8 s
        if (v > 15) { moving = true; stillSince = 0 }
        else if (v < 3 && moving) {
            if (stillSince == 0L) stillSince = now
            else if (now - stillSince >= STOP_MS) {
                moving = false; stillSince = 0
                if (now - lastParou > STOP_COOLDOWN) { lastParou = now; play("av_01_parou") }
            }
        }
        // excesso de velocidade: acima do limite da via por 5 s
        if (limit != null && v > limit) {
            if (redSince == 0L) redSince = now
            else if (now - redSince >= SPEEDING_MS && now - lastSpeeding > SPEEDING_COOLDOWN) {
                if (current == null) { lastSpeeding = now; redSince = 0; play("av_01_parou", force = true, speech = SPEEDING) }
            }
        } else redSince = 0
    }
}
