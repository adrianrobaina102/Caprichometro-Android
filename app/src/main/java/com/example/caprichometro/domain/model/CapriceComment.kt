package com.example.caprichometro.domain.model

data class CapriceComment(
    val id: String = "",
    val capriceId: String = "",
    val userId: String = "",
    val capriceOwnerUserId: String = "",
    val username: String = "",
    val text: String = "",
    val createdAtMillis: Long = 0L
)
