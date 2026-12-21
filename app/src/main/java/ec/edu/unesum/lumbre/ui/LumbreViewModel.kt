package ec.edu.unesum.lumbre.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ec.edu.unesum.lumbre.data.DocentesRepository
import ec.edu.unesum.lumbre.data.ParalelosRepository
import ec.edu.unesum.lumbre.data.SensorRepository
import ec.edu.unesum.lumbre.model.Sensor
import ec.edu.unesum.lumbre.model.buildSensors
import ec.edu.unesum.lumbre.model.statusNowMs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

data class UiState(
    val sensors: List<Sensor> = emptyList(),
    val isAdmin: Boolean = false,
    val email: String? = null,
    val isLoading: Boolean = true,
    val isConnected: Boolean = true,
    val connectionFailed: Boolean = false,
    val actionError: String? = null,
)

enum class LoginResult { SUCCESS, NOT_ADMIN, ERROR }

class LumbreViewModel(
    private val repository: SensorRepository = SensorRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val paralelosRepository = ParalelosRepository()
    private val docentesRepository = DocentesRepository()

    // Tick driving status re-derivation; onResume() pokes it so returning
    // to the foreground recomputes immediately instead of waiting one cycle.
    private val tick = MutableStateFlow(System.currentTimeMillis())
    private val lastDataAt = MutableStateFlow(0L)

    init {
        // Re-derive statuses every 10s so a silent sensor flips to
        // disconnected shortly after the 60s staleness threshold, even
        // without a database write (local recomputation, no network).
        // While the phone itself is offline, statuses freeze at the last
        // data arrival (see statusNowMs) instead of flipping every sensor
        // to disconnected just because the phone was asleep.
        viewModelScope.launch {
            while (true) {
                tick.value = System.currentTimeMillis()
                delay(10.seconds)
            }
        }
        viewModelScope.launch {
            combine(
                repository.observeRaw().onEach { lastDataAt.value = System.currentTimeMillis() },
                tick,
                repository.observeConnected(),
                paralelosRepository.observeAssignments(),
                docentesRepository.observeTeacherAssignments(),
            ) { raw, now, connected, assignments, teacherAssignments ->
                buildSensors(raw.sensors, raw.readings, statusNowMs(now, connected, lastDataAt.value), assignments, teacherAssignments) to connected
            }.catch {
                _state.update { it.copy(isLoading = false, connectionFailed = true) }
            }.collect { (sensors, connected) ->
                _state.update {
                    it.copy(
                        sensors = sensors,
                        isLoading = false,
                        isConnected = connected,
                        connectionFailed = false,
                    )
                }
            }
        }
        viewModelScope.launch {
            try {
                val isAdmin = repository.isCurrentUserAdmin()
                _state.update {
                    it.copy(isAdmin = isAdmin, email = if (isAdmin) repository.currentUserEmail() else null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No stored session or token check failed: stay logged out.
            }
        }
    }

    /** Called when the UI returns to the foreground: recompute statuses now. */
    fun onResume() {
        tick.value = System.currentTimeMillis()
    }

    fun login(email: String, password: String, onResult: (LoginResult, String?) -> Unit) {
        viewModelScope.launch {
            try {
                if (repository.signInAdmin(email, password)) {
                    _state.update { it.copy(isAdmin = true, email = email) }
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
        _state.update { it.copy(isAdmin = false, email = null) }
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

    /** Renames via linkDevice, which updates the name of an existing owned sensor. */
    fun renameDevice(sensor: Sensor, name: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            try {
                repository.linkDevice(sensor.id, name.trim())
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
