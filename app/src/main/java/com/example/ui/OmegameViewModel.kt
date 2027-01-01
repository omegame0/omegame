package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.core.AppLanguage
import com.example.core.AppReleaseInfo
import com.example.core.AppUpdateManager
import com.example.core.EpicTokenStore
import com.example.core.LinkableGameStore
import com.example.core.LinkedStoreCatalog
import com.example.core.NetworkMonitor
import com.example.core.NotificationHelper
import com.example.core.OmegameBackendConfig
import com.example.core.PlatformCatalog
import com.example.core.RegionCurrency
import com.example.core.StorefrontInfo
import com.example.core.UserRole
import com.example.core.stringsFor
import com.example.data.local.StorePreferences
import com.example.data.local.StorePrefsSnapshot
import com.example.data.model.AppNotification
import com.example.data.model.AssetOffer
import com.example.data.model.BroadcastHistoryItem
import com.example.data.model.ClaimedGiveawayDoc
import com.example.data.model.CoinLedgerEntryDoc
import com.example.data.model.DealItem
import com.example.data.model.DropCategory
import com.example.data.model.DropPlatformGroup
import com.example.data.model.DropSortOption
import com.example.data.model.FreeToPlayGame
import com.example.data.model.GameDetailBundle
import com.example.data.model.GameStore
import com.example.data.model.GiveawayItem
import com.example.data.model.ImportedLibraryGame
import com.example.data.model.LibraryImportSummary
import com.example.data.model.MergedGameDeal
import com.example.data.model.PriceAlertDoc
import com.example.data.model.UserProfileDoc
import com.example.data.model.WishlistEntry
import com.example.data.remote.EpicAuthExpiredException
import com.example.data.remote.EpicLibraryClient
import com.example.data.remote.NetworkModule
import com.example.data.repository.AiSentimentRepository
import com.example.data.repository.AssetsCatalogResult
import com.example.data.repository.CatalogRepository
import com.example.data.repository.LibraryImportRepository
import com.example.data.repository.ManualGameCandidate
import com.example.data.repository.UserSyncRepository
import com.example.ui.components.EpicSyncUiState
import com.example.ui.components.parseEndDateEpoch
import com.example.ui.theme.AppCustomization
import com.example.ui.theme.CrateOutcome
import com.example.ui.theme.OmegameThemeOption
import com.example.ui.theme.OmegameThemes
import com.example.ui.theme.StoreCosmeticItem
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.tasks.await
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "OmegameVM"

class OmegameViewModel(
    private val appContext: Context,
    val userId: String,
    private val catalogRepo: CatalogRepository,
    private val userSyncRepo: UserSyncRepository,
    private val aiRepo: AiSentimentRepository,
    private val storePreferences: StorePreferences,
    networkMonitor: NetworkMonitor,
    private val libraryImportRepo: LibraryImportRepository? = null,
    private val firestore: FirebaseFirestore? = null,
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = networkMonitor.isCurrentlyOnline(),
        )

    val storePrefs: StateFlow<StorePrefsSnapshot> = storePreferences.prefsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StorePrefsSnapshot(),
        )

    private var notifiedFreeDropIds = mutableSetOf<String>()

    private val _giveawaysState = MutableStateFlow<UiState<List<GiveawayItem>>>(UiState.Loading)
    val giveawaysState: StateFlow<UiState<List<GiveawayItem>>> = _giveawaysState.asStateFlow()

    private val _allGiveaways = MutableStateFlow<List<GiveawayItem>>(emptyList())
    val allGiveaways: StateFlow<List<GiveawayItem>> = _allGiveaways.asStateFlow()

    private val _freeToPlayState = MutableStateFlow<UiState<List<FreeToPlayGame>>>(UiState.Loading)
    val freeToPlayState: StateFlow<UiState<List<FreeToPlayGame>>> = _freeToPlayState.asStateFlow()

    private val _allFreeToPlay = MutableStateFlow<List<FreeToPlayGame>>(emptyList())
    val allFreeToPlay: StateFlow<List<FreeToPlayGame>> = _allFreeToPlay.asStateFlow()

    private val _f2pSearchQuery = MutableStateFlow("")
    val f2pSearchQuery: StateFlow<String> = _f2pSearchQuery.asStateFlow()

    private val _selectedF2pGenre = MutableStateFlow("All")
    val selectedF2pGenre: StateFlow<String> = _selectedF2pGenre.asStateFlow()

    private val _f2pErrorBanner = MutableStateFlow<String?>(null)
    val f2pErrorBanner: StateFlow<String?> = _f2pErrorBanner.asStateFlow()

    private val _isF2pRefreshing = MutableStateFlow(false)
    val isF2pRefreshing: StateFlow<Boolean> = _isF2pRefreshing.asStateFlow()

    val f2pGenres: StateFlow<List<String>> = _allFreeToPlay
        .map { list ->
            val genres = list.map { it.genre.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
            listOf("All") + genres
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), listOf("All"))

    val filteredFreeToPlay: StateFlow<List<FreeToPlayGame>> = combine(
        _allFreeToPlay,
        _f2pSearchQuery,
        _selectedF2pGenre,
    ) { list, query, genre ->
        val q = query.trim().lowercase()
        list.filter { game ->
            val genreOk = genre.equals("All", ignoreCase = true) || game.genre.equals(genre, ignoreCase = true)
            val queryOk = q.isBlank() ||
                game.title.lowercase().contains(q) ||
                game.genre.lowercase().contains(q) ||
                game.platform.lowercase().contains(q) ||
                game.publisher.lowercase().contains(q) ||
                game.developer.lowercase().contains(q) ||
                game.shortDescription.lowercase().contains(q)
            genreOk && queryOk
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val gameStores: StateFlow<List<GameStore>> = catalogRepo.cachedGameStoresFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val storefronts: StateFlow<List<StorefrontInfo>> = gameStores
        .map { stores ->
            if (stores.isEmpty()) {
                PlatformCatalog.allStorefronts
            } else {
                stores.map { store ->
                    StorefrontInfo(
                        id = store.id,
                        name = store.name,
                        shortName = store.shortName,
                        color = Color(store.colorArgb.toInt()),
                        category = store.category,
                        cheapSharkId = store.cheapSharkId,
                        note = store.note,
                        searchUrlTemplate = store.searchUrlTemplate,
                    )
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), PlatformCatalog.allStorefronts)

    val linkableStores: StateFlow<List<LinkableGameStore>> = gameStores
        .map { stores ->
            val linkables = stores
                .filter { it.isLinkable && !it.signInUrl.isNullOrBlank() && !it.freeGamesUrl.isNullOrBlank() }
                .map { store ->
                    LinkableGameStore(
                        id = store.linkedStoreId ?: store.id,
                        name = store.name,
                        shortName = store.shortName,
                        color = Color(store.colorArgb.toInt()),
                        signInUrl = store.signInUrl.orEmpty(),
                        freeGamesUrl = store.freeGamesUrl.orEmpty(),
                        platformKeywords = store.platformKeywords,
                    )
                }
            linkables.ifEmpty { LinkedStoreCatalog.stores }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LinkedStoreCatalog.stores)

    private val _dealsState = MutableStateFlow<UiState<List<DealItem>>>(UiState.Loading)
    val dealsState: StateFlow<UiState<List<DealItem>>> = _dealsState.asStateFlow()

    private val _mergedDeals = MutableStateFlow<List<MergedGameDeal>>(emptyList())
    val mergedDeals: StateFlow<List<MergedGameDeal>> = _mergedDeals.asStateFlow()

    private val _assetsState = MutableStateFlow<UiState<AssetsCatalogResult>>(UiState.Loading)
    val assetsState: StateFlow<UiState<AssetsCatalogResult>> = _assetsState.asStateFlow()

    private val _isAssetsRefreshing = MutableStateFlow(false)
    val isAssetsRefreshing: StateFlow<Boolean> = _isAssetsRefreshing.asStateFlow()

    private val _trendingState = MutableStateFlow<UiState<List<DealItem>>>(UiState.Loading)
    val trendingState: StateFlow<UiState<List<DealItem>>> = _trendingState.asStateFlow()

    private val _selectedGiveawayPlatform = MutableStateFlow("all")
    val selectedGiveawayPlatform: StateFlow<String> = _selectedGiveawayPlatform.asStateFlow()

    private val _selectedGiveawayType = MutableStateFlow("all")
    val selectedGiveawayType: StateFlow<String> = _selectedGiveawayType.asStateFlow()

    private val _selectedGiveawaySource = MutableStateFlow("all")
    val selectedGiveawaySource: StateFlow<String> = _selectedGiveawaySource.asStateFlow()

    private val _dropSearchQuery = MutableStateFlow("")
    val dropSearchQuery: StateFlow<String> = _dropSearchQuery.asStateFlow()

    private val _selectedDropSort = MutableStateFlow(DropSortOption.LINKED_FIRST)
    val selectedDropSort: StateFlow<DropSortOption> = _selectedDropSort.asStateFlow()

    private val _hideClaimedDrops = MutableStateFlow(false)
    val hideClaimedDrops: StateFlow<Boolean> = _hideClaimedDrops.asStateFlow()

    private val _limitedTimeOnly = MutableStateFlow(false)
    val limitedTimeOnly: StateFlow<Boolean> = _limitedTimeOnly.asStateFlow()

    val notifications: StateFlow<List<AppNotification>> = catalogRepo.notificationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val unreadNotificationCount: StateFlow<Int> = notifications
        .map { list -> list.count { !it.isRead } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedStoreId = MutableStateFlow<String?>(null)
    val selectedStoreId: StateFlow<String?> = _selectedStoreId.asStateFlow()

    private val _selectedSort = MutableStateFlow("Deal Rating")
    val selectedSort: StateFlow<String> = _selectedSort.asStateFlow()

    private val _region = MutableStateFlow(RegionCurrency.USD)
    val region: StateFlow<RegionCurrency> = _region.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _syncErrorMessage = MutableStateFlow<String?>(null)
    val syncErrorMessage: StateFlow<String?> = _syncErrorMessage.asStateFlow()

    // Detail screen state
    private val _selectedDetail = MutableStateFlow<UiState<GameDetailBundle>?>(null)
    val selectedDetail: StateFlow<UiState<GameDetailBundle>?> = _selectedDetail.asStateFlow()

    private val _aiSummaryState = MutableStateFlow<AiSummaryState>(AiSummaryState.Idle)
    val aiSummaryState: StateFlow<AiSummaryState> = _aiSummaryState.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val _lastCrateOutcome = MutableStateFlow<CrateOutcome?>(null)
    val lastCrateOutcome: StateFlow<CrateOutcome?> = _lastCrateOutcome.asStateFlow()

    private val _isStoreActionBusy = MutableStateFlow(false)
    val isStoreActionBusy: StateFlow<Boolean> = _isStoreActionBusy.asStateFlow()

    val importedLibrary: StateFlow<List<ImportedLibraryGame>> = (
        libraryImportRepo?.importedLibraryFlow ?: emptyFlow()
        )
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _isImportingLibrary = MutableStateFlow(false)
    val isImportingLibrary: StateFlow<Boolean> = _isImportingLibrary.asStateFlow()

    private val _lastImportSummary = MutableStateFlow<LibraryImportSummary?>(null)
    val lastImportSummary: StateFlow<LibraryImportSummary?> = _lastImportSummary.asStateFlow()

    private val _importErrorMessage = MutableStateFlow<String?>(null)
    val importErrorMessage: StateFlow<String?> = _importErrorMessage.asStateFlow()

    private val _isSyncingSteam = MutableStateFlow(false)
    val isSyncingSteam: StateFlow<Boolean> = _isSyncingSteam.asStateFlow()

    private val _isRefreshingValues = MutableStateFlow(false)
    val isRefreshingValues: StateFlow<Boolean> = _isRefreshingValues.asStateFlow()

    // Epic Games Account Linking (encrypted local tokens; game list only synced to Firestore)
    private val epicTokenStore by lazy { EpicTokenStore(appContext) }
    private val epicLibraryClient by lazy { EpicLibraryClient() }

    private val _epicSyncState = MutableStateFlow(
        EpicSyncUiState(
            isCredentialsConfigured = BuildConfig.EPIC_CLIENT_ID.isNotBlank() &&
                BuildConfig.EPIC_CLIENT_SECRET.isNotBlank(),
        ),
    )
    val epicSyncState: StateFlow<EpicSyncUiState> = _epicSyncState.asStateFlow()

    private val _showEpicLoginDialog = MutableStateFlow(false)
    val showEpicLoginDialog: StateFlow<Boolean> = _showEpicLoginDialog.asStateFlow()

    fun getEpicRedirectUrl(): String = runCatching { epicLibraryClient.getRedirectUrl() }.getOrDefault("")

    // Manual Library Search state (for Epic Games Store & custom additions)
    private val _manualSearchResults = MutableStateFlow<List<ManualGameCandidate>>(emptyList())
    val manualSearchResults: StateFlow<List<ManualGameCandidate>> = _manualSearchResults.asStateFlow()

    private val _isSearchingManual = MutableStateFlow(false)
    val isSearchingManual: StateFlow<Boolean> = _isSearchingManual.asStateFlow()

    // Auto-update state
    private val _availableUpdate = MutableStateFlow<AppReleaseInfo?>(null)
    val availableUpdate: StateFlow<AppReleaseInfo?> = _availableUpdate.asStateFlow()

    private val _isDownloadingUpdate = MutableStateFlow(false)
    val isDownloadingUpdate: StateFlow<Boolean> = _isDownloadingUpdate.asStateFlow()

    private val _updateDownloadProgress = MutableStateFlow(0)
    val updateDownloadProgress: StateFlow<Int> = _updateDownloadProgress.asStateFlow()

    private val _updateErrorMessage = MutableStateFlow<String?>(null)
    val updateErrorMessage: StateFlow<String?> = _updateErrorMessage.asStateFlow()

    private val _needsUnknownSourcesPermission = MutableStateFlow(false)
    val needsUnknownSourcesPermission: StateFlow<Boolean> = _needsUnknownSourcesPermission.asStateFlow()

    // Admin / Creator console state
    private val _isAdminActionBusy = MutableStateFlow(false)
    val isAdminActionBusy: StateFlow<Boolean> = _isAdminActionBusy.asStateFlow()

    private val _adminStatusMessage = MutableStateFlow<String?>(null)
    val adminStatusMessage: StateFlow<String?> = _adminStatusMessage.asStateFlow()

    private val _recentBroadcasts = MutableStateFlow<List<BroadcastHistoryItem>>(emptyList())
    val recentBroadcasts: StateFlow<List<BroadcastHistoryItem>> = _recentBroadcasts.asStateFlow()

    private val _isLoadingBroadcasts = MutableStateFlow(false)
    val isLoadingBroadcasts: StateFlow<Boolean> = _isLoadingBroadcasts.asStateFlow()

    private var broadcastsListener: ListenerRegistration? = null
    private val receiptedBroadcastIds = mutableSetOf<String>()

    // Gate heavy Firestore & Room snapshot listeners until after the first UI frame commits
    private val syncStarted = MutableStateFlow(false)
    private val syncRetryNonce = MutableStateFlow(0)

    private val syncKeyFlow = combine(syncStarted, syncRetryNonce) { started, nonce ->
        if (started) nonce else -1
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val profileState: StateFlow<UserProfileDoc?> = syncKeyFlow
        .flatMapLatest { key ->
            if (key < 0) emptyFlow()
            else userSyncRepo.observeProfile()
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    _syncErrorMessage.value = (fsError ?: error).message ?: "Profile sync paused."
                    emit(null)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val customization: StateFlow<AppCustomization> = profileState
        .map { p ->
            if (p == null) {
                AppCustomization()
            } else {
                AppCustomization(
                    bio = p.bio,
                    cardStyle = p.cardStyle.ifBlank { "comfortable" },
                    cornerStyle = p.cornerStyle.ifBlank { "rounded" },
                    fontScaleMode = p.fontScaleMode.ifBlank { "normal" },
                    defaultTab = p.defaultTab.ifBlank { "drops" },
                    favoriteGenre = p.favoriteGenre.ifBlank { "All" },
                    showSavingsBadge = p.showSavingsBadge,
                    showStoreNames = p.showStoreNames,
                    compactPrices = p.compactPrices,
                    autoSyncPreferences = p.autoSyncPreferences,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppCustomization())

    @OptIn(ExperimentalCoroutinesApi::class)
    val localWishlist: StateFlow<List<WishlistEntry>> = syncStarted
        .flatMapLatest { started ->
            if (!started) emptyFlow() else userSyncRepo.observeLocalWishlist(userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val alertsState: StateFlow<UiState<List<PriceAlertDoc>>> = syncKeyFlow
        .flatMapLatest { key ->
            if (key < 0) emptyFlow()
            else userSyncRepo.observeAlerts()
                .map<List<PriceAlertDoc>, UiState<List<PriceAlertDoc>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).message ?: "Unable to sync alerts."))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    val claimedGiveawaysState: StateFlow<UiState<List<ClaimedGiveawayDoc>>> = syncKeyFlow
        .flatMapLatest { key ->
            if (key < 0) emptyFlow()
            else userSyncRepo.observeClaimedGiveaways()
                .map<List<ClaimedGiveawayDoc>, UiState<List<ClaimedGiveawayDoc>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).message ?: "Unable to sync claimed vault."))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val claimedIds: StateFlow<Set<String>> = claimedGiveawaysState
        .map { state ->
            if (state is UiState.Success) state.data.map { it.giveawayId }.toSet() else emptySet()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val totalSavedUsd: StateFlow<Double> = claimedGiveawaysState
        .map { state ->
            if (state is UiState.Success) state.data.sumOf { it.worthUsd } else 0.0
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0.0)

    val libraryValuation: StateFlow<com.example.data.model.LibraryValuation> = combine(
        totalSavedUsd,
        importedLibrary,
    ) { claimedUsd, imported ->
        LibraryImportRepository.calculateLibraryValuation(claimedUsd, imported)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), com.example.data.model.LibraryValuation())

    @OptIn(ExperimentalCoroutinesApi::class)
    val coinLedgerState: StateFlow<UiState<List<CoinLedgerEntryDoc>>> = syncKeyFlow
        .flatMapLatest { key ->
            if (key < 0) emptyFlow()
            else userSyncRepo.observeCoinLedger()
                .map<List<CoinLedgerEntryDoc>, UiState<List<CoinLedgerEntryDoc>>> { UiState.Success(it) }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    emit(UiState.Error((fsError ?: error).message ?: "Unable to load coin activity."))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private var searchJob: Job? = null
    private var remoteWishlistJob: Job? = null
    private var cachedGiveaways: List<GiveawayItem> = emptyList()
    private var cachedDeals: List<DealItem> = emptyList()

    init {
        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch(Dispatchers.IO) {
            catalogRepo.purgeLegacyCacheData()
            catalogRepo.seedGameStoresIfEmpty()
            hydrateEpicSyncState()
        }

        viewModelScope.launch {
            delay(180L)
            syncStarted.value = true

            launch {
                catalogRepo.cachedGiveawaysFlow.collect { list ->
                    cachedGiveaways = list
                    _allGiveaways.value = list
                    if (_giveawaysState.value is UiState.Loading && list.isNotEmpty()) {
                        _giveawaysState.value = UiState.Success(applyGiveawayFilters(list))
                    }
                }
            }
            launch {
                catalogRepo.cachedFreeToPlayFlow.collect { list ->
                    _allFreeToPlay.value = list
                    if (list.isNotEmpty()) {
                        _freeToPlayState.value = UiState.Success(list)
                    }
                }
            }
            launch {
                storePrefs.collect { prefs ->
                    _hideClaimedDrops.value = prefs.hideClaimedDrops
                    _limitedTimeOnly.value = prefs.limitedTimeOnly
                    _selectedDropSort.value = DropSortOption.fromId(prefs.dropSortId)
                    if (cachedGiveaways.isNotEmpty()) {
                        _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
                    }
                }
            }
            launch {
                claimedIds.collect {
                    if (_hideClaimedDrops.value && cachedGiveaways.isNotEmpty()) {
                        _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
                    }
                }
            }
            launch {
                catalogRepo.cachedDealsFlow.collect { list ->
                    cachedDeals = list
                    if (_dealsState.value is UiState.Loading && list.isNotEmpty()) {
                        _dealsState.value = UiState.Success(list)
                    }
                    if (_trendingState.value is UiState.Loading && list.isNotEmpty()) {
                        _trendingState.value = UiState.Success(list.sortedByDescending { it.steamRatingPct * 0.6 + it.dealRating * 4.0 })
                    }
                }
            }

            withContext(Dispatchers.IO) {
                val profileResult = userSyncRepo.ensureUserProfile()
                profileResult.onSuccess { profile ->
                    _region.value = RegionCurrency.fromCode(profile.preferredRegion)
                }.onFailure { err ->
                    _syncErrorMessage.value = err.message
                }
            }
        }

        remoteWishlistJob = viewModelScope.launch {
            delay(250L)
            userSyncRepo.observeRemoteWishlist()
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    Log.w(TAG, "Wishlist remote sync unavailable; using Room offline cache.", error)
                }
                .collect { }
        }

        viewModelScope.launch {
            delay(320L)
            refreshAll()
            checkForUpdates(manual = false)
            startBroadcastsSyncListener()
        }

        viewModelScope.launch {
            var previouslyOnline = isOnline.value
            isOnline.collect { online ->
                if (online && !previouslyOnline) {
                    _toastMessages.tryEmit("Back online — syncing live prices & vault.")
                    refreshAll()
                }
                previouslyOnline = online
            }
        }
    }

    fun refreshAll() {
        syncRetryNonce.value += 1
        viewModelScope.launch {
            _isRefreshing.value = true
            _syncErrorMessage.value = null
            val gResult = catalogRepo.refreshGiveaways()
            gResult.onSuccess { list ->
                cachedGiveaways = list
                _allGiveaways.value = list
                _giveawaysState.value = UiState.Success(applyGiveawayFilters(list))
            }.onFailure { err ->
                if (cachedGiveaways.isNotEmpty()) {
                    _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
                } else {
                    _giveawaysState.value = UiState.Error(err.localizedMessage ?: "Unable to load free giveaways.")
                }
            }

            val dResult = catalogRepo.searchDeals(
                query = _searchQuery.value,
                storeId = _selectedStoreId.value,
                sortBy = _selectedSort.value,
                pageSize = 40,
            )
            dResult.onSuccess { list ->
                val isUnfiltered = _searchQuery.value.isBlank() && _selectedStoreId.value == null
                if (isUnfiltered) {
                    cachedDeals = list
                    _trendingState.value = UiState.Success(
                        list.sortedByDescending { it.steamRatingPct * 0.6 + it.dealRating * 4.0 + it.metacriticScore * 0.3 },
                    )
                }
                _dealsState.value = UiState.Success(list)
                evaluateAlerts(list, cachedGiveaways)
            }.onFailure { err ->
                if (cachedDeals.isNotEmpty()) {
                    _dealsState.value = UiState.Success(cachedDeals)
                    _trendingState.value = UiState.Success(cachedDeals)
                } else {
                    val msg = err.localizedMessage ?: "Unable to load game deals."
                    _dealsState.value = UiState.Error(msg)
                    _trendingState.value = UiState.Error(msg)
                }
            }
            refreshFreeToPlayInternal()
            launch(Dispatchers.IO) {
                catalogRepo.refreshGameStores()
            }
            launch { refreshMergedDealsInternal() }
            launch { refreshAssetsInternal() }
            _isRefreshing.value = false
        }
    }

    fun refreshAssets() {
        viewModelScope.launch { refreshAssetsInternal() }
    }

    private suspend fun refreshAssetsInternal() {
        _isAssetsRefreshing.value = true
        val res = catalogRepo.fetchAssetsCatalog()
        res.onSuccess { catalog ->
            _assetsState.value = UiState.Success(catalog)
        }.onFailure { err ->
            if (_assetsState.value !is UiState.Success) {
                _assetsState.value = UiState.Error(err.localizedMessage ?: "Unable to load free assets.")
            }
        }
        _isAssetsRefreshing.value = false
    }

    private suspend fun refreshMergedDealsInternal() {
        catalogRepo.fetchMergedDeals(
            query = _searchQuery.value,
            sortBy = _selectedSort.value,
        ).onSuccess { list ->
            _mergedDeals.value = list
        }
    }

    fun setF2pSearchQuery(query: String) {
        _f2pSearchQuery.value = query
    }

    fun setF2pGenreFilter(genre: String) {
        _selectedF2pGenre.value = genre
    }

    fun retryUserSync() {
        syncRetryNonce.value += 1
        viewModelScope.launch(Dispatchers.IO) {
            userSyncRepo.ensureUserProfile()
        }
    }

    fun refreshFreeToPlay() {
        viewModelScope.launch {
            refreshFreeToPlayInternal()
        }
    }

    private suspend fun refreshFreeToPlayInternal() {
        _isF2pRefreshing.value = true
        _f2pErrorBanner.value = null
        val result = catalogRepo.refreshFreeToPlay()
        result.onSuccess { list ->
            _allFreeToPlay.value = list
            _freeToPlayState.value = UiState.Success(list)
            _f2pErrorBanner.value = null
        }.onFailure { err ->
            val msg = err.localizedMessage ?: "Unable to load free games catalog."
            if (_allFreeToPlay.value.isNotEmpty()) {
                _freeToPlayState.value = UiState.Success(_allFreeToPlay.value)
                _f2pErrorBanner.value = "Showing cached list — $msg"
            } else {
                _freeToPlayState.value = UiState.Error(msg)
            }
        }
        _isF2pRefreshing.value = false
    }

    fun toggleAutoFreeWatch(enabled: Boolean) {
        viewModelScope.launch {
            storePreferences.setAutoFreeWatchEnabled(enabled)
            _toastMessages.tryEmit(
                if (enabled) "Auto-Free Watch ON — alerting you when paid games drop free."
                else "Auto-Free Watch paused.",
            )
            if (enabled && cachedGiveaways.isNotEmpty()) {
                evaluateAlerts(cachedDeals, cachedGiveaways)
            }
        }
    }

    fun toggleLinkedStore(storeId: String) {
        viewModelScope.launch {
            storePreferences.toggleLinkedStore(storeId)
            if (cachedGiveaways.isNotEmpty()) {
                _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
            }
        }
    }

    fun setGiveawayPlatformFilter(platform: String) {
        _selectedGiveawayPlatform.value = platform
        if (cachedGiveaways.isNotEmpty()) {
            _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
        }
    }

    fun toggleNotifyFreeGames(enabled: Boolean) {
        viewModelScope.launch {
            storePreferences.setNotifyFreeGamesEnabled(enabled)
            _toastMessages.tryEmit(if (enabled) "Free Game alerts enabled." else "Free Game alerts muted.")
        }
    }

    fun toggleNotifyGiveaways(enabled: Boolean) {
        viewModelScope.launch {
            storePreferences.setNotifyGiveawaysEnabled(enabled)
            _toastMessages.tryEmit(if (enabled) "Giveaway alerts enabled." else "Giveaway alerts muted.")
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            storePreferences.setAppLanguageCode(language.code)
            _toastMessages.tryEmit(stringsFor(language).languageUpdatedToast)
            userSyncRepo.updateCustomization(mapOf("preferredLanguage" to language.code))
        }
    }

    private fun updateCustomizationField(fields: Map<String, Any>, showSavedToast: Boolean = true) {
        viewModelScope.launch {
            val lang = AppLanguage.fromCode(storePrefs.value.appLanguageCode)
            userSyncRepo.updateCustomization(fields)
                .onSuccess {
                    if (showSavedToast) {
                        _toastMessages.tryEmit(stringsFor(lang).customizationSavedToast)
                    }
                }
                .onFailure { err ->
                    _toastMessages.tryEmit(err.message ?: "Could not save customization.")
                }
        }
    }

    fun saveBio(rawBio: String) {
        val trimmed = rawBio.trim().take(160)
        updateCustomizationField(mapOf("bio" to trimmed))
    }

    fun setFavoriteGenre(genre: String) {
        val clean = genre.trim().take(40).ifBlank { "All" }
        updateCustomizationField(mapOf("favoriteGenre" to clean))
    }

    fun setCardStyle(style: String) {
        if (style !in setOf("compact", "comfortable", "showcase")) return
        updateCustomizationField(mapOf("cardStyle" to style))
    }

    fun setCornerStyle(style: String) {
        if (style !in setOf("sharp", "rounded", "pill")) return
        updateCustomizationField(mapOf("cornerStyle" to style))
    }

    fun setFontScaleMode(mode: String) {
        if (mode !in setOf("small", "normal", "large")) return
        updateCustomizationField(mapOf("fontScaleMode" to mode))
    }

    fun setDefaultTab(tab: String) {
        if (tab !in setOf("drops", "assets", "deals", "library", "trending", "store", "wishlist")) return
        updateCustomizationField(mapOf("defaultTab" to tab))
    }

    fun setShowSavingsBadge(enabled: Boolean) {
        updateCustomizationField(mapOf("showSavingsBadge" to enabled), showSavedToast = false)
    }

    fun setShowStoreNames(enabled: Boolean) {
        updateCustomizationField(mapOf("showStoreNames" to enabled), showSavedToast = false)
    }

    fun setCompactPrices(enabled: Boolean) {
        updateCustomizationField(mapOf("compactPrices" to enabled), showSavedToast = false)
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { catalogRepo.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { catalogRepo.markAllNotificationsRead() }
    }

    fun clearNotifications() {
        viewModelScope.launch {
            catalogRepo.clearNotifications()
            _toastMessages.tryEmit("Notification history cleared.")
        }
    }

    fun sendTestNotification() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val sample = AppNotification(
                id = "test_$now",
                title = "omegame Alerts Ready",
                body = "You'll be notified when new Free Games, Giveaways, or free Fab & Unity assets drop.",
                category = "free_game",
                sourceName = "omegame",
                actionUrl = null,
                isRead = false,
                createdAtEpoch = now,
            )
            catalogRepo.insertNotificationIfNew(sample)
            val sent = NotificationHelper.notifyDealOrFreeGame(
                context = appContext,
                notificationId = (now % 100000).toInt() + 2000,
                title = sample.title,
                body = sample.body,
                isDropChannel = true,
            )
            _toastMessages.tryEmit(
                if (sent) "Test notification sent!"
                else "Saved in-app alert — enable notification permission for push banners.",
            )
        }
    }

    fun setGiveawayTypeFilter(type: String) {
        _selectedGiveawayType.value = type
        if (cachedGiveaways.isNotEmpty()) {
            _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
        }
    }

    fun setGiveawaySourceFilter(source: String) {
        _selectedGiveawaySource.value = source
        if (cachedGiveaways.isNotEmpty()) {
            _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
        }
    }

    fun setDropSearchQuery(query: String) {
        _dropSearchQuery.value = query
        if (cachedGiveaways.isNotEmpty()) {
            _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
        }
    }

    fun toggleHideClaimedDrops(enabled: Boolean) {
        _hideClaimedDrops.value = enabled
        if (cachedGiveaways.isNotEmpty()) {
            _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
        }
        viewModelScope.launch { storePreferences.setHideClaimedDrops(enabled) }
    }

    fun toggleLimitedTimeOnly(enabled: Boolean) {
        _limitedTimeOnly.value = enabled
        if (cachedGiveaways.isNotEmpty()) {
            _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
        }
        viewModelScope.launch { storePreferences.setLimitedTimeOnly(enabled) }
    }

    fun setDropSortOption(sort: DropSortOption) {
        _selectedDropSort.value = sort
        if (cachedGiveaways.isNotEmpty()) {
            _giveawaysState.value = UiState.Success(applyGiveawayFilters(cachedGiveaways))
        }
        viewModelScope.launch { storePreferences.setDropSortId(sort.id) }
    }

    private fun applyGiveawayFilters(source: List<GiveawayItem>): List<GiveawayItem> {
        val plat = _selectedGiveawayPlatform.value.lowercase()
        val type = _selectedGiveawayType.value.lowercase()
        val src = _selectedGiveawaySource.value
        val query = _dropSearchQuery.value.trim().lowercase()
        val hideClaimed = _hideClaimedDrops.value
        val onlyLimited = _limitedTimeOnly.value
        val claimedSet = claimedIds.value
        val linkedStores = storePrefs.value.linkedStoreIds

        val filtered = source.filter { item ->
            val p = item.platforms.lowercase()
            val platOk = when (plat) {
                "all" -> true
                "pc" -> DropPlatformGroup.matches(item.platforms, DropPlatformGroup.PC)
                "mobile" -> DropPlatformGroup.matches(item.platforms, DropPlatformGroup.MOBILE)
                "console" -> DropPlatformGroup.matches(item.platforms, DropPlatformGroup.CONSOLE)
                "steam" -> "steam" in p
                "epic" -> "epic" in p
                "gog" -> "gog" in p
                "itch" -> "itch" in p
                "amazon" -> "amazon" in p || "prime" in p
                else -> plat in p
            }
            val typeOk = when (type) {
                "all" -> true
                "free_game", "game" -> item.dropCategory == DropCategory.FREE_GAME
                "giveaway", "dlc" -> item.dropCategory == DropCategory.GIVEAWAY
                else -> true
            }
            val sourceOk = src == "all" || item.sourceName.equals(src, ignoreCase = true)
            val queryOk = query.isBlank() ||
                item.title.lowercase().contains(query) ||
                item.platforms.lowercase().contains(query) ||
                item.sourceName.lowercase().contains(query) ||
                item.description.lowercase().contains(query)
            val claimedOk = !hideClaimed || item.giveawayId !in claimedSet
            val limitedOk = !onlyLimited || !item.isPermanentFree
            platOk && typeOk && sourceOk && queryOk && claimedOk && limitedOk
        }

        return when (_selectedDropSort.value) {
            DropSortOption.ENDING_SOON -> filtered.sortedWith(
                compareBy<GiveawayItem> { item ->
                    parseEndDateEpoch(item.endDate) ?: if (item.isPermanentFree) Long.MAX_VALUE else Long.MAX_VALUE - 1
                }.thenByDescending { it.worthUsd },
            )
            DropSortOption.HIGHEST_VALUE -> filtered.sortedWith(
                compareByDescending<GiveawayItem> { it.worthUsd }
                    .thenByDescending { it.dropCategory == DropCategory.FREE_GAME }
                    .thenByDescending { it.usersCount },
            )
            DropSortOption.MOST_POPULAR -> filtered.sortedWith(
                compareByDescending<GiveawayItem> { it.usersCount }
                    .thenByDescending { it.worthUsd },
            )
            DropSortOption.LINKED_FIRST -> filtered.sortedWith(
                compareByDescending<GiveawayItem> {
                    LinkedStoreCatalog.matchesLinkedStore(it.platforms, linkedStores)
                }.thenByDescending { !it.isPermanentFree }
                    .thenByDescending { it.dropCategory == DropCategory.FREE_GAME }
                    .thenByDescending { it.worthUsd },
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350L)
            runDealSearch()
        }
    }

    fun selectStoreFilter(storeId: String?) {
        _selectedStoreId.value = if (_selectedStoreId.value == storeId) null else storeId
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runDealSearch() }
    }

    fun selectSort(sortBy: String) {
        _selectedSort.value = sortBy
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runDealSearch() }
    }

    private suspend fun runDealSearch() {
        _dealsState.value = UiState.Loading
        val result = catalogRepo.searchDeals(
            query = _searchQuery.value,
            storeId = _selectedStoreId.value,
            sortBy = _selectedSort.value,
            pageSize = 35,
        )
        result.onSuccess { list ->
            _dealsState.value = UiState.Success(list)
        }.onFailure { err ->
            val q = _searchQuery.value.trim().lowercase()
            val fallback = cachedDeals.filter {
                (q.isBlank() || q in it.title.lowercase()) &&
                    (_selectedStoreId.value == null || it.storeId == _selectedStoreId.value)
            }
            if (fallback.isNotEmpty()) {
                _dealsState.value = UiState.Success(fallback)
                _toastMessages.tryEmit("Showing cached offline deals.")
            } else {
                _dealsState.value = UiState.Error(err.localizedMessage ?: "Search failed.")
            }
        }
        refreshMergedDealsInternal()
    }

    fun setRegion(currency: RegionCurrency) {
        _region.value = currency
        viewModelScope.launch {
            userSyncRepo.updateRegionPreference(currency.code)
                .onSuccess { _toastMessages.tryEmit("Currency switched to ${currency.code}") }
                .onFailure { _toastMessages.tryEmit("Saved locally — reconnect to sync region.") }
        }
    }

    fun updateDisplayName(newName: String) {
        viewModelScope.launch {
            userSyncRepo.updateDisplayName(newName)
                .onSuccess { _toastMessages.tryEmit("Display name updated.") }
                .onFailure { err -> _toastMessages.tryEmit(err.message ?: "Could not update name.") }
        }
    }

    fun clearLastCrateOutcome() {
        _lastCrateOutcome.value = null
    }

    fun clearImportSummary() {
        _lastImportSummary.value = null
    }

    fun clearImportError() {
        _importErrorMessage.value = null
    }

    fun importLibraryFromUri(uri: Uri, fileName: String?) {
        val repo = libraryImportRepo ?: run {
            _importErrorMessage.value = "Library importer is unavailable."
            return
        }
        if (_isImportingLibrary.value) return
        _isImportingLibrary.value = true
        _importErrorMessage.value = null
        viewModelScope.launch {
            repo.importFromUri(appContext.contentResolver, uri, fileName)
                .onSuccess { summary ->
                    _lastImportSummary.value = summary
                    _toastMessages.tryEmit(
                        "Imported ${summary.importedCount} games (${summary.matchedCount} matched, ${summary.unmatchedCount} unmatched, ${summary.skippedDuplicates} skipped).",
                    )
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Library import failed."
                    _importErrorMessage.value = msg
                    _toastMessages.tryEmit(msg)
                }
            _isImportingLibrary.value = false
        }
    }

    fun importLibraryFromText(rawText: String) {
        val repo = libraryImportRepo ?: run {
            _importErrorMessage.value = "Library importer is unavailable."
            return
        }
        if (_isImportingLibrary.value) return
        _isImportingLibrary.value = true
        _importErrorMessage.value = null
        viewModelScope.launch {
            repo.importFromRawText(rawText = rawText, fileName = null)
                .onSuccess { summary ->
                    _lastImportSummary.value = summary
                    _toastMessages.tryEmit(
                        "Imported ${summary.importedCount} games (${summary.matchedCount} matched, ${summary.unmatchedCount} unmatched, ${summary.skippedDuplicates} skipped).",
                    )
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Could not parse pasted games."
                    _importErrorMessage.value = msg
                    _toastMessages.tryEmit(msg)
                }
            _isImportingLibrary.value = false
        }
    }

    fun syncSteamLibrary(profileInput: String, apiKey: String? = null) {
        val repo = libraryImportRepo ?: run {
            _importErrorMessage.value = "Library sync is unavailable."
            return
        }
        if (_isSyncingSteam.value) return
        _isSyncingSteam.value = true
        _importErrorMessage.value = null
        viewModelScope.launch {
            repo.syncSteamLibrary(profileInput = profileInput, apiKey = apiKey)
                .onSuccess { (resolvedProfile, summary) ->
                    storePreferences?.setLinkedSteamProfile(resolvedProfile, System.currentTimeMillis())
                    _lastImportSummary.value = summary
                    _toastMessages.tryEmit(
                        "Steam synced: ${summary.importedCount} new, ${summary.skippedDuplicates} updated.",
                    )
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Steam sync failed."
                    _importErrorMessage.value = msg
                    _toastMessages.tryEmit(msg)
                }
            _isSyncingSteam.value = false
        }
    }

    fun disconnectSteamProfile() {
        viewModelScope.launch {
            storePreferences?.setLinkedSteamProfile("", 0L)
            _toastMessages.tryEmit("Disconnected Steam live sync profile.")
        }
    }

    private suspend fun hydrateEpicSyncState() {
        val hasAccount = epicTokenStore.hasStoredAccount()
        val count = libraryImportRepo?.getEpicSyncedGames()?.size ?: 0
        _epicSyncState.value = EpicSyncUiState(
            isConnected = hasAccount,
            accountDisplayName = epicTokenStore.getAccountDisplayName(),
            syncedGameCount = count,
            lastSyncEpochMs = epicTokenStore.getLastSyncEpoch(),
            isSyncing = false,
            needsReconnect = epicTokenStore.needsReconnect(),
            errorMessage = null,
            isCredentialsConfigured = BuildConfig.EPIC_CLIENT_ID.isNotBlank() &&
                BuildConfig.EPIC_CLIENT_SECRET.isNotBlank(),
        )
    }

    fun openEpicConnectDialog() {
        val cid = epicLibraryClient.getConfiguredClientId()
        if (cid.isBlank() || BuildConfig.EPIC_CLIENT_SECRET.isBlank()) {
            _epicSyncState.value = _epicSyncState.value.copy(
                errorMessage = "Epic OAuth client credentials are not configured (EPIC_CLIENT_ID / EPIC_CLIENT_SECRET). Add them in the AI Studio Secrets panel or .env and rebuild.",
            )
            return
        }
        _epicSyncState.value = _epicSyncState.value.copy(errorMessage = null)
        _showEpicLoginDialog.value = true
    }

    fun dismissEpicLoginDialog() {
        _showEpicLoginDialog.value = false
    }

    fun reportEpicWebViewError(message: String) {
        _epicSyncState.value = _epicSyncState.value.copy(errorMessage = message)
    }

    fun onEpicAuthorizationCode(code: String) {
        _showEpicLoginDialog.value = false
        if (_epicSyncState.value.isSyncing) return
        _epicSyncState.value = _epicSyncState.value.copy(isSyncing = true, errorMessage = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val tokenRes = epicLibraryClient.exchangeAuthorizationCode(code)
                if (tokenRes.isFailure) {
                    val msg = tokenRes.exceptionOrNull()?.message ?: "Epic token exchange failed."
                    _epicSyncState.value = _epicSyncState.value.copy(isSyncing = false, errorMessage = msg)
                    return@launch
                }
                val tokens = tokenRes.getOrThrow()
                epicTokenStore.saveSession(tokens)
                _epicSyncState.value = _epicSyncState.value.copy(
                    isConnected = true,
                    accountDisplayName = tokens.displayName.ifBlank { tokens.accountId },
                    needsReconnect = false,
                )
                performEpicLibrarySync(tokens.accessToken, allowRefreshRetry = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _epicSyncState.value = _epicSyncState.value.copy(
                    isSyncing = false,
                    errorMessage = e.localizedMessage ?: "Epic sign-in failed.",
                )
            }
        }
    }

    fun syncEpicLibraryNow() {
        if (_epicSyncState.value.isSyncing) return
        _epicSyncState.value = _epicSyncState.value.copy(isSyncing = true, errorMessage = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val session = epicTokenStore.loadSession()
                if (session == null) {
                    epicTokenStore.setNeedsReconnect(true)
                    _epicSyncState.value = _epicSyncState.value.copy(
                        isSyncing = false,
                        needsReconnect = true,
                        errorMessage = "Saved Epic session could not be decrypted. Please reconnect Epic.",
                    )
                    return@launch
                }
                val activeToken = if (session.isAccessTokenExpiringSoon()) {
                    val refreshed = epicLibraryClient.refreshAccessToken(session.refreshToken)
                    if (refreshed.isFailure) {
                        val err = refreshed.exceptionOrNull()
                        epicTokenStore.setNeedsReconnect(true)
                        _epicSyncState.value = _epicSyncState.value.copy(
                            isSyncing = false,
                            needsReconnect = true,
                            errorMessage = err?.message ?: "Epic session expired. Please reconnect.",
                        )
                        return@launch
                    }
                    val newTokens = refreshed.getOrThrow()
                    epicTokenStore.saveSession(newTokens)
                    newTokens.accessToken
                } else {
                    session.accessToken
                }
                performEpicLibrarySync(activeToken, allowRefreshRetry = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Failed sync keeps the old cached Epic game list untouched.
                _epicSyncState.value = _epicSyncState.value.copy(
                    isSyncing = false,
                    errorMessage = e.localizedMessage ?: "Epic sync failed. Existing games were kept.",
                )
            }
        }
    }

    private suspend fun performEpicLibrarySync(accessToken: String, allowRefreshRetry: Boolean) {
        val repo = libraryImportRepo ?: run {
            _epicSyncState.value = _epicSyncState.value.copy(
                isSyncing = false,
                errorMessage = "Local library database is unavailable.",
            )
            return
        }
        val syncRes = epicLibraryClient.syncFullLibrary(accessToken)
        if (syncRes.isFailure) {
            val err = syncRes.exceptionOrNull()
            if (allowRefreshRetry && err is EpicAuthExpiredException) {
                val stored = epicTokenStore.loadSession()
                if (stored != null && !stored.isRefreshTokenExpired()) {
                    val refreshed = epicLibraryClient.refreshAccessToken(stored.refreshToken)
                    if (refreshed.isSuccess) {
                        val nextTokens = refreshed.getOrThrow()
                        epicTokenStore.saveSession(nextTokens)
                        performEpicLibrarySync(nextTokens.accessToken, allowRefreshRetry = false)
                        return
                    }
                }
                epicTokenStore.setNeedsReconnect(true)
                _epicSyncState.value = _epicSyncState.value.copy(
                    isSyncing = false,
                    needsReconnect = true,
                    errorMessage = err.message ?: "Epic session expired. Please reconnect.",
                )
                return
            }
            // Keep existing synced Epic list untouched on any failure.
            _epicSyncState.value = _epicSyncState.value.copy(
                isSyncing = false,
                errorMessage = (err?.message ?: "Epic sync failed.") + " Previous game list was kept.",
            )
            return
        }

        val syncedGames = syncRes.getOrThrow()
        val count = repo.replaceEpicSyncedGames(syncedGames)
        val now = System.currentTimeMillis()
        epicTokenStore.setLastSyncEpoch(now)
        epicTokenStore.setNeedsReconnect(false)
        // Upload ONLY game list metadata to Firestore (never tokens).
        userSyncRepo.syncEpicLibraryToCloud(syncedGames)
        _epicSyncState.value = _epicSyncState.value.copy(
            isConnected = true,
            accountDisplayName = epicTokenStore.getAccountDisplayName(),
            syncedGameCount = count,
            lastSyncEpochMs = now,
            isSyncing = false,
            needsReconnect = false,
            errorMessage = null,
        )
        _toastMessages.tryEmit("Epic synced: $count game${if (count == 1) "" else "s"}!")
    }

    fun unlinkEpicAccount() {
        viewModelScope.launch(Dispatchers.IO) {
            epicTokenStore.clearSession()
            libraryImportRepo?.clearEpicSyncedGames()
            userSyncRepo.clearCloudEpicLibrary()
            _epicSyncState.value = EpicSyncUiState(
                isConnected = false,
                isCredentialsConfigured = BuildConfig.EPIC_CLIENT_ID.isNotBlank() &&
                    BuildConfig.EPIC_CLIENT_SECRET.isNotBlank(),
            )
            _toastMessages.tryEmit("Unlinked Epic account and removed local encrypted tokens.")
        }
    }

    fun refreshImportedValues() {
        val repo = libraryImportRepo ?: return
        if (_isRefreshingValues.value) return
        _isRefreshingValues.value = true
        _importErrorMessage.value = null
        viewModelScope.launch {
            repo.refreshImportedValues()
                .onSuccess { updatedCount ->
                    _toastMessages.tryEmit(
                        if (updatedCount > 0) "Updated prices for $updatedCount games."
                        else "All library values are already up to date.",
                    )
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Could not refresh game values."
                    _importErrorMessage.value = msg
                    _toastMessages.tryEmit(msg)
                }
            _isRefreshingValues.value = false
        }
    }

    fun rematchImportedGame(existingKey: String, newTitle: String, newStore: String) {
        val repo = libraryImportRepo ?: return
        viewModelScope.launch {
            repo.rematchGame(existingKey, newTitle, newStore)
                .onSuccess { updated ->
                    val sourceLabel = if (updated.matchSource.contains("shark", ignoreCase = true)) {
                        "Store Catalog"
                    } else {
                        updated.matchSource
                    }
                    _toastMessages.tryEmit(
                        if (updated.isMatched) "Matched ${updated.title} via $sourceLabel!"
                        else "Still unmatched — try adjusting the title or enter metadata manually.",
                    )
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Rematch failed."
                    _importErrorMessage.value = msg
                    _toastMessages.tryEmit(msg)
                }
        }
    }

    fun saveManualImportedMetadata(
        existingKey: String,
        title: String,
        store: String,
        genre: String,
        description: String,
        releaseDate: String,
    ) {
        val repo = libraryImportRepo ?: return
        viewModelScope.launch {
            repo.saveManualMetadata(existingKey, title, store, genre, description, releaseDate)
                .onSuccess { _toastMessages.tryEmit("Saved metadata for ${it.title}.") }
                .onFailure { err -> _toastMessages.tryEmit(err.localizedMessage ?: "Could not save metadata.") }
        }
    }

    fun deleteImportedGame(matchKey: String) {
        val repo = libraryImportRepo ?: return
        viewModelScope.launch {
            repo.deleteImportedGame(matchKey)
            _toastMessages.tryEmit("Removed from library.")
        }
    }

    fun searchManualGames(query: String, store: String) {
        if (query.trim().length < 2) {
            _manualSearchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearchingManual.value = true
            catalogRepo.searchGamesManually(query, store)
                .onSuccess { _manualSearchResults.value = it }
                .onFailure { _toastMessages.tryEmit(it.localizedMessage ?: "Search failed.") }
            _isSearchingManual.value = false
        }
    }

    fun clearManualSearch() {
        _manualSearchResults.value = emptyList()
    }

    fun addManualCandidate(candidate: ManualGameCandidate) {
        val repo = libraryImportRepo ?: return
        viewModelScope.launch {
            repo.addManualGame(
                title = candidate.title,
                store = candidate.store,
                coverUrl = candidate.coverUrl,
                externalUrl = candidate.externalUrl,
                estimatedValueUsd = candidate.retailPriceUsd,
                currentPriceUsd = candidate.salePriceUsd,
                steamAppId = candidate.steamAppId,
                matchSource = candidate.sourceLabel,
            ).onSuccess {
                _toastMessages.tryEmit("Added ${it.title} (${it.store}) to your Library!")
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Could not add game.")
            }
        }
    }

    fun addCustomLibraryGame(title: String, store: String) {
        val repo = libraryImportRepo ?: return
        viewModelScope.launch {
            repo.addManualGame(
                title = title,
                store = store,
                matchSource = "Manual",
            ).onSuccess {
                _toastMessages.tryEmit("Added ${it.title} to your Library!")
            }.onFailure { err ->
                _toastMessages.tryEmit(err.localizedMessage ?: "Could not add game.")
            }
        }
    }

    fun handleSteamDeepLink(uri: Uri) {
        val status = uri.getQueryParameter("status").orEmpty()
        val steamId64 = uri.getQueryParameter("steamId64").orEmpty()
        val reason = uri.getQueryParameter("reason").orEmpty()
        when (status.lowercase()) {
            "ok", "verified" -> {
                if (steamId64.isNotBlank()) {
                    _toastMessages.tryEmit("Steam verified! Syncing library for $steamId64…")
                    syncSteamLibrary(steamId64, null)
                }
            }
            "private" -> {
                _importErrorMessage.value = reason.ifBlank {
                    "Your Steam Game details are private. Steam → Profile → Edit Profile → Privacy Settings → set 'My profile' and 'Game details' to Public."
                }
                _toastMessages.tryEmit("Steam Game details are private — see Library for steps.")
            }
            else -> {
                _toastMessages.tryEmit(reason.ifBlank { "Steam sign-in was cancelled or failed." })
            }
        }
    }

    fun checkForUpdates(manual: Boolean = false) {
        val fs = firestore ?: return
        viewModelScope.launch {
            val found = AppUpdateManager.checkForUpdate(fs)
            if (found != null) {
                _availableUpdate.value = found
                _updateErrorMessage.value = null
                _needsUnknownSourcesPermission.value = !AppUpdateManager.canInstallPackages(appContext)
            } else if (manual) {
                _toastMessages.tryEmit("You're on the latest version of omegame!")
            }
        }
    }

    fun dismissUpdateDialog() {
        if (!_isDownloadingUpdate.value) {
            _availableUpdate.value = null
            _updateErrorMessage.value = null
        }
    }

    fun openUnknownAppsSettings() {
        AppUpdateManager.openInstallUnknownAppsSettings(appContext)
        _needsUnknownSourcesPermission.value = false
    }

    fun downloadAndInstallUpdate() {
        val release = _availableUpdate.value ?: return
        if (_isDownloadingUpdate.value) return
        if (!AppUpdateManager.canInstallPackages(appContext)) {
            _needsUnknownSourcesPermission.value = true
            AppUpdateManager.openInstallUnknownAppsSettings(appContext)
            return
        }
        viewModelScope.launch {
            _isDownloadingUpdate.value = true
            _updateDownloadProgress.value = 0
            _updateErrorMessage.value = null
            val result = AppUpdateManager.downloadApk(
                context = appContext,
                release = release,
                onProgress = { pct -> _updateDownloadProgress.value = pct },
            )
            _isDownloadingUpdate.value = false
            result.onSuccess { file ->
                val launched = AppUpdateManager.launchApkInstaller(appContext, file)
                if (!launched) {
                    _updateErrorMessage.value = "Could not open Android installer. Allow unknown apps and retry."
                }
            }.onFailure { err ->
                _updateErrorMessage.value = err.localizedMessage ?: "Download failed."
            }
        }
    }

    private fun postAuthorizedEndpoint(url: String, payload: JSONObject, token: String): Triple<Boolean, Int, String>? {
        if (url.isBlank()) return null
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            NetworkModule.httpClient.newCall(req).execute().use { resp ->
                Triple(resp.isSuccessful, resp.code, resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    fun sendAdminBroadcast(type: String, title: String, message: String, link: String) {
        val role = UserRole.fromProfile(profileState.value)
        if (!role.canSendNotifications) {
            _adminStatusMessage.value = "Only ID 0 (Creator) and ID 1 (Admin) can send notifications."
            return
        }
        if (_isAdminActionBusy.value) return
        _isAdminActionBusy.value = true
        _adminStatusMessage.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
                if (token.isNullOrBlank()) {
                    _adminStatusMessage.value = "Sign in required to send broadcasts."
                    return@launch
                }
                val payload = JSONObject().apply {
                    put("type", type)
                    put("title", title)
                    put("message", message)
                    if (link.isNotBlank()) put("link", link)
                }
                var serverHandled = false
                postAuthorizedEndpoint(OmegameBackendConfig.ADMIN_NOTIFY_URL, payload, token)?.let { (ok, code, rawBody) ->
                    if (ok) {
                        _adminStatusMessage.value = formatServerDeliveryMessage("Broadcast saved in DB", rawBody)
                        serverHandled = true
                    } else if (code in setOf(400, 401, 403)) {
                        val errText = runCatching { JSONObject(rawBody).optString("error") }.getOrDefault("")
                        _adminStatusMessage.value = errText.ifBlank { "Server rejected: unauthorized role." }
                        serverHandled = true
                    }
                }

                if (!serverHandled && firestore != null) {
                    val senderRole = if (profileState.value?.accountNumber == 0L) "creator" else "admin"
                    val doc = hashMapOf<String, Any>(
                        "type" to type,
                        "title" to title.take(120),
                        "message" to message.take(1000),
                        "senderUid" to userId,
                        "senderRole" to senderRole,
                        "deliveryStatus" to "db_only",
                        "fcmSent" to false,
                        "fcmError" to "Saved directly to Firestore (FCM push server not configured).",
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                    val cleanLink = link.trim()
                    if (cleanLink.startsWith("https://")) {
                        doc["link"] = cleanLink.take(1000)
                    }
                    firestore.collection("broadcasts").add(doc).await()
                    _adminStatusMessage.value = "Saved in DB only — FCM NOT sent (push server not configured; users receive it when opening the app)."
                }
                refreshRecentBroadcasts()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                _adminStatusMessage.value = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    "PERMISSION_DENIED: Only ID 0 (Creator) and ID 1 (Admin) in Firestore can send broadcasts. Check your accountNumber in /users/$userId."
                } else {
                    e.localizedMessage ?: "Failed to send notification."
                }
            } catch (e: Exception) {
                _adminStatusMessage.value = e.localizedMessage ?: "Failed to send notification."
            } finally {
                _isAdminActionBusy.value = false
            }
        }
    }

    fun publishCreatorRelease(versionCode: Int, versionName: String, apkUrl: String, changelog: String) {
        val role = UserRole.fromProfile(profileState.value)
        if (!role.canPublishUpdates) {
            _adminStatusMessage.value = "Only ID 0 (Creator) can publish updates."
            return
        }
        val cleanApkUrl = apkUrl.trim()
        if (!AppUpdateManager.isAllowedApkUrl(cleanApkUrl)) {
            _adminStatusMessage.value = "APK link must use https:// on GitHub Releases, raw.githubusercontent.com, or dheekerrx-prog.github.io."
            return
        }
        if (_isAdminActionBusy.value) return
        _isAdminActionBusy.value = true
        _adminStatusMessage.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
                if (token.isNullOrBlank()) {
                    _adminStatusMessage.value = "Sign in required to publish releases."
                    return@launch
                }
                val payload = JSONObject().apply {
                    put("versionCode", versionCode)
                    put("versionName", versionName)
                    put("apkUrl", cleanApkUrl)
                    put("changelog", changelog)
                }
                var serverHandled = false
                postAuthorizedEndpoint(OmegameBackendConfig.CREATOR_PUBLISH_URL, payload, token)?.let { (ok, code, rawBody) ->
                    if (ok) {
                        _adminStatusMessage.value = formatServerDeliveryMessage(
                            "Published v$versionName (#$versionCode)",
                            rawBody,
                        )
                        serverHandled = true
                    } else if (code in setOf(400, 401, 403)) {
                        val errText = runCatching { JSONObject(rawBody).optString("error") }.getOrDefault("")
                        _adminStatusMessage.value = errText.ifBlank { "Server rejected: Creator role (ID 0) required." }
                        serverHandled = true
                    }
                }

                if (!serverHandled && firestore != null) {
                    val cleanChangelog = changelog.trim().take(4000).ifBlank { "Release $versionName" }
                    val releaseDoc = hashMapOf<String, Any>(
                        "versionCode" to versionCode,
                        "versionName" to versionName.trim().take(40),
                        "apkUrl" to cleanApkUrl,
                        "changelog" to cleanChangelog,
                        "publishedBy" to userId,
                        "publishedAt" to FieldValue.serverTimestamp(),
                    )
                    firestore.collection("appReleases").document("latest").set(releaseDoc).await()
                    firestore.collection("appReleases").document("v_$versionCode").set(releaseDoc).await()

                    val broadcastDoc = hashMapOf<String, Any>(
                        "type" to "new_update",
                        "title" to "omegame v${versionName.trim()} is out!".take(120),
                        "message" to cleanChangelog.take(240),
                        "link" to cleanApkUrl.take(1000),
                        "senderUid" to userId,
                        "senderRole" to "creator",
                        "versionCode" to versionCode,
                        "deliveryStatus" to "db_only",
                        "fcmSent" to false,
                        "fcmError" to "Saved directly to Firestore (FCM push server not configured).",
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                    firestore.collection("broadcasts").add(broadcastDoc).await()
                    _adminStatusMessage.value = "Published v$versionName (#$versionCode) in DB only — FCM NOT sent (push server not configured)."
                }
                refreshRecentBroadcasts()
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                _adminStatusMessage.value = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    "PERMISSION_DENIED: Only ID 0 (Creator) in Firestore can publish releases. Check your accountNumber in /users/$userId."
                } else {
                    e.localizedMessage ?: "Failed to publish release."
                }
            } catch (e: Exception) {
                _adminStatusMessage.value = e.localizedMessage ?: "Failed to publish release."
            } finally {
                _isAdminActionBusy.value = false
            }
        }
    }

    fun publishCreatorAsset(
        provider: String,
        title: String,
        claimUrl: String,
        imageUrl: String,
        description: String,
        endsAtIso: String,
        notify: Boolean,
    ) {
        val role = UserRole.fromProfile(profileState.value)
        if (!role.canPublishUpdates) {
            _adminStatusMessage.value = "Only ID 0 (Creator) can publish asset offers."
            return
        }
        val cleanProvider = provider.lowercase(Locale.US).takeIf { it == "fab" || it == "unity" } ?: "fab"
        val cleanTitle = title.trim().take(140)
        val cleanClaimUrl = claimUrl.trim().take(1000)
        val cleanImageUrl = imageUrl.trim().take(1000)
        val cleanDesc = description.trim().take(600)
        val endsAtDate = parseIsoUtcDate(endsAtIso.trim())
        if (cleanTitle.isBlank() || !cleanClaimUrl.startsWith("https://")) {
            _adminStatusMessage.value = "Enter a title and a valid https:// claim URL."
            return
        }
        if (cleanImageUrl.isNotBlank() && !cleanImageUrl.startsWith("https://")) {
            _adminStatusMessage.value = "Optional image URL must start with https://."
            return
        }
        if (endsAtDate == null || endsAtDate.time <= System.currentTimeMillis()) {
            _adminStatusMessage.value = "End date must be a valid future UTC ISO timestamp (e.g. 2027-01-15T15:00:00Z)."
            return
        }
        if (_isAdminActionBusy.value) return
        _isAdminActionBusy.value = true
        _adminStatusMessage.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
                if (token.isNullOrBlank()) {
                    _adminStatusMessage.value = "Sign in required to publish asset offers."
                    return@launch
                }
                val payload = JSONObject().apply {
                    put("provider", cleanProvider)
                    put("title", cleanTitle)
                    put("claimUrl", cleanClaimUrl)
                    put("imageUrl", cleanImageUrl)
                    put("description", cleanDesc)
                    put("endsAt", endsAtIso.trim())
                    put("notify", notify)
                }
                var handled = false
                postAuthorizedEndpoint(OmegameBackendConfig.CREATOR_ASSETS_URL, payload, token)?.let { (ok, code, rawBody) ->
                    if (ok) {
                        _adminStatusMessage.value = if (notify) {
                            formatServerDeliveryMessage("Published '$cleanTitle'", rawBody)
                        } else {
                            "Published '$cleanTitle' (notification skipped)."
                        }
                        handled = true
                    } else if (code in setOf(400, 401, 403)) {
                        val errText = runCatching { JSONObject(rawBody).optString("error") }.getOrDefault("")
                        _adminStatusMessage.value = errText.ifBlank { "Server rejected asset offer (HTTP $code)." }
                        handled = true
                    }
                }
                if (!handled && firestore != null) {
                    val dropId = "${cleanProvider}_${System.currentTimeMillis()}"
                    val batchDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.format(Date())
                    val doc = hashMapOf<String, Any>(
                        "provider" to cleanProvider,
                        "title" to cleanTitle,
                        "claimUrl" to cleanClaimUrl,
                        "imageUrl" to cleanImageUrl,
                        "description" to cleanDesc,
                        "batchId" to "${cleanProvider}_$batchDate".take(64),
                        "endsAt" to Timestamp(endsAtDate),
                        "publishedBy" to userId,
                        "publishedAt" to FieldValue.serverTimestamp(),
                    )
                    firestore.collection("assetDrops").document(dropId).set(doc).await()
                    if (notify) {
                        val providerLabel = if (cleanProvider == "fab") "Fab Limited-Time Free" else "Unity Publisher of the Week"
                        val broadcastDoc = hashMapOf<String, Any>(
                            "type" to "free_game",
                            "title" to "New $providerLabel asset!".take(120),
                            "message" to "$cleanTitle is free until ${endsAtIso.trim().take(10)}. Claim it now.".take(1000),
                            "link" to cleanClaimUrl,
                            "senderUid" to userId,
                            "senderRole" to "creator",
                            "deliveryStatus" to "db_only",
                            "fcmSent" to false,
                            "fcmError" to "Saved directly to Firestore (FCM push server not configured).",
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                        firestore.collection("broadcasts").add(broadcastDoc).await()
                    }
                    _adminStatusMessage.value = "Published '$cleanTitle' in DB only" + if (notify) " — FCM NOT sent (push server not configured)." else "."
                    refreshAssetsInternal()
                    if (notify) refreshRecentBroadcasts()
                } else if (handled) {
                    refreshAssetsInternal()
                    if (notify) refreshRecentBroadcasts()
                } else {
                    _adminStatusMessage.value = "Could not reach Creator asset service. Check deployment & try again."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                _adminStatusMessage.value = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    "PERMISSION_DENIED: Only ID 0 (Creator) in Firestore can publish asset offers. Check your accountNumber in /users/$userId."
                } else {
                    e.localizedMessage ?: "Failed to publish asset offer."
                }
            } catch (e: Exception) {
                _adminStatusMessage.value = e.localizedMessage ?: "Failed to publish asset offer."
            } finally {
                _isAdminActionBusy.value = false
            }
        }
    }

    fun deleteCreatorAsset(dropId: String) {
        val role = UserRole.fromProfile(profileState.value)
        if (!role.canPublishUpdates) return
        if (_isAdminActionBusy.value) return
        _isAdminActionBusy.value = true
        _adminStatusMessage.value = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
                if (token.isNullOrBlank()) {
                    _adminStatusMessage.value = "Sign in required."
                    return@launch
                }
                val payload = JSONObject().apply {
                    put("action", "delete")
                    put("dropId", dropId)
                }
                var handled = false
                postAuthorizedEndpoint(OmegameBackendConfig.CREATOR_ASSETS_URL, payload, token)?.let { (ok, code, _) ->
                    if (ok) {
                        _adminStatusMessage.value = "Removed asset offer."
                        handled = true
                    } else if (code in setOf(400, 401, 403)) {
                        _adminStatusMessage.value = "Server rejected delete (HTTP $code)."
                        handled = true
                    }
                }
                if (!handled && firestore != null) {
                    firestore.collection("assetDrops").document(dropId).delete().await()
                    _adminStatusMessage.value = "Removed asset offer from Firestore."
                    refreshAssetsInternal()
                } else if (handled) {
                    refreshAssetsInternal()
                } else {
                    _adminStatusMessage.value = "Could not delete asset offer."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                _adminStatusMessage.value = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    "PERMISSION_DENIED: Only ID 0 (Creator) in Firestore can delete asset offers."
                } else {
                    e.localizedMessage ?: "Delete failed."
                }
            } catch (e: Exception) {
                _adminStatusMessage.value = e.localizedMessage ?: "Delete failed."
            } finally {
                _isAdminActionBusy.value = false
            }
        }
    }

    private fun parseIsoUtcDate(raw: String): Date? {
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'",
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(raw)
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun openMysteryCrate() {
        if (_isStoreActionBusy.value) return
        _isStoreActionBusy.value = true
        viewModelScope.launch {
            userSyncRepo.openMysteryCrate()
                .onSuccess { outcome ->
                    _lastCrateOutcome.value = outcome
                    _toastMessages.tryEmit("Crate opened: ${outcome.title}")
                }
                .onFailure { err -> _toastMessages.tryEmit(err.message ?: "Could not open Mystery Crate.") }
            _isStoreActionBusy.value = false
        }
    }

    fun selectOrUnlockCosmetic(item: StoreCosmeticItem) {
        if (_isStoreActionBusy.value) return
        _isStoreActionBusy.value = true
        viewModelScope.launch {
            userSyncRepo.unlockOrEquipCosmetic(item)
                .onSuccess { unlocked ->
                    _toastMessages.tryEmit(
                        if (unlocked) "Unlocked & equipped ${item.name}!" else "Equipped ${item.name}.",
                    )
                }
                .onFailure { err ->
                    _toastMessages.tryEmit(err.message ?: "Not enough coins to unlock ${item.name}.")
                }
            _isStoreActionBusy.value = false
        }
    }

    fun selectOrUnlockTheme(option: OmegameThemeOption) {
        if (_isStoreActionBusy.value) return
        _isStoreActionBusy.value = true
        viewModelScope.launch {
            try {
                val unlocked = (profileState.value?.unlockedThemes ?: emptyList()).toSet() + OmegameThemes.FREE_IDS
                if (option.id in unlocked || option.coinCost <= 0L) {
                    storePreferences.setActiveThemeId(option.id)
                    userSyncRepo.setActiveTheme(option.id)
                    _toastMessages.tryEmit("Theme switched to ${option.name}.")
                } else {
                    userSyncRepo.unlockThemeWithCoins(option.id, option.name, option.coinCost)
                        .onSuccess {
                            storePreferences.setActiveThemeId(option.id)
                            _toastMessages.tryEmit("Unlocked & applied ${option.name}!")
                        }
                        .onFailure { err ->
                            _toastMessages.tryEmit(err.message ?: "Not enough coins yet.")
                        }
                }
            } finally {
                _isStoreActionBusy.value = false
            }
        }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            userSyncRepo.clearLocalCache()
                .onSuccess {
                    _toastMessages.tryEmit("Offline cache cleared — refreshing.")
                    refreshAll()
                }
                .onFailure { err -> _toastMessages.tryEmit(err.message ?: "Could not clear cache.") }
        }
    }

    fun deleteAccountData(onComplete: () -> Unit) {
        viewModelScope.launch {
            userSyncRepo.deleteAccountData()
                .onSuccess {
                    _toastMessages.tryEmit("Account data removed.")
                    onComplete()
                }
                .onFailure { err ->
                    _toastMessages.tryEmit(err.message ?: "Could not delete account data.")
                }
        }
    }

    fun toggleClaimGiveaway(giveaway: GiveawayItem) {
        viewModelScope.launch {
            val alreadyClaimed = claimedIds.value.contains(giveaway.giveawayId)
            val result = userSyncRepo.toggleClaimGiveaway(
                giveaway = giveaway,
                currentlyClaimed = alreadyClaimed,
                currentTotalSavedUsd = totalSavedUsd.value,
            )
            result.onSuccess { (nowClaimed, coinsEarned) ->
                val msg = when {
                    nowClaimed && coinsEarned > 0L -> "Added ${giveaway.title} to your Claimed Vault! +$coinsEarned coins"
                    nowClaimed -> "Added ${giveaway.title} to your Claimed Vault!"
                    else -> "Removed ${giveaway.title} from Claimed Vault."
                }
                _toastMessages.tryEmit(msg)
            }.onFailure { err ->
                _toastMessages.tryEmit(err.message ?: "Could not update Claimed Vault.")
            }
        }
    }

    fun toggleWishlist(deal: DealItem) {
        viewModelScope.launch {
            val exists = localWishlist.value.any { it.gameId == deal.gameId }
            if (exists) {
                userSyncRepo.removeFromWishlist(deal.gameId)
                    .onSuccess { _toastMessages.tryEmit("Removed from Wishlist.") }
                    .onFailure { _toastMessages.tryEmit("Sync delayed — updated locally.") }
            } else {
                userSyncRepo.saveToWishlist(deal)
                    .onSuccess { _toastMessages.tryEmit("Saved ${deal.title} to Wishlist.") }
                    .onFailure { _toastMessages.tryEmit("Saved offline — will sync when online.") }
            }
        }
    }

    fun updateNote(gameId: String, note: String) {
        viewModelScope.launch {
            userSyncRepo.updateWishlistNote(gameId, note)
                .onSuccess { _toastMessages.tryEmit("Personal note saved.") }
                .onFailure { err -> _toastMessages.tryEmit(err.message ?: "Could not save note.") }
        }
    }

    fun savePriceAlert(
        gameId: String,
        gameTitle: String,
        targetPriceUsd: Double,
        minDiscountPct: Int,
        notifyOnFree: Boolean,
    ) {
        viewModelScope.launch {
            userSyncRepo.saveAlert(
                gameId = gameId,
                gameTitle = gameTitle,
                targetPriceUsd = targetPriceUsd,
                minDiscountPercent = minDiscountPct,
                notifyOnFree = notifyOnFree,
                enabled = true,
            ).onSuccess {
                _toastMessages.tryEmit("Alert active for $gameTitle!")
            }.onFailure { err ->
                _toastMessages.tryEmit(err.message ?: "Could not create alert.")
            }
        }
    }

    fun toggleAlert(alert: PriceAlertDoc) {
        viewModelScope.launch {
            userSyncRepo.toggleAlertEnabled(alert.id.ifBlank { "alert_${alert.gameId}" }, !alert.enabled)
                .onFailure { err -> _toastMessages.tryEmit(err.message ?: "Could not update alert.") }
        }
    }

    fun deleteAlert(alertId: String) {
        viewModelScope.launch {
            userSyncRepo.deleteAlert(alertId)
                .onSuccess { _toastMessages.tryEmit("Alert removed.") }
                .onFailure { err -> _toastMessages.tryEmit(err.message ?: "Could not delete alert.") }
        }
    }

    fun openGameDetail(deal: DealItem) {
        _selectedDetail.value = UiState.Loading
        _aiSummaryState.value = AiSummaryState.Idle
        viewModelScope.launch {
            try {
                val bundle = catalogRepo.loadGameDetail(deal)
                _selectedDetail.value = UiState.Success(bundle)
                val cachedAi = userSyncRepo.getCachedAiSummary(bundle.deal.gameId)
                if (cachedAi != null) {
                    _aiSummaryState.value = AiSummaryState.Ready(
                        pros = cachedAi.pros,
                        cons = cachedAi.cons,
                        recentSentiment = cachedAi.recentSentiment,
                        verdict = cachedAi.verdict,
                        sentimentScore = cachedAi.sentimentScore,
                        fromCache = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _selectedDetail.value = UiState.Error(e.localizedMessage ?: "Unable to load game details.")
            }
        }
    }

    fun generateAiSentiment(deal: DealItem) {
        _aiSummaryState.value = AiSummaryState.Loading
        viewModelScope.launch {
            val result = aiRepo.analyzeGameSentiment(deal)
            result.onSuccess { ai ->
                _aiSummaryState.value = AiSummaryState.Ready(
                    pros = ai.pros,
                    cons = ai.cons,
                    recentSentiment = ai.recentSentiment,
                    verdict = ai.verdict,
                    sentimentScore = ai.sentimentScore,
                    fromCache = false,
                )
                userSyncRepo.saveAiSummary(deal.gameId, ai)
            }.onFailure { err ->
                _aiSummaryState.value = AiSummaryState.Error(
                    err.localizedMessage ?: "AI sentiment analysis failed. Please try again.",
                )
            }
        }
    }

    fun clearDetail() {
        _selectedDetail.value = null
        _aiSummaryState.value = AiSummaryState.Idle
    }

    private fun evaluateAlerts(deals: List<DealItem>, giveaways: List<GiveawayItem>) {
        val now = System.currentTimeMillis()
        val currentAlerts = (alertsState.value as? UiState.Success)?.data ?: emptyList()
        currentAlerts.filter { it.enabled }.forEachIndexed { idx, alert ->
            val matchingDeal = deals.firstOrNull {
                it.gameId == alert.gameId || it.title.equals(alert.gameTitle, ignoreCase = true)
            }
            if (matchingDeal != null) {
                val hitPrice = matchingDeal.salePrice <= alert.targetPriceUsd + 0.01
                val hitDiscount = matchingDeal.savingsPct.toInt() >= alert.minDiscountPercent
                val hitFree = alert.notifyOnFree && matchingDeal.salePrice <= 0.01
                if (hitFree || hitPrice || hitDiscount) {
                    val body = if (hitFree) {
                        "${matchingDeal.title} is FREE right now on ${matchingDeal.storeName}!"
                    } else {
                        "${matchingDeal.title} dropped to $${"%.2f".format(matchingDeal.salePrice)} (${matchingDeal.savingsPct.toInt()}% off) on ${matchingDeal.storeName}."
                    }
                    val noteId = "price_${matchingDeal.gameId}_${matchingDeal.salePrice.toInt()}"
                    viewModelScope.launch {
                        val isNew = catalogRepo.insertNotificationIfNew(
                            AppNotification(
                                id = noteId,
                                title = if (hitFree) "Free Game Alert" else "Price Target Hit",
                                body = body,
                                category = if (hitFree) "free_game" else "price_alert",
                                sourceName = matchingDeal.storeName,
                                actionUrl = matchingDeal.dealUrl,
                                isRead = false,
                                createdAtEpoch = now,
                            ),
                        )
                        if (isNew) {
                            NotificationHelper.notifyDealOrFreeGame(
                                context = appContext,
                                notificationId = 1000 + idx,
                                title = if (hitFree) "Free Game Alert" else "omegame Price Alert",
                                body = body,
                                isDropChannel = false,
                                actionUrl = matchingDeal.dealUrl,
                            )
                        }
                    }
                }
            }
        }
        val prefs = storePrefs.value
        if (prefs.autoFreeWatchEnabled || currentAlerts.any { it.notifyOnFree && it.enabled }) {
            val freshDrops = giveaways.filter { drop ->
                !claimedIds.value.contains(drop.giveawayId) &&
                    drop.giveawayId !in notifiedFreeDropIds &&
                    ((drop.dropCategory == DropCategory.FREE_GAME && prefs.notifyFreeGamesEnabled) ||
                        (drop.dropCategory == DropCategory.GIVEAWAY && prefs.notifyGiveawaysEnabled)) &&
                    (prefs.linkedStoreIds.isEmpty() ||
                        LinkedStoreCatalog.matchesLinkedStore(drop.platforms, prefs.linkedStoreIds) ||
                        drop.sourceName == "Epic Games")
            }.sortedByDescending { it.worthUsd }.take(3)

            freshDrops.forEachIndexed { idx, drop ->
                notifiedFreeDropIds.add(drop.giveawayId)
                val isFreeGame = drop.dropCategory == DropCategory.FREE_GAME
                val notifTitle = if (isFreeGame) "New Free Game: ${drop.title}" else "New Giveaway: ${drop.title}"
                val valuePart = if (drop.worthUsd > 0) " (${drop.worthLabel})" else ""
                val notifBody = "${drop.sourceName}$valuePart • ${drop.platforms}"
                viewModelScope.launch {
                    val isNew = catalogRepo.insertNotificationIfNew(
                        AppNotification(
                            id = "drop_${drop.giveawayId}",
                            title = notifTitle,
                            body = notifBody,
                            category = drop.dropCategory.id,
                            sourceName = drop.sourceName,
                            actionUrl = drop.openGiveawayUrl,
                            isRead = false,
                            createdAtEpoch = now - (idx * 1000L),
                        ),
                    )
                    if (isNew && idx == 0) {
                        NotificationHelper.notifyDealOrFreeGame(
                            context = appContext,
                            notificationId = 900 + idx,
                            title = if (isFreeGame) "Free Game Ready!" else "New Giveaway Ready!",
                            body = "${drop.title}$valuePart on ${drop.sourceName}.",
                            isDropChannel = true,
                            actionUrl = drop.openGiveawayUrl,
                        )
                    }
                }
            }
        }
    }

    private fun formatServerDeliveryMessage(prefix: String, rawBody: String): String {
        val json = runCatching { JSONObject(rawBody) }.getOrNull() ?: return "$prefix (no response details)."
        val fcm = json.optJSONObject("fcm")
        val fcmSent = fcm?.optBoolean("sent", false) == true
        val msgId = fcm?.optString("messageId").orEmpty()
        val reason = fcm?.optString("reason").orEmpty()
        val audience = json.optJSONObject("audience")
        val targetUsers = audience?.optInt("totalUsers", 0) ?: 0
        val audienceSuffix = if (targetUsers > 0) " • Audience: $targetUsers users" else ""
        return if (fcmSent) {
            if (msgId.isNotBlank()) {
                "$prefix & sent to FCM (Message ID: $msgId)$audienceSuffix"
            } else {
                "$prefix & sent to FCM!$audienceSuffix"
            }
        } else {
            val detail = reason.ifBlank { "FCM service returned no confirmation." }
            "$prefix — saved in DB only, FCM NOT sent: $detail$audienceSuffix"
        }
    }

    private fun startBroadcastsSyncListener() {
        val db = firestore ?: return
        if (broadcastsListener != null) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: userId.takeIf { it.isNotBlank() } ?: return
        com.example.core.OmegameMessagingService.subscribeDefaultTopics(appContext)
        broadcastsListener = db.collection("broadcasts")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(10)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    Log.w(TAG, "Broadcast listener paused: ${error?.message}")
                    return@addSnapshotListener
                }
                val now = System.currentTimeMillis()
                snapshot.documents.forEachIndexed { idx, doc ->
                    val broadcastId = doc.id
                    val title = doc.getString("title")?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
                    val message = doc.getString("message").orEmpty()
                    val type = doc.getString("type") ?: "custom"
                    val link = doc.getString("link")?.takeIf { it.startsWith("https://") }.orEmpty()
                    val createdAtEpoch = doc.getTimestamp("createdAt")?.toDate()?.time ?: now
                    viewModelScope.launch(Dispatchers.IO) {
                        val isNew = catalogRepo.insertNotificationIfNew(
                            AppNotification(
                                id = "bc_$broadcastId",
                                title = title,
                                body = message,
                                category = type,
                                sourceName = "omegame",
                                actionUrl = link,
                                isRead = false,
                                createdAtEpoch = createdAtEpoch,
                            ),
                        )
                        if (isNew && (now - createdAtEpoch) < 6 * 3600 * 1000L && idx < 3) {
                            NotificationHelper.notifyDealOrFreeGame(
                                context = appContext,
                                notificationId = (broadcastId.hashCode() and 0x7FFFFFFF).coerceAtLeast(100),
                                title = title,
                                body = message,
                                isDropChannel = true,
                                actionUrl = link.ifBlank { null },
                            )
                        }
                        if (isNew || receiptedBroadcastIds.add(broadcastId)) {
                            receiptedBroadcastIds.add(broadcastId)
                            runCatching {
                                val receipt = hashMapOf<String, Any>(
                                    "userId" to uid,
                                    "source" to "in_app",
                                    "deliveredAt" to FieldValue.serverTimestamp(),
                                )
                                db.collection("broadcasts")
                                    .document(broadcastId)
                                    .collection("receipts")
                                    .document(uid)
                                    .set(receipt)
                                    .await()
                            }
                        }
                    }
                }
            }
    }

    fun refreshRecentBroadcasts() {
        val db = firestore ?: return
        val role = UserRole.fromProfile(profileState.value)
        if (!role.canSendNotifications) return
        if (_isLoadingBroadcasts.value) return
        _isLoadingBroadcasts.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val snap = db.collection("broadcasts")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(20)
                    .get()
                    .await()
                val items = snap.documents.map { doc ->
                    val receivedCount = runCatching {
                        doc.reference.collection("receipts")
                            .count()
                            .get(AggregateSource.SERVER)
                            .await()
                            .count
                            .toInt()
                    }.getOrDefault(0)
                    val fcmSent = doc.getBoolean("fcmSent") == true
                    val status = doc.getString("deliveryStatus")
                        ?: if (fcmSent) "fcm_sent" else "db_only"
                    val targetUserCount = (doc.getLong("targetUserCount") ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
                    val subscribedCount = (doc.getLong("subscribedCount") ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
                    BroadcastHistoryItem(
                        id = doc.id,
                        type = doc.getString("type") ?: "custom",
                        title = doc.getString("title") ?: "(Untitled)",
                        message = doc.getString("message").orEmpty(),
                        link = doc.getString("link"),
                        deliveryStatus = status,
                        fcmSent = fcmSent,
                        fcmMessageId = doc.getString("fcmMessageId"),
                        fcmError = doc.getString("fcmError"),
                        receivedCount = receivedCount,
                        targetUserCount = targetUserCount,
                        subscribedCount = subscribedCount,
                        createdAtEpoch = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                    )
                }
                _recentBroadcasts.value = items
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load broadcast history: ${e.message}")
            } finally {
                _isLoadingBroadcasts.value = false
            }
        }
    }

    override fun onCleared() {
        broadcastsListener?.remove()
        broadcastsListener = null
        searchJob?.cancel()
        remoteWishlistJob?.cancel()
        super.onCleared()
    }
}
