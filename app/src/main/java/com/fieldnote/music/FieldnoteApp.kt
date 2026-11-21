package com.fieldnote.music

import android.app.Application
import com.fieldnote.music.core.crypto.CookieVault
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.core.prefs.AppearanceStore
import com.fieldnote.music.data.local.AppDatabase
import com.fieldnote.music.data.local.BackupManager
import com.fieldnote.music.data.source.LyricRepository
import com.fieldnote.music.data.source.PlaylistImporter
import com.fieldnote.music.data.source.bilibili.BiliSourceProvider
import com.fieldnote.music.data.source.netease.NcmSourceProvider
import com.fieldnote.music.data.source.local.LocalSourceProvider
import com.fieldnote.music.data.source.qqmusic.QqSourceProvider
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.source.MusicSourceProvider
import com.fieldnote.music.player.PlayerController
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class FieldnoteApp : Application() {
    lateinit var cookieVault: CookieVault
        private set
    lateinit var okHttpClient: OkHttpClient
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var providers: Map<SourceType, MusicSourceProvider>
        private set
    lateinit var playerController: PlayerController
        private set
    lateinit var playlistImporter: PlaylistImporter
        private set
    lateinit var lyricRepository: LyricRepository
        private set
    lateinit var appearanceStore: AppearanceStore
        private set
    lateinit var backupManager: BackupManager
        private set

    override fun onCreate() {
        super.onCreate()
        FieldnoteLogger.init(this)
        cookieVault = CookieVault(this)
        appearanceStore = AppearanceStore(this)
        database = AppDatabase.build(this)
        backupManager = BackupManager(this, database, cookieVault)
        val dohBootstrapClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()

        val resilientDns = object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> {
                return try {
                    okhttp3.Dns.SYSTEM.lookup(hostname)
                } catch (e: java.net.UnknownHostException) {
                    // 熄屏后台系统 DNS 被冻结时，通过 AliDNS IP 直连 DoH 兜底解析
                    try {
                        val req = okhttp3.Request.Builder()
                            .url("https://223.5.5.5/resolve?name=$hostname&type=A")
                            .build()
                        val body = dohBootstrapClient.newCall(req).execute().use { it.body?.string().orEmpty() }
                        val ips = Regex("""\"data\":\"(\d+\.\d+\.\d+\.\d+)\"""")
                            .findAll(body)
                            .map { java.net.InetAddress.getByName(it.groupValues[1]) }
                            .toList()
                        if (ips.isNotEmpty()) {
                            FieldnoteLogger.i("DNS", "后台 DoH 兜底解析成功: $hostname -> ${ips.first().hostAddress}")
                            ips
                        } else {
                            throw e
                        }
                    } catch (_: Throwable) {
                        throw e
                    }
                }
            }
        }

        okHttpClient = OkHttpClient.Builder()
            .dns(resilientDns)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        providers = mapOf(
            SourceType.BILI to BiliSourceProvider(okHttpClient, cookieVault),
            SourceType.NCM to NcmSourceProvider(okHttpClient, cookieVault),
            SourceType.QQ to QqSourceProvider(okHttpClient, cookieVault),
            SourceType.LOCAL to LocalSourceProvider(database.playlistDao())
        )
        playlistImporter = PlaylistImporter(okHttpClient, cookieVault)
        lyricRepository = LyricRepository(okHttpClient)
        playerController = PlayerController(this, providers, database.diaryCalendarDao(), lyricRepository) { appearanceStore.config.value.autoFallbackToBili }
    }
}
