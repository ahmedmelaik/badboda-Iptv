package com.badboda.iptv.data

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Compact binary file for a playlist's library. Big subscriptions (tens of thousands of titles)
 * load in a fraction of the time JSON took, and category names are stored once each.
 */
object LibraryCache {
    private const val MAGIC = 0x42444C31 // "BDL1"
    private const val VERSION = 2 // 2: guide ids and address

    fun write(file: File, lib: Library) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        DataOutputStream(BufferedOutputStream(tmp.outputStream(), 1 shl 16)).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(VERSION)
            out.writeStr(lib.sourceId)
            out.writeLong(lib.updatedAt)
            // Shared table of category names.
            val groups = (lib.live + lib.movies + lib.series).asSequence().map { it.group }.distinct().toList()
            val groupIndex = HashMap<String, Int>(groups.size * 2)
            out.writeInt(groups.size)
            groups.forEachIndexed { i, g -> groupIndex[g] = i; out.writeStr(g) }
            for (list in listOf(lib.live, lib.movies, lib.series)) {
                out.writeInt(list.size)
                for (it in list) {
                    out.writeStr(it.id)
                    out.writeStr(it.name)
                    out.writeNullable(it.logo)
                    out.writeInt(groupIndex[it.group] ?: 0)
                    out.writeStr(it.url)
                    out.writeByte(it.kind.ordinal)
                    out.writeNullable(it.seriesId)
                    out.writeInt(it.number ?: -1)
                    out.writeLong(it.added)
                    out.writeNullable(it.epgId)
                }
            }
            out.writeNullable(lib.epgUrl)
        }
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    fun read(file: File): Library? {
        if (!file.exists()) return null
        return runCatching {
            DataInputStream(BufferedInputStream(file.inputStream(), 1 shl 16)).use { input ->
                if (input.readInt() != MAGIC || input.readInt() != VERSION) return null
                val sourceId = input.readStr()
                val updatedAt = input.readLong()
                val groups = Array(input.readInt()) { input.readStr() }
                val kinds = ContentKind.entries
                fun readList(): List<Item> {
                    val n = input.readInt()
                    val list = ArrayList<Item>(n)
                    repeat(n) {
                        list += Item(
                            id = input.readStr(),
                            name = input.readStr(),
                            logo = input.readNullable(),
                            group = groups.getOrElse(input.readInt()) { "" },
                            url = input.readStr(),
                            kind = kinds[input.readByte().toInt()],
                            seriesId = input.readNullable(),
                            number = input.readInt().takeIf { it >= 0 },
                            added = input.readLong(),
                            epgId = input.readNullable(),
                        )
                    }
                    return list
                }
                val live = readList()
                val movies = readList()
                val series = readList()
                Library(sourceId, updatedAt, live, movies, series, epgUrl = input.readNullable())
            }
        }.getOrNull()
    }

    private fun DataOutputStream.writeStr(s: String) {
        val bytes = s.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataOutputStream.writeNullable(s: String?) {
        writeBoolean(s != null)
        if (s != null) writeStr(s)
    }

    private fun DataInputStream.readStr(): String {
        val n = readInt()
        val bytes = ByteArray(n)
        readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun DataInputStream.readNullable(): String? = if (readBoolean()) readStr() else null
}
