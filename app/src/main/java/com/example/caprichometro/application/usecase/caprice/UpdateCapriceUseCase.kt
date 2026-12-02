package com.example.caprichometro.application.usecase.caprice

import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.PollTiming
import com.example.caprichometro.domain.repository.CapriceRepository
import com.example.caprichometro.domain.repository.VoteRepository
import com.example.caprichometro.domain.validation.DifferentOptionsValidator
import com.example.caprichometro.domain.validation.MaxLengthValidator
import com.example.caprichometro.domain.validation.MinLengthValidator
import com.example.caprichometro.domain.validation.NotBlankValidator
import com.example.caprichometro.domain.validation.ValidationResult

class UpdateCapriceUseCase(
    private val capriceRepository: CapriceRepository,
    private val voteRepository: VoteRepository,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun execute(
        original: Caprice,
        currentUserId: String,
        newType: String,
        newQuestion: String,
        newAnswer1: String,
        newAnswer2: String,
        newPrice: Double?,
        newImageUrl: String = original.imageUrl,
        newHasImage: Boolean = original.hasImage
    ): Result<Caprice> {
        if (original.id.isBlank() || currentUserId.isBlank() || original.userId != currentUserId) {
            return Result.failure(IllegalStateException("Solo el autor puede editar este capricho"))
        }
        if (PollTiming.isPollExpired(original.timestamp, clockMillis())) {
            return Result.failure(IllegalStateException("La votación ya ha cerrado (límite de 5 minutos alcanzado)"))
        }

        val votesResult = voteRepository.getVotes(original.id)
        if (votesResult.isFailure) {
            return Result.failure(votesResult.exceptionOrNull() ?: IllegalStateException("Error comprobando votos"))
        }
        if (votesResult.getOrNull().orEmpty().isNotEmpty()) {
            return Result.failure(IllegalStateException("No puedes editar el capricho porque ya tiene votos"))
        }

        val cleanQuestion = newQuestion.trim()
        val cleanAnswer1 = newAnswer1.trim()
        val cleanAnswer2 = newAnswer2.trim()

        val qValidator = NotBlankValidator("La pregunta").apply {
            setNext(MinLengthValidator("La pregunta", 6))
                .setNext(MaxLengthValidator("La pregunta", 200))
        }
        val qRes = qValidator.validate(cleanQuestion)
        if (qRes is ValidationResult.Error) return Result.failure(IllegalArgumentException(qRes.message))

        val o1Res = NotBlankValidator("La opción 1").apply {
            setNext(MaxLengthValidator("La opción 1", 60))
        }.validate(cleanAnswer1)
        if (o1Res is ValidationResult.Error) return Result.failure(IllegalArgumentException(o1Res.message))

        val o2Res = NotBlankValidator("La opción 2").apply {
            setNext(MaxLengthValidator("La opción 2", 60))
        }.validate(cleanAnswer2)
        if (o2Res is ValidationResult.Error) return Result.failure(IllegalArgumentException(o2Res.message))

        val diffRes = DifferentOptionsValidator().validate(Pair(cleanAnswer1, cleanAnswer2))
        if (diffRes is ValidationResult.Error) return Result.failure(IllegalArgumentException(diffRes.message))

        if (newPrice != null && (!newPrice.isFinite() || newPrice < 0.0 || newPrice > 1_000_000.0)) {
            return Result.failure(IllegalArgumentException("Precio inválido"))
        }

        val updated = original.copy(
            type = newType.trim().ifBlank { original.type },
            question = cleanQuestion,
            answer1 = cleanAnswer1,
            answer2 = cleanAnswer2,
            price = newPrice,
            imageUrl = newImageUrl,
            hasImage = newHasImage || newImageUrl.isNotBlank()
        )
        return capriceRepository.updateCaprice(updated).map { updated }
    }
}
