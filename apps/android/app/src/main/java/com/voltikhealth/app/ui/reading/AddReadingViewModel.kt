package com.voltikhealth.app.ui.reading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voltikhealth.app.data.repo.GlucoseRepository
import com.voltikhealth.app.domain.Clinical
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

data class AddReadingState(
    val text: String = "",
    val measuredAt: Instant,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: Throwable? = null,
) {
    val value: Int? get() = text.toIntOrNull()
    val valid: Boolean get() = value?.let { it in Clinical.MIN_VALUE..Clinical.MAX_VALUE } == true
    /** Typed something that is a number but outside 20–550 (what a glucometer can show). */
    val outOfRange: Boolean get() = value != null && !valid
}

/**
 * A fingerstick value typed by the patient. The idempotency key is made once per
 * form, so tapping "Guardar" again after a timeout never stores it twice.
 */
class AddReadingViewModel(private val glucose: GlucoseRepository, private val clock: Clock) : ViewModel() {
    private val key = UUID.randomUUID().toString()
    private val _state = MutableStateFlow(AddReadingState(measuredAt = clock.instant()))
    val state: StateFlow<AddReadingState> = _state.asStateFlow()

    fun onText(text: String) {
        _state.update { it.copy(text = text.filter(Char::isDigit).take(3), error = null) }
    }

    fun onMeasuredAt(instant: Instant) {
        val now = clock.instant()
        val clamped = when {
            instant.isAfter(now) -> now
            instant.isBefore(now.minus(Duration.ofDays(1))) -> now.minus(Duration.ofDays(1))
            else -> instant
        }
        _state.update { it.copy(measuredAt = clamped) }
    }

    fun save() {
        val s = _state.value
        val value = s.value ?: return
        if (!s.valid || s.saving) return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val result = glucose.addManual(value, s.measuredAt, key)
            _state.update { it.copy(saving = false, saved = result.isSuccess, error = result.exceptionOrNull()) }
        }
    }
}
