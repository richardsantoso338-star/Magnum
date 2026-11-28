package id.hpdealfinder.ui

import android.app.Application
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.hpdealfinder.data.EffortLevel
import id.hpdealfinder.data.KategoriPromo
import id.hpdealfinder.data.MallHuntConstants
import id.hpdealfinder.data.PromoRepository
import id.hpdealfinder.data.PromoValidityStatus
import id.hpdealfinder.data.SortMode
import id.hpdealfinder.data.StockStatus
import id.hpdealfinder.data.ai.AiProviderId
import id.hpdealfinder.data.ai.FreeAiRouter
import id.hpdealfinder.data.ai.LocalModelStatus
import id.hpdealfinder.data.ai.LocalTransformersEngine
import id.hpdealfinder.data.local.AppDatabase
import id.hpdealfinder.data.local.PromoItem
import id.hpdealfinder.data.local.ThreadsAccountProfile
import id.hpdealfinder.data.local.UserPrefs
import id.hpdealfinder.data.local.UserPrefsRepository
import id.hpdealfinder.data.scraper.ThreadsScraperService
import id.hpdealfinder.worker.PromoSyncWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ln

enum class AppTab {
    MALL,
    PROMO,
    GRATISAN,
    SAVED
}

sealed interface OperationUiState {
    data object Idle : OperationUiState
    data class Loading(val stepMessage: String) : OperationUiState
    data class Error(val message: String) : OperationUiState
}

data class ThreadsBrowserRequest(
    val url: String,
    val title: String,
    val isAddingNewAccount: Boolean = false
)

data class RadarScreenState(
    val activeTab: AppTab = AppTab.MALL,
    val sortMode: SortMode = SortMode.NEWEST,
    val searchQuery: String = "",
    val selectedEffort: EffortLevel? = null,
    val onlyAllFree: Boolean = false,
    val onlyMyThreads: Boolean = false,
    val onlyJustUploaded: Boolean = false,
    val prefs: UserPrefs = UserPrefs(),
    val filteredFeed: List<PromoItem> = emptyList(),
    val filteredSaved: List<PromoItem> = emptyList(),
    val mallCount: Int = 0,
    val promoCount: Int = 0,
    val gratisanCount: Int = 0,
    val totalFeedCount: Int = 0,
    val totalSavedCount: Int = 0,
    val uploadsLast1mCount: Int = 0,
    val uploadsLast30sCount: Int = 0,
    val isLiveAutoSyncing: Boolean = false,
    val isThreadsLoggedIn: Boolean = false,
    val nowMillis: Long = System.currentTimeMillis()
)

class RadarViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: PromoRepository

    init {
        val db = AppDatabase.getInstance(application)
        val prefs = UserPrefsRepository(application)
        val localEngine = LocalTransformersEngine.getInstance(application)
        val freeAiRouter = FreeAiRouter()
        val scraper = ThreadsScraperService(application)
        repository = PromoRepository(db.promoDao(), prefs, localEngine, freeAiRouter, scraper)
    }

    val modelStatus: StateFlow<LocalModelStatus> = repository.modelStatusFlow

    private val _activeTab = MutableStateFlow(AppTab.MALL)
    private val _searchQuery = MutableStateFlow("")
    private val _selectedEffort = MutableStateFlow<EffortLevel?>(null)
    private val _onlyAllFree = MutableStateFlow(false)
    private val _onlyMyThreads = MutableStateFlow(false)
    private val _onlyJustUploaded = MutableStateFlow(false)
    private val _isThreadsLoggedIn = MutableStateFlow(repository.isThreadsLoggedIn())
    private val _isLiveAutoSyncing = MutableStateFlow(false)
    private val _clockMillis = MutableStateFlow(System.currentTimeMillis())

    private val _syncState = MutableStateFlow<OperationUiState>(OperationUiState.Idle)
    val syncState: StateFlow<OperationUiState> = _syncState.asStateFlow()

    private var activeSyncJob: Job? = null

    private val _manualState = MutableStateFlow<OperationUiState>(OperationUiState.Idle)
    val manualState: StateFlow<OperationUiState> = _manualState.asStateFlow()

    private val _selectedPromo = MutableStateFlow<PromoItem?>(null)
    val selectedPromo: StateFlow<PromoItem?> = _selectedPromo.asStateFlow()

    private val _showAddSheet = MutableStateFlow(false)
    val showAddSheet: StateFlow<Boolean> = _showAddSheet.asStateFlow()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    private val _showCodeExportDialog = MutableStateFlow(false)
    val showCodeExportDialog: StateFlow<Boolean> = _showCodeExportDialog.asStateFlow()

    private val _threadsBrowserRequest = MutableStateFlow<ThreadsBrowserRequest?>(null)
    val threadsBrowserRequest: StateFlow<ThreadsBrowserRequest?> = _threadsBrowserRequest.asStateFlow()

    private val _sharedDraftText = MutableStateFlow("")
    val sharedDraftText: StateFlow<String> = _sharedDraftText.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val feedFlow = repository.observeActiveFeed()
    private val savedFlow = repository.observeSavedPromos()
    private val prefsFlow = repository.userPrefsFlow

    private val filterBundle = combine(
        _activeTab,
        _searchQuery,
        _selectedEffort,
        _onlyAllFree,
        _onlyMyThreads
    ) { tab, query, effort, allFree, myThreads ->
        FilterParams(tab, query, effort, allFree, myThreads, false)
    }.combine(_onlyJustUploaded) { base, freshOnly ->
        base.copy(onlyJustUploaded = freshOnly)
    }

    private val statusBundle = combine(
        _isThreadsLoggedIn,
        _isLiveAutoSyncing,
        _clockMillis
    ) { loggedIn, autoSyncing, now ->
        StatusParams(loggedIn, autoSyncing, now)
    }

    val screenState: StateFlow<RadarScreenState> = combine(
        filterBundle,
        statusBundle,
        prefsFlow,
        feedFlow,
        savedFlow
    ) { filters, status, prefs, feed, saved ->
        val cookieLoggedIn = status.loggedIn
        val autoSyncing = status.autoSyncing
        val now = status.now

        val expandedTerms = MallHuntConstants.expandLocalQuery(filters.query)
        val cityFilter = prefs.selectedCity
        val freshCutoff = now - (30L * 60_000L)
        val oneMinCutoff = now - 60_000L
        val thirtySecCutoff = now - 30_000L
        val activePersonalHandle = prefs.activeAccount?.handle?.trim()?.lowercase()?.let {
            if (it.startsWith("@")) it else "@$it"
        }

        val activeSortMode = when (filters.tab) {
            AppTab.MALL -> prefs.mallSortMode
            AppTab.PROMO -> prefs.promoSortMode
            AppTab.GRATISAN -> prefs.gratisanSortMode
            AppTab.SAVED -> prefs.mallSortMode
        }

        val baseFilteredFeed = feed.filter { item ->
            val matchEffort = filters.effort == null || item.effortLevel == filters.effort
            val matchStock = !prefs.hideSoldOut || item.statusStok != StockStatus.HABIS
            val matchCity = matchesCityFilter(item, cityFilter)
            val matchQuery = matchesExpandedQuery(item, expandedTerms)
            val matchAllFree = !filters.onlyAllFree || isAllFreeMatch(item)
            val matchMyThreads = !filters.onlyMyThreads ||
                item.sourceChannel in setOf("PERSONAL_FEED", "MY_PROFILE", "FOLLOWING") ||
                (activePersonalHandle != null && item.authorHandle.equals(activePersonalHandle, ignoreCase = true))
            val matchFresh = !filters.onlyJustUploaded || item.eventTimestampMillis >= freshCutoff
            matchEffort && matchStock && matchCity && matchQuery && matchAllFree && matchMyThreads && matchFresh
        }

        val mallItems = baseFilteredFeed.filter { it.cachedSection == "MALL" }
        val promoItems = baseFilteredFeed.filter { it.cachedSection == "PROMO" }
        val gratisanItems = baseFilteredFeed.filter { it.cachedSection != "MALL" && it.cachedSection != "PROMO" }

        val tabFeed = if (filters.onlyAllFree && filters.tab != AppTab.SAVED) {
            baseFilteredFeed
        } else {
            when (filters.tab) {
                AppTab.MALL -> mallItems
                AppTab.PROMO -> promoItems
                AppTab.GRATISAN -> gratisanItems
                AppTab.SAVED -> emptyList()
            }
        }

        val sortedFeed = sortFeedItems(tabFeed, activeSortMode, now, activePersonalHandle)

        val visibleSaved = saved.filter { item ->
            matchesExpandedQuery(item, expandedTerms)
        }

        val uploads1m = baseFilteredFeed.count { it.eventTimestampMillis >= oneMinCutoff }
        val uploads30s = baseFilteredFeed.count { it.eventTimestampMillis >= thirtySecCutoff }

        RadarScreenState(
            activeTab = filters.tab,
            sortMode = activeSortMode,
            searchQuery = filters.query,
            selectedEffort = filters.effort,
            onlyAllFree = filters.onlyAllFree,
            onlyMyThreads = filters.onlyMyThreads,
            onlyJustUploaded = filters.onlyJustUploaded,
            prefs = prefs,
            filteredFeed = sortedFeed,
            filteredSaved = visibleSaved,
            mallCount = mallItems.size,
            promoCount = promoItems.size,
            gratisanCount = gratisanItems.size,
            totalFeedCount = baseFilteredFeed.size,
            totalSavedCount = saved.size,
            uploadsLast1mCount = uploads1m,
            uploadsLast30sCount = uploads30s,
            isLiveAutoSyncing = autoSyncing,
            isThreadsLoggedIn = cookieLoggedIn || prefs.activeAccount != null,
            nowMillis = now
        )
    }
        .conflate()
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = RadarScreenState()
        )

    init {
        viewModelScope.launch {
            val purgedCount = repository.purgeExpiredRecords()
            if (purgedCount > 0) {
                _snackbarMessage.value = "$purgedCount ringkasan tersimpan (>14 hari) otomatis dihapus."
            }
            val currentPrefs = prefsFlow.first()
            runCatching {
                PromoSyncWorker.schedule(
                    context = getApplication(),
                    enabled = currentPrefs.periodicSyncEnabled,
                    intervalHours = currentPrefs.periodicIntervalHours
                )
            }
            // Restore active saved account cookie to WebView CookieManager seamlessly
            currentPrefs.activeAccount?.cookieHeader?.takeIf { it.isNotBlank() }?.let { cookieStr ->
                applyCookieHeaderToWebView(cookieStr)
                _isThreadsLoggedIn.value = true
            }
            if (feedFlow.first().isEmpty()) {
                triggerSync(customKeyword = null)
            }
        }

        // High-frequency real-time clock (15s) + silent live auto-sync (30s / 1m / 5m) while app is open
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                val now = System.currentTimeMillis()
                _clockMillis.value = now
                val currentPrefs = prefsFlow.first()
                val intervalMs = currentPrefs.liveRefreshSeconds.coerceAtLeast(15) * 1_000L
                val elapsed = now - currentPrefs.lastSyncMillis
                if (currentPrefs.periodicSyncEnabled &&
                    elapsed >= intervalMs &&
                    _syncState.value !is OperationUiState.Loading &&
                    !_isLiveAutoSyncing.value
                ) {
                    val customQuery = _searchQuery.value.takeIf { it.isNotBlank() }
                    triggerSync(customKeyword = customQuery, silentAuto = true)
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
        if (tab == AppTab.SAVED) {
            viewModelScope.launch {
                val purged = repository.purgeExpiredRecords()
                if (purged > 0) {
                    _snackbarMessage.value = "$purged ringkasan tersimpan (>14 hari) otomatis dihapus."
                }
            }
        }
    }

    fun selectSortMode(mode: SortMode) {
        val section = when (_activeTab.value) {
            AppTab.MALL -> "MALL"
            AppTab.PROMO -> "PROMO"
            AppTab.GRATISAN -> "GRATISAN"
            AppTab.SAVED -> "MALL"
        }
        viewModelScope.launch {
            repository.setCategorySortMode(section, mode)
            val sectionLabel = when (section) {
                "MALL" -> "Mall"
                "PROMO" -> "Promo"
                else -> "Gratisan"
            }
            _snackbarMessage.value = "Urutan $sectionLabel: ${mode.label}"
        }
    }

    fun toggleAllFreeFilter() {
        _onlyAllFree.value = !_onlyAllFree.value
    }

    fun toggleMyThreadsFilter() {
        _onlyMyThreads.value = !_onlyMyThreads.value
    }

    fun toggleJustUploadedFilter() {
        _onlyJustUploaded.value = !_onlyJustUploaded.value
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectEffort(effort: EffortLevel?) {
        _selectedEffort.value = if (_selectedEffort.value == effort) null else effort
    }

    fun selectCity(city: String) {
        viewModelScope.launch {
            repository.setSelectedCity(city)
        }
    }

    fun selectAiProvider(provider: AiProviderId) {
        viewModelScope.launch {
            repository.setPreferredAiProvider(provider)
            _snackbarMessage.value = "Mode AI aktif: ${provider.label}"
        }
    }

    fun toggleHideSoldOut() {
        viewModelScope.launch {
            val current = screenState.value.prefs.hideSoldOut
            repository.setHideSoldOut(!current)
        }
    }

    fun openDetail(item: PromoItem) {
        _selectedPromo.value = item
    }

    fun closeDetail() {
        _selectedPromo.value = null
    }

    fun openAddSheet(prefillText: String = "") {
        if (prefillText.isNotBlank()) {
            _sharedDraftText.value = prefillText
        }
        _manualState.value = OperationUiState.Idle
        _showAddSheet.value = true
    }

    fun closeAddSheet() {
        _showAddSheet.value = false
        _sharedDraftText.value = ""
        _manualState.value = OperationUiState.Idle
    }

    fun openSettingsSheet() {
        _showSettingsSheet.value = true
    }

    fun closeSettingsSheet() {
        _showSettingsSheet.value = false
    }

    fun openCodeExportDialog() {
        _showCodeExportDialog.value = true
    }

    fun closeCodeExportDialog() {
        _showCodeExportDialog.value = false
    }

    fun openThreadsLogin() {
        _threadsBrowserRequest.value = ThreadsBrowserRequest(
            url = "https://www.threads.com/login",
            title = "Akun Threads-ku",
            isAddingNewAccount = false
        )
    }

    fun openThreadsAddSecondAccount() {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
        _threadsBrowserRequest.value = ThreadsBrowserRequest(
            url = "https://www.threads.com/login",
            title = "Tambah Akun Threads",
            isAddingNewAccount = true
        )
    }

    fun openThreadsInApp(url: String, title: String = "Threads") {
        _threadsBrowserRequest.value = ThreadsBrowserRequest(
            url = url,
            title = title,
            isAddingNewAccount = false
        )
    }

    fun closeThreadsBrowser() {
        _threadsBrowserRequest.value = null
        val activeCookie = screenState.value.prefs.activeAccount?.cookieHeader
        _isThreadsLoggedIn.value = repository.isThreadsLoggedIn(activeCookie)
    }

    fun onThreadsLoginDetected(detectedHandle: String, cookieHeader: String) {
        viewModelScope.launch {
            val existingAccounts = screenState.value.prefs.threadsAccounts
            val cleanHandle = detectedHandle.trim().removePrefix("@").ifBlank {
                "akun_${existingAccounts.size + 1}"
            }
            val account = ThreadsAccountProfile(
                id = "th_acc_${cleanHandle.lowercase()}",
                handle = "@$cleanHandle",
                displayName = "@$cleanHandle",
                cookieHeader = cookieHeader
            )
            repository.saveThreadsAccount(account, makeActive = true)
            _isThreadsLoggedIn.value = true
            _threadsBrowserRequest.value = null
            _snackbarMessage.value = "Akun ${account.handle} terhubung ke Threads-ku!"
            val customQuery = _searchQuery.value.takeIf { it.isNotBlank() }
            triggerSync(customKeyword = customQuery)
        }
    }

    fun switchThreadsAccount(accountId: String) {
        viewModelScope.launch {
            val target = screenState.value.prefs.threadsAccounts.firstOrNull { it.id == accountId } ?: return@launch
            if (target.cookieHeader.isNotBlank()) {
                applyCookieHeaderToWebView(target.cookieHeader)
            }
            repository.switchThreadsAccount(target.id)
            _isThreadsLoggedIn.value = true
            _snackbarMessage.value = "Beralih ke akun ${target.handle}. Menyinkronkan Threads-ku..."
            val customQuery = _searchQuery.value.takeIf { it.isNotBlank() }
            triggerSync(customKeyword = customQuery)
        }
    }

    fun removeThreadsAccount(accountId: String) {
        viewModelScope.launch {
            val wasActive = screenState.value.prefs.activeAccount?.id == accountId
            repository.removeThreadsAccount(accountId)
            val nextActive = prefsFlow.first().activeAccount
            if (wasActive) {
                runCatching {
                    val cm = CookieManager.getInstance()
                    cm.removeAllCookies(null)
                    if (nextActive != null && nextActive.cookieHeader.isNotBlank()) {
                        applyCookieHeaderToWebView(nextActive.cookieHeader)
                    } else {
                        cm.flush()
                    }
                }
            }
            _isThreadsLoggedIn.value = nextActive != null || repository.isThreadsLoggedIn()
            _snackbarMessage.value = "Akun Threads dihapus dari daftar."
        }
    }

    fun logoutThreads() {
        viewModelScope.launch {
            val activeId = screenState.value.prefs.activeAccount?.id
            if (activeId != null) {
                repository.removeThreadsAccount(activeId)
            }
            val nextActive = prefsFlow.first().activeAccount
            runCatching {
                val cm = CookieManager.getInstance()
                cm.removeAllCookies(null)
                if (nextActive != null && nextActive.cookieHeader.isNotBlank()) {
                    applyCookieHeaderToWebView(nextActive.cookieHeader)
                } else {
                    cm.flush()
                }
            }
            _isThreadsLoggedIn.value = nextActive != null || repository.isThreadsLoggedIn()
            _snackbarMessage.value = "Sesi akun Threads aktif telah keluar."
        }
    }

    private fun applyCookieHeaderToWebView(cookieHeader: String) {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.removeAllCookies(null)
            cookieHeader.split(";").forEach { rawPair ->
                val pair = rawPair.trim()
                if (pair.contains("=")) {
                    cm.setCookie("https://www.threads.com", "$pair; Path=/; Secure")
                    cm.setCookie("https://www.threads.net", "$pair; Path=/; Secure")
                }
            }
            cm.flush()
        }
    }

    fun handleIncomingShareText(sharedText: String) {
        if (sharedText.isBlank()) return
        openAddSheet(prefillText = sharedText.trim())
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun preloadLocalModel(modelId: String? = null) {
        viewModelScope.launch {
            val result = repository.preloadLocalModel(modelId)
            result.onSuccess {
                _snackbarMessage.value = "Model AI lokal Transformers.js siap digunakan."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal mengunduh model lokal."
            }
        }
    }

    fun saveAiAndScraperSettings(updated: UserPrefs) {
        viewModelScope.launch {
            repository.saveSettings(updated)
            PromoSyncWorker.schedule(
                context = getApplication(),
                enabled = updated.periodicSyncEnabled,
                intervalHours = updated.periodicIntervalHours
            )
            _showSettingsSheet.value = false
            val freqStr = if (updated.liveRefreshSeconds >= 60) {
                "${updated.liveRefreshSeconds / 60} menit"
            } else {
                "${updated.liveRefreshSeconds} detik"
            }
            _snackbarMessage.value = if (updated.periodicSyncEnabled) {
                "Pengaturan disimpan. Auto-update live tiap $freqStr aktif."
            } else {
                "Pengaturan tersimpan."
            }
        }
    }

    fun triggerSync(customKeyword: String? = null, silentAuto: Boolean = false) {
        if (_syncState.value is OperationUiState.Loading) return
        if (_isLiveAutoSyncing.value) {
            if (silentAuto) return
            // User explicitly triggered pull-to-refresh or Sync while silent auto-sync was running;
            // cancel silent background job so manual refresh runs visibly and immediately.
            activeSyncJob?.cancel()
            _isLiveAutoSyncing.value = false
        }
        activeSyncJob = viewModelScope.launch {
            if (silentAuto) {
                _isLiveAutoSyncing.value = true
            } else {
                _syncState.value = OperationUiState.Loading("Menyinkronkan Threads & Threads-ku...")
            }
            try {
                val result = repository.syncFromThreads(
                    searchKeyword = customKeyword,
                    onProgress = { msg ->
                        if (!silentAuto) {
                            _syncState.value = OperationUiState.Loading(msg)
                        }
                    }
                )
                result.onSuccess { outcome ->
                    _syncState.value = OperationUiState.Idle
                    _isLiveAutoSyncing.value = false
                    _clockMillis.value = System.currentTimeMillis()
                    if (!silentAuto) {
                        _snackbarMessage.value = if (outcome.detectedPromos > 0) {
                            "${outcome.detectedPromos} promo unik tampil (${outcome.diagnostic})."
                        } else {
                            "Diambil ${outcome.fetchedPosts} postingan (${outcome.diagnostic})."
                        }
                    }
                }.onFailure { err ->
                    _isLiveAutoSyncing.value = false
                    if (!silentAuto) {
                        _syncState.value = OperationUiState.Error(
                            err.localizedMessage ?: "Gagal mengambil data Threads."
                        )
                    }
                }
            } catch (e: CancellationException) {
                if (silentAuto) {
                    _isLiveAutoSyncing.value = false
                } else if (_syncState.value is OperationUiState.Loading) {
                    _syncState.value = OperationUiState.Idle
                }
                throw e
            } catch (t: Throwable) {
                _isLiveAutoSyncing.value = false
                if (!silentAuto) {
                    _syncState.value = OperationUiState.Error(
                        t.localizedMessage ?: "Terjadi kendala saat menyinkronkan Threads."
                    )
                }
            }
        }
    }

    fun analyzeManualInput(rawTextOrUrl: String, autoSave: Boolean) {
        if (_manualState.value is OperationUiState.Loading) return
        viewModelScope.launch {
            _manualState.value = OperationUiState.Loading("Menganalisis dengan Multi-AI gratis...")
            try {
                val result = repository.analyzeManualOrUrlInput(
                    rawInput = rawTextOrUrl,
                    autoSave = autoSave,
                    onProgress = { msg ->
                        _manualState.value = OperationUiState.Loading(msg)
                    }
                )
                result.onSuccess { analyzed ->
                    _manualState.value = OperationUiState.Idle
                    closeAddSheet()
                    _snackbarMessage.value = "${analyzed.aiSourceLabel}: ${analyzed.namaEvent}"
                    _selectedPromo.value = analyzed
                }.onFailure { err ->
                    _manualState.value = OperationUiState.Error(
                        err.localizedMessage ?: "Gagal menganalisis postingan."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _manualState.value = OperationUiState.Error(
                    e.localizedMessage ?: "Gagal memproses analisis."
                )
            }
        }
    }

    fun updateStockStatus(item: PromoItem, newStatus: StockStatus) {
        viewModelScope.launch {
            repository.updateStockStatus(item.id, newStatus)
            if (_selectedPromo.value?.id == item.id) {
                _selectedPromo.value = item.copy(statusStok = newStatus)
            }
        }
    }

    fun toggleSave(item: PromoItem) {
        viewModelScope.launch {
            val savedNow = repository.toggleSave(item)
            if (_selectedPromo.value?.id == item.id) {
                val now = System.currentTimeMillis()
                _selectedPromo.value = item.copy(
                    isSaved = savedNow,
                    savedAtMillis = if (savedNow) now else null,
                    expiresAtMillis = if (savedNow) now + MallHuntConstants.SAVED_TTL_MILLIS else null
                )
            }
            _snackbarMessage.value = if (savedNow) {
                "Disimpan ke Tersimpan (auto-hapus dalam 14 hari)."
            } else {
                "Dihapus dari daftar Tersimpan."
            }
        }
    }

    fun deleteSaved(item: PromoItem) {
        viewModelScope.launch {
            repository.deleteSaved(item.id)
            if (_selectedPromo.value?.id == item.id) {
                _selectedPromo.value = null
            }
            _snackbarMessage.value = "Ringkasan dihapus."
        }
    }

    private fun isAllFreeMatch(item: PromoItem): Boolean {
        if (item.kategori == KategoriPromo.FREEBIES || item.kategori == KategoriPromo.GIVEAWAY) return true
        val lower = "${item.namaEvent} ${item.freeItem} ${item.ringkasan}".lowercase()
        return lower.contains("b1g1") || lower.contains("beli 1 gratis 1") ||
            lower.contains("gratis") || lower.contains("free")
    }

    private fun sortFeedItems(
        items: List<PromoItem>,
        mode: SortMode,
        nowMillis: Long,
        activePersonalHandle: String?
    ): List<PromoItem> = Companion.sortFeedItems(items, mode, nowMillis, activePersonalHandle)

    private fun matchesCityFilter(item: PromoItem, cityFilter: String): Boolean {
        if (cityFilter == "Semua Kota") return true
        val loc = "${item.kotaLokasi} ${item.namaMall}".lowercase()
        if (loc.contains("indonesia") || loc.contains("semua cabang") || loc.contains("nasional")) {
            return true
        }
        return when (cityFilter) {
            "Tangerang & BSD" -> loc.contains("tangerang") || loc.contains("bsd") || loc.contains("serpong") || loc.contains("bintaro")
            "Yogyakarta" -> loc.contains("yogyakarta") || loc.contains("jogja")
            else -> loc.contains(cityFilter.lowercase())
        }
    }

    private fun matchesExpandedQuery(item: PromoItem, expandedTerms: List<String>): Boolean {
        if (expandedTerms.isEmpty()) return true
        val searchable = buildString {
            append(item.authorHandle).append(' ')
            append(item.namaEvent).append(' ')
            append(item.freeItem).append(' ')
            append(item.ringkasan).append(' ')
            append(item.namaMall).append(' ')
            append(item.kotaLokasi).append(' ')
            append(item.syaratKlaim.joinToString(" ")).append(' ')
            append(item.tags.joinToString(" ")).append(' ')
            append(item.detectedCapabilities.joinToString(" "))
        }.lowercase()
        return expandedTerms.any { term -> searchable.contains(term) }
    }

    private data class FilterParams(
        val tab: AppTab,
        val query: String,
        val effort: EffortLevel?,
        val onlyAllFree: Boolean,
        val onlyMyThreads: Boolean,
        val onlyJustUploaded: Boolean
    )

    private data class StatusParams(
        val loggedIn: Boolean,
        val autoSyncing: Boolean,
        val now: Long
    )

    companion object {
        fun engagementScore(item: PromoItem): Int {
            return item.likeCount.coerceAtLeast(0) +
                (item.replyCount.coerceAtLeast(0) * 3) +
                (item.repostCount.coerceAtLeast(0) * 2)
        }

        fun sortFeedItems(
            items: List<PromoItem>,
            mode: SortMode,
            nowMillis: Long = System.currentTimeMillis(),
            activePersonalHandle: String? = null
        ): List<PromoItem> {
            return when (mode) {
                SortMode.NEWEST -> items.sortedWith(
                    compareBy<PromoItem> { item ->
                        if (item.statusStok == StockStatus.HABIS || item.validityStatus == PromoValidityStatus.KEDALUWARSA) 1 else 0
                    }.thenByDescending { it.eventTimestampMillis }
                        .thenByDescending { engagementScore(it) }
                )

                SortMode.MOST_ENGAGED -> items.sortedWith(
                    compareBy<PromoItem> { item ->
                        if (item.statusStok == StockStatus.HABIS || item.validityStatus == PromoValidityStatus.KEDALUWARSA) 1 else 0
                    }.thenByDescending { engagementScore(it) }
                        .thenByDescending { it.likeCount }
                        .thenByDescending { it.replyCount }
                        .thenByDescending { it.eventTimestampMillis }
                )

                SortMode.POPULAR_AND_NEWEST -> items.sortedWith(
                    compareBy<PromoItem> { item ->
                        if (item.statusStok == StockStatus.HABIS || item.validityStatus == PromoValidityStatus.KEDALUWARSA) 1 else 0
                    }.thenByDescending { item ->
                        val personalBoost = if (
                            item.sourceChannel in setOf("PERSONAL_FEED", "MY_PROFILE", "FOLLOWING") ||
                            (activePersonalHandle != null && item.authorHandle.equals(activePersonalHandle, ignoreCase = true))
                        ) 2.5 else 0.0
                        val ageMinutes = ((nowMillis - item.eventTimestampMillis).coerceAtLeast(0L) / 60_000.0)
                        personalBoost + (ln(1.0 + engagementScore(item)) * 28.0) - (ageMinutes * 0.015)
                    }.thenByDescending { engagementScore(it) }
                        .thenByDescending { it.eventTimestampMillis }
                )
            }
        }
    }
}
