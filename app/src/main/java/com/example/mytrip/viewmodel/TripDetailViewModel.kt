package com.example.mytrip.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.example.mytrip.model.Expense
import com.example.mytrip.model.PlaceEntity
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TripDetailViewModel(private val repository: TripRepository) : ViewModel() {

    val allPlaces: LiveData<List<PlaceEntity>> = repository.allPlaces.asLiveData(Dispatchers.IO)
    val allTrips: LiveData<List<TripEntity>> = repository.allTrips.asLiveData(Dispatchers.IO)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureSeeded()
        }
    }

    fun getTripById(tripId: Int): LiveData<TripEntity?> {
        return repository.getTripById(tripId).asLiveData(Dispatchers.IO)
    }

    fun addStop(
        tripId: Int,
        dayIndex: Int,
        placeId: String,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val added = repository.addStopToTrip(tripId, dayIndex, placeId)
            if (onResult != null) {
                withContext(Dispatchers.Main) {
                    onResult(added)
                }
            }
        }
    }

    fun removeStop(tripId: Int, dayIndex: Int, stopIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeStopFromTrip(tripId, dayIndex, stopIndex)
        }
    }

    fun addExpense(tripId: Int, expense: Expense) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addExpense(tripId, expense)
        }
    }

    fun removeExpense(tripId: Int, expenseIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeExpense(tripId, expenseIndex)
        }
    }

    fun togglePackingItem(tripId: Int, itemIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.togglePackingItem(tripId, itemIndex)
        }
    }

    fun addPackingItem(tripId: Int, title: String, category: String = "Đồ cá nhân") {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addPackingItem(tripId, title, category)
        }
    }

    fun addNote(tripId: Int, content: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addNote(tripId, content)
        }
    }

    fun removeNote(tripId: Int, noteIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeNote(tripId, noteIndex)
        }
    }

    fun addMemoryPhoto(tripId: Int, imageResId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addMemoryPhoto(tripId, imageResId)
        }
    }

    fun addMemoryUri(tripId: Int, uriString: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addMemoryUri(tripId, uriString)
        }
    }

    suspend fun insertTrip(trip: TripEntity): Long = withContext(Dispatchers.IO) {
        repository.insertTrip(trip)
    }

    suspend fun updateTrip(trip: TripEntity) = withContext(Dispatchers.IO) {
        repository.updateTrip(trip)
    }

    fun searchGooglePlaces(
        query: String,
        onResult: (Result<List<PlaceEntity>>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.searchGooglePlaces(query)
            withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun saveAndAddGoogleStop(
        tripId: Int,
        dayIndex: Int,
        place: PlaceEntity,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveDiscoveredPlace(place)
            val added = repository.addStopToTrip(tripId, dayIndex, place.id)
            withContext(Dispatchers.Main) {
                onResult(added)
            }
        }
    }
}
