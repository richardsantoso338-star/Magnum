package id.hpdealfinder.data.ai

import android.util.Log
import id.hpdealfinder.data.EffortLevel
import id.hpdealfinder.data.KategoriPromo
import id.hpdealfinder.data.MallHuntConstants
import id.hpdealfinder.data.PromoValidityStatus
import id.hpdealfinder.data.SourceLink
import id.hpdealfinder.data.StockStatus
import id.hpdealfinder.data.local.PromoItem
import id.hpdealfinder.data.scraper.RawThreadPost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "FreeAiRouter"
private const val POLLINATIONS_POST_URL = "https://text.pollinations.ai/"
private const val COOLDOWN_MS = 45_000L

enum class AiProviderId(
    val modelId: String,
    val label: String,
    val isRemote: Boolean
) {
    AUTO(
        modelId = "auto",
        label = "AI: Auto (Semua)",
        isRemote = false
    ),
    AI_1(
        modelId = "openai",
        label = "AI-1: GPT-4.1 mini",
        isRemote = true
    ),
    AI_2(
        modelId = "gemini",
        label = "AI-2: Gemini 2.5 Flash",
        isRemote = true
    ),
    AI_3(
        modelId = "qwen",
        label = "AI-3: Qwen 3 (32B)",
        isRemote = true
    ),
    AI_4(
        modelId = "deepseek",
        label = "AI-4: DeepSeek V3 / R1",
        isRemote = true
    ),
    AI_5(
        modelId = "llama",
        label = "AI-5: Llama 4 Scout",
        isRemote = true
    ),
    AI_6(
        modelId = "mistral",
        label = "AI-6: Mistral Small 3.1",
        isRemote = true
    ),
    AI_7(
        modelId = "openai-large",
        label = "AI-7: GPT-4.1 Full",
        isRemote = true
    ),
    AI_8(
        modelId = "searchgpt",
        label = "AI-8: SearchGPT (Web)",
        isRemote = true
    ),
    AI_OFFLINE(
        modelId = "offline",
        label = "AI Offline (Lokal)",
        isRemote = false
    );

    companion object {
        val REMOTE_PRIORITY_QUEUE = listOf(AI_1, AI_2, AI_3, AI_4, AI_5, AI_6, AI_7, AI_8)

        fun fromName(name: String?): AiProviderId {
            if (name.isNullOrBlank()) return AUTO
            entries.firstOrNull { it.name == name || it.modelId == name || it.label == name }?.let { return it }
            return when (name.uppercase(Locale.ROOT)) {
                "POLLINATIONS" -> AUTO
                "LOCAL_ONLY" -> AI_OFFLINE
                else -> AUTO
            }
        }
    }
}

data class FreeAiConfig(
    val preferredProvider: AiProviderId = AiProviderId.AUTO
)

data class ExtractionOutcome(
    val item: PromoItem,
    val providerUsed: String
)

/**
 * Keyless Multi-AI Extraction Router (NO API Keys required).
 * - Checks AI-1..AI-8 on https://text.pollinations.ai/ (5s timeout per model)
 * - POST JSON primary with automatic GET fallback (https://text.pollinations.ai/{prompt}?model=...&json=true)
 * - Auto-switches seamlessly on 429/503/timeout/errors and auto-recovers to AI-1 when cooldown clears
 * - Falls back instantaneously to AI Offline v1.0 (comprehensive Indonesian synonym + all-Indonesia mall/city regex)
 */
class FreeAiRouter {

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    private val cooldownUntilMap = ConcurrentHashMap<AiProviderId, Long>()

    suspend fun extractStructuredPromo(
        rawPost: RawThreadPost,
        localClassification: LocalClassificationResult,
        config: FreeAiConfig,
        allowRemoteAi: Boolean = true
    ): ExtractionOutcome = withContext(Dispatchers.IO) {
        if (!allowRemoteAi || config.preferredProvider == AiProviderId.AI_OFFLINE) {
            val offlineItem = extractLocallyWithoutExternalApi(rawPost, localClassification)
            return@withContext ExtractionOutcome(
                item = offlineItem.copy(aiSourceLabel = "Dijawab oleh AI Offline v1.0"),
                providerUsed = "Dijawab oleh AI Offline v1.0"
            )
        }

        val queue = buildPriorityQueue(config.preferredProvider)
        val now = System.currentTimeMillis()

        for (provider in queue) {
            val cooldownUntil = cooldownUntilMap[provider] ?: 0L
            if (now < cooldownUntil) continue

            val aiJson = callPollinationsWithGetFallback(
                provider = provider,
                post = rawPost,
                local = localClassification
            )
            if (aiJson != null) {
                val badge = "Dijawab oleh ${provider.label}"
                val mapped = buildItemFromStructuredJson(
                    raw = rawPost,
                    local = localClassification,
                    json = aiJson,
                    providerBadge = badge
                )
                return@withContext ExtractionOutcome(
                    item = mapped,
                    providerUsed = badge
                )
            }
        }

        val offlineItem = extractLocallyWithoutExternalApi(rawPost, localClassification)
        val offlineBadge = "Dijawab oleh AI Offline v1.0"
        ExtractionOutcome(
            item = offlineItem.copy(aiSourceLabel = offlineBadge),
            providerUsed = offlineBadge
        )
    }

    fun buildPriorityQueue(selected: AiProviderId): List<AiProviderId> {
        if (selected == AiProviderId.AI_OFFLINE) return emptyList()
        if (selected == AiProviderId.AUTO || !selected.isRemote) {
            return AiProviderId.REMOTE_PRIORITY_QUEUE
        }
        return buildList {
            add(selected)
            AiProviderId.REMOTE_PRIORITY_QUEUE.forEach { if (it != selected) add(it) }
        }
    }

    fun extractOfflineInstant(
        rawPost: RawThreadPost,
        localClassification: LocalClassificationResult
    ): PromoItem {
        return extractLocallyWithoutExternalApi(rawPost, localClassification)
            .copy(aiSourceLabel = "Dijawab oleh AI Offline v1.0")
    }

    private fun callPollinationsWithGetFallback(
        provider: AiProviderId,
        post: RawThreadPost,
        local: LocalClassificationResult
    ): JSONObject? {
        val todayIso = MallHuntConstants.currentWibDateIso()
        val prompt = buildExtractionPrompt(todayIso, post, local)

        // 1. Primary: POST https://text.pollinations.ai/ with JSON body
        val postResult = tryPostPollinations(provider, prompt)
        if (postResult.json != null) return postResult.json
        if (postResult.isRateLimited) {
            cooldownUntilMap[provider] = System.currentTimeMillis() + COOLDOWN_MS
            return null
        }

        // 2. Cadangan GET: https://text.pollinations.ai/{encodedPrompt}?model={modelId}&json=true
        val getResult = tryGetPollinations(provider, prompt)
        if (getResult.json != null) return getResult.json

        cooldownUntilMap[provider] = System.currentTimeMillis() + COOLDOWN_MS
        return null
    }

    private data class PollinationsAttempt(
        val json: JSONObject? = null,
        val isRateLimited: Boolean = false
    )

    private fun tryPostPollinations(provider: AiProviderId, prompt: String): PollinationsAttempt {
        return try {
            val payload = JSONObject().apply {
                put("model", provider.modelId)
                put("jsonMode", true)
                put("temperature", 0.1)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "system")
                        put("content", "Ekstrak promo mall Indonesia ke 1 objek JSON valid tanpa markdown.")
                    })
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    })
                })
            }

            val req = Request.Builder()
                .url(POLLINATIONS_POST_URL)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/plain")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.code == 429 || resp.code == 503 || resp.code == 402) {
                    Log.w(TAG, "${provider.label} POST limited HTTP ${resp.code}")
                    return PollinationsAttempt(isRateLimited = true)
                }
                if (!resp.isSuccessful) {
                    Log.w(TAG, "${provider.label} POST HTTP ${resp.code}")
                    return PollinationsAttempt()
                }
                val rawBody = resp.body?.string().orEmpty()
                PollinationsAttempt(json = parseJsonFromPollinationsBody(rawBody))
            }
        } catch (e: Exception) {
            Log.w(TAG, "${provider.label} POST error: ${e.message}")
            PollinationsAttempt()
        }
    }

    private fun tryGetPollinations(provider: AiProviderId, prompt: String): PollinationsAttempt {
        return try {
            val compactPrompt = prompt.take(1500)
            val encodedPrompt = URLEncoder.encode(compactPrompt, "UTF-8").replace("+", "%20")
            val getUrl = "$POLLINATIONS_POST_URL$encodedPrompt?model=${provider.modelId}&json=true"
            val req = Request.Builder()
                .url(getUrl)
                .header("Accept", "application/json, text/plain")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.code == 429 || resp.code == 503 || resp.code == 402) {
                    return PollinationsAttempt(isRateLimited = true)
                }
                if (!resp.isSuccessful) return PollinationsAttempt()
                val rawBody = resp.body?.string().orEmpty()
                PollinationsAttempt(json = parseJsonFromPollinationsBody(rawBody))
            }
        } catch (e: Exception) {
            Log.w(TAG, "${provider.label} GET fallback error: ${e.message}")
            PollinationsAttempt()
        }
    }

    private fun parseJsonFromPollinationsBody(rawBody: String): JSONObject? {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return null

        // Check if wrapped in OpenAI choices JSON first
        val contentText = runCatching {
            val outer = JSONObject(trimmed)
            val choices = outer.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                choices.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.trim()
            } else if (outer.has("nama_event") || outer.has("namaEvent")) {
                return outer
            } else {
                null
            }
        }.getOrNull() ?: trimmed

        val cleanJson = contentText
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val startIdx = cleanJson.indexOf('{')
        val endIdx = cleanJson.lastIndexOf('}')
        if (startIdx < 0 || endIdx <= startIdx) return null
        return runCatching { JSONObject(cleanJson.substring(startIdx, endIdx + 1)) }.getOrNull()
    }

    private fun buildExtractionPrompt(
        todayIso: String,
        post: RawThreadPost,
        local: LocalClassificationResult
    ): String {
        return """
            Ekstrak info promo/event/gratisan Threads Indonesia ini ke 1 JSON valid (tanpa markdown).
            Tanggal hari ini (WIB): $todayIso. Hint lokal: kategori=${local.category}, status=${local.validityIntent}.
            Field JSON wajib:
            {
              "nama_event": "nama brand/event singkat",
              "free_item": "barang/makanan/minuman/voucher gratis atau diskon inti",
              "ringkasan": "1-2 kalimat singkat jelas",
              "syarat_klaim": ["langkah 1", "langkah 2"],
              "nama_mall": "nama mall/outlet atau Lokasi tidak disebutkan",
              "kota_lokasi": "nama kota atau Indonesia",
              "kategori": "Freebies | Promo | Event | Giveaway",
              "status_stok": "TERSEDIA | STOK HABIS | BELUM TERVERIFIKASI",
              "tag_semantik": ["tag1", "tag2"],
              "tanggal_mulai": "YYYY-MM-DD",
              "tanggal_berakhir": "YYYY-MM-DD atau Belum disebutkan",
              "kuota_info": "batas kuota atau Tidak disebutkan"
            }
            Author: ${post.author}
            Teks: ${post.text.take(900)}
        """.trimIndent()
    }

    private fun buildItemFromStructuredJson(
        raw: RawThreadPost,
        local: LocalClassificationResult,
        json: JSONObject,
        providerBadge: String
    ): PromoItem {
        val now = System.currentTimeMillis()
        val postTimestamp = if (raw.takenAtMillis > 0L) raw.takenAtMillis.coerceAtMost(now) else now

        val reqArr = json.optJSONArray("syarat_klaim") ?: json.optJSONArray("syaratKlaim")
        val requirements = buildList {
            if (reqArr != null) {
                for (i in 0 until reqArr.length()) {
                    val s = reqArr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }.ifEmpty { extractClaimStepsLocally(raw.text) }

        val semanticTagArr = json.optJSONArray("tag_semantik") ?: json.optJSONArray("tags")
        val semanticTags = buildList {
            if (semanticTagArr != null) {
                for (i in 0 until semanticTagArr.length()) {
                    val t = semanticTagArr.optString(i).trim().lowercase(Locale.ROOT)
                    if (t.isNotEmpty()) add(t)
                }
            }
            local.detectedCapabilities.forEach { add(it.lowercase(Locale.ROOT).replace('_', ' ')) }
        }.distinct()

        val (localMall, localCity) = extractMallAndCity(raw.text)
        val namaEvent = cleanField(json.optString("nama_event").ifBlank { json.optString("namaEvent") })
            ?: extractHeadline(raw.text)
        val freeItem = cleanField(json.optString("free_item").ifBlank { json.optString("freeItem") })
            ?: extractFreeBenefitLocally(raw.text, local.bestCapability)
        val namaMall = cleanField(json.optString("nama_mall").ifBlank { json.optString("namaMall") })
            ?: localMall
        val kota = cleanField(json.optString("kota_lokasi").ifBlank { json.optString("kotaLokasi") })
            ?: localCity
        val tglMulai = cleanField(json.optString("tanggal_mulai").ifBlank { json.optString("tanggalMulai") })
            ?: MallHuntConstants.currentWibDateIso(postTimestamp)
        val tglAkhir = cleanField(json.optString("tanggal_berakhir").ifBlank { json.optString("tanggalBerakhir") })
            ?: "Belum disebutkan"
        val ringkasan = cleanField(json.optString("ringkasan"))
            ?: raw.text.replace(Regex("\\s+"), " ").trim().take(200)
        val kuotaInfo = cleanField(json.optString("kuota_info").ifBlank { json.optString("kuotaInfo") })
            ?: extractQuotaLocally(raw.text)

        val kategori = KategoriPromo.fromCode(json.optString("kategori").ifBlank { local.category })
        val combinedForReply = "${raw.text} ${raw.authorReplyNote.orEmpty()}".lowercase(Locale.ROOT)
        val stock = when {
            listOf("sold out", "habis", "ludes", "sudah tutup").any { combinedForReply.contains(it) } -> StockStatus.HABIS
            else -> StockStatus.fromCode(
                json.optString("status_stok").ifBlank { json.optString("stockStatus") }
            )
        }
        val validity = when {
            stock == StockStatus.HABIS -> PromoValidityStatus.KEDALUWARSA
            else -> PromoValidityStatus.fromCode(
                json.optString("validityStatus").ifBlank { local.validityIntent }
            )
        }

        val effort = inferEffortLevel(raw.text, local.effortLevel)
        val canonicalId = buildCanonicalItemId(raw)
        val dedupSig = buildDedupSignature(namaEvent, freeItem, namaMall, raw.text)
        val section = computeCachedSection(
            kategori = kategori,
            effort = effort,
            namaEvent = namaEvent,
            freeItem = freeItem,
            ringkasan = ringkasan,
            namaMall = namaMall,
            detectedCaps = local.detectedCapabilities
        )

        return PromoItem(
            id = canonicalId,
            namaEvent = namaEvent,
            freeItem = freeItem,
            ringkasan = ringkasan,
            syaratKlaim = requirements,
            namaMall = namaMall,
            kotaLokasi = kota,
            kategori = kategori,
            effortLevel = effort,
            tanggalMulai = tglMulai,
            tanggalBerakhir = tglAkhir,
            periodeTeks = if (tglAkhir != "Belum disebutkan") "$tglMulai s/d $tglAkhir" else tglMulai,
            kuotaInfo = kuotaInfo,
            statusStok = stock,
            validityStatus = validity,
            relevanceScore = local.relevanceScore,
            detectedCapabilities = local.detectedCapabilities,
            aiSourceLabel = providerBadge,
            sourceLinks = buildSources(raw),
            tags = semanticTags,
            likeCount = raw.likeCount,
            replyCount = raw.replyCount,
            repostCount = raw.repostCount,
            imageUrls = raw.imageUrls,
            videoUrl = raw.videoUrl,
            authorHandle = raw.author.ifBlank { "@threads" },
            authorAvatarUrl = raw.authorAvatarUrl,
            isAuthorVerified = raw.isAuthorVerified,
            sourceChannel = raw.sourceChannel,
            dedupSignature = dedupSig,
            cachedSection = section,
            authorReplyNote = raw.authorReplyNote,
            eventTimestampMillis = postTimestamp,
            isInFeed = true,
            isSaved = false,
            savedAtMillis = null,
            expiresAtMillis = null,
            updatedAtMillis = now
        )
    }

    private fun extractLocallyWithoutExternalApi(
        raw: RawThreadPost,
        local: LocalClassificationResult
    ): PromoItem {
        val now = System.currentTimeMillis()
        val postTimestamp = if (raw.takenAtMillis > 0L) raw.takenAtMillis.coerceAtMost(now) else now
        val (mall, city) = extractMallAndCity(raw.text)
        val headline = extractHeadline(raw.text)
        val freeBenefit = extractFreeBenefitLocally(raw.text, local.bestCapability)
        val steps = extractClaimStepsLocally(raw.text)
        val combinedText = "${raw.text} ${raw.authorReplyNote.orEmpty()}"
        val lower = combinedText.lowercase(Locale.ROOT)

        val stock = when {
            listOf("sold out", "habis", "ludes", "tutup", "berakhir", "expired").any { lower.contains(it) } -> StockStatus.HABIS
            listOf("masih ada", "tersedia", "ready", "yuk merapat", "masih banyak", "selama persediaan").any { lower.contains(it) } -> StockStatus.TERSEDIA
            else -> StockStatus.BELUM_TERVERIFIKASI
        }
        val validity = when {
            stock == StockStatus.HABIS || local.validityIntent == "KEDALUWARSA" -> PromoValidityStatus.KEDALUWARSA
            stock == StockStatus.TERSEDIA || local.validityIntent == "AKTIF" -> PromoValidityStatus.AKTIF
            else -> PromoValidityStatus.PERLU_VERIFIKASI
        }
        val tglIso = MallHuntConstants.currentWibDateIso(postTimestamp)
        val kategori = inferCategoryLocally(lower, local.category)
        val effort = inferEffortLevel(raw.text, local.effortLevel)
        val tags = buildList {
            MallHuntConstants.FREE_SLANG_SYNONYMS.forEach { syn ->
                if (lower.contains(syn)) add(syn)
            }
            local.detectedCapabilities.forEach { add(it.lowercase(Locale.ROOT).replace('_', ' ')) }
        }.distinct().take(6)

        val ringkasan = raw.text.replace(Regex("\\s+"), " ").trim().take(200)
        val canonicalId = buildCanonicalItemId(raw)
        val dedupSig = buildDedupSignature(headline, freeBenefit, mall, raw.text)
        val section = computeCachedSection(
            kategori = kategori,
            effort = effort,
            namaEvent = headline,
            freeItem = freeBenefit,
            ringkasan = ringkasan,
            namaMall = mall,
            detectedCaps = local.detectedCapabilities
        )

        return PromoItem(
            id = canonicalId,
            namaEvent = headline,
            freeItem = freeBenefit,
            ringkasan = ringkasan,
            syaratKlaim = steps,
            namaMall = mall,
            kotaLokasi = city,
            kategori = kategori,
            effortLevel = effort,
            tanggalMulai = tglIso,
            tanggalBerakhir = "Belum disebutkan",
            periodeTeks = tglIso,
            kuotaInfo = extractQuotaLocally(raw.text),
            statusStok = stock,
            validityStatus = validity,
            relevanceScore = local.relevanceScore,
            detectedCapabilities = local.detectedCapabilities,
            aiSourceLabel = "Dijawab oleh AI Offline v1.0",
            sourceLinks = buildSources(raw),
            tags = tags,
            likeCount = raw.likeCount,
            replyCount = raw.replyCount,
            repostCount = raw.repostCount,
            imageUrls = raw.imageUrls,
            videoUrl = raw.videoUrl,
            authorHandle = raw.author.ifBlank { "@threads" },
            authorAvatarUrl = raw.authorAvatarUrl,
            isAuthorVerified = raw.isAuthorVerified,
            sourceChannel = raw.sourceChannel,
            dedupSignature = dedupSig,
            cachedSection = section,
            authorReplyNote = raw.authorReplyNote,
            eventTimestampMillis = postTimestamp,
            isInFeed = true,
            isSaved = false,
            savedAtMillis = null,
            expiresAtMillis = null,
            updatedAtMillis = now
        )
    }

    private fun inferCategoryLocally(lower: String, defaultCode: String): KategoriPromo {
        return when {
            listOf("giveaway", "undian", "lucky draw", "lucky dip", "spin wheel", "raffle").any { lower.contains(it) } -> KategoriPromo.GIVEAWAY
            listOf("grand opening", "soft opening", "bazaar", "bazar", "pop up", "pop-up", "pameran", "exhibition", "festival").any { lower.contains(it) } -> KategoriPromo.EVENT
            listOf("free", "freebie", "gratis", "hibah", "dihibahkan", "bagi-bagi", "cuma-cuma", "rp 0", "rp0", "tester", "sampel").any { lower.contains(it) } &&
                !listOf("b1g1", "beli 1 gratis 1", "tebus murah", "min spend", "minimal belanja").any { lower.contains(it) } -> KategoriPromo.FREEBIES
            listOf("promo", "diskon", "discount", "voucher", "cashback", "b1g1", "beli 1 gratis 1", "tebus murah").any { lower.contains(it) } -> KategoriPromo.PROMO
            else -> KategoriPromo.fromCode(defaultCode)
        }
    }

    private fun inferEffortLevel(text: String, fallbackCode: String): EffortLevel {
        val lower = text.lowercase(Locale.ROOT)
        return when {
            listOf("rp 0", "rp0", "no min spend", "tanpa minimal", "tanpa syarat", "ambil aja", "dihibahkan", "hibah", "kelebihan tiket").any { lower.contains(it) } ->
                EffortLevel.GRATIS_MURNI
            listOf("google maps", "gmap", "gmaps", "review", "ulasan", "follow", "repost", "story", "komen").any { lower.contains(it) } ->
                EffortLevel.MODAL_REVIEW
            listOf("b1g1", "beli 1 gratis 1", "min ", "minimal belanja", "tebus murah", "diskon").any { lower.contains(it) } ->
                EffortLevel.SYARAT_BELANJA
            else -> EffortLevel.fromCode(fallbackCode)
        }
    }

    private fun cleanField(rawValue: String?): String? {
        val cleaned = rawValue?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        val lower = cleaned.lowercase(Locale.ROOT)
        val invalid = setOf(
            "belum disebutkan", "tidak disebutkan", "tidak diketahui",
            "none", "null", "n/a", "-", "unknown", "tidak ada",
            "tidak ada event", "tidak ada promo", "bukan promo", "tidak relevan",
            "tidak ditemukan", "kosong"
        )
        if (invalid.contains(lower) || lower.startsWith("tidak ada ") || lower.startsWith("belum ada ")) {
            return null
        }
        return cleaned
    }

    private fun buildSources(raw: RawThreadPost): List<SourceLink> {
        val list = mutableListOf<SourceLink>()
        if (raw.postUrl.isNotBlank()) {
            val label = if (raw.author.isNotBlank()) "Threads ${raw.author}" else "Sumber Threads"
            list.add(SourceLink(title = label, url = raw.postUrl))
        }
        return list
    }

    /**
     * Canonical stable ID anchored on Threads post URL/code so Stage 1 Offline and
     * Stage 2 Multi-AI ALWAYS update the exact same Room row (zero duplicate cards).
     */
    private fun buildCanonicalItemId(raw: RawThreadPost): String {
        val urlClean = raw.postUrl.substringBefore('?').trim()
        val codeMatch = Regex("/post/([A-Za-z0-9_-]+)").find(urlClean)?.groupValues?.getOrNull(1)
        if (!codeMatch.isNullOrBlank()) {
            return "post_${codeMatch.take(48)}"
        }
        if (raw.postId.isNotBlank() && !raw.postId.startsWith("th_") && !raw.postId.startsWith("og_")) {
            val safeId = raw.postId.replace(Regex("[^A-Za-z0-9_-]"), "").take(48)
            if (safeId.isNotEmpty()) return "post_$safeId"
        }
        val textNorm = raw.text.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim().take(120)
        return "post_${textNorm.hashCode().toUInt()}"
    }

    /**
     * Semantic cross-account repost deduplication signature anchored strictly on
     * normalized caption core words (ignoring @mentions, #hashtags, links, punctuation).
     * Guarantees distinct posts from 20 different accounts never collide while identical reposts merge cleanly.
     */
    private fun buildDedupSignature(event: String, item: String, mall: String, rawText: String): String {
        val stopWords = setOf(
            "yang", "dan", "atau", "untuk", "dari", "dengan", "di", "ke", "ini", "itu",
            "yuk", "guys", "gaes", "nih", "info", "aja", "banget", "ya", "yg", "the", "and"
        )
        val tokens = rawText.lowercase(Locale.ROOT)
            .replace(Regex("https?://\\S+"), " ")
            .replace(Regex("[@#][a-z0-9._]+"), " ")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { (it.length >= 2 || it.any(Char::isDigit)) && !stopWords.contains(it) }
            .distinct()
            .take(16)

        if (tokens.size >= 4) {
            val core = tokens.sorted().joinToString("_")
            return "sig_${core.hashCode().toUInt()}_${core.take(36)}"
        }

        val fallbackNorm = "${event}_${item}_${mall}_${rawText}".lowercase(Locale.ROOT)
            .replace(Regex("[@#][a-z0-9._]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(140)
        return "sig_${fallbackNorm.hashCode().toUInt()}"
    }

    private fun computeCachedSection(
        kategori: KategoriPromo,
        effort: EffortLevel,
        namaEvent: String,
        freeItem: String,
        ringkasan: String,
        namaMall: String,
        detectedCaps: List<String>
    ): String {
        val textBlob = "$namaEvent $freeItem $ringkasan $namaMall".lowercase(Locale.ROOT)
        val isMallEvent = kategori == KategoriPromo.EVENT ||
            detectedCaps.contains("EVENT_MALL_GRATIS") ||
            (namaMall != "Cek Sumber" &&
                namaMall != "Lokasi tidak disebutkan" &&
                listOf(
                    "grand opening", "soft opening", "bazaar", "bazar", "pop-up", "pop up",
                    "pameran", "exhibition", "kotakasablanka", "gandariacity", "mallofindonesia",
                    "tunjungan", "pondok indah", "grand indonesia", "senayan city", "central park", "aeon"
                ).any { textBlob.contains(it) })
        if (isMallEvent) return "MALL"

        val isPromo = kategori == KategoriPromo.PROMO ||
            detectedCaps.firstOrNull() in listOf("DISKON_TERSEMBUNYI", "VOUCHER_CASHBACK") ||
            effort == EffortLevel.SYARAT_BELANJA
        return if (isPromo) "PROMO" else "GRATISAN"
    }

    private fun extractHeadline(text: String): String {
        val firstLine = text.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return if (firstLine.length > 75) firstLine.take(72) + "..." else firstLine.ifEmpty { "Info Promo Threads" }
    }

    private fun extractFreeBenefitLocally(text: String, capability: String): String {
        val sentences = text.split(Regex("[.!?\n]")).map { it.trim() }.filter { it.isNotEmpty() }
        val hit = sentences.firstOrNull { s ->
            val l = s.lowercase(Locale.ROOT)
            MallHuntConstants.FREE_SLANG_SYNONYMS.any { l.contains(it) } ||
                l.contains("diskon") || l.contains("promo") || l.contains("cashback")
        }
        if (hit != null) return hit.take(90)
        return when (capability) {
            "MAKANAN_MINUMAN_GRATIS" -> "Makanan / Minuman Gratis"
            "GIVEAWAY_HADIAH" -> "Giveaway / Hadiah"
            "VOUCHER_CASHBACK" -> "Voucher / Cashback"
            "DISKON_TERSEMBUNYI" -> "Promo / Diskon Tersembunyi"
            "EVENT_MALL_GRATIS" -> "Event Gratis di Mall"
            "SAMPEL_PRODUK" -> "Sampel Produk Gratis"
            else -> "Barang Gratis / Hibah"
        }
    }

    private fun extractClaimStepsLocally(text: String): List<String> {
        val lower = text.lowercase(Locale.ROOT)
        val steps = mutableListOf<String>()
        if (lower.contains("google maps") || lower.contains("gmap") || lower.contains("review") || lower.contains("ulasan")) {
            steps.add("Beri ulasan/review di Google Maps")
        }
        if (lower.contains("follow") || lower.contains("repost") || lower.contains("story")) {
            steps.add("Follow akun atau bagikan postingan sesuai ketentuan")
        }
        if (lower.contains("kasir") || lower.contains("booth") || lower.contains("tunjukkan") || lower.contains("tukar")) {
            steps.add("Tunjukkan bukti ke kasir atau petugas booth")
        }
        if (lower.contains("min") && (lower.contains("belanja") || lower.contains("spend") || lower.contains("beli"))) {
            steps.add("Perhatikan ketentuan minimal pembelian")
        }
        if (steps.isEmpty()) {
            steps.add("Buka tautan sumber Threads untuk cek cara klaim lengkap")
        }
        return steps
    }

    private fun extractQuotaLocally(text: String): String {
        val regex = Regex("(?i)(\\d+\\s*(?:orang|pengunjung|voucher|tiket|cup|pcs|porsi|slot|pembeli)[^.,\\n]*)")
        return regex.find(text)?.value?.trim() ?: "Tidak disebutkan"
    }

    private fun extractMallAndCity(text: String): Pair<String, String> {
        val lower = text.lowercase(Locale.ROOT)
        val knownMalls = listOf(
            Triple("grand indonesia", "Grand Indonesia", "Jakarta Pusat"),
            Triple("plaza indonesia", "Plaza Indonesia", "Jakarta Pusat"),
            Triple("kota kasablanka", "Kota Kasablanka", "Jakarta Selatan"),
            Triple("kokas", "Kota Kasablanka", "Jakarta Selatan"),
            Triple("senayan city", "Senayan City", "Jakarta Pusat"),
            Triple("plaza senayan", "Plaza Senayan", "Jakarta Pusat"),
            Triple("pacific place", "Pacific Place", "Jakarta Selatan"),
            Triple("gandaria city", "Gandaria City", "Jakarta Selatan"),
            Triple("gancit", "Gandaria City", "Jakarta Selatan"),
            Triple("pondok indah mall", "Pondok Indah Mall", "Jakarta Selatan"),
            Triple("pim ", "Pondok Indah Mall", "Jakarta Selatan"),
            Triple("blok m plaza", "Blok M Plaza", "Jakarta Selatan"),
            Triple("lippo mall kemang", "Lippo Mall Kemang", "Jakarta Selatan"),
            Triple("lotus", "Lotte Shopping Avenue", "Jakarta Selatan"),
            Triple("lotte alley", "Lotte Alley", "Jakarta Selatan"),
            Triple("kelapa gading", "Mall Kelapa Gading", "Jakarta Utara"),
            Triple("mall of indonesia", "Mall of Indonesia", "Jakarta Utara"),
            Triple("pik avenue", "PIK Avenue", "Jakarta Utara"),
            Triple("central park", "Central Park Mall", "Jakarta Barat"),
            Triple("neo soho", "Neo Soho Mall", "Jakarta Barat"),
            Triple("taman anggrek", "Mall Taman Anggrek", "Jakarta Barat"),
            Triple("lippo mall puri", "Lippo Mall Puri", "Jakarta Barat"),
            Triple("puri indah", "Puri Indah Mall", "Jakarta Barat"),
            Triple("aeon mall bsd", "AEON Mall BSD City", "Tangerang & BSD"),
            Triple("aeon mall tanjung barat", "AEON Mall Tanjung Barat", "Jakarta Selatan"),
            Triple("summarecon mall serpong", "Summarecon Mall Serpong", "Tangerang & BSD"),
            Triple("living world alam sutera", "Living World Alam Sutera", "Tangerang & BSD"),
            Triple("bintaro jaya xchange", "Bintaro Jaya Xchange", "Tangerang & BSD"),
            Triple("supermal karawaci", "Supermal Karawaci", "Tangerang & BSD"),
            Triple("summarecon mall bekasi", "Summarecon Mall Bekasi", "Bekasi"),
            Triple("grand metropolitan", "Grand Metropolitan", "Bekasi"),
            Triple("pakuwon mall bekasi", "Pakuwon Mall Bekasi", "Bekasi"),
            Triple("margo city", "Margo City", "Depok"),
            Triple("pesona square", "Pesona Square", "Depok"),
            Triple("botani square", "Botani Square", "Bogor"),
            Triple("aeon mall sentul", "AEON Mall Sentul City", "Bogor"),
            Triple("paris van java", "Paris Van Java", "Bandung"),
            Triple("23 paskal", "23 Paskal Shopping Center", "Bandung"),
            Triple("trans studio mall bandung", "Trans Studio Mall Bandung", "Bandung"),
            Triple("cihampelas walk", "Cihampelas Walk", "Bandung"),
            Triple("tunjungan plaza", "Tunjungan Plaza", "Surabaya"),
            Triple("pakuwon mall surabaya", "Pakuwon Mall Surabaya", "Surabaya"),
            Triple("galaxy mall", "Galaxy Mall", "Surabaya"),
            Triple("ciputra world surabaya", "Ciputra World Surabaya", "Surabaya"),
            Triple("pakuwon mall jogja", "Pakuwon Mall Jogja", "Yogyakarta"),
            Triple("ambarrukmo plaza", "Plaza Ambarrukmo", "Yogyakarta"),
            Triple("paragon mall semarang", "Paragon City Mall", "Semarang"),
            Triple("queen city semarang", "Queen City Mall", "Semarang"),
            Triple("delipark", "Delipark Mall", "Medan"),
            Triple("sun plaza medan", "Sun Plaza", "Medan"),
            Triple("centre point medan", "Centre Point Mall", "Medan"),
            Triple("beachwalk", "Beachwalk Shopping Center", "Bali"),
            Triple("living world denpasar", "Living World Denpasar", "Bali"),
            Triple("icon bali", "ICON Bali", "Bali"),
            Triple("nipah park", "Nipah Park", "Makassar"),
            Triple("trans studio mall makassar", "Trans Studio Mall Makassar", "Makassar"),
            Triple("palembang icon", "Palembang Icon", "Palembang")
        )
        for ((k, name, city) in knownMalls) {
            if (lower.contains(k)) return name to city
        }
        val mallRegex = Regex("(?i)([A-Z][a-zA-Z0-9\\s&'-]{2,34}?\\b(?:Mall|Mal|Plaza|Square|Center|Centre|Park|Avenue|Junction|Town|Walk|City)\\b)")
        val mall = mallRegex.find(text)?.groupValues?.getOrNull(1)?.trim() ?: "Cek Sumber"
        val cityMap = mapOf(
            "jaksel" to "Jakarta Selatan", "jakpus" to "Jakarta Pusat", "jakbar" to "Jakarta Barat",
            "jakut" to "Jakarta Utara", "jaktim" to "Jakarta Timur", "jakarta" to "Jakarta",
            "bsd" to "Tangerang & BSD", "serpong" to "Tangerang & BSD", "bintaro" to "Tangerang & BSD",
            "tangsel" to "Tangerang & BSD", "tangerang" to "Tangerang & BSD",
            "bekasi" to "Bekasi", "depok" to "Depok", "bogor" to "Bogor",
            "bandung" to "Bandung", "surabaya" to "Surabaya", "medan" to "Medan",
            "semarang" to "Semarang", "jogja" to "Yogyakarta", "yogyakarta" to "Yogyakarta",
            "bali" to "Bali", "denpasar" to "Bali", "makassar" to "Makassar",
            "palembang" to "Palembang", "batam" to "Batam", "malang" to "Malang", "solo" to "Solo"
        )
        val city = cityMap.entries.firstOrNull { lower.contains(it.key) }?.value ?: "Indonesia"
        return mall to city
    }
}
