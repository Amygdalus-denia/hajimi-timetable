package com.campus.timetable.ui.importer

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.campus.timetable.data.importer.EduSystemParser
import com.campus.timetable.data.importer.ParsedCourseDraft
import androidx.compose.foundation.clickable
import androidx.compose.material3.Checkbox

private val DAY_NAMES = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

/**
 * 清除 Android WebView 默认 UA 中的 "; wv" 与 "Version/4.0" 特征，
 * 避免高校一网通办 (ehall) 误判为校内专用 App 导致跳转到不存在的路由。
 */
private fun sanitizeMobileUserAgent(rawUa: String): String {
    return rawUa
        .replace("; wv)", ")")
        .replace("; wv;", ";")
        .replace(Regex("""Version/\d+\.\d+\s+"""), "")
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EduImportScreen(
    currentTimetableName: String,
    onBack: () -> Unit,
    onImportAsNewTimetable: (newName: String, courses: List<ParsedCourseDraft>, onDone: (Boolean, String) -> Unit) -> Unit,
    onImportOverwriteCurrent: (courses: List<ParsedCourseDraft>, mergeAttendance: Boolean, onDone: (Boolean, String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var isOnline by remember { mutableStateOf(checkNetworkAvailable(context)) }
    var urlInput by remember { mutableStateOf("") }
    var activeUrl by remember { mutableStateOf<String?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var webError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var cleanMobileUserAgent by remember { mutableStateOf<String?>(null) }
    var isDesktopMode by remember { mutableStateOf(false) }
    var pendingSslHandler by remember { mutableStateOf<SslErrorHandler?>(null) }

    var showPreviewMode by remember { mutableStateOf(false) }
    var matchedAdapterName by remember { mutableStateOf("") }
    val previewDrafts = remember { mutableStateListOf<ParsedCourseDraft>() }
    var parseErrorDialogMsg by remember { mutableStateOf<String?>(null) }
    var editingDraftIndex by remember { mutableStateOf<Int?>(null) }
    var showOverwriteConfirmDialog by remember { mutableStateOf(false) }
    var showNewTimetableDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = showPreviewMode || (webViewRef?.canGoBack() == true)) {
        if (showPreviewMode) {
            showPreviewMode = false
        } else if (webViewRef?.canGoBack() == true) {
            webViewRef?.goBack()
        }
    }

    fun applyUserAgentAndReload(targetDesktop: Boolean) {
        isDesktopMode = targetDesktop
        val wv = webViewRef
        if (wv != null) {
            wv.settings.userAgentString = if (targetDesktop) {
                DESKTOP_USER_AGENT
            } else {
                cleanMobileUserAgent ?: sanitizeMobileUserAgent(wv.settings.userAgentString)
            }
            wv.settings.useWideViewPort = true
            wv.settings.loadWithOverviewMode = true
            if (activeUrl != null) {
                webError = null
                wv.reload()
            }
        }
        Toast.makeText(
            context,
            if (targetDesktop) "已切换为桌面版网页" else "已切换为移动版网页",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun navigateToInputUrl() {
        isOnline = checkNetworkAvailable(context)
        if (!isOnline) {
            webError = "当前设备处于离线状态，无法连接教务系统。请连接网络后重试。"
            return
        }
        val trimmed = urlInput.trim()
        if (trimmed.isEmpty()) {
            Toast.makeText(context, "请先输入学校教务系统网址", Toast.LENGTH_SHORT).show()
            return
        }
        val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        urlInput = normalized
        webError = null
        activeUrl = normalized
        webViewRef?.loadUrl(normalized)
    }

    fun refreshCurrentPage() {
        isOnline = checkNetworkAvailable(context)
        if (!isOnline) {
            webError = "当前设备处于离线状态，无法刷新页面。"
            return
        }
        webError = null
        val wv = webViewRef
        if (wv != null && activeUrl != null) {
            wv.reload()
        } else if (urlInput.isNotBlank()) {
            navigateToInputUrl()
        } else {
            Toast.makeText(context, "请先输入网址并前往", Toast.LENGTH_SHORT).show()
        }
    }

    fun triggerDomParse() {
        val wv = webViewRef
        if (wv == null || activeUrl == null) {
            parseErrorDialogMsg = "请先在上方输入学校教务系统网址，完成登录并打开个人课表页面后再点击解析。"
            return
        }
        wv.evaluateJavascript(EduSystemParser.DOM_EXTRACT_JS) { rawResult ->
            val result = EduSystemParser.parseFromWebViewResult(rawResult)
            if (result.courses.isEmpty()) {
                parseErrorDialogMsg = result.errorMessage ?: "未能解析到课程数据。"
            } else {
                matchedAdapterName = result.adapterName
                previewDrafts.clear()
                previewDrafts.addAll(result.courses)
                showPreviewMode = true
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingSslHandler?.cancel()
            pendingSslHandler = null
            webViewRef?.stopLoading()
            webViewRef?.destroy()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (showPreviewMode) "导入预览 (${previewDrafts.size}条)" else "教务导入",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { if (showPreviewMode) showPreviewMode = false else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (!showPreviewMode) {
                        IconButton(onClick = { refreshCurrentPage() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新网页")
                        }
                        IconButton(onClick = { applyUserAgentAndReload(!isDesktopMode) }) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isDesktopMode) MaterialTheme.colorScheme.primaryContainer
                                        else Color.Transparent
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DesktopWindows,
                                    contentDescription = if (isDesktopMode) "关闭桌面版" else "切换桌面版网页",
                                    tint = if (isDesktopMode) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val target = urlInput.trim().ifBlank { activeUrl.orEmpty() }
                                if (target.isBlank()) {
                                    Toast.makeText(context, "请先输入教务系统网址", Toast.LENGTH_SHORT).show()
                                } else {
                                    val full = if (target.startsWith("http")) target else "https://$target"
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(full)))
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "无法打开外部浏览器", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = "外部浏览器打开")
                        }
                        IconButton(onClick = { triggerDomParse() }) {
                            Icon(Icons.Default.Download, contentDescription = "解析当前页课表")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (showPreviewMode) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = "识别引擎：$matchedAdapterName · 可点击编辑或删除条目，导入前将自动备份原课表",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(previewDrafts, key = { _, item -> item.tempId }) { idx, draft ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(draft.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    val dayStr = DAY_NAMES.getOrElse(draft.dayOfWeek - 1) { "周一" }
                                    val weekStr = if (draft.weeks.isEmpty()) "1-16周" else "${draft.weeks.first()}-${draft.weeks.last()}周"
                                    Text(
                                        text = "$dayStr 第${draft.startPeriod}-${draft.endPeriod}节 · $weekStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${draft.location.ifBlank { "未识别地点" }} · ${draft.teacher.ifBlank { "未识别教师" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { editingDraftIndex = idx }) {
                                    Icon(Icons.Default.Edit, contentDescription = "修改")
                                }
                                IconButton(onClick = { previewDrafts.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "移除", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showOverwriteConfirmDialog = true },
                        enabled = previewDrafts.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("覆盖当前课表") }
                    Button(
                        onClick = { showNewTimetableDialog = true },
                        enabled = previewDrafts.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("创建新课表") }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (urlInput.isEmpty()) {
                                Text(
                                    text = "输入教务网址，如 jw.xxx.edu.cn",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(onGo = { navigateToInputUrl() }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (urlInput.isNotEmpty()) {
                            IconButton(
                                onClick = { urlInput = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "清空网址",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { navigateToInputUrl() },
                        modifier = Modifier.height(36.dp),
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                    ) {
                        Text("前往", fontSize = 13.sp)
                    }
                }

                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                }

                if (!isOnline || webError != null) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(
                                text = webError ?: "当前处于离线状态，无法访问教务系统。连接网络后点击重试即可。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { refreshCurrentPage() }) {
                                Icon(Icons.Default.Refresh, contentDescription = "重试")
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (activeUrl == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("本地安全教务导入说明", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "1. 在上方输入学校教务系统网址并点击「前往」\n" +
                                        "2. 若一网通办/教务页面排版异常，建议先点顶部电脑图标切换「桌面版网页」\n" +
                                        "3. 登录后打开个人课表页，点击下方或右上角解析按钮即可\n\n" +
                                        "隐私承诺：本应用绝不保存教务账号密码，绝不向任何第三方服务器上传数据。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    val sanitized = sanitizeMobileUserAgent(settings.userAgentString)
                                    cleanMobileUserAgent = sanitized
                                    settings.userAgentString = if (isDesktopMode) DESKTOP_USER_AGENT else sanitized

                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.databaseEnabled = true
                                    settings.allowContentAccess = true
                                    settings.allowFileAccess = true
                                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    settings.javaScriptCanOpenWindowsAutomatically = true
                                    settings.setSupportMultipleWindows(true)
                                    @Suppress("DEPRECATION")
                                    settings.savePassword = false
                                    settings.saveFormData = false

                                    val cookieManager = CookieManager.getInstance()
                                    cookieManager.setAcceptCookie(true)
                                    cookieManager.setAcceptThirdPartyCookies(this, true)

                                    val mainWebView = this
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val uri = request?.url ?: return false
                                            val scheme = uri.scheme?.lowercase() ?: ""
                                            return scheme != "http" && scheme != "https"
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            if (!url.isNullOrBlank()) urlInput = url
                                            webError = null
                                            CookieManager.getInstance().flush()
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                isOnline = checkNetworkAvailable(ctx)
                                                webError = if (!isOnline) {
                                                    "当前无网络连接，无法加载教务系统页面。"
                                                } else {
                                                    "网页加载失败（${error?.description ?: "网络异常"}），可尝试刷新或切换桌面版。"
                                                }
                                            }
                                        }

                                        override fun onReceivedSslError(
                                            view: WebView?,
                                            handler: SslErrorHandler?,
                                            error: SslError?
                                        ) {
                                            if (handler != null) {
                                                pendingSslHandler = handler
                                            }
                                        }
                                    }

                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            loadProgress = newProgress
                                        }

                                        override fun onCreateWindow(
                                            view: WebView?,
                                            isDialog: Boolean,
                                            isUserGesture: Boolean,
                                            resultMsg: Message?
                                        ): Boolean {
                                            val tempWebView = WebView(ctx)
                                            tempWebView.webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                    v: WebView?,
                                                    request: WebResourceRequest?
                                                ): Boolean {
                                                    val targetUrl = request?.url?.toString()
                                                    if (!targetUrl.isNullOrBlank() &&
                                                        (targetUrl.startsWith("http://") || targetUrl.startsWith("https://"))
                                                    ) {
                                                        mainWebView.loadUrl(targetUrl)
                                                    }
                                                    tempWebView.destroy()
                                                    return true
                                                }
                                            }
                                            val transport = resultMsg?.obj as? WebView.WebViewTransport
                                            transport?.webView = tempWebView
                                            resultMsg?.sendToTarget()
                                            return true
                                        }
                                    }
                                    webViewRef = this
                                    loadUrl(activeUrl!!)
                                }
                            }
                        )
                    }
                }

                if (activeUrl != null) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isDesktopMode) "桌面版模式 · 打开课表页后点击解析" else "移动版模式 · 打开课表页后点击解析",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { triggerDomParse() },
                            modifier = Modifier.height(36.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("解析课表", fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }

    val sslHandler = pendingSslHandler
    if (sslHandler != null) {
        AlertDialog(
            onDismissRequest = {
                sslHandler.cancel()
                pendingSslHandler = null
            },
            title = { Text("校园网安全证书提示") },
            text = { Text("当前教务页面的 HTTPS 证书未通过系统默认校验（部分校园内网常见）。确认是本校教务系统后再继续访问。") },
            confirmButton = {
                Button(
                    onClick = {
                        sslHandler.proceed()
                        pendingSslHandler = null
                    }
                ) { Text("继续访问") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        sslHandler.cancel()
                        pendingSslHandler = null
                    }
                ) { Text("取消") }
            }
        )
    }

    val errMsg = parseErrorDialogMsg
    if (errMsg != null) {
        AlertDialog(
            onDismissRequest = { parseErrorDialogMsg = null },
            title = { Text("课表解析提示") },
            text = { Text(errMsg) },
            confirmButton = { TextButton(onClick = { parseErrorDialogMsg = null }) { Text("知道了") } }
        )
    }

    val editIdx = editingDraftIndex
    if (editIdx != null && editIdx in previewDrafts.indices) {
        EditDraftDialog(
            draft = previewDrafts[editIdx],
            onDismiss = { editingDraftIndex = null },
            onSave = { updated ->
                previewDrafts[editIdx] = updated
                editingDraftIndex = null
            }
        )
    }

    if (showOverwriteConfirmDialog) {
        var mergeAttendance by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showOverwriteConfirmDialog = false },
            title = { Text("确认覆盖当前课表？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "将使用解析出的 ${previewDrafts.size} 条课程记录覆盖「$currentTimetableName」中的原有课程。\n\n" +
                                "系统会在覆盖前自动创建一次完整版本备份，随时可在全局设置中恢复。"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .clickable { mergeAttendance = !mergeAttendance }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = mergeAttendance,
                            onCheckedChange = { mergeAttendance = it }
                        )
                        Column(modifier = Modifier.padding(end = 6.dp)) {
                            Text(
                                text = "合并原有考勤与请假数据",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "自动识别相同时间与地点的课程，保留旷课与请假标记",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showOverwriteConfirmDialog = false
                        onImportOverwriteCurrent(previewDrafts.toList(), mergeAttendance) { ok, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            if (ok) onBack()
                        }
                    }
                ) { Text("确认覆盖") }
            },
            dismissButton = {
                TextButton(onClick = { showOverwriteConfirmDialog = false }) { Text("取消") }
            }
        )
    }

    if (showNewTimetableDialog) {
        var newTableName by remember { mutableStateOf("导入课表") }
        AlertDialog(
            onDismissRequest = { showNewTimetableDialog = false },
            title = { Text("创建新课表并导入") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("将新建一个课表并切换为当前课表，原课表数据将完整保留。")
                    OutlinedTextField(
                        value = newTableName,
                        onValueChange = { newTableName = it },
                        label = { Text("新课表名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = newTableName.trim().ifBlank { "导入课表" }
                        showNewTimetableDialog = false
                        onImportAsNewTimetable(finalName, previewDrafts.toList()) { ok, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            if (ok) onBack()
                        }
                    }
                ) { Text("确认创建") }
            },
            dismissButton = {
                TextButton(onClick = { showNewTimetableDialog = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun EditDraftDialog(
    draft: ParsedCourseDraft,
    onDismiss: () -> Unit,
    onSave: (ParsedCourseDraft) -> Unit
) {
    var name by remember { mutableStateOf(draft.name) }
    var teacher by remember { mutableStateOf(draft.teacher) }
    var location by remember { mutableStateOf(draft.location) }
    var dayText by remember { mutableStateOf(draft.dayOfWeek.toString()) }
    var startText by remember { mutableStateOf(draft.startPeriod.toString()) }
    var endText by remember { mutableStateOf(draft.endPeriod.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑解析课程") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("课程名称") }, singleLine = true)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("上课地点") }, singleLine = true)
                OutlinedTextField(value = teacher, onValueChange = { teacher = it }, label = { Text("任课教师") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dayText,
                        onValueChange = { dayText = it.filter(Char::isDigit).take(1) },
                        label = { Text("周几(1-7)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { startText = it.filter(Char::isDigit).take(2) },
                        label = { Text("起节") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endText,
                        onValueChange = { endText = it.filter(Char::isDigit).take(2) },
                        label = { Text("止节") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val d = (dayText.toIntOrNull() ?: draft.dayOfWeek).coerceIn(1, 7)
                    val s = (startText.toIntOrNull() ?: draft.startPeriod).coerceIn(1, 16)
                    val e = (endText.toIntOrNull() ?: draft.endPeriod).coerceIn(s, 16)
                    onSave(
                        draft.copy(
                            name = name.trim().ifBlank { draft.name },
                            teacher = teacher.trim(),
                            location = location.trim(),
                            dayOfWeek = d,
                            startPeriod = s,
                            endPeriod = e
                        )
                    )
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun checkNetworkAvailable(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Exception) {
        false
    }
}