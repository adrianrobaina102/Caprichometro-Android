package com.example.caprichometro.infrastructure.data

import android.util.Log
import com.example.caprichometro.domain.repository.BatchCapriceRepository
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceCacheControl
import com.example.caprichometro.domain.repository.CapriceRepository
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class FirestoreCapriceRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) : CapriceRepository, CapriceCacheControl, BatchCapriceRepository {

    private data class CachedCapricesEntry(
        val caprices: List<Caprice>,
        val fetchedLimit: Int,
        val rawDocCount: Int,
        val cachedAtMillis: Long
    )

    companion object {
        internal const val CAPRICE_CACHE_TTL_MS = 30_000L
    }

    private val collectionName = "caprices"
    private val userCapricesCache = ConcurrentHashMap<String, CachedCapricesEntry>()
    private val userFetchLocks = ConcurrentHashMap<String, Mutex>()

    override fun invalidateUser(userId: String) {
        if (userId.isNotBlank()) {
            userCapricesCache.remove(userId)
        }
    }

    override fun invalidateAll() {
        userCapricesCache.clear()
    }

    private fun getCachedIfFresh(userId: String, requiredLimit: Int): List<Caprice>? {
        val entry = userCapricesCache[userId] ?: return null
        if ((clockMillis() - entry.cachedAtMillis) >= CAPRICE_CACHE_TTL_MS) {
            userCapricesCache.remove(userId, entry)
            return null
        }
        val coversLimit = entry.fetchedLimit >= requiredLimit || entry.rawDocCount < entry.fetchedLimit
        return if (coversLimit) entry.caprices else null
    }

    override suspend fun save(caprice: Caprice): Result<String> = withContext(ioDispatcher) {
        try {
            val hasMedia = caprice.hasImage || caprice.imageUrl.isNotBlank()
            val data = mutableMapOf<String, Any>(
                "userId" to caprice.userId,
                "type" to caprice.type,
                "question" to caprice.question,
                "answer1" to caprice.answer1,
                "answer2" to caprice.answer2,
                "timestamp" to caprice.timestamp,
                "hasImage" to hasMedia
            )
            if (caprice.visibleToUserIds.isNotEmpty()) {
                data["visibleToUserIds"] = (listOf(caprice.userId) + caprice.visibleToUserIds)
                    .filter { it.isNotBlank() }
                    .distinct()
            }
            val normalizedNearbyCell = caprice.nearbyCell?.trim()?.takeIf { it.isNotEmpty() }
            if (normalizedNearbyCell != null) {
                data["nearbyCell"] = normalizedNearbyCell
            }
            val normalizedLocationCell = caprice.locationCell?.trim()?.takeIf { it.isNotEmpty() }
            if (normalizedLocationCell != null) {
                data["locationCell"] = normalizedLocationCell
            }
            val validPrice = caprice.price?.takeIf { it.isFinite() && it >= 0.0 }
            if (validPrice != null) {
                data["price"] = validPrice
            }
            val docRef = db.collection(collectionName).document()
            val batch = db.batch()
            batch.set(docRef, data)
            if (caprice.imageUrl.isNotBlank()) {
                val mediaRef = docRef
                    .collection(FirestoreCapriceMediaRepository.MEDIA_COLLECTION)
                    .document(FirestoreCapriceMediaRepository.IMAGE_DOCUMENT_ID)
                batch.set(
                    mediaRef,
                    mapOf(
                        "imageUrl" to caprice.imageUrl,
                        "userId" to caprice.userId,
                        "createdAt" to caprice.timestamp
                    )
                )
            }
            batch.commit().await()
            invalidateUser(caprice.userId)
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreCapriceRepo", "Error guardando capricho: ${e.message}", e)
            Result.failure(e)
        }
    }

    override suspend fun getCaprices(userId: String, limit: Int): Result<List<Caprice>> =
        withContext(ioDispatcher) {
            if (userId.isBlank() || limit <= 0) return@withContext Result.success(emptyList())

            getCachedIfFresh(userId, limit)?.let { cached ->
                return@withContext Result.success(cached.take(limit))
            }

            val lock = userFetchLocks.computeIfAbsent(userId) { Mutex() }
            lock.withLock {
                getCachedIfFresh(userId, limit)?.let { cached ->
                    return@withLock Result.success(cached.take(limit))
                }
                try {
                    val startedAt = clockMillis()
                    val (sorted, rawCount) = fetchSortedCaprices(userId = userId, limit = limit, source = null)
                    userCapricesCache[userId] = CachedCapricesEntry(sorted, limit, rawCount, clockMillis())
                    Log.d(
                        "FeedPerf",
                        "caprices(uid=$userId, limit=$limit): ${sorted.size} docs en ${clockMillis() - startedAt} ms"
                    )
                    Result.success(sorted.take(limit))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("FirestoreCapriceRepo", "Error obteniendo caprichos para $userId: ${e.message}", e)
                    Result.failure(e)
                }
            }
        }

    override suspend fun getCachedCaprices(userId: String, limit: Int): List<Caprice> =
        withContext(ioDispatcher) {
            if (userId.isBlank() || limit <= 0) return@withContext emptyList()
            userCapricesCache[userId]
                ?.takeIf { it.fetchedLimit >= limit || it.rawDocCount < it.fetchedLimit }
                ?.let { entry ->
                    return@withContext entry.caprices.take(limit)
                }
            try {
                fetchSortedCaprices(userId = userId, limit = limit, source = Source.CACHE).first.take(limit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }

    override suspend fun deleteCapricesForUser(userId: String): Result<Unit> =
        withContext(ioDispatcher) {
            if (userId.isBlank()) return@withContext Result.success(Unit)
            try {
                val snapshot = db.collection(collectionName)
                    .whereEqualTo("userId", userId)
                    .get()
                    .await()

                for (doc in snapshot.documents) {
                    deleteCapriceDocumentAndChildren(doc.reference)
                }
                invalidateUser(userId)
                Log.d("FirestoreCapriceRepo", "Eliminados ${snapshot.size()} caprichos del usuario $userId")
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FirestoreCapriceRepo", "Error eliminando caprichos del usuario $userId: ${e.message}", e)
                Result.failure(e)
            }
        }

    override suspend fun deleteCaprice(capriceId: String, ownerUserId: String): Result<Unit> =
        withContext(ioDispatcher) {
            if (capriceId.isBlank() || ownerUserId.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Identificador inválido"))
            }
            try {
                val docRef = db.collection(collectionName).document(capriceId)
                deleteCapriceDocumentAndChildren(docRef)
                invalidateUser(ownerUserId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FirestoreCapriceRepo", "Error eliminando capricho $capriceId: ${e.message}", e)
                Result.failure(e)
            }
        }

    override suspend fun updateCaprice(caprice: Caprice): Result<Unit> =
        withContext(ioDispatcher) {
            if (caprice.id.isBlank() || caprice.userId.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Capricho inválido"))
            }
            try {
                val docRef = db.collection(collectionName).document(caprice.id)
                val hasMedia = caprice.hasImage || caprice.imageUrl.isNotBlank()
                val updates = mutableMapOf<String, Any>(
                    "type" to caprice.type,
                    "question" to caprice.question,
                    "answer1" to caprice.answer1,
                    "answer2" to caprice.answer2,
                    "hasImage" to hasMedia
                )
                val validPrice = caprice.price?.takeIf { it.isFinite() && it >= 0.0 }
                if (validPrice != null) {
                    updates["price"] = validPrice
                } else {
                    updates["price"] = FieldValue.delete()
                }

                val batch = db.batch()
                batch.update(docRef, updates)
                val mediaRef = docRef
                    .collection(FirestoreCapriceMediaRepository.MEDIA_COLLECTION)
                    .document(FirestoreCapriceMediaRepository.IMAGE_DOCUMENT_ID)
                if (caprice.imageUrl.isNotBlank()) {
                    batch.set(
                        mediaRef,
                        mapOf(
                            "imageUrl" to caprice.imageUrl,
                            "userId" to caprice.userId,
                            "createdAt" to caprice.timestamp
                        )
                    )
                } else if (!hasMedia) {
                    batch.delete(mediaRef)
                }
                batch.commit().await()
                invalidateUser(caprice.userId)
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FirestoreCapriceRepo", "Error actualizando capricho ${caprice.id}: ${e.message}", e)
                Result.failure(e)
            }
        }

    private suspend fun deleteCapriceDocumentAndChildren(docRef: DocumentReference) {
        val subCollections = listOf(
            "votes",
            FirestoreCapriceMediaRepository.MEDIA_COLLECTION,
            FirestoreCapriceCommentRepository.COMMENTS_COLLECTION,
            FirestoreCapriceReportRepository.REPORTS_COLLECTION
        )
        val childRefs = mutableListOf<DocumentReference>()
        for (sub in subCollections) {
            val snap = runCatching { docRef.collection(sub).get().await() }.getOrNull()
            if (snap != null) {
                childRefs.addAll(snap.documents.map { it.reference })
            }
        }
        if (childRefs.isNotEmpty()) {
            childRefs.chunked(450).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { childRef -> batch.delete(childRef) }
                batch.commit().await()
            }
        }
        docRef.delete().await()
    }

    override suspend fun updateFinalDecision(
        capriceId: String,
        decision: Int,
        decidedAt: Long
    ): Result<Unit> = withContext(ioDispatcher) {
        if (capriceId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("ID de capricho inválido"))
        }
        try {
            db.collection(collectionName)
                .document(capriceId)
                .update(
                    mapOf(
                        "finalDecision" to decision,
                        "finalDecisionAt" to decidedAt
                    )
                )
                .await()
            userCapricesCache.forEach { (uid, entry) ->
                if (entry.caprices.any { it.id == capriceId }) {
                    userCapricesCache.remove(uid, entry)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreCapriceRepo", "Error guardando decisión final para $capriceId: ${e.message}", e)
            Result.failure(e)
        }
    }

    private suspend fun fetchSortedCaprices(userId: String, limit: Int, source: Source?): Pair<List<Caprice>, Int> {
        val indexedQuery = db.collection(collectionName)
            .whereEqualTo("userId", userId)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(limit.toLong())
        return try {
            val snapshot = if (source != null) {
                indexedQuery.get(source).await()
            } else {
                indexedQuery.get().await()
            }
            val parsed = snapshot.documents
                .mapNotNull { doc -> doc.toCapriceOrNull("FirestoreCapriceRepo") }
            parsed to snapshot.documents.size
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.FAILED_PRECONDITION) throw e
            Log.w("FirestoreCapriceRepo", "Índice compuesto (userId, timestamp) aún no disponible; usando ordenación local")
            val fallbackQuery = db.collection(collectionName)
                .whereEqualTo("userId", userId)
                .limit(maxOf(limit, 100).toLong())
            val fallbackSnapshot = if (source != null) {
                fallbackQuery.get(source).await()
            } else {
                fallbackQuery.get().await()
            }
            val parsed = fallbackSnapshot.documents
                .mapNotNull { doc -> doc.toCapriceOrNull("FirestoreCapriceRepo") }
                .sortedByDescending { it.timestamp }
                .take(limit)
            parsed to fallbackSnapshot.documents.size
        }
    }

    override suspend fun getCapricesForUsers(userIds: List<String>, limit: Int): Result<List<Caprice>> =
        withContext(ioDispatcher) {
            val distinctIds = userIds.distinct().filter { it.isNotBlank() }
            if (distinctIds.isEmpty() || limit <= 0) return@withContext Result.success(emptyList())

            try {
                val semaphore = Semaphore(4)
                val merged = coroutineScope {
                    distinctIds.chunked(30).map { chunk ->
                        async {
                            semaphore.withPermit {
                                try {
                                    val snapshot = db.collection(collectionName)
                                        .whereIn("userId", chunk)
                                        .orderBy("timestamp", Query.Direction.DESCENDING)
                                        .limit(limit.toLong())
                                        .get()
                                        .await()
                                    snapshot.documents.mapNotNull { doc ->
                                        doc.toCapriceOrNull("FirestoreCapriceRepo")
                                    }
                                } catch (e: FirebaseFirestoreException) {
                                    if (e.code != FirebaseFirestoreException.Code.FAILED_PRECONDITION) throw e
                                    chunk.flatMap { uid ->
                                        fetchSortedCaprices(uid, limit, source = null).first
                                    }
                                }
                            }
                        }
                    }.awaitAll().flatten()
                }
                Result.success(
                    merged.distinctBy { it.id }
                        .sortedByDescending { it.timestamp }
                        .take(limit)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("FirestoreCapriceRepo", "Error en consulta por lote de amigos: ${e.message}", e)
                Result.failure(e)
            }
        }
}
