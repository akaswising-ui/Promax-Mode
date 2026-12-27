package com.promax.mode.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.promax.mode.data.GameSessionEntity
import com.promax.mode.data.GameSpaceRepository
import com.promax.mode.data.GlobalGameSettings
import com.promax.mode.model.BoosterMode
import com.promax.mode.model.GameProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class GameSpaceViewModel @Inject constructor(
    private val repository: GameSpaceRepository
) : ViewModel() {

    val profiles: StateFlow<Map<String, GameProfile>> =
        repository.observeProfiles().stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            emptyMap()
        )

    val settings: StateFlow<GlobalGameSettings> =
        repository.settings.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            GlobalGameSettings()
        )

    val recentSessions: StateFlow<List<GameSessionEntity>> =
        repository.observeRecentSessions(8).stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            emptyList()
        )

    fun saveProfile(packageName: String, profile: GameProfile) {
        viewModelScope.launch {
            repository.saveProfile(packageName, profile)
        }
    }

    fun setOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOverlayEnabled(enabled)
        }
    }

    fun setDefaultMode(mode: BoosterMode) {
        viewModelScope.launch {
            repository.setDefaultMode(mode)
        }
    }
}
