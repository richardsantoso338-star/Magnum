package id.hpdealfinder.data

import id.hpdealfinder.data.ai.AiProviderId
import id.hpdealfinder.data.ai.FreeAiRouter
import id.hpdealfinder.data.ai.LocalClassificationResult
import id.hpdealfinder.data.ai.LocalModelOption
import id.hpdealfinder.data.ai.LocalModelStatus
import id.hpdealfinder.data.ai.LocalTransformersEngine
import id.hpdealfinder.data.local.PromoDao
import id.hpdealfinder.data.local.PromoItem
import id.hpdealfinder.data.local.ThreadsAccountProfile
import id.hpdealfinder.data.local.UserPrefs
import id.hpdealfinder.data.local.UserPrefsRepository
import id.hpdealfinder.data.local.toDomain
import id.hpdealfinder.data.local.toEntity
import id.hpdealfinder.data.scraper.RawThreadPost
import id.hpdealfinder.data.scraper.ThreadsScraperService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import java.util.Locale

data class SyncOutcome(
    val fetchedPosts: Int,
    val detectedPromos: Int,
    val diagnostic: String
)

class PromoRepository(
    private val dao: PromoDao,
    private val prefs: UserPrefsRepository,
    private val localTransformers: LocalTransformersEngine,
    private val freeAiRouter: FreeAiRouter,
    private val scraper: ThreadsScraperService
) {
    val userPrefsFlow: Flow<UserPrefs> = prefs.prefsFlow
    val modelStatusFlow: StateFlow<LocalModelStatus> = localTransformers.modelStatus

    fun isThreadsLoggedIn(overrideCookie: String? = null): Boolean = scraper.isThreadsLoggedIn(overrideCookie)

    suspend fun saveThreadsAccount(account: ThreadsAccountProfile, makeActive: Boolean = true) =
        prefs.saveOrUpdateAccount(account, makeActive)

    suspend fun switchThreadsAccount(accountId: String?) = prefs.setActiveAccount(accountId)

    suspend fun removeThreadsAccount(accountId: String) = prefs.removeAccount(accountId)

    fun observeActiveFeed(): Flow<List<PromoItem>> {
        val cutoff = System.currentTimeMillis() - MallHuntConstants.FEED_MAX_AGE_MILLIS
        return dao.observeActiveFeed(cutoff).map { list -> list.map { it.toDomain() } }
    }

    fun observeSavedPromos(): Flow<List<PromoItem>> {
        val now = System.currentTimeMillis()
        return dao.observeSavedPromos(now).map { list -> list.map { it.toDomain() } }
    }

    suspend fun purgeExpiredRecords(): Int {
        val now = System.currentTimeMillis()
        val feedCutoff = now - MallHuntConstants.FEED_MAX_AGE_MILLIS
        dao.expireOldFeedItems(feedCutoff)
        val purgedSaved = dao.deleteExpiredSavedItems(now)
        dao.deleteOrphanItems()
        return purgedSaved
    }

    suspend fun preloadLocalModel(overrideModelId: String? = null): Result<Unit> {
        val targetId = if (!overrideModelId.isNullOrBlank()) {
            prefs.setLocalModelId(overrideModelId)
            overrideModelId
        } else {
            prefs.getSnapshot().localModelId
        }
        return localTransformers.preloadModel(LocalModelOption.fromId(targetId))
    }

    suspend fun syncFromThreads(
        searchKeyword: String?,
        onProgress: (String) -> Unit
    ): Result<SyncOutcome> {
        val snap = prefs.getSnapshot()
        val modelOption = LocalModelOption.fromId(snap.localModelId)
        val aiConfig = snap.toFreeAiConfig()

        onProgress("Mengambil semua postingan Threads terbaru...")
        val scrapeRes = withContext(Dispatchers.IO) {
            scraper.fetchPublicPosts(snap.toScraperConfig(), searchKeyword)
        }

        val scraped = scrapeRes.getOrElse { err ->
            return Result.failure(err)
        }

        val now = System.currentTimeMillis()
        val cutoff = now - MallHuntConstants.FEED_MAX_AGE_MILLIS
        val expandedKeywords = searchKeyword?.let { MallHuntConstants.expandLocalQuery(it) }.orEmpty()

        val scraperConfig = snap.toScraperConfig()
        val monitoredAuthorSet = (
            scraperConfig.monitoredHandles.map { h ->
                val norm = h.trim().lowercase(Locale.ROOT)
                if (norm.startsWith("@")) norm else "@$norm"
            } + listOf(
                "@katalogpromosi", "@kotakasablanka", "@pondokindahmall.id", "@tunjungan_plaza",
                "@gandariacity", "@mallofindonesia", "@eventjakarta", "@uniqloindonesia",
                "@jktfoodbang", "@kopikenangan.id", "@fore.coffee", "@chatimeindo",
                "@sociolla", "@guardian_id", "@watsonsindo", "@minisoindo", "@alfamart"
            )
            ).toSet()

        val dealFilterTerms = MallHuntConstants.FREE_SLANG_SYNONYMS + listOf(
            "promo", "promosi", "diskon", "disc", "discount", "potongan", "cashback",
            "voucher", "kupon", "hemat", "sale", "flash sale", "event", "bazaar", "bazar",
            "grand opening", "soft opening", "opening", "pop up", "pop-up", "popup",
            "mall", "plaza", "pameran", "hadiah", "undian", "merch", "totebag", "tumbler",
            "bonus", "ekstra", "extra", "redeem", "klaim", "claim", "buy 1", "beli 1",
            "outlet", "booth", "stand", "store", "rp 0", "rp0", "0 rupiah"
        )

        // Keep ALL unique fresh posts matching promo/mall/freebie/monitored/personal signals (NO count cap!)
        val rankedPosts = scraped.posts
            .filter { post ->
                val ts = if (post.takenAtMillis > 0L) {
                    post.takenAtMillis
                } else {
                    MallHuntConstants.parseIsoDateToWibStartMillis(post.publishedAtIso) ?: now
                }
                ts >= cutoff
            }
            .filter { post ->
                val lower = post.text.lowercase(Locale.ROOT)
                val isPersonalOrMonitored = post.sourceChannel in setOf("PERSONAL_FEED", "MY_PROFILE", "FOLLOWING") ||
                    monitoredAuthorSet.contains(post.author.lowercase(Locale.ROOT))
                val matchesQuery = expandedKeywords.isNotEmpty() &&
                    expandedKeywords.any { lower.contains(it) || post.author.lowercase(Locale.ROOT).contains(it) }
                val hasDealSignal = dealFilterTerms.any { lower.contains(it) }
                isPersonalOrMonitored || matchesQuery || hasDealSignal
            }
            .sortedWith(
                compareByDescending<RawThreadPost> { post ->
                    if (expandedKeywords.isEmpty()) false
                    else {
                        val lower = "${post.author} ${post.text}".lowercase(Locale.ROOT)
                        expandedKeywords.any { lower.contains(it) }
                    }
                }.thenByDescending {
                    it.takenAtMillis.takeIf { ts -> ts > 0L } ?: now
                }.thenByDescending { post ->
                    post.likeCount + post.replyCount * 3
                }
            )

        if (rankedPosts.isEmpty()) {
            prefs.recordSync(MallHuntConstants.currentWibDateIso(now), now)
            return Result.success(
                SyncOutcome(
                    fetchedPosts = scraped.posts.size,
                    detectedPromos = 0,
                    diagnostic = scraped.diagnosticMessage
                )
            )
        }

        val promoCandidates = withContext(Dispatchers.Default) {
            rankedPosts.mapNotNull { post ->
                val localClass = classifyInstantSemantic(post)
                if (localClass.isPromo && localClass.relevanceScore >= 30) {
                    val instant = freeAiRouter.extractOfflineInstant(post, localClass)
                    Triple(post, localClass, instant)
                } else {
                    null
                }
            }
                .distinctBy { (_, _, item) -> item.id }
                .distinctBy { (_, _, item) -> item.dedupSignature.ifBlank { item.id } }
        }

        // Refine top items if local Transformers.js browser engine is already warmed up
        val useWebViewModel = localTransformers.modelStatus.value is LocalModelStatus.Ready
        val refinedCandidates = if (useWebViewModel) {
            promoCandidates.mapIndexed { idx, (rawPost, localClass, instant) ->
                if (idx < 16) {
                    val modelClass = localTransformers.classifyPost(rawPost.text, modelOption).getOrNull()
                    if (modelClass != null) {
                        Triple(rawPost, modelClass, freeAiRouter.extractOfflineInstant(rawPost, modelClass))
                    } else {
                        Triple(rawPost, localClass, instant)
                    }
                } else {
                    Triple(rawPost, localClass, instant)
                }
            }
        } else {
            promoCandidates
        }

        val instantItems = refinedCandidates.map { it.third }
        if (instantItems.isNotEmpty()) {
            upsertWithMerge(instantItems)
        }

        // Stage 2: Smart Incremental Sync — ONLY run remote Multi-AI on posts that have NOT been AI-enriched yet
        if (aiConfig.preferredProvider != AiProviderId.AI_OFFLINE && refinedCandidates.isNotEmpty()) {
            val alreadyEnrichedIds = withContext(Dispatchers.IO) {
                dao.getRemoteAiEnrichedIds().toHashSet()
            }
            val needEnrichment = refinedCandidates
                .filter { (_, _, item) -> !alreadyEnrichedIds.contains(item.id) }
                .take(12)

            if (needEnrichment.isNotEmpty()) {
                onProgress("Menganalisis ${needEnrichment.size} promo baru (${instantItems.size} tampil)...")
                val semaphore = Semaphore(4)
                needEnrichment.chunked(6).forEach { chunk ->
                    val enrichedChunk = coroutineScope {
                        chunk.map { (rawPost, localClass, _) ->
                            async(Dispatchers.IO) {
                                semaphore.acquire()
                                try {
                                    freeAiRouter.extractStructuredPromo(
                                        rawPost = rawPost,
                                        localClassification = localClass,
                                        config = aiConfig,
                                        allowRemoteAi = true
                                    ).item
                                } finally {
                                    semaphore.release()
                                }
                            }
                        }.map { it.await() }
                    }
                    upsertWithMerge(enrichedChunk.distinctBy { it.id })
                }
            }
        }

        prefs.recordSync(MallHuntConstants.currentWibDateIso(now), now)
        purgeExpiredRecords()

        return Result.success(
            SyncOutcome(
                fetchedPosts = scraped.posts.size,
                detectedPromos = instantItems.size,
                diagnostic = scraped.diagnosticMessage
            )
        )
    }

    suspend fun analyzeManualOrUrlInput(
        rawInput: String,
        autoSave: Boolean,
        onProgress: (String) -> Unit
    ): Result<PromoItem> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Masukkan teks atau tautan Threads terlebih dahulu."))
        }

        val snap = prefs.getSnapshot()
        val modelOption = LocalModelOption.fromId(snap.localModelId)
        val urls = extractUrls(trimmed)
        val threadsUrl = urls.firstOrNull { it.contains("threads.net") || it.contains("threads.com") }

        val targetPost: RawThreadPost = if (threadsUrl != null && trimmed.length < threadsUrl.length + 30) {
            onProgress("Mengambil postingan dari tautan Threads publik...")
            val fetched = withContext(Dispatchers.IO) {
                scraper.fetchSinglePublicPostUrl(threadsUrl)
            }.getOrElse { err ->
                return Result.failure(err)
            }
            fetched.first()
        } else {
            RawThreadPost(
                postId = "manual_${trimmed.hashCode()}",
                author = "@threads_input",
                text = trimmed,
                postUrl = threadsUrl.orEmpty(),
                publishedAtIso = MallHuntConstants.currentWibDateIso(),
                sourceMethod = "Input / Share Threads",
                takenAtMillis = System.currentTimeMillis()
            )
        }

        onProgress("Menganalisis dengan ${snap.preferredAiProvider.label}...")
        val localClass = if (localTransformers.modelStatus.value is LocalModelStatus.Ready) {
            localTransformers.classifyPost(targetPost.text, modelOption).getOrNull()
                ?: classifyInstantSemantic(targetPost, forcePromo = true)
        } else {
            classifyInstantSemantic(targetPost, forcePromo = true)
        }

        val outcome = freeAiRouter.extractStructuredPromo(
            rawPost = targetPost,
            localClassification = localClass,
            config = snap.toFreeAiConfig(),
            allowRemoteAi = true
        )

        val now = System.currentTimeMillis()
        val finalItem = outcome.item.copy(
            aiSourceLabel = outcome.providerUsed,
            isSaved = autoSave,
            savedAtMillis = if (autoSave) now else null,
            expiresAtMillis = if (autoSave) now + MallHuntConstants.SAVED_TTL_MILLIS else null
        )

        upsertWithMerge(listOf(finalItem))
        return Result.success(finalItem)
    }

    private fun classifyInstantSemantic(
        post: RawThreadPost,
        forcePromo: Boolean = false
    ): LocalClassificationResult {
        val lower = post.text.lowercase(Locale.ROOT)
        val negativeHints = listOf("bukan buat ajang promo", "politik", "demo", "macet di jalan")
        val hasNegative = !forcePromo && negativeHints.any { lower.contains(it) }

        val isGiveaway = listOf("giveaway", "undian", "lucky draw", "lucky dip", "spin wheel", "raffle", "menangkan")
            .any { lower.contains(it) }
        val isMallEvent = listOf("grand opening", "soft opening", "bazaar", "bazar", "pop up", "pop-up", "pameran", "exhibition", "festival")
            .any { lower.contains(it) }
        val isFreebie = MallHuntConstants.FREE_SLANG_SYNONYMS.any { lower.contains(it) }
        val isPromo = listOf("promo", "diskon", "discount", "voucher", "kupon", "cashback", "b1g1", "beli 1 gratis 1", "tebus murah", "flash sale")
            .any { lower.contains(it) }

        val caps = buildList {
            if (isMallEvent) add("EVENT_MALL_GRATIS")
            if (isFreebie) add("BARANG_GRATIS")
            if (isGiveaway) add("GIVEAWAY_HADIAH")
            if (isPromo) add("DISKON_TERSEMBUNYI")
            if (lower.contains("voucher") || lower.contains("cashback")) add("VOUCHER_CASHBACK")
            if (lower.contains("sampel") || lower.contains("tester")) add("SAMPEL_PRODUK")
        }.distinct().ifEmpty { listOf("BARANG_GRATIS") }

        val category = when {
            isGiveaway -> "GIVEAWAY"
            isMallEvent -> "EVENT"
            isFreebie && !lower.contains("min spend") && !lower.contains("minimal belanja") && !lower.contains("diskon") -> "FREEBIES"
            isPromo -> "PROMO"
            else -> "FREEBIES"
        }

        val effort = when {
            listOf("rp 0", "rp0", "no min spend", "tanpa minimal", "hibah", "dihibahkan", "ambil aja", "kelebihan tiket").any { lower.contains(it) } -> "GRATIS_MURNI"
            listOf("google maps", "gmap", "gmaps", "review", "ulasan", "follow", "repost", "story").any { lower.contains(it) } -> "MODAL_REVIEW"
            isPromo -> "SYARAT_BELANJA"
            else -> "MODAL_REVIEW"
        }

        val hits = (if (isFreebie) 2 else 0) + (if (isPromo) 2 else 0) + (if (isMallEvent) 2 else 0) + (if (isGiveaway) 2 else 0)
        val score = if (hasNegative) 15 else (45 + hits * 10 + (if (post.likeCount > 20) 10 else 0)).coerceIn(35, 96)

        val validity = when {
            listOf("sold out", "habis", "ludes", "berakhir", "expired").any { lower.contains(it) } -> "KEDALUWARSA"
            listOf("tersedia", "masih ada", "ready", "berlaku", "hari ini", "minggu ini").any { lower.contains(it) } -> "AKTIF"
            else -> "PERLU_VERIFIKASI"
        }

        return LocalClassificationResult(
            modelId = "semantic-instant-v1",
            isPromo = forcePromo || (!hasNegative && (hits > 0 || post.author.isNotBlank())),
            relevanceScore = score,
            bestCapability = caps.first(),
            category = category,
            effortLevel = effort,
            detectedCapabilities = caps,
            validityIntent = validity
        )
    }

    private suspend fun upsertWithMerge(incoming: List<PromoItem>) {
        val mergedEntities = incoming.map { item ->
            val existingById = dao.getById(item.id)?.toDomain()
            val existingBySig = if (existingById == null && item.dedupSignature.isNotBlank()) {
                dao.getByDedupSignature(item.dedupSignature)?.toDomain()
            } else {
                null
            }
            val existing = existingById ?: existingBySig
            if (existing != null) {
                val mergedSources = (existing.sourceLinks + item.sourceLinks).distinctBy { it.url.substringBefore('?') }
                val mergedTags = (existing.tags + item.tags).distinct()
                val mergedImages = (item.imageUrls + existing.imageUrls).distinct()
                val preservedStatus = if (existing.statusStok == StockStatus.HABIS) {
                    StockStatus.HABIS
                } else {
                    item.statusStok
                }
                val preferIncomingAi = !item.aiSourceLabel.contains("AI Offline", ignoreCase = true) ||
                    existing.aiSourceLabel.contains("AI Offline", ignoreCase = true)
                val finalAiLabel = if (preferIncomingAi) item.aiSourceLabel else existing.aiSourceLabel
                val finalEvent = if (preferIncomingAi) item.namaEvent else existing.namaEvent
                val finalFreeItem = if (preferIncomingAi) item.freeItem else existing.freeItem
                val finalRingkasan = if (preferIncomingAi) item.ringkasan else existing.ringkasan
                val finalSyarat = if (preferIncomingAi) item.syaratKlaim else existing.syaratKlaim

                item.copy(
                    id = existing.id,
                    namaEvent = finalEvent,
                    freeItem = finalFreeItem,
                    ringkasan = finalRingkasan,
                    syaratKlaim = finalSyarat,
                    aiSourceLabel = finalAiLabel,
                    statusStok = preservedStatus,
                    sourceLinks = mergedSources,
                    tags = mergedTags,
                    likeCount = maxOf(existing.likeCount, item.likeCount),
                    replyCount = maxOf(existing.replyCount, item.replyCount),
                    repostCount = maxOf(existing.repostCount, item.repostCount),
                    imageUrls = mergedImages,
                    videoUrl = item.videoUrl ?: existing.videoUrl,
                    authorAvatarUrl = item.authorAvatarUrl ?: existing.authorAvatarUrl,
                    isAuthorVerified = existing.isAuthorVerified || item.isAuthorVerified,
                    authorReplyNote = item.authorReplyNote ?: existing.authorReplyNote,
                    sourceChannel = if (item.sourceChannel in setOf("PERSONAL_FEED", "MY_PROFILE", "FOLLOWING")) {
                        item.sourceChannel
                    } else {
                        existing.sourceChannel
                    },
                    isSaved = existing.isSaved || item.isSaved,
                    savedAtMillis = existing.savedAtMillis ?: item.savedAtMillis,
                    expiresAtMillis = existing.expiresAtMillis ?: item.expiresAtMillis
                ).toEntity()
            } else {
                item.toEntity()
            }
        }.distinctBy { it.id }
        dao.upsertAll(mergedEntities)
    }

    suspend fun updateStockStatus(id: String, status: StockStatus) {
        dao.updateStockStatus(id, status.code, System.currentTimeMillis())
    }

    suspend fun toggleSave(item: PromoItem): Boolean {
        val now = System.currentTimeMillis()
        val nextSaved = !item.isSaved
        dao.updateSavedState(
            id = item.id,
            isSaved = nextSaved,
            savedAtMillis = if (nextSaved) now else null,
            expiresAtMillis = if (nextSaved) now + MallHuntConstants.SAVED_TTL_MILLIS else null,
            updatedAtMillis = now
        )
        return nextSaved
    }

    suspend fun deleteSaved(id: String) {
        val existing = dao.getById(id) ?: return
        val cutoff = System.currentTimeMillis() - MallHuntConstants.FEED_MAX_AGE_MILLIS
        if (existing.isInFeed && existing.eventTimestampMillis >= cutoff) {
            dao.updateSavedState(
                id = id,
                isSaved = false,
                savedAtMillis = null,
                expiresAtMillis = null,
                updatedAtMillis = System.currentTimeMillis()
            )
        } else {
            dao.deleteById(id)
        }
    }

    suspend fun setSelectedCity(city: String) = prefs.setSelectedCity(city)
    suspend fun setHideSoldOut(hide: Boolean) = prefs.setHideSoldOut(hide)
    suspend fun setPreferredAiProvider(provider: AiProviderId) = prefs.setPreferredAiProvider(provider)
    suspend fun setCategorySortMode(section: String, mode: SortMode) = prefs.setCategorySortMode(section, mode)
    suspend fun saveSettings(updated: UserPrefs) = prefs.saveAiAndScraperSettings(updated)

    private fun extractUrls(text: String): List<String> {
        val regex = Regex("https?://\\S+")
        return regex.findAll(text).map { it.value.trimEnd('.', ',', ')', ']') }.toList()
    }
}
