package com.fieldnote.music.ui.hex

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Scale
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.theme.builtInImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

/** SAF grants belong to HEX only; the existing shared library/desk image is read-only. */
@Composable
internal fun rememberHexMedia(cover: String?, onChange: (String) -> Unit): HexMedia {
    val app = LocalContext.current.applicationContext as FieldnoteApp
    val appearance by app.appearanceStore.config.collectAsState()
    val scope = rememberCoroutineScope()
    val changed by rememberUpdatedState(onChange)
    val media = remember(app) { HexMedia(app) { changed(it) } }
    val contract = remember {
        object : ActivityResultContracts.OpenDocument() {
            override fun createIntent(context: Context, input: Array<String>): Intent =
                super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        }
    }
    val launcher = rememberLauncherForActivityResult(contract) { uri ->
        if (uri != null) scope.launch { media.onPicked(uri) }
    }
    DisposableEffect(media, launcher) {
        media.open = { launcher.launch(it) }
        onDispose { media.open = null }
    }
    LaunchedEffect(media) { media.restore("photo") }
    LaunchedEffect(media) { media.restore("video") }
    LaunchedEffect(media, cover) { media.artwork("cover", cover) }
    val desk = appearance.asciiImagePath
    LaunchedEffect(media, desk) { media.artwork("desk", desk) }
    return media
}

private const val READ = Intent.FLAG_GRANT_READ_URI_PERMISSION
private val videoTypes = setOf("video/mp4", "video/webm", "video/3gpp", "video/x-matroska", "video/quicktime")

/** Only a rotating, same-origin capability appears in the WebView. Never pass URIs or provider headers. */
private class MediaAsset(
    val mime: String,
    val size: Long,
    val stream: (Long) -> InputStream
) {
    val path = "/media/" + UUID.randomUUID()
}

internal class HexMedia(private val app: Context, private val changed: (String) -> Unit) {
    private val prefs = app.getSharedPreferences("hex_desk_media", Context.MODE_PRIVATE)
    private val resolver = app.contentResolver
    internal var open: ((Array<String>) -> Unit)? = null

    // Publish immutable snapshots. Only shouldInterceptRequest reads them off the main thread.
    @Volatile private var assets = emptyMap<String, MediaAsset>()

    fun pick(kind: String) {
        val types = when (kind) {
            "photo" -> arrayOf("image/*")
            "video" -> arrayOf("video/*")
            "any" -> arrayOf("image/*", "video/*")
            else -> return
        }
        try {
            open?.invoke(types)
        } catch (_: Exception) {
            Toast.makeText(app, "无法打开系统文件选择器", Toast.LENGTH_SHORT).show()
        }
    }

    private val revision = androidx.compose.runtime.mutableIntStateOf(0)
    val displayState: JSONObject get() { revision.intValue; return state() }

    fun setMode(mode: String) {
        if (mode in setOf("desk", "ascii", "cover", "photo", "video")) {
            prefs.edit().putString("mode", mode).apply()
            revision.intValue++
            changed(state().toString())
        }
    }

    fun state(): JSONObject = JSONObject().apply {
        put("mode", prefs.getString("mode", "desk"))
        assets.forEach { (slot, asset) -> put(slot, asset.path) }
    }

    private fun publish(slot: String, asset: MediaAsset?) {
        if (asset == null && slot !in assets) return
        assets = if (asset == null) assets - slot else assets + (slot to asset)
        revision.intValue++
        changed(state().toString())
    }

    private suspend fun <T> load(block: suspend () -> T): T? = try {
        withContext(Dispatchers.IO) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    internal suspend fun artwork(slot: String, path: String?) {
        publish(slot, null)
        if (path.isNullOrBlank()) return
        val image = load {
            val data = if (slot == "desk") {
                builtInImage(path) ?: File(path).canonicalFile.takeIf {
                    it.parentFile == app.filesDir.canonicalFile && it.name.startsWith("ascii_art_")
                }
            } else {
                val uri = Uri.parse(path)
                when (uri.scheme) {
                    "https", "http" -> uri
                    "content" -> uri.takeIf { it.authority == "media" }
                    "file" -> uri.path?.let { File(it).canonicalFile }?.takeIf {
                        it.parentFile == File(app.filesDir, "local_covers").canonicalFile
                    }
                    else -> null
                }
            }
            jpeg(data ?: return@load null)
        }
        publish(slot, image)
    }

    private suspend fun jpeg(data: Any): MediaAsset {
        val result = app.imageLoader.execute(ImageRequest.Builder(app)
            .data(data).size(1200).scale(Scale.FIT).allowHardware(false).build())
        val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: error("No bitmap")
        val bytes = ByteArrayOutputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 91, it))
            it.toByteArray()
        }
        return MediaAsset("image/jpeg", bytes.size.toLong()) { offset ->
            ByteArrayInputStream(bytes, offset.toInt(), bytes.size - offset.toInt())
        }
    }

    private fun movie(uri: Uri, type: String): MediaAsset {
        require(type in videoTypes)
        val size = requireNotNull(resolver.openAssetFileDescriptor(uri, "r")).use { fd ->
            require(fd.length > 0L)
            val length = fd.length
            // A pipe cannot serve Chrome's out-of-order range requests.
            fd.createInputStream().use { it.channel.position(fd.startOffset) }
            length
        }
        val probe = MediaMetadataRetriever()
        try {
            probe.setDataSource(app, uri)
            require(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes")
        } finally {
            probe.release()
        }
        return MediaAsset(type, size) { offset ->
            val fd = requireNotNull(resolver.openAssetFileDescriptor(uri, "r"))
            try {
                require(fd.length == size)
                fd.createInputStream().apply { channel.position(Math.addExact(fd.startOffset, offset)) }
            } catch (e: Exception) {
                fd.close()
                throw e
            }
        }
    }

    private suspend fun read(uri: Uri): Pair<String, MediaAsset> {
        require(uri.scheme == "content")
        val type = resolver.getType(uri)?.lowercase().orEmpty()
        return when {
            type.startsWith("image/") -> "photo" to jpeg(uri)
            else -> "video" to movie(uri, type)
        }
    }

    internal suspend fun restore(slot: String) {
        val saved = prefs.getString(slot, null) ?: return
        val selected = load { read(Uri.parse(saved)) }
        // A picker result may have arrived while the old image was decoding.
        if (prefs.getString(slot, null) != saved || slot in assets) return
        if (selected?.first == slot) publish(slot, selected.second)
        else if (prefs.getString("mode", null) == slot) {
            setMode("desk")
            Toast.makeText(app, "顶屏素材已不可用，请重新选择", Toast.LENGTH_SHORT).show()
        }
    }

    internal suspend fun onPicked(uri: Uri) {
        val item = load {
            val selected = read(uri)
            val slot = selected.first
            val old = prefs.getString(slot, null)
            val ownsOld = prefs.getBoolean("$slot.own", false)
            val own = if (old == uri.toString()) ownsOld
                else resolver.persistedUriPermissions.none { it.uri == uri && it.isReadPermission }
            resolver.takePersistableUriPermission(uri, READ)
            prefs.edit().putString(slot, uri.toString()).putBoolean("$slot.own", own)
                .putString("mode", slot).apply()
            if (ownsOld && old != null && old != uri.toString()) {
                runCatching { resolver.releasePersistableUriPermission(Uri.parse(old), READ) }
            }
            selected
        }
        if (item != null) publish(item.first, item.second)
        else Toast.makeText(app, "无法保存顶屏素材，已保留原设置。请选本地图片或 MP4 / WebM 视频", Toast.LENGTH_LONG).show()
    }

    /** Called by the WebView IO thread. A failed local media request never falls through to the network. */
    fun intercept(request: WebResourceRequest): WebResourceResponse? {
        val url = request.url
        if (url.scheme != "https" || url.encodedAuthority != "hex.local" ||
            url.encodedPath?.startsWith("/media/") != true) return null
        val headers = mutableMapOf(
            "Cache-Control" to "no-store", "X-Content-Type-Options" to "nosniff",
            "Cross-Origin-Resource-Policy" to "same-origin", "Accept-Ranges" to "bytes"
        )
        fun failure(status: Int, reason: String) =
            WebResourceResponse("text/plain", "UTF-8", status, reason, headers, ByteArrayInputStream(byteArrayOf()))
        if (request.method != "GET" && request.method != "HEAD") return failure(405, "Method Not Allowed")
        val asset = assets.values.firstOrNull { it.path == url.encodedPath } ?: return failure(404, "Not Found")
        val range = request.requestHeaders.entries.firstOrNull { it.key.equals("Range", true) }?.value
        val part = mediaRange(range, asset.size) ?: run {
            headers["Content-Range"] = "bytes */${asset.size}"
            return failure(416, "Range Not Satisfiable")
        }
        val bytes = part.last - part.first + 1
        val body = try {
            if (request.method == "HEAD") ByteArrayInputStream(byteArrayOf())
            else HexMediaBody(asset.stream(part.first), bytes)
        } catch (_: Exception) {
            return failure(404, "Not Found")
        }
        headers["Content-Length"] = bytes.toString()
        if (range != null) headers["Content-Range"] = "bytes ${part.first}-${part.last}/${asset.size}"
        return WebResourceResponse(asset.mime, null, if (range == null) 200 else 206,
            if (range == null) "OK" else "Partial Content", headers, body)
    }
}
