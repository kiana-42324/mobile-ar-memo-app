package com.arnote.app.ui.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arnote.app.data.model.Space
import com.arnote.app.data.repository.SpaceRepository
import com.arnote.app.util.LatLng
import com.arnote.app.util.LocationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SpaceListState(
    val loading: Boolean = true,
    val myLocation: LatLng? = null,
    val spaces: List<Space> = emptyList(),
    val errorMessage: String? = null,
)

@HiltViewModel
class SpaceListViewModel @Inject constructor(
    private val locationHelper: LocationHelper,
    private val spaceRepository: SpaceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SpaceListState())
    val state: StateFlow<SpaceListState> = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, errorMessage = null) }
            val here = locationHelper.getCurrentLatLng()
            if (here == null) {
                _state.update { it.copy(loading = false, errorMessage = "위치 권한이 필요합니다") }
                return@launch
            }
            _state.update { it.copy(myLocation = here) }
            spaceRepository.observeNearby(here.lat, here.lng).collect { list ->
                _state.update { it.copy(loading = false, spaces = list) }
            }
        }
    }

    fun createSpace(name: String, onCreated: (Space) -> Unit) {
        val here = _state.value.myLocation ?: return
        viewModelScope.launch {
            val space = spaceRepository.createSpace(name, here.lat, here.lng)
            onCreated(space)
        }
    }
}
