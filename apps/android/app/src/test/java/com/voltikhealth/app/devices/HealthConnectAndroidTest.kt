package com.voltikhealth.app.devices

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import androidx.health.connect.client.records.BloodGlucoseRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.BloodGlucose
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.healthconnect.AndroidHealthConnectSource
import com.voltikhealth.app.data.healthconnect.HealthRecord
import com.voltikhealth.app.data.healthconnect.HeartBeat
import com.voltikhealth.app.data.healthconnect.WearableType
import com.voltikhealth.app.data.healthconnect.toHealthRecord
import com.voltikhealth.app.domain.ShareKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The parts of the Health Connect sync that touch Android: schedule, permissions and the SDK's records. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], application = Application::class)
class HealthConnectAndroidTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Before fun setUp() = WorkManagerTestInitHelper.initializeTestWorkManager(app)

    private fun works() = WorkManager.getInstance(app).getWorkInfosForUniqueWork(HealthSyncWorker.NAME).get()

    @Test fun `scheduled every 15 minutes with a network, once, only while something is shared`() {
        val sharing = DeviceSyncState("ana", active = true, shares = setOf(HealthShare.HeartRate))
        HealthSyncWorker.update(app, sharing.copy(shares = emptySet()))
        assertTrue(works().isEmpty())
        HealthSyncWorker.update(app, sharing)
        HealthSyncWorker.update(app, sharing)
        val work = works().single()
        assertEquals(15 * 60_000L, work.periodicityInfo?.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        HealthSyncWorker.update(app, sharing.copy(active = false))
        assertEquals(WorkInfo.State.CANCELLED, works().single().state)
    }

    @Test fun `only what may work soon is retried, and only a few times`() {
        SyncOutcome.entries.forEach {
            val expected = if (it == SyncOutcome.Retry) ListenableWorker.Result.retry() else ListenableWorker.Result.success()
            assertEquals(it.name, expected, HealthSyncWorker.outcome(it, attempt = 0))
        }
        assertEquals(ListenableWorker.Result.success(), HealthSyncWorker.outcome(SyncOutcome.Retry, attempt = 3))
    }

    @Test fun `the manifest declares exactly the Health Connect permissions the app asks for`() {
        val declared = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().filter { it.startsWith("android.permission.health.") }.toSet()
        assertEquals(AndroidHealthConnectSource.PERMISSIONS.values.toSet(), declared)
    }

    @Test fun `each switch asks only for what it needs`() {
        fun asked(vararg kinds: ShareKind, background: Boolean = false) =
            permissionsFor(kinds.toSet(), background).map { it.removePrefix("android.permission.health.READ_") }.toSet()
        assertEquals(setOf("HEART_RATE", "HEALTH_DATA_IN_BACKGROUND"), asked(ShareKind.HeartRate, background = true))
        assertEquals(setOf("STEPS", "EXERCISE", "ACTIVE_CALORIES_BURNED"), asked(*linkedShares(ShareKind.Steps, on = true).toTypedArray()))
        assertEquals(setOf("BLOOD_GLUCOSE"), asked(ShareKind.Glucose))
        assertEquals(setOf(ShareKind.Steps), linkedShares(ShareKind.Steps, on = false))
        assertEquals(setOf(ShareKind.Effort, ShareKind.Steps), linkedShares(ShareKind.Effort, on = false))
    }

    @Test fun `Health Connect finds the page that explains the permissions`() {
        val upTo13 = Intent("androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE")
        val from14 = Intent(Intent.ACTION_VIEW_PERMISSION_USAGE).addCategory("android.intent.category.HEALTH_PERMISSIONS")
        listOf(upTo13, from14).forEach {
            val found = app.packageManager.queryIntentActivities(it.setPackage(app.packageName), 0).single().activityInfo
            assertEquals("com.voltikhealth.app.HealthPrivacyActivity", found.targetActivity ?: found.name)
            assertTrue(found.exported)
        }
    }

    @Test fun `records of the SDK become ours`() {
        val heart = HeartRateRecord(
            NOW, null, NOW.plusSeconds(60), null, listOf(HeartRateRecord.Sample(NOW, 71)),
            Metadata.autoRecorded(Device(Device.TYPE_RING, " Oura ", "")),
        ).toHealthRecord() as HealthRecord.HeartRate
        assertEquals(listOf(HeartBeat(NOW, 71)), heart.samples)
        assertEquals(WearableType.Band, heart.origin.type)
        assertEquals("Oura", heart.origin.manufacturer)
        assertEquals(null, heart.origin.model)

        fun glucose(specimen: Int) = BloodGlucoseRecord(
            NOW, null, Metadata.manualEntry(), BloodGlucose.millimolesPerLiter(6.0), specimen,
        ).toHealthRecord() as HealthRecord.Glucose
        assertEquals(108, glucose(BloodGlucoseRecord.SPECIMEN_SOURCE_INTERSTITIAL_FLUID).valueMgDl)
        assertTrue(glucose(BloodGlucoseRecord.SPECIMEN_SOURCE_INTERSTITIAL_FLUID).fromSensor)
        assertFalse(glucose(BloodGlucoseRecord.SPECIMEN_SOURCE_CAPILLARY_BLOOD).fromSensor)
        assertFalse(glucose(BloodGlucoseRecord.SPECIMEN_SOURCE_UNKNOWN).fromSensor)
    }
}
