package com.fieldnote.music.data.source

import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.LocalDate

/** A session fingerprint isolates accounts offline, without persisting the login cookie. */
internal fun ncmSessionKey(cookie: String?): String? {
    val token = ncmSessionToken(cookie) ?: return null
    return MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
        .joinToString("") { "%02x".format(it) }
}

/** One replaceable snapshot in noBackupFilesDir, separate from user-managed Room playlists. */
internal class NcmDailyCache(private val directory: File) {
    private val file = File(directory, "ncm-daily.json")

    @Serializable
    private data class Snapshot(val session: String, val day: String, val tracks: List<Track>)

    fun read(session: String, day: LocalDate): List<Track>? {
        if (!file.isFile) return null
        val snapshot = try {
            Json.decodeFromString<Snapshot>(file.readText())
        } catch (_: IOException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (snapshot.session != session || snapshot.day != day.toString()) return null
        return snapshot.tracks.takeIf { tracks ->
            tracks.isNotEmpty() && tracks.all { it.source == SourceType.NCM && it.sourceId.isNotBlank() }
        }
    }

    fun write(session: String, day: LocalDate, tracks: List<Track>) {
        require(tracks.isNotEmpty() && tracks.all { it.source == SourceType.NCM && it.sourceId.isNotBlank() })
        val temporary = File.createTempFile("ncm-daily-", ".tmp", directory)
        try {
            temporary.writeText(Json.encodeToString(Snapshot(session, day.toString(), tracks)))
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temporary.delete()
        }
    }
}
