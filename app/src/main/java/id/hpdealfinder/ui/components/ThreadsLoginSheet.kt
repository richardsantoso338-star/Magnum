package id.hpdealfinder.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import id.hpdealfinder.data.local.ThreadsAccountProfile
import id.hpdealfinder.ui.theme.LocalMallHuntColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ThreadsInAppBrowserDialog(
    initialUrl: String,
    title: String,
    isLoggedInInitially: Boolean,
    isAddingNewAccount: Boolean,
    savedAccounts: List<ThreadsAccountProfile>,
    activeAccountId: String?,
    onDismiss: () -> Unit,
    onLoginDetected: (detectedHandle: String, cookieHeader: String) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onAddAnotherAccount: () -> Unit,
    onRemoveAccount: (String) -> Unit,
    onLogoutThreads: () -> Unit,
    onOpenExternal: (String) -> Unit
) {
    val semantic = LocalMallHuntColors.current
    var loadProgress by remember { mutableIntStateOf(0) }
    var currentUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var loggedInNow by remember(isLoggedInInitially, isAddingNewAccount) {
        mutableStateOf(if (isAddingNewAccount) false else isLoggedInInitially)
    }
    var loginTriggered by remember(isAddingNewAccount) { mutableStateOf(false) }

    fun readThreadsCookieHeader(): String {
        return runCatching {
            val cm = CookieManager.getInstance()
            val c1 = cm.getCookie("https://www.threads.com").orEmpty()
            val c2 = cm.getCookie("https://www.threads.net").orEmpty()
            listOf(c1, c2).filter { it.isNotBlank() }.joinToString("; ")
        }.getOrDefault("")
    }

    fun hasSessionCookie(cookieHeader: String): Boolean {
        return cookieHeader.contains("sessionid=") || cookieHeader.contains("ds_user_id=")
    }

    fun captureLoggedInSession(webView: WebView?) {
        val cookieHeader = readThreadsCookieHeader()
        if (!hasSessionCookie(cookieHeader)) return
        runCatching { CookieManager.getInstance().flush() }

        val fallbackFromUrl = Regex("threads\\.(?:net|com)/@([A-Za-z0-9._]+)")
            .find(currentUrl)?.groupValues?.getOrNull(1).orEmpty()

        if (webView != null) {
            webView.evaluateJavascript(
                "(function(){var a=document.querySelector('a[href^=\"/@\"]');return a?a.getAttribute('href'):'';})();"
            ) { rawRes ->
                val cleaned = rawRes?.trim('"', ' ')
                    ?.substringAfter("/@")
                    ?.substringBefore("/")
                    ?.substringBefore("?")
                    .orEmpty()
                val handle = cleaned.ifBlank { fallbackFromUrl }
                loggedInNow = true
                if (!loginTriggered) {
                    loginTriggered = true
                    onLoginDetected(handle, cookieHeader)
                }
            }
        } else {
            loggedInNow = true
            if (!loginTriggered) {
                loginTriggered = true
                onLoginDetected(fallbackFromUrl, cookieHeader)
            }
        }
    }

    BackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Threads-like bar + Multi-Account switcher strip
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_close_threads_browser")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Tutup Browser Threads"
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = currentUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IconButton(
                                    onClick = { onOpenExternal(currentUrl) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_open_external_threads")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = "Buka di Aplikasi Threads"
                                    )
                                }

                                if (loggedInNow) {
                                    Button(
                                        onClick = { captureLoggedInSession(null) },
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier.height(38.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Sync", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        // Multi-Account Switcher (Akun 1 / Akun 2 / + Tambah Akun)
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(savedAccounts, key = { it.id }) { acc ->
                                val isActive = acc.id == activeAccountId
                                FilterChip(
                                    selected = isActive,
                                    onClick = { onSwitchAccount(acc.id) },
                                    label = { Text(acc.handle) },
                                    trailingIcon = if (savedAccounts.size > 1) {
                                        {
                                            IconButton(
                                                onClick = { onRemoveAccount(acc.id) },
                                                modifier = Modifier.size(18.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = "Hapus akun ${acc.handle}",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    } else null,
                                    modifier = Modifier.testTag("chip_saved_acc_${acc.id}")
                                )
                            }

                            item {
                                AssistChip(
                                    onClick = onAddAnotherAccount,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (savedAccounts.isEmpty()) "Login Akun" else "+ Tambah Akun Ke-2"
                                        )
                                    },
                                    modifier = Modifier.testTag("chip_add_second_account")
                                )
                            }

                            if (loggedInNow) {
                                item {
                                    OutlinedButton(
                                        onClick = {
                                            onLogoutThreads()
                                            loggedInNow = false
                                        },
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Logout,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Keluar", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (loggedInNow) semantic.freeBg else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (isAddingNewAccount && !loggedInNow) {
                                    "Mode Tambah Akun Baru: login akun Threads ke-2 Anda, sesi akun sebelumnya tetap tersimpan."
                                } else if (loggedInNow) {
                                    "Threads-ku Terhubung! Home/Following & akun Anda otomatis disinkronkan."
                                } else {
                                    "Login Threads untuk menghubungkan timeline & bisa simpan 2+ akun sekaligus."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (loggedInNow) semantic.freeText else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = semantic.hairline, thickness = 0.5.dp)

                if (loadProgress in 1..95) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }

                AndroidView(
                    factory = { ctx ->
                        runCatching {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                cm.setAcceptThirdPartyCookies(this, true)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
                                settings.loadsImagesAutomatically = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                        if (newProgress >= 45 && !loginTriggered && (!isLoggedInInitially || isAddingNewAccount)) {
                                            val cookie = readThreadsCookieHeader()
                                            if (hasSessionCookie(cookie)) {
                                                captureLoggedInSession(view)
                                            }
                                        }
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        return false
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        if (!url.isNullOrBlank()) currentUrl = url
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!url.isNullOrBlank()) currentUrl = url
                                        runCatching { cm.flush() }
                                        val cookie = readThreadsCookieHeader()
                                        val nowLogged = hasSessionCookie(cookie)
                                        loggedInNow = nowLogged
                                        if (nowLogged && !loginTriggered && (!isLoggedInInitially || isAddingNewAccount)) {
                                            captureLoggedInSession(view)
                                        }
                                    }
                                }
                                loadUrl(initialUrl)
                            }
                        }.getOrElse { err ->
                            android.widget.TextView(ctx).apply {
                                text = "Browser in-app tidak tersedia (${err.javaClass.simpleName}). Gunakan tombol buka browser eksternal di pojok kanan atas."
                                setPadding(36, 48, 36, 48)
                            }
                        }
                    },
                    onRelease = { view ->
                        runCatching {
                            (view as? WebView)?.apply {
                                stopLoading()
                                destroy()
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("threads_inapp_webview")
                )
            }
        }
    }
}
