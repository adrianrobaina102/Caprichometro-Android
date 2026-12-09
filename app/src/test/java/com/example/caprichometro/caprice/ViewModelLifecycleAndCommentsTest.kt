package com.example.caprichometro.caprice

import android.content.Context
import android.util.Log
import com.example.caprichometro.application.usecase.auth.DeleteAccountUseCase
import com.example.caprichometro.application.usecase.auth.GetCurrentUserUseCase
import com.example.caprichometro.application.usecase.auth.SignInWithGoogleUseCase
import com.example.caprichometro.application.usecase.auth.SignOutUseCase
import com.example.caprichometro.application.usecase.caprice.DeleteCapriceUseCase
import com.example.caprichometro.application.usecase.caprice.GetApproximatePlaceNameUseCase
import com.example.caprichometro.application.usecase.caprice.GetCapricesUseCase
import com.example.caprichometro.application.usecase.caprice.GetFriendsCapricesUseCase
import com.example.caprichometro.application.usecase.caprice.GetNearbyCapricesUseCase
import com.example.caprichometro.application.usecase.caprice.ReportCapriceUseCase
import com.example.caprichometro.application.usecase.caprice.UpdateCapriceUseCase
import com.example.caprichometro.application.usecase.caprice.UpdateFinalDecisionUseCase
import com.example.caprichometro.application.usecase.comment.AddCapriceCommentUseCase
import com.example.caprichometro.application.usecase.comment.DeleteCapriceCommentUseCase
import com.example.caprichometro.application.usecase.comment.ObserveCapriceCommentsUseCase
import com.example.caprichometro.application.usecase.friendship.BlockUserUseCase
import com.example.caprichometro.application.usecase.friendship.GetAcceptedFriendsUseCase
import com.example.caprichometro.application.usecase.friendship.GetBlockedUsersUseCase
import com.example.caprichometro.application.usecase.friendship.GetIncomingFriendRequestsUseCase
import com.example.caprichometro.application.usecase.friendship.RemoveFriendUseCase
import com.example.caprichometro.application.usecase.friendship.RespondToFriendRequestUseCase
import com.example.caprichometro.application.usecase.friendship.SearchUserByUsernameUseCase
import com.example.caprichometro.application.usecase.friendship.SendFriendRequestUseCase
import com.example.caprichometro.application.usecase.friendship.UnblockUserUseCase
import com.example.caprichometro.infrastructure.ui.friendship.FriendshipViewModel
import kotlinx.coroutines.flow.last
import com.example.caprichometro.application.usecase.profile.UpdateBioUseCase
import com.example.caprichometro.application.usecase.profile.UpdateProfilePhotoUseCase
import com.example.caprichometro.application.usecase.voting.CalculateVerdictUseCase
import com.example.caprichometro.application.usecase.voting.CastVoteUseCase
import com.example.caprichometro.application.usecase.voting.FeedPollResult
import com.example.caprichometro.application.usecase.voting.GetFeedPollResultUseCase
import com.example.caprichometro.application.usecase.voting.ObserveVotesUseCase
import com.example.caprichometro.domain.model.ApproximateLocation
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceCacheControl
import com.example.caprichometro.domain.model.CapriceComment
import com.example.caprichometro.domain.model.CapriceFeedItem
import com.example.caprichometro.domain.model.CapriceReportReason
import com.example.caprichometro.domain.model.DeviceLocationException
import com.example.caprichometro.domain.model.Friendship
import com.example.caprichometro.domain.model.FriendshipStatus
import com.example.caprichometro.domain.model.NearbyCellGrid
import com.example.caprichometro.domain.model.ProgressiveFeedBatch
import com.example.caprichometro.domain.model.User
import com.example.caprichometro.domain.model.UserProfile
import com.example.caprichometro.domain.model.Vote
import com.example.caprichometro.domain.repository.AuthRepository
import com.example.caprichometro.domain.repository.BatchCapriceRepository
import com.example.caprichometro.domain.repository.CapriceMediaRepository
import com.example.caprichometro.domain.repository.CapriceRepository
import com.example.caprichometro.domain.repository.CursorPagedNearbyCapriceRepository
import com.example.caprichometro.domain.repository.DeviceLocationRepository
import com.example.caprichometro.domain.repository.FriendshipRepository
import com.example.caprichometro.domain.repository.NearbyCapriceBatch
import com.example.caprichometro.domain.repository.UserProfileRepository
import com.example.caprichometro.domain.repository.VoteRepository
import com.example.caprichometro.infrastructure.ui.home.HomeFeedTab
import com.example.caprichometro.infrastructure.ui.home.HomeFeedViewModel
import com.example.caprichometro.infrastructure.ui.profile.ProfileViewModel
import com.example.caprichometro.infrastructure.ui.voting.ActivePollViewModel
import com.example.caprichometro.infrastructure.util.BoundedImageByteCache
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelLifecycleAndCommentsTest {

    private interface CombinedCapriceRepo : CapriceRepository, BatchCapriceRepository

    private val testDispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `HomeFeedViewModel gestiona comentarios, denuncias, actualizacion y borrado local`() = runTest(testDispatcher) {
        val getCaprices = mockk<GetCapricesUseCase>(relaxed = true)
        val getFriends = mockk<GetFriendsCapricesUseCase>()
        val cacheControl = mockk<CapriceCacheControl>(relaxed = true)
        val observeComments = mockk<ObserveCapriceCommentsUseCase>()
        val addComment = mockk<AddCapriceCommentUseCase>()
        val deleteComment = mockk<DeleteCapriceCommentUseCase>()
        val reportUseCase = mockk<ReportCapriceUseCase>()

        val caprice = Caprice(
            id = "cap_1",
            userId = "author_1",
            type = "Compra",
            question = "¿Compro?",
            answer1 = "Sí",
            answer2 = "No",
            timestamp = 1_000L
        )
        val feedItem = CapriceFeedItem(caprice = caprice, author = UserProfile("author_1", "ana"))
        val comment = CapriceComment("cm_1", "cap_1", "me", "author_1", "yo", "Genial", 2_000L)

        every {
            getFriends.observeProgressiveFeed("me", 5, 100, 200, any(), any(), any())
        } returns flowOf(ProgressiveFeedBatch(listOf(feedItem), isFromCache = false, isComplete = true))
        every { reportUseCase.getCachedReportedCapriceIds("me") } returns emptySet()
        coEvery { reportUseCase.getReportedCapriceIds("me") } returns emptySet()
        coEvery { observeComments.getLatest("cap_1") } returns Result.success(comment)
        every { observeComments.execute("cap_1") } returns flowOf(listOf(comment))
        every { observeComments.execute("err") } returns flow { throw IllegalStateException("boom") }
        coEvery { addComment.execute("cap_1", "author_1", "me", "yo", "Genial") } returns Result.success(comment)
        coEvery { deleteComment.execute("cap_1", "cm_1") } returns Result.success(Unit)
        coEvery {
            reportUseCase.execute("cap_1", "author_1", "me", CapriceReportReason.SPAM, "spam")
        } returns Result.success(Unit)

        val vm = HomeFeedViewModel(
            getCapricesUseCase = getCaprices,
            getFriendsCapricesUseCase = getFriends,
            currentUserIdProvider = { "me" },
            ioDispatcher = testDispatcher,
            capriceCacheControl = cacheControl,
            observeCapriceCommentsUseCase = observeComments,
            addCapriceCommentUseCase = addComment,
            deleteCapriceCommentUseCase = deleteComment,
            reportCapriceUseCase = reportUseCase
        )

        vm.loadFriendsFeed()
        advanceUntilIdle()
        assertThat(vm.state.value.feedItems).hasSize(1)

        vm.loadLatestCommentIfNeeded("cap_1")
        advanceUntilIdle()
        assertThat(vm.state.value.latestComments["cap_1"]).isEqualTo(comment)

        assertThat(vm.observeComments("cap_1").first()).containsExactly(comment)
        assertThat(vm.observeComments("err").first()).isEmpty()

        assertThat(vm.addComment("cap_1", "author_1", "yo", "Genial").isSuccess).isTrue()
        assertThat(vm.deleteComment("cap_1", "cm_1").isSuccess).isTrue()

        val edited = caprice.copy(question = "¿Editado?")
        vm.updateCapriceLocally(edited)
        assertThat(vm.state.value.feedItems.single().caprice.question).isEqualTo("¿Editado?")

        assertThat(vm.reportCaprice(caprice, CapriceReportReason.SPAM, "spam").isSuccess).isTrue()
        assertThat(vm.state.value.feedItems).isEmpty()

        vm.removeCapriceLocally("cap_1")
        verify(atLeast = 2) { cacheControl.invalidateAll() }
    }

    @Test
    fun `ActivePollViewModel gestiona edicion, borrado, denuncia y comentarios`() = runTest(testDispatcher) {
        val castVote = mockk<CastVoteUseCase>()
        val observeVotes = mockk<ObserveVotesUseCase>()
        val voteRepo = mockk<VoteRepository>()
        val deleteUseCase = mockk<DeleteCapriceUseCase>()
        val updateUseCase = mockk<UpdateCapriceUseCase>()
        val reportUseCase = mockk<ReportCapriceUseCase>()
        val observeComments = mockk<ObserveCapriceCommentsUseCase>()
        val addComment = mockk<AddCapriceCommentUseCase>()
        val deleteComment = mockk<DeleteCapriceCommentUseCase>()

        val caprice = Caprice(
            id = "cap_2",
            userId = "me",
            type = "Plan",
            question = "¿Cine?",
            answer1 = "Sí",
            answer2 = "No",
            timestamp = System.currentTimeMillis()
        )
        val updated = caprice.copy(question = "¿Teatro?")
        val comment = CapriceComment("cm_2", "cap_2", "me", "me", "yo", "Vamos", 3_000L)

        coEvery { voteRepo.getUserVote("cap_2", "me") } returns Result.success(null)
        every { observeVotes.execute("cap_2") } returns flowOf(emptyList())
        coEvery { updateUseCase.execute(caprice, "me", "Plan", "¿Teatro?", "Sí", "No", null) } returns Result.success(updated)
        coEvery { deleteUseCase.execute(updated, "me") } returns Result.success(Unit)
        coEvery { reportUseCase.execute("cap_2", "me", "me", CapriceReportReason.OTHER, "detalle") } returns Result.success(Unit)
        every { observeComments.execute("cap_2") } returns flowOf(listOf(comment))
        coEvery { addComment.execute("cap_2", "me", "me", "yo", "Vamos") } returns Result.success(comment)
        coEvery { deleteComment.execute("cap_2", "cm_2") } returns Result.success(Unit)

        val vm = ActivePollViewModel(
            castVoteUseCase = castVote,
            observeVotesUseCase = observeVotes,
            calculateVerdictUseCase = CalculateVerdictUseCase(),
            voteRepository = voteRepo,
            deleteCapriceUseCase = deleteUseCase,
            updateCapriceUseCase = updateUseCase,
            reportCapriceUseCase = reportUseCase,
            observeCapriceCommentsUseCase = observeComments,
            addCapriceCommentUseCase = addComment,
            deleteCapriceCommentUseCase = deleteComment
        )

        vm.initialize(caprice, "me")
        testScheduler.runCurrent()

        assertThat(vm.updateCurrentCaprice("Plan", "¿Teatro?", "Sí", "No", null).isSuccess).isTrue()
        assertThat(vm.state.value.caprice?.question).isEqualTo("¿Teatro?")

        assertThat(vm.observeComments("cap_2").first()).containsExactly(comment)
        assertThat(vm.addComment("cap_2", "me", "yo", "Vamos").isSuccess).isTrue()
        assertThat(vm.deleteComment("cap_2", "cm_2").isSuccess).isTrue()
        assertThat(vm.reportCurrentCaprice(CapriceReportReason.OTHER, "detalle").isSuccess).isTrue()

        assertThat(vm.deleteCurrentCaprice().isSuccess).isTrue()
        assertThat(vm.state.value.isCapriceDeleted).isTrue()

        vm.reset()
        testScheduler.runCurrent()
    }

    @Test
    fun `HomeFeedViewModel y ActivePollViewModel manejan fallos y dependencias opcionales nulas`() = runTest(testDispatcher) {
        val getCaprices = mockk<GetCapricesUseCase>(relaxed = true)
        val getFriends = mockk<GetFriendsCapricesUseCase>()
        val observeComments = mockk<ObserveCapriceCommentsUseCase>()
        val reportUseCase = mockk<ReportCapriceUseCase>()
        val caprice = Caprice(id = "cap_err", userId = "other", question = "¿Duda?", answer1 = "Sí", answer2 = "No")
        val item = CapriceFeedItem(caprice = caprice, author = UserProfile("other", "leo"))

        every {
            getFriends.observeProgressiveFeed("me", 5, 100, 200, any(), any(), any())
        } returns flowOf(ProgressiveFeedBatch(listOf(item), isFromCache = false, isComplete = true))
        every { reportUseCase.getCachedReportedCapriceIds("me") } returns setOf("cached_rep")
        coEvery { reportUseCase.getReportedCapriceIds("me") } returns setOf("cap_err")
        coEvery { observeComments.getLatest("cap_err") } returns Result.failure(RuntimeException("net"))
        coEvery {
            reportUseCase.execute("cap_err", "other", "me", CapriceReportReason.SPAM, "x")
        } returns Result.failure(IllegalStateException("denied"))

        val vmWithReport = HomeFeedViewModel(
            getCapricesUseCase = getCaprices,
            getFriendsCapricesUseCase = getFriends,
            currentUserIdProvider = { "me" },
            ioDispatcher = testDispatcher,
            observeCapriceCommentsUseCase = observeComments,
            reportCapriceUseCase = reportUseCase
        )
        vmWithReport.loadFriendsFeed()
        advanceUntilIdle()
        // Al sincronizar denuncias remotas poda cap_err del feed
        assertThat(vmWithReport.state.value.feedItems).isEmpty()

        vmWithReport.loadLatestCommentIfNeeded("cap_err")
        advanceUntilIdle()
        assertThat(vmWithReport.state.value.latestComments.containsKey("cap_err")).isFalse()
        assertThat(vmWithReport.reportCaprice(caprice, CapriceReportReason.SPAM, "x").isFailure).isTrue()

        val vmNoOptionals = HomeFeedViewModel(
            getCapricesUseCase = getCaprices,
            currentUserIdProvider = { "me" },
            ioDispatcher = testDispatcher
        )
        assertThat(vmNoOptionals.observeComments("cap_err").first()).isEmpty()
        assertThat(vmNoOptionals.addComment("cap_err", "other", "yo", "hola").isFailure).isTrue()
        assertThat(vmNoOptionals.deleteComment("cap_err", "c1").isFailure).isTrue()
        assertThat(vmNoOptionals.reportCaprice(caprice, CapriceReportReason.OTHER, "").isFailure).isTrue()

        val castVote = mockk<CastVoteUseCase>()
        val observeVotes = mockk<ObserveVotesUseCase>()
        val voteRepo = mockk<VoteRepository>()
        val deleteUseCase = mockk<DeleteCapriceUseCase>()
        val updateUseCase = mockk<UpdateCapriceUseCase>()
        coEvery { voteRepo.getUserVote("cap_err", "me") } returns Result.success(null)
        every { observeVotes.execute("cap_err") } returns flowOf(emptyList())
        coEvery { deleteUseCase.execute(caprice, "me") } returns Result.failure(IllegalStateException("del err"))
        coEvery { updateUseCase.execute(caprice, "me", "Plan", "Q", "A", "B", null) } returns Result.failure(IllegalArgumentException("upd err"))

        val pollVmNoOptionals = ActivePollViewModel(castVote, observeVotes, CalculateVerdictUseCase(), voteRepo)
        assertThat(pollVmNoOptionals.deleteCurrentCaprice().isFailure).isTrue()
        assertThat(pollVmNoOptionals.updateCurrentCaprice("Plan", "Q", "A", "B", null).isFailure).isTrue()
        assertThat(pollVmNoOptionals.reportCurrentCaprice(CapriceReportReason.OTHER, "").isFailure).isTrue()
        assertThat(pollVmNoOptionals.observeComments("cap_err").first()).isEmpty()
        assertThat(pollVmNoOptionals.addComment("cap_err", "other", "yo", "hola").isFailure).isTrue()
        assertThat(pollVmNoOptionals.deleteComment("cap_err", "c1").isFailure).isTrue()

        val pollVmFailing = ActivePollViewModel(
            castVote, observeVotes, CalculateVerdictUseCase(), voteRepo,
            deleteCapriceUseCase = deleteUseCase,
            updateCapriceUseCase = updateUseCase
        )
        pollVmFailing.initialize(caprice, "me")
        testScheduler.runCurrent()
        assertThat(pollVmFailing.updateCurrentCaprice("Plan", "Q", "A", "B", null).isFailure).isTrue()
        assertThat(pollVmFailing.state.value.errorMessage).isEqualTo("upd err")
        assertThat(pollVmFailing.deleteCurrentCaprice().isFailure).isTrue()
        assertThat(pollVmFailing.state.value.errorMessage).isEqualTo("del err")
        pollVmFailing.reset()
        testScheduler.runCurrent()
    }

    @Test
    fun `BoundedImageByteCache y SignInWithGoogleUseCase cubren LRU y rutas de perfil`() = runTest {
        val cache = BoundedImageByteCache(maxBytes = 10, maxEntryBytes = 6)
        cache.put("empty", byteArrayOf())
        cache.put("too_big", byteArrayOf(1, 2, 3, 4, 5, 6, 7))
        assertThat(cache.entryCount()).isEqualTo(0)

        cache.put("k1", byteArrayOf(1, 2, 3, 4))
        cache.put("k1", byteArrayOf(1, 2, 3, 4, 5))
        cache.put("k2", byteArrayOf(6, 7, 8, 9, 10))
        cache.put("k3", byteArrayOf(11, 12))
        assertThat(cache.get("k1")).isNull()
        assertThat(cache.currentSizeBytes()).isLessThanOrEqualTo(10)
        cache.clear()
        assertThat(cache.entryCount()).isEqualTo(0)

        val ctx = mockk<Context>(relaxed = true)
        val authRepo = mockk<AuthRepository>(relaxed = true)
        val profileRepo = mockk<UserProfileRepository>()
        val useCase = SignInWithGoogleUseCase(authRepo, profileRepo)
        val user = User(id = "u_g1", email = "ana.perez@example.com", name = "Ana")

        coEvery { authRepo.signInWithGoogle(ctx) } returns Result.success(user)
        coEvery { profileRepo.getUserById("u_g1") } returns Result.failure(RuntimeException("db err"))
        assertThat(useCase.execute(ctx).isFailure).isTrue()

        coEvery { profileRepo.getUserById("u_g1") } returns Result.success(UserProfile("u_g1", "ana"))
        assertThat(useCase.execute(ctx).isSuccess).isTrue()

        coEvery { profileRepo.getUserById("u_g1") } returns Result.success(null)
        coEvery { profileRepo.isUsernameAvailable(any()) } returns Result.success(true)
        coEvery { profileRepo.saveProfile(any()) } returns Result.success(Unit)
        assertThat(useCase.execute(ctx).isSuccess).isTrue()
    }

    @Test
    fun `ProfileViewModel gestiona actualizacion, borrado local, errores y cierre de sesion`() = runTest(testDispatcher) {
        val getCurrentUser = mockk<GetCurrentUserUseCase>()
        val profileRepo = mockk<UserProfileRepository>(relaxed = true)
        val getBlocked = mockk<GetBlockedUsersUseCase>()
        val unblockUser = mockk<UnblockUserUseCase>(relaxed = true)
        val signOutUseCase = mockk<SignOutUseCase>(relaxed = true)
        val deleteAccountUseCase = mockk<DeleteAccountUseCase>()
        val getCapricesUseCase = mockk<GetCapricesUseCase>()
        val getAcceptedFriends = mockk<GetAcceptedFriendsUseCase>()
        val updateBio = mockk<UpdateBioUseCase>()
        val updatePhoto = mockk<UpdateProfilePhotoUseCase>()
        val removeFriend = mockk<RemoveFriendUseCase>()
        val blockUser = mockk<BlockUserUseCase>()

        val caprice = Caprice(id = "p_1", userId = "me", question = "¿Original?", answer1 = "Sí", answer2 = "No", timestamp = 1_000L)
        every { getCurrentUser.execute() } returns User("me", "me@test.com", "Me")
        coEvery { profileRepo.getUserById("me") } returns Result.success(UserProfile("me", "adri"))
        coEvery { getCapricesUseCase.execute("me", any()) } returns Result.success(listOf(caprice))
        every { getAcceptedFriends.execute("me") } returns flowOf(emptyList())
        coEvery { getBlocked.execute("me") } returns Result.success(listOf(UserProfile("blk_1", "bloqueado")))
        coEvery { deleteAccountUseCase.execute("me", "adri") } returns Result.success(Unit)
        coEvery { updateBio.execute("me", "Nueva bio") } returns Result.success(Unit)
        coEvery { updateBio.execute("me", "bad") } returns Result.failure(IllegalArgumentException("bio err"))
        coEvery { updatePhoto.execute("me", "https://img.webp") } returns Result.success(Unit)
        coEvery { updatePhoto.execute("me", "bad") } returns Result.failure(IllegalArgumentException("photo err"))
        coEvery { unblockUser.execute("me", "blk_1") } returns Result.success(Unit)
        coEvery { unblockUser.execute("me", "blk_err") } returns Result.failure(RuntimeException("unblock err"))
        coEvery { removeFriend.execute("me", "fr_1") } returns Result.success(Unit)
        coEvery { removeFriend.execute("me", "fr_err") } returns Result.failure(RuntimeException("rm err"))
        coEvery { blockUser.execute("me", "fr_2") } returns Result.success(Unit)
        coEvery { blockUser.execute("me", "blk_fail") } returns Result.failure(RuntimeException("blk err"))
        coEvery { deleteAccountUseCase.execute("me", "fail") } returns Result.failure(RuntimeException("del acc err"))

        val vm = ProfileViewModel(
            getCurrentUserUseCase = getCurrentUser,
            userProfileRepository = profileRepo,
            getBlockedUsersUseCase = getBlocked,
            unblockUserUseCase = unblockUser,
            signOutUseCase = signOutUseCase,
            deleteAccountUseCase = deleteAccountUseCase,
            getCapricesUseCase = getCapricesUseCase,
            getAcceptedFriendsUseCase = getAcceptedFriends,
            updateBioUseCase = updateBio,
            removeFriendUseCase = removeFriend,
            blockUserUseCase = blockUser,
            updateProfilePhotoUseCase = updatePhoto
        )

        vm.loadProfile("me")
        advanceUntilIdle()
        assertThat(vm.state.value.caprices).hasSize(1)

        vm.updateBio("me", "Nueva bio")
        advanceUntilIdle()
        assertThat(vm.state.value.profile?.bio).isEqualTo("Nueva bio")
        vm.updateBio("me", "bad")
        advanceUntilIdle()
        assertThat(vm.state.value.bioErrorMessage).isEqualTo("bio err")

        vm.updateProfilePhoto("me", "https://img.webp")
        advanceUntilIdle()
        assertThat(vm.state.value.profile?.photoUrl).isEqualTo("https://img.webp")
        vm.updateProfilePhoto("me", "bad")
        advanceUntilIdle()
        assertThat(vm.state.value.photoErrorMessage).isEqualTo("photo err")

        vm.unblockUser("me", "blk_1")
        advanceUntilIdle()
        assertThat(vm.state.value.blockedUsers).isEmpty()
        vm.unblockUser("me", "blk_err")
        advanceUntilIdle()
        assertThat(vm.state.value.errorMessage).isEqualTo("unblock err")

        vm.removeFriend("me", "fr_1")
        advanceUntilIdle()
        vm.removeFriend("me", "fr_err")
        advanceUntilIdle()
        assertThat(vm.state.value.errorMessage).isEqualTo("rm err")

        vm.blockUser("me", "fr_2")
        advanceUntilIdle()
        vm.blockUser("me", "blk_fail")
        advanceUntilIdle()
        assertThat(vm.state.value.errorMessage).isEqualTo("blk err")

        vm.deleteAccount("me", "fail")
        advanceUntilIdle()
        assertThat(vm.state.value.errorMessage).isEqualTo("del acc err")

        vm.updateCapriceLocally(caprice.copy(question = "¿Cambiada?"))
        assertThat(vm.state.value.caprices.single().question).isEqualTo("¿Cambiada?")

        vm.markFinalDecision("p_1", 1, 5_000L)
        assertThat(vm.state.value.caprices.single().finalDecision).isEqualTo(1)

        vm.removeCapriceLocally("p_1")
        assertThat(vm.state.value.caprices).isEmpty()

        vm.clearBioError()
        vm.clearPhotoError()
        vm.clearError()

        vm.signOut()
        advanceUntilIdle()
        assertThat(vm.state.value.isSignedOut).isTrue()

        vm.deleteAccount("me", "adri")
        advanceUntilIdle()
        assertThat(vm.state.value.isSignedOut).isTrue()

        vm.reset()
        assertThat(vm.state.value.profile).isNull()
    }

    @Test
    fun `HomeFeedViewModel cubre fetchUserCaprices, medios, resultados cerrados, permiso y reset`() = runTest(testDispatcher) {
        val getCaprices = mockk<GetCapricesUseCase>()
        val pollResultUseCase = mockk<GetFeedPollResultUseCase>()
        val mediaRepo = mockk<CapriceMediaRepository>()
        val userRepo = mockk<UserProfileRepository>(relaxed = true)
        val caprice = Caprice(
            id = "cap_img",
            userId = "me",
            question = "¿Con foto?",
            answer1 = "Sí",
            answer2 = "No",
            hasImage = true,
            imageUrl = "",
            timestamp = 1_000L
        )
        val pollRes = FeedPollResult(
            option1Percentage = 67,
            option2Percentage = 33,
            winningOption = 1,
            totalVotes = 3,
            option1TotalVoters = 2,
            option2TotalVoters = 1,
            option1VoterAvatars = emptyList(),
            option2VoterAvatars = emptyList()
        )

        coEvery { getCaprices.execute("me", 5) } returns Result.success(listOf(caprice))
        coEvery { pollResultUseCase.execute("cap_img", any()) } returns Result.success(pollRes)
        coEvery { mediaRepo.getCapriceImageUrl("cap_img") } returns Result.success("https://img.webp")
        coEvery { userRepo.getCachedUserById("me") } returns null
        coEvery { userRepo.updateLocationCell("me", any()) } returns Result.success(Unit)

        val vm = HomeFeedViewModel(
            getCapricesUseCase = getCaprices,
            currentUserIdProvider = { "me" },
            ioDispatcher = testDispatcher,
            userProfileRepository = userRepo,
            getFeedPollResultUseCase = pollResultUseCase,
            capriceMediaRepository = mediaRepo
        )

        vm.fetchUserCaprices(5)
        advanceUntilIdle()
        assertThat(vm.state.value.latestCaprices).hasSize(1)

        val extra = caprice.copy(id = "cap_new")
        vm.onCapriceCreated(extra)
        assertThat(vm.state.value.latestCaprices.first().id).isEqualTo("cap_new")

        vm.markFinalDecision("cap_img", 1, 9_000L)
        assertThat(vm.state.value.latestCaprices.last().finalDecision).isEqualTo(1)

        vm.loadClosedPollResultIfNeeded("cap_img")
        vm.loadCapriceImageIfNeeded(caprice)
        advanceUntilIdle()
        assertThat(vm.state.value.closedPollResults["cap_img"]).isEqualTo(pollRes)
        assertThat(vm.state.value.capriceImages["cap_img"]).isEqualTo("https://img.webp")

        vm.selectHomeTab(HomeFeedTab.GENERAL)
        vm.markLocationPermissionAutoPrompted()
        vm.onNearbyFeedPermissionDenied()
        vm.onLocationCellResolved("v1_2608_3525")
        advanceUntilIdle()
        assertThat(vm.state.value.hasAutoPromptedLocation).isTrue()
        assertThat(vm.state.value.preparedLocationCell).isEqualTo("v1_2608_3525")

        coEvery { getCaprices.execute("me", 1) } returns Result.failure(RuntimeException("err"))
        vm.fetchUserCaprices(1)
        advanceUntilIdle()
        assertThat(vm.state.value.error).isEqualTo("err")

        vm.reset()
        assertThat(vm.state.value.latestCaprices).isEmpty()
    }

    @Test
    fun `CastVoteUseCase cubre validaciones, cambio de voto, bloqueos y amistad`() = runTest {
        val voteRepo = mockk<VoteRepository>()
        val friendshipRepo = mockk<FriendshipRepository>()
        val useCase = CastVoteUseCase(voteRepo, friendshipRepo)
        val openCaprice = Caprice(
            id = "v_1",
            userId = "author_1",
            question = "¿Voto?",
            answer1 = "Sí",
            answer2 = "No",
            timestamp = System.currentTimeMillis(),
            visibleToUserIds = listOf("voter_1")
        )

        assertThat(useCase.execute(openCaprice, "", 1).isFailure).isTrue()
        assertThat(useCase.execute(openCaprice, "author_1", 1).isFailure).isTrue()
        assertThat(useCase.execute(openCaprice, "stranger", 1).isFailure).isTrue()
        assertThat(useCase.execute(openCaprice.copy(timestamp = 1_000L), "voter_1", 1).isFailure).isTrue()
        assertThat(useCase.execute(openCaprice, "voter_1", 3).isFailure).isTrue()

        coEvery { voteRepo.getUserVote("v_1", "voter_1") } returns Result.failure(RuntimeException("net"))
        assertThat(useCase.execute(openCaprice, "voter_1", 1, allowChange = true).isFailure).isTrue()

        val prev = Vote("v_1", "voter_1", 1, System.currentTimeMillis())
        coEvery { voteRepo.getUserVote("v_1", "voter_1") } returns Result.success(prev)
        assertThat(useCase.execute(openCaprice, "voter_1", 2, allowChange = false).isFailure).isTrue()
        assertThat(useCase.execute(openCaprice, "voter_1", 1, allowChange = true).isSuccess).isTrue()

        coEvery { voteRepo.getUserVote("v_1", "voter_1") } returns Result.success(null)
        coEvery { friendshipRepo.isBlocked("author_1", "voter_1") } returns Result.failure(RuntimeException("blk err"))
        assertThat(useCase.execute(openCaprice, "voter_1", 1).isFailure).isTrue()

        coEvery { friendshipRepo.isBlocked("author_1", "voter_1") } returns Result.success(true)
        assertThat(useCase.execute(openCaprice, "voter_1", 1).isFailure).isTrue()

        coEvery { friendshipRepo.isBlocked("author_1", "voter_1") } returns Result.success(false)
        every { friendshipRepo.getFriendships("voter_1") } returns flowOf(emptyList())
        assertThat(useCase.execute(openCaprice, "voter_1", 1).isFailure).isTrue()
    }

    @Test
    fun `HomeFeedViewModel cubre errores de carga inicial, paginacion y permisos de General`() = runTest(testDispatcher) {
        mockkStatic(Log::class)
        every { Log.e(any(), any(), any()) } returns 0
        every { Log.e(any(), any()) } returns 0
        try {
            val getCaprices = mockk<GetCapricesUseCase>(relaxed = true)
        val getFriends = mockk<GetFriendsCapricesUseCase>()
        val getNearby = mockk<GetNearbyCapricesUseCase>()
        val locRepo = mockk<DeviceLocationRepository>()

        every {
            getFriends.observeProgressiveFeed("me", 5, 100, 200, any(), any(), any())
        } returns flow { throw RuntimeException("friends err") }

        var hasPerm = false
        every { locRepo.hasLocationPermission() } answers { hasPerm }

        val vm = HomeFeedViewModel(
            getCapricesUseCase = getCaprices,
            getFriendsCapricesUseCase = getFriends,
            getNearbyCapricesUseCase = getNearby,
            locationRepository = locRepo,
            currentUserIdProvider = { "me" },
            ioDispatcher = testDispatcher
        )

        vm.loadFriendsFeed()
        advanceUntilIdle()
        assertThat(vm.state.value.feedError).isEqualTo("friends err")

        // Sin permiso en General
        vm.loadNearbyFeed()
        advanceUntilIdle()
        assertThat(vm.state.value.nearbyNeedsLocationPermission).isTrue()

        // Con permiso pero excepciones en General
        hasPerm = true
        every { getNearby.observeProgressiveFeed("me", any(), 5, 10) } returns flow {
            throw DeviceLocationException.PermissionDenied()
        }
        vm.loadNearbyFeed(isManualRefresh = true)
        advanceUntilIdle()
        assertThat(vm.state.value.nearbyNeedsLocationPermission).isTrue()

        every { getNearby.observeProgressiveFeed("me", any(), 5, 10) } returns flow {
            throw DeviceLocationException.LocationServicesDisabled()
        }
        vm.loadNearbyFeed(isManualRefresh = true)
        advanceUntilIdle()
        assertThat(vm.state.value.nearbyNeedsLocationServices).isTrue()

        every { getNearby.observeProgressiveFeed("me", any(), 5, 10) } returns flow {
            throw RuntimeException("nearby err")
        }
        vm.loadNearbyFeed(isManualRefresh = true)
        advanceUntilIdle()
        assertThat(vm.state.value.nearbyFeedError).isEqualTo("nearby err")

        // Error en paginación remota (loadMoreFriendsFeed / loadMoreNearbyFeed)
        val sample = CapriceFeedItem(
            caprice = Caprice(id = "c1", userId = "u1", question = "¿Q?", answer1 = "Sí", answer2 = "No"),
            author = UserProfile("u1", "ana")
        )
        every {
            getFriends.observeProgressiveFeed("me", 5, 100, 200, any(), any(), any())
        } returns flowOf(ProgressiveFeedBatch(listOf(sample), isFromCache = false, isComplete = true, totalAvailableCount = 1, hasMoreRemote = true))
        every { getFriends.observeNextPage("me", 1, 5, 10) } returns flow { throw RuntimeException("more friends err") }

        every { getNearby.observeProgressiveFeed("me", any(), 5, 10) } returns flowOf(
            ProgressiveFeedBatch(listOf(sample), isFromCache = false, isComplete = true, totalAvailableCount = 1, hasMoreRemote = true)
        )
        every { getNearby.observeNextPage("me", 1, 5, 10) } returns flow { throw RuntimeException("more nearby err") }

        vm.loadFriendsFeed(isManualRefresh = true)
        vm.loadNearbyFeed(isManualRefresh = true)
        advanceUntilIdle()

        vm.loadMoreFriendsFeed()
        vm.loadMoreNearbyFeed()
        advanceUntilIdle()
        assertThat(vm.state.value.feedError).isEqualTo("more friends err")
        assertThat(vm.state.value.nearbyFeedError).isEqualTo("more nearby err")

        // ActivePollViewModel confirmFinalDecision (éxito y fallo) + re-initialize con ubicación
        val castVote = mockk<CastVoteUseCase>()
        val observeVotes = mockk<ObserveVotesUseCase>()
        val voteRepo = mockk<VoteRepository>()
        val finalDecisionUseCase = mockk<UpdateFinalDecisionUseCase>()
        val placeNameUseCase = mockk<GetApproximatePlaceNameUseCase>()
        val closedCaprice = Caprice(id = "f_1", userId = "me", question = "¿Q?", answer1 = "Sí", answer2 = "No", timestamp = 1_000L)
        coEvery { voteRepo.getUserVote("f_1", "me") } returns Result.success(null)
        every { observeVotes.execute("f_1") } returns flowOf(emptyList())
        coEvery { finalDecisionUseCase.execute(closedCaprice, "me", 1) } returns Result.success(closedCaprice.copy(finalDecision = 1, finalDecisionAt = 9_000L))
        coEvery { finalDecisionUseCase.execute(closedCaprice.copy(finalDecision = 1, finalDecisionAt = 9_000L), "me", 2) } returns Result.failure(RuntimeException("decision err"))
        coEvery { placeNameUseCase.execute("v1_2608_3525") } returns "Madrid"

        val pollVm = ActivePollViewModel(
            castVoteUseCase = castVote,
            observeVotesUseCase = observeVotes,
            calculateVerdictUseCase = CalculateVerdictUseCase(),
            voteRepository = voteRepo,
            updateFinalDecisionUseCase = finalDecisionUseCase,
            getApproximatePlaceNameUseCase = placeNameUseCase
        )
        pollVm.initialize(closedCaprice, "me")
        testScheduler.runCurrent()

        var callbackCalled = false
        pollVm.confirmFinalDecision(1) { callbackCalled = true }
        advanceUntilIdle()
        assertThat(callbackCalled).isTrue()
        assertThat(pollVm.state.value.caprice?.finalDecision).isEqualTo(1)

        // Re-initialize sobre la misma encuesta abierta/cerrada con datos de ubicación y sin pisar finalDecision
        pollVm.initialize(
            caprice = closedCaprice.copy(finalDecision = null, finalDecisionAt = null),
            currentUserId = "me",
            authorUsername = "yo",
            approximateDistanceMeters = 1_200.0,
            authorLocationCell = "v1_2608_3525"
        )
        advanceUntilIdle()
        assertThat(pollVm.state.value.caprice?.finalDecision).isEqualTo(1)
        assertThat(pollVm.state.value.approximatePlaceName).isEqualTo("Madrid")

        pollVm.confirmFinalDecision(2)
        advanceUntilIdle()
        assertThat(pollVm.state.value.errorMessage).isEqualTo("decision err")
        pollVm.reset()
        testScheduler.runCurrent()
        } finally {
            unmockkStatic(Log::class)
        }
    }

    @Test
    fun `GetNearbyCapricesUseCase observeNextPage avanza cursor remoto y maneja snapshot vacio`() = runTest(testDispatcher) {
        val locRepo = mockk<DeviceLocationRepository>()
        val nearbyRepo = mockk<CursorPagedNearbyCapriceRepository>()
        val userRepo = mockk<UserProfileRepository>()
        val friendshipRepo = mockk<FriendshipRepository>()
        val madrid = ApproximateLocation(40.4168, -3.7038)
        val cell = NearbyCellGrid.cellId(madrid)
        val c1 = Caprice(id = "n1", userId = "u1", question = "¿Uno?", answer1 = "Sí", answer2 = "No", nearbyCell = cell, timestamp = 2_000L)
        val c2 = Caprice(id = "n2", userId = "u2", question = "¿Dos?", answer1 = "Sí", answer2 = "No", nearbyCell = cell, timestamp = 1_000L)

        every { locRepo.hasLocationPermission() } returns true
        coEvery { locRepo.currentApproximateLocation() } returns Result.success(madrid)
        every { friendshipRepo.getFriendships("me") } returns flowOf(emptyList())
        coEvery { friendshipRepo.getBlockedUserIds("me") } returns Result.success(emptyList())
        coEvery { friendshipRepo.isBlocked("me", any()) } returns Result.success(false)
        coEvery { userRepo.getUserById("u1") } returns Result.success(UserProfile("u1", "ana"))
        coEvery { userRepo.getUserById("u2") } returns Result.success(UserProfile("u2", "leo"))

        every { nearbyRepo.streamFirstDiscoverableCapricePage(5, 10, false, any()) } returns flowOf(
            NearbyCapriceBatch(listOf(c1), isFromCache = false, isComplete = true, nextPageToken = "tok_2")
        )
        coEvery { nearbyRepo.loadNextDiscoverableCapricePage("tok_2", 10) } returns Result.success(
            NearbyCapriceBatch(listOf(c2), isFromCache = false, isComplete = true, nextPageToken = null)
        )

        val useCase = GetNearbyCapricesUseCase(locRepo, nearbyRepo, userRepo, friendshipRepo, ioDispatcher = testDispatcher)

        // Sin snapshot previo devuelve vacío completo
        val emptyNext = useCase.observeNextPage("me", 0, 5, 10).first()
        assertThat(emptyNext.items).isEmpty()
        assertThat(emptyNext.isComplete).isTrue()

        // Carga página 1 y luego página 2 por cursor
        val p1 = useCase.observeProgressiveFeed("me", includeCache = false, initialBatchSize = 5, pageSize = 10).first()
        assertThat(p1.items.map { it.caprice.id }).containsExactly("n1")

        val p2 = useCase.observeNextPage("me", currentLoadedCount = 1, initialBatchSize = 5, pageSize = 10).first()
        assertThat(p2.items.map { it.caprice.id }).containsExactly("n1", "n2")
        assertThat(p2.hasMoreRemote).isFalse()
    }

    @Test
    fun `GetFriendsCapricesUseCase usa BatchCapriceRepository y maneja observeNextPage agotado`() = runTest(testDispatcher) {
        val acceptedUseCase = mockk<GetAcceptedFriendsUseCase>()
        val friendshipRepo = mockk<FriendshipRepository>()
        val userRepo = mockk<UserProfileRepository>()
        val locRepo = mockk<DeviceLocationRepository>()
        val batchCapriceRepo = mockk<CombinedCapriceRepo>()

        val cOk = Caprice(id = "bf_1", userId = "f1", question = "¿Ok?", answer1 = "Sí", answer2 = "No", timestamp = 2_000L)
        val cBlk = Caprice(id = "bf_2", userId = "f2", question = "¿Blk?", answer1 = "Sí", answer2 = "No", timestamp = 3_000L)

        every { locRepo.hasLocationPermission() } returns false
        every { friendshipRepo.getFriendships("me") } returns flowOf(
            listOf(
                Friendship("fr1", listOf("me", "f1"), "me", FriendshipStatus.ACCEPTED),
                Friendship("fr2", listOf("me", "f2"), "me", FriendshipStatus.ACCEPTED)
            )
        )
        coEvery { friendshipRepo.getBlockedUserIds("me") } returns Result.success(emptyList())
        coEvery { friendshipRepo.isBlocked("me", "f1") } returns Result.success(false)
        coEvery { friendshipRepo.isBlocked("me", "f2") } returns Result.success(true)
        coEvery { userRepo.getUserById("f1") } returns Result.success(UserProfile("f1", "ana"))
        coEvery { batchCapriceRepo.getCapricesForUsers(any(), any()) } returns Result.success(listOf(cOk, cBlk))

        val useCase = GetFriendsCapricesUseCase(
            getAcceptedFriendsUseCase = acceptedUseCase,
            capriceRepository = batchCapriceRepo,
            defaultDispatcher = testDispatcher,
            friendshipRepository = friendshipRepo,
            userProfileRepository = userRepo,
            locationRepository = locRepo
        )

        val emptyNext = useCase.observeNextPage("me", 0, 5, 10).first()
        assertThat(emptyNext.items).isEmpty()
        assertThat(useCase.observeProgressiveFeed("").first().items).isEmpty()

        val execRes = useCase.execute("me")
        assertThat(execRes.isSuccess).isTrue()

        every { locRepo.hasLocationPermission() } returns true
        coEvery { locRepo.currentApproximateLocation() } throws RuntimeException("gps err")
        val batch = useCase.observeProgressiveFeed("me", initialBatchSize = 5, perFriendLimit = 100, totalLimit = 200, includeCache = false).last()
        assertThat(batch.items.map { it.caprice.id }).containsExactly("bf_1")

        val exhaustedNext = useCase.observeNextPage("me", currentLoadedCount = 1, initialBatchSize = 5, pageSize = 10).first()
        assertThat(exhaustedNext.items.map { it.caprice.id }).containsExactly("bf_1")
        assertThat(exhaustedNext.isComplete).isTrue()

        // FriendshipViewModel clearSearchState / clearRequestSentSuccess / clearError / clearDirectRequestError
        val blockUseCase = mockk<BlockUserUseCase>()
        val removeUseCase = mockk<RemoveFriendUseCase>()
        val respondUseCase = mockk<RespondToFriendRequestUseCase>()
        val incomingUseCase = mockk<GetIncomingFriendRequestsUseCase>()
        val acceptedUseCaseFvm = mockk<GetAcceptedFriendsUseCase>()
        val fvmUserRepo = mockk<UserProfileRepository>()
        coEvery { fvmUserRepo.getUserById("me") } returns Result.success(UserProfile("me", "adri"))
        coEvery { fvmUserRepo.getUserById("f_ok") } returns Result.success(UserProfile("f_ok", "ana"))
        every { incomingUseCase.execute("me") } returns flowOf(emptyList())
        every { acceptedUseCaseFvm.execute("me") } returns flowOf(listOf(UserProfile("f_ok", "ana")))
        coEvery { blockUseCase.execute("me", "u_err") } returns Result.failure(RuntimeException("fvm blk err"))
        coEvery { blockUseCase.execute("me", "f_ok") } returns Result.success(Unit)
        coEvery { removeUseCase.execute("me", "f_ok") } returns Result.success(Unit)
        coEvery { removeUseCase.execute("me", "f_err") } returns Result.failure(RuntimeException("fvm rm err"))
        coEvery { respondUseCase.execute(any(), any()) } returns Result.success(Unit)
        val fvm = FriendshipViewModel(
            searchUserByUsernameUseCase = mockk(relaxed = true),
            sendFriendRequestUseCase = mockk(relaxed = true),
            getIncomingFriendRequestsUseCase = incomingUseCase,
            respondToFriendRequestUseCase = respondUseCase,
            getAcceptedFriendsUseCase = acceptedUseCaseFvm,
            removeFriendUseCase = removeUseCase,
            blockUserUseCase = blockUseCase,
            userProfileRepository = fvmUserRepo
        )
        fvm.listenToIncomingRequests("me")
        advanceUntilIdle()
        fvm.refreshProfiles("me")
        advanceUntilIdle()
        fvm.clearSearchState()
        fvm.clearRequestSentSuccess()
        fvm.clearError()
        fvm.clearDirectRequestError("u1")
        fvm.clearDirectRequestError(null)
        fvm.acceptRequest("fr_1")
        fvm.declineRequest("fr_2")
        fvm.removeFriend("me", "f_ok")
        advanceUntilIdle()
        fvm.removeFriend("me", "f_err")
        advanceUntilIdle()
        fvm.blockUser("me", "f_ok")
        advanceUntilIdle()
        fvm.blockUser("me", "u_err")
        advanceUntilIdle()
        assertThat(fvm.state.value.errorMessage).isEqualTo("fvm blk err")
        assertThat(fvm.state.value.friends).isEmpty()
    }
}
