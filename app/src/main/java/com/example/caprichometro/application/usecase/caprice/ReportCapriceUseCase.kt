package com.example.caprichometro.application.usecase.caprice

import com.example.caprichometro.domain.model.CapriceReportReason
import com.example.caprichometro.domain.repository.CapriceReportRepository

class ReportCapriceUseCase(
    private val reportRepository: CapriceReportRepository
) {
    suspend fun execute(
        capriceId: String,
        capriceOwnerUserId: String,
        reporterId: String,
        reason: CapriceReportReason,
        details: String = ""
    ): Result<Unit> {
        if (capriceId.isBlank() || reporterId.isBlank()) {
            return Result.failure(IllegalArgumentException("Datos de denuncia inválidos"))
        }
        if (capriceOwnerUserId == reporterId) {
            return Result.failure(IllegalStateException("No puedes denunciar tu propio capricho"))
        }
        val cleanDetails = details.trim().take(200)
        return reportRepository.reportCaprice(
            capriceId = capriceId,
            capriceOwnerUserId = capriceOwnerUserId,
            reporterId = reporterId,
            reason = reason,
            details = cleanDetails
        )
    }

    suspend fun getReportedCapriceIds(reporterId: String): Set<String> {
        if (reporterId.isBlank()) return emptySet()
        return reportRepository.getReportedCapriceIds(reporterId)
            .getOrElse { reportRepository.getCachedReportedCapriceIds(reporterId) }
    }

    fun getCachedReportedCapriceIds(reporterId: String): Set<String> =
        reportRepository.getCachedReportedCapriceIds(reporterId)
}
