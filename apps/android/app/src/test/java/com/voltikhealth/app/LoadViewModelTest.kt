package com.voltikhealth.app

import androidx.compose.runtime.mutableStateOf
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.LoadViewModel
import com.voltikhealth.app.ui.kit.Loadable
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LoadViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    /** A sync that ends while Início loads must not turn the glucose into an error. */
    @Test fun `a load replaced by a newer one leaves no error behind`() = runTest {
        val vm = LoadViewModel()
        val seen = mutableListOf<Load<Any?>>()
        val slow = CompletableDeferred<Unit>()
        var calls = 0
        // Like Início: runCatching also catches the cancellation.
        vm.start(emptyList()) { runCatching { calls++; if (calls > 1) slow.await(); calls } }
        vm.reload()
        vm.reload()
        seen += vm.state.value
        slow.complete(Unit)
        seen += vm.state.value
        assertEquals(listOf(Load.Ok(1), Load.Ok(3)), seen)
    }

    // ---------- the health data of other people ----------

    private var now = NOW
    private val clock = object : Clock() {
        override fun instant(): Instant = now
        override fun getZone(): ZoneId = LISBON
        override fun withZone(zone: ZoneId): Clock = this
    }
    private var answer: Result<String> = Result.success("a")
    private val vm = LoadViewModel()

    private fun ask(next: Result<String>, minutesLater: Long = 5): Load<Any?> {
        now = now.plus(Duration.ofMinutes(minutesLater))
        answer = next
        vm.refresh()
        return vm.state.value
    }

    @Test fun `the last answer stays when the network or the server fails, with the time it came`() {
        vm.start(emptyList(), clock) { answer }
        assertEquals(Load.Ok("a", NOW), vm.state.value)
        assertEquals(Load.Ok("a", NOW, late = true), ask(Result.failure(AppError.Offline)))
        assertEquals("still the time of the answer, not of the failure", Load.Ok("a", NOW, late = true), ask(Result.failure(AppError.Server)))
        assertEquals(Load.Ok("b", NOW.plus(Duration.ofMinutes(15))), ask(Result.success("b")))
    }

    @Test fun `what an ended access took away does not come back when the network fails next`() {
        vm.start(emptyList(), clock) { answer }
        assertEquals(Load.Failed(AppError.NoAccess), ask(Result.failure(AppError.NoAccess)))
        assertEquals(Load.Failed(AppError.Offline), ask(Result.failure(AppError.Offline)))
        assertEquals(Load.Failed(AppError.Server), ask(Result.failure(AppError.Server)))
        assertEquals("the access is back", Load.Ok("a", NOW.plus(Duration.ofMinutes(20))), ask(Result.success("a")))
    }

    @Test fun `asking by itself shows no spinner, and leaves a first request alone`() = runTest {
        val slow = CompletableDeferred<Unit>()
        var calls = 0
        vm.start(emptyList(), clock) { calls++; slow.await(); answer }
        vm.refresh()
        assertEquals("the first one is still on its way", 1, calls)
        slow.complete(Unit)
        val waiting = CompletableDeferred<Unit>()
        vm.start(listOf("again"), clock) { waiting.await(); Result.failure<String>(AppError.NoAccess) }
        waiting.complete(Unit)
        val next = CompletableDeferred<Unit>()
        vm.start(listOf("again"), clock) { next.await(); answer }
        vm.refresh()
        assertEquals("the error stays until there is an answer", Load.Failed(AppError.NoAccess), vm.state.value)
        vm.reload()
        assertEquals("whoever taps \"Tentar novamente\" sees that it is trying", Load.Loading, vm.state.value)
        next.complete(Unit)
        assertEquals(Load.Ok("a", NOW), vm.state.value)
    }

    @Test fun `there are no alerts can be said only of a recent answer`() {
        fun loadable(state: Load<String>) = Loadable(mutableStateOf(state), {}, {})
        assertTrue(loadable(Load.Ok("a", NOW)).upToDate(NOW.plus(Duration.ofMinutes(10))))
        assertFalse("the phone slept", loadable(Load.Ok("a", NOW)).upToDate(NOW.plus(Duration.ofMinutes(11))))
        assertFalse("the last request failed", loadable(Load.Ok("a", NOW, late = true)).upToDate(NOW))
        assertFalse(loadable(Load.Loading).upToDate(NOW))
        assertNull("nothing failed", loadable(Load.Ok("a", NOW)).since)
        assertEquals(NOW, loadable(Load.Ok("a", NOW, late = true)).since)
    }
}
