package com.example.caprichometro.infrastructure.data

import android.util.Log
import com.example.caprichometro.domain.model.CapriceComment
import com.example.caprichometro.domain.repository.CapriceCommentRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Date

class FirestoreCapriceCommentRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : CapriceCommentRepository {

    companion object {
        internal const val COMMENTS_COLLECTION = "comments"
        private const val CAPRICES_COLLECTION = "caprices"
    }

    override fun observeComments(capriceId: String): Flow<List<CapriceComment>> = callbackFlow {
        if (capriceId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection(CAPRICES_COLLECTION)
            .document(capriceId)
            .collection(COMMENTS_COLLECTION)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val items = snapshot?.documents
                    ?.mapNotNull { doc -> mapComment(doc, fallbackCapriceId = capriceId) }
                    .orEmpty()
                trySend(items)
            }
        awaitClose { listener.remove() }
    }

    override suspend fun getLatestComment(capriceId: String): Result<CapriceComment?> =
        withContext(ioDispatcher) {
            if (capriceId.isBlank()) return@withContext Result.success(null)
            try {
                val snapshot = db.collection(CAPRICES_COLLECTION)
                    .document(capriceId)
                    .collection(COMMENTS_COLLECTION)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(1)
                    .get()
                    .await()
                val comment = snapshot.documents.firstOrNull()?.let { doc ->
                    mapComment(doc, fallbackCapriceId = capriceId)
                }
                Result.success(comment)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FirestoreCommentRepo", "Error cargando último comentario de $capriceId: ${e.message}", e)
                Result.failure(e)
            }
        }

    override suspend fun addComment(
        capriceId: String,
        capriceOwnerUserId: String,
        userId: String,
        username: String,
        text: String
    ): Result<CapriceComment> = withContext(ioDispatcher) {
        try {
            val docRef = db.collection(CAPRICES_COLLECTION)
                .document(capriceId)
                .collection(COMMENTS_COLLECTION)
                .document()
            val payload = hashMapOf<String, Any>(
                "userId" to userId,
                "username" to username,
                "text" to text,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (capriceOwnerUserId.isNotBlank()) {
                payload["capriceOwnerUserId"] = capriceOwnerUserId
            }
            docRef.set(payload).await()
            Result.success(
                CapriceComment(
                    id = docRef.id,
                    capriceId = capriceId,
                    userId = userId,
                    capriceOwnerUserId = capriceOwnerUserId,
                    username = username,
                    text = text,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreCommentRepo", "Error añadiendo comentario en $capriceId: ${e.message}", e)
            Result.failure(e)
        }
    }

    override suspend fun deleteComment(capriceId: String, commentId: String): Result<Unit> =
        withContext(ioDispatcher) {
            try {
                db.collection(CAPRICES_COLLECTION)
                    .document(capriceId)
                    .collection(COMMENTS_COLLECTION)
                    .document(commentId)
                    .delete()
                    .await()
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FirestoreCommentRepo", "Error eliminando comentario $commentId: ${e.message}", e)
                Result.failure(e)
            }
        }

    override fun observeOwnedCapriceComments(
        ownerUserId: String,
        sinceTimestampMillis: Long
    ): Flow<CapriceComment> = callbackFlow {
        if (ownerUserId.isBlank()) {
            close()
            return@callbackFlow
        }
        val sinceTs = Timestamp(Date(sinceTimestampMillis))
        val listener = db.collectionGroup(COMMENTS_COLLECTION)
            .whereEqualTo("capriceOwnerUserId", ownerUserId)
            .whereGreaterThan("createdAt", sinceTs)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                snapshot?.documentChanges
                    ?.filter { it.type == com.google.firebase.firestore.DocumentChange.Type.ADDED }
                    ?.forEach { change ->
                        val parentCapriceId = change.document.reference.parent.parent?.id.orEmpty()
                        mapComment(change.document, fallbackCapriceId = parentCapriceId)?.let { comment ->
                            trySend(comment)
                        }
                    }
            }
        awaitClose { listener.remove() }
    }

    private fun mapComment(doc: DocumentSnapshot, fallbackCapriceId: String): CapriceComment? {
        val text = doc.getString("text")?.trim().orEmpty()
        val userId = doc.getString("userId").orEmpty()
        if (text.isEmpty() || userId.isBlank()) return null
        val username = doc.getString("username").orEmpty()
        val ownerId = doc.getString("capriceOwnerUserId").orEmpty()
        val createdAtMillis = when (val raw = doc.get("createdAt")) {
            is Timestamp -> raw.toDate().time
            is Number -> raw.toLong()
            else -> System.currentTimeMillis()
        }
        val resolvedCapriceId = doc.reference.parent.parent?.id ?: fallbackCapriceId
        return CapriceComment(
            id = doc.id,
            capriceId = resolvedCapriceId,
            userId = userId,
            capriceOwnerUserId = ownerId,
            username = username,
            text = text,
            createdAtMillis = createdAtMillis
        )
    }
}
