package com.voltikhealth.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.AlertRepository
import com.voltikhealth.app.data.repo.GlucoseRepository
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.GlucoseStats
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant

enum class Period(val length: Duration) {
    Day(Duration.ofHours(24)),
    Week(Duration.ofDays(7)),
    Month(Duration.ofDays(30)),
}

data class HistoryState(
    val period: Period = Period.Day,
    val loading: Boolean = true,
    val from: Instant = Instant.EPOCH,
    val to: Instant = Instant.EPOCH,
    val readings: List<GlucoseReading> = emptyList(),
    val stats: GlucoseStats? = null,
    val alerts: List<Alert> = emptyList(),
    val error: AppError? = null,
)

/** Readings, time-in-range figures and alerts for the last day, week or month. */
class HistoryViewModel(
    private val glucose: GlucoseRepository,
    private val alerts: AlertRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _state = MutableStateFlow(HistoryState())
    val state: StateFlow<HistoryState> = _state.asStateFlow()
    private var job: Job? = null

    init { load(Period.Day) }

    fun select(period: Period) {
        if (period != _state.value.period || _state.value.error != null) load(period)
    }

    fun retry() = load(_state.value.period)

    private fun load(period: Period) {
        job?.cancel()
        val to = clock.instant()
        val from = to.minus(period.length)
        _state.update { it.copy(period = period, loading = true, error = null, from = from, to = to) }
        job = viewModelScope.launch {
            val readings = async { glucose.range(from, to) }
            val alertList = async { alerts.since(from) }
            val r = readings.await()
            val list = r.getOrElse { if (it == AppError.NotFound) emptyList() else null }
            _state.update {
                it.copy(
                    loading = false,
                    readings = list ?: emptyList(),
                    stats = list?.let { l -> GlucoseStats.compute(l, from, to) },
                    alerts = alertList.await().getOrNull().orEmpty().sortedByDescending { a -> a.triggeredAt },
                    error = if (list == null) r.exceptionOrNull() as? AppError ?: AppError.Server else null,
                )
            }
        }
    }
}
