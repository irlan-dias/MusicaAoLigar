package br.com.identidadeoffroad.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Velocidade (GPS da central) e limite da via (mapa aberto OpenStreetMap, pela internet).
 * Liga o GPS só enquanto alguém está ouvindo (tela inicial ou painel do mapa).
 */
object SpeedMonitor {
    /** velocidade em km/h (null = sem GPS) e limite da via em km/h (null = desconhecido) */
    fun interface Listener { fun onSpeed(kmh: Int?, limit: Int?, loc: Location?) }

    private val listeners = LinkedHashSet<Listener>()
    private val ui = Handler(Looper.getMainLooper())
    private val pool = Executors.newSingleThreadExecutor()
    private var app: Context? = null
    private var running = false

    var kmh: Int? = null; private set
    var limit: Int? = null; private set
    private var last: Location? = null

    private var qLat = 0.0
    private var qLon = 0.0
    private var qAt = 0L
    private var busy = false

    fun hasPermission(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun add(c: Context, l: Listener) {
        app = c.applicationContext
        listeners.add(l)
        l.onSpeed(kmh, limit, last)
        start()
    }

    fun remove(l: Listener) {
        listeners.remove(l)
        if (listeners.isEmpty()) stop()
    }

    /** chamado quando a permissão de localização acaba de ser dada */
    fun restart() { stop(); if (listeners.isNotEmpty()) start() }

    private val gps = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            last = l
            val v = if (l.hasSpeed()) (l.speed * 3.6f).roundToInt() else 0
            kmh = if (v < 3) 0 else v
            lookupLimit(l)
            notifyListeners()
        }
        @Deprecated("API antiga") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) { kmh = null; notifyListeners() }
    }

    private fun notifyListeners() { for (l in listeners.toList()) l.onSpeed(kmh, limit, last) }

    @SuppressLint("MissingPermission")
    private fun start() {
        val c = app ?: return
        if (running || !hasPermission(c)) return
        try {
            val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, gps, Looper.getMainLooper())
            running = true
        } catch (_: Throwable) { }
    }

    private fun stop() {
        if (!running) return
        try { (app?.getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(gps) } catch (_: Throwable) { }
        running = false
    }

    // ------------------------------------------------------------ limite da via

    private fun lookupLimit(l: Location) {
        val d = FloatArray(1)
        Location.distanceBetween(qLat, qLon, l.latitude, l.longitude, d)
        val now = SystemClock.elapsedRealtime()
        if (busy) return
        if (qAt != 0L && d[0] < 120f && now - qAt < 30_000) return // só consulta de novo depois de andar ou de 30 s
        busy = true; qLat = l.latitude; qLon = l.longitude; qAt = now
        val lat = l.latitude; val lon = l.longitude
        pool.execute {
            var ok = false; var v: Int? = null
            try { v = query(lat, lon); ok = true } catch (_: Throwable) { }
            ui.post {
                busy = false
                if (ok) { limit = v; notifyListeners() } // sem internet: mantém o último limite conhecido
            }
        }
    }

    private fun query(lat: Double, lon: Double): Int? {
        val q = String.format(Locale.US, "[out:json][timeout:6];way(around:25,%.6f,%.6f)[highway][maxspeed];out tags 3;", lat, lon)
        val con = URL("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(q, "UTF-8"))
            .openConnection() as HttpURLConnection
        con.connectTimeout = 6000; con.readTimeout = 8000
        try {
            if (con.responseCode != 200) throw IllegalStateException("http ${con.responseCode}")
            val arr = JSONObject(con.inputStream.bufferedReader().readText()).optJSONArray("elements") ?: return null
            for (i in 0 until arr.length()) {
                val raw = arr.getJSONObject(i).optJSONObject("tags")?.optString("maxspeed") ?: continue
                val n = Regex("(\\d+)").find(raw)?.value?.toIntOrNull() ?: continue
                return if (raw.contains("mph")) (n * 1.609).roundToInt() else n
            }
            return null
        } finally { con.disconnect() }
    }
}
