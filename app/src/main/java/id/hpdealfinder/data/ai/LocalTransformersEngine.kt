package id.hpdealfinder.data.ai

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "LocalTransformers"
private const val ASSET_PAGE_URL = "https://appassets.androidplatform.net/assets/ai_classifier.html"

enum class LocalModelOption(
    val id: String,
    val label: String,
    val description: String
) {
    MDEBERTA_NLI(
        id = "Xenova/mDeBERTa-v3-base-xnli-multilingual-nli-2mil7",
        label = "mDeBERTa-v3 NLI Multilingual (Akurat)",
        description = "Memahami konteks & maksud bahasa Indonesia + gaul secara zero-shot (~270MB sekali unduh)"
    ),
    MULTILINGUAL_E5(
        id = "Xenova/multilingual-e5-small",
        label = "Multilingual E5 Small (Cepat & Otomatis)",
        description = "Embedding semantik cepat untuk HP Android (~33MB q8 sekali unduh)"
    );

    companion object {
        fun fromId(id: String?): LocalModelOption =
            entries.firstOrNull { it.id == id } ?: MULTILINGUAL_E5
    }
}

sealed interface LocalModelStatus {
    data object Idle : LocalModelStatus
    data class Downloading(val modelId: String, val fileName: String, val percent: Int) : LocalModelStatus
    data class Processing(val modelId: String, val message: String) : LocalModelStatus
    data class Ready(val modelId: String) : LocalModelStatus
    data class Error(val message: String) : LocalModelStatus
}

data class LocalClassificationResult(
    val modelId: String,
    val isPromo: Boolean,
    val relevanceScore: Int,
    val bestCapability: String,
    val category: String,
    val effortLevel: String,
    val detectedCapabilities: List<String>,
    val validityIntent: String
)

class LocalTransformersEngine private constructor(private val appContext: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val mutex = Mutex()
    private val pendingRequests = ConcurrentHashMap<String, CompletableDeferred<String>>()

    @Volatile
    private var engineReadyDeferred = CompletableDeferred<Unit>()
    private var webView: WebView? = null

    private val _modelStatus = MutableStateFlow<LocalModelStatus>(LocalModelStatus.Idle)
    val modelStatus: StateFlow<LocalModelStatus> = _modelStatus.asStateFlow()

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWebViewInitialized() {
        if (webView != null) return
        if (engineReadyDeferred.isCompleted) {
            engineReadyDeferred = CompletableDeferred()
        }
        try {
            val assetLoader = WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(appContext))
                .build()

            val wv = WebView(appContext).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                addJavascriptInterface(Bridge(), "AndroidBridge")
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            Log.w(TAG, "WebView JS error: ${consoleMessage.message()}")
                        }
                        return super.onConsoleMessage(consoleMessage)
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        return assetLoader.shouldInterceptRequest(request.url)
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?
                    ): Boolean {
                        Log.w(TAG, "WebView render process gone, resetting engine")
                        webView = null
                        engineReadyDeferred = CompletableDeferred()
                        _modelStatus.value = LocalModelStatus.Idle
                        return true
                    }
                }
                loadUrl(ASSET_PAGE_URL)
            }
            webView = wv
        } catch (t: Throwable) {
            Log.e(TAG, "WebView initialization failed", t)
            _modelStatus.value = LocalModelStatus.Error(
                t.localizedMessage ?: "WebView tidak tersedia untuk engine lokal."
            )
            if (!engineReadyDeferred.isCompleted) {
                engineReadyDeferred.completeExceptionally(t)
            }
        }
    }

    private suspend fun awaitEngineReady() {
        mainHandler.post { ensureWebViewInitialized() }
        withTimeout(30_000L) {
            engineReadyDeferred.await()
        }
    }

    suspend fun preloadModel(modelOption: LocalModelOption): Result<Unit> = mutex.withLock {
        val reqId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingRequests[reqId] = deferred

        return try {
            awaitEngineReady()
            mainHandler.post {
                val safeModel = JSONObject.quote(modelOption.id)
                val safeId = JSONObject.quote(reqId)
                webView?.evaluateJavascript("window.preloadLocalModel($safeId, $safeModel);", null)
            }
            withTimeout(240_000L) {
                deferred.await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            pendingRequests.remove(reqId)
            Log.e(TAG, "Preload model failed", e)
            _modelStatus.value = LocalModelStatus.Error(
                e.localizedMessage ?: "Gagal mengunduh model Transformers.js."
            )
            Result.failure(e)
        }
    }

    suspend fun classifyPost(
        text: String,
        modelOption: LocalModelOption
    ): Result<LocalClassificationResult> = mutex.withLock {
        val reqId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingRequests[reqId] = deferred

        return try {
            awaitEngineReady()
            mainHandler.post {
                val safeId = JSONObject.quote(reqId)
                val safeModel = JSONObject.quote(modelOption.id)
                val safeText = JSONObject.quote(text)
                webView?.evaluateJavascript(
                    "window.classifyPostLocal($safeId, $safeModel, $safeText);",
                    null
                )
            }

            val rawJson = withTimeout(240_000L) {
                deferred.await()
            }

            val obj = JSONObject(rawJson)
            val capsArr = obj.optJSONArray("detectedCapabilities")
            val caps = buildList {
                if (capsArr != null) {
                    for (i in 0 until capsArr.length()) {
                        val c = capsArr.optString(i).trim()
                        if (c.isNotEmpty()) add(c)
                    }
                }
            }

            Result.success(
                LocalClassificationResult(
                    modelId = obj.optString("modelId", modelOption.id),
                    isPromo = obj.optBoolean("isPromo", false),
                    relevanceScore = obj.optInt("relevanceScore", 0),
                    bestCapability = obj.optString("bestCapability", "BARANG_GRATIS"),
                    category = obj.optString("category", "FREEBIES"),
                    effortLevel = obj.optString("effortLevel", "MODAL_REVIEW"),
                    detectedCapabilities = caps,
                    validityIntent = obj.optString("validityIntent", "PERLU_VERIFIKASI")
                )
            )
        } catch (e: Exception) {
            pendingRequests.remove(reqId)
            Log.e(TAG, "Local Transformers.js classification failed", e)
            _modelStatus.value = LocalModelStatus.Error(
                e.localizedMessage ?: "Gagal menjalankan klasifikasi lokal di browser."
            )
            Result.failure(e)
        }
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onEngineScriptReady() {
            if (!engineReadyDeferred.isCompleted) {
                engineReadyDeferred.complete(Unit)
            }
        }

        @JavascriptInterface
        fun onModelProgress(stage: String, modelId: String, file: String, percent: Int) {
            when (stage) {
                "DOWNLOADING" -> {
                    _modelStatus.value = LocalModelStatus.Downloading(modelId, file, percent)
                }
                "PROCESSING" -> {
                    _modelStatus.value = LocalModelStatus.Processing(modelId, file)
                }
                "READY" -> {
                    _modelStatus.value = LocalModelStatus.Ready(modelId)
                }
                "ERROR" -> {
                    _modelStatus.value = LocalModelStatus.Error(file)
                }
            }
        }

        @JavascriptInterface
        fun onClassificationResult(requestId: String, jsonResult: String) {
            pendingRequests.remove(requestId)?.complete(jsonResult)
        }

        @JavascriptInterface
        fun onClassificationError(requestId: String, errorMsg: String) {
            pendingRequests.remove(requestId)?.completeExceptionally(IllegalStateException(errorMsg))
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: LocalTransformersEngine? = null

        fun getInstance(context: Context): LocalTransformersEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: LocalTransformersEngine(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }
}
