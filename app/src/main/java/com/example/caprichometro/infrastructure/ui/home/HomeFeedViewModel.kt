package com.example.caprichometro.infrastructure.ui.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.caprichometro.application.usecase.caprice.GetCapricesUseCase
import com.example.caprichometro.application.usecase.caprice.GetFriendsCapricesUseCase
import com.example.caprichometro.application.usecase.caprice.GetNearbyCapricesUseCase
import com.example.caprichometro.application.usecase.caprice.ReportCapriceUseCase
import com.example.caprichometro.application.usecase.comment.AddCapriceCommentUseCase
import com.example.caprichometro.application.usecase.comment.DeleteCapriceCommentUseCase
import com.example.caprichometro.application.usecase.comment.ObserveCapriceCommentsUseCase
import com.example.caprichometro.application.usecase.voting.FeedPollResult
import com.example.caprichometro.application.usecase.voting.GetFeedPollResultUseCase
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceCacheControl
import com.example.caprichometro.domain.model.CapriceComment
import com.example.caprichometro.domain.model.CapriceFeedItem
import com.example.caprichometro.domain.model.CapriceReportReason
import com.example.caprichometro.domain.model.DeviceLocationException
import com.example.caprichometro.domain.model.LocationCacheControl
import com.example.caprichometro.domain.model.NearbyCellGrid
import com.example.caprichometro.domain.model.ProfileCacheControl
import com.example.caprichometro.domain.model.ProgressiveFeedBatch
import com.example.caprichometro.domain.model.UserProfile
import com.example.caprichometro.domain.repository.CapriceMediaRepository
import com.example.caprichometro.domain.repository.DeviceLocationRepository
import com.example.caprichometro.domain.repository.UserProfileRepository
import com.example.caprichometro.infrastructure.location.UserLocationCellSyncHelper
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

enum class HomeFeedTab {
    FRIENDS,
    GENERAL
}

data class HomeFeedState(
    val isLoading: Boolean = false,
    val latestCaprices: List<Caprice> = emptyList(),
    val error: String? = null,
    val feedItems: List<CapriceFeedItem> = emptyList(),
    val totalFriendsFeedCount: Int = 0,
    val hasMoreFriendsFeed: Boolean = false,
    val isFeedLoading: Boolean = false,
    val isFriendsBackgroundSyncing: Boolean = false,
    val feedError: String? = null,
    val hasLoadedFeed: Boolean = false,
    val selectedHomeTab: HomeFeedTab = HomeFeedTab.FRIENDS,
    val nearbyFeedItems: List<CapriceFeedItem> = emptyList(),
    val totalNearbyFeedCount: Int = 0,
    val hasMoreNearbyFeed: Boolean = false,
    val isNearbyFeedLoading: Boolean = false,
    val isNearbyBackgroundSyncing: Boolean = false,
    val nearbyFeedError: String? = null,
    val nearbyNeedsLocationPermission: Boolean = false,
    val nearbyNeedsLocationServices: Boolean = false,
    val hasLoadedNearbyFeed: Boolean = false,
    val isLocationPermissionGranted: Boolean = false,
    val hasAutoPromptedLocation: Boolean = false,
    val preparedLocationCell: String? = null,
    val closedPollResults: Map<String, FeedPollResult> = emptyMap(),
    val capriceImages: Map<String, String> = emptyMap(),
    val latestComments: Map<String, CapriceComment?> = emptyMap()
)

class HomeFeedViewModel(
    private val getCapricesUseCase: GetCapricesUseCase,
    private val getFriendsCapricesUseCase: GetFriendsCapricesUseCase? = null,
    private val profileCacheControl: ProfileCacheControl? = null,
    private val getNearbyCapricesUseCase: GetNearbyCapricesUseCase? = null,
    private val locationRepository: DeviceLocationRepository? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val currentUserIdProvider: () -> String = { FirebaseAuth.getInstance().currentUser?.uid ?: "" },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val capriceCacheControl: CapriceCacheControl? = null,
    private val userProfileRepository: UserProfileRepository? = null,
    private val getFeedPollResultUseCase: GetFeedPollResultUseCase? = null,
    private val capriceMediaRepository: CapriceMediaRepository? = null,
    private val locationCacheControl: LocationCacheControl? = null,
    private val observeCapriceCommentsUseCase: ObserveCapriceCommentsUseCase? = null,
    private val addCapriceCommentUseCase: AddCapriceCommentUseCase? = null,
    private val deleteCapriceCommentUseCase: DeleteCapriceCommentUseCase? = null,
    private val reportCapriceUseCase: ReportCapriceUseCase? = null
) : ViewModel() {

    companion object {
        internal const val NEARBY_CACHE_TTL_MS = 60_000L
        internal const val INITIAL_FAST_BATCH_SIZE = 5
        internal const val FEED_PAGE_SIZE = 10
        internal const val FEED_PREFETCH_THRESHOLD = 5
        internal const val FRIENDS_FETCH_LIMIT = 200
        internal const val FEED_REVEAL_STEP_DELAY_MS = 60L
    }

    private class PagedFeedController {
        @Volatile var loadedItems: List<CapriceFeedItem> = emptyList()
        @Volatile var totalAvailableCount: Int = 0
        @Volatile var visiblePageLimit: Int = FEED_PAGE_SIZE
        @Volatile var revealedCount: Int = 0
        @Volatile var isSourceComplete: Boolean = false
        @Volatile var hasMoreRemote: Boolean = false
        @Volatile var loadedWithLocationPermission: Boolean = false
        @Volatile var generation: Long = 0L
        var revealJob: Job? = null
        var loadMoreJob: Job? = null

        @Synchronized
        fun reset() {
            generation++
            revealJob?.cancel()
            revealJob = null
            loadMoreJob?.cancel()
            loadMoreJob = null
            loadedItems = emptyList()
            totalAvailableCount = 0
            visiblePageLimit = FEED_PAGE_SIZE
            revealedCount = 0
            isSourceComplete = false
            hasMoreRemote = false
            loadedWithLocationPermission = false
        }
    }

    private val _state = MutableStateFlow(HomeFeedState())
    val state: StateFlow<HomeFeedState> = _state.asStateFlow()

    private var feedLoadJob: Job? = null
    private var distanceRefreshJob: Job? = null
    private var nearbyFeedLoadJob: Job? = null
    private var privateLocationJob: Job? = null
    private var lastNearbyLoadedAtMillis: Long? = null
    private var lastNearbyLoadedUserId: String? = null
    private val friendsController = PagedFeedController()
    private val nearbyController = PagedFeedController()
    private val syncedLocationCells = ConcurrentHashMap<String, String>()
    private val requestedClosedPollIds = ConcurrentHashMap.newKeySet<String>()
    private val requestedImageIds = ConcurrentHashMap.newKeySet<String>()
    private val requestedCommentIds = ConcurrentHashMap.newKeySet<String>()
    private val reportedCapriceIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var syncedReportsUserId: String? = null
    @Volatile
    private var sessionFriends: List<UserProfile>? = null

    private val currentUserId: String
        get() = currentUserIdProvider()

    fun updateSessionFriends(friends: List<UserProfile>?) {
        val previous = sessionFriends
        sessionFriends = friends
        if (previous != null && friends != null) {
            val activeIds = friends.mapTo(HashSet()) { it.uid }
            val uid = currentUserId
            val removedIds = previous.asSequence()
                .map { it.uid }
                .filter { it.isNotBlank() && it != uid && it !in activeIds }
                .toSet()
            if (removedIds.isNotEmpty()) {
                pruneAuthorsFromController(friendsController, removedIds, ::publishFriendsState)
            }
        }
    }

    fun onUserBlocked(blockedUserId: String) {
        if (blockedUserId.isBlank()) return
        sessionFriends = sessionFriends?.filterNot { it.uid == blockedUserId }
        val excluded = setOf(blockedUserId)
        pruneAuthorsFromController(friendsController, excluded, ::publishFriendsState)
        pruneAuthorsFromController(nearbyController, excluded, ::publishNearbyState)
        profileCacheControl?.invalidateUser(blockedUserId)
        capriceCacheControl?.invalidateAll()
    }

    private fun pruneAuthorsFromController(
        controller: PagedFeedController,
        excludedAuthorIds: Set<String>,
        publishState: (List<CapriceFeedItem>, Int, Boolean, Boolean) -> Unit
    ) {
        if (excludedAuthorIds.isEmpty()) return
        val currentItems = controller.loadedItems
        val filtered = currentItems.filterNot { it.caprice.userId in excludedAuthorIds }
        val removedCount = currentItems.size - filtered.size
        if (removedCount <= 0) return
        controller.loadedItems = filtered
        controller.totalAvailableCount = maxOf(filtered.size, controller.totalAvailableCount - removedCount)
        val cap = minOf(controller.visiblePageLimit, filtered.size)
        controller.revealedCount = controller.revealedCount.coerceAtMost(cap)
        publishControllerSnapshot(controller, publishState)
    }

    fun onCapriceCreated(savedCaprice: Caprice) {
        _state.update {
            it.copy(
                latestCaprices = listOf(savedCaprice) + it.latestCaprices.filterNot { existing -> existing.id == savedCaprice.id }
            )
        }
    }

    fun onLocationCellResolved(cellId: String) {
        if (cellId.isBlank()) return
        _state.update { it.copy(isLocationPermissionGranted = true, preparedLocationCell = cellId) }
        syncUserLocationCellInBackground(currentUserId, cellId)
        refreshFriendsDistancesIfNeeded(onlyIfMissingDistanceOnLoadedItems = friendsController.loadedWithLocationPermission)
    }

    fun loadClosedPollResultIfNeeded(capriceId: String) {
        val useCase = getFeedPollResultUseCase ?: return
        if (capriceId.isBlank()) return
        if (_state.value.closedPollResults.containsKey(capriceId)) return
        if (!requestedClosedPollIds.add(capriceId)) return

        viewModelScope.launch(ioDispatcher) {
            val knownProfiles = sessionFriends?.associateBy { it.uid }.orEmpty()
            useCase.execute(capriceId = capriceId, knownProfiles = knownProfiles)
                .onSuccess { result ->
                    _state.update { current ->
                        current.copy(closedPollResults = current.closedPollResults + (capriceId to result))
                    }
                }
                .onFailure {
                    requestedClosedPollIds.remove(capriceId)
                }
        }
    }

    fun loadCapriceImageIfNeeded(caprice: Caprice) {
        val repo = capriceMediaRepository ?: return
        if (caprice.id.isBlank() || !caprice.hasImage || caprice.imageUrl.isNotBlank()) return
        if (_state.value.capriceImages.containsKey(caprice.id)) return
        if (!requestedImageIds.add(caprice.id)) return

        viewModelScope.launch(ioDispatcher) {
            repo.getCapriceImageUrl(caprice.id)
                .onSuccess { url ->
                    if (!url.isNullOrBlank()) {
                        _state.update { current ->
                            current.copy(capriceImages = current.capriceImages + (caprice.id to url))
                        }
                    }
                }
                .onFailure {
                    requestedImageIds.remove(caprice.id)
                }
        }
    }

    fun reset() {
        feedLoadJob?.cancel()
        feedLoadJob = null
        distanceRefreshJob?.cancel()
        distanceRefreshJob = null
        nearbyFeedLoadJob?.cancel()
        nearbyFeedLoadJob = null
        privateLocationJob?.cancel()
        privateLocationJob = null
        lastNearbyLoadedAtMillis = null
        lastNearbyLoadedUserId = null
        sessionFriends = null
        syncedLocationCells.clear()
        requestedClosedPollIds.clear()
        requestedImageIds.clear()
        requestedCommentIds.clear()
        reportedCapriceIds.clear()
        syncedReportsUserId = null
        friendsController.reset()
        nearbyController.reset()
        _state.value = HomeFeedState()
    }

    fun fetchUserCaprices(limit: Int = 1) {
        val uid = currentUserId
        if (uid.isBlank()) return

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }

            val result = getCapricesUseCase.execute(uid, limit)

            result.fold(
                onSuccess = { capriceList ->
                    _state.update { it.copy(isLoading = false, latestCaprices = capriceList) }
                },
                onFailure = { e ->
                    _state.update { it.copy(isLoading = false, error = e.message) }
                }
            )
        }
    }

    fun loadFriendsFeedIfNeeded(preloadedFriends: List<UserProfile>? = null) {
        val current = _state.value
        if (!current.hasLoadedFeed && !current.isFeedLoading && !current.isFriendsBackgroundSyncing) {
            loadFriendsFeed(isManualRefresh = false, preloadedFriends = preloadedFriends)
        }
    }

    fun loadFriendsFeed(
        isManualRefresh: Boolean = false,
        preloadedFriends: List<UserProfile>? = null,
        preserveVisiblePage: Boolean = false
    ) {
        val uid = currentUserId
        val useCase = getFriendsCapricesUseCase ?: return
        if (uid.isBlank()) return

        val preservedPageLimit = if (preserveVisiblePage) {
            friendsController.visiblePageLimit.coerceAtLeast(FEED_PAGE_SIZE)
        } else {
            FEED_PAGE_SIZE
        }
        val keepExistingVisible = preserveVisiblePage && _state.value.feedItems.isNotEmpty()
        feedLoadJob?.cancel()
        distanceRefreshJob?.cancel()
        friendsController.revealJob?.cancel()
        friendsController.loadMoreJob?.cancel()
        if (isManualRefresh) {
            friendsController.reset()
        } else {
            friendsController.isSourceComplete = false
        }
        friendsController.visiblePageLimit = preservedPageLimit
        val startedWithPermission = _state.value.isLocationPermissionGranted
        friendsController.loadedWithLocationPermission = startedWithPermission
        // Marcamos la carga síncronamente para evitar carreras al arrancar entre MainActivity y HomeScreen
        _state.update {
            it.copy(
                isFeedLoading = !keepExistingVisible,
                isFriendsBackgroundSyncing = keepExistingVisible,
                feedError = null
            )
        }
        feedLoadJob = viewModelScope.launch(ioDispatcher) {
            val startedAt = clockMillis()
            if (isManualRefresh) {
                profileCacheControl?.invalidateAll()
                capriceCacheControl?.invalidateAll()
                locationCacheControl?.invalidateAll()
            }

            var loggedFirstServerBatch = false
            useCase.observeProgressiveFeed(
                currentUserId = uid,
                initialBatchSize = INITIAL_FAST_BATCH_SIZE,
                perFriendLimit = 100,
                totalLimit = FRIENDS_FETCH_LIMIT,
                includeCache = !isManualRefresh,
                pageSize = preservedPageLimit,
                preloadedFriends = if (isManualRefresh) null else (preloadedFriends ?: sessionFriends)
            ).catch { e ->
                if (e is CancellationException) throw e
                if (currentUserId != uid) return@catch
                Log.e("HomeFeedViewModel", "Error en loadFriendsFeed: ${e.message}", e)
                _state.update {
                    it.copy(
                        isFeedLoading = false,
                        isFriendsBackgroundSyncing = false,
                        feedError = e.message ?: "No se pudo cargar el feed de amigos."
                    )
                }
            }.collect { batch ->
                if (currentUserId != uid) return@collect
                val totalKnown = maxOf(batch.totalAvailableCount, batch.items.size)
                val visibleTarget = minOf(friendsController.visiblePageLimit, batch.items.size)
                val elapsedMs = clockMillis() - startedAt
                when {
                    batch.isFromCache -> logPerf(
                        "loadFriendsFeed[cache](uid=$uid) -> total=$totalKnown, hydrated=${batch.items.size}, pageCap=$visibleTarget en $elapsedMs ms"
                    )
                    !batch.isComplete && !loggedFirstServerBatch -> {
                        loggedFirstServerBatch = true
                        logPerf(
                            "loadFriendsFeed[firstBatch](uid=$uid, manual=$isManualRefresh) -> total=$totalKnown, hydrated=${batch.items.size} en $elapsedMs ms"
                        )
                    }
                    batch.isComplete -> logPerf(
                        "loadFriendsFeed[complete](uid=$uid, manual=$isManualRefresh) -> total=$totalKnown, hydrated=${batch.items.size} en $elapsedMs ms"
                    )
                }
                val resolvedWithLocation = batch.hasViewerLocation ||
                    batch.items.any { it.approximateDistanceMeters != null }
                if (batch.isComplete) {
                    friendsController.loadedWithLocationPermission = resolvedWithLocation
                }
                applyProgressiveBatch(
                    controller = friendsController,
                    batch = batch,
                    uid = uid,
                    publishState = ::publishFriendsState
                )
                if (batch.isComplete && _state.value.isLocationPermissionGranted) {
                    val grantedDuringLoad = !startedWithPermission
                    if (userProfileRepository != null && (resolvedWithLocation || grantedDuringLoad)) {
                        preparePrivateLocationCellIfPermitted()
                    }
                    if (!resolvedWithLocation && grantedDuringLoad) {
                        refreshFriendsDistancesIfNeeded(onlyIfMissingDistanceOnLoadedItems = false)
                    }
                }
            }
        }
    }

    fun loadMoreFriendsFeed() {
        val useCase = getFriendsCapricesUseCase
        loadNextFeedPage(
            controller = friendsController,
            nextPageFlowProvider = useCase?.let { uc ->
                { loadedCount ->
                    uc.observeNextPage(
                        currentUserId = currentUserId,
                        currentLoadedCount = loadedCount,
                        initialBatchSize = INITIAL_FAST_BATCH_SIZE,
                        pageSize = FEED_PAGE_SIZE
                    )
                }
            },
            publishState = ::publishFriendsState
        )
    }

    private fun publishFriendsState(
        visibleItems: List<CapriceFeedItem>,
        totalCount: Int,
        hasMore: Boolean,
        isBackgroundSyncing: Boolean
    ) {
        _state.update {
            it.copy(
                isFeedLoading = false,
                isFriendsBackgroundSyncing = isBackgroundSyncing,
                feedItems = visibleItems,
                totalFriendsFeedCount = totalCount,
                hasMoreFriendsFeed = hasMore,
                feedError = null,
                hasLoadedFeed = true
            )
        }
    }

    fun selectHomeTab(tab: HomeFeedTab) {
        _state.update { it.copy(selectedHomeTab = tab) }
    }

    fun loadNearbyFeedIfNeeded() {
        val uid = currentUserId
        if (uid.isBlank() || _state.value.isNearbyFeedLoading || _state.value.isNearbyBackgroundSyncing) return

        val sameUser = lastNearbyLoadedUserId == uid
        if (locationRepository != null && !locationRepository.hasLocationPermission()) {
            if (!sameUser) {
                nearbyController.reset()
            }
            _state.update {
                it.copy(
                    nearbyFeedItems = if (sameUser) it.nearbyFeedItems else emptyList(),
                    totalNearbyFeedCount = if (sameUser) it.totalNearbyFeedCount else 0,
                    hasMoreNearbyFeed = if (sameUser) it.hasMoreNearbyFeed else false,
                    hasLoadedNearbyFeed = if (sameUser) it.hasLoadedNearbyFeed else false,
                    isNearbyBackgroundSyncing = false,
                    nearbyNeedsLocationPermission = true,
                    nearbyNeedsLocationServices = false,
                    nearbyFeedError = null
                )
            }
            return
        }

        val loadedAt = lastNearbyLoadedAtMillis
        val isFreshCache = sameUser &&
            loadedAt != null &&
            _state.value.hasLoadedNearbyFeed &&
            _state.value.nearbyFeedError == null &&
            !_state.value.nearbyNeedsLocationPermission &&
            !_state.value.nearbyNeedsLocationServices &&
            (clockMillis() - loadedAt) < NEARBY_CACHE_TTL_MS

        if (isFreshCache) return

        loadNearbyFeed()
    }

    fun loadNearbyFeed(isManualRefresh: Boolean = false) {
        val uid = currentUserId
        val useCase = getNearbyCapricesUseCase ?: return
        if (uid.isBlank()) return

        if (lastNearbyLoadedUserId != null && lastNearbyLoadedUserId != uid) {
            lastNearbyLoadedAtMillis = null
            lastNearbyLoadedUserId = null
            nearbyController.reset()
            _state.update {
                it.copy(
                    nearbyFeedItems = emptyList(),
                    totalNearbyFeedCount = 0,
                    hasMoreNearbyFeed = false,
                    hasLoadedNearbyFeed = false,
                    isNearbyBackgroundSyncing = false,
                    nearbyFeedError = null
                )
            }
        }

        if (locationRepository != null && !locationRepository.hasLocationPermission()) {
            _state.update {
                it.copy(
                    isNearbyFeedLoading = false,
                    isNearbyBackgroundSyncing = false,
                    nearbyNeedsLocationPermission = true,
                    nearbyNeedsLocationServices = false,
                    nearbyFeedError = null
                )
            }
            return
        }

        nearbyFeedLoadJob?.cancel()
        nearbyController.revealJob?.cancel()
        nearbyController.loadMoreJob?.cancel()
        if (isManualRefresh) {
            nearbyController.reset()
        } else {
            nearbyController.visiblePageLimit = FEED_PAGE_SIZE
            nearbyController.isSourceComplete = false
        }
        _state.update {
            it.copy(
                isNearbyFeedLoading = true,
                isNearbyBackgroundSyncing = false,
                nearbyFeedError = null,
                nearbyNeedsLocationPermission = false,
                nearbyNeedsLocationServices = false
            )
        }
        nearbyFeedLoadJob = viewModelScope.launch(ioDispatcher) {
            val startedAt = clockMillis()
            if (isManualRefresh) {
                profileCacheControl?.invalidateAll()
                capriceCacheControl?.invalidateAll()
                locationCacheControl?.invalidateAll()
            }

            var loggedFirstServerBatch = false
            useCase.observeProgressiveFeed(
                currentUserId = uid,
                includeCache = !isManualRefresh,
                initialBatchSize = INITIAL_FAST_BATCH_SIZE,
                pageSize = FEED_PAGE_SIZE
            ).catch { e ->
                if (e is CancellationException) throw e
                if (currentUserId != uid) return@catch
                _state.update { current ->
                    when (e) {
                        is DeviceLocationException.PermissionDenied -> current.copy(
                            isNearbyFeedLoading = false,
                            isNearbyBackgroundSyncing = false,
                            nearbyNeedsLocationPermission = true,
                            nearbyNeedsLocationServices = false,
                            nearbyFeedError = null
                        )
                        is DeviceLocationException.LocationServicesDisabled -> current.copy(
                            isNearbyFeedLoading = false,
                            isNearbyBackgroundSyncing = false,
                            nearbyNeedsLocationPermission = false,
                            nearbyNeedsLocationServices = true,
                            nearbyFeedError = e.message
                        )
                        else -> current.copy(
                            isNearbyFeedLoading = false,
                            isNearbyBackgroundSyncing = false,
                            nearbyNeedsLocationPermission = false,
                            nearbyNeedsLocationServices = false,
                            nearbyFeedError = e.message ?: "No se pudo cargar General."
                        )
                    }
                }
            }.collect { batch ->
                if (currentUserId != uid) return@collect
                if (batch.isComplete) {
                    if (!batch.isFromCache) {
                        lastNearbyLoadedUserId = uid
                        lastNearbyLoadedAtMillis = clockMillis()
                        refreshFriendsDistancesIfNeeded(onlyIfMissingDistanceOnLoadedItems = true)
                    }
                    _state.update { it.copy(isLocationPermissionGranted = true) }
                }
                val totalKnown = maxOf(batch.totalAvailableCount, batch.items.size)
                val visibleTarget = minOf(nearbyController.visiblePageLimit, batch.items.size)
                val elapsedMs = clockMillis() - startedAt
                when {
                    batch.isFromCache -> logPerf(
                        "loadNearbyFeed[cache](uid=$uid) -> total=$totalKnown, hydrated=${batch.items.size}, pageCap=$visibleTarget en $elapsedMs ms"
                    )
                    !batch.isComplete && !loggedFirstServerBatch -> {
                        loggedFirstServerBatch = true
                        logPerf(
                            "loadNearbyFeed[firstBatch](uid=$uid, manual=$isManualRefresh) -> total=$totalKnown, hydrated=${batch.items.size} en $elapsedMs ms"
                        )
                    }
                    batch.isComplete -> logPerf(
                        "loadNearbyFeed[complete](uid=$uid, manual=$isManualRefresh) -> total=$totalKnown, hydrated=${batch.items.size} en $elapsedMs ms"
                    )
                }
                applyProgressiveBatch(
                    controller = nearbyController,
                    batch = batch,
                    uid = uid,
                    publishState = ::publishNearbyState
                )
                if (batch.isComplete && userProfileRepository != null) {
                    preparePrivateLocationCellIfPermitted()
                }
            }
        }
    }

    fun loadMoreNearbyFeed() {
        val useCase = getNearbyCapricesUseCase
        loadNextFeedPage(
            controller = nearbyController,
            nextPageFlowProvider = useCase?.let { uc ->
                { loadedCount ->
                    uc.observeNextPage(
                        currentUserId = currentUserId,
                        currentLoadedCount = loadedCount,
                        initialBatchSize = INITIAL_FAST_BATCH_SIZE,
                        pageSize = FEED_PAGE_SIZE
                    )
                }
            },
            publishState = ::publishNearbyState
        )
    }

    private fun publishNearbyState(
        visibleItems: List<CapriceFeedItem>,
        totalCount: Int,
        hasMore: Boolean,
        isBackgroundSyncing: Boolean
    ) {
        _state.update {
            it.copy(
                isNearbyFeedLoading = false,
                isNearbyBackgroundSyncing = isBackgroundSyncing,
                nearbyFeedItems = visibleItems,
                totalNearbyFeedCount = totalCount,
                hasMoreNearbyFeed = hasMore,
                nearbyFeedError = null,
                nearbyNeedsLocationPermission = false,
                nearbyNeedsLocationServices = false,
                hasLoadedNearbyFeed = true
            )
        }
    }

    private fun applyProgressiveBatch(
        controller: PagedFeedController,
        batch: ProgressiveFeedBatch,
        uid: String,
        publishState: (List<CapriceFeedItem>, Int, Boolean, Boolean) -> Unit
    ) {
        ensureReportedCacheLoaded(uid)
        val filteredItems = batch.items.filterNot { it.caprice.id in reportedCapriceIds }
        val removedLocally = batch.items.size - filteredItems.size
        controller.loadedItems = filteredItems
        controller.totalAvailableCount = maxOf(filteredItems.size, batch.totalAvailableCount - removedLocally)
        if (!batch.isFromCache || batch.isComplete) {
            controller.hasMoreRemote = batch.hasMoreRemote
        }
        if (batch.isComplete) {
            controller.isSourceComplete = true
        }
        val targetInWindow = minOf(controller.visiblePageLimit, controller.loadedItems.size)
        val currentPageIndex = ((controller.visiblePageLimit - 1).coerceAtLeast(0)) / FEED_PAGE_SIZE
        val pageStart = currentPageIndex * FEED_PAGE_SIZE
        val instantEnd = minOf(pageStart + INITIAL_FAST_BATCH_SIZE, targetInWindow)
        controller.revealedCount = when {
            controller.revealedCount < instantEnd -> instantEnd
            controller.revealedCount > targetInWindow -> targetInWindow
            else -> controller.revealedCount
        }
        scheduleProgressiveReveal(controller, uid, publishState)
    }

    private fun loadNextFeedPage(
        controller: PagedFeedController,
        nextPageFlowProvider: ((Int) -> Flow<ProgressiveFeedBatch>)?,
        publishState: (List<CapriceFeedItem>, Int, Boolean, Boolean) -> Unit
    ) {
        val uid = currentUserId
        if (uid.isBlank()) return
        val knownTotal = maxOf(controller.totalAvailableCount, controller.loadedItems.size)
        if (knownTotal == 0 && !controller.hasMoreRemote) return

        val nextLimit = if (controller.hasMoreRemote) {
            controller.visiblePageLimit + FEED_PAGE_SIZE
        } else {
            (controller.visiblePageLimit + FEED_PAGE_SIZE).coerceAtMost(knownTotal)
        }
        if (!controller.hasMoreRemote &&
            nextLimit <= controller.visiblePageLimit &&
            controller.revealedCount >= minOf(controller.visiblePageLimit, controller.loadedItems.size)
        ) {
            return
        }
        val previousVisibleLimit = controller.visiblePageLimit
        controller.visiblePageLimit = nextLimit

        if (controller.loadedItems.size >= nextLimit || nextPageFlowProvider == null) {
            val targetInWindow = minOf(nextLimit, controller.loadedItems.size)
            controller.revealedCount = (controller.revealedCount + INITIAL_FAST_BATCH_SIZE)
                .coerceAtMost(targetInWindow)
            scheduleProgressiveReveal(controller, uid, publishState)
            return
        }

        val isFriendsFeed = controller === friendsController
        val activeInitialJob = if (isFriendsFeed) feedLoadJob else nearbyFeedLoadJob
        if (controller.loadMoreJob?.isActive == true || activeInitialJob?.isActive == true) return
        val expectedGeneration = controller.generation
        controller.isSourceComplete = false
        publishControllerSnapshot(controller, publishState)
        controller.loadMoreJob = viewModelScope.launch(ioDispatcher) {
            nextPageFlowProvider(controller.loadedItems.size)
                .catch { e ->
                    if (e is CancellationException) throw e
                    if (controller.generation != expectedGeneration) return@catch
                    controller.visiblePageLimit = previousVisibleLimit
                    controller.isSourceComplete = true
                    publishControllerSnapshot(controller, publishState)
                    _state.update { current ->
                        if (isFriendsFeed) {
                            current.copy(feedError = e.message ?: "No se pudieron cargar más caprichos")
                        } else {
                            current.copy(nearbyFeedError = e.message ?: "No se pudieron cargar más caprichos")
                        }
                    }
                }
                .collect { batch ->
                    if (currentUserId != uid || controller.generation != expectedGeneration) return@collect
                    applyProgressiveBatch(controller, batch, uid, publishState)
                }
        }
    }

    private fun scheduleProgressiveReveal(
        controller: PagedFeedController,
        uid: String,
        publishState: (List<CapriceFeedItem>, Int, Boolean, Boolean) -> Unit
    ) {
        controller.revealJob?.cancel()
        controller.revealJob = null
        val expectedGeneration = controller.generation
        publishControllerSnapshot(controller, publishState)

        val targetInWindow = minOf(controller.visiblePageLimit, controller.loadedItems.size)
        if (controller.revealedCount < targetInWindow) {
            controller.revealJob = viewModelScope.launch(ioDispatcher) {
                while (controller.revealedCount < minOf(controller.visiblePageLimit, controller.loadedItems.size)) {
                    delay(FEED_REVEAL_STEP_DELAY_MS)
                    if (currentUserId != uid || controller.generation != expectedGeneration) return@launch
                    val cap = minOf(controller.visiblePageLimit, controller.loadedItems.size)
                    controller.revealedCount = (controller.revealedCount + INITIAL_FAST_BATCH_SIZE).coerceAtMost(cap)
                    publishControllerSnapshot(controller, publishState)
                }
            }
        }
    }

    private fun publishControllerSnapshot(
        controller: PagedFeedController,
        publishState: (List<CapriceFeedItem>, Int, Boolean, Boolean) -> Unit
    ) {
        val cap = minOf(controller.visiblePageLimit, controller.loadedItems.size)
        val visibleCount = controller.revealedCount.coerceAtMost(cap)
        val total = maxOf(controller.totalAvailableCount, controller.loadedItems.size)
        val stillStepping = visibleCount < cap
        val hasMore = (total > visibleCount || controller.hasMoreRemote) && !stillStepping
        val isBackgroundSyncing = !controller.isSourceComplete || stillStepping
        publishState(
            controller.loadedItems.take(visibleCount),
            total,
            hasMore,
            isBackgroundSyncing
        )
    }

    fun onNearbyFeedPermissionDenied() {
        nearbyFeedLoadJob?.cancel()
        _state.update {
            it.copy(
                isNearbyFeedLoading = false,
                isNearbyBackgroundSyncing = false,
                nearbyNeedsLocationPermission = true,
                nearbyNeedsLocationServices = false,
                nearbyFeedError = null
            )
        }
    }

    fun markLocationPermissionAutoPrompted() {
        _state.update { it.copy(hasAutoPromptedLocation = true) }
    }

    fun onLocationPermissionChanged(granted: Boolean) {
        _state.update { it.copy(isLocationPermissionGranted = granted) }
        if (granted) {
            preparePrivateLocationCellIfPermitted()
            refreshFriendsDistancesIfNeeded(onlyIfMissingDistanceOnLoadedItems = false)
        }
    }

    private fun refreshFriendsDistancesIfNeeded(onlyIfMissingDistanceOnLoadedItems: Boolean) {
        val uid = currentUserId
        val useCase = getFriendsCapricesUseCase ?: return
        if (uid.isBlank() || !_state.value.hasLoadedFeed) return
        val hasItemsWithCellMissingDistance = friendsController.loadedItems.any {
            it.caprice.effectiveDistanceCell(it.author.locationCell) != null && it.approximateDistanceMeters == null
        }
        val needsRefresh = if (onlyIfMissingDistanceOnLoadedItems) {
            hasItemsWithCellMissingDistance
        } else {
            !friendsController.loadedWithLocationPermission || hasItemsWithCellMissingDistance
        }
        if (!needsRefresh) return
        if (distanceRefreshJob?.isActive == true) return

        distanceRefreshJob = viewModelScope.launch(ioDispatcher) {
            val refreshed = useCase.refreshCachedDistances(uid, friendsController.visiblePageLimit)
            if (currentUserId != uid) return@launch
            if (refreshed != null) {
                friendsController.loadedWithLocationPermission = true
                applyProgressiveBatch(
                    controller = friendsController,
                    batch = refreshed,
                    uid = uid,
                    publishState = ::publishFriendsState
                )
            }
        }
    }

    fun preparePrivateLocationCellIfPermitted() {
        val locRepo = locationRepository ?: return
        if (!locRepo.hasLocationPermission()) return
        if (!_state.value.isLocationPermissionGranted) {
            _state.update { it.copy(isLocationPermissionGranted = true) }
        }
        val uid = currentUserId
        val existingPrepared = _state.value.preparedLocationCell?.takeIf { it.isNotBlank() }
        if (existingPrepared != null) {
            syncUserLocationCellInBackground(uid, existingPrepared)
            return
        }
        if (privateLocationJob?.isActive == true) return

        privateLocationJob = viewModelScope.launch(ioDispatcher) {
            locRepo.currentApproximateLocation().onSuccess { location ->
                val cellId = NearbyCellGrid.cellId(location)
                _state.update { it.copy(preparedLocationCell = cellId) }
                syncUserLocationCellInBackground(uid, cellId)
                refreshFriendsDistancesIfNeeded(onlyIfMissingDistanceOnLoadedItems = friendsController.loadedWithLocationPermission)
            }
        }
    }

    private fun syncUserLocationCellInBackground(uid: String, cellId: String) {
        viewModelScope.launch(ioDispatcher) {
            UserLocationCellSyncHelper.syncIfChanged(
                userProfileReadRepository = userProfileRepository,
                userProfileWriteRepository = userProfileRepository,
                syncedLocationCells = syncedLocationCells,
                uid = uid,
                cellId = cellId
            )
        }
    }

    fun markFinalDecision(capriceId: String, decision: Int, decidedAt: Long) {
        _state.update { current ->
            current.copy(
                latestCaprices = current.latestCaprices.map { caprice ->
                    if (caprice.id == capriceId) {
                        caprice.copy(finalDecision = decision, finalDecisionAt = decidedAt)
                    } else caprice
                }
            )
        }
    }

    private fun ensureReportedCacheLoaded(uid: String) {
        val reportUseCase = reportCapriceUseCase ?: return
        if (uid.isBlank()) return
        if (syncedReportsUserId == uid) return
        syncedReportsUserId = uid

        val cached = reportUseCase.getCachedReportedCapriceIds(uid)
        if (cached.isNotEmpty()) {
            reportedCapriceIds.addAll(cached)
        }
        viewModelScope.launch(ioDispatcher) {
            val remoteIds = reportUseCase.getReportedCapriceIds(uid)
            if (currentUserId != uid) return@launch
            val newlyFound = remoteIds.filterNot { it in reportedCapriceIds }
            reportedCapriceIds.addAll(remoteIds)
            if (newlyFound.isNotEmpty()) {
                pruneCapricesByIds(newlyFound.toSet())
            }
        }
    }

    fun loadLatestCommentIfNeeded(capriceId: String) {
        val useCase = observeCapriceCommentsUseCase ?: return
        if (capriceId.isBlank() || _state.value.latestComments.containsKey(capriceId)) return
        if (!requestedCommentIds.add(capriceId)) return

        viewModelScope.launch(ioDispatcher) {
            useCase.getLatest(capriceId)
                .onSuccess { latest ->
                    _state.update { current ->
                        current.copy(latestComments = current.latestComments + (capriceId to latest))
                    }
                }
                .onFailure {
                    requestedCommentIds.remove(capriceId)
                }
        }
    }

    fun observeComments(capriceId: String): Flow<List<CapriceComment>> {
        val useCase = observeCapriceCommentsUseCase ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return useCase.execute(capriceId).catch { emit(emptyList()) }
    }

    suspend fun addComment(
        capriceId: String,
        capriceOwnerUserId: String,
        username: String,
        text: String
    ): Result<CapriceComment> {
        val useCase = addCapriceCommentUseCase
            ?: return Result.failure(IllegalStateException("Comentarios no disponibles"))
        val result = useCase.execute(
            capriceId = capriceId,
            userId = currentUserId,
            capriceOwnerUserId = capriceOwnerUserId,
            username = username,
            rawText = text
        )
        result.onSuccess { created ->
            _state.update { current ->
                current.copy(latestComments = current.latestComments + (capriceId to created))
            }
        }
        return result
    }

    suspend fun deleteComment(capriceId: String, commentId: String): Result<Unit> {
        val useCase = deleteCapriceCommentUseCase
            ?: return Result.failure(IllegalStateException("Comentarios no disponibles"))
        val result = useCase.execute(capriceId = capriceId, commentId = commentId)
        result.onSuccess {
            requestedCommentIds.remove(capriceId)
            val refreshedLatest = observeCapriceCommentsUseCase?.getLatest(capriceId)?.getOrNull()
            _state.update { current ->
                current.copy(latestComments = current.latestComments + (capriceId to refreshedLatest))
            }
        }
        return result
    }

    suspend fun reportCaprice(
        caprice: Caprice,
        reason: CapriceReportReason,
        details: String
    ): Result<Unit> {
        val useCase = reportCapriceUseCase
            ?: return Result.failure(IllegalStateException("Denuncias no disponibles"))
        val uid = currentUserId
        val result = useCase.execute(
            capriceId = caprice.id,
            capriceOwnerUserId = caprice.userId,
            reporterId = uid,
            reason = reason,
            details = details
        )
        result.onSuccess {
            reportedCapriceIds.add(caprice.id)
            pruneCapricesByIds(setOf(caprice.id))
            capriceCacheControl?.invalidateAll()
        }
        return result
    }

    fun removeCapriceLocally(capriceId: String) {
        if (capriceId.isBlank()) return
        pruneCapricesByIds(setOf(capriceId))
        capriceCacheControl?.invalidateAll()
    }

    fun updateCapriceLocally(updated: Caprice) {
        if (updated.id.isBlank()) return
        _state.update { current ->
            current.copy(
                latestCaprices = current.latestCaprices.map { existing ->
                    if (existing.id == updated.id) updated else existing
                }
            )
        }
        updateCapriceInController(friendsController, updated, ::publishFriendsState)
        updateCapriceInController(nearbyController, updated, ::publishNearbyState)
        capriceCacheControl?.invalidateAll()
    }

    private fun pruneCapricesByIds(capriceIds: Set<String>) {
        if (capriceIds.isEmpty()) return
        _state.update { current ->
            current.copy(
                latestCaprices = current.latestCaprices.filterNot { it.id in capriceIds }
            )
        }
        pruneCapricesFromController(friendsController, capriceIds, ::publishFriendsState)
        pruneCapricesFromController(nearbyController, capriceIds, ::publishNearbyState)
    }

    private fun pruneCapricesFromController(
        controller: PagedFeedController,
        excludedCapriceIds: Set<String>,
        publishState: (List<CapriceFeedItem>, Int, Boolean, Boolean) -> Unit
    ) {
        val currentItems = controller.loadedItems
        val filtered = currentItems.filterNot { it.caprice.id in excludedCapriceIds }
        val removedCount = currentItems.size - filtered.size
        if (removedCount <= 0) return
        controller.loadedItems = filtered
        controller.totalAvailableCount = maxOf(filtered.size, controller.totalAvailableCount - removedCount)
        val cap = minOf(controller.visiblePageLimit, filtered.size)
        controller.revealedCount = controller.revealedCount.coerceAtMost(cap)
        publishControllerSnapshot(controller, publishState)
    }

    private fun updateCapriceInController(
        controller: PagedFeedController,
        updated: Caprice,
        publishState: (List<CapriceFeedItem>, Int, Boolean, Boolean) -> Unit
    ) {
        val currentItems = controller.loadedItems
        if (currentItems.none { it.caprice.id == updated.id }) return
        controller.loadedItems = currentItems.map { item ->
            if (item.caprice.id == updated.id) item.copy(caprice = updated) else item
        }
        publishControllerSnapshot(controller, publishState)
    }

    private fun logPerf(message: String) {
        runCatching { Log.d("FeedPerf", message) }
    }
}
