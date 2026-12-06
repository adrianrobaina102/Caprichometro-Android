package com.example.caprichometro.domain.repository

import com.example.caprichometro.domain.model.CapriceComment
import kotlinx.coroutines.flow.Flow

interface CapriceCommentRepository {
    fun observeComments(capriceId: String): Flow<List<CapriceComment>>

    suspend fun getLatestComment(capriceId: String): Result<CapriceComment?>

    suspend fun addComment(
        capriceId: String,
        capriceOwnerUserId: String,
        userId: String,
        username: String,
        text: String
    ): Result<CapriceComment>

    suspend fun deleteComment(capriceId: String, commentId: String): Result<Unit>

    fun observeOwnedCapriceComments(
        ownerUserId: String,
        sinceTimestampMillis: Long
    ): Flow<CapriceComment>
}
