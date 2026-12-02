package com.example.caprichometro.caprice

import com.example.caprichometro.application.usecase.caprice.ReportCapriceUseCase
import com.example.caprichometro.application.usecase.comment.AddCapriceCommentUseCase
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceComment
import com.example.caprichometro.domain.model.CapriceFeedItem
import com.example.caprichometro.domain.model.CapriceReportReason
import com.example.caprichometro.domain.model.UserProfile
import com.example.caprichometro.domain.model.splitByDistanceRadius
import com.example.caprichometro.domain.repository.CapriceCommentRepository
import com.example.caprichometro.domain.repository.CapriceReportRepository
import com.example.caprichometro.infrastructure.ui.profile.ProfileCategory
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class CapriceStressAndScalabilityTest {

    @Test
    fun `stress 2000 caprices feed distance split and category aggregation under 500ms`() {
        val items = (1..2000).map { idx ->
            val types = listOf("Compra", "Plan", "Ropa", "Tecnología", "Comida", "Viajes", "Otro")
            val caprice = Caprice(
                id = "cap_$idx",
                userId = "user_${idx % 50}",
                type = types[idx % types.size],
                question = "¿Pregunta de estrés #$idx?",
                answer1 = "Sí",
                answer2 = "No",
                timestamp = 1_700_000_000_000L + idx
            )
            val author = UserProfile(uid = caprice.userId, username = "u_${idx % 50}")
            val distance = if (idx % 3 == 0) 80_000.0 + idx else 1_500.0 + idx
            CapriceFeedItem(
                caprice = caprice,
                author = author,
                approximateDistanceMeters = distance
            )
        }

        val startNs = System.nanoTime()
        val sections = splitByDistanceRadius(items)
        val counts = ProfileCategory.countsOf(items.map { it.caprice })
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

        assertEquals(2000, sections.localItems.size + sections.farItems.size)
        assertEquals(2000, counts.values.sum())
        assertTrue(elapsedMs < 500L, "2000-item split+aggregation took ${elapsedMs}ms (> 500ms)")
    }

    @Test
    fun `stress 200 concurrent comments and 100 concurrent reports without data loss`() = runTest {
        val commentCounter = AtomicInteger(0)
        val commentRepo = object : CapriceCommentRepository {
            val saved = Collections.synchronizedList(mutableListOf<CapriceComment>())
            override fun observeComments(capriceId: String): Flow<List<CapriceComment>> = flowOf(saved)
            override suspend fun getLatestComment(capriceId: String) = Result.success(saved.lastOrNull())
            override suspend fun addComment(
                capriceId: String,
                capriceOwnerUserId: String,
                userId: String,
                username: String,
                text: String
            ): Result<CapriceComment> {
                val c = CapriceComment("c_${commentCounter.incrementAndGet()}", capriceId, userId, capriceOwnerUserId, username, text, 1L)
                saved.add(c)
                return Result.success(c)
            }
            override suspend fun deleteComment(capriceId: String, commentId: String) = Result.success(Unit)
            override fun observeOwnedCapriceComments(ownerUserId: String, sinceTimestampMillis: Long): Flow<CapriceComment> = flowOf()
        }

        val reportSet = Collections.synchronizedSet(mutableSetOf<String>())
        val reportRepo = object : CapriceReportRepository {
            override suspend fun reportCaprice(
                capriceId: String,
                capriceOwnerUserId: String,
                reporterId: String,
                reason: CapriceReportReason,
                details: String
            ): Result<Unit> {
                reportSet.add(capriceId)
                return Result.success(Unit)
            }
            override suspend fun getReportedCapriceIds(reporterId: String) = Result.success(reportSet.toSet())
            override fun getCachedReportedCapriceIds(reporterId: String) = reportSet.toSet()
            override fun clearLocalCache(reporterId: String?) { reportSet.clear() }
        }

        val addComment = AddCapriceCommentUseCase(commentRepo)
        val reportCaprice = ReportCapriceUseCase(reportRepo)

        val commentJobs = (1..200).map { i ->
            async { addComment.execute("cap_1", "owner", "u_$i", "user$i", "Comentario #$i") }
        }
        val reportJobs = (1..100).map { i ->
            async { reportCaprice.execute("cap_$i", "owner", "reporter_1", CapriceReportReason.SPAM, "spam") }
        }

        val commentResults = commentJobs.awaitAll()
        val reportResults = reportJobs.awaitAll()

        assertTrue(commentResults.all { it.isSuccess })
        assertTrue(reportResults.all { it.isSuccess })
        assertEquals(200, commentRepo.saved.size)
        assertEquals(100, reportSet.size)
    }
}
