package com.example.caprichometro.application.usecase.comment

import com.example.caprichometro.domain.model.CapriceComment
import com.example.caprichometro.domain.repository.CapriceCommentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter

class ObserveCapriceCommentsUseCase(
    private val commentRepository: CapriceCommentRepository
) {
    fun execute(capriceId: String): Flow<List<CapriceComment>> {
        if (capriceId.isBlank()) return emptyFlow()
        return commentRepository.observeComments(capriceId)
    }

    suspend fun getLatest(capriceId: String): Result<CapriceComment?> {
        if (capriceId.isBlank()) return Result.success(null)
        return commentRepository.getLatestComment(capriceId)
    }
}

class AddCapriceCommentUseCase(
    private val commentRepository: CapriceCommentRepository
) {
    suspend fun execute(
        capriceId: String,
        capriceOwnerUserId: String,
        userId: String,
        username: String,
        rawText: String
    ): Result<CapriceComment> {
        val trimmed = rawText.trim()
        if (capriceId.isBlank() || userId.isBlank()) {
            return Result.failure(IllegalArgumentException("Datos de comentario inválidos"))
        }
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("El comentario no puede estar vacío"))
        }
        if (trimmed.length > 200) {
            return Result.failure(IllegalArgumentException("El comentario no puede superar 200 caracteres"))
        }
        return commentRepository.addComment(
            capriceId = capriceId,
            capriceOwnerUserId = capriceOwnerUserId,
            userId = userId,
            username = username.removePrefix("@").trim(),
            text = trimmed
        )
    }
}

class DeleteCapriceCommentUseCase(
    private val commentRepository: CapriceCommentRepository
) {
    suspend fun execute(capriceId: String, commentId: String): Result<Unit> {
        if (capriceId.isBlank() || commentId.isBlank()) {
            return Result.failure(IllegalArgumentException("Identificador de comentario inválido"))
        }
        return commentRepository.deleteComment(capriceId, commentId)
    }
}

class ObserveOwnCapriceCommentNotificationsUseCase(
    private val commentRepository: CapriceCommentRepository
) {
    fun execute(ownerUserId: String, sinceTimestampMillis: Long): Flow<CapriceComment> {
        if (ownerUserId.isBlank()) return emptyFlow()
        return commentRepository.observeOwnedCapriceComments(ownerUserId, sinceTimestampMillis)
    }

    fun observeNewComments(
        ownerUserId: String,
        sinceTimestampMillis: Long = System.currentTimeMillis()
    ): Flow<CapriceComment> {
        return execute(ownerUserId, sinceTimestampMillis)
            .filter { it.userId != ownerUserId }
    }
}
