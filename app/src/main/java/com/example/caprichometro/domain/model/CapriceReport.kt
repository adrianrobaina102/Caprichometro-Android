package com.example.caprichometro.domain.model

enum class CapriceReportReason(val wireValue: String) {
    SPAM("spam"),
    OFFENSIVE("offensive"),
    INAPPROPRIATE("inappropriate"),
    OTHER("other")
}

data class CapriceReport(
    val capriceId: String,
    val capriceOwnerUserId: String,
    val reporterId: String,
    val reason: CapriceReportReason,
    val details: String = "",
    val createdAtMillis: Long = 0L
)
