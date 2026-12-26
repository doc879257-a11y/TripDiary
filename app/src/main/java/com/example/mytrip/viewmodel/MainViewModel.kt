package com.example.mytrip.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.example.mytrip.model.PlaceEntity
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.RouteDirectionsResult
import com.example.mytrip.repository.TripRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(private val repository: TripRepository) : ViewModel() {

    val allPlaces: LiveData<List<PlaceEntity>> = repository.allPlaces.asLiveData(Dispatchers.IO)
    val favoritePlaces: LiveData<List<PlaceEntity>> = repository.favoritePlaces.asLiveData(Dispatchers.IO)
    val allTrips: LiveData<List<TripEntity>> = repository.allTrips.asLiveData(Dispatchers.IO)

    val searchQuery = MutableLiveData("")
    val tripSearchQuery = MutableLiveData("")
    val tripFilter = MutableLiveData("Tất cả")
    val favFilter = MutableLiveData("Tất cả")
    val mapTripFilterId = MutableLiveData<Int?>(null)
    val selectedMapPlaceId = MutableLiveData<String?>(null)
    val onlineSearchResults = MutableLiveData<List<PlaceEntity>>(emptyList())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureSeeded()
            repository.syncFromRemote()
        }
    }

    fun fetchRouteDirections(
        stops: List<PlaceEntity>,
        onResult: (RouteDirectionsResult) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val route = repository.fetchRouteDirections(stops)
            withContext(Dispatchers.Main) {
                onResult(route)
            }
        }
    }

    fun searchOnlinePlaces(
        query: String,
        onDone: (Result<List<PlaceEntity>>) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.searchGooglePlaces(query)
            withContext(Dispatchers.Main) {
                result.onSuccess { list ->
                    onlineSearchResults.value = list
                }
                onDone(result)
            }
        }
    }

    fun saveDiscoveredPlace(place: PlaceEntity, onSaved: (() -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveDiscoveredPlace(place)
            if (onSaved != null) {
                withContext(Dispatchers.Main) { onSaved() }
            }
        }
    }

    fun syncWithServer(onDone: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repository.syncFromRemote()
            if (onDone != null) {
                withContext(Dispatchers.Main) { onDone(ok) }
            }
        }
    }

    fun toggleFavorite(place: PlaceEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateFavorite(place.id, !place.isFavorite)
        }
    }

    fun updateFavorite(placeId: String, isFav: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateFavorite(placeId, isFav)
        }
    }

    fun deleteTrip(trip: TripEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteTrip(trip)
        }
    }

    fun addStopToTrip(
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

    fun resetData(onDone: (() -> Unit)? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.resetData()
            if (onDone != null) {
                withContext(Dispatchers.Main) {
                    onDone()
                }
            }
        }
    }
}
