package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CategoryTheme
import com.example.data.CompanionDraft
import com.example.data.SplitWayRepository
import com.example.data.Trip
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TripsViewModel(
    private val repository: SplitWayRepository,
    private val currentUserId: String
) : ViewModel() {

    val tripsState: StateFlow<UiState<List<Trip>>> = repository.observeTrips(currentUserId)
        .map<List<Trip>, UiState<List<Trip>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing trips", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load trips"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun createTrip(
        title: String,
        destination: String,
        baseCurrency: String,
        categoryTheme: CategoryTheme,
        companions: List<CompanionDraft>,
        onCreated: (String) -> Unit
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.createTripWithCompanions(
                title = title,
                destination = destination,
                baseCurrency = baseCurrency,
                categoryTheme = categoryTheme,
                companions = companions
            )
            _isSaving.value = false
            result.onSuccess { tripId ->
                onCreated(tripId)
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not create trip"
            }
        }
    }

    private companion object {
        const val TAG = "TripsVM"
    }
}
