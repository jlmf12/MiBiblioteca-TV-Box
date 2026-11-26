package com.mibiblioteca.tv

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object Tmdb {
    class Hit(
        val id: Int,
        val title: String,
        val original: String,
        val year: String?,
        val overview: String,
        val poster: String?,
    )

    private fun call(key: String, path: String, params: Map<String, String>): JSONObject? {
        return try {
            val q = params.entries.joinToString("&") { it.key + "=" + URLEncoder.encode(it.value, "UTF-8") }
            val bearer = key.length > 40
            val url = URL("https://api.themoviedb.org/3/$path?" + (if (bearer) "" else "api_key=$key&") + q)
            val c = url.openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 15000
            if (bearer) c.setRequestProperty("Authorization", "Bearer $key")
            if (c.responseCode != 200) null
            else JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            null
        }
    }

    private fun toHit(o: JSONObject, kind: String): Hit {
        val tv = kind == "tv"
        val date = o.str(if (tv) "first_air_date" else "release_date") ?: ""
        return Hit(
            o.getInt("id"),
            o.str(if (tv) "name" else "title") ?: "",
            o.str(if (tv) "original_name" else "original_title") ?: "",
            date.take(4).ifBlank { null },
            o.str("overview") ?: "",
            o.str("poster_path"),
        )
    }

    fun search(key: String, kind: String, query: String, year: Int?): List<Hit> {
        val tv = kind == "tv"
        val p = mutableMapOf("query" to query, "language" to "es-ES", "include_adult" to "false")
        if (year != null) p[if (tv) "first_air_date_year" else "year"] = year.toString()
        val arr = call(key, if (tv) "search/tv" else "search/movie", p)?.optJSONArray("results")
            ?: return emptyList()
        val out = ArrayList<Hit>()
        for (i in 0 until arr.length()) out.add(toHit(arr.getJSONObject(i), kind))
        return out
    }

    fun withOverview(key: String, kind: String, h: Hit): Hit {
        if (h.overview.isNotBlank()) return h
        val j = call(key, (if (kind == "tv") "tv/" else "movie/") + h.id, mapOf("language" to "en-US"))
            ?: return h
        return Hit(h.id, h.title, h.original, h.year, j.str("overview") ?: "", h.poster)
    }

    fun resolve(key: String, kind: String, title: String, year: Int?): Hit? {
        var hits = search(key, kind, title, year)
        if (hits.isEmpty() && year != null) hits = search(key, kind, "$title $year", null)
        if (hits.isEmpty() && year != null) hits = search(key, kind, title, null)
        if (hits.isEmpty()) return null
        val n = norm(title)
        val best = hits.firstOrNull { norm(it.title) == n || norm(it.original) == n } ?: hits.first()
        return withOverview(key, kind, best)
    }

    fun season(key: String, id: Int, season: Int): Map<Int, Pair<String, String>> {
        val path = "tv/$id/season/$season"
        val es = call(key, path, mapOf("language" to "es-ES"))?.optJSONArray("episodes")
            ?: return emptyMap()
        var en: JSONArray? = null
        val out = HashMap<Int, Pair<String, String>>()
        for (i in 0 until es.length()) {
            val e = es.getJSONObject(i)
            val num = e.optInt("episode_number")
            var name = e.str("name") ?: ""
            var ov = e.str("overview") ?: ""
            if (ov.isBlank()) {
                if (en == null) en = call(key, path, mapOf("language" to "en-US"))?.optJSONArray("episodes") ?: JSONArray()
                val arr = en!!
                for (k in 0 until arr.length()) {
                    val x = arr.getJSONObject(k)
                    if (x.optInt("episode_number") == num) { ov = x.str("overview") ?: ""; break }
                }
            }
            if (name.isBlank()) name = "Episodio $num"
            out[num] = name to ov
        }
        return out
    }
}
