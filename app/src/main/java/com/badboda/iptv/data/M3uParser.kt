package com.badboda.iptv.data

import java.io.BufferedReader

/** Streaming M3U / M3U8 (extended) parser. Handles big playlists line by line. */
object M3uParser {

    private val attrRegex = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
    private val movieExtensions = listOf(".mp4", ".mkv", ".avi", ".mov", ".webm")

    fun parse(reader: BufferedReader): List<Item> = parseWithGuide(reader).first

    /**
     * The items, and the programme guide address from the header
     * (`#EXTM3U url-tvg="…"` or `x-tvg-url="…"`; the first one when several are listed).
     */
    fun parseWithGuide(reader: BufferedReader): Pair<List<Item>, String?> {
        val out = ArrayList<Item>()
        var guide: String? = null
        var epgId: String? = null
        var name: String? = null
        var logo: String? = null
        var group: String? = null
        var extGroup: String? = null
        var number: Int? = null
        var index = 0

        for (raw in reader.lineSequence()) {
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty()) continue

            if (line.startsWith("#EXTM3U", ignoreCase = true)) {
                val attrs = attrRegex.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                guide = (attrs["x-tvg-url"] ?: attrs["url-tvg"] ?: attrs["tvg-url"])
                    ?.split(',', ' ')?.map { it.trim() }?.firstOrNull { it.startsWith("http") }
            } else if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val attrs = HashMap<String, String>()
                attrRegex.findAll(line).forEach { attrs[it.groupValues[1].lowercase()] = it.groupValues[2] }
                logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
                group = attrs["group-title"]?.takeIf { it.isNotBlank() }
                number = attrs["tvg-chno"]?.toIntOrNull()
                name = displayName(line) ?: attrs["tvg-name"]
                epgId = attrs["tvg-id"]?.trim()?.takeIf { it.isNotEmpty() } ?: attrs["tvg-name"]?.trim()?.takeIf { it.isNotEmpty() }
            } else if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                extGroup = line.substringAfter(':').trim().ifBlank { null }
            } else if (!line.startsWith("#")) {
                val title = name ?: line.substringAfterLast('/').substringBefore('?')
                out += Item(
                    id = "m3u_${index++}",
                    name = title,
                    logo = logo,
                    group = group ?: extGroup ?: "",
                    url = line,
                    kind = kindOf(line),
                    number = number,
                    epgId = if (kindOf(line) == ContentKind.LIVE) epgId ?: title else null,
                )
                name = null; logo = null; group = null; extGroup = null; number = null; epgId = null
            }
        }
        return out to guide
    }

    /** The title is whatever follows the first comma that is not inside quotes. */
    private fun displayName(line: String): String? {
        var inQuotes = false
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') inQuotes = !inQuotes
            else if (c == ',' && !inQuotes) return line.substring(i + 1).trim().ifBlank { null }
        }
        return null
    }

    private fun kindOf(url: String): ContentKind {
        val lower = url.lowercase().substringBefore('?')
        return when {
            "/series/" in lower -> ContentKind.SERIES
            "/movie/" in lower -> ContentKind.MOVIE
            movieExtensions.any { lower.endsWith(it) } -> ContentKind.MOVIE
            else -> ContentKind.LIVE
        }
    }
}
