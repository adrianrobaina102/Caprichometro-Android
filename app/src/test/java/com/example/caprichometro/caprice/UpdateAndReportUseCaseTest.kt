package com.example.caprichometro.caprice

import com.example.caprichometro.application.usecase.caprice.DeleteCapriceUseCase
import com.example.caprichometro.application.usecase.caprice.ReportCapriceUseCase
import com.example.caprichometro.application.usecase.caprice.UpdateCapriceUseCase
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceReport
import com.example.caprichometro.domain.model.CapriceReportReason
import com.example.caprichometro.domain.model.Vote
import com.example.caprichometro.domain.repository.CapriceReportRepository
import com.example.caprichometro.domain.repository.CapriceRepository
import com.example.caprichometro.domain.repository.VoteRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class UpdateAndReportUseCaseTest {

    private val baseCaprice = Caprice(
        id = "cap_1",
        userId = "author_1",
        type = "Compra",
        question = "¿Compro estas zapatillas?",
        answer1 = "Sí",
        answer2 = "No",
        price = 89.0,
        timestamp = 100_000L
    )

    @Test
    fun `UpdateCapriceUseCase rechaza no autor, encuesta cerrada, fallo de votos y encuesta con votos`() = runTest {
        val capriceRepo = mockk<CapriceRepository>()
        val voteRepo = mockk<VoteRepository>()
        val useCase = UpdateCapriceUseCase(capriceRepo, voteRepo, clockMillis = { 120_000L })

        val nonAuthor = useCase.execute(baseCaprice, "other", "Plan", "¿Nueva duda válida?", "A", "B", null)
        assertThat(nonAuthor.isFailure).isTrue()

        val expiredUseCase = UpdateCapriceUseCase(capriceRepo, voteRepo, clockMillis = { 500_000L })
        val expired = expiredUseCase.execute(baseCaprice, "author_1", "Plan", "¿Nueva duda válida?", "A", "B", null)
        assertThat(expired.isFailure).isTrue()

        coEvery { voteRepo.getVotes("cap_1") } returns Result.failure(IllegalStateException("network"))
        val voteErr = useCase.execute(baseCaprice, "author_1", "Plan", "¿Nueva duda válida?", "A", "B", null)
        assertThat(voteErr.isFailure).isTrue()

        coEvery { voteRepo.getVotes("cap_1") } returns Result.success(listOf(Vote("cap_1", "v1", 1, 105_000L)))
        val withVotes = useCase.execute(baseCaprice, "author_1", "Plan", "¿Nueva duda válida?", "A", "B", null)
        assertThat(withVotes.isFailure).isTrue()
    }

    @Test
    fun `UpdateCapriceUseCase valida campos y actualiza cuando tiene 0 votos y esta abierta`() = runTest {
        val capriceRepo = mockk<CapriceRepository>()
        val voteRepo = mockk<VoteRepository>()
        coEvery { voteRepo.getVotes("cap_1") } returns Result.success(emptyList())
        coEvery { capriceRepo.updateCaprice(any()) } returns Result.success(Unit)
        val useCase = UpdateCapriceUseCase(capriceRepo, voteRepo, clockMillis = { 120_000L })

        assertThat(useCase.execute(baseCaprice, "author_1", "Plan", "Corta", "A", "B", null).isFailure).isTrue()
        assertThat(useCase.execute(baseCaprice, "author_1", "Plan", "¿Pregunta válida?", "", "B", null).isFailure).isTrue()
        assertThat(useCase.execute(baseCaprice, "author_1", "Plan", "¿Pregunta válida?", "A", "", null).isFailure).isTrue()
        assertThat(useCase.execute(baseCaprice, "author_1", "Plan", "¿Pregunta válida?", "Igual", "igual", null).isFailure).isTrue()
        assertThat(useCase.execute(baseCaprice, "author_1", "Plan", "¿Pregunta válida?", "Sí", "No", -5.0).isFailure).isTrue()

        val ok = useCase.execute(
            original = baseCaprice,
            currentUserId = "author_1",
            newType = " Ropa ",
            newQuestion = "  ¿Mejor en negro o blanco?  ",
            newAnswer1 = " Negro ",
            newAnswer2 = " Blanco ",
            newPrice = 75.0,
            newImageUrl = "data:image/webp;base64,abc",
            newHasImage = false
        )
        assertThat(ok.isSuccess).isTrue()
        val updated = ok.getOrThrow()
        assertThat(updated.type).isEqualTo("Ropa")
        assertThat(updated.question).isEqualTo("¿Mejor en negro o blanco?")
        assertThat(updated.answer1).isEqualTo("Negro")
        assertThat(updated.answer2).isEqualTo("Blanco")
        assertThat(updated.price).isEqualTo(75.0)
        assertThat(updated.hasImage).isTrue()
        coVerify(exactly = 1) { capriceRepo.updateCaprice(updated) }
    }

    @Test
    fun `ReportCapriceUseCase valida entradas, recorta detalles y usa cache ante fallo`() = runTest {
        val repo = mockk<CapriceReportRepository>()
        val useCase = ReportCapriceUseCase(repo)

        assertThat(useCase.execute("", "owner_1", "rep_1", CapriceReportReason.SPAM).isFailure).isTrue()
        assertThat(useCase.execute("cap_1", "rep_1", "rep_1", CapriceReportReason.SPAM).isFailure).isTrue()

        coEvery {
            repo.reportCaprice("cap_1", "owner_1", "rep_1", CapriceReportReason.INAPPROPRIATE, any())
        } returns Result.success(Unit)
        val longDetails = "  " + "x".repeat(250) + "  "
        val res = useCase.execute("cap_1", "owner_1", "rep_1", CapriceReportReason.INAPPROPRIATE, longDetails)
        assertThat(res.isSuccess).isTrue()
        coVerify {
            repo.reportCaprice("cap_1", "owner_1", "rep_1", CapriceReportReason.INAPPROPRIATE, "x".repeat(200))
        }

        assertThat(useCase.getReportedCapriceIds("")).isEmpty()
        coEvery { repo.getReportedCapriceIds("rep_1") } returns Result.success(setOf("cap_1"))
        assertThat(useCase.getReportedCapriceIds("rep_1")).containsExactly("cap_1")

        coEvery { repo.getReportedCapriceIds("rep_1") } returns Result.failure(RuntimeException("offline"))
        every { repo.getCachedReportedCapriceIds("rep_1") } returns setOf("cap_cached")
        assertThat(useCase.getReportedCapriceIds("rep_1")).containsExactly("cap_cached")
        assertThat(useCase.getCachedReportedCapriceIds("rep_1")).containsExactly("cap_cached")

        val reportModel = CapriceReport("cap_1", "owner_1", "rep_1", CapriceReportReason.OFFENSIVE)
        assertThat(reportModel.details).isEmpty()
        assertThat(reportModel.createdAtMillis).isEqualTo(0L)
    }

    @Test
    fun `DeleteCapriceUseCase valida autor y elimina por objeto o por id`() = runTest {
        val repo = mockk<CapriceRepository>()
        val useCase = DeleteCapriceUseCase(repo)
        coEvery { repo.deleteCaprice("cap_1", "author_1") } returns Result.success(Unit)

        assertThat(useCase.execute(baseCaprice.copy(id = ""), "author_1").isFailure).isTrue()
        assertThat(useCase.execute(baseCaprice, "other").isFailure).isTrue()
        assertThat(useCase.execute(baseCaprice, "author_1").isSuccess).isTrue()

        assertThat(useCase.execute("", "author_1").isFailure).isTrue()
        assertThat(useCase.execute("cap_1", "author_1").isSuccess).isTrue()
        coVerify(exactly = 2) { repo.deleteCaprice("cap_1", "author_1") }
    }
}
