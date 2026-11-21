package com.fieldnote.music.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
object HeaderRegistry {
    private val headersByUrl = ConcurrentHashMap<String, Map<String, String>>()

    fun register(url: String, headers: Map<String, String>) {
        headersByUrl[url] = headers
    }

    fun factory(): DataSource.Factory = DataSource.Factory {
        val base = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .createDataSource()

        object : DataSource by base {
            override fun open(dataSpec: DataSpec): Long {
                val url = dataSpec.uri.toString()
                headersByUrl[url]?.forEach { (k, v) -> base.setRequestProperty(k, v) }
                return base.open(dataSpec)
            }
        }
    }
}
