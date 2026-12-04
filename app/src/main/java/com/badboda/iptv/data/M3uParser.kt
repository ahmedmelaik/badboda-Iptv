package com.badboda.iptv.data

import java.io.BufferedReader

/** Streaming M3U / M3U8 (extended) parser. Handles big playlists line by line. */
object M3uParser {

    private val attrRegex = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")
    private val movieExtensions = listOf(".mp4", ".mkv", ".avi", ".mov", ".webm")

    fun parse(reader: BufferedReader): List<Item> {
        val out = ArrayList<Item>()
        var name: String? = null
        var logo: String? = null
        var group: String? = null
        var extGroup: String? = null
        var number: Int? = null
        var index = 0

        for (raw in reader.lineSequence()) {
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty()) continue

            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val attrs = HashMap<String, String>()
                attrRegex.findAll(line).forEach { attrs[it.groupValues[1].lowercase()] = it.groupValues[2] }
                logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
                group = attrs["group-title"]?.takeIf { it.isNotBlank() }
                number = attrs["tvg-chno"]?.toIntOrNull()
                name = displayName(line) ?: attrs["tvg-name"]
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
                )
                name = null; logo = null; group = null; extGroup = null; number = null
            }
        }
        return out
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
