package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.ble.MeterSource
import com.voltikhealth.app.devices.MeterSync
import com.voltikhealth.app.domain.FoundMeter
import com.voltikhealth.app.domain.LinkedMeter
import com.voltikhealth.app.domain.MeterActivity
import com.voltikhealth.app.domain.MeterError
import com.voltikhealth.app.domain.MeterReadResult
import com.voltikhealth.app.domain.MeterReadiness
import com.voltikhealth.app.domain.MeterStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Clock
import java.time.Instant

/** [scope] outlives the screens. */
class RemoteMeterRepository(
    private val source: MeterSource,
    private val sync: MeterSync,
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val log: (String) -> Unit,
) : MeterRepository {
    /** With whose it is, so nobody sees how the reading of another person ended. */
    private val activity = MutableStateFlow<Pair<String?, MeterActivity>>(null to MeterActivity.None)

    override val status: Flow<MeterStatus> = combine(sync.state, activity) { s, (owner, activity) ->
        // After a session ended, never what someone else measured.
        if (!s.active) MeterStatus() else MeterStatus(
            meters = s.meters.map {
                LinkedMeter(it.address, it.model, it.lastValueMgDl, it.lastMeasuredAt?.let(Instant::ofEpochMilli), !it.toReport, it.deviceId, it.serial)
            },
            waiting = s.pending.size,
            refused = s.refused,
            activity = if (owner == s.userId) activity else MeterActivity.None,
        )
    }.distinctUntilChanged().catch { if (it is IOException) emit(MeterStatus()) else throw it }

    override fun readiness(toSearch: Boolean): MeterReadiness = source.readiness(toSearch)

    override fun search(): Flow<List<FoundMeter>> = source.search()

    override suspend fun read(address: String, fromNow: Boolean): Result<MeterReadResult> = scope.async {
        val owner = try {
            sync.state.first().userId
        } catch (e: IOException) {
            null
        }
        activity.value = owner to MeterActivity.Reading(address)
        val result = tryRead(address, fromNow)
        activity.value = owner to result.fold({ MeterActivity.Read(it, clock.instant()) }, { MeterActivity.Failed(it, clock.instant()) })
        // Not waited for: the person sees what was read without waiting for the network. MeterSync scheduled it too.
        if (result.isSuccess) scope.launch { sync.send() }
        result
    }.await()

    private suspend fun tryRead(address: String, fromNow: Boolean): Result<MeterReadResult> = try {
        Result.success(sync.read(address, fromNow))
    } catch (e: CancellationException) {
        currentCoroutineContext().ensureActive()
        Result.failure(MeterError.Interrupted(e)) // stopped from outside, like removing the meter meanwhile
    } catch (e: MeterError) {
        Result.failure(e)
    } catch (e: AppError) {
        Result.failure(e)
    } catch (e: IOException) {
        Result.failure(MeterError.Interrupted(e)) // not saved on the phone: the meter still has it all
    } catch (e: RuntimeException) {
        // The Bluetooth of some phones throws what is not documented. Not caught, "a ler" would stay for ever.
        log("read: ${e.javaClass.simpleName}")
        Result.failure(MeterError.Interrupted(e))
    }
}
