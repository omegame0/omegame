package com.example.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.core.AppLanguage
import com.example.core.AppStrings
import com.example.core.ExportVaultHelper
import com.example.core.LocalAppStrings
import com.example.core.NetworkMonitor
import com.example.core.NotificationHelper
import com.example.core.UserRole
import com.example.core.performSignOut
import com.example.core.stringsFor
import com.example.data.local.OmegameDatabase
import com.example.data.local.StorePreferences
import com.example.data.model.DealItem
import com.example.data.remote.NetworkModule
import com.example.data.repository.AiSentimentRepository
import com.example.data.repository.CatalogRepository
import com.example.data.repository.LibraryImportRepository
import com.example.data.repository.UserSyncRepository
import com.example.ui.components.AccountManagerDialog
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.HairlineDivider
import com.example.ui.components.LinkedStoresDialog
import com.example.ui.components.NotificationCenterSheet
import com.example.ui.components.OmegameIcons
import com.example.ui.components.openExternalUrl
import com.example.ui.components.sharePlainText
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AssetsScreen
import com.example.ui.screens.DropsScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.GameDetailScreen
import com.example.ui.screens.LibraryImportSheet
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoreScreen
import com.example.ui.screens.TrendingScreen
import com.example.ui.screens.WishlistScreen
import com.example.ui.theme.LocalAppCustomization
import com.example.ui.theme.OmegameTheme
import com.example.ui.theme.OmegameThemes
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun OmegameMainApp(
    currentUserId: String,
    pendingDeepLinkUri: Uri? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { lazy { CredentialManager.create(context) } }

    val viewModel: OmegameViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                val dbId = appCtx.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(dbId)
                val dao = OmegameDatabase.getInstance(appCtx).dao()
                OmegameViewModel(
                    appContext = appCtx,
                    userId = currentUserId,
                    catalogRepo = CatalogRepository(
                        dao = dao,
                        epicGamesApi = NetworkModule.epicGamesApi,
                        steamStorefrontApi = NetworkModule.steamStorefrontApi,
                        gogCatalogApi = NetworkModule.gogCatalogApi,
                    ),
                    userSyncRepo = UserSyncRepository(db = firestore, dao = dao),
                    aiRepo = AiSentimentRepository(),
                    storePreferences = StorePreferences(appCtx),
                    networkMonitor = NetworkMonitor(appCtx),
                    libraryImportRepo = LibraryImportRepository(
                        dao = dao,
                        steamStorefrontApi = NetworkModule.steamStorefrontApi,
                        gogCatalogApi = NetworkModule.gogCatalogApi,
                    ),
                    firestore = firestore,
                )
            }
        },
    )

    var hasNotificationPermission by remember(context) {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted || NotificationHelper.hasNotificationPermission(context)
    }

    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            hasNotificationPermission = NotificationHelper.hasNotificationPermission(context)
        }
    }

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val giveawaysState by viewModel.giveawaysState.collectAsStateWithLifecycle()
    val allGiveaways by viewModel.allGiveaways.collectAsStateWithLifecycle()
    val freeToPlayState by viewModel.freeToPlayState.collectAsStateWithLifecycle()
    val allFreeToPlay by viewModel.allFreeToPlay.collectAsStateWithLifecycle()
    val filteredFreeToPlay by viewModel.filteredFreeToPlay.collectAsStateWithLifecycle()
    val f2pGenres by viewModel.f2pGenres.collectAsStateWithLifecycle()
    val f2pSearchQuery by viewModel.f2pSearchQuery.collectAsStateWithLifecycle()
    val selectedF2pGenre by viewModel.selectedF2pGenre.collectAsStateWithLifecycle()
    val f2pErrorBanner by viewModel.f2pErrorBanner.collectAsStateWithLifecycle()
    val isF2pRefreshing by viewModel.isF2pRefreshing.collectAsStateWithLifecycle()
    val dealsState by viewModel.dealsState.collectAsStateWithLifecycle()
    val mergedDeals by viewModel.mergedDeals.collectAsStateWithLifecycle()
    val assetsState by viewModel.assetsState.collectAsStateWithLifecycle()
    val isAssetsRefreshing by viewModel.isAssetsRefreshing.collectAsStateWithLifecycle()
    val trendingState by viewModel.trendingState.collectAsStateWithLifecycle()
    val selectedPlatform by viewModel.selectedGiveawayPlatform.collectAsStateWithLifecycle()
    val selectedType by viewModel.selectedGiveawayType.collectAsStateWithLifecycle()
    val selectedSource by viewModel.selectedGiveawaySource.collectAsStateWithLifecycle()
    val dropSearchQuery by viewModel.dropSearchQuery.collectAsStateWithLifecycle()
    val selectedDropSort by viewModel.selectedDropSort.collectAsStateWithLifecycle()
    val hideClaimedDrops by viewModel.hideClaimedDrops.collectAsStateWithLifecycle()
    val limitedTimeOnly by viewModel.limitedTimeOnly.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadNotificationCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedStoreId by viewModel.selectedStoreId.collectAsStateWithLifecycle()
    val selectedSort by viewModel.selectedSort.collectAsStateWithLifecycle()
    val region by viewModel.region.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val wishlist by viewModel.localWishlist.collectAsStateWithLifecycle()
    val alertsState by viewModel.alertsState.collectAsStateWithLifecycle()
    val claimedState by viewModel.claimedGiveawaysState.collectAsStateWithLifecycle()
    val claimedIds by viewModel.claimedIds.collectAsStateWithLifecycle()
    val totalSavedUsd by viewModel.totalSavedUsd.collectAsStateWithLifecycle()
    val selectedDetail by viewModel.selectedDetail.collectAsStateWithLifecycle()
    val aiSummaryState by viewModel.aiSummaryState.collectAsStateWithLifecycle()
    val storePrefs by viewModel.storePrefs.collectAsStateWithLifecycle()
    val coinLedgerState by viewModel.coinLedgerState.collectAsStateWithLifecycle()
    val lastCrateOutcome by viewModel.lastCrateOutcome.collectAsStateWithLifecycle()
    val isStoreBusy by viewModel.isStoreActionBusy.collectAsStateWithLifecycle()
    val customization by viewModel.customization.collectAsStateWithLifecycle()
    val importedLibrary by viewModel.importedLibrary.collectAsStateWithLifecycle()
    val isImportingLibrary by viewModel.isImportingLibrary.collectAsStateWithLifecycle()
    val lastImportSummary by viewModel.lastImportSummary.collectAsStateWithLifecycle()
    val importErrorMessage by viewModel.importErrorMessage.collectAsStateWithLifecycle()
    val libraryValuation by viewModel.libraryValuation.collectAsStateWithLifecycle()
    val isSyncingSteam by viewModel.isSyncingSteam.collectAsStateWithLifecycle()
    val epicSyncState by viewModel.epicSyncState.collectAsStateWithLifecycle()
    val showEpicLoginDialog by viewModel.showEpicLoginDialog.collectAsStateWithLifecycle()
    val isRefreshingValues by viewModel.isRefreshingValues.collectAsStateWithLifecycle()
    val manualSearchResults by viewModel.manualSearchResults.collectAsStateWithLifecycle()
    val isSearchingManual by viewModel.isSearchingManual.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val isDownloadingUpdate by viewModel.isDownloadingUpdate.collectAsStateWithLifecycle()
    val updateDownloadProgress by viewModel.updateDownloadProgress.collectAsStateWithLifecycle()
    val updateErrorMessage by viewModel.updateErrorMessage.collectAsStateWithLifecycle()
    val needsUnknownSourcesPermission by viewModel.needsUnknownSourcesPermission.collectAsStateWithLifecycle()
    val isAdminActionBusy by viewModel.isAdminActionBusy.collectAsStateWithLifecycle()
    val adminStatusMessage by viewModel.adminStatusMessage.collectAsStateWithLifecycle()
    val recentBroadcasts by viewModel.recentBroadcasts.collectAsStateWithLifecycle()
    val isLoadingBroadcasts by viewModel.isLoadingBroadcasts.collectAsStateWithLifecycle()
    val userRole = remember(profile?.accountNumber) { UserRole.fromProfile(profile) }
    val dbStorefronts by viewModel.storefronts.collectAsStateWithLifecycle()
    val dbLinkableStores by viewModel.linkableStores.collectAsStateWithLifecycle()
    val externalStorefronts = remember(dbStorefronts) {
        dbStorefronts.filter {
            it.category == com.example.core.StoreCategory.CONSOLE ||
                it.category == com.example.core.StoreCategory.MOBILE
        }
    }

    val wishlistedIds = remember(wishlist) { wishlist.map { it.gameId }.toSet() }
    val activeThemeId = storePrefs.activeThemeId
    val activeTheme = remember(activeThemeId) { OmegameThemes.byId(activeThemeId) }
    val appLanguage = remember(storePrefs.appLanguageCode) { AppLanguage.fromCode(storePrefs.appLanguageCode) }
    val appStrings = remember(appLanguage) { stringsFor(appLanguage) }
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, customization.fontScaleFactor) {
        Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * customization.fontScaleFactor,
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var activeTab by rememberSaveable { mutableStateOf(MainTab.DROPS) }
    var appliedInitialDbPrefs by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(profile?.userId) {
        val loaded = profile
        if (loaded != null && !appliedInitialDbPrefs) {
            appliedInitialDbPrefs = true
            if (loaded.autoSyncPreferences) {
                activeTab = tabFromDbKey(loaded.defaultTab)
                val cloudLang = AppLanguage.fromCode(loaded.preferredLanguage)
                if (loaded.preferredLanguage.isNotBlank() && cloudLang != appLanguage) {
                    viewModel.setAppLanguage(cloudLang)
                }
            }
        }
    }
    LaunchedEffect(pendingDeepLinkUri) {
        val uri = pendingDeepLinkUri ?: return@LaunchedEffect
        activeTab = MainTab.LIBRARY
        viewModel.handleSteamDeepLink(uri)
        onDeepLinkConsumed()
    }
    var lastOpenedDeal by remember { mutableStateOf<DealItem?>(null) }
    var showLinkedStoresDialog by remember { mutableStateOf(false) }
    var showAccountManagerDialog by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showLibraryImportSheet by remember { mutableStateOf(false) }
    var showSettingsScreen by rememberSaveable { mutableStateOf(false) }
    var showStoreScreen by rememberSaveable { mutableStateOf(false) }
    var showAdminScreen by rememberSaveable { mutableStateOf(false) }
    var showTrendingOverlay by rememberSaveable { mutableStateOf(false) }

    OmegameTheme(
        themeId = activeThemeId,
        cornerStyle = customization.cornerStyle,
    ) {
        CompositionLocalProvider(
            LocalAppStrings provides appStrings,
            LocalAppCustomization provides customization,
            LocalDensity provides scaledDensity,
            LocalLayoutDirection provides appLanguage.layoutDirection,
        ) {
        val detailOpen = selectedDetail != null
        if (detailOpen && selectedDetail != null) {
            val currentGameId = (selectedDetail as? UiState.Success)?.data?.deal?.gameId ?: lastOpenedDeal?.gameId
            Box(modifier = Modifier.fillMaxSize()) {
                GameDetailScreen(
                    detailState = selectedDetail!!,
                    aiState = aiSummaryState,
                    region = region,
                    isWishlisted = currentGameId != null && wishlistedIds.contains(currentGameId),
                    onBack = { viewModel.clearDetail() },
                    onToggleWishlist = { viewModel.toggleWishlist(it) },
                    onSaveAlert = { gid, title, target, pct, free ->
                        viewModel.savePriceAlert(gid, title, target, pct, free)
                    },
                    onRequestNotificationPermission = requestNotifications,
                    onAnalyzeAi = { viewModel.generateAiSentiment(it) },
                    onRetry = { lastOpenedDeal?.let { viewModel.openGameDetail(it) } },
                    externalStorefronts = externalStorefronts,
                )
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                )
            }
            return@CompositionLocalProvider
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            if (showAdminScreen) {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                ) { innerPadding ->
                    val activeDrops = (assetsState as? UiState.Success)?.data?.limitedTime.orEmpty()
                    AdminPanelScreen(
                        role = userRole,
                        accountNumber = profile?.accountNumber,
                        isBusy = isAdminActionBusy,
                        statusMessage = adminStatusMessage,
                        onSendNotification = viewModel::sendAdminBroadcast,
                        onPublishRelease = viewModel::publishCreatorRelease,
                        onBack = { showAdminScreen = false },
                        activeAssetDrops = activeDrops,
                        onPublishAsset = viewModel::publishCreatorAsset,
                        onDeleteAsset = viewModel::deleteCreatorAsset,
                        recentBroadcasts = recentBroadcasts,
                        isLoadingBroadcasts = isLoadingBroadcasts,
                        onRefreshBroadcasts = viewModel::refreshRecentBroadcasts,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            } else if (showTrendingOverlay) {
                BackHandler { showTrendingOverlay = false }
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                ) { innerPadding ->
                    TrendingScreen(
                        trendingState = trendingState,
                        region = region,
                        isOnline = isOnline,
                        onOpenDetail = { deal ->
                            lastOpenedDeal = deal
                            viewModel.openGameDetail(deal)
                        },
                        onRetry = viewModel::refreshAll,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            } else if (showStoreScreen) {
                BackHandler { showStoreScreen = false }
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                ) { innerPadding ->
                    StoreScreen(
                        profile = profile,
                        activeThemeId = activeThemeId,
                        coinLedgerState = coinLedgerState,
                        isStoreBusy = isStoreBusy,
                        lastCrateOutcome = lastCrateOutcome,
                        onClearCrateOutcome = viewModel::clearLastCrateOutcome,
                        onOpenMysteryCrate = viewModel::openMysteryCrate,
                        onSelectOrUnlockCosmetic = viewModel::selectOrUnlockCosmetic,
                        onSelectOrUnlockTheme = viewModel::selectOrUnlockTheme,
                        isOnline = isOnline,
                        onRetry = viewModel::retryUserSync,
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            } else if (showSettingsScreen) {
                val alertList = (alertsState as? UiState.Success)?.data ?: emptyList()
                val claimedList = (claimedState as? UiState.Success)?.data ?: emptyList()
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                ) { innerPadding ->
                    SettingsScreen(
                        selectedLanguage = appLanguage,
                        region = region,
                        activeThemeName = activeTheme.name,
                        linkedStoresCount = storePrefs.linkedStoreIds.size,
                        autoFreeWatchEnabled = storePrefs.autoFreeWatchEnabled,
                        notifyFreeGamesEnabled = storePrefs.notifyFreeGamesEnabled,
                        notifyGiveawaysEnabled = storePrefs.notifyGiveawaysEnabled,
                        limitedTimeOnly = limitedTimeOnly,
                        hideClaimedDrops = hideClaimedDrops,
                        wishlistCount = wishlist.size,
                        alertsCount = alertList.size,
                        claimedCount = claimedList.size,
                        onLanguageSelected = viewModel::setAppLanguage,
                        onRegionSelected = viewModel::setRegion,
                        onOpenThemeStore = {
                            showSettingsScreen = false
                            showStoreScreen = true
                        },
                        onManageStores = { showLinkedStoresDialog = true },
                        onToggleAutoFreeWatch = { enabled ->
                            if (enabled) requestNotifications()
                            viewModel.toggleAutoFreeWatch(enabled)
                        },
                        onToggleNotifyFreeGames = { enabled ->
                            if (enabled) requestNotifications()
                            viewModel.toggleNotifyFreeGames(enabled)
                        },
                        onToggleNotifyGiveaways = { enabled ->
                            if (enabled) requestNotifications()
                            viewModel.toggleNotifyGiveaways(enabled)
                        },
                        onToggleLimitedTimeOnly = viewModel::toggleLimitedTimeOnly,
                        onToggleHideClaimedDrops = viewModel::toggleHideClaimedDrops,
                        onExportJson = {
                            val json = ExportVaultHelper.exportVaultAsJson(
                                wishlist = wishlist,
                                alerts = alertList,
                                claimed = claimedList,
                            )
                            sharePlainText(context, "omegame Vault Export (JSON)", json)
                        },
                        onExportMarkdown = {
                            val md = ExportVaultHelper.exportVaultAsMarkdown(
                                wishlist = wishlist,
                                alerts = alertList,
                                claimed = claimedList,
                                region = region,
                            )
                            sharePlainText(context, "omegame Vault Export (Markdown)", md)
                        },
                        onClearCache = viewModel::clearLocalCache,
                        onOpenAccountManager = { showAccountManagerDialog = true },
                        onSignOut = {
                            performSignOut(
                                credentialManager = credentialManager.value,
                                scope = scope,
                                onSignOutComplete = onSignedOut,
                            )
                        },
                        onBack = { showSettingsScreen = false },
                        modifier = Modifier.padding(innerPadding),
                        ownerEmail = profile?.ownerEmail ?: profile?.email,
                        customization = customization,
                        onSaveBio = viewModel::saveBio,
                        onSelectGenre = viewModel::setFavoriteGenre,
                        onSelectCardStyle = viewModel::setCardStyle,
                        onSelectCornerStyle = viewModel::setCornerStyle,
                        onSelectFontScale = viewModel::setFontScaleMode,
                        onSelectDefaultTab = viewModel::setDefaultTab,
                        onToggleShowSavingsBadge = viewModel::setShowSavingsBadge,
                        onToggleShowStoreNames = viewModel::setShowStoreNames,
                        onToggleCompactPrices = viewModel::setCompactPrices,
                        onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                        showAdminConsole = userRole.canSendNotifications,
                        adminRoleLabel = userRole.label,
                        onOpenAdminConsole = {
                            showSettingsScreen = false
                            showAdminScreen = true
                        },
                    )
                }
            } else {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (!useNavRail) {
                        Column {
                            HairlineDivider()
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    val label = localizedTabLabel(tab, appStrings)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { activeTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = label,
                                            )
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        ),
                                        modifier = Modifier.testTag("nav_${tab.route}"),
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                val label = localizedTabLabel(tab, appStrings)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = label,
                                        )
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (activeTab) {
                            MainTab.DROPS -> DropsScreen(
                                giveawaysState = giveawaysState,
                                allGiveaways = allGiveaways,
                                selectedPlatform = selectedPlatform,
                                selectedType = selectedType,
                                selectedSource = selectedSource,
                                unreadNotificationCount = unreadNotificationCount,
                                claimedIds = claimedIds,
                                totalSavedUsd = totalSavedUsd,
                                autoFreeWatchEnabled = storePrefs.autoFreeWatchEnabled,
                                linkedStoreIds = storePrefs.linkedStoreIds,
                                region = region,
                                isOnline = isOnline,
                                isRefreshing = isRefreshing,
                                onPlatformSelected = viewModel::setGiveawayPlatformFilter,
                                onTypeSelected = viewModel::setGiveawayTypeFilter,
                                onSourceSelected = viewModel::setGiveawaySourceFilter,
                                onOpenNotifications = { showNotificationsSheet = true },
                                onToggleClaim = viewModel::toggleClaimGiveaway,
                                onToggleAutoFreeWatch = { enabled ->
                                    if (enabled) requestNotifications()
                                    viewModel.toggleAutoFreeWatch(enabled)
                                },
                                onManageStores = { showLinkedStoresDialog = true },
                                onRefresh = viewModel::refreshAll,
                                dropSearchQuery = dropSearchQuery,
                                selectedDropSort = selectedDropSort,
                                hideClaimedDrops = hideClaimedDrops,
                                limitedTimeOnly = limitedTimeOnly,
                                onDropSearchChange = viewModel::setDropSearchQuery,
                                onDropSortSelected = viewModel::setDropSortOption,
                                onToggleHideClaimed = viewModel::toggleHideClaimedDrops,
                                onToggleLimitedTimeOnly = viewModel::toggleLimitedTimeOnly,
                                onOpenSettings = { showSettingsScreen = true },
                                freeToPlayState = freeToPlayState,
                                filteredFreeToPlay = filteredFreeToPlay,
                                f2pGenres = f2pGenres,
                                f2pTotalCount = allFreeToPlay.size,
                                f2pSearchQuery = f2pSearchQuery,
                                selectedF2pGenre = selectedF2pGenre,
                                f2pErrorBanner = f2pErrorBanner,
                                isF2pRefreshing = isF2pRefreshing,
                                onF2pSearchChange = viewModel::setF2pSearchQuery,
                                onF2pGenreSelected = viewModel::setF2pGenreFilter,
                                onRetryFreeToPlay = viewModel::refreshFreeToPlay,
                            )

                            MainTab.ASSETS -> AssetsScreen(
                                assetsState = assetsState,
                                isOnline = isOnline,
                                isRefreshing = isAssetsRefreshing,
                                onRefresh = viewModel::refreshAssets,
                            )

                            MainTab.EXPLORE -> ExploreScreen(
                                dealsState = dealsState,
                                searchQuery = searchQuery,
                                selectedStoreId = selectedStoreId,
                                selectedSort = selectedSort,
                                wishlistedIds = wishlistedIds,
                                region = region,
                                isOnline = isOnline,
                                onSearchChange = viewModel::updateSearchQuery,
                                onStoreSelected = viewModel::selectStoreFilter,
                                onSortSelected = viewModel::selectSort,
                                onToggleWishlist = viewModel::toggleWishlist,
                                onOpenDetail = { deal ->
                                    lastOpenedDeal = deal
                                    viewModel.openGameDetail(deal)
                                },
                                onRetry = viewModel::refreshAll,
                                allStorefronts = dbStorefronts,
                                mergedDeals = mergedDeals,
                                onOpenTrending = { showTrendingOverlay = true },
                            )

                            MainTab.LIBRARY -> LibraryScreen(
                                games = importedLibrary,
                                valuation = libraryValuation,
                                region = region,
                                linkedSteamProfile = storePrefs.linkedSteamProfile,
                                lastSteamSyncEpoch = storePrefs.lastSteamSyncEpoch,
                                isSyncingSteam = isSyncingSteam,
                                isRefreshingValues = isRefreshingValues,
                                manualSearchResults = manualSearchResults,
                                isSearchingManual = isSearchingManual,
                                onSearchManual = viewModel::searchManualGames,
                                onClearManualSearch = viewModel::clearManualSearch,
                                onAddManualCandidate = viewModel::addManualCandidate,
                                onAddCustomGame = viewModel::addCustomLibraryGame,
                                onDeleteGame = viewModel::deleteImportedGame,
                                onSyncSteam = viewModel::syncSteamLibrary,
                                onDisconnectSteam = viewModel::disconnectSteamProfile,
                                onRefreshValues = viewModel::refreshImportedValues,
                                onOpenImportSheet = { showLibraryImportSheet = true },
                                epicSyncState = epicSyncState,
                                onConnectEpic = viewModel::openEpicConnectDialog,
                                onSyncEpicNow = viewModel::syncEpicLibraryNow,
                                onUnlinkEpic = viewModel::unlinkEpicAccount,
                            )

                            MainTab.WISHLIST -> WishlistScreen(
                                profile = profile,
                                wishlist = wishlist,
                                alertsState = alertsState,
                                claimedState = claimedState,
                                totalSavedUsd = totalSavedUsd,
                                linkedStoreIds = storePrefs.linkedStoreIds,
                                region = region,
                                isOnline = isOnline,
                                onRegionSelected = viewModel::setRegion,
                                onManageStores = { showLinkedStoresDialog = true },
                                onOpenAccountManager = { showAccountManagerDialog = true },
                                onOpenDetail = { deal ->
                                    lastOpenedDeal = deal
                                    viewModel.openGameDetail(deal)
                                },
                                onRemoveWishlist = viewModel::toggleWishlist,
                                onUpdateNote = viewModel::updateNote,
                                onSaveAlert = viewModel::savePriceAlert,
                                onToggleAlert = viewModel::toggleAlert,
                                onDeleteAlert = viewModel::deleteAlert,
                                onRequestNotificationPermission = requestNotifications,
                                onSyncNow = viewModel::refreshAll,
                                onSignOut = {
                                    performSignOut(
                                        credentialManager = credentialManager.value,
                                        scope = scope,
                                        onSignOutComplete = onSignedOut,
                                    )
                                },
                                onOpenSettings = { showSettingsScreen = true },
                                importedLibraryCount = importedLibrary.size,
                                unmatchedLibraryCount = importedLibrary.count { !it.isMatched },
                                onOpenLibraryImport = { showLibraryImportSheet = true },
                                linkableStores = dbLinkableStores,
                                importedLibrary = importedLibrary,
                                onShareLibrary = { shareText ->
                                    sharePlainText(context, "My omegame Library", shareText)
                                },
                            )
                        }
                    }
                }
            }
            }

            if (showLinkedStoresDialog) {
                LinkedStoresDialog(
                    linkedStoreIds = storePrefs.linkedStoreIds,
                    onToggleStore = viewModel::toggleLinkedStore,
                    onDismiss = { showLinkedStoresDialog = false },
                    linkableStores = dbLinkableStores,
                )
            }

            if (showAccountManagerDialog) {
                val alertList = (alertsState as? UiState.Success)?.data ?: emptyList()
                val claimedList = (claimedState as? UiState.Success)?.data ?: emptyList()
                AccountManagerDialog(
                    profile = profile,
                    region = region,
                    linkedStoresCount = storePrefs.linkedStoreIds.size,
                    activeThemeName = activeTheme.name,
                    onSaveDisplayName = viewModel::updateDisplayName,
                    onRegionSelected = viewModel::setRegion,
                    onOpenStore = {
                        showAccountManagerDialog = false
                        showStoreScreen = true
                    },
                    onManageStores = { showLinkedStoresDialog = true },
                    onClearCache = viewModel::clearLocalCache,
                    wishlistCount = wishlist.size,
                    alertsCount = alertList.size,
                    claimedCount = claimedList.size,
                    onExportJson = {
                        val json = ExportVaultHelper.exportVaultAsJson(
                            wishlist = wishlist,
                            alerts = alertList,
                            claimed = claimedList,
                        )
                        sharePlainText(context, "omegame Vault Export (JSON)", json)
                    },
                    onExportMarkdown = {
                        val md = ExportVaultHelper.exportVaultAsMarkdown(
                            wishlist = wishlist,
                            alerts = alertList,
                            claimed = claimedList,
                            region = region,
                        )
                        sharePlainText(context, "omegame Vault Export (Markdown)", md)
                    },
                    onDeleteAccountData = {
                        viewModel.deleteAccountData {
                            performSignOut(
                                credentialManager = credentialManager.value,
                                scope = scope,
                                onSignOutComplete = onSignedOut,
                            )
                        }
                    },
                    onSignOut = {
                        performSignOut(
                            credentialManager = credentialManager.value,
                            scope = scope,
                            onSignOutComplete = onSignedOut,
                        )
                    },
                    onDismiss = { showAccountManagerDialog = false },
                )
            }

            if (showNotificationsSheet) {
                NotificationCenterSheet(
                    notifications = notifications,
                    hasSystemPermission = hasNotificationPermission,
                    notifyFreeGamesEnabled = storePrefs.notifyFreeGamesEnabled,
                    notifyGiveawaysEnabled = storePrefs.notifyGiveawaysEnabled,
                    onRequestPermission = requestNotifications,
                    onToggleNotifyFreeGames = { enabled ->
                        if (enabled) requestNotifications()
                        viewModel.toggleNotifyFreeGames(enabled)
                    },
                    onToggleNotifyGiveaways = { enabled ->
                        if (enabled) requestNotifications()
                        viewModel.toggleNotifyGiveaways(enabled)
                    },
                    onSendTestNotification = {
                        if (!NotificationHelper.hasNotificationPermission(context)) {
                            requestNotifications()
                        }
                        viewModel.sendTestNotification()
                    },
                    onNotificationClick = { note ->
                        viewModel.markNotificationRead(note.id)
                        note.actionUrl?.let { openExternalUrl(context, it) }
                    },
                    onMarkAllRead = viewModel::markAllNotificationsRead,
                    onClearAll = viewModel::clearNotifications,
                    onDismiss = { showNotificationsSheet = false },
                )
            }

            if (showLibraryImportSheet) {
                LibraryImportSheet(
                    importedGames = importedLibrary,
                    isImporting = isImportingLibrary,
                    lastSummary = lastImportSummary,
                    onImportUri = viewModel::importLibraryFromUri,
                    onRematchGame = viewModel::rematchImportedGame,
                    onSaveManualMetadata = viewModel::saveManualImportedMetadata,
                    onDeleteGame = viewModel::deleteImportedGame,
                    onDismissSummary = viewModel::clearImportSummary,
                    onDismiss = {
                        viewModel.clearImportError()
                        showLibraryImportSheet = false
                    },
                    errorMessage = importErrorMessage,
                    onDismissError = viewModel::clearImportError,
                    onImportText = viewModel::importLibraryFromText,
                    valuation = libraryValuation,
                    region = region,
                    linkedSteamProfile = storePrefs.linkedSteamProfile,
                    lastSteamSyncEpoch = storePrefs.lastSteamSyncEpoch,
                    isSyncingSteam = isSyncingSteam,
                    isRefreshingValues = isRefreshingValues,
                    onSyncSteam = viewModel::syncSteamLibrary,
                    onDisconnectSteam = viewModel::disconnectSteamProfile,
                    onRefreshValues = viewModel::refreshImportedValues,
                    linkableStores = dbLinkableStores,
                )
            }
            availableUpdate?.let { release ->
                AppUpdateDialog(
                    release = release,
                    isDownloading = isDownloadingUpdate,
                    downloadProgress = updateDownloadProgress,
                    errorMessage = updateErrorMessage,
                    needsUnknownSourcesPermission = needsUnknownSourcesPermission,
                    onUpdateNow = viewModel::downloadAndInstallUpdate,
                    onOpenSettings = viewModel::openUnknownAppsSettings,
                    onDismiss = viewModel::dismissUpdateDialog,
                )
            }
        }
        }
        if (showEpicLoginDialog) {
            val redirectUrl = remember { viewModel.getEpicRedirectUrl() }
            if (redirectUrl.isNotBlank()) {
                com.example.ui.components.EpicLoginWebViewDialog(
                    redirectUrl = redirectUrl,
                    onAuthorizationCode = viewModel::onEpicAuthorizationCode,
                    onError = viewModel::reportEpicWebViewError,
                    onDismiss = viewModel::dismissEpicLoginDialog,
                )
            }
        }
    }
}

private fun localizedTabLabel(tab: MainTab, strings: AppStrings): String = when (tab) {
    MainTab.DROPS -> strings.navDrops
    MainTab.ASSETS -> strings.navAssets
    MainTab.EXPLORE -> strings.navExplore
    MainTab.LIBRARY -> strings.navLibrary
    MainTab.WISHLIST -> strings.navVault
}

private fun tabFromDbKey(key: String): MainTab = when (key.lowercase()) {
    "assets" -> MainTab.ASSETS
    "deals", "explore", "trending" -> MainTab.EXPLORE
    "library" -> MainTab.LIBRARY
    "wishlist" -> MainTab.WISHLIST
    else -> MainTab.DROPS
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.DROPS -> if (selected) OmegameIcons.DropTag else Icons.Outlined.CardGiftcard
    MainTab.ASSETS -> if (selected) Icons.Rounded.Category else Icons.Outlined.Category
    MainTab.EXPLORE -> if (selected) Icons.Rounded.Explore else Icons.Outlined.Explore
    MainTab.LIBRARY -> if (selected) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary
    MainTab.WISHLIST -> if (selected) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder
}
