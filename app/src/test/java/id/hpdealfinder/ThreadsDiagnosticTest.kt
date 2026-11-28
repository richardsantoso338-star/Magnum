package id.hpdealfinder

import id.hpdealfinder.data.MallHuntConstants
import id.hpdealfinder.data.SortMode
import id.hpdealfinder.data.ai.AiProviderId
import id.hpdealfinder.data.ai.FreeAiConfig
import id.hpdealfinder.data.ai.FreeAiRouter
import id.hpdealfinder.data.ai.LocalClassificationResult
import id.hpdealfinder.data.local.UserPrefs
import id.hpdealfinder.data.scraper.RawThreadPost
import id.hpdealfinder.data.scraper.ScraperConfig
import id.hpdealfinder.data.scraper.ThreadsScraperService
import id.hpdealfinder.ui.RadarViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadsDiagnosticTest {

    @Test
    fun burst20DistinctAccountsIn30SecondsAllAppear_whileIdenticalRepostCollapses_andCategorySortingWorks() = runBlocking {
        val scraper = ThreadsScraperService(context = null)
        val router = FreeAiRouter()
        val now = 1_760_000_000_000L

        // Verify 30-second WIB label
        val thirtySecText = MallHuntConstants.formatRelativeTimeWib(now - 30_000L, now)
        assertTrue("Expected detik lalu in: $thirtySecText", thirtySecText.contains("30 detik lalu"))

        val dummyLocal = LocalClassificationResult(
            modelId = "Xenova/multilingual-e5-small",
            isPromo = true,
            relevanceScore = 88,
            bestCapability = "BARANG_GRATIS",
            category = "PROMO",
            effortLevel = "GRATIS_MURNI",
            detectedCapabilities = listOf("BARANG_GRATIS"),
            validityIntent = "AKTIF"
        )

        val sampleBrands = listOf(
            "Kopi Kenangan Es Latte", "Chatime Milk Tea", "Fore Coffee Matcha", "Uniqlo Tote Bag",
            "Sociolla Skincare Kit", "Miniso Tumbler Pastel", "Guardian Vitamin C", "Watsons Sheet Mask",
            "Hokben Paket Hemat", "Shihlin Crispy Chicken", "Marugame Udon Tempura", "Auntie Annes Pretzel",
            "JCo Donut Glaze", "Starbucks Tumbler Day", "XXI Popcorn Caramel", "Mixue Sundae Boba",
            "Gramedia Voucher Buku", "OhSome Blind Box", "Kkv Parfum Mini", "Alfamart Cashback Gopay"
        )
        // 20 distinct accounts uploading different promos within 30 seconds + 2 duplicate reposts
        val distinctPosts = (1..20).map { idx ->
            val brandItem = sampleBrands[idx - 1]
            RawThreadPost(
                postId = "burst_$idx",
                author = "@akun_promo_$idx",
                text = "Promo $brandItem gratis & diskon ${10 + idx}% di lantai $idx Mall Jakarta hari ini!",
                postUrl = "https://www.threads.com/@akun_promo_$idx/post/BURST$idx",
                publishedAtIso = "2026-11-21T10:12:00Z",
                sourceMethod = "THREADS_LIVE",
                takenAtMillis = now - (idx * 1_000L), // all within 20 seconds
                likeCount = idx * 10,
                replyCount = if (idx == 5) 200 else idx,
                repostCount = idx,
                imageUrls = listOf("https://cdn.threads.com/brand_shared_banner.jpg") // even if sharing a generic image, text differs!
            )
        }
        val duplicateRepost = distinctPosts[0].copy(
            postId = "dup_repost_1",
            author = "@reposter_x",
            postUrl = "https://www.threads.com/@reposter_x/post/DUP001",
            likeCount = 1
        )
        val duplicateUrlWithQuery = distinctPosts[1].copy(
            postId = "dup_url_2",
            postUrl = "${distinctPosts[1].postUrl}?xmt=999",
            likeCount = 2
        )

        val deduped = scraper.deduplicatePosts(distinctPosts + duplicateRepost + duplicateUrlWithQuery)
        assertEquals("All 20 distinct uploads must survive while 2 duplicates collapse", 20, deduped.size)

        val promoItems = deduped.map { router.extractOfflineInstant(it, dummyLocal) }
        assertEquals("All 20 dedupSignatures must stay distinct", 20, promoItems.map { it.dedupSignature }.toSet().size)

        // Check per-category SortMode preferences
        val prefs = UserPrefs(
            mallSortMode = SortMode.NEWEST,
            promoSortMode = SortMode.MOST_ENGAGED,
            gratisanSortMode = SortMode.POPULAR_AND_NEWEST
        )
        assertEquals(SortMode.NEWEST, prefs.sortModeForSection("MALL"))
        assertEquals(SortMode.MOST_ENGAGED, prefs.sortModeForSection("PROMO"))
        assertEquals(SortMode.POPULAR_AND_NEWEST, prefs.sortModeForSection("GRATISAN"))
        assertEquals(SortMode.MOST_ENGAGED, SortMode.fromName("MOST_LIKED"))

        // NEWEST puts index=1 (now - 1000ms) strictly at #1
        val sortedNewest = RadarViewModel.sortFeedItems(promoItems, SortMode.NEWEST, now)
        assertEquals("post_BURST1", sortedNewest.first().id)

        // MOST_ENGAGED puts index=5 (10*5 + 200*3 + 5*2 = 660) strictly at #1
        val sortedEngaged = RadarViewModel.sortFeedItems(promoItems, SortMode.MOST_ENGAGED, now)
        assertEquals("post_BURST5", sortedEngaged.first().id)
    }

    @Test
    fun canonicalIdsMatchAcrossStage1OfflineAndStage2RemoteAi_andDeduplicatesReposts() = runBlocking {
        val scraper = ThreadsScraperService(context = null)
        val now = System.currentTimeMillis()
        val duplicateCandidates = listOf(
            RawThreadPost(
                postId = "th_1",
                author = "@promomalljkt",
                text = "Gratis Es Kopi Susu di Grand Indonesia hari ini cukup review Google Maps booth lantai LG!",
                postUrl = "https://www.threads.com/@promomalljkt/post/ABC123xyz?xmt=1",
                publishedAtIso = "2026-11-21T10:00:00Z",
                sourceMethod = "THREADS_LIVE",
                takenAtMillis = now - 5 * 60_000L,
                likeCount = 42,
                authorAvatarUrl = "https://cdn.threads.com/avatar1.jpg",
                isAuthorVerified = true,
                sourceChannel = "PUBLIC",
                authorReplyNote = "Masih tersedia sampai jam 8 malam"
            ),
            // Exact URL duplicate with different query params
            RawThreadPost(
                postId = "th_2",
                author = "@promomalljkt",
                text = "Gratis Es Kopi Susu di Grand Indonesia hari ini cukup review Google Maps booth lantai LG!",
                postUrl = "https://www.threads.com/@promomalljkt/post/ABC123xyz?igshid=999",
                publishedAtIso = "2026-11-21T10:00:00Z",
                sourceMethod = "THREADS_LIVE",
                takenAtMillis = now - 5 * 60_000L,
                likeCount = 10,
                sourceChannel = "PUBLIC"
            ),
            // Cross-account near-identical repost
            RawThreadPost(
                postId = "th_3",
                author = "@infodiskon_id",
                text = "Gratis Es Kopi Susu di Grand Indonesia hari ini cukup review Google Maps booth lantai LG yuk!",
                postUrl = "https://www.threads.com/@infodiskon_id/post/XYZ987repost",
                publishedAtIso = "2026-11-21T10:01:00Z",
                sourceMethod = "THREADS_LIVE",
                takenAtMillis = now - 4 * 60_000L,
                likeCount = 5,
                sourceChannel = "PUBLIC"
            )
        )

        val deduped = scraper.deduplicatePosts(duplicateCandidates)
        assertEquals("Expected URL + repost duplicates collapsed to 1 canonical post", 1, deduped.size)
        assertEquals("post_ABC123xyz" == "post_${deduped.first().postUrl.substringAfter("/post/").substringBefore('?')}", true)
        assertEquals(42, deduped.first().likeCount)

        val router = FreeAiRouter()
        val dummyLocal = LocalClassificationResult(
            modelId = "Xenova/multilingual-e5-small",
            isPromo = true,
            relevanceScore = 90,
            bestCapability = "MAKANAN_MINUMAN_GRATIS",
            category = "EVENT",
            effortLevel = "MODAL_REVIEW",
            detectedCapabilities = listOf("MAKANAN_MINUMAN_GRATIS", "EVENT_MALL_GRATIS"),
            validityIntent = "AKTIF"
        )

        val stage1Item = router.extractOfflineInstant(deduped.first(), dummyLocal)
        val stage2Outcome = router.extractStructuredPromo(
            rawPost = deduped.first(),
            localClassification = dummyLocal,
            config = FreeAiConfig(preferredProvider = AiProviderId.AUTO)
        )

        assertEquals("Canonical Room ID must stay identical between Stage 1 and Stage 2", stage1Item.id, stage2Outcome.item.id)
        assertTrue("Canonical ID should anchor on /post/ code", stage1Item.id == "post_ABC123xyz")
        assertTrue("cachedSection must be precomputed (MALL/PROMO/GRATISAN)", stage1Item.cachedSection in setOf("MALL", "PROMO", "GRATISAN"))
        assertEquals("@promomalljkt", stage1Item.authorHandle)
        assertEquals(true, stage1Item.isAuthorVerified)
        assertTrue("dedupSignature must be populated", stage1Item.dedupSignature.isNotBlank())
    }

    @Test
    fun crosscheckEndToEndThreadsSyncAndFreeAiExtraction() = runBlocking {
        // 1. Check per-minute and per-hour WIB formatting
        val now = 1_760_000_000_000L
        val fiveMinsAgo = MallHuntConstants.formatRelativeTimeWib(now - 5 * 60_000L, now)
        val twoHoursAgo = MallHuntConstants.formatRelativeTimeWib(now - 2 * 3_600_000L, now)
        assertTrue("Expected menit lalu in: $fiveMinsAgo", fiveMinsAgo.contains("5 menit lalu"))
        assertTrue("Expected jam lalu in: $twoHoursAgo", twoHoursAgo.contains("2 jam lalu"))

        // 2. Check live unlimited & deduplicated Threads scrape
        val scraper = ThreadsScraperService(context = null)
        val result = scraper.fetchPublicPosts(ScraperConfig(), searchKeyword = null)
        assertTrue("Sync scrape must succeed: ${result.exceptionOrNull()?.message}", result.isSuccess)

        val scrapeResult = result.getOrThrow()
        println("END2END SCRAPE DIAGNOSTIC: ${scrapeResult.diagnosticMessage}")
        println("END2END TOTAL POSTS: ${scrapeResult.posts.size}")
        assertTrue("Expected > 25 real public Threads posts", scrapeResult.posts.size > 25)

        val uniqueCanonicalUrls = scrapeResult.posts.map { it.postUrl.substringBefore('?') }.toSet()
        assertEquals("No duplicate canonical post URLs allowed", scrapeResult.posts.size, uniqueCanonicalUrls.size)

        val postsWithMedia = scrapeResult.posts.count { it.imageUrls.isNotEmpty() || it.videoUrl != null }
        val postsWithAvatars = scrapeResult.posts.count { !it.authorAvatarUrl.isNullOrBlank() }
        val postsWithLikes = scrapeResult.posts.count { it.likeCount > 0 }
        val topLikedPost = scrapeResult.posts.maxByOrNull { it.likeCount }
        println("END2END MEDIA STATS: postsWithMedia=$postsWithMedia, postsWithAvatars=$postsWithAvatars, postsWithLikes=$postsWithLikes, topLikes=${topLikedPost?.likeCount}, topImages=${topLikedPost?.imageUrls?.size}, topVideo=${topLikedPost?.videoUrl != null}")
        assertTrue("Expected at least some live Threads posts to contain image or video URLs", postsWithMedia > 0)

        val router = FreeAiRouter()
        val samplePost = scrapeResult.posts
            .sortedByDescending { it.likeCount + (if (it.imageUrls.isNotEmpty()) 50 else 0) }
            .firstOrNull {
                val l = it.text.lowercase()
                !l.contains("bukan buat") &&
                    (l.contains("promo") || l.contains("gratis") || l.contains("voucher") || l.contains("diskon") || l.contains("limited offer"))
            } ?: scrapeResult.posts.first()

        val dummyLocal = LocalClassificationResult(
            modelId = "Xenova/multilingual-e5-small",
            isPromo = true,
            relevanceScore = 82,
            bestCapability = "VOUCHER_CASHBACK",
            category = "PROMO",
            effortLevel = "GRATIS_MURNI",
            detectedCapabilities = listOf("VOUCHER_CASHBACK", "DISKON_TERSEMBUNYI"),
            validityIntent = "AKTIF"
        )

        // 3. Check keyless Multi-AI Auto extraction
        val stage1Live = router.extractOfflineInstant(samplePost, dummyLocal)
        val outcome = router.extractStructuredPromo(
            rawPost = samplePost,
            localClassification = dummyLocal,
            config = FreeAiConfig(preferredProvider = AiProviderId.AUTO)
        )
        println("END2END SAMPLE INPUT: ${samplePost.author} (likes=${samplePost.likeCount}, imgs=${samplePost.imageUrls.size}, vid=${samplePost.videoUrl != null}) -> ${samplePost.text.replace("\n", " ").take(120)}")
        println("END2END AI PROVIDER: ${outcome.providerUsed}")
        println("END2END EXTRACTED PROMO: id=${outcome.item.id} | section=${outcome.item.cachedSection} | ${outcome.item.namaEvent} | ${outcome.item.freeItem} | badge=${outcome.item.aiSourceLabel} | likes=${outcome.item.likeCount} | imgs=${outcome.item.imageUrls.size} | vid=${outcome.item.videoUrl != null}")
        assertEquals("Live post Stage 1 vs Stage 2 canonical IDs must match", stage1Live.id, outcome.item.id)
        assertTrue(outcome.item.namaEvent.isNotBlank() && outcome.item.namaEvent != "Belum disebutkan")
        assertTrue(outcome.item.freeItem.isNotBlank() && outcome.item.freeItem != "Belum disebutkan")
        assertTrue(outcome.item.aiSourceLabel.startsWith("Dijawab oleh "))
        assertTrue(outcome.item.likeCount == samplePost.likeCount)
        assertTrue(outcome.item.imageUrls.size == samplePost.imageUrls.size)

        // 4. Check AI Offline v1.0 local regex extraction
        val offlineOutcome = router.extractStructuredPromo(
            rawPost = samplePost,
            localClassification = dummyLocal,
            config = FreeAiConfig(preferredProvider = AiProviderId.AI_OFFLINE),
            allowRemoteAi = false
        )
        assertEquals("Dijawab oleh AI Offline v1.0", offlineOutcome.providerUsed)
        assertEquals("Dijawab oleh AI Offline v1.0", offlineOutcome.item.aiSourceLabel)
    }
}
