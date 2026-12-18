package com.fieldnote.music.ui.accounts

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.ui.NeuButton

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginDialog(
    loginUrl: String,
    targetDomain: String,
    requiredCookieKey: String,
    useDesktopUserAgent: Boolean = false,
    onCookieCaptured: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val session = remember(targetDomain, requiredCookieKey) {
        WebLoginSession(targetDomain, requiredCookieKey)
    }

    fun dismiss() {
        session.close()
        onDismiss()
    }

    fun checkCookieNow(showToastIfMissing: Boolean) {
        val cm = CookieManager.getInstance()
        val c1 = cm.getCookie(targetDomain).orEmpty()
        val c2 = if (targetDomain.contains("y.qq.com")) cm.getCookie("https://qq.com").orEmpty() else ""
        val merged = listOf(c1, c2).filter { it.isNotBlank() }.joinToString("; ")
        val captured = session.capture(merged)
        if (captured != null) {
            onCookieCaptured(captured)
        } else if (showToastIfMissing) {
            Toast.makeText(context, "尚未检测到 $requiredCookieKey，请在网页内完成登录", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = ::dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(FieldnoteColors.CanvasBase)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeuButton(onClick = ::dismiss, cornerRadius = 10.dp, modifier = Modifier.height(34.dp)) {
                    Text("关闭", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp))
                }
                Text("网页登录授权", style = MaterialTheme.typography.titleMedium)
                NeuButton(
                    onClick = { checkCookieNow(showToastIfMissing = true) },
                    isCharcoal = true,
                    cornerRadius = 10.dp,
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        "我已登录",
                        style = MaterialTheme.typography.labelMedium,
                        color = FieldnoteColors.ShadowLight,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        if (useDesktopUserAgent) {
                            settings.userAgentString =
                                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36"
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                        }
                        val cookies = CookieManager.getInstance()
                        cookies.setAcceptCookie(true)
                        cookies.setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                checkCookieNow(showToastIfMissing = false)
                            }
                        }
                        session.prepare(
                            readCookies = { cookies.getCookie(targetDomain) },
                            expire = { deletion, done ->
                                cookies.setCookie(targetDomain, deletion) { done() }
                            },
                            load = { loadUrl(loginUrl) }
                        )
                    }
                },
                onReset = null,
                onRelease = { view ->
                    session.close()
                    view.stopLoading()
                    view.destroy()
                }
            )
        }
    }
}
