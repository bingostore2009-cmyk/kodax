package com.kodax.app.presentation.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kodax.app.data.model.LiveStream
import com.kodax.app.domain.repository.StreamRepository
import com.kodax.app.services.BroadcastServiceState
import com.kodax.app.services.ScreenBroadcastService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LiveDiscoveryUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val selectedCategory: String = "ALL",
    val streams: List<LiveStream> = emptyList(),
    val broadcastState: BroadcastServiceState = BroadcastServiceState(),
    val errorMessage: String? = null
)

class LiveDiscoveryViewModel(
    private val streamRepository: StreamRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow("ALL")
    private val isLoading = MutableStateFlow(true)
    private val errorMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<LiveDiscoveryUiState> = combine(
        streamRepository.observeActiveStreams(),
        searchQuery,
        selectedCategory,
        ScreenBroadcastService.broadcastState,
        errorMessage
    ) { allStreams, query, category, broadcast, error ->
        isLoading.value = false
        val q = query.trim().lowercase()
        val filtered = allStreams.filter { stream ->
            val matchesCategory = category == "ALL" ||
                stream.gameCategory.equals(category, ignoreCase = true)
            val matchesQuery = q.isEmpty() ||
                stream.streamerUsername.lowercase().contains(q) ||
                stream.title.lowercase().contains(q) ||
                stream.gameCategory.lowercase().contains(q)
            matchesCategory && matchesQuery
        }
        LiveDiscoveryUiState(
            isLoading = false,
            searchQuery = query,
            selectedCategory = category,
            streams = filtered,
            broadcastState = broadcast,
            errorMessage = error
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        LiveDiscoveryUiState(isLoading = true)
    )

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectCategory(category: String) {
        selectedCategory.value = category
    }

    fun clearError() {
        errorMessage.value = null
    }

    fun endStaleStreams(uid: String) {
        viewModelScope.launch {
            streamRepository.endAnyStaleStreamsForStreamer(uid)
        }
    }

    class Factory(
        private val streamRepository: StreamRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LiveDiscoveryViewModel(streamRepository) as T
        }
    }
}
