package com.mibiblioteca.tv

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MediaFile(
    val path: String,
    val kind: String,            // "movie" o "tv"
    val pTitle: String,
    val year: Int?,
    val season: Int?,
    val episode: Int?,
    val groupKey: String,
    var epName: String? = null,
    var epOverview: String? = null,
)

class Group(
    val key: String,
    val kind: String,
    val pTitle: String,
    val pYear: Int?,
    var tmdbId: Int? = null,
    var title: String? = null,
    var overview: String? = null,
    var poster: String? = null,
    var year: String? = null,
    var manual: Boolean = false,
)

fun JSONObject.str(k: String): String? = if (isNull(k)) null else getString(k)
fun JSONObject.int(k: String): Int? = if (isNull(k)) null else getInt(k)

fun norm(s: String): String {
    val n = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("[^a-z0-9]"), "")
    return if (n.isEmpty()) s.lowercase() else n
}

object Repo {
    val files = ArrayList<MediaFile>()
    val groups = LinkedHashMap<String, Group>()
    val folders = mutableStateListOf<String>()
    var tick by mutableIntStateOf(0)
    var status by mutableStateOf("")
    var busy by mutableStateOf(false)
    var apiKey by mutableStateOf("")

    private var ready = false
    private lateinit var prefs: SharedPreferences
    private lateinit var db: File

    fun init(ctx: Context) {
        if (ready) return
        ready = true
        prefs = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
        db = File(ctx.filesDir, "library.json")
        apiKey = prefs.getString("key", "") ?: ""
        val arr = JSONArray(prefs.getString("folders", "[]"))
        for (i in 0 until arr.length()) folders.add(arr.getString(i))
        load()
    }

    fun setKey(k: String) { apiKey = k; prefs.edit().putString("key", k).apply() }
    fun addFolder(p: String) { if (p !in folders) { folders.add(p); saveFolders() } }
    fun removeFolder(p: String) { folders.remove(p); saveFolders() }
    private fun saveFolders() {
        prefs.edit().putString("folders", JSONArray(folders.toList()).toString()).apply()
    }

    private fun load() {
        try {
            if (!db.exists()) return
            val o = JSONObject(db.readText())
            val fa = o.getJSONArray("files")
            for (i in 0 until fa.length()) {
                val j = fa.getJSONObject(i)
                files.add(MediaFile(j.getString("path"), j.getString("kind"), j.getString("pTitle"),
                    j.int("year"), j.int("season"), j.int("episode"), j.getString("groupKey"),
                    j.str("epName"), j.str("epOverview")))
            }
            val ga = o.getJSONArray("groups")
            for (i in 0 until ga.length()) {
                val j = ga.getJSONObject(i)
                groups[j.getString("key")] = Group(j.getString("key"), j.getString("kind"),
                    j.getString("pTitle"), j.int("pYear"), j.int("tmdbId"), j.str("title"),
                    j.str("overview"), j.str("poster"), j.str("year"), j.optBoolean("manual"))
            }
        } catch (e: Exception) {
        }
    }

    fun save() {
        try {
            val fa = JSONArray()
            for (f in files) fa.put(JSONObject().apply {
                put("path", f.path); put("kind", f.kind); put("pTitle", f.pTitle)
                put("year", f.year); put("season", f.season); put("episode", f.episode)
                put("groupKey", f.groupKey); put("epName", f.epName); put("epOverview", f.epOverview)
            })
            val ga = JSONArray()
            for (g in groups.values) ga.put(JSONObject().apply {
                put("key", g.key); put("kind", g.kind); put("pTitle", g.pTitle); put("pYear", g.pYear)
                put("tmdbId", g.tmdbId); put("title", g.title); put("overview", g.overview)
                put("poster", g.poster); put("year", g.year); put("manual", g.manual)
            })
            db.writeText(JSONObject().put("files", fa).put("groups", ga).toString())
        } catch (e: Exception) {
        }
    }

    private fun applyHit(g: Group, h: Tmdb.Hit) {
        g.tmdbId = h.id; g.title = h.title; g.overview = h.overview
        g.poster = h.poster; g.year = h.year
    }

    suspend fun refresh() {
        if (busy) return
        busy = true
        try {
            status = "Buscando vídeos…"
            val found = withContext(Dispatchers.IO) { Scanner.scan(folders.toList()) }
            merge(found)
            tick++
            identifyAll()
            status = "Listo: ${files.size} vídeos"
        } finally {
            busy = false
        }
    }

    private fun merge(found: List<MediaFile>) {
        val old = files.associateBy { it.path }
        files.clear()
        for (f in found) {
            old[f.path]?.let { f.epName = it.epName; f.epOverview = it.epOverview }
            files.add(f)
        }
        val used = files.map { it.groupKey }.toSet()
        groups.keys.retainAll(used)
        for (f in files) if (f.groupKey !in groups) {
            groups[f.groupKey] = Group(f.groupKey, f.kind, f.pTitle, f.year)
        }
        save()
    }

    private suspend fun identifyAll() {
        if (apiKey.isBlank()) { status = "Falta la clave de TMDB (Ajustes)"; return }
        val pending = groups.values.filter { it.tmdbId == null && !it.manual }
        var n = 0
        for (g in pending) {
            n++
            status = "Identificando $n/${pending.size}: ${g.pTitle}"
            val hit = withContext(Dispatchers.IO) { Tmdb.resolve(apiKey, g.kind, g.pTitle, g.pYear) }
            if (hit != null) applyHit(g, hit)
            tick++
            if (n % 25 == 0) save()
        }
        for (g in groups.values.filter { it.kind == "tv" && it.tmdbId != null }) {
            status = "Episodios: ${g.title ?: g.pTitle}"
            fillEpisodes(g)
        }
        save()
        tick++
    }

    private suspend fun fillEpisodes(g: Group) {
        val id = g.tmdbId ?: return
        val fs = files.filter { it.groupKey == g.key && it.season != null }
        val seasons = fs.filter { it.epName == null }.mapNotNull { it.season }.distinct()
        for (s in seasons) {
            val eps = withContext(Dispatchers.IO) { Tmdb.season(apiKey, id, s) }
            for (f in fs) {
                if (f.season != s) continue
                val e = f.episode ?: continue
                eps[e]?.let { f.epName = it.first; f.epOverview = it.second }
            }
        }
        tick++
    }

    suspend fun fix(g: Group, hit: Tmdb.Hit) {
        val h = withContext(Dispatchers.IO) { Tmdb.withOverview(apiKey, g.kind, hit) }
        applyHit(g, h)
        g.manual = true
        files.filter { it.groupKey == g.key }.forEach { it.epName = null; it.epOverview = null }
        save(); tick++
        if (g.kind == "tv") { fillEpisodes(g); save() }
    }
}
