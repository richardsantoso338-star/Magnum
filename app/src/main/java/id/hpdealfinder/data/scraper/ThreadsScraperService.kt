package id.hpdealfinder.data.scraper

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import id.hpdealfinder.data.MallHuntConstants
import id.hpdealfinder.data.local.DEFAULT_THREADS_HANDLES_CSV
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val TAG = "ThreadsScraper"

data class RawThreadPost(
    val postId: String,
    val author: String,
    val text: String,
    val postUrl: String,
    val publishedAtIso: String,
    val sourceMethod: String,
    val takenAtMillis: Long = 0L,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val repostCount: Int = 0,
    val imageUrls: List<String> = emptyList(),
    val videoUrl: String? = null,
    val authorAvatarUrl: String? = null,
    val isAuthorVerified: Boolean = false,
    val sourceChannel: String = "PUBLIC",
    val authorReplyNote: String? = null
)

data class ScrapeResult(
    val posts: List<RawThreadPost>,
    val diagnosticMessage: String
)

data class ScraperConfig(
    val monitoredHandles: List<String> = emptyList(),
    val externalScraperBridgeUrl: String = "",
    val officialThreadsToken: String = "",
    val activeAccountHandle: String? = null,
    val activeCookieHeader: String? = null
)

/**
 * Genuine automatic public + logged-in Threads scraper (NO fake or hardcoded sample posts).
 * Uses verified Chrome Sec-Fetch headers against threads.com (fast parallel pool),
 * active account cookies (Home / Following / My Profile), optional external scraper bridge, and Bing RSS.
 */
class ThreadsScraperService(private val context: Context? = null) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun isNetworkAvailable(): Boolean {
        val ctx = context ?: return true
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun getThreadsSessionCookie(overrideCookie: String? = null): String? {
        if (!overrideCookie.isNullOrBlank()) return overrideCookie.trim()
        if (context == null) return null
        return runCatching {
            val cm = android.webkit.CookieManager.getInstance()
            val cookie = cm.getCookie("https://www.threads.com")
                ?: cm.getCookie("https://www.threads.net")
            cookie?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun isThreadsLoggedIn(overrideCookie: String? = null): Boolean {
        val cookie = getThreadsSessionCookie(overrideCookie).orEmpty()
        return cookie.contains("sessionid=") || cookie.contains("ds_user_id=")
    }

    fun fetchPublicPosts(
        config: ScraperConfig,
        searchKeyword: String? = null
    ): Result<ScrapeResult> {
        if (!isNetworkAvailable()) {
            return Result.failure(
                IllegalStateException("Koneksi internet tidak tersedia. Gagal mengambil postingan Threads.")
            )
        }

        val collected = linkedMapOf<String, RawThreadPost>()
        val notes = mutableListOf<String>()

        // 1. External threads-scraper bridge (optional user-hosted scraper)
        val bridgeUrl = config.externalScraperBridgeUrl.trim()
        if (bridgeUrl.isNotEmpty()) {
            fetchFromScraperBridge(bridgeUrl, searchKeyword).onSuccess { list ->
                list.forEach { collected[it.postId] = it }
                notes.add("Scraper Bridge: ${list.size}")
            }.onFailure { err ->
                notes.add("Scraper Bridge gagal: ${err.localizedMessage}")
            }
        }

        // 2. Official Threads Graph API (optional token)
        val token = config.officialThreadsToken.trim()
        if (token.isNotEmpty()) {
            val kw = searchKeyword?.takeIf { it.isNotBlank() } ?: "gratis mall"
            fetchFromOfficialThreadsApi(token, kw).onSuccess { list ->
                list.forEach { collected[it.postId] = it }
                notes.add("Threads API: ${list.size}")
            }.onFailure { err ->
                notes.add("Threads API gagal: ${err.localizedMessage}")
            }
        }

        val sessionCookie = getThreadsSessionCookie(config.activeCookieHeader)
        val hasPersonalSession = isThreadsLoggedIn(sessionCookie)
        val activeHandle = config.activeAccountHandle?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }

        // Rotate through curated handles across refreshes (up to 10 per cycle) to avoid OOM on mobile heaps
        val rawNormalizedHandles = config.monitoredHandles
            .ifEmpty { DEFAULT_THREADS_HANDLES_CSV.split(",") }
            .mapNotNull { normalizeHandleInput(it) }
            .distinct()
        val normalizedHandles = if (rawNormalizedHandles.size > 10) {
            val offset = ((System.currentTimeMillis() / 60_000L) % rawNormalizedHandles.size).toInt()
            (rawNormalizedHandles.drop(offset) + rawNormalizedHandles.take(offset)).take(10)
        } else {
            rawNormalizedHandles
        }

        val searchTags = buildList {
            if (!searchKeyword.isNullOrBlank()) {
                add(searchKeyword.trim())
            }
            addAll(
                listOf(
                    "promo", "gratis", "diskon", "voucher",
                    "mall", "event", "giveaway", "freebies"
                )
            )
        }.distinct().take(6)

        val pool = Executors.newFixedThreadPool(3)
        try {
            val personalFutures = if (hasPersonalSession) {
                buildList {
                    add(
                        pool.submit(Callable {
                            "PERSONAL_FEED" to fetchFromPublicThreadsUrl(
                                url = "https://www.threads.com/",
                                fallbackAuthor = activeHandle?.let { "@$it" } ?: "@threads",
                                overrideCookie = sessionCookie,
                                sourceChannel = "PERSONAL_FEED"
                            )
                        })
                    )
                    add(
                        pool.submit(Callable {
                            "FOLLOWING" to fetchFromPublicThreadsUrl(
                                url = "https://www.threads.com/following",
                                fallbackAuthor = "@following",
                                overrideCookie = sessionCookie,
                                sourceChannel = "FOLLOWING"
                            )
                        })
                    )
                    if (activeHandle != null) {
                        add(
                            pool.submit(Callable {
                                "MY_PROFILE" to fetchFromPublicThreadsUrl(
                                    url = "https://www.threads.com/@$activeHandle",
                                    fallbackAuthor = "@$activeHandle",
                                    overrideCookie = sessionCookie,
                                    sourceChannel = "MY_PROFILE"
                                )
                            })
                        )
                    }
                }
            } else {
                emptyList()
            }

            val profileFutures = normalizedHandles.map { handle ->
                pool.submit(Callable {
                    val url = "https://www.threads.com/@$handle"
                    val channel = if (activeHandle != null && handle.equals(activeHandle, ignoreCase = true)) {
                        "MY_PROFILE"
                    } else {
                        "CURATED"
                    }
                    handle to fetchFromPublicThreadsUrl(
                        url = url,
                        fallbackAuthor = "@$handle",
                        overrideCookie = sessionCookie,
                        sourceChannel = channel
                    )
                })
            }
            val recentKeywords = if (!searchKeyword.isNullOrBlank()) {
                listOf(searchKeyword.trim(), "promo", "gratis", "mall")
            } else {
                listOf("promo", "gratis", "mall", "diskon")
            }.distinct()

            val tagFutures = (
                recentKeywords.map { tag ->
                    val encoded = URLEncoder.encode(tag, "UTF-8")
                    tag to "https://www.threads.com/search?q=$encoded&serp_type=default&filter=recent"
                } + searchTags.map { tag ->
                    val encoded = URLEncoder.encode(tag, "UTF-8")
                    tag to "https://www.threads.com/search?q=$encoded&serp_type=tags"
                }
            ).distinctBy { it.second }.map { (tag, url) ->
                pool.submit(Callable {
                    tag to fetchFromPublicThreadsUrl(
                        url = url,
                        fallbackAuthor = "@threads",
                        overrideCookie = sessionCookie,
                        sourceChannel = "PUBLIC"
                    )
                })
            }

            var personalCount = 0
            for (future in personalFutures) {
                val (_, res) = runCatching { future.get(12, TimeUnit.SECONDS) }.getOrNull() ?: continue
                res.onSuccess { list ->
                    if (list.isNotEmpty()) {
                        list.forEach { collected[it.postId] = it }
                        personalCount += list.size
                    }
                }
            }

            var activeAccounts = 0
            var profilePostCount = 0
            for (future in profileFutures) {
                val (_, res) = runCatching { future.get(12, TimeUnit.SECONDS) }.getOrNull() ?: continue
                res.onSuccess { list ->
                    if (list.isNotEmpty()) {
                        activeAccounts++
                        list.forEach { collected.putIfAbsent(it.postId, it) }
                        profilePostCount += list.size
                    }
                }
            }

            var tagPostCount = 0
            for (future in tagFutures) {
                val (_, res) = runCatching { future.get(12, TimeUnit.SECONDS) }.getOrNull() ?: continue
                res.onSuccess { list ->
                    if (list.isNotEmpty()) {
                        list.forEach { collected.putIfAbsent(it.postId, it) }
                        tagPostCount += list.size
                    }
                }
            }

            if (personalCount > 0) {
                notes.add("Threads-ku ($personalCount post)")
            }
            if (profilePostCount > 0) {
                notes.add("$activeAccounts akun ($profilePostCount post)")
            }
            if (tagPostCount > 0) {
                notes.add("Tag publik ($tagPostCount post)")
            }
            if (personalCount == 0 && profilePostCount == 0 && tagPostCount == 0) {
                notes.add("Threads belum merespons postingan")
            }
        } finally {
            pool.shutdownNow()
        }

        // 4. Supplementary Bing RSS discovery only if Threads direct scrape returned very few results
        if (collected.size < 5) {
            val bingQuery = if (!searchKeyword.isNullOrBlank()) {
                "site:threads.com $searchKeyword"
            } else {
                "site:threads.com promo gratis mall indonesia"
            }
            val bingPosts = fetchBingRssThreads(bingQuery)
            if (bingPosts.isNotEmpty()) {
                bingPosts.forEach { collected.putIfAbsent(it.postId, it) }
                notes.add("Indeks Web: ${bingPosts.size}")
            }
        }

        if (collected.isEmpty()) {
            val reason = if (notes.isNotEmpty()) {
                "Belum ada postingan Threads publik yang berhasil diambil (${notes.joinToString("; ")}). Pastikan koneksi lancar atau tempel link Threads di + Ringkas."
            } else {
                "Tidak ada postingan Threads publik yang ditemukan saat ini."
            }
            return Result.failure(IllegalStateException(reason))
        }

        val deduplicated = deduplicatePosts(collected.values.toList())

        return Result.success(
            ScrapeResult(
                posts = deduplicated,
                diagnosticMessage = notes.joinToString(" · ").ifEmpty { "${deduplicated.size} postingan Threads" }
            )
        )
    }

    fun fetchSinglePublicPostUrl(url: String): Result<List<RawThreadPost>> {
        if (!isNetworkAvailable()) {
            return Result.failure(
                IllegalStateException("Koneksi internet tidak tersedia untuk mengambil tautan Threads.")
            )
        }
        val normalized = url.trim().replace("https://www.threads.net/", "https://www.threads.com/")
            .replace("https://threads.net/", "https://www.threads.com/")
        return fetchFromPublicThreadsUrl(normalized, fallbackAuthor = extractAuthorFromThreadsUrl(normalized))
    }

    private fun normalizeHandleInput(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.contains("threads.net/") || trimmed.contains("threads.com/")) {
            val match = Regex("threads\\.(?:net|com)/@([A-Za-z0-9._]+)").find(trimmed)
            return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        }
        return trimmed.removePrefix("@").trim().takeIf { it.isNotBlank() }
    }

    private fun fetchBingRssThreads(query: String): List<RawThreadPost> {
        return try {
            val url = "https://www.bing.com/search?q=${URLEncoder.encode(query, "UTF-8")}&format=rss"
            val req = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                )
                .header("Accept", "application/rss+xml, application/xml, text/xml;q=0.9")
                .header("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val xml = resp.body?.string().orEmpty()
                if (xml.isBlank()) return emptyList()

                val doc = Jsoup.parse(xml, "", Parser.xmlParser())
                val items = doc.select("item")
                buildList {
                    for (el in items) {
                        val link = el.selectFirst("link")?.text()?.trim().orEmpty()
                        if (!isThreadsUrl(link)) continue
                        val title = Jsoup.parse(el.selectFirst("title")?.text().orEmpty()).text().trim()
                        val desc = Jsoup.parse(el.selectFirst("description")?.text().orEmpty()).text().trim()
                        val pubDateRaw = el.selectFirst("pubDate")?.text()?.trim().orEmpty()
                        val combined = listOf(title, desc)
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString(" — ")
                            .trim()
                        if (combined.length < 20) continue

                        val millis = parseRfcDateToMillis(pubDateRaw)
                        add(
                            RawThreadPost(
                                postId = "bing_${link.hashCode()}",
                                author = extractAuthorFromThreadsUrl(link),
                                text = combined,
                                postUrl = link,
                                publishedAtIso = MallHuntConstants.currentWibDateIso(
                                    if (millis > 0L) millis else System.currentTimeMillis()
                                ),
                                sourceMethod = "Threads (Indeks Bing)",
                                takenAtMillis = millis
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Bing RSS Threads query failed: ${e.message}")
            emptyList()
        }
    }

    private fun isThreadsUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return lower.startsWith("http") && (lower.contains("threads.net/") || lower.contains("threads.com/"))
    }

    private fun extractAuthorFromThreadsUrl(url: String): String {
        val match = Regex("threads\\.(?:net|com)/@([A-Za-z0-9._]+)").find(url)
        val handle = match?.groupValues?.getOrNull(1)
        return if (!handle.isNullOrBlank()) "@$handle" else "@threads"
    }

    private fun parseRfcDateToMillis(raw: String): Long {
        if (raw.isBlank()) return 0L
        val formats = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss z"
        )
        for (pattern in formats) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).parse(raw)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }

    private fun fetchFromScraperBridge(bridgeUrl: String, query: String?): Result<List<RawThreadPost>> {
        return try {
            val targetUrl = if (!query.isNullOrBlank() && !bridgeUrl.contains("q=")) {
                val sep = if (bridgeUrl.contains("?")) "&" else "?"
                "$bridgeUrl${sep}q=${URLEncoder.encode(query, "UTF-8")}"
            } else {
                bridgeUrl
            }

            val req = Request.Builder()
                .url(targetUrl)
                .header("Accept", "application/json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                val raw = resp.body?.string().orEmpty().trim()
                if (raw.isEmpty()) return Result.success(emptyList())

                val jsonArray = when {
                    raw.startsWith("[") -> JSONArray(raw)
                    raw.startsWith("{") -> {
                        val obj = JSONObject(raw)
                        obj.optJSONArray("items")
                            ?: obj.optJSONArray("data")
                            ?: obj.optJSONArray("posts")
                            ?: JSONArray()
                    }
                    else -> JSONArray()
                }

                val parsed = buildList {
                    for (i in 0 until jsonArray.length()) {
                        val item = jsonArray.optJSONObject(i) ?: continue
                        val text = item.optString("text")
                            .ifBlank { item.optString("caption") }
                            .ifBlank { item.optString("content") }
                            .trim()
                        if (text.isEmpty()) continue
                        val postUrl = item.optString("post_url")
                            .ifBlank { item.optString("permalink") }
                            .ifBlank { item.optString("url") }
                        val author = item.optString("author")
                            .ifBlank { item.optString("username") }
                            .ifBlank { "threads_user" }
                            .let { if (it.startsWith("@")) it else "@$it" }
                        val id = item.optString("post_id")
                            .ifBlank { item.optString("id") }
                            .ifBlank { postUrl.ifBlank { "bridge_${text.hashCode()}" } }
                        val published = item.optString("published_at")
                            .ifBlank { item.optString("timestamp") }
                            .ifBlank { MallHuntConstants.currentWibDateIso() }

                        add(
                            RawThreadPost(
                                postId = id,
                                author = author,
                                text = text,
                                postUrl = postUrl,
                                publishedAtIso = published,
                                sourceMethod = "threads-scraper"
                            )
                        )
                    }
                }
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Scraper bridge error", e)
            Result.failure(e)
        }
    }

    private fun fetchFromOfficialThreadsApi(token: String, query: String): Result<List<RawThreadPost>> {
        return try {
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val encodedToken = URLEncoder.encode(token, "UTF-8")
            val url = "https://graph.threads.net/v1.0/keyword_search?q=$encodedQ&search_type=TOP&fields=id,text,username,permalink,timestamp&access_token=$encodedToken"

            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                val body = resp.body?.string().orEmpty()
                val data = JSONObject(body).optJSONArray("data") ?: JSONArray()
                val out = buildList {
                    for (i in 0 until data.length()) {
                        val d = data.optJSONObject(i) ?: continue
                        val text = d.optString("text").trim()
                        if (text.isEmpty()) continue
                        val username = d.optString("username").trim()
                        add(
                            RawThreadPost(
                                postId = d.optString("id"),
                                author = if (username.isNotEmpty()) "@$username" else "@threads",
                                text = text,
                                postUrl = d.optString("permalink"),
                                publishedAtIso = d.optString("timestamp").take(10),
                                sourceMethod = "Threads Graph API"
                            )
                        )
                    }
                }
                Result.success(out)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Official Threads API error", e)
            Result.failure(e)
        }
    }

    private fun fetchFromPublicThreadsUrl(
        url: String,
        fallbackAuthor: String,
        overrideCookie: String? = null,
        sourceChannel: String = "PUBLIC"
    ): Result<List<RawThreadPost>> {
        return try {
            val sessionCookie = getThreadsSessionCookie(overrideCookie)
            val reqBuilder = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                )
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8")
                .header("Cache-Control", "no-cache, no-store, must-revalidate")
                .header("Pragma", "no-cache")
                .header("Sec-Fetch-Dest", "document")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Site", "none")

            if (!sessionCookie.isNullOrBlank()) {
                reqBuilder.header("Cookie", sessionCookie)
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return Result.failure(IllegalStateException("Threads HTTP ${resp.code}"))
                }
                if (resp.request.url.encodedPath.contains("/login")) {
                    return Result.failure(IllegalStateException("Halaman meminta login"))
                }
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) {
                    return Result.failure(IllegalStateException("Respons halaman Threads kosong"))
                }

                val extracted = mutableListOf<RawThreadPost>()

                // 1. Lightweight scan of <script type="application/json"> blocks without full DOM heap overhead
                val scriptOpenMarker = "<script type=\"application/json\""
                var searchFrom = 0
                while (true) {
                    val tagStart = html.indexOf(scriptOpenMarker, startIndex = searchFrom)
                    if (tagStart < 0) break
                    val contentStart = html.indexOf('>', startIndex = tagStart)
                    if (contentStart < 0) break
                    val tagEnd = html.indexOf("</script>", startIndex = contentStart + 1)
                    if (tagEnd < 0) break
                    searchFrom = tagEnd + 9
                    val data = html.substring(contentStart + 1, tagEnd)
                    if (data.contains("text_post_app_info") || data.contains("\"caption\"")) {
                        extractThreadsNodesFromJsonString(data, fallbackAuthor, url, sourceChannel, extracted)
                    }
                }

                // 2. Fallback to OpenGraph meta tags on single public post pages (parse only <head> when possible)
                if (extracted.isEmpty()) {
                    val headSlice = html.substringBefore("</head>", missingDelimiterValue = html.take(32_768))
                    val doc = Jsoup.parse(headSlice)
                    val ogDesc = doc.select("meta[property=og:description]").attr("content").trim()
                    val ogTitle = doc.select("meta[property=og:title]").attr("content").trim()
                    val ogImages = doc.select("meta[property=og:image]")
                        .mapNotNull { it.attr("content").trim().takeIf { u -> u.startsWith("http") } }
                        .distinct()
                    val ogVideo = doc.select("meta[property=og:video:secure_url], meta[property=og:video]")
                        .firstOrNull()?.attr("content")?.trim()?.takeIf { it.startsWith("http") }

                    if (ogDesc.length >= 15 &&
                        !ogDesc.contains("Join Threads", ignoreCase = true) &&
                        !ogDesc.contains("Log in", ignoreCase = true)
                    ) {
                        val author = ogTitle.substringBefore(" (").trim()
                            .let { if (it.startsWith("@")) it else fallbackAuthor.ifBlank { "@threads" } }
                        extracted.add(
                            RawThreadPost(
                                postId = "og_${url.substringBefore('?').hashCode()}",
                                author = author,
                                text = ogDesc,
                                postUrl = url,
                                publishedAtIso = MallHuntConstants.currentWibDateIso(),
                                sourceMethod = "Threads Public Web",
                                takenAtMillis = System.currentTimeMillis(),
                                imageUrls = ogImages,
                                videoUrl = ogVideo,
                                sourceChannel = sourceChannel
                            )
                        )
                    }
                }

                if (extracted.isEmpty()) {
                    Result.failure(
                        IllegalStateException("Halaman Threads tidak memuat postingan publik tanpa login.")
                    )
                } else {
                    Result.success(deduplicatePosts(extracted))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Public Threads fetch failed for $url", e)
            Result.failure(e)
        }
    }

    private fun extractThreadsNodesFromJsonString(
        rawJson: String,
        fallbackAuthor: String,
        pageUrl: String,
        sourceChannel: String,
        out: MutableList<RawThreadPost>
    ) {
        try {
            val root = JSONObject(rawJson)
            walkJson(root, fallbackAuthor, pageUrl, sourceChannel, out, depth = 0)
        } catch (_: Throwable) {
            // Ignore malformed or oversized chunk
        }
    }

    private fun walkJson(
        node: Any?,
        fallbackAuthor: String,
        pageUrl: String,
        sourceChannel: String,
        out: MutableList<RawThreadPost>,
        depth: Int
    ) {
        if (depth > 48) return
        when (node) {
            is JSONObject -> {
                // Capture thread chain replies when thread_items[] exists
                val threadItems = node.optJSONArray("thread_items")
                if (threadItems != null && threadItems.length() > 1) {
                    val firstPostObj = threadItems.optJSONObject(0)?.optJSONObject("post")
                    val secondPostObj = threadItems.optJSONObject(1)?.optJSONObject("post")
                    val replyCaption = secondPostObj?.optJSONObject("caption")?.optString("text")?.trim()
                    if (firstPostObj != null && !replyCaption.isNullOrBlank()) {
                        firstPostObj.put("_attached_reply_note", replyCaption.take(180))
                    }
                }

                val captionText = node.optJSONObject("caption")?.optString("text")?.trim().orEmpty()
                if (captionText.length >= 12) {
                    val code = node.optString("code").trim()
                    val pk = node.optString("pk").ifBlank { node.optString("id") }.trim()
                    val userObj = node.optJSONObject("user")
                    val username = userObj?.optString("username")?.trim()
                        .orEmpty()
                        .ifEmpty { fallbackAuthor.removePrefix("@") }
                    val avatarUrl = userObj?.optString("profile_pic_url")?.trim()?.takeIf { it.startsWith("http") }
                    val verified = userObj?.optBoolean("is_verified", false) ?: false
                    val takenAtSec = node.optLong("taken_at", 0L)
                    val takenAtMs = if (takenAtSec > 0L) takenAtSec * 1000L else 0L
                    val dateIso = if (takenAtMs > 0L) {
                        MallHuntConstants.currentWibDateIso(takenAtMs)
                    } else {
                        MallHuntConstants.currentWibDateIso()
                    }
                    val permalink = if (username.isNotEmpty() && code.isNotEmpty()) {
                        "https://www.threads.com/@$username/post/$code"
                    } else {
                        pageUrl
                    }

                    val likeCount = node.optInt("like_count", 0).coerceAtLeast(0)
                    val infoObj = node.optJSONObject("text_post_app_info")
                    val replyCount = infoObj?.optInt("direct_reply_count", 0)?.coerceAtLeast(0) ?: 0
                    val repostCount = infoObj?.optInt("repost_count", 0)?.coerceAtLeast(0) ?: 0
                    val attachedReply = node.optString("_attached_reply_note").trim().takeIf { it.isNotBlank() }

                    val (images, video) = extractMediaFromPostNode(node)

                    out.add(
                        RawThreadPost(
                            postId = pk.ifEmpty { code.ifEmpty { "th_${captionText.hashCode()}" } },
                            author = if (username.isNotEmpty()) "@$username" else "@threads",
                            text = captionText,
                            postUrl = permalink,
                            publishedAtIso = dateIso,
                            sourceMethod = if (sourceChannel == "PERSONAL_FEED" || sourceChannel == "MY_PROFILE" || sourceChannel == "FOLLOWING") {
                                "Threads-ku ($sourceChannel)"
                            } else {
                                "Threads Public JSON"
                            },
                            takenAtMillis = takenAtMs,
                            likeCount = likeCount,
                            replyCount = replyCount,
                            repostCount = repostCount,
                            imageUrls = images,
                            videoUrl = video,
                            authorAvatarUrl = avatarUrl,
                            isAuthorVerified = verified,
                            sourceChannel = sourceChannel,
                            authorReplyNote = attachedReply
                        )
                    )
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    walkJson(node.opt(keys.next()), fallbackAuthor, pageUrl, sourceChannel, out, depth + 1)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    walkJson(node.opt(i), fallbackAuthor, pageUrl, sourceChannel, out, depth + 1)
                }
            }
        }
    }

    /**
     * Multi-layer deduplication:
     * 1) Canonical postUrl without query params
     * 2) Normalized caption fingerprint (ignoring @mentions, #hashtags, emojis, punctuation)
     * 3) Cross-account repost similarity (Jaccard >= 0.72) or identical first image filename
     */
    internal fun deduplicatePosts(posts: List<RawThreadPost>): List<RawThreadPost> {
        if (posts.isEmpty()) return emptyList()

        fun qualityScore(p: RawThreadPost): Int {
            val channelBonus = if (p.sourceChannel in setOf("PERSONAL_FEED", "MY_PROFILE", "FOLLOWING")) 500 else 0
            return channelBonus + p.likeCount + p.imageUrls.size * 15 + (if (p.videoUrl != null) 25 else 0) + (if (p.authorAvatarUrl != null) 5 else 0)
        }

        fun normalizeTokens(text: String): Set<String> {
            val cleaned = text.lowercase(Locale.ROOT)
                .replace(Regex("https?://\\S+"), " ")
                .replace(Regex("[@#][a-z0-9._]+"), " ")
                .replace(Regex("[^a-z0-9\\s]"), " ")
            return cleaned.split(Regex("\\s+"))
                .filter { it.length >= 2 || it.any(Char::isDigit) }
                .toSet()
        }

        fun imageKey(p: RawThreadPost): String? {
            val first = p.imageUrls.firstOrNull() ?: return null
            return first.substringBefore('?').substringAfterLast('/').takeIf { it.length >= 8 }
        }

        val uniqueByUrl = posts
            .groupBy { it.postUrl.substringBefore('?').ifBlank { it.postId } }
            .values
            .map { grp -> grp.maxByOrNull(::qualityScore) ?: grp.first() }
            .sortedByDescending(::qualityScore)

        val accepted = mutableListOf<Triple<RawThreadPost, Set<String>, String?>>()

        for (candidate in uniqueByUrl) {
            val imgKey = imageKey(candidate)
            val tokens = normalizeTokens(candidate.text)
            val isDuplicate = accepted.any { (existing, existingTokens, existingImgKey) ->
                if (tokens.isEmpty() || existingTokens.isEmpty()) {
                    imgKey != null && imgKey == existingImgKey
                } else {
                    val intersection = tokens.intersect(existingTokens).size
                    val union = tokens.union(existingTokens).size
                    val jaccard = if (union == 0) 0.0 else intersection.toDouble() / union.toDouble()
                    val sameAuthor = existing.author.equals(candidate.author, ignoreCase = true)
                    val threshold = if (sameAuthor) 0.72 else 0.82
                    val sameImageAndRelated = imgKey != null && imgKey == existingImgKey &&
                        (sameAuthor && jaccard >= 0.50 || jaccard >= 0.72)
                    jaccard >= threshold || sameImageAndRelated
                }
            }
            if (!isDuplicate) {
                accepted.add(Triple(candidate, tokens, imgKey))
            }
        }
        return accepted.map { it.first }
    }

    private fun extractMediaFromPostNode(node: JSONObject): Pair<List<String>, String?> {
        val images = linkedSetOf<String>()
        var videoUrl: String? = null

        fun addBestCandidateImage(obj: JSONObject?) {
            val candidates = obj?.optJSONObject("image_versions2")?.optJSONArray("candidates") ?: return
            var bestUrl: String? = null
            var bestWidth = -1
            for (i in 0 until candidates.length()) {
                val c = candidates.optJSONObject(i) ?: continue
                val url = c.optString("url").trim()
                if (!url.startsWith("http")) continue
                val w = c.optInt("width", 0)
                if (bestUrl == null || w > bestWidth) {
                    bestUrl = url
                    bestWidth = w
                }
            }
            if (bestUrl != null) images.add(bestUrl)
        }

        fun pickVideoUrl(obj: JSONObject?): String? {
            val videos = obj?.optJSONArray("video_versions") ?: return null
            var bestUrl: String? = null
            var bestWidth = -1
            for (i in 0 until videos.length()) {
                val v = videos.optJSONObject(i) ?: continue
                val url = v.optString("url").trim()
                if (!url.startsWith("http")) continue
                val w = v.optInt("width", 0)
                if (bestUrl == null || w > bestWidth) {
                    bestUrl = url
                    bestWidth = w
                }
            }
            return bestUrl
        }

        addBestCandidateImage(node)
        videoUrl = pickVideoUrl(node)

        val carousel = node.optJSONArray("carousel_media")
        if (carousel != null) {
            for (i in 0 until carousel.length()) {
                val item = carousel.optJSONObject(i) ?: continue
                addBestCandidateImage(item)
                if (videoUrl == null) {
                    videoUrl = pickVideoUrl(item)
                }
            }
        }

        return images.toList() to videoUrl
    }
}
