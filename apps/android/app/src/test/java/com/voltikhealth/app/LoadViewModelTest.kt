package com.voltikhealth.app

import com.voltikhealth.app.ui.kit.Load
import com.voltikhealth.app.ui.kit.LoadViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
}
