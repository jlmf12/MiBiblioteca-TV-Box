package com.mibiblioteca.tv

import java.io.File

object Scanner {
    private val EXT = setOf(
        "mkv", "mp4", "avi", "mov", "wmv", "flv", "mpg", "mpeg", "m2ts", "mts", "ts", "webm",
        "m4v", "vob", "3gp", "divx", "rmvb", "ogm", "ogv", "iso", "asf", "m2v"
    )
    private val SE = Regex("(?i)(?<![a-z0-9])s(\\d{1,2})[ ._-]?e(\\d{1,3})(?![0-9])")
    private val NX = Regex("(?i)(?<![a-z0-9])(\\d{1,2})x(\\d{2,3})(?![0-9a-z])")
    private val SEASON_DIR = Regex("(?i)^(temporada|season|saison|temp|t|s)[ ._-]*(\\d{1,2})$")
    private val LEAD_EP = Regex("^(?:e|ep|cap|capitulo|cap[ií]tulo)?[ ._-]*(\\d{1,3})(?![0-9])")
    private val YEAR = Regex("^(19\\d{2}|20\\d{2})$")
    private val JUNK = Regex(
        "^(1080p|1080i|720p|480p|576p|2160p|4k|uhd|bluray|blu-ray|brrip|bdrip|webrip|web-dl|webdl|" +
        "hdrip|dvdrip|hdtv|x264|x265|h264|h265|hevc|avc|xvid|remux|hdr|hdr10|castellano|latino|" +
        "spanish|espanol|ingles|english|vose|ac3|dts|aac|eac3|atmos|10bit|extended|unrated|" +
        "proper|repack|amzn|dsnp|dvdscr|screener|hd|fullhd|bluray1080p)$"
    )

    fun scan(roots: List<String>): List<MediaFile> {
        val res = ArrayList<MediaFile>()
        for (r in roots) {
            File(r).walkTopDown().onEnter { d ->
                val n = d.name
                !(n.startsWith(".") || n.startsWith("@") || n.startsWith("$") ||
                    n == "System Volume Information" || n == "LOST.DIR")
            }.forEach { f ->
                if (f.isFile && f.extension.lowercase() in EXT) {
                    if (f.name.contains("sample", true) && f.length() < 150_000_000L) return@forEach
                    res.add(toMedia(f))
                }
            }
        }
        return res.distinctBy { it.path }
    }

    private fun clean(raw: String): Pair<String, Int?> {
        var s = raw.replace('.', ' ').replace('_', ' ')
        s = s.replace(Regex("[\\(\\[](\\d{4})[\\)\\]]"), " $1 ")
        s = s.replace(Regex("\\[[^\\]]*\\]"), " ").replace(Regex("\\([^)]*\\)"), " ")
        var tokens = s.split(Regex("\\s+")).filter { it.isNotBlank() }
        val cut = tokens.indices.firstOrNull { it > 0 && JUNK.matches(tokens[it].lowercase()) }
        if (cut != null) tokens = tokens.subList(0, cut)
        val yi = tokens.indices.lastOrNull { it > 0 && YEAR.matches(tokens[it]) }
        var year: Int? = null
        if (yi != null) { year = tokens[yi].toInt(); tokens = tokens.subList(0, yi) }
        return tokens.joinToString(" ").trim(' ', '-') to year
    }

    private fun toMedia(f: File): MediaFile {
        val base = f.nameWithoutExtension.replace('.', ' ').replace('_', ' ')
        val parent = f.parentFile?.name ?: ""
        val grand = f.parentFile?.parentFile?.name ?: ""
        var season: Int? = null
        var episode: Int? = null
        var idx = -1

        val m = SE.find(base) ?: NX.find(base)
        if (m != null) {
            season = m.groupValues[1].toInt(); episode = m.groupValues[2].toInt(); idx = m.range.first
        } else {
            val sd = SEASON_DIR.find(parent.trim())
            val lm = LEAD_EP.find(base.trim())
            if (sd != null && lm != null) {
                season = sd.groupValues[2].toInt(); episode = lm.groupValues[1].toInt(); idx = 0
            }
        }

        if (season != null && episode != null) {
            var (title, year) = clean(if (idx > 0) base.substring(0, idx) else "")
            if (title.isBlank()) {
                val src = if (SEASON_DIR.matches(parent.trim())) grand else parent
                val c = clean(src)
                title = c.first; year = year ?: c.second
            }
            if (title.isBlank()) title = parent
            return MediaFile(f.absolutePath, "tv", title, year, season, episode, "tv:" + norm(title))
        }
        var (title, year) = clean(base)
        if (title.isBlank()) { val c = clean(parent); title = c.first; year = year ?: c.second }
        if (title.isBlank()) title = f.nameWithoutExtension
        return MediaFile(f.absolutePath, "movie", title, year, null, null, "movie:" + f.absolutePath)
    }
}
