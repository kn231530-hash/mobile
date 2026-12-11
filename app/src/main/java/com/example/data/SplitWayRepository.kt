package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class CompanionDraft(
    val name: String,
    val color: CompanionColor,
    val linkedUid: String? = null
)

data class ExpenseItemDraft(
    val label: String,
    val amountMinor: Long,
    val assignedCompanionIds: List<String>
)

class SplitWayRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> wrapFirestoreStream(
        uid: String,
        path: String,
        opType: OperationType,
        upstream: Flow<T>
    ): Flow<T> = upstream.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, opType, path)
        }
        throw error
    }

    fun observeTrips(uid: String): Flow<List<Trip>> = flow {
        require(uid.isNotBlank()) { "Authenticated user ID required" }
        val path = "trips"
        emitAll(
            wrapFirestoreStream(
                uid = uid,
                path = path,
                opType = OperationType.LIST,
                upstream = db.collection("trips")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(Trip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    }
            )
        )
    }

    fun observeTrip(tripId: String, uid: String): Flow<Trip?> = flow {
        require(uid.isNotBlank() && tripId.isNotBlank())
        val path = "trips/$tripId"
        emitAll(
            wrapFirestoreStream(
                uid = uid,
                path = path,
                opType = OperationType.GET,
                upstream = db.collection("trips").document(tripId)
                    .snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(Trip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else {
                            null
                        }
                    }
            )
        )
    }

    fun observeCompanions(tripId: String, uid: String): Flow<List<Companion>> = flow {
        require(uid.isNotBlank() && tripId.isNotBlank())
        val path = "trips/$tripId/companions"
        emitAll(
            wrapFirestoreStream(
                uid = uid,
                path = path,
                opType = OperationType.LIST,
                upstream = db.collection("trips").document(tripId)
                    .collection("companions")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(Companion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                    }
            )
        )
    }

    fun observeExpenses(tripId: String, uid: String): Flow<List<Expense>> = flow {
        require(uid.isNotBlank() && tripId.isNotBlank())
        val path = "trips/$tripId/expenses"
        emitAll(
            wrapFirestoreStream(
                uid = uid,
                path = path,
                opType = OperationType.LIST,
                upstream = db.collection("trips").document(tripId)
                    .collection("expenses")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(Expense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.expenseDateMillis }
                    }
            )
        )
    }

    fun observeSettlements(tripId: String, uid: String): Flow<List<Settlement>> = flow {
        require(uid.isNotBlank() && tripId.isNotBlank())
        val path = "trips/$tripId/settlements"
        emitAll(
            wrapFirestoreStream(
                uid = uid,
                path = path,
                opType = OperationType.LIST,
                upstream = db.collection("trips").document(tripId)
                    .collection("settlements")
                    .whereArrayContains("memberUids", uid)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(Settlement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.settledAtMillis }
                    }
            )
        )
    }

    suspend fun getExpenseItems(tripId: String, expenseId: String): Result<List<ExpenseItem>> {
        val path = "trips/$tripId/expenses/$expenseId/items"
        return try {
            val uid = requireUserId()
            val snapshot = db.collection("trips").document(tripId)
                .collection("expenses").document(expenseId)
                .collection("items")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val items = snapshot.toObjects(
                ExpenseItem::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun createTripWithCompanions(
        title: String,
        destination: String,
        baseCurrency: String,
        categoryTheme: CategoryTheme,
        companions: List<CompanionDraft>
    ): Result<String> {
        var path = "trips"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 80) {
                "Trip title must be 1 to 80 characters"
            }
            require(baseCurrency.length == 3) { "Invalid currency code" }
            require(companions.isNotEmpty() && companions.size <= 20) {
                "Add between 1 and 20 travelers"
            }

            val tripRef = db.collection("trips").document()
            path = tripRef.path
            val memberUids = listOf(uid)

            val batch = db.batch()
            batch.set(
                tripRef,
                buildTripCreatePayload(
                    ownerId = uid,
                    memberUids = memberUids,
                    title = cleanTitle,
                    destination = destination,
                    baseCurrency = baseCurrency,
                    categoryTheme = categoryTheme,
                    customRates = emptyMap()
                )
            )

            companions.forEach { draft ->
                val compRef = tripRef.collection("companions").document()
                batch.set(
                    compRef,
                    buildCompanionCreatePayload(
                        tripId = tripRef.id,
                        ownerId = uid,
                        memberUids = memberUids,
                        name = draft.name,
                        colorToken = draft.color,
                        linkedUid = draft.linkedUid
                    )
                )
            }

            batch.commit().await()
            Result.success(tripRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTripDetails(
        tripId: String,
        title: String,
        destination: String,
        baseCurrency: String,
        categoryTheme: CategoryTheme,
        customRates: Map<String, Double>
    ): Result<Unit> {
        val path = "trips/$tripId"
        return try {
            requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 80) {
                "Trip title must be 1 to 80 characters"
            }
            val payload = mapOf(
                "title" to cleanTitle,
                "destination" to destination.trim().take(80),
                "baseCurrency" to baseCurrency.uppercase(),
                "categoryTheme" to categoryTheme.name,
                "customRates" to customRates,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("trips").document(tripId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTripCustomRate(
        tripId: String,
        existingRates: Map<String, Double>,
        currencyCode: String,
        rateToBase: Double
    ): Result<Unit> {
        val path = "trips/$tripId"
        return try {
            requireUserId()
            require(currencyCode.length == 3 && rateToBase > 0.0) { "Invalid exchange rate" }
            val updatedRates = existingRates.toMutableMap().apply {
                put(currencyCode.uppercase(), rateToBase)
            }
            require(updatedRates.size <= 30) { "Too many custom rates" }
            db.collection("trips").document(tripId)
                .update(
                    mapOf(
                        "customRates" to updatedRates,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addCompanion(
        trip: Trip,
        name: String,
        color: CompanionColor
    ): Result<Unit> {
        val path = "trips/${trip.id}/companions"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            require(cleanName.isNotEmpty() && cleanName.length <= 40) {
                "Traveler name must be 1 to 40 characters"
            }
            val compRef = db.collection("trips").document(trip.id)
                .collection("companions").document()
            compRef.set(
                buildCompanionCreatePayload(
                    tripId = trip.id,
                    ownerId = uid,
                    memberUids = trip.memberUids.ifEmpty { listOf(uid) },
                    name = cleanName,
                    colorToken = color,
                    linkedUid = null
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeCompanion(tripId: String, companionId: String): Result<Unit> {
        val path = "trips/$tripId/companions/$companionId"
        return try {
            requireUserId()
            db.collection("trips").document(tripId)
                .collection("companions").document(companionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveExpenseWithItems(
        trip: Trip,
        existingExpenseId: String?,
        title: String,
        category: ExpenseCategory,
        currencyCode: String,
        amountMinor: Long,
        exchangeRateToBase: Double,
        baseAmountMinor: Long,
        paidByCompanionId: String,
        splitMode: SplitMode,
        allocationsMinor: Map<String, Long>,
        splitWeights: Map<String, Double>,
        notes: String,
        expenseDateMillis: Long,
        itemizedDrafts: List<ExpenseItemDraft>
    ): Result<String> {
        var path = "trips/${trip.id}/expenses"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.isNotEmpty() && cleanTitle.length <= 100) {
                "Title must be 1 to 100 characters"
            }
            require(amountMinor > 0L) { "Amount must be greater than zero" }
            require(exchangeRateToBase > 0.0) { "Exchange rate must be positive" }
            require(allocationsMinor.isNotEmpty() && allocationsMinor.size <= 30) {
                "At least one traveler must be in the split"
            }
            val memberUids = trip.memberUids.ifEmpty { listOf(uid) }
            val expensesCol = db.collection("trips").document(trip.id).collection("expenses")
            val expenseRef = if (existingExpenseId.isNullOrBlank()) {
                expensesCol.document()
            } else {
                expensesCol.document(existingExpenseId)
            }
            path = expenseRef.path

            // Fetch old items if editing so we can remove them cleanly in the same batch
            val oldItemsSnapshot = if (!existingExpenseId.isNullOrBlank()) {
                expenseRef.collection("items")
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
            } else null

            val batch = db.batch()
            if (existingExpenseId.isNullOrBlank()) {
                val createPayload = mapOf(
                    "tripId" to trip.id,
                    "createdByUid" to uid,
                    "memberUids" to memberUids,
                    "title" to cleanTitle,
                    "category" to category.name,
                    "currencyCode" to currencyCode.uppercase(),
                    "amountMinor" to amountMinor,
                    "exchangeRateToBase" to exchangeRateToBase,
                    "baseAmountMinor" to baseAmountMinor,
                    "paidByCompanionId" to paidByCompanionId,
                    "splitMode" to splitMode.name,
                    "allocationsMinor" to allocationsMinor,
                    "splitWeights" to splitWeights.takeIf { it.isNotEmpty() },
                    "notes" to notes.trim().take(300).ifEmpty { null },
                    "expenseDateMillis" to expenseDateMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterNonNullValues()
                batch.set(expenseRef, createPayload)
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "title" to cleanTitle,
                    "category" to category.name,
                    "currencyCode" to currencyCode.uppercase(),
                    "amountMinor" to amountMinor,
                    "exchangeRateToBase" to exchangeRateToBase,
                    "baseAmountMinor" to baseAmountMinor,
                    "paidByCompanionId" to paidByCompanionId,
                    "splitMode" to splitMode.name,
                    "allocationsMinor" to allocationsMinor,
                    "splitWeights" to splitWeights,
                    "notes" to notes.trim().take(300),
                    "expenseDateMillis" to expenseDateMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.update(expenseRef, updatePayload)
            }

            oldItemsSnapshot?.documents?.forEach { doc ->
                batch.delete(doc.reference)
            }

            if (splitMode == SplitMode.ITEMIZED) {
                itemizedDrafts.forEach { draft ->
                    val itemRef = expenseRef.collection("items").document()
                    batch.set(
                        itemRef,
                        mapOf(
                            "expenseId" to expenseRef.id,
                            "tripId" to trip.id,
                            "memberUids" to memberUids,
                            "label" to draft.label.trim().take(80),
                            "amountMinor" to draft.amountMinor,
                            "assignedCompanionIds" to draft.assignedCompanionIds.take(20),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(expenseRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(tripId: String, expenseId: String): Result<Unit> {
        val path = "trips/$tripId/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            val expenseRef = db.collection("trips").document(tripId)
                .collection("expenses").document(expenseId)
            val itemsSnapshot = expenseRef.collection("items")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val batch = db.batch()
            itemsSnapshot.documents.forEach { batch.delete(it.reference) }
            batch.delete(expenseRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordSettlement(
        trip: Trip,
        fromCompanionId: String,
        toCompanionId: String,
        currencyCode: String,
        amountMinor: Long,
        exchangeRateToBase: Double,
        baseAmountMinor: Long,
        note: String,
        settledAtMillis: Long
    ): Result<Unit> {
        val path = "trips/${trip.id}/settlements"
        return try {
            val uid = requireUserId()
            require(fromCompanionId != toCompanionId) { "Payer and recipient must be different" }
            require(amountMinor > 0L && baseAmountMinor > 0L) { "Settlement amount must be positive" }
            val memberUids = trip.memberUids.ifEmpty { listOf(uid) }
            val docRef = db.collection("trips").document(trip.id)
                .collection("settlements").document()
            val payload = mapOf(
                "tripId" to trip.id,
                "createdByUid" to uid,
                "memberUids" to memberUids,
                "fromCompanionId" to fromCompanionId,
                "toCompanionId" to toCompanionId,
                "currencyCode" to currencyCode.uppercase(),
                "amountMinor" to amountMinor,
                "exchangeRateToBase" to exchangeRateToBase,
                "baseAmountMinor" to baseAmountMinor,
                "note" to note.trim().take(200).ifEmpty { null },
                "settledAtMillis" to settledAtMillis,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterNonNullValues()
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSettlement(tripId: String, settlementId: String): Result<Unit> {
        val path = "trips/$tripId/settlements/$settlementId"
        return try {
            requireUserId()
            db.collection("trips").document(tripId)
                .collection("settlements").document(settlementId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTrip(tripId: String): Result<Unit> {
        val path = "trips/$tripId"
        return try {
            val uid = requireUserId()
            val tripRef = db.collection("trips").document(tripId)
            val companions = tripRef.collection("companions").whereArrayContains("memberUids", uid).get().await()
            val expenses = tripRef.collection("expenses").whereArrayContains("memberUids", uid).get().await()
            val settlements = tripRef.collection("settlements").whereArrayContains("memberUids", uid).get().await()

            val batch = db.batch()
            for (expDoc in expenses.documents) {
                val items = expDoc.reference.collection("items").whereArrayContains("memberUids", uid).get().await()
                items.documents.forEach { batch.delete(it.reference) }
                batch.delete(expDoc.reference)
            }
            companions.documents.forEach { batch.delete(it.reference) }
            settlements.documents.forEach { batch.delete(it.reference) }
            batch.delete(tripRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addCollaboratorUid(trip: Trip, collaboratorUid: String): Result<Unit> {
        val path = "trips/${trip.id}"
        return try {
            val uid = requireUserId()
            require(trip.ownerId == uid) { "Only the trip creator can invite collaborators" }
            val trimmed = collaboratorUid.trim()
            require(trimmed.isNotEmpty() && trimmed.length <= 128) { "Invalid collaborator UID" }
            if (trimmed in trip.memberUids) return Result.success(Unit)
            val updatedMembers = (trip.memberUids + trimmed).distinct()
            require(updatedMembers.size <= 20) { "Maximum 20 collaborators per trip" }

            val tripRef = db.collection("trips").document(trip.id)
            val companions = tripRef.collection("companions").whereArrayContains("memberUids", uid).get().await()
            val expenses = tripRef.collection("expenses").whereArrayContains("memberUids", uid).get().await()
            val settlements = tripRef.collection("settlements").whereArrayContains("memberUids", uid).get().await()

            val batch = db.batch()
            batch.update(tripRef, mapOf("memberUids" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp()))
            companions.documents.forEach {
                batch.update(it.reference, mapOf("memberUids" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp()))
            }
            for (expDoc in expenses.documents) {
                batch.update(expDoc.reference, mapOf("memberUids" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp()))
                val items = expDoc.reference.collection("items").whereArrayContains("memberUids", uid).get().await()
                items.documents.forEach {
                    batch.update(it.reference, mapOf("memberUids" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp()))
                }
            }
            settlements.documents.forEach {
                batch.update(it.reference, mapOf("memberUids" to updatedMembers, "updatedAt" to FieldValue.serverTimestamp()))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
