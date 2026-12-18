package com.fieldnote.music.data.source

import com.fieldnote.music.domain.model.SourceType
import kotlinx.coroutines.runBlocking
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class NcmRecommendationsTest {
    private var cookie: String? = "foo=bar; MUSIC_U=example==; os=android"
    private val calls = mutableListOf<Request>()
    private val traces = mutableListOf<String>()

    private fun service(
        status: (Request) -> Int = { 200 },
        response: (Request) -> String
    ): NcmRecommendations {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            calls += request
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(status(request))
                .message("OK")
                .body(response(request).toResponseBody())
                .build()
        }.build()
        return NcmRecommendations(client, "Test client", trace = { traces += it }) { cookie }
    }

    @Test fun rejectsMissingCredentialsAndExpiredSession() = runBlocking {
        val api = service { """{"code":301}""" }
        for (invalid in listOf(null, "X_MUSIC_U=token", "MUSIC_U= ; other=abc")) {
            cookie = invalid
            assertTrue(api.daily().exceptionOrNull() is NcmLoginRequiredException)
            assertTrue(api.pulse("5", emptyList()).exceptionOrNull() is NcmLoginRequiredException)
        }
        assertTrue(calls.isEmpty())
        cookie = "MUSIC_U=example=="
        assertEquals("example==", ncmSessionToken(cookie))
        assertTrue(api.daily().exceptionOrNull() is NcmLoginRequiredException)
        assertEquals(1, calls.size)
    }

    @Test fun dailyUsesPostAndRetainsRecommendationOrder() = runBlocking {
        val api = service {
            """{"code":200,"data":{"dailySongs":[
                {"id":23,"name":"First","ar":[{"name":"A"},{"name":"B"}],"al":{"picUrl":"http://cover"},"dt":180000},
                null,{"id":null},{"id":"bad"},{"id":2,"name":"Second","ar":null,"al":null}
            ]}}"""
        }
        val playlist = api.daily().getOrThrow()
        val request = calls.single()
        assertEquals("/api/v3/discovery/recommend/songs", request.url.encodedPath)
        assertEquals("POST", request.method)
        assertEquals(0, (request.body as FormBody).size)
        assertEquals("https://music.163.com/", request.header("Referer"))
        assertEquals("Test client", request.header("User-Agent"))
        assertEquals(cookie, request.header("Cookie"))
        assertEquals(listOf("NCM:23", "NCM:2"), playlist.tracks.map { it.id })
        val first = playlist.tracks.first()
        assertEquals(SourceType.NCM, first.source)
        assertEquals("A / B", first.artist)
        assertEquals("https://cover", first.coverUrl)
        assertEquals(180000L, first.durationMs)
        assertEquals("NCM DAILY · 2 首", playlist.subtitle)
    }

    @Test fun unsupportedOrEmptyResponsesDoNotProduceAnEmptyQueue() = runBlocking {
        for (body in listOf(
            "private sample data", """{"code":500,"message":"private sample data"}""",
            """{"code":200,"data":[]}""", """{"code":200,"data":[{"songInfo":null}]}"""
        )) {
            val api = service { body }
            val error = api.heartbeat("10", "11").exceptionOrNull()
            assertNotNull(error)
            assertFalse(error.toString().contains("private sample data"))
            assertTrue(api.daily().isFailure)
        }
    }

    private fun pulseResponse(request: Request): String = when (request.url.encodedPath) {
        "/api/nuser/account/get" -> """{"code":200,"profile":{"userId":83}}"""
        "/api/v1/user/playlist" -> {
            assertEquals("83", request.url.queryParameter("uid"))
            """{"code":200,"playlist":[
                {"id":300,"userId":101,"specialType":5},
                {"id":301,"userId":83,"specialType":0},
                {"id":302,"creator":{"userId":83},"specialType":5}
            ]}"""
        }
        "/api/v6/playlist/detail" -> {
            assertEquals("302", request.url.queryParameter("id"))
            """{"code":200,"playlist":{"trackIds":[{"id":50}]}}"""
        }
        "/api/playmode/intelligence/list" ->
            """{"code":200,"data":[null,{"songInfo":null},{"songInfo":{"id":41,"name":"Pulse"}}]}"""
        else -> throw AssertionError(request.url.encodedPath)
    }

    @Test fun pulseUsesCloudLikesIdAndPrefersCurrentThenLocalThenCloudSeed() = runBlocking {
        val api = service(response = ::pulseResponse)
        for ((current, local, expected) in listOf(
            Triple("11", listOf("12"), "11"),
            Triple(null, listOf("12"), "12"),
            Triple(null, emptyList(), "50")
        )) {
            calls.clear()
            val tracks = api.pulse(current, local).getOrThrow().tracks
            assertEquals("41", tracks.single().sourceId)
            assertEquals(if (expected == "50") 4 else 3, calls.size)
            val request = calls.last()
            assertEquals("POST", request.method)
            val body = request.body as FormBody
            val fields = (0 until body.size).associate { body.name(it) to body.value(it) }
            assertEquals(mapOf(
                "songId" to expected,
                "startMusicId" to expected,
                "type" to "fromPlayOne",
                "count" to "30",
                "playlistId" to "302"
            ), fields)
        }
    }

    @Test fun aDifferentAccountCannotReceiveThePreviousResponse() = runBlocking {
        val api = service {
            cookie = "MUSIC_U=changed"
            pulseResponse(it)
        }
        assertTrue(api.pulse("11", emptyList()).isFailure)
        assertEquals(1, calls.size)
        cookie = "MUSIC_U=another"
        assertTrue(api.heartbeat("11", "302").isFailure)
        assertEquals(2, calls.size)
    }

    @Test fun desktopCookieIsRetriedOnlyOnce() = runBlocking {
        val api = service { """{"code":-462}""" }
        assertTrue(api.daily().isFailure)
        assertEquals(2, calls.size)
        assertEquals("foo=bar; MUSIC_U=example==; os=pc", calls.last().header("Cookie"))
    }

    @Test fun forbiddenDailyRetriesInDesktopModeWithoutChangingStoredSession() = runBlocking {
        val original = cookie
        val api = service(status = { if (it.header("Cookie")!!.endsWith("os=pc")) 200 else 403 }) {
            """{"code":200,"data":{"dailySongs":[{"id":39}]}}"""
        }
        assertEquals("39", api.daily().getOrThrow().tracks.single().sourceId)
        assertEquals(2, calls.size)
        assertEquals(original, cookie)
    }

    @Test fun pulseNeverUsesAnUnrelatedPlaylistAsLikes() = runBlocking {
        val api = service {
            if (it.url.encodedPath.endsWith("/user/playlist")) {
                """{"code":200,"playlist":[
                    {"id":11,"userId":83,"specialType":0,"name":"自建歌单"},
                    {"id":12,"userId":84,"specialType":5,"name":"其他人喜欢的音乐"}
                ]}"""
            } else pulseResponse(it)
        }
        assertTrue(api.pulse("10", emptyList()).isFailure)
        assertEquals(3, calls.size)
        assertFalse(calls.any { it.url.encodedPath.contains("intelligence") })
    }

    @Test fun incompleteAccountResponseDoesNotForceAnotherLogin() = runBlocking {
        val api = service { """{"code":200,"message":"do not display private data"}""" }
        val error = api.pulse("11", emptyList()).exceptionOrNull()
        assertNotNull(error)
        assertFalse(error is NcmLoginRequiredException)
        assertFalse(error.toString().contains("private data"))
        assertEquals(2, calls.size)
    }

    @Test fun legacyCookiesSendOnlyTheTokenUsedForCacheIsolation() = runBlocking {
        val raw = "MUSIC_U=; MUSIC_U=first==; other=x; MUSIC_U=second"
        cookie = raw
        val api = service { """{"code":200,"data":{"dailySongs":[{"id":90}]}}""" }
        assertEquals(ncmSessionKey("MUSIC_U=first=="), ncmSessionKey(raw))
        assertTrue(api.daily().isSuccess)
        assertEquals("other=x; MUSIC_U=first==", calls.single().header("Cookie"))
        assertEquals(raw, cookie)
    }

    @Test fun nestedStatusIsAcceptedButCannotOverrideRootDenial() = runBlocking {
        val api = service {
            when (it.url.encodedPath) {
                "/api/nuser/account/get" -> """{"code":301,"data":{"code":200,"profile":{"userId":777}}}"""
                "/api/w/nuser/account/get" -> """{"data":{"code":200,"profile":{"userId":83}}}"""
                else -> pulseResponse(it)
            }
        }
        assertTrue(api.pulse("11", emptyList()).isSuccess)
        assertEquals(4, calls.size)
    }

    @Test fun webAccountCanConfirmASessionTheFirstRequestMissed() = runBlocking {
        val api = service {
            when (it.url.encodedPath) {
                "/api/nuser/account/get" -> """{"code":200,"profile":null,"account":null}"""
                "/api/w/nuser/account/get" -> """{"code":200,"data":{"account":{"id":83}}}"""
                else -> pulseResponse(it)
            }
        }
        assertEquals("41", api.pulse("11", emptyList()).getOrThrow().tracks.single().sourceId)
        assertEquals(4, calls.size)
        assertTrue(calls.all { it.url.host == "music.163.com" && it.header("Cookie") == cookie })
    }

    @Test fun deniedHeartbeatDoesNotInvalidateAConfirmedAccount() = runBlocking {
        val api = service {
            if (it.url.encodedPath == "/api/playmode/intelligence/list") """{"code":301}"""
            else pulseResponse(it)
        }
        val failure = api.pulse("11", emptyList()).exceptionOrNull()
        assertNotNull(failure)
        assertFalse(failure is NcmLoginRequiredException)
        assertTrue(failure!!.message.orEmpty().contains("心动"))
        assertEquals(3, calls.size)
    }

    @Test fun nestedUidAndAlternativeLikesUseOnlyTheLoggedInUsersPlaylist() = runBlocking {
        val api = service {
            when (it.url.encodedPath) {
                "/api/nuser/account/get" -> """{"code":200,"data":{"profile":{"userId":83}}}"""
                "/api/v1/user/playlist" -> """{"code":301}"""
                "/api/user/playlist" -> {
                    val body = it.body as FormBody
                    assertEquals("83", body.value((0 until body.size).first { i -> body.name(i) == "uid" }))
                    """{"code":200,"data":{"playlist":[
                        {"id":333,"userId":999,"specialType":5},
                        {"id":302,"creator":{"userId":83},"specialType":5}
                    ]}}"""
                }
                else -> pulseResponse(it)
            }
        }
        assertEquals("41", api.pulse("11", emptyList()).getOrThrow().tracks.single().sourceId)
        val form = calls.last().body as FormBody
        assertEquals("302", form.value((0 until form.size).first { i -> form.name(i) == "playlistId" }))
        assertEquals(4, calls.size)
    }

    @Test fun deniedPulseAndSeedKeepDailyUsableAndLogOnlySafeDiagnostics() = runBlocking {
        cookie = "MUSIC_U=fake-sensitive; __csrf=private-test-field"
        for (blocked in listOf("/api/playmode/intelligence/list", "/api/v6/playlist/detail")) {
            traces.clear()
            val api = service(status = { if (it.url.encodedPath == blocked) 401 else 200 }) { request ->
                when (request.url.encodedPath) {
                    "/api/v3/discovery/recommend/songs" -> """{"code":200,"data":{"dailySongs":[{"id":56}]}}"""
                    blocked -> """{"code":401,"msg":"private-message"}"""
                    else -> pulseResponse(request)
                }
            }
            assertTrue(api.daily().isSuccess)
            val failure = api.pulse(null, emptyList()).exceptionOrNull()
            assertNotNull(failure)
            assertFalse(failure is NcmLoginRequiredException)
            assertTrue(api.daily().isSuccess)
            assertTrue(traces.any { "HTTP=401" in it && "心动" in it })
            val logged = traces.joinToString() + failure.toString()
            for (value in listOf("private", "sensitive", "83", "302", "uid", "MUSIC_U", "csrf", "https://")) {
                assertFalse(logged.contains(value))
            }
            assertTrue(calls.none { it.url.toString().contains("private") })
        }
    }

    @Test fun accountLookupStopsOnExplicitRateLimitOrSessionChange() = runBlocking {
        val limited = service(status = { 429 }) { "{}" }
        assertTrue(limited.pulse("12", emptyList()).isFailure)
        assertEquals(1, calls.size)
        calls.clear()
        val changed = service {
            cookie = "MUSIC_U=new-account"
            """{"code":301}"""
        }
        assertTrue(changed.pulse("12", emptyList()).isFailure)
        assertEquals(1, calls.size)
    }

    @Test fun webAccountFallbackHandlesAuthenticationRejectionWithoutLosingTheSession() = runBlocking {
        cookie = "MUSIC_U=example; __csrf=csrf-for-web"
        val api = service(status = { if (it.url.encodedPath == "/api/nuser/account/get") 401 else 200 }) {
            if (it.url.encodedPath == "/api/w/nuser/account/get") {
                val body = it.body as FormBody
                assertEquals("csrf_token", body.name(0))
                assertEquals("csrf-for-web", body.value(0))
                """{"code":200,"account":{"id":83}}"""
            } else pulseResponse(it)
        }
        assertTrue(api.pulse("11", emptyList()).isSuccess)
        assertEquals(4, calls.size)
    }
}
