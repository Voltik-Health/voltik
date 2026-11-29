package com.voltikhealth.app.ui

import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.MainDispatcherRule
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.AlertRepository
import com.voltikhealth.app.data.repo.DeviceRepository
import com.voltikhealth.app.data.repo.GlucoseRepository
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.readings
import com.voltikhealth.app.ui.history.HistoryViewModel
import com.voltikhealth.app.ui.history.Period
import com.voltikhealth.app.ui.home.HomeViewModel
import com.voltikhealth.app.ui.reading.AddReadingViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class ViewModelsTest {
    @get:Rule val main = MainDispatcherRule()

    private class FakeGlucose : GlucoseRepository {
        var latest: Result<GlucoseReading?> = Result.success(null)
        var range: Result<List<GlucoseReading>> = Result.success(emptyList())
        val keys = mutableListOf<String>()
        var addResult: Result<Unit> = Result.success(Unit)
        override suspend fun latest() = latest
        override suspend fun range(from: Instant, to: Instant) = range
        override suspend fun addManual(valueMgDl: Int, measuredAt: Instant, idempotencyKey: String): Result<Unit> {
            keys += idempotencyKey
            return addResult
        }
    }

    private class FakeAlerts(var list: List<Alert> = emptyList()) : AlertRepository {
        var fail = false
        override suspend fun pending() = Result.success(list.filter { it.pending })
        override suspend fun since(from: Instant) = Result.success(list)
        override suspend fun acknowledge(id: String): Result<Alert> =
            if (fail) Result.failure(AppError.Offline) else Result.success(list.first { it.id == id }.copy(pending = false))
    }

    private object NoDevices : DeviceRepository {
        override suspend fun devices() = Result.failure<List<Device>>(AppError.NotFound)
    }

    private fun alert(id: String) = Alert(id, "predicted_low", com.voltikhealth.app.domain.AlertSeverity.Warning, "t", "m", null, NOW, true)

    @Test fun `home keeps the last value when the connection drops`() {
        val glucose = FakeGlucose().apply { latest = Result.success(readings(listOf(112)).last()) }
        val vm = HomeViewModel(glucose, FakeAlerts(), NoDevices, FIXED_CLOCK)
        vm.refresh()
        assertEquals(112, vm.state.value.latest?.valueMgDl)

        glucose.latest = Result.failure(AppError.Offline)
        vm.refresh()
        assertEquals(112, vm.state.value.latest?.valueMgDl)
        assertEquals(AppError.Offline, vm.state.value.error)
    }

    @Test fun `home treats endpoints not on the server yet as empty`() {
        val glucose = FakeGlucose().apply { latest = Result.failure(AppError.NotFound) }
        val vm = HomeViewModel(glucose, FakeAlerts(), NoDevices, FIXED_CLOCK)
        vm.refresh()
        assertNull(vm.state.value.error)
        assertNull(vm.state.value.latest)
        assertTrue(vm.state.value.devices.isEmpty())
    }

    @Test fun `acknowledging removes the alert, a failure keeps it`() {
        val alerts = FakeAlerts(listOf(alert("a1"), alert("a2")))
        val vm = HomeViewModel(FakeGlucose(), alerts, NoDevices, FIXED_CLOCK)
        vm.refresh()
        vm.acknowledge("a1")
        assertEquals(listOf("a2"), vm.state.value.alerts.map { it.id })

        alerts.fail = true
        vm.acknowledge("a2")
        assertEquals(listOf("a2"), vm.state.value.alerts.map { it.id })
        assertTrue(vm.state.value.ackFailed)
    }

    @Test fun `manual reading validates 20 to 550 and reuses its key on retry`() {
        val glucose = FakeGlucose().apply { addResult = Result.failure(AppError.Offline) }
        val vm = AddReadingViewModel(glucose, FIXED_CLOCK)
        vm.onText("15")
        assertTrue(vm.state.value.outOfRange)
        vm.onText("9a8")
        assertEquals("98", vm.state.value.text)
        assertTrue(vm.state.value.valid)

        vm.save()
        assertFalse(vm.state.value.saved)
        glucose.addResult = Result.success(Unit)
        vm.save()
        assertTrue(vm.state.value.saved)
        assertEquals(2, glucose.keys.size)
        assertEquals(glucose.keys[0], glucose.keys[1])
    }

    @Test fun `manual reading time cannot be in the future`() {
        val vm = AddReadingViewModel(FakeGlucose(), FIXED_CLOCK)
        vm.onMeasuredAt(NOW.plusSeconds(3600))
        assertEquals(NOW, vm.state.value.measuredAt)
    }

    @Test fun `history computes the figures and shows an error it cannot hide`() {
        val glucose = FakeGlucose().apply { range = Result.success(readings(List(288) { 120 })) }
        val vm = HistoryViewModel(glucose, FakeAlerts(), FIXED_CLOCK)
        assertEquals(100, vm.state.value.stats?.inRangePct)

        glucose.range = Result.failure(AppError.Server)
        vm.select(Period.Week)
        assertEquals(AppError.Server, vm.state.value.error)
        assertEquals(Period.Week, vm.state.value.period)
    }
}
