package br.com.identidadeoffroad.launcher

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.VideoView

class MainActivity : Activity() {

    companion object {
        const val SPOTIFY = "com.spotify.music"
        const val MAPS = "com.google.android.apps.maps"
        private val DOCK_FIXED = listOf(
            Triple("Spotify", R.drawable.ic_music, SPOTIFY),
            Triple("Google Maps", R.drawable.ic_map, "com.google.android.apps.maps"),
            Triple("Bluetooth", R.drawable.ic_bluetooth, "#bluetooth")
        )
    }

    private val ui = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var sessions: MediaSessionManager? = null
    private var startupRunning = false
    private var logoSpin: ObjectAnimator? = null

    private lateinit var title: TextView
    private lateinit var artist: TextView
    private lateinit var tag: TextView
    private lateinit var art: ImageView
    private lateinit var progress: ProgressBar
    private lateinit var playPause: ImageButton
    private lateinit var introBox: FrameLayout
    private lateinit var intro: VideoView
    private lateinit var avatar: Avatar
    private lateinit var speedo: SpeedView
    private val speedListener = SpeedMonitor.Listener { kmh, limit, _ -> speedo.set(kmh, limit) }
    private var lastTrack: String? = null
    private var lastPlaying = false
    private var genreKey: String? = null
    private var genre = ""

    // ---------------------------------------------------------------- ciclo de vida

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        title = findViewById(R.id.title)
        artist = findViewById(R.id.artist)
        tag = findViewById(R.id.tag)
        art = findViewById(R.id.art)
        progress = findViewById(R.id.progress)
        playPause = findViewById(R.id.playPause)
        introBox = findViewById(R.id.introBox)
        intro = findViewById(R.id.intro)
        speedo = findViewById(R.id.speedo)
        avatar = Avatar(this, findViewById(R.id.root), findViewById(R.id.player), findViewById(R.id.dock))

        findViewById<View>(R.id.prev).setOnClickListener { controller?.transportControls?.skipToPrevious() ?: mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        findViewById<View>(R.id.next).setOnClickListener { controller?.transportControls?.skipToNext() ?: mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
        playPause.setOnClickListener { togglePlay() }
        findViewById<View>(R.id.player).setOnClickListener {
            // o Spotify só abre pelo ícone dele no dock; aqui só pede a permissão, se faltar
            if (!MediaListener.isAllowed(this)) openListenerSettings()
        }
        introBox.setOnClickListener { } // tela preta enquanto o Spotify começa a tocar
        showLastCrash()

        // logo ao lado da hora girando 360° no próprio eixo (como uma moeda)
        val logo = findViewById<View>(R.id.logo)
        logo.cameraDistance = 12000f * resources.displayMetrics.density
        logoSpin = ObjectAnimator.ofFloat(logo, View.ROTATION_Y, 0f, 360f).apply {
            duration = 6000
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
        }
        // segurar o dedo na logo abre o menu para testar cada gesto do avatar
        logo.setOnLongClickListener { avatarTestMenu(); true }
    }

    override fun onResume() {
        super.onResume()
        buildDock()
        connectMedia()
        ui.post(ticker)
        logoSpin?.let { if (it.isStarted) it.resume() else it.start() }
        if (App.startupPending && !startupRunning) runStartup()
        if (introBox.visibility != View.VISIBLE) avatar.setActive(true)
        if (SpeedMonitor.hasPermission(this)) SpeedMonitor.add(this, speedListener) else speedo.set(null, null)
        askOverlayOnce()
        if (!startupRunning && introBox.visibility != View.VISIBLE) askLocationOnce()
    }

    override fun onPause() {
        super.onPause()
        ui.removeCallbacks(ticker)
        logoSpin?.pause()
        avatar.setActive(false)
        SpeedMonitor.remove(speedListener)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        // botão "casinha" na própria tela inicial: não faz nada além de fechar a gaveta, se houver
    }

    @Deprecated("Tela inicial não tem para onde voltar")
    override fun onBackPressed() {
        if (introBox.visibility == View.VISIBLE) finishIntro()
    }

    // ---------------------------------------------------------------- ao ligar a central

    /**
     * Ao ligar: liga o Wi-Fi -> 3 s depois abre o Spotify e dá play -> quando a música
     * começa de verdade, volta para a tela inicial (o Spotify continua tocando).
     * Enquanto isso a tela inicial fica coberta por uma tela preta.
     */
    private fun runStartup() {
        App.markStartup(this)
        startupRunning = true
        avatar.setActive(false)
        enableWifi()
        introBox.visibility = View.VISIBLE
        ui.postDelayed({ openSpotifyAndPlay() }, 3000)
        ui.postDelayed({ if (startupRunning) playDone() }, 45_000) // segurança: nunca fica preso
    }

    private fun finishIntro() {
        if (introBox.visibility != View.VISIBLE) return
        introBox.visibility = View.GONE
        avatar.setActive(true)
    }

    private fun enableWifi() {
        try {
            @Suppress("DEPRECATION")
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            if (!wm.isWifiEnabled) wm.isWifiEnabled = true
        } catch (_: Throwable) { }
    }

    private fun online(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        @Suppress("DEPRECATION")
        return cm.activeNetworkInfo?.isConnected == true
    }


    private var playTries = 0
    private var openedSpotify = false

    /**
     * Dá play no Spotify e insiste até a música começar de verdade (até ~30 s):
     * 1) manda o "play" direto para o Spotify, que liga em segundo plano e toca a última música;
     * 2) quando a sessão do Spotify aparece, manda play por ela e confere se está tocando;
     * 3) se depois de 8 s o Spotify ainda não respondeu, abre o app e volta para a tela inicial.
     */
    private fun openSpotifyAndPlay() {
        playTries = 0
        openedSpotify = Apps.launchPackage(this, SPOTIFY)
        ui.postDelayed({ spotifyButton(KeyEvent.KEYCODE_MEDIA_PLAY) }, 1500)
        ui.postDelayed(playCheck, 2500)
    }

    /** confere a cada 1 s se a música começou; insiste no play até ~35 s */
    private val playCheck = object : Runnable {
        override fun run() {
            playTries++
            val sp = spotifySession()
            if (sp?.playbackState?.state == PlaybackState.STATE_PLAYING) { playDone(); return }
            if (sp != null) { if (playTries % 2 == 0) sp.transportControls.play() }
            else if (playTries % 4 == 0) spotifyButton(KeyEvent.KEYCODE_MEDIA_PLAY)
            if (playTries == 12 && sp == null) mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
            if (playTries >= 35) { playDone(); return }
            ui.postDelayed(this, 1000)
        }
    }

    /** música tocando: volta para a tela inicial e tira a tela preta */
    private fun playDone() {
        ui.removeCallbacks(playCheck)
        startupRunning = false
        introBox.visibility = View.GONE
        if (openedSpotify) {
            ui.postDelayed({
                startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NEW_TASK))
            }, 800)
        }
        avatar.setActive(true)
        connectMedia()
    }

    private fun spotifySession(): MediaController? = try {
        (getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager)
            .getActiveSessions(MediaListener.component(this))
            .firstOrNull { it.packageName == SPOTIFY }
    } catch (_: Throwable) { null }

    /** Botão de play enviado só para o Spotify (funciona mesmo com ele fechado). */
    private fun spotifyButton(code: Int) {
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            try {
                sendBroadcast(Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(SPOTIFY)
                    .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, code)))
            } catch (_: Throwable) { }
        }
    }

    // ---------------------------------------------------------------- dock

    private fun buildDock() {
        val dock = findViewById<LinearLayout>(R.id.dock)
        dock.removeAllViews()
        val red = getColor(R.color.red)
        for ((label, icon, target) in DOCK_FIXED) {
            addDockItem(dock, label) { iv ->
                // ícone original do app instalado; se não houver (ou for o Bluetooth), usa o ícone vermelho
                val original = if (target.startsWith("#")) null
                    else try { packageManager.getApplicationIcon(target) } catch (_: Throwable) { null }
                if (original != null) iv.setImageDrawable(original)
                else { iv.setImageResource(icon); iv.setColorFilter(red) }
            }.setOnClickListener {
                if (target == "#bluetooth") startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                else if (target == MAPS && packageManager.getLaunchIntentForPackage(MAPS) != null)
                    startActivity(Intent(this, PainelActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                else if (!Apps.launchPackage(this, target)) android.widget.Toast.makeText(this,
                    getString(R.string.not_installed, label), android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        val pinned = Apps.pinned(this)
        if (pinned.isNotEmpty()) {
            val all = Apps.list(this).associateBy { it.key }
            for (k in pinned) {
                val e = all[k] ?: continue
                addDockItem(dock, e.label) { iv -> iv.setImageDrawable(e.icon) }.setOnClickListener { Apps.launch(this, e) }
            }
        }
        addDockItem(dock, getString(R.string.all_apps)) { iv -> iv.setImageResource(R.drawable.ic_apps); iv.setColorFilter(red) }
            .setOnClickListener { startActivity(Intent(this, AppsActivity::class.java)) }
    }

    private fun addDockItem(dock: LinearLayout, label: String, setIcon: (ImageView) -> Unit): View {
        val v = layoutInflater.inflate(R.layout.dock_item, dock, false)
        setIcon(v.findViewById(R.id.icon))
        v.findViewById<TextView>(R.id.label).text = label
        dock.addView(v)
        return v
    }

    // ---------------------------------------------------------------- player

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        pickController(list ?: emptyList())
    }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val key = trackKey(metadata)
            if (key != null && lastTrack != null && key != lastTrack) {
                // o agente descobre o estilo e o bonequinho dança conforme ele
                Genre.classify(this@MainActivity, metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST),
                    metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)) { avatar.onTrackChanged(it) }
            }
            renderPlayer()
        }
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            val playing = state?.state == PlaybackState.STATE_PLAYING
            if (lastPlaying && state?.state == PlaybackState.STATE_PAUSED) { avatar.musicPlaying = false; avatar.onPaused() }
            renderPlayer()
        }
        override fun onSessionDestroyed() { controller = null; renderPlayer() }
    }

    private fun connectMedia() {
        if (!MediaListener.isAllowed(this)) {
            controller = null
            tag.text = getString(R.string.spotify_idle)
            title.text = getString(R.string.allow_access)
            artist.text = getString(R.string.allow_access_sub)
            return
        }
        try {
            val sm = sessions ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager).also {
                it.addOnActiveSessionsChangedListener(sessionsListener, MediaListener.component(this))
                sessions = it
            }
            pickController(sm.getActiveSessions(MediaListener.component(this)))
        } catch (_: SecurityException) {
            controller = null
        }
        renderPlayer()
    }

    private fun pickController(list: List<MediaController>) {
        val best = list.firstOrNull { it.packageName == SPOTIFY } ?: list.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = best
            best?.registerCallback(callback, ui)
        }
        renderPlayer()
    }

    private fun renderPlayer() {
        if (!MediaListener.isAllowed(this)) return
        val c = controller
        val md = c?.metadata
        val playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING
        if (md == null) {
            tag.text = getString(R.string.spotify_idle)
            title.text = getString(R.string.tap_to_open)
            artist.text = ""
            showDisc()
            progress.progress = 0
        } else {
            tag.text = (if (playing) getString(R.string.spotify_now) else "Spotify · pausado") +
                (if (genreKey == trackKey(md) && genre.isNotEmpty()) " · $genre" else "")
            val k = trackKey(md)
            if (k != null && k != genreKey) {
                genreKey = k; genre = ""
                Genre.classify(this, md.getString(MediaMetadata.METADATA_KEY_ARTIST), md.getString(MediaMetadata.METADATA_KEY_TITLE)) {
                    if (genreKey == k) { genre = it; renderPlayer() }
                }
            }
            title.text = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: ""
            artist.text = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
            val bmp: Bitmap? = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            if (bmp != null) {
                art.imageTintList = null; art.setImageBitmap(bmp); art.setPadding(0, 0, 0, 0)
            } else showDisc()
        }
        playPause.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        updateProgress()
        lastTrack = trackKey(md)
        lastPlaying = playing
        avatar.onPlayingChanged(playing)
    }

    private fun trackKey(md: MediaMetadata?): String? {
        md ?: return null
        val t = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return null
        return t + "|" + (md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "")
    }

    // ---------------------------------------------------------------- avatar

    private fun avatarTestMenu() {
        val ids = Avatar.CLIPS.keys.toList()
        android.app.AlertDialog.Builder(this)
            .setTitle("Testar o avatar")
            .setItems(ids.map { Avatar.NAMES[it] ?: it }.toTypedArray()) { _, i ->
                ui.postDelayed({ avatar.play(ids[i], force = true) }, 400)
            }
            .setNegativeButton("Fechar", null)
            .show()
    }

    /** Pede uma única vez a localização, usada só para saber quando o carro parou. */
    private fun askLocationOnce() {
        if (avatar.hasLocation()) return
        val prefs = getSharedPreferences("launcher", Context.MODE_PRIVATE)
        if (prefs.getBoolean("locationAsked", false)) return
        prefs.edit().putBoolean("locationAsked", true).apply()
        requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 7)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7 && SpeedMonitor.hasPermission(this)) {
            SpeedMonitor.add(this, speedListener)
            SpeedMonitor.restart()
        }
    }

    private fun showDisc() {
        art.imageTintList = ColorStateList.valueOf(0xFF777777.toInt())
        art.setImageResource(R.drawable.ic_disc)
        art.setPadding(56, 56, 56, 56)
    }

    private fun updateProgress() {
        val c = controller ?: return
        val st = c.playbackState ?: return
        val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        if (dur <= 0) { progress.progress = 0; return }
        var pos = st.position
        if (st.state == PlaybackState.STATE_PLAYING) {
            pos += ((SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        }
        progress.progress = ((pos.coerceIn(0, dur) * 1000) / dur).toInt()
    }

    private val ticker = object : Runnable {
        override fun run() { updateProgress(); ui.postDelayed(this, 1000) }
    }

    private fun togglePlay() {
        val c = controller
        if (c == null) {
            // nada tocando: abre o Spotify e manda play
            if (Apps.launchPackage(this, SPOTIFY)) ui.postDelayed({ mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY) }, 4000)
            return
        }
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    private fun mediaKey(code: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** Se o app fechou por erro da última vez, mostra o erro na tela para o usuário fotografar. */
    private fun showLastCrash() {
        val prefs = getSharedPreferences("launcher", Context.MODE_PRIVATE)
        val crash = prefs.getString("lastCrash", null) ?: return
        prefs.edit().remove("lastCrash").apply()
        val tv = TextView(this).apply {
            text = crash; textSize = 11f; setTextIsSelectable(true); setPadding(24, 16, 24, 16)
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("O launcher fechou por um erro - tire uma foto desta tela")
            .setView(android.widget.ScrollView(this).apply { addView(tv) })
            .setPositiveButton("OK", null)
            .show()
    }

    /** Pede uma vez a permissão "Sobrepor a outros apps", que deixa o launcher abrir sozinho ao ligar. */
    private fun askOverlayOnce() {
        if (Settings.canDrawOverlays(this)) return
        val prefs = getSharedPreferences("launcher", Context.MODE_PRIVATE)
        if (prefs.getBoolean("overlayAsked", false)) return
        prefs.edit().putBoolean("overlayAsked", true).apply()
        android.app.AlertDialog.Builder(this)
            .setTitle("Abrir sozinho ao ligar")
            .setMessage("Para a tela Identidade Off Road abrir sempre que a central ligar, ative \"Permitir sobreposição a outros apps\" na próxima tela.")
            .setPositiveButton("Ativar") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } catch (_: Throwable) { }
            }
            .setNegativeButton("Agora não", null)
            .show()
    }

    private fun openListenerSettings() {
        try { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
        catch (_: Throwable) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    override fun onDestroy() {
        controller?.unregisterCallback(callback)
        sessions?.removeOnActiveSessionsChangedListener(sessionsListener)
        ui.removeCallbacksAndMessages(null)
        logoSpin?.cancel()
        avatar.setActive(false)
        super.onDestroy()
    }
}
