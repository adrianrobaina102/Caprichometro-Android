package com.example.caprichometro.application.usecase.caprice

import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.repository.CapriceRepository

class DeleteCapriceUseCase(
    private val capriceRepository: CapriceRepository
) {
    suspend fun execute(caprice: Caprice, currentUserId: String): Result<Unit> {
        if (caprice.id.isBlank() || currentUserId.isBlank()) {
            return Result.failure(IllegalArgumentException("No se pudo identificar el capricho"))
        }
        if (caprice.userId != currentUserId) {
            return Result.failure(IllegalStateException("Solo el autor puede eliminar este capricho"))
        }
        return capriceRepository.deleteCaprice(caprice.id, currentUserId)
    }

    suspend fun execute(capriceId: String, currentUserId: String): Result<Unit> {
        if (capriceId.isBlank() || currentUserId.isBlank()) {
            return Result.failure(IllegalArgumentException("No se pudo identificar el capricho"))
        }
        return capriceRepository.deleteCaprice(capriceId, currentUserId)
    }
}
