package ec.edu.unesum.lumbre.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ec.edu.unesum.lumbre.data.SensorRepository
import ec.edu.unesum.lumbre.model.Sensor
import ec.edu.unesum.lumbre.model.buildSensors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

data class UiState(
    val sensors: List<Sensor> = emptyList(),
    val isAdmin: Boolean = false,
    val isLoading: Boolean = true,
    val connectionFailed: Boolean = false,
    val actionError: String? = null,
)

enum class LoginResult { SUCCESS, NOT_ADMIN, ERROR }

class LumbreViewModel(
    private val repository: SensorRepository = SensorRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        // Re-derive statuses every 10s so a silent sensor flips to
        // disconnected shortly after the 60s staleness threshold, even
        // without a database write (local recomputation, no network).
        val ticks = flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(10.seconds)
            }
        }
        viewModelScope.launch {
            combine(repository.observeRaw(), ticks) { raw, now ->
                buildSensors(raw.sensors, raw.readings, now)
            }.catch {
                _state.update { it.copy(isLoading = false, connectionFailed = true) }
            }.collect { sensors ->
                _state.update { it.copy(sensors = sensors, isLoading = false, connectionFailed = false) }
            }
        }
        viewModelScope.launch {
            try {
                val isAdmin = repository.isCurrentUserAdmin()
                _state.update { it.copy(isAdmin = isAdmin) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No stored session or token check failed: stay logged out.
            }
        }
    }

    fun login(email: String, password: String, onResult: (LoginResult, String?) -> Unit) {
        viewModelScope.launch {
            try {
                if (repository.signInAdmin(email, password)) {
                    _state.update { it.copy(isAdmin = true) }
                    onResult(LoginResult.SUCCESS, null)
                } else {
                    onResult(LoginResult.NOT_ADMIN, null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(LoginResult.ERROR, e.message)
            }
        }
    }

    fun logout() {
        repository.signOut()
        _state.update { it.copy(isAdmin = false) }
    }

    fun addDevice(deviceId: String, name: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                repository.linkDevice(deviceId.trim().uppercase(), name.trim())
                onResult(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(e.message)
            }
        }
    }

    fun deleteDevice(sensor: Sensor) {
        viewModelScope.launch {
            try {
                repository.unlinkDevice(sensor.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(actionError = e.message) }
            }
        }
    }

    fun clearActionError() = _state.update { it.copy(actionError = null) }
}
