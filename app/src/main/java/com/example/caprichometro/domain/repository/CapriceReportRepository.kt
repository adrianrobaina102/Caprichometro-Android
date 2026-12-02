package com.example.caprichometro.domain.repository

import com.example.caprichometro.domain.model.CapriceReportReason

interface CapriceReportRepository {
    suspend fun reportCaprice(
        capriceId: String,
        capriceOwnerUserId: String,
        reporterId: String,
        reason: CapriceReportReason,
        details: String = ""
    ): Result<Unit>

    suspend fun getReportedCapriceIds(reporterId: String): Result<Set<String>>

    fun getCachedReportedCapriceIds(reporterId: String): Set<String>

    fun clearLocalCache(reporterId: String? = null)
}
