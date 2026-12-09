package com.example.caprichometro.infrastructure.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.example.caprichometro.domain.model.CapriceReportReason
import com.example.caprichometro.domain.repository.CapriceReportRepository
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class FirestoreCapriceReportRepository(
    context: Context? = null,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : CapriceReportRepository {

    companion object {
        internal const val REPORTS_COLLECTION = "reports"
        internal const val USER_REPORTED_COLLECTION = "reportedCaprices"
        private const val PREFS_NAME = "caprichometro_reported_caprices"
        private const val KEY_PREFIX = "reported_"
    }

    private val prefs = context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val memoryCache = ConcurrentHashMap<String, Set<String>>()

    override suspend fun reportCaprice(
        capriceId: String,
        capriceOwnerUserId: String,
        reporterId: String,
        reason: CapriceReportReason,
        details: String
    ): Result<Unit> = withContext(ioDispatcher) {
        try {
            val capriceReportRef = db.collection("caprices")
                .document(capriceId)
                .collection(REPORTS_COLLECTION)
                .document(reporterId)
            val userReportedRef = db.collection("users")
                .document(reporterId)
                .collection(USER_REPORTED_COLLECTION)
                .document(capriceId)

            val batch = db.batch()
            batch.set(
                capriceReportRef,
                mapOf(
                    "capriceId" to capriceId,
                    "reporterUserId" to reporterId,
                    "capriceOwnerUserId" to capriceOwnerUserId,
                    "reason" to reason.wireValue,
                    "details" to details,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                userReportedRef,
                mapOf(
                    "capriceId" to capriceId,
                    "capriceOwnerUserId" to capriceOwnerUserId,
                    "reason" to reason.wireValue,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            val updated = getCachedReportedCapriceIds(reporterId) + capriceId
            persistLocally(reporterId, updated)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreReportRepo", "Error denunciando capricho $capriceId: ${e.message}", e)
            Result.failure(e)
        }
    }

    override suspend fun getReportedCapriceIds(reporterId: String): Result<Set<String>> =
        withContext(ioDispatcher) {
            if (reporterId.isBlank()) return@withContext Result.success(emptySet())
            try {
                val snapshot = db.collection("users")
                    .document(reporterId)
                    .collection(USER_REPORTED_COLLECTION)
                    .get()
                    .await()
                val remoteIds = snapshot.documents.map { it.id }.toSet()
                val merged = getCachedReportedCapriceIds(reporterId) + remoteIds
                persistLocally(reporterId, merged)
                Result.success(merged)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("FirestoreReportRepo", "No se pudieron leer denuncias remotas de $reporterId: ${e.message}")
                Result.failure(e)
            }
        }

    override fun getCachedReportedCapriceIds(reporterId: String): Set<String> {
        if (reporterId.isBlank()) return emptySet()
        memoryCache[reporterId]?.let { return it }
        val local = prefs?.getStringSet("$KEY_PREFIX$reporterId", emptySet())?.toSet().orEmpty()
        memoryCache[reporterId] = local
        return local
    }

    override fun clearLocalCache(reporterId: String?) {
        if (reporterId.isNullOrBlank()) {
            memoryCache.clear()
            prefs?.edit { clear() }
        } else {
            memoryCache.remove(reporterId)
            prefs?.edit { remove("$KEY_PREFIX$reporterId") }
        }
    }

    private fun persistLocally(reporterId: String, ids: Set<String>) {
        memoryCache[reporterId] = ids
        prefs?.edit { putStringSet("$KEY_PREFIX$reporterId", ids) }
    }
}
