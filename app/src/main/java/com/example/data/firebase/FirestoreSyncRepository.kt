package com.example.data.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class FirestoreProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val selectedPlantId: String = "monstera",
    val autoMode: Boolean = true,
    val minThreshold: Long = 30L,
    val maxThreshold: Long = 70L,
    val powerSource: String = "DUAL_18650",
    val wifiSsid: String = "",
    val rtdbUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreActivityLogDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val detail: String = "",
    val eventType: String = "CLOUD_SYNC",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreOrderDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderCode: String = "",
    val customerName: String = "",
    val phone: String = "",
    val deliveryAddress: String = "",
    val paymentMethod: String = "",
    val itemsSummary: String = "",
    val totalInr: Long = 0L,
    val status: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireMatchedUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user Firestore operation." }
        return uid
    }

    fun observeProfile(userId: String): Flow<FirestoreProfileDoc?> = flow {
        val uid = requireMatchedUserId(userId)
        val path = "users/$uid/settings/profile"
        emitAll(
            db.collection("users").document(uid)
                .collection("settings").document("profile")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            FirestoreProfileDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeActivityLogs(userId: String): Flow<List<FirestoreActivityLogDoc>> = flow {
        val uid = requireMatchedUserId(userId)
        val path = "users/$uid/activity_logs"
        emitAll(
            db.collection("users").document(uid)
                .collection("activity_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreActivityLogDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeOrders(userId: String): Flow<List<FirestoreOrderDoc>> = flow {
        val uid = requireMatchedUserId(userId)
        val path = "users/$uid/orders"
        emitAll(
            db.collection("users").document(uid)
                .collection("orders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreOrderDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertProfile(
        userId: String,
        selectedPlantId: String,
        autoMode: Boolean,
        minThreshold: Int,
        maxThreshold: Int,
        powerSource: String,
        wifiSsid: String,
        rtdbUrl: String
    ): Result<Unit> {
        val docPath = "users/$userId/settings/profile"
        return try {
            val uid = requireMatchedUserId(userId)
            val safeMin = minThreshold.coerceIn(5, 90)
            val safeMax = maxThreshold.coerceIn(safeMin + 1, 98)
            val safePlant = selectedPlantId.ifBlank { "monstera" }.take(50)
            val safePower = if (powerSource == "ADAPTER_5V") "ADAPTER_5V" else "DUAL_18650"
            val safeSsid = wifiSsid.take(64)
            val safeRtdb = rtdbUrl.take(256)

            val docRef = db.collection("users").document(uid)
                .collection("settings").document("profile")
            val existingSnap = docRef.get().await()

            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "selectedPlantId" to safePlant,
                        "autoMode" to autoMode,
                        "minThreshold" to safeMin,
                        "maxThreshold" to safeMax,
                        "powerSource" to safePower,
                        "wifiSsid" to safeSsid,
                        "rtdbUrl" to safeRtdb,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "selectedPlantId" to safePlant,
                        "autoMode" to autoMode,
                        "minThreshold" to safeMin,
                        "maxThreshold" to safeMax,
                        "powerSource" to safePower,
                        "wifiSsid" to safeSsid,
                        "rtdbUrl" to safeRtdb,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addActivityLog(
        userId: String,
        title: String,
        detail: String,
        eventType: String
    ): Result<Unit> {
        val collectionPath = "users/$userId/activity_logs"
        return try {
            val uid = requireMatchedUserId(userId)
            val allowedTypes = setOf("PUMP_ON", "PUMP_OFF", "AUTO_TRIGGER", "LOW_WATER", "CLOUD_SYNC")
            val safeType = if (eventType in allowedTypes) eventType else "CLOUD_SYNC"
            val docRef = db.collection("users").document(uid)
                .collection("activity_logs").document()

            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.ifBlank { "Event" }.take(120),
                    "detail" to detail.ifBlank { "Telemetry update" }.take(240),
                    "eventType" to safeType,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionPath)
            Result.failure(e)
        }
    }

    suspend fun clearActivityLogs(userId: String): Result<Unit> {
        val collectionPath = "users/$userId/activity_logs"
        return try {
            val uid = requireMatchedUserId(userId)
            val snap = db.collection("users").document(uid)
                .collection("activity_logs")
                .limit(50)
                .get()
                .await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, collectionPath)
            Result.failure(e)
        }
    }

    suspend fun createOrder(
        userId: String,
        orderCode: String,
        customerName: String,
        phone: String,
        deliveryAddress: String,
        paymentMethod: String,
        itemsSummary: String,
        totalInr: Int,
        status: String
    ): Result<Unit> {
        val safeDocId = orderCode.removePrefix("#").replace(Regex("[^a-zA-Z0-9_\\-]"), "")
            .ifBlank { "ARI-${System.currentTimeMillis()}" }
        val docPath = "users/$userId/orders/$safeDocId"
        return try {
            val uid = requireMatchedUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("orders").document(safeDocId)

            docRef.set(
                mapOf(
                    "userId" to uid,
                    "orderCode" to orderCode.take(20),
                    "customerName" to customerName.trim().take(100),
                    "phone" to phone.trim().take(20),
                    "deliveryAddress" to deliveryAddress.trim().take(300),
                    "paymentMethod" to paymentMethod.take(50),
                    "itemsSummary" to itemsSummary.take(500),
                    "totalInr" to totalInr.coerceIn(1, 1_000_000),
                    "status" to status.take(60),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
