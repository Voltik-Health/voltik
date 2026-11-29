package com.voltikhealth.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.AlertRepository
import com.voltikhealth.app.data.repo.DeviceRepository
import com.voltikhealth.app.data.repo.GlucoseRepository
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.GlucoseReading
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant

data class HomeState(
    val loading: Boolean = true,
    val latest: GlucoseReading? = null,
    /** The last 3 hours, for the small chart. */
    val recent: List<GlucoseReading> = emptyList(),
    val alerts: List<Alert> = emptyList(),
    val devices: List<Device> = emptyList(),
    /** Set when the glucose part could not be loaded (the rest of the screen still shows). */
    val error: AppError? = null,
    val now: Instant = Instant.EPOCH,
    val acknowledging: Set<String> = emptySet(),
    val ackFailed: Boolean = false,
)

/**
 * The home screen's data. [refresh] runs when the screen opens and every minute
 * while it is visible; each refresh also moves [HomeState.now], so a reading turns
 * "desatualizada" after 10 minutes even with no new data.
 */
class HomeViewModel(
    private val glucose: GlucoseRepository,
    private val alerts: AlertRepository,
    private val devices: DeviceRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeState(now = clock.instant()))
    val state: StateFlow<HomeState> = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            val now = clock.instant()
            val latest = async { glucose.latest() }
            val recent = async { glucose.range(now.minus(WINDOW), now.plusSeconds(60)) }
            val pending = async { alerts.pending() }
            val devs = async { devices.devices() }

            val latestResult = latest.await()
            val recentResult = recent.await()
            _state.update { s ->
                s.copy(
                    loading = false,
                    now = now,
                    // Keep what we had when offline: an old value is shown as "desatualizada", never hidden.
                    latest = latestResult.getOrNull() ?: s.latest.takeIf { latestResult.isFailure },
                    recent = recentResult.getOrNull() ?: s.recent,
                    // Endpoints that are not on the server yet (404) simply show nothing.
                    alerts = pending.await().getOrNull() ?: s.alerts,
                    devices = devs.await().getOrNull() ?: s.devices,
                    error = (latestResult.exceptionOrNull() as? AppError)?.takeIf { it != AppError.NotFound },
                )
            }
        }
    }

    fun acknowledge(id: String) {
        _state.update { it.copy(acknowledging = it.acknowledging + id, ackFailed = false) }
        viewModelScope.launch {
            val result = alerts.acknowledge(id)
            _state.update { s ->
                s.copy(
                    acknowledging = s.acknowledging - id,
                    alerts = if (result.isSuccess) s.alerts.filterNot { it.id == id } else s.alerts,
                    ackFailed = result.isFailure,
                )
            }
        }
    }

    companion object {
        val WINDOW: Duration = Duration.ofHours(3)
    }
}
