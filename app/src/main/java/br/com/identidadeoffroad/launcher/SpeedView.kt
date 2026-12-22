package br.com.identidadeoffroad.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/**
 * Velocímetro no estilo do Google Maps: só o número, dentro de um círculo
 * cuja borda muda de cor conforme o limite da via.
 *  verde   = abaixo do limite (mais de 5 km/h abaixo)
 *  laranja = até 5 km/h do limite
 *  vermelho = acima do limite
 *  cinza   = limite desconhecido (rua sem cadastro ou sem internet)
 */
class SpeedView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {

    private var speed: Int? = null
    private var limit: Int? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#121317") }
    private val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#2A2B30"); style = Paint.Style.STROKE
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
    }
    private val unit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#BBBBBB"); textAlign = Paint.Align.CENTER
    }

    fun set(kmh: Int?, lim: Int?) {
        if (kmh == speed && lim == limit) return
        speed = kmh; limit = lim
        invalidate()
    }

    private fun color(): Int {
        val s = speed ?: return Color.parseColor("#5A5B60")
        val l = limit ?: return Color.parseColor("#5A5B60")
        return when {
            s > l -> Color.parseColor("#E0202B")
            s >= l - 5 -> Color.parseColor("#FF9F1A")
            else -> Color.parseColor("#1DB954")
        }
    }

    override fun onDraw(c: Canvas) {
        val d = minOf(width, height).toFloat()
        val cx = width / 2f; val cy = height / 2f
        val r = d / 2f
        val ringW = d * 0.075f
        c.drawCircle(cx, cy, r - 1f, fill)
        outer.strokeWidth = d * 0.02f
        c.drawCircle(cx, cy, r - outer.strokeWidth / 2f, outer)
        ring.strokeWidth = ringW; ring.color = color()
        c.drawCircle(cx, cy, r - outer.strokeWidth - ringW / 2f, ring)
        num.textSize = d * 0.38f
        c.drawText(speed?.toString() ?: "--", cx, cy + d * 0.08f, num)
        unit.textSize = d * 0.11f
        c.drawText("km/h", cx, cy + d * 0.25f, unit)
    }
}
