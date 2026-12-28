package br.com.identidadeoffroad.launcher

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast

/**
 * Painel do player (música, velocímetro e relógio) para a tela dividida com o Google Maps.
 * Abre e pede ao Android para colocar o Maps AO LADO (divisão de tela do sistema).
 * Se a central não aceitar dividir a tela, o painel se fecha e o Maps fica em tela cheia,
 * sem nada por cima.
 */
class PainelActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var mapsOpened = false

    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var tag: TextView
    private lateinit var art: ImageView
    private lateinit var progress: ProgressBar
    private lateinit var play: ImageButton
    private lateinit var speedo: SpeedView
    private val speed = SpeedMonitor.Listener { kmh, limit, _ -> speedo.set(kmh, limit) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.map_panel)
        title = findViewById(R.id.mp_title); artist = findViewById(R.id.mp_artist)
        tag = findViewById(R.id.mp_tag); art = findViewById(R.id.mp_art)
        progress = findViewById(R.id.mp_progress); play = findViewById(R.id.mp_play)
        speedo = findViewById(R.id.mp_speedo)
        findViewById<View>(R.id.mp_prev).setOnClickListener { controller?.transportControls?.skipToPrevious() }
        findViewById<View>(R.id.mp_next).setOnClickListener { controller?.transportControls?.skipToNext() }
        play.setOnClickListener {
            val c = controller ?: return@setOnClickListener
            if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
        }
        // tocar no relógio: sai da tela dividida e volta para a tela inicial
        findViewById<View>(R.id.mp_home).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
            finish()
        }
        openMapsBeside()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        openMapsBeside()
    }

    private fun openMapsBeside() {
        val maps = packageManager.getLaunchIntentForPackage(MainActivity.MAPS) ?: run { finish(); return }
        maps.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        ui.postDelayed({
            try { startActivity(maps); mapsOpened = true } catch (_: Throwable) { finish(); return@postDelayed }
            // a central não dividiu a tela: fecha o painel e deixa o Maps em tela cheia
            ui.postDelayed({
                if (!isInMultiWindowMode) {
                    Toast.makeText(this, "Esta central não abriu a tela dividida; o mapa fica em tela cheia.", Toast.LENGTH_LONG).show()
                    finish()
                }
            }, 1800)
        }, 300)
    }

    override fun onResume() {
        super.onResume()
        connect()
        SpeedMonitor.add(this, speed)
        ui.post(tick)
    }

    override fun onPause() {
        super.onPause()
        ui.removeCallbacks(tick)
    }

    override fun onStop() {
        super.onStop()
        SpeedMonitor.remove(speed)
    }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean) {
        super.onMultiWindowModeChanged(isInMultiWindowMode)
        // a tela dividida foi desfeita (o Maps foi para tela cheia): o painel sai
        if (!isInMultiWindowMode && mapsOpened) finish()
    }

    override fun onDestroy() {
        controller?.unregisterCallback(cb)
        SpeedMonitor.remove(speed)
        ui.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ------------------------------------------------------------ música

    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = render()
        override fun onPlaybackStateChanged(state: PlaybackState?) = render()
        override fun onSessionDestroyed() { controller = null; render() }
    }

    private fun connect() {
        val list = try {
            (getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager)
                .getActiveSessions(MediaListener.component(this))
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
        val c = controller
        val md = c?.metadata
        val playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING
        title.text = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Spotify"
        artist.text = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
        tag.text = if (c == null) "Spotify" else if (playing) "Spotify · tocando" else "Spotify · pausado"
        val bmp: Bitmap? = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        if (bmp != null) { art.imageTintList = null; art.setPadding(0, 0, 0, 0); art.setImageBitmap(bmp) }
        else {
            val p = (22 * resources.displayMetrics.density).toInt()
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
            if (controller == null) connect() else updateProgress()
            ui.postDelayed(this, 1000)
        }
    }
}
