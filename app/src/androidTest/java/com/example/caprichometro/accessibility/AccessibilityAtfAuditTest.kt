package com.example.caprichometro.accessibility

import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import com.example.caprichometro.application.usecase.caprice.SaveCapriceUseCase
import com.example.caprichometro.application.usecase.voting.CalculateVerdictUseCase
import com.example.caprichometro.application.usecase.voting.CastVoteUseCase
import com.example.caprichometro.application.usecase.voting.ObserveVotesUseCase
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceFeedItem
import com.example.caprichometro.domain.model.UserProfile
import com.example.caprichometro.domain.model.Vote
import com.example.caprichometro.domain.repository.CapriceRepository
import com.example.caprichometro.domain.repository.VoteRepository
import com.example.caprichometro.infrastructure.ui.caprice.CapriceScreen
import com.example.caprichometro.infrastructure.ui.caprice.CreateCapriceViewModel
import com.example.caprichometro.infrastructure.ui.components.CapriceReportModal
import com.example.caprichometro.infrastructure.ui.components.EditCapriceSheet
import com.example.caprichometro.infrastructure.ui.home.FeedItemsList
import com.example.caprichometro.infrastructure.ui.profile.ProfileMemoriesTab
import com.example.caprichometro.infrastructure.ui.profile.ProfileStatsTab
import com.example.caprichometro.infrastructure.ui.theme.CaprichometroTheme
import com.example.caprichometro.infrastructure.ui.voting.ActivePollScreen
import com.example.caprichometro.infrastructure.ui.voting.ActivePollViewModel
import com.example.caprichometro.infrastructure.ui.voting.ResultScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Auditoría automatizada de accesibilidad con Google Accessibility Test Framework (ATF)
 * recorriendo todas las secciones principales de Caprichómetro.
 */
class AccessibilityAtfAuditTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class FakeCapriceRepo : CapriceRepository {
        override suspend fun save(caprice: Caprice) = Result.success("cap_atf_1")
        override suspend fun getCaprices(userId: String, limit: Int) = Result.success(emptyList<Caprice>())
    }

    private class FakeVoteRepo(private val votes: List<Vote> = emptyList()) : VoteRepository {
        override suspend fun castVote(vote: Vote) = Result.success(Unit)
        override fun observeVotes(capriceId: String): Flow<List<Vote>> = flowOf(votes)
        override suspend fun getVotes(capriceId: String) = Result.success(votes)
        override suspend fun getUserVote(capriceId: String, voterId: String) = Result.success<Vote?>(null)
    }

    @Before
    fun setUp() {
        composeTestRule.enableAccessibilityChecks()
    }

    @Test
    fun atf_homeFeedList_passesAccessibilityChecks() {
        val now = System.currentTimeMillis()
        val item = CapriceFeedItem(
            caprice = Caprice(
                id = "c1",
                userId = "u2",
                type = "Compra",
                question = "¿Me compro estas zapatillas?",
                answer1 = "Sí",
                answer2 = "No",
                price = 79.0,
                timestamp = now - 60_000L
            ),
            author = UserProfile(uid = "u2", username = "lucia"),
            approximateDistanceMeters = 1_200.0
        )

        composeTestRule.setContent {
            CaprichometroTheme(darkTheme = true, dynamicColor = false) {
                FeedItemsList(
                    items = listOf(item),
                    hasMore = false,
                    isBackgroundSyncing = false,
                    showDistantSection = false,
                    onLoadMore = {},
                    nowMillis = now,
                    onSelectFeedItem = {},
                    onNavigateToUserProfile = {},
                    onOpenNonFriendProfile = {},
                    onImageClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun atf_createCapriceScreen_passesAccessibilityChecks() {
        val vm = CreateCapriceViewModel(
            saveCapriceUseCase = SaveCapriceUseCase(FakeCapriceRepo()),
            currentUserIdProvider = { "u1" }
        )
        composeTestRule.setContent {
            CaprichometroTheme(darkTheme = true, dynamicColor = false) {
                CapriceScreen(
                    viewModel = vm,
                    friends = listOf(UserProfile(uid = "u2", username = "ana")),
                    onCapriceCreated = {},
                    onNavigateToActivePoll = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun atf_activePollScreen_passesAccessibilityChecks() {
        val now = System.currentTimeMillis()
        val caprice = Caprice(
            id = "c_active",
            userId = "u2",
            type = "Plan",
            question = "¿Vamos al cine hoy?",
            answer1 = "Sí",
            answer2 = "Mejor otro día",
            timestamp = now - 30_000L
        )
        val voteRepo = FakeVoteRepo()
        val vm = ActivePollViewModel(
            castVoteUseCase = CastVoteUseCase(voteRepo),
            observeVotesUseCase = ObserveVotesUseCase(voteRepo),
            calculateVerdictUseCase = CalculateVerdictUseCase(),
            voteRepository = voteRepo
        )
        composeTestRule.setContent {
            CaprichometroTheme(darkTheme = true, dynamicColor = false) {
                ActivePollScreen(
                    caprice = caprice,
                    authorUsername = "lucia",
                    viewModel = vm,
                    currentUserId = "u1"
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun atf_resultScreen_passesAccessibilityChecks() {
        val caprice = Caprice(
            id = "c_closed",
            userId = "u1",
            type = "Compra",
            question = "¿Compro la mochila?",
            answer1 = "Sí",
            answer2 = "No",
            timestamp = System.currentTimeMillis() - 600_000L,
            finalDecision = 1,
            finalDecisionAt = System.currentTimeMillis() - 10_000L
        )
        val voteRepo = FakeVoteRepo(listOf(Vote(capriceId = "c_closed", option = 1, voterId = "u2", timestamp = 1L)))
        val vm = ActivePollViewModel(
            castVoteUseCase = CastVoteUseCase(voteRepo),
            observeVotesUseCase = ObserveVotesUseCase(voteRepo),
            calculateVerdictUseCase = CalculateVerdictUseCase(),
            voteRepository = voteRepo
        )
        composeTestRule.setContent {
            CaprichometroTheme(darkTheme = true, dynamicColor = false) {
                ResultScreen(
                    caprice = caprice,
                    viewModel = vm,
                    currentUserId = "u1",
                    authorUsername = "adri",
                    onGoHome = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun atf_profileStatsAndMemories_passesAccessibilityChecks() {
        val caprices = listOf(
            Caprice(id = "p1", userId = "u1", type = "Compra", question = "¿Zapas?", answer1 = "Sí", answer2 = "No", timestamp = 1L, finalDecision = 1),
            Caprice(id = "p2", userId = "u1", type = "Tecnología", question = "¿Móvil?", answer1 = "Sí", answer2 = "No", timestamp = 2L)
        )
        composeTestRule.setContent {
            CaprichometroTheme(darkTheme = true, dynamicColor = false) {
                androidx.compose.foundation.layout.Column {
                    ProfileStatsTab(
                        hiceCasoPercent = 100,
                        totalResueltas = 1,
                        totalDudas = 2,
                        comprasCount = 1,
                        planesCount = 0,
                        ropaCount = 0,
                        otrosCount = 1,
                        caprices = caprices,
                        isOwnProfile = true
                    )
                    ProfileMemoriesTab(
                        isOwnProfile = true,
                        caprices = caprices,
                        verdicts = mapOf("p1" to true),
                        decidedTieIds = emptySet(),
                        voteCounts = mapOf("p1" to 2),
                        onSelectCaprice = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun atf_editCapriceSheet_passesAccessibilityChecks() {
        val caprice = Caprice(
            id = "c_edit",
            userId = "u1",
            type = "Ropa",
            question = "¿Chaqueta?",
            answer1 = "Sí",
            answer2 = "No",
            timestamp = System.currentTimeMillis()
        )
        composeTestRule.setContent {
            CaprichometroTheme(darkTheme = true, dynamicColor = false) {
                EditCapriceSheet(
                    caprice = caprice,
                    isSaving = false,
                    errorMessage = null,
                    onDismiss = {},
                    onSave = { _, _, _, _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun atf_reportCapriceModal_passesAccessibilityChecks() {
        composeTestRule.setContent {
            CaprichometroTheme(darkTheme = true, dynamicColor = false) {
                CapriceReportModal(
                    isSubmitting = false,
                    errorMessage = null,
                    onDismiss = {},
                    onSubmit = { _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().tryPerformAccessibilityChecks()
    }
}
