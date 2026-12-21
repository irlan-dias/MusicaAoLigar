package br.com.identidadeoffroad.launcher

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.Executors

/**
 * O "agente" que descobre o estilo da música que está tocando.
 * 1) Procura no catálogo público da Apple (iTunes, gratuito e sem cadastro) o gênero da música.
 * 2) Guarda o resultado por artista, então depois funciona sem internet para quem já tocou.
 * 3) Sem internet e artista novo: "desconhecido" (o bonequinho faz um gesto neutro).
 */
object Genre {
    const val ROCK = "Rock"
    const val METAL = "Metal"
    const val PROG = "Rock Progressivo"
    const val MPB = "MPB"
    const val REGGAE = "Reggae"
    const val SERTANEJO = "Sertanejo"
    const val FUNK = "Funk"
    const val ELETRONICA = "Eletrônica"
    const val RAP = "Rap"
    const val GOSPEL = "Gospel"
    const val PAGODE = "Pagode/Samba"
    const val POP = "Pop"
    const val DESCONHECIDO = ""

    private val pool = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())

    fun classify(c: Context, artist: String?, title: String?, done: (String) -> Unit) {
        val a = norm(artist ?: "")
        val prefs = c.getSharedPreferences("generos", Context.MODE_PRIVATE)
        val cached = if (a.isNotEmpty()) prefs.getString(a, null) else null
        if (cached != null) { done(cached); return }
        pool.execute {
            var g = DESCONHECIDO
            try {
                val raw = lookup("${artist ?: ""} ${title ?: ""}".trim()) ?: if (a.isNotEmpty()) lookup(artist!!) else null
                if (raw != null) g = map(raw)
            } catch (_: Throwable) { }
            if (g != DESCONHECIDO && a.isNotEmpty()) prefs.edit().putString(a, g).apply()
            ui.post { done(g) }
        }
    }

    /** gênero como a Apple escreve (ex.: "Rock", "Sertanejo", "Hip-Hop/Rap") */
    private fun lookup(term: String): String? {
        if (term.isBlank()) return null
        val url = URL("https://itunes.apple.com/search?country=BR&entity=song&limit=3&term=" +
                URLEncoder.encode(term, "UTF-8"))
        val con = url.openConnection() as HttpURLConnection
        con.connectTimeout = 4000; con.readTimeout = 4000
        try {
            if (con.responseCode != 200) return null
            val body = con.inputStream.bufferedReader().readText()
            val res = JSONObject(body).optJSONArray("results") ?: return null
            for (i in 0 until res.length()) {
                val g = res.getJSONObject(i).optString("primaryGenreName")
                if (g.isNotBlank()) return g
            }
            return null
        } finally { con.disconnect() }
    }

    fun map(raw: String): String {
        val g = norm(raw)
        fun has(vararg w: String) = w.any { g.contains(it) }
        return when {
            has("gospel", "crist", "christian", "religi", "worship", "louvor") -> GOSPEL
            has("sertanej", "country", "forro", "piseiro", "arrocha", "vaneira", "modao") -> SERTANEJO
            has("prog", "art rock", "progressiv") -> PROG
            has("metal", "thrash", "death", "doom", "grindcore", "metalcore") -> METAL
            has("reggae", "ska", "dub", "dancehall") -> REGGAE
            has("mpb", "bossa", "musica popular brasileira") -> MPB
            has("rock", "punk", "grunge", "hard", "alternativ", "indie") -> ROCK
            has("funk carioca", "brazilian funk", "funk brasileiro", "baile", "brega funk") -> FUNK
            has("hip-hop", "hip hop", "rap", "trap") -> RAP
            has("electr", "eletr", "dance", "house", "techno", "trance", "edm") -> ELETRONICA
            has("pagode", "samba") -> PAGODE
            has("funk") -> FUNK
            has("pop", "axe", "latin", "r&b", "soul", "brasileir", "brazil") -> POP
            else -> POP
        }
    }

    private fun norm(s: String) = Normalizer.normalize(s.lowercase().trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
}
