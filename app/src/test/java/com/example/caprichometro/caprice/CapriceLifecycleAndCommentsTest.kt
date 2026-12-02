package com.example.caprichometro.caprice

import com.example.caprichometro.application.usecase.caprice.DeleteCapriceUseCase
import com.example.caprichometro.application.usecase.caprice.ReportCapriceUseCase
import com.example.caprichometro.application.usecase.caprice.UpdateCapriceUseCase
import com.example.caprichometro.application.usecase.comment.AddCapriceCommentUseCase
import com.example.caprichometro.application.usecase.comment.DeleteCapriceCommentUseCase
import com.example.caprichometro.application.usecase.comment.ObserveOwnCapriceCommentNotificationsUseCase
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceCategory
import com.example.caprichometro.domain.model.CapriceComment
import com.example.caprichometro.domain.model.CapriceReportReason
import com.example.caprichometro.domain.model.PollTiming
import com.example.caprichometro.domain.model.Vote
import com.example.caprichometro.domain.repository.CapriceCommentRepository
import com.example.caprichometro.domain.repository.CapriceReportRepository
import com.example.caprichometro.domain.repository.CapriceRepository
import com.example.caprichometro.domain.repository.VoteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriceLifecycleAndCommentsTest {

    private class FakeCapriceRepository : CapriceRepository {
        val updated = mutableListOf<Caprice>()
        val deleted = mutableListOf<Pair<String, String>>()

        override suspend fun save(caprice: Caprice) = Result.success(caprice.id)
        override suspend fun getCaprices(userId: String, limit: Int) = Result.success(emptyList<Caprice>())
        override suspend fun updateCaprice(caprice: Caprice): Result<Unit> {
            updated.add(caprice)
            return Result.success(Unit)
        }
        override suspend fun deleteCaprice(capriceId: String, ownerUserId: String): Result<Unit> {
            deleted.add(capriceId to ownerUserId)
            return Result.success(Unit)
        }
    }

    private class FakeVoteRepository(var votes: List<Vote> = emptyList()) : VoteRepository {
        override suspend fun castVote(vote: Vote) = Result.success(Unit)
        override fun observeVotes(capriceId: String): Flow<List<Vote>> = flowOf(votes)
        override suspend fun getUserVote(capriceId: String, voterId: String) = Result.success<Vote?>(null)
        override suspend fun getVotes(capriceId: String) = Result.success(votes)
    }

    private class FakeCommentRepository : CapriceCommentRepository {
        val added = mutableListOf<CapriceComment>()
        val deleted = mutableListOf<Pair<String, String>>()
        var ownedComments: List<CapriceComment> = emptyList()

        override fun observeComments(capriceId: String): Flow<List<CapriceComment>> = flowOf(added.filter { it.capriceId == capriceId })
        override suspend fun getLatestComment(capriceId: String) = Result.success(added.lastOrNull { it.capriceId == capriceId })
        override suspend fun addComment(capriceId: String, capriceOwnerUserId: String, userId: String, username: String, text: String): Result<CapriceComment> {
            val comment = CapriceComment("c_${added.size + 1}", capriceId, userId, capriceOwnerUserId, username, text, 1_000L)
            added.add(comment)
            return Result.success(comment)
        }
        override suspend fun deleteComment(capriceId: String, commentId: String): Result<Unit> {
            deleted.add(capriceId to commentId)
            return Result.success(Unit)
        }
        override fun observeOwnedCapriceComments(ownerUserId: String, sinceTimestampMillis: Long): Flow<CapriceComment> =
            kotlinx.coroutines.flow.flow {
                ownedComments.forEach { emit(it) }
            }
    }

    private class FakeReportRepository : CapriceReportRepository {
        val reported = mutableSetOf<String>()
        override suspend fun reportCaprice(capriceId: String, capriceOwnerUserId: String, reporterId: String, reason: CapriceReportReason, details: String): Result<Unit> {
            reported.add(capriceId)
            return Result.success(Unit)
        }
        override suspend fun getReportedCapriceIds(reporterId: String) = Result.success(reported.toSet())
        override fun getCachedReportedCapriceIds(reporterId: String) = reported.toSet()
        override fun clearLocalCache(reporterId: String?) { reported.clear() }
    }

    @Test
    fun `CapriceCategory maps all 7 categories and legacy aliases`() {
        assertEquals(CapriceCategory.COMPRA, CapriceCategory.fromRawType("Compras"))
        assertEquals(CapriceCategory.PLAN, CapriceCategory.fromRawType("Plan"))
        assertEquals(CapriceCategory.ROPA, CapriceCategory.fromRawType("Ropa"))
        assertEquals(CapriceCategory.TECNOLOGIA, CapriceCategory.fromRawType("tecnologia"))
        assertEquals(CapriceCategory.COMIDA, CapriceCategory.fromRawType("Comida"))
        assertEquals(CapriceCategory.VIAJES, CapriceCategory.fromRawType("Viajes"))
        assertEquals(CapriceCategory.OTRO, CapriceCategory.fromRawType("Otros"))
        assertEquals(CapriceCategory.OTRO, CapriceCategory.fromRawType(""))
    }

    @Test
    fun `DeleteCapriceUseCase allows author when active or expired and blocks non-author`() = runTest {
        val repo = FakeCapriceRepository()
        val useCase = DeleteCapriceUseCase(repo)
        val active = Caprice(id = "cap1", userId = "u1", question = "¿Compro?", answer1 = "Sí", answer2 = "No", timestamp = 1_000L)
        val expired = Caprice(id = "cap2", userId = "u1", question = "¿Plan?", answer1 = "Sí", answer2 = "No", timestamp = 100L)

        assertTrue(useCase.execute(active, "u2").isFailure)
        assertTrue(useCase.execute(active, "u1").isSuccess)
        assertTrue(useCase.execute(expired, "u1").isSuccess)
        assertEquals(listOf("cap1" to "u1", "cap2" to "u1"), repo.deleted)
    }

    @Test
    fun `UpdateCapriceUseCase enforces author, open poll, zero votes, and validation`() = runTest {
        val repo = FakeCapriceRepository()
        val voteRepo = FakeVoteRepository()
        var now = 10_000L
        val useCase = UpdateCapriceUseCase(repo, voteRepo) { now }
        val original = Caprice(
            id = "cap1",
            userId = "u1",
            type = "Compra",
            question = "¿Me compro esto?",
            answer1 = "Sí",
            answer2 = "No",
            timestamp = 5_000L
        )

        assertTrue(useCase.execute(original, "u2", "Ropa", "¿Chaqueta?", "Sí", "No", null).isFailure)

        voteRepo.votes = listOf(Vote(capriceId = "cap1", option = 1, voterId = "u2", timestamp = 6_000L))
        assertTrue(useCase.execute(original, "u1", "Ropa", "¿Chaqueta?", "Sí", "No", null).isFailure)

        voteRepo.votes = emptyList()
        now = 5_000L + PollTiming.POLL_DURATION_MILLIS + 1L
        assertTrue(useCase.execute(original, "u1", "Ropa", "¿Chaqueta?", "Sí", "No", null).isFailure)

        now = 10_000L
        assertTrue(useCase.execute(original, "u1", "Ropa", "¿Chaqueta?", "Igual", "igual", null).isFailure)

        val ok = useCase.execute(original, "u1", "Ropa", "¿Chaqueta nueva?", "Sí, dale", "No, pasa", 49.9)
        assertTrue(ok.isSuccess)
        assertEquals("Ropa", ok.getOrNull()?.type)
        assertEquals(1, repo.updated.size)
    }

    @Test
    fun `ReportCapriceUseCase blocks self-report and persists non-author report`() = runTest {
        val repo = FakeReportRepository()
        val useCase = ReportCapriceUseCase(repo)
        val caprice = Caprice(id = "cap1", userId = "u1", question = "¿Duda?")

        assertTrue(useCase.execute(caprice.id, caprice.userId, "u1", CapriceReportReason.SPAM).isFailure)
        assertTrue(useCase.execute(caprice.id, caprice.userId, "u2", CapriceReportReason.OFFENSIVE, "detalle").isSuccess)
        assertTrue("cap1" in useCase.getCachedReportedCapriceIds("u2"))
    }

    @Test
    fun `Comment use cases validate length and emit notifications only for new friend comments`() = runTest {
        val repo = FakeCommentRepository()
        val addUseCase = AddCapriceCommentUseCase(repo)
        val deleteUseCase = DeleteCapriceCommentUseCase(repo)
        val notifUseCase = ObserveOwnCapriceCommentNotificationsUseCase(repo)

        assertTrue(addUseCase.execute("cap1", "u2", "u1", "ana", "   ").isFailure)
        assertTrue(addUseCase.execute("cap1", "u2", "u1", "ana", "a".repeat(201)).isFailure)
        assertTrue(addUseCase.execute("cap1", "u2", "u1", "ana", "Buena idea").isSuccess)
        assertTrue(deleteUseCase.execute("cap1", "c_1").isSuccess)
        assertEquals(listOf("cap1" to "c_1"), repo.deleted)

        repo.ownedComments = listOf(
            CapriceComment("c_self", "cap1", "u1", "u1", "yo", "Mío", 2L),
            CapriceComment("c_new", "cap1", "u2", "u1", "ana", "Nuevo!", 3L)
        )
        val emitted = notifUseCase.observeNewComments("u1", 0L).toList()
        assertEquals(listOf("c_new"), emitted.map { it.id })
    }
}
