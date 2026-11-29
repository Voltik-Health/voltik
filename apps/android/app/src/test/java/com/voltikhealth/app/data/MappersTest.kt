package com.voltikhealth.app.data

import com.voltikhealth.app.data.api.AlertDto
import com.voltikhealth.app.data.api.ApiJson
import com.voltikhealth.app.data.api.GlucoseReadingDto
import com.voltikhealth.app.data.api.MeDto
import com.voltikhealth.app.data.api.PatientDto
import com.voltikhealth.app.data.repo.toAlert
import com.voltikhealth.app.data.repo.toPatient
import com.voltikhealth.app.data.repo.toReading
import com.voltikhealth.app.data.repo.toUser
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Trend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The JSON below is copied from the examples in api/openapi.yaml. */
class MappersTest {
    @Test fun `user with unknown profile types and extra fields`() {
        val me = ApiJson.decodeFromString<MeDto>(
            """{"id":"u1","email":"a@b.pt","full_name":"Manuel Sousa","account_status":"active",
               "profile_types":["patient","future_role"],"new_field":1}""",
        ).toUser()
        assertEquals("Manuel", me.firstName)
        assertEquals(setOf(ProfileType.Patient, ProfileType.Unknown), me.profileTypes)
        assertFalse(me.needsOnboarding)
    }

    @Test fun `user without profiles needs onboarding`() {
        val me = ApiJson.decodeFromString<MeDto>("""{"id":"u1","full_name":"Ana","account_status":"active"}""").toUser()
        assertTrue(me.needsOnboarding)
    }

    @Test fun `patient thresholds`() {
        val p = ApiJson.decodeFromString<PatientDto>(
            """{"id":"p1","birth_date":"1968-03-02","diabetes_type":"type_1","current_therapy":"insulin_pump",
               "target_min_mg_dl":80,"target_max_mg_dl":170,"critical_low_mg_dl":60,"critical_high_mg_dl":260}""",
        ).toPatient()
        assertEquals(LocalDate.of(1968, 3, 2), p.birthDate)
        assertEquals(DiabetesType.Type1, p.diabetesType)
        assertEquals(80, p.thresholds.targetMin)
        assertEquals(260, p.thresholds.criticalHigh)
    }

    @Test fun `reading with an unknown trend and source`() {
        val r = ApiJson.decodeFromString<GlucoseReadingDto>(
            """{"id":42,"measured_at":"2026-11-27T14:00:00Z","value_mg_dl":112,"trend":"sideways","source":"health_connect_sync"}""",
        ).toReading()
        assertEquals(Trend.Unknown, r.trend)
        assertEquals(ReadingSource.HealthSync, r.source)
        assertEquals(112, r.valueMgDl)
    }

    @Test fun `alert ack status`() {
        val a = ApiJson.decodeFromString<AlertDto>(
            """{"id":"a1","alert_type":"predicted_low","severity":"critical","title":"t","message":"m",
               "triggered_at":"2026-11-27T14:00:00Z","ack_status":"acknowledged"}""",
        ).toAlert()
        assertEquals(AlertSeverity.Critical, a.severity)
        assertFalse(a.pending)
        assertNull(a.suggestedAction)
    }
}
