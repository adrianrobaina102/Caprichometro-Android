package com.example.caprichometro.caprice

import android.content.Context
import com.example.caprichometro.R
import com.example.caprichometro.application.usecase.comment.AddCapriceCommentUseCase
import com.example.caprichometro.application.usecase.comment.DeleteCapriceCommentUseCase
import com.example.caprichometro.application.usecase.comment.ObserveCapriceCommentsUseCase
import com.example.caprichometro.application.usecase.comment.ObserveOwnCapriceCommentNotificationsUseCase
import com.example.caprichometro.domain.model.CapriceComment
import com.example.caprichometro.domain.model.PollTiming
import com.example.caprichometro.domain.repository.CapriceCommentRepository
import com.example.caprichometro.infrastructure.ui.home.formatLocalizedDistanceMeters
import com.example.caprichometro.infrastructure.ui.home.formatPollStatus
import com.example.caprichometro.infrastructure.ui.home.formatRelativeTime
import com.example.caprichometro.infrastructure.ui.home.localizedCapriceType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class HomeFormattingAndCommentUseCaseTest {

    @Test
    fun `CommentUseCases cubren observacion, alta, borrado y filtro de notificaciones propias`() = runTest {
        val repo = mockk<CapriceCommentRepository>()
        val sample = CapriceComment("cm_1", "cap_1", "u_friend", "owner_1", "ana", "Buena idea", 1_000L)
        val own = CapriceComment("cm_2", "cap_1", "owner_1", "owner_1", "yo", "Gracias", 2_000L)

        val observeUseCase = ObserveCapriceCommentsUseCase(repo)
        assertThat(observeUseCase.execute("").toList()).isEmpty()
        assertThat(observeUseCase.getLatest("").getOrNull()).isNull()
        every { repo.observeComments("cap_1") } returns flowOf(listOf(sample))
        coEvery { repo.getLatestComment("cap_1") } returns Result.success(sample)
        assertThat(observeUseCase.execute("cap_1").toList().single()).containsExactly(sample)
        assertThat(observeUseCase.getLatest("cap_1").getOrNull()).isEqualTo(sample)

        val addUseCase = AddCapriceCommentUseCase(repo)
        assertThat(addUseCase.execute("", "owner_1", "u1", "ana", "hola").isFailure).isTrue()
        assertThat(addUseCase.execute("cap_1", "owner_1", "u1", "ana", "   ").isFailure).isTrue()
        assertThat(addUseCase.execute("cap_1", "owner_1", "u1", "ana", "a".repeat(201)).isFailure).isTrue()
        coEvery { repo.addComment("cap_1", "owner_1", "u_friend", "ana", "Buena idea") } returns Result.success(sample)
        val added = addUseCase.execute("cap_1", "owner_1", "u_friend", "@ana ", "  Buena idea  ")
        assertThat(added.getOrNull()).isEqualTo(sample)

        val deleteUseCase = DeleteCapriceCommentUseCase(repo)
        assertThat(deleteUseCase.execute("", "cm_1").isFailure).isTrue()
        coEvery { repo.deleteComment("cap_1", "cm_1") } returns Result.success(Unit)
        assertThat(deleteUseCase.execute("cap_1", "cm_1").isSuccess).isTrue()
        coVerify(exactly = 1) { repo.deleteComment("cap_1", "cm_1") }

        val notifUseCase = ObserveOwnCapriceCommentNotificationsUseCase(repo)
        assertThat(notifUseCase.execute("", 0L).toList()).isEmpty()
        every { repo.observeOwnedCapriceComments("owner_1", 500L) } returns flowOf(own, sample)
        assertThat(notifUseCase.observeNewComments("owner_1", 500L).toList()).containsExactly(sample)
    }

    @Test
    fun `HomeFeedFormatting cubre categorias, distancias, tiempos relativos y estado de encuesta`() {
        val ctx = mockk<Context>()
        every { ctx.getString(R.string.type_compra) } returns "Compra"
        every { ctx.getString(R.string.type_plan) } returns "Plan"
        every { ctx.getString(R.string.type_ropa) } returns "Ropa"
        every { ctx.getString(R.string.type_tecnologia) } returns "Tecnología"
        every { ctx.getString(R.string.type_comida) } returns "Comida"
        every { ctx.getString(R.string.type_viajes) } returns "Viajes"
        every { ctx.getString(R.string.type_otro) } returns "Otro"
        every { ctx.getString(R.string.distance_your_zone) } returns "Tu zona"
        every { ctx.getString(R.string.distance_approx_km, any()) } answers {
            "~${(secondArg<Array<Any>>()[0])} km"
        }
        every { ctx.getString(R.string.feed_time_now) } returns "Ahora"
        every { ctx.getString(R.string.feed_time_minutes, any()) } answers {
            "${(secondArg<Array<Any>>()[0])}m"
        }
        every { ctx.getString(R.string.feed_time_hours, any()) } answers {
            "${(secondArg<Array<Any>>()[0])}h"
        }
        every { ctx.getString(R.string.feed_time_days, any()) } answers {
            "${(secondArg<Array<Any>>()[0])}d"
        }
        every { ctx.getString(R.string.poll_status_remaining_one) } returns "Queda 1 min"
        every { ctx.getString(R.string.poll_status_remaining_many, any()) } answers {
            "Quedan ${(secondArg<Array<Any>>()[0])} min"
        }
        every { ctx.getString(R.string.poll_status_closed_now) } returns "Cerró ahora"
        every { ctx.getString(R.string.poll_status_closed_minutes, any()) } answers {
            "Cerró hace ${(secondArg<Array<Any>>()[0])} min"
        }
        every { ctx.getString(R.string.poll_status_closed_hours, any()) } answers {
            "Cerró hace ${(secondArg<Array<Any>>()[0])}h"
        }
        every { ctx.getString(R.string.poll_status_closed_days, any()) } answers {
            "Cerró hace ${(secondArg<Array<Any>>()[0])}d"
        }

        assertThat(localizedCapriceType(ctx, "compra")).isEqualTo("Compra")
        assertThat(localizedCapriceType(ctx, "plan")).isEqualTo("Plan")
        assertThat(localizedCapriceType(ctx, "ropa")).isEqualTo("Ropa")
        assertThat(localizedCapriceType(ctx, "tecnologia")).isEqualTo("Tecnología")
        assertThat(localizedCapriceType(ctx, "comida")).isEqualTo("Comida")
        assertThat(localizedCapriceType(ctx, "viajes")).isEqualTo("Viajes")
        assertThat(localizedCapriceType(ctx, "desconocido")).isEqualTo("Otro")

        assertThat(formatLocalizedDistanceMeters(ctx, Double.NaN)).isEqualTo("Tu zona")
        assertThat(formatLocalizedDistanceMeters(ctx, 500.0)).isEqualTo("Tu zona")
        assertThat(formatLocalizedDistanceMeters(ctx, 3_400.0)).isEqualTo("~3 km")

        val now = 10_000_000L
        assertThat(formatRelativeTime(ctx, now - 20_000L, now)).isEqualTo("Ahora")
        assertThat(formatRelativeTime(ctx, now - 10 * 60_000L, now)).isEqualTo("10m")
        assertThat(formatRelativeTime(ctx, now - 3 * 3_600_000L, now)).isEqualTo("3h")
        assertThat(formatRelativeTime(ctx, now - 2 * 86_400_000L, now)).isEqualTo("2d")

        assertThat(formatRelativeTime(now - 20_000L, now)).isEqualTo("Ahora")
        assertThat(formatRelativeTime(now - 10 * 60_000L, now)).isEqualTo("10m")
        assertThat(formatRelativeTime(now - 3 * 3_600_000L, now)).isEqualTo("3h")
        assertThat(formatRelativeTime(now - 2 * 86_400_000L, now)).isEqualTo("2d")

        val closeAt = PollTiming.calculateTriggerTime(now)
        assertThat(formatPollStatus(ctx, now, closeAt - 30_000L)).isEqualTo("Queda 1 min")
        assertThat(formatPollStatus(ctx, now, closeAt - 180_000L)).isEqualTo("Quedan 3 min")
        assertThat(formatPollStatus(ctx, now, closeAt + 10_000L)).isEqualTo("Cerró ahora")
        assertThat(formatPollStatus(ctx, now, closeAt + 12 * 60_000L)).isEqualTo("Cerró hace 12 min")
        assertThat(formatPollStatus(ctx, now, closeAt + 4 * 3_600_000L)).isEqualTo("Cerró hace 4h")
        assertThat(formatPollStatus(ctx, now, closeAt + 2 * 86_400_000L)).isEqualTo("Cerró hace 2d")

        assertThat(formatPollStatus(now, closeAt - 30_000L)).isEqualTo("Queda 1 min")
        assertThat(formatPollStatus(now, closeAt - 180_000L)).isEqualTo("Quedan 3 min")
        assertThat(formatPollStatus(now, closeAt + 10_000L)).isEqualTo("Cerró ahora")
        assertThat(formatPollStatus(now, closeAt + 12 * 60_000L)).isEqualTo("Cerró hace 12 min")
        assertThat(formatPollStatus(now, closeAt + 4 * 3_600_000L)).isEqualTo("Cerró hace 4h")
        assertThat(formatPollStatus(now, closeAt + 2 * 86_400_000L)).isEqualTo("Cerró hace 2d")
    }
}
