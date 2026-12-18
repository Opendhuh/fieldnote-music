package com.fieldnote.music.update

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AndroidReleaseCheckerTest {
    private val base = "https://github.com/Opendhuh/fieldnote-music/releases/download"

    private fun asset(
        tag: String,
        name: String = "fieldnote.apk",
        size: Long = 64L,
        state: String = "uploaded",
        url: String = "$base/$tag/$name"
    ) = """{"name":"$name","state":"$state","size":$size,"browser_download_url":"$url"}"""

    private fun release(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
        assets: String = asset(tag)
    ) = """{"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,"body":"notes","assets":[$assets]}"""

    private fun checker(page: (Int) -> Pair<Int, String>): AndroidReleaseChecker {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("api.github.com", request.url.host)
            assertEquals("/repos/Opendhuh/fieldnote-music/releases", request.url.encodedPath)
            assertEquals("100", request.url.queryParameter("per_page"))
            val (status, data) = page(request.url.queryParameter("page")!!.toInt())
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(status).message("test").body(data.toResponseBody()).build()
        }.build()
        return AndroidReleaseChecker(client)
    }

    private fun check(vararg releases: String, current: String = "0.7.0-dev"): UpdateCheckResult =
        checker { 200 to releases.joinToString(prefix = "[", postfix = "]") }.check(current)

    @Test fun mixedPlatformsPickTheHighestNumericAndroidRelease() {
        val result = check(
            release("v5.4.2D"), release("v1.0.0", draft = true), release("v2.0.0", prerelease = true),
            release("v8.0.0-dev"), release("v0.9.99"), release("v0.10.1"), release("v0.10.0"),
            release("v9.9"), release("4.0.0"), release("v1.0.0.0"), release("v01.2.3")
        ) as UpdateCheckResult.HasUpdate
        assertEquals(ReleaseInfo("v0.10.1", "0.10.1", "notes", "$base/v0.10.1/fieldnote.apk", 64L), result.release)
    }

    @Test fun legacyDevSuffixDoesNotRepeatUpdatesOrOfferDowngrades() {
        for (current in listOf("0.7.0-dev", "v0.7.0", "0.7.1")) {
            assertEquals(UpdateCheckResult.UpToDate(current), check(release("v0.7.0"), current = current))
        }
        assertTrue(check(release("v0.7.1")) is UpdateCheckResult.HasUpdate)
    }

    @Test fun incompleteReleasesAndUntrustedDownloadsAreIgnored() {
        val tag = "v0.7.1"
        val assets = listOf(
            asset(tag, name = "win.exe"),
            asset(tag, size = 0),
            asset(tag, state = "starter"),
            asset(tag, url = "https://example.org/fieldnote.apk"),
            asset(tag, url = "$base/v0.7.0/fieldnote.apk"),
            asset(tag, url = "$base/$tag/other.apk"),
            asset(tag, url = "$base/$tag/fieldnote.apk?x=1"),
            asset(tag, name = "android.APK")
        )
        val result = check(
            release("v0.9.0", assets = ""),
            release("v0.8.0", assets = asset("v0.8.0", name = "windows.msi")),
            release(tag, assets = assets.joinToString())
        ) as UpdateCheckResult.HasUpdate
        assertEquals("$base/$tag/android.APK", result.release.apkDownloadUrl)
    }

    @Test fun nextPageCanHaveAHigherVersionThanTheFirst() {
        val pages = mutableListOf<Int>()
        val checker = checker { page ->
            pages += page
            when (page) {
                1 -> 200 to (List(99) { release("v8.5.${it}D") } + release("v0.7.0")).joinToString(prefix = "[", postfix = "]")
                2 -> 200 to "[${release("v0.7.1")}]"
                else -> error("unexpected page")
            }
        }
        val result = checker.check("0.7.0-dev") as UpdateCheckResult.HasUpdate
        assertEquals("v0.7.1", result.release.tagName)
        assertEquals(listOf(1, 2), pages)
    }

    @Test fun noEligibleApkIsDifferentFromAlreadyUpToDate() {
        assertTrue(check() is UpdateCheckResult.Error)
        assertTrue(check(release("v0.4.8D"), release("v0.7.1", assets = "")) is UpdateCheckResult.Error)
    }

    @Test fun networkAndFormatErrorsDoNotMasqueradeAsUpToDate() {
        for (body in listOf("not JSON", "{}")) {
            assertTrue(checker { 200 to body }.check("0.7.0") is UpdateCheckResult.Error)
        }
        assertTrue(checker { throw IOException() }.check("0.7.0") is UpdateCheckResult.Error)
        val limited = checker { 429 to "" }.check("0.7.0") as UpdateCheckResult.Error
        assertTrue(limited.message.contains("限制"))
        assertTrue(checker { 503 to "" }.check("0.7.0") is UpdateCheckResult.Error)
    }
}
