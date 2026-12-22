package br.com.identidadeoffroad.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Quando o Google Maps é aberto pelo dock, este painel fica do lado direito,
 * por cima do mapa: player do Spotify, velocímetro e um relógio que volta ao início.
 * Usa a permissão "sobrepor outros apps"; sem ela, o Maps abre normal, sem painel.
 */
object MapPanel {
    private val ui = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var wm: WindowManager? = null
    private var controller: MediaController? = null
    private var app: Context? = null

    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var tag: TextView
    private lateinit var art: ImageView
    private lateinit var progress: ProgressBar
    private lateinit var play: ImageButton
    private lateinit var speedo: SpeedView

    private val speed = SpeedMonitor.Listener { kmh, limit, _ -> if (view != null) speedo.set(kmh, limit) }

    fun show(c: Context) {
        val ctx = c.applicationContext
        if (view != null || !Settings.canDrawOverlays(ctx)) return
        app = ctx
        // espera o Maps aparecer antes de colocar o painel por cima
        ui.postDelayed({ attach(ctx) }, 600)
    }

    fun hide() {
        ui.removeCallbacksAndMessages(null)
        val v = view ?: return
        view = null
        try { wm?.removeView(v) } catch (_: Throwable) { }
        controller?.unregisterCallback(cb); controller = null
        SpeedMonitor.remove(speed)
    }

    private fun attach(ctx: Context) {
        if (view != null) return
        try {
            val w = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val v = LayoutInflater.from(ctx).inflate(R.layout.map_panel, null)
            val screenW = ctx.resources.displayMetrics.widthPixels
            val lp = WindowManager.LayoutParams(
                (screenW * 0.47f).toInt(),
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.END or Gravity.TOP
            title = v.findViewById(R.id.mp_title); artist = v.findViewById(R.id.mp_artist)
            tag = v.findViewById(R.id.mp_tag); art = v.findViewById(R.id.mp_art)
            progress = v.findViewById(R.id.mp_progress); play = v.findViewById(R.id.mp_play)
            speedo = v.findViewById(R.id.mp_speedo)
            v.findViewById<View>(R.id.mp_prev).setOnClickListener { controller?.transportControls?.skipToPrevious() }
            v.findViewById<View>(R.id.mp_next).setOnClickListener { controller?.transportControls?.skipToNext() }
            play.setOnClickListener {
                val c = controller ?: return@setOnClickListener
                if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
            }
            v.findViewById<View>(R.id.mp_home).setOnClickListener {
                hide()
                ctx.startActivity(Intent(ctx, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            }
            w.addView(v, lp)
            wm = w; view = v
            connect(ctx)
            SpeedMonitor.add(ctx, speed)
            ui.post(tick)
        } catch (_: Throwable) {
            view = null
        }
    }

    // ------------------------------------------------------------ música

    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = render()
        override fun onPlaybackStateChanged(state: PlaybackState?) = render()
        override fun onSessionDestroyed() { controller = null; render() }
    }

    private fun connect(ctx: Context) {
        val list = try {
            (ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager)
                .getActiveSessions(MediaListener.component(ctx))
        } catch (_: Throwable) { emptyList<MediaController>() }
        val pick = list.firstOrNull { it.packageName == MainActivity.SPOTIFY } ?: list.firstOrNull()
        if (pick?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(cb)
            controller = pick
            pick?.registerCallback(cb, ui)
        }
        render()
    }

    private fun render() {
        if (view == null) return
        val c = controller
        val md = c?.metadata
        val playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING
        title.text = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Spotify"
        artist.text = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        tag.text = if (c == null) "Spotify" else if (playing) "Spotify · tocando" else "Spotify · pausado"
        val bmp: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        if (bmp != null) { art.imageTintList = null; art.setPadding(0, 0, 0, 0); art.setImageBitmap(bmp) }
        else {
            val p = (22 * art.resources.displayMetrics.density).toInt()
            art.setPadding(p, p, p, p); art.setImageResource(R.drawable.ic_disc)
            art.imageTintList = android.content.res.ColorStateList.valueOf(0xFF777777.toInt())
        }
        play.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        updateProgress()
    }

    private fun updateProgress() {
        val c = controller ?: run { progress.progress = 0; return }
        val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val st = c.playbackState ?: return
        var pos = st.position
        if (st.state == PlaybackState.STATE_PLAYING) pos += ((SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        progress.progress = if (dur > 0) ((pos * 1000) / dur).toInt().coerceIn(0, 1000) else 0
    }

    private val tick = object : Runnable {
        override fun run() {
            if (view == null) return
            if (controller == null) app?.let { connect(it) } else updateProgress()
            ui.postDelayed(this, 1000)
        }
    }
}
