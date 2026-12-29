package com.fieldnote.music.ui.hex

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.webkit.*
import com.fieldnote.music.core.log.FieldnoteLogger
import java.io.ByteArrayInputStream

/**
 * One local origin and a message port addressed exclusively to its top-level document.
 * No JavaScript interface, file access, navigable links or network fallback. Login WebViews
 * in the account manager do not receive this channel.
 */
internal class HexRenderer {
    private var port: WebMessagePort? = null
    private var surface: WebView? = null
    private var ready = false
    private val graphicsTimes = mutableMapOf<String, Long>()

    // Rate-limit each known condition independently. A renderer can never
    // append arbitrary page text, media URLs or shader source to the log.
    fun graphics(event: String) {
        val description = when (event) {
            "down" -> "持续慢帧，降低金属层分辨率"
            "up" -> "帧率稳定，恢复金属层分辨率"
            "lost" -> "WebGL 上下文中断，启用简化机身"
            "restored" -> "WebGL 上下文已恢复"
            "fallback" -> "当前使用简化机身"
            else -> return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - (graphicsTimes[event] ?: -60_000L) < 60_000L) return
        graphicsTimes[event] = now
        if (event == "lost") FieldnoteLogger.w("HEX", description) else FieldnoteLogger.i("HEX", description)
    }

    private val packets = mutableMapOf<String, String>()
    var failed = false
        private set

    fun publish(key: String, value: String) {
        if (packets.put(key, value) != value && ready) deliver(key, value)
    }

    private fun deliver(key: String, value: String) {
        port?.postMessage(WebMessage("$key|$value"))
    }

    /** Ask the view for one system tick. Android still honours the user's vibration settings. */
    fun seat() {
        if (ready && !failed && packets["visible"] == "true") {
            surface?.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun active(value: Boolean) {
        if (value) surface?.onResume()
        publish("visible", value.toString())
        if (!value) surface?.onPause()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun create(
        context: Context, media: HexMedia, onReady: () -> Unit,
        onFailure: () -> Unit, onCommand: (String) -> Unit
    ): WebView {
        val assets = context.assets
        return WebView(context).apply {
            surface = this
            setBackgroundColor(Color.rgb(21, 22, 25))
            settings.apply {
                javaScriptEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_NO_CACHE
                setSupportZoom(false)
                textZoom = 100
            }
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                    val uri = request.url
                    if (uri.scheme != "https" || uri.encodedAuthority != "hex.local") return denied()
                    val name = uri.encodedPath.orEmpty().removePrefix("/")
                    if (name.startsWith("media/")) return media.intercept(request) ?: denied()
                    if (request.method != "GET" || name !in HexProtocol.assets) return denied()
                    val mime = when {
                        name.endsWith(".html") -> "text/html"
                        name.endsWith(".css") -> "text/css"
                        else -> "application/javascript"
                    }
                    return try {
                        WebResourceResponse(mime, "utf-8", 200, "OK",
                            mapOf("Cache-Control" to "no-store", "X-Content-Type-Options" to "nosniff"),
                            assets.open("hex/$name"))
                    } catch (_: java.io.IOException) { denied() }
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (view !== surface || url != HexProtocol.INDEX || port != null) return
                    val (local, remote) = view.createWebMessageChannel()
                    port = local
                    local.setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                        override fun onMessage(channel: WebMessagePort, message: WebMessage) {
                            if (local !== port || surface !== view || failed) return
                            val text = message.data ?: return
                            val limit = when {
                                text.startsWith("action|") -> 32840
                                text.startsWith("pose|") -> HexProtocol.MAX_POSE_SIZE + 5
                                else -> 512
                            }
                            if (text.length > limit) return
                            if (!ready && text == "ready|") {
                                ready = true
                                packets.forEach { (k, v) -> deliver(k, v) }
                                onReady()
                            } else if (ready && (packets["visible"] == "true" || text.startsWith("pose|"))) {
                                onCommand(text)
                            }
                        }
                    })
                    view.postWebMessage(WebMessage("hex", arrayOf(remote)), Uri.parse(HexProtocol.ORIGIN))
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    if (surface === view) {
                        failed = true
                        ready = false
                        port = null
                        FieldnoteLogger.w("HEX", "渲染进程退出，返回原生操作入口")
                        onFailure()
                    }
                    return true
                }
            }
            loadUrl(HexProtocol.INDEX)
        }
    }

    fun release() {
        val view = surface ?: return
        ready = false
        surface = null
        port?.close()
        port = null
        view.destroy()
    }

    private fun denied() = WebResourceResponse("text/plain", "utf-8", 404, "Not Found",
        emptyMap(), ByteArrayInputStream(ByteArray(0)))
}
