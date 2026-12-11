package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CategoryTheme
import com.example.data.Companion
import com.example.data.CompanionColor
import com.example.data.Expense
import com.example.data.ExpenseCategory
import com.example.data.ExpenseItem
import com.example.data.ExpenseItemDraft
import com.example.data.Settlement
import com.example.data.SplitMode
import com.example.data.SplitWayRepository
import com.example.data.Trip
import com.example.domain.SplitCalculator
import com.example.domain.TripSettleSummary
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TripDetailBundle(
    val trip: Trip,
    val companions: List<Companion>,
    val expenses: List<Expense>,
    val settlements: List<Settlement>,
    val settleSummary: TripSettleSummary
)

class TripDetailViewModel(
    private val repository: SplitWayRepository,
    private val tripId: String,
    private val currentUserId: String
) : ViewModel() {

    val detailState: StateFlow<UiState<TripDetailBundle>> = combine(
        repository.observeTrip(tripId, currentUserId),
        repository.observeCompanions(tripId, currentUserId),
        repository.observeExpenses(tripId, currentUserId),
        repository.observeSettlements(tripId, currentUserId)
    ) { trip, companions, expenses, settlements ->
        if (trip == null) {
            UiState.Error("Trip not found or removed")
        } else {
            val summary = SplitCalculator.computeSettleUpSummary(
                companions = companions,
                expenses = expenses,
                settlements = settlements
            )
            UiState.Success(
                TripDetailBundle(
                    trip = trip,
                    companions = companions,
                    expenses = expenses,
                    settlements = settlements,
                    settleSummary = summary
                )
            )
        }
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing trip detail", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load trip details"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    suspend fun loadExpenseItems(expenseId: String): List<ExpenseItem> {
        return repository.getExpenseItems(tripId, expenseId).getOrElse { emptyList() }
    }

    fun saveExpense(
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
        itemizedDrafts: List<ExpenseItemDraft>,
        onSaved: () -> Unit
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveExpenseWithItems(
                trip = trip,
                existingExpenseId = existingExpenseId,
                title = title,
                category = category,
                currencyCode = currencyCode,
                amountMinor = amountMinor,
                exchangeRateToBase = exchangeRateToBase,
                baseAmountMinor = baseAmountMinor,
                paidByCompanionId = paidByCompanionId,
                splitMode = splitMode,
                allocationsMinor = allocationsMinor,
                splitWeights = splitWeights,
                notes = notes,
                expenseDateMillis = expenseDateMillis,
                itemizedDrafts = itemizedDrafts
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = if (existingExpenseId == null) "Expense added" else "Expense updated"
                onSaved()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not save expense"
            }
        }
    }

    fun deleteExpense(expenseId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteExpense(tripId, expenseId)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Expense removed"
                onDeleted()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not remove expense"
            }
        }
    }

    fun recordSettlement(
        trip: Trip,
        fromCompanionId: String,
        toCompanionId: String,
        currencyCode: String,
        amountMinor: Long,
        exchangeRateToBase: Double,
        baseAmountMinor: Long,
        note: String,
        onSaved: () -> Unit
    ) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.recordSettlement(
                trip = trip,
                fromCompanionId = fromCompanionId,
                toCompanionId = toCompanionId,
                currencyCode = currencyCode,
                amountMinor = amountMinor,
                exchangeRateToBase = exchangeRateToBase,
                baseAmountMinor = baseAmountMinor,
                note = note,
                settledAtMillis = System.currentTimeMillis()
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Payment recorded"
                onSaved()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not record payment"
            }
        }
    }

    fun deleteSettlement(settlementId: String) {
        viewModelScope.launch {
            val result = repository.deleteSettlement(tripId, settlementId)
            result.onSuccess {
                _snackbarMessage.value = "Settlement deleted"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not delete settlement"
            }
        }
    }

    fun addCompanion(trip: Trip, name: String, color: CompanionColor, onAdded: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addCompanion(trip, name, color)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Added $name to trip"
                onAdded()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not add traveler"
            }
        }
    }

    fun removeCompanion(companionId: String) {
        viewModelScope.launch {
            val result = repository.removeCompanion(tripId, companionId)
            result.onSuccess {
                _snackbarMessage.value = "Traveler removed"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not remove traveler"
            }
        }
    }

    fun updateCustomRate(trip: Trip, currencyCode: String, rateToBase: Double) {
        viewModelScope.launch {
            val result = repository.updateTripCustomRate(
                tripId = trip.id,
                existingRates = trip.customRates,
                currencyCode = currencyCode,
                rateToBase = rateToBase
            )
            result.onSuccess {
                _snackbarMessage.value = "Updated $currencyCode rate"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not update rate"
            }
        }
    }

    fun updateTripSettings(
        trip: Trip,
        title: String,
        destination: String,
        baseCurrency: String,
        theme: CategoryTheme,
        onUpdated: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateTripDetails(
                tripId = trip.id,
                title = title,
                destination = destination,
                baseCurrency = baseCurrency,
                categoryTheme = theme,
                customRates = trip.customRates
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Trip updated"
                onUpdated()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not update trip"
            }
        }
    }

    fun addCollaborator(trip: Trip, collaboratorUid: String, onAdded: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addCollaboratorUid(trip, collaboratorUid)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Collaborator invited"
                onAdded()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not add collaborator"
            }
        }
    }

    fun deleteTrip(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteTrip(tripId)
            _isBusy.value = false
            result.onSuccess {
                onDeleted()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not delete trip"
            }
        }
    }

    private companion object {
        const val TAG = "TripDetailVM"
    }
}
