package com.fieldnote.music.update

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI

private const val REPOSITORY = "Opendhuh/fieldnote-music"
private const val PAGE_SIZE = 100
private val versionTag = Regex("""v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)""")

private data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version) = compareValuesBy(this, other, Version::major, Version::minor, Version::patch)
}

private fun parseTag(tag: String): Version? {
    val parts = versionTag.matchEntire(tag)?.groupValues ?: return null
    return Version(
        parts[1].toIntOrNull() ?: return null,
        parts[2].toIntOrNull() ?: return null,
        parts[3].toIntOrNull() ?: return null
    )
}

private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.androidApk(tag: String, notes: String): ReleaseInfo? {
    val name = text("name")
    if (!name.endsWith(".apk", ignoreCase = true) || '/' in name || '\\' in name) return null
    val size = (get("size") as? JsonPrimitive)?.longOrNull ?: return null
    if (text("state") != "uploaded" || size <= 0) return null
    val url = text("browser_download_url")
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.rawAuthority != "github.com" || uri.rawQuery != null ||
        uri.rawFragment != null || uri.path != "/$REPOSITORY/releases/download/$tag/$name"
    ) return null
    return ReleaseInfo(tag, tag.removePrefix("v"), notes, url, size)
}

/** The repository's global Latest may be a Windows release. Compare all usable Android releases. */
internal class AndroidReleaseChecker(private val client: OkHttpClient) {
    fun check(currentVersion: String): UpdateCheckResult {
        // Older official APKs such as v0.7.0 report 0.7.0-dev as their package version.
        val local = parseTag("v" + currentVersion.removePrefix("v").substringBefore('-'))
            ?: return UpdateCheckResult.Error("无法识别本机 Android 版本号")
        var best: Pair<Version, ReleaseInfo>? = null
        var page = 1
        while (true) {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$REPOSITORY/releases?per_page=$PAGE_SIZE&page=$page")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Fieldnote-Music-Android")
                .build()
            val releases = try {
                client.newCall(request).execute().use { response ->
                    if (response.code == 429 || (response.code == 403 && response.header("X-RateLimit-Remaining") == "0")) {
                        return UpdateCheckResult.Error("GitHub 暂时限制了检查次数，请稍后重试")
                    }
                    if (!response.isSuccessful) {
                        return UpdateCheckResult.Error("检查更新失败（HTTP ${response.code}）")
                    }
                    Json.parseToJsonElement(response.body?.string().orEmpty()) as? JsonArray
                }
            } catch (_: IOException) {
                return UpdateCheckResult.Error("网络连接失败，请稍后重试")
            } catch (_: SerializationException) {
                null
            } ?: return UpdateCheckResult.Error("GitHub 发布信息格式异常")

            for (item in releases) {
                val release = item as? JsonObject ?: continue
                if (release["draft"] != JsonPrimitive(false) || release["prerelease"] != JsonPrimitive(false)) continue
                val tag = release.text("tag_name")
                val version = parseTag(tag) ?: continue
                if (best != null && version <= best.first) continue
                val assets = release["assets"] as? JsonArray ?: continue
                val notes = release.text("body").ifBlank { "暂无更新说明" }
                val apk = assets.firstNotNullOfOrNull { (it as? JsonObject)?.androidApk(tag, notes) } ?: continue
                best = version to apk
            }
            if (releases.size < PAGE_SIZE) break
            page++
        }
        val (latest, apk) = best ?: return UpdateCheckResult.Error("暂未找到可下载的 Android 正式版")
        return if (latest > local) UpdateCheckResult.HasUpdate(apk) else UpdateCheckResult.UpToDate(currentVersion)
    }
}
