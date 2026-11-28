package id.hpdealfinder.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.hpdealfinder.data.EffortLevel
import id.hpdealfinder.data.MallHuntConstants
import id.hpdealfinder.data.SortMode
import id.hpdealfinder.data.StockStatus
import id.hpdealfinder.data.ai.AiProviderId
import id.hpdealfinder.data.ai.LocalModelStatus
import id.hpdealfinder.data.local.PromoItem
import id.hpdealfinder.ui.components.AddManualSheet
import id.hpdealfinder.ui.components.AiSettingsSheet
import id.hpdealfinder.ui.components.PromoCard
import id.hpdealfinder.ui.components.PromoDetailSheet
import id.hpdealfinder.ui.components.SourceCodeExportDialog
import id.hpdealfinder.ui.components.ThreadsInAppBrowserDialog
import id.hpdealfinder.ui.theme.LocalMallHuntColors

private data class NavDestination(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val count: Int,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MallHuntApp(viewModel: RadarViewModel) {
    val state by viewModel.screenState.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val manualState by viewModel.manualState.collectAsStateWithLifecycle()
    val selectedPromo by viewModel.selectedPromo.collectAsStateWithLifecycle()
    val showAddSheet by viewModel.showAddSheet.collectAsStateWithLifecycle()
    val showSettingsSheet by viewModel.showSettingsSheet.collectAsStateWithLifecycle()
    val showCodeExportDialog by viewModel.showCodeExportDialog.collectAsStateWithLifecycle()
    val threadsBrowserRequest by viewModel.threadsBrowserRequest.collectAsStateWithLifecycle()
    val sharedDraftText by viewModel.sharedDraftText.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val semantic = LocalMallHuntColors.current

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (state.activeTab != AppTab.MALL && selectedPromo == null && !showAddSheet && !showSettingsSheet && !showCodeExportDialog && threadsBrowserRequest == null) {
        BackHandler {
            viewModel.selectTab(AppTab.MALL)
        }
    }

    val openExternalUrl: (String) -> Unit = { url ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(context, "Tidak dapat membuka tautan", Toast.LENGTH_SHORT).show()
        }
    }

    val destinations = remember(state.mallCount, state.promoCount, state.gratisanCount, state.totalSavedCount) {
        listOf(
            NavDestination(
                tab = AppTab.MALL,
                label = "Mall",
                selectedIcon = Icons.Filled.Storefront,
                unselectedIcon = Icons.Outlined.Storefront,
                count = state.mallCount,
                testTag = "nav_tab_mall"
            ),
            NavDestination(
                tab = AppTab.PROMO,
                label = "Promo",
                selectedIcon = Icons.Filled.LocalOffer,
                unselectedIcon = Icons.Outlined.LocalOffer,
                count = state.promoCount,
                testTag = "nav_tab_promo"
            ),
            NavDestination(
                tab = AppTab.GRATISAN,
                label = "Gratisan",
                selectedIcon = Icons.Filled.CardGiftcard,
                unselectedIcon = Icons.Outlined.CardGiftcard,
                count = state.gratisanCount,
                testTag = "nav_tab_gratisan"
            ),
            NavDestination(
                tab = AppTab.SAVED,
                label = "Simpan",
                selectedIcon = Icons.Filled.Bookmark,
                unselectedIcon = Icons.Outlined.BookmarkBorder,
                count = state.totalSavedCount,
                testTag = "nav_tab_saved"
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { viewModel.openAddSheet() },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_add_manual")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Posting atau Ringkas Link Threads"
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(color = semantic.hairline, thickness = 0.6.dp)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.background,
                            tonalElevation = 0.dp
                        ) {
                            destinations.forEach { dest ->
                                val selected = state.activeTab == dest.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (dest.count > 0) {
                                                    Badge(
                                                        containerColor = MaterialTheme.colorScheme.onSurface,
                                                        contentColor = MaterialTheme.colorScheme.background
                                                    ) {
                                                        Text(dest.count.toString())
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        destinations.forEach { dest ->
                            val selected = state.activeTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (dest.count > 0) {
                                                Badge {
                                                    Text(dest.count.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.testTag}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 700.dp)
                            .fillMaxWidth()
                    ) {
                        ThreadsHeaderBar(
                            state = state,
                            isSyncing = syncState is OperationUiState.Loading,
                            onCitySelected = viewModel::selectCity,
                            onAiProviderSelected = viewModel::selectAiProvider,
                            onOpenThreadsLogin = viewModel::openThreadsLogin,
                            onAddSecondAccount = viewModel::openThreadsAddSecondAccount,
                            onSwitchAccount = viewModel::switchThreadsAccount,
                            onRemoveAccount = viewModel::removeThreadsAccount,
                            onOpenSettings = viewModel::openSettingsSheet,
                            onOpenCodeExport = viewModel::openCodeExportDialog,
                            onSyncClick = {
                                val customQuery = state.searchQuery.takeIf { it.isNotBlank() }
                                viewModel.triggerSync(customKeyword = customQuery)
                            }
                        )

                        SearchBarRow(
                            query = state.searchQuery,
                            onQueryChange = viewModel::updateSearchQuery
                        )

                        TransformersModelStatusBar(
                            status = modelStatus,
                            onPreloadClick = { viewModel.preloadLocalModel() }
                        )

                        if (syncState is OperationUiState.Loading) {
                            SyncProgressBanner(
                                message = (syncState as OperationUiState.Loading).stepMessage
                            )
                        } else if (syncState is OperationUiState.Error) {
                            SyncErrorBanner(
                                message = (syncState as OperationUiState.Error).message,
                                onThreadsLogin = viewModel::openThreadsLogin,
                                onOpenSettings = viewModel::openSettingsSheet,
                                onRetry = {
                                    val customQuery = state.searchQuery.takeIf { it.isNotBlank() }
                                    viewModel.triggerSync(customKeyword = customQuery)
                                }
                            )
                        }

                        if (state.activeTab != AppTab.SAVED) {
                            FilterChipsStrip(
                                activeTab = state.activeTab,
                                sortMode = state.sortMode,
                                onlyAllFree = state.onlyAllFree,
                                onlyMyThreads = state.onlyMyThreads,
                                onlyJustUploaded = state.onlyJustUploaded,
                                selectedEffort = state.selectedEffort,
                                hideSoldOut = state.prefs.hideSoldOut,
                                onSortSelected = viewModel::selectSortMode,
                                onToggleAllFree = viewModel::toggleAllFreeFilter,
                                onToggleMyThreads = viewModel::toggleMyThreadsFilter,
                                onToggleJustUploaded = viewModel::toggleJustUploadedFilter,
                                onSelectEffort = viewModel::selectEffort,
                                onToggleHideSoldOut = viewModel::toggleHideSoldOut,
                                onOpenCodeExport = viewModel::openCodeExportDialog,
                                onOpenThreadsExternal = {
                                    val q = state.searchQuery.ifBlank {
                                        when (state.activeTab) {
                                            AppTab.MALL -> "event mall indonesia"
                                            AppTab.PROMO -> "promo diskon voucher mall"
                                            AppTab.GRATISAN -> "gratis freebie hibah giveaway"
                                            AppTab.SAVED -> "promo mall"
                                        }
                                    }
                                    openExternalUrl("https://www.threads.com/search?q=${Uri.encode(q)}&serp_type=tags")
                                },
                                onOpenThreadsInApp = {
                                    val q = state.searchQuery.ifBlank {
                                        when (state.activeTab) {
                                            AppTab.MALL -> "mall"
                                            AppTab.PROMO -> "promo"
                                            AppTab.GRATISAN -> "gratis"
                                            AppTab.SAVED -> "promo"
                                        }
                                    }
                                    viewModel.openThreadsInApp(
                                        url = "https://www.threads.com/search?q=${Uri.encode(q)}&serp_type=tags",
                                        title = "Trend Threads (#$q)"
                                    )
                                },
                                onOpenGoogleSearch = {
                                    val base = state.searchQuery.trim().ifBlank {
                                        when (state.activeTab) {
                                            AppTab.MALL -> "event mall grand opening bazaar"
                                            AppTab.PROMO -> "promo diskon voucher cashback mall"
                                            AppTab.GRATISAN -> "gratis freebie hibah sampel giveaway mall"
                                            AppTab.SAVED -> "promo gratis mall"
                                        }
                                    }
                                    val googleQ = "$base (gratis OR freebie OR diskon OR voucher OR mall) indonesia"
                                    openExternalUrl("https://www.google.com/search?q=${Uri.encode(googleQ)}")
                                }
                            )

                            HorizontalDivider(color = semantic.hairline, thickness = 0.6.dp)

                            val pullRefreshState = rememberPullToRefreshState()
                            val isManualRefreshing = syncState is OperationUiState.Loading
                            PullToRefreshBox(
                                isRefreshing = isManualRefreshing,
                                onRefresh = {
                                    val customQuery = state.searchQuery.takeIf { it.isNotBlank() }
                                    viewModel.triggerSync(customKeyword = customQuery)
                                },
                                state = pullRefreshState,
                                indicator = {
                                    PullToRefreshDefaults.Indicator(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .testTag("pull_to_refresh_indicator"),
                                        isRefreshing = isManualRefreshing,
                                        state = pullRefreshState,
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("pull_to_refresh_box")
                            ) {
                                RadarFeedList(
                                    activeTab = state.activeTab,
                                    sortMode = state.sortMode,
                                    items = state.filteredFeed,
                                    nowMillis = state.nowMillis,
                                    isSyncing = isManualRefreshing,
                                    onSyncClick = {
                                        val customQuery = state.searchQuery.takeIf { it.isNotBlank() }
                                        viewModel.triggerSync(customKeyword = customQuery)
                                    },
                                    onThreadsLoginClick = viewModel::openThreadsLogin,
                                    onCardClick = viewModel::openDetail,
                                    onToggleSave = viewModel::toggleSave,
                                    onUpdateStock = viewModel::updateStockStatus,
                                    onOpenSource = openExternalUrl
                                )
                            }
                        } else {
                            HorizontalDivider(color = semantic.hairline, thickness = 0.6.dp)
                            SavedSummaryList(
                                items = state.filteredSaved,
                                nowMillis = state.nowMillis,
                                onCardClick = viewModel::openDetail,
                                onDeleteSaved = viewModel::deleteSaved,
                                onUpdateStock = viewModel::updateStockStatus,
                                onOpenSource = openExternalUrl,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    selectedPromo?.let { promo ->
        PromoDetailSheet(
            item = promo,
            onDismiss = viewModel::closeDetail,
            onToggleSave = { viewModel.toggleSave(promo) },
            onDeleteSaved = { viewModel.deleteSaved(promo) },
            onUpdateStock = { status -> viewModel.updateStockStatus(promo, status) },
            onOpenSource = openExternalUrl,
            onOpenInAppThreads = { url ->
                viewModel.closeDetail()
                viewModel.openThreadsInApp(url = url, title = promo.namaEvent)
            }
        )
    }

    if (showAddSheet) {
        AddManualSheet(
            initialText = sharedDraftText,
            manualState = manualState,
            onDismiss = viewModel::closeAddSheet,
            onSubmit = { rawTextOrUrl, autoSave ->
                viewModel.analyzeManualInput(rawTextOrUrl, autoSave)
            }
        )
    }

    if (showSettingsSheet) {
        AiSettingsSheet(
            currentPrefs = state.prefs,
            modelStatus = modelStatus,
            onDismiss = viewModel::closeSettingsSheet,
            onPreloadModel = { modelId -> viewModel.preloadLocalModel(modelId) },
            onOpenCodeExport = {
                viewModel.closeSettingsSheet()
                viewModel.openCodeExportDialog()
            },
            onSaveSettings = viewModel::saveAiAndScraperSettings
        )
    }

    if (showCodeExportDialog) {
        SourceCodeExportDialog(
            onDismiss = viewModel::closeCodeExportDialog,
            onShowMessage = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    threadsBrowserRequest?.let { req ->
        ThreadsInAppBrowserDialog(
            initialUrl = req.url,
            title = req.title,
            isLoggedInInitially = state.isThreadsLoggedIn,
            isAddingNewAccount = req.isAddingNewAccount,
            savedAccounts = state.prefs.threadsAccounts,
            activeAccountId = state.prefs.activeAccountId,
            onDismiss = viewModel::closeThreadsBrowser,
            onLoginDetected = viewModel::onThreadsLoginDetected,
            onSwitchAccount = viewModel::switchThreadsAccount,
            onAddAnotherAccount = viewModel::openThreadsAddSecondAccount,
            onRemoveAccount = viewModel::removeThreadsAccount,
            onLogoutThreads = viewModel::logoutThreads,
            onOpenExternal = openExternalUrl
        )
    }
}

@Composable
private fun ThreadsHeaderBar(
    state: RadarScreenState,
    isSyncing: Boolean,
    onCitySelected: (String) -> Unit,
    onAiProviderSelected: (AiProviderId) -> Unit,
    onOpenThreadsLogin: () -> Unit,
    onAddSecondAccount: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCodeExport: () -> Unit,
    onSyncClick: () -> Unit
) {
    var cityMenuExpanded by remember { mutableStateOf(false) }
    var aiMenuExpanded by remember { mutableStateOf(false) }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    val semantic = LocalMallHuntColors.current

    val sectionTitle = when (state.activeTab) {
        AppTab.MALL -> "Event Mall"
        AppTab.PROMO -> "Promo & Disc"
        AppTab.GRATISAN -> "Gratisan"
        AppTab.SAVED -> "Tersimpan"
    }

    val syncLabel = remember(
        state.prefs.lastSyncMillis,
        state.prefs.periodicSyncEnabled,
        state.prefs.liveRefreshSeconds,
        state.isLiveAutoSyncing,
        state.nowMillis
    ) {
        val base = when {
            state.isLiveAutoSyncing -> "Live menyegarkan..."
            state.prefs.lastSyncMillis <= 0L -> "Threads Live · Multi-AI Keyless"
            else -> MallHuntConstants.formatRelativeTimeWib(state.prefs.lastSyncMillis, state.nowMillis)
        }
        val secs = state.prefs.liveRefreshSeconds
        val freqLabel = if (secs >= 60) "Auto ${secs / 60}m" else "Auto ${secs}d"
        if (state.prefs.periodicSyncEnabled) "$base · $freqLabel" else base
    }

    val aiShortLabel = when (state.prefs.preferredAiProvider) {
        AiProviderId.AUTO -> "AI Auto"
        AiProviderId.AI_OFFLINE -> "Offline"
        else -> state.prefs.preferredAiProvider.label.substringBefore(":")
    }

    val activeHandleLabel = state.prefs.activeAccount?.handle
        ?: if (state.isThreadsLoggedIn) "Akun ✓" else "Login Threads"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "@",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.background
                        )
                    }
                }
                Column {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = syncLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Surface(
                        onClick = { aiMenuExpanded = true },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(0.8.dp, semantic.hairline),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("btn_ai_switch")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = "Pilih Model AI Gratis",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = aiShortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Outlined.ArrowDropDown,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = aiMenuExpanded,
                        onDismissRequest = { aiMenuExpanded = false }
                    ) {
                        AiProviderId.entries.forEach { provider ->
                            val isSelected = state.prefs.preferredAiProvider == provider
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isSelected) "✓ ${provider.label}" else provider.label,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onAiProviderSelected(provider)
                                    aiMenuExpanded = false
                                }
                            )
                            if (provider == AiProviderId.AUTO || provider == AiProviderId.AI_8) {
                                HorizontalDivider()
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_open_settings")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Pengaturan AI & Sumber Threads",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (state.activeTab != AppTab.SAVED) {
                    Button(
                        onClick = onSyncClick,
                        enabled = !isSyncing,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("btn_sync_ai")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Sync Promo Threads",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Sync", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Row 2: Multi-Account Threads-ku Switcher + City Picker + Copy Code + Unique counter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Surface(
                    onClick = {
                        if (state.prefs.threadsAccounts.isEmpty()) {
                            onOpenThreadsLogin()
                        } else {
                            accountMenuExpanded = true
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = if (state.isThreadsLoggedIn) semantic.freeBg else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("btn_threads_login")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isThreadsLoggedIn) Icons.Filled.CheckCircle else Icons.Outlined.AccountCircle,
                            contentDescription = "Akun Threads-ku",
                            modifier = Modifier.size(15.dp),
                            tint = if (state.isThreadsLoggedIn) semantic.freeText else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = activeHandleLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.isThreadsLoggedIn) semantic.freeText else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (state.prefs.threadsAccounts.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowDropDown,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = if (state.isThreadsLoggedIn) semantic.freeText else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                DropdownMenu(
                    expanded = accountMenuExpanded,
                    onDismissRequest = { accountMenuExpanded = false }
                ) {
                    state.prefs.threadsAccounts.forEach { acc ->
                        val isActive = acc.id == state.prefs.activeAccount?.id
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isActive) "✓ ${acc.handle} (Aktif)" else acc.handle,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            trailingIcon = if (state.prefs.threadsAccounts.size > 1) {
                                {
                                    IconButton(
                                        onClick = {
                                            onRemoveAccount(acc.id)
                                            accountMenuExpanded = false
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Hapus ${acc.handle}",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            } else null,
                            onClick = {
                                onSwitchAccount(acc.id)
                                accountMenuExpanded = false
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("+ Tambah Akun Threads Ke-2") },
                        leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                        onClick = {
                            accountMenuExpanded = false
                            onAddSecondAccount()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Buka Browser Threads-ku") },
                        leadingIcon = { Icon(Icons.Outlined.AccountCircle, contentDescription = null) },
                        onClick = {
                            accountMenuExpanded = false
                            onOpenThreadsLogin()
                        }
                    )
                }
            }

            Box {
                Surface(
                    onClick = { cityMenuExpanded = true },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("btn_city_picker")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = "Pilih Kota",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = state.prefs.selectedCity,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }

                DropdownMenu(
                    expanded = cityMenuExpanded,
                    onDismissRequest = { cityMenuExpanded = false }
                ) {
                    MallHuntConstants.CITY_FILTERS.forEach { city ->
                        DropdownMenuItem(
                            text = { Text(city) },
                            onClick = {
                                onCitySelected(city)
                                cityMenuExpanded = false
                            }
                        )
                    }
                }
            }

            Surface(
                onClick = onOpenCodeExport,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .height(34.dp)
                    .testTag("btn_header_copy_code")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Code,
                        contentDescription = "Salin Semua Kode",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Salin Kode",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1
                    )
                }
            }

            val countBadge = when {
                state.uploadsLast30sCount > 0 -> "${state.uploadsLast30sCount} dlm 30d · ${state.totalFeedCount} unik"
                state.uploadsLast1mCount > 0 -> "${state.uploadsLast1mCount} dlm 1m · ${state.totalFeedCount} unik"
                else -> "${state.totalFeedCount} unik"
            }

            Text(
                text = countBadge,
                style = MaterialTheme.typography.labelMedium,
                color = if (state.uploadsLast1mCount > 0) semantic.freeText else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TransformersModelStatusBar(
    status: LocalModelStatus,
    onPreloadClick: () -> Unit
) {
    when (status) {
        is LocalModelStatus.Downloading -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(14.dp)
                )
                LinearProgressIndicator(
                    progress = { (status.percent.coerceIn(0, 100)) / 100f },
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${status.percent}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        is LocalModelStatus.Processing -> {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }
        is LocalModelStatus.Error -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "AI Offline Cepat Aktif",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onPreloadClick,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("Siapkan Lokal", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        is LocalModelStatus.Ready, LocalModelStatus.Idle -> Unit
    }
}

@Composable
private fun SearchBarRow(
    query: String,
    onQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                text = "Cari promo mall, gratis, atau @akun Threads...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.testTag("btn_clear_search")
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Bersihkan pencarian")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("search_bar_input")
    )
}

@Composable
private fun FilterChipsStrip(
    activeTab: AppTab,
    sortMode: SortMode,
    onlyAllFree: Boolean,
    onlyMyThreads: Boolean,
    onlyJustUploaded: Boolean,
    selectedEffort: EffortLevel?,
    hideSoldOut: Boolean,
    onSortSelected: (SortMode) -> Unit,
    onToggleAllFree: () -> Unit,
    onToggleMyThreads: () -> Unit,
    onToggleJustUploaded: () -> Unit,
    onSelectEffort: (EffortLevel?) -> Unit,
    onToggleHideSoldOut: () -> Unit,
    onOpenCodeExport: () -> Unit,
    onOpenThreadsExternal: () -> Unit,
    onOpenThreadsInApp: () -> Unit,
    onOpenGoogleSearch: () -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.onSurface,
        selectedLabelColor = MaterialTheme.colorScheme.background,
        selectedLeadingIconColor = MaterialTheme.colorScheme.background
    )

    val activeTabShort = when (activeTab) {
        AppTab.MALL -> "Mall"
        AppTab.PROMO -> "Promo"
        AppTab.GRATISAN -> "Gratisan"
        AppTab.SAVED -> "Simpan"
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            AssistChip(
                onClick = onOpenCodeExport,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Code,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Salin Kode") },
                modifier = Modifier.testTag("chip_open_code_export")
            )
        }

        item {
            Box {
                FilterChip(
                    selected = true,
                    colors = chipColors,
                    onClick = { sortMenuExpanded = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.SwapVert,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("$activeTabShort: ${sortMode.shortLabel}") },
                    modifier = Modifier.testTag("chip_sort_mode")
                )
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }
                ) {
                    SortMode.entries.forEach { mode ->
                        val isSelected = mode == sortMode
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isSelected) "✓ ${mode.label}" else mode.label,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSortSelected(mode)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }

        item {
            FilterChip(
                selected = onlyJustUploaded,
                colors = chipColors,
                onClick = onToggleJustUploaded,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Baru <30m") },
                modifier = Modifier.testTag("chip_just_uploaded")
            )
        }

        item {
            FilterChip(
                selected = onlyMyThreads,
                colors = chipColors,
                onClick = onToggleMyThreads,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Threads-ku") },
                modifier = Modifier.testTag("chip_my_threads")
            )
        }

        item {
            FilterChip(
                selected = onlyAllFree,
                colors = chipColors,
                onClick = onToggleAllFree,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.CardGiftcard,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Semua Gratis") },
                modifier = Modifier.testTag("chip_all_free")
            )
        }

        item {
            AssistChip(
                onClick = onOpenThreadsInApp,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        when (activeTab) {
                            AppTab.MALL -> "Trend Mall (APK)"
                            AppTab.PROMO -> "Trend Promo (APK)"
                            AppTab.GRATISAN -> "Trend Gratis (APK)"
                            AppTab.SAVED -> "Threads (APK)"
                        }
                    )
                },
                modifier = Modifier.testTag("chip_open_threads_inapp")
            )
        }

        item {
            AssistChip(
                onClick = onOpenThreadsExternal,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Threads ↗") },
                modifier = Modifier.testTag("chip_open_threads")
            )
        }

        item {
            AssistChip(
                onClick = onOpenGoogleSearch,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Google ↗") },
                modifier = Modifier.testTag("chip_open_google")
            )
        }

        item {
            FilterChip(
                selected = selectedEffort == EffortLevel.GRATIS_MURNI,
                colors = chipColors,
                onClick = { onSelectEffort(EffortLevel.GRATIS_MURNI) },
                label = { Text("Gratis Murni") },
                modifier = Modifier.testTag("chip_effort_gratis")
            )
        }
        item {
            FilterChip(
                selected = selectedEffort == EffortLevel.MODAL_REVIEW,
                colors = chipColors,
                onClick = { onSelectEffort(EffortLevel.MODAL_REVIEW) },
                label = { Text("Modal Review") },
                modifier = Modifier.testTag("chip_effort_review")
            )
        }
        item {
            FilterChip(
                selected = hideSoldOut,
                colors = chipColors,
                onClick = onToggleHideSoldOut,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Sembunyikan Habis") },
                modifier = Modifier.testTag("chip_hide_sold_out")
            )
        }
    }
}

@Composable
private fun SyncProgressBanner(message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SyncErrorBanner(
    message: String,
    onThreadsLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onRetry: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onThreadsLogin,
                    modifier = Modifier.testTag("btn_error_login")
                ) {
                    Text("Login Threads")
                }
                TextButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("btn_error_settings")
                ) {
                    Text("Pengaturan")
                }
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("btn_retry_sync")
                ) {
                    Text("Coba Lagi")
                }
            }
        }
    }
}

@Composable
private fun RadarFeedList(
    activeTab: AppTab,
    sortMode: SortMode,
    items: List<PromoItem>,
    nowMillis: Long,
    isSyncing: Boolean,
    onSyncClick: () -> Unit,
    onThreadsLoginClick: () -> Unit,
    onCardClick: (PromoItem) -> Unit,
    onToggleSave: (PromoItem) -> Unit,
    onUpdateStock: (PromoItem, StockStatus) -> Unit,
    onOpenSource: (String) -> Unit
) {
    val semantic = LocalMallHuntColors.current
    val emptyTitle = when (activeTab) {
        AppTab.MALL -> if (isSyncing) "Mengambil event mall terbaru..." else "Belum ada Event Mall aktif"
        AppTab.PROMO -> if (isSyncing) "Mengambil promo & diskon..." else "Belum ada Promo & Diskon aktif"
        AppTab.GRATISAN -> if (isSyncing) "Mengambil gratisan & giveaway..." else "Belum ada info Gratisan aktif"
        AppTab.SAVED -> "Belum ada ringkasan tersimpan"
    }

    if (items.isEmpty()) {
        EmptyStateView(
            title = emptyTitle,
            subtitle = "Tarik ke bawah untuk refresh atau tekan Sync guna menyinkronkan timeline Threads-ku + postingan publik terbaru (bebas duplikat, urut like terbanyak & terbaru).",
            actionLabel = if (!isSyncing) "Sync Threads Sekarang" else null,
            secondaryActionLabel = if (!isSyncing) "Hubungkan Akun Threads" else null,
            onActionClick = onSyncClick,
            onSecondaryActionClick = onThreadsLoginClick,
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 92.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "sort_summary_header", contentType = "header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = if (sortMode == SortMode.NEWEST) Icons.Outlined.Bolt else Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = if (sortMode == SortMode.NEWEST) MaterialTheme.colorScheme.onSurface else semantic.likeRed,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${sortMode.label} • ${items.size} postingan unik",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(color = semantic.hairline, thickness = 0.6.dp)
        }

        items(
            items = items,
            key = { it.id },
            contentType = { "promo_thread" }
        ) { promo ->
            PromoCard(
                item = promo,
                isSavedTab = false,
                nowMillis = nowMillis,
                onCardClick = { onCardClick(promo) },
                onToggleSave = { onToggleSave(promo) },
                onUpdateStock = { status -> onUpdateStock(promo, status) },
                onOpenSource = onOpenSource
            )
        }
    }
}

@Composable
private fun SavedSummaryList(
    items: List<PromoItem>,
    nowMillis: Long,
    onCardClick: (PromoItem) -> Unit,
    onDeleteSaved: (PromoItem) -> Unit,
    onUpdateStock: (PromoItem, StockStatus) -> Unit,
    onOpenSource: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) {
        EmptyStateView(
            title = "Belum ada ringkasan tersimpan",
            subtitle = "Tekan ikon bookmark pada kartu di tab Mall, Promo, atau Gratisan untuk menyimpannya (auto-hapus setelah 14 hari).",
            actionLabel = null,
            secondaryActionLabel = null,
            onActionClick = {},
            onSecondaryActionClick = {},
            modifier = modifier
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 92.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "saved_info_banner", contentType = "banner") {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "Ringkasan yang disimpan bertahan 14 hari lalu otomatis terhapus agar HP tetap ringan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        items(
            items = items,
            key = { "saved_${it.id}" },
            contentType = { "promo_saved" }
        ) { promo ->
            PromoCard(
                item = promo,
                isSavedTab = true,
                nowMillis = nowMillis,
                onCardClick = { onCardClick(promo) },
                onToggleSave = {},
                onDeleteSaved = { onDeleteSaved(promo) },
                onUpdateStock = { status -> onUpdateStock(promo, status) },
                onOpenSource = onOpenSource
            )
        }
    }
}

@Composable
private fun EmptyStateView(
    title: String,
    subtitle: String,
    actionLabel: String?,
    secondaryActionLabel: String?,
    onActionClick: () -> Unit,
    onSecondaryActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(62.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "@",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.background
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null) {
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("btn_empty_sync")
                ) {
                    Text(actionLabel)
                }
            }
            if (secondaryActionLabel != null) {
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onSecondaryActionClick,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(secondaryActionLabel)
                }
            }
        }
    }
}
