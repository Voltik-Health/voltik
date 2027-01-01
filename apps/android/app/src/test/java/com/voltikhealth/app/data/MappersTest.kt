package com.voltikhealth.app.data

import com.voltikhealth.app.data.api.AlertDto
import com.voltikhealth.app.data.api.ClinicalReportDto
import com.voltikhealth.app.data.api.MealDto
import com.voltikhealth.app.data.api.ApiJson
import com.voltikhealth.app.data.api.GlucoseReadingDto
import com.voltikhealth.app.data.api.MeDto
import com.voltikhealth.app.data.api.PatientDto
import com.voltikhealth.app.data.repo.apiMealType
import com.voltikhealth.app.data.repo.reportTitle
import com.voltikhealth.app.data.repo.slotOf
import com.voltikhealth.app.data.repo.toAlert
import com.voltikhealth.app.data.repo.toAlertItem
import com.voltikhealth.app.data.repo.toDiaryItems
import com.voltikhealth.app.data.repo.toReport
import com.voltikhealth.app.domain.AlertLevel
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.data.repo.toPatient
import com.voltikhealth.app.data.repo.toReading
import com.voltikhealth.app.data.repo.toUser
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Role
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
        assertEquals(listOf(Role.Patient), me.roles)
    }

    @Test fun `what the app opens as, the person's own values first`() {
        fun roles(types: String) = ApiJson.decodeFromString<MeDto>("""{"id":"u1","full_name":"Ana","account_status":"active"$types}""").toUser().roles
        assertEquals(emptyList<Role>(), roles(""))
        assertEquals(listOf(Role.Patient, Role.Caregiver, Role.Professional), roles(""","profile_types":["health_professional","caregiver","patient"]"""))
        assertEquals("they use the web portal", emptyList<Role>(), roles(""","profile_types":["company_manager","admin"]"""))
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

    @Test fun `seven meal types fold into five diary sections and back`() {
        assertEquals(MealSlot.Snack, slotOf("afternoon_snack"))
        assertEquals(MealSlot.Other, slotOf("morning_snack"))
        assertEquals(MealSlot.Other, slotOf("evening_snack"))
        MealSlot.entries.forEach { assertEquals(it, slotOf(apiMealType(it))) }
    }

    @Test fun `a planned meal keeps its id for "Comi isto"`() {
        val m = ApiJson.decodeFromString<MealDto>(
            """{"id":"m1","meal_type":"lunch","meal_date":"2026-11-27","status":"planned","total_carbs_g":65,
               "items":[{"id":"i1","food_name":"Arroz de pato","serving_description":"prato","serving_quantity":1,"carbs_g":65,"is_eaten":false}]}""",
        ).toDiaryItems().single()
        assertEquals("m1", m.id)
        assertFalse(m.eaten)
        assertEquals(65.0, m.carbs, 0.0)
    }

    @Test fun `eaten meal hides what was left on the plate`() {
        val items = ApiJson.decodeFromString<MealDto>(
            """{"id":"m2","meal_type":"dinner","meal_date":"2026-11-27","status":"eaten","items":[
               {"id":"a","food_name":"Sopa","serving_description":"taça","serving_quantity":1,"carbs_g":14,"is_eaten":true},
               {"id":"b","food_name":"Pão","serving_description":"unidade","serving_quantity":1,"carbs_g":28,"is_eaten":false}]}""",
        ).toDiaryItems()
        assertEquals(listOf("Sopa"), items.map { it.foodName })
    }

    @Test fun `report titles and clinical text`() {
        assertEquals("Semana de 16 a 22 nov", reportTitle("weekly", LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 22)))
        assertEquals("Semana de 28 set a 4 out", reportTitle("weekly", LocalDate.of(2026, 9, 28), LocalDate.of(2026, 10, 4)))
        assertEquals("Mês de outubro", reportTitle("monthly", LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
        val r = ApiJson.decodeFromString<ClinicalReportDto>(
            """{"id":"r1","period_type":"weekly","start_date":"2026-11-16","end_date":"2026-11-22","time_in_range_percent":79.4,
               "time_below_range_percent":3,"time_above_range_percent":17.6,"mean_glucose_mg_dl":131,"gmi_percent":6.4,
               "hypo_episodes":2,"hyper_episodes":4,"iris_summary":"Correu bem."}""",
        ).toReport()
        assertEquals(79, r.stats.timeInRangePct)
        assertEquals(listOf("Correu bem."), r.simple)
        assertEquals("the three shares add up to 100", 100, r.stats.belowPct!! + r.stats.timeInRangePct + r.stats.abovePct!!)
        assertEquals("TIR 70–180 mg/dL: 79%; TBR <70: 3%; TAR >180: 18%.", r.technical[0])
        assertEquals("Glicemia média 131 mg/dL; GMI estimado 6,4%.", r.technical[1])
    }

    @Test fun `critical alerts are red in the lists`() {
        val a = ApiJson.decodeFromString<AlertDto>(
            """{"id":"a1","alert_type":"critical_low","severity":"critical","title":"t","message":"m","triggered_at":"2026-11-27T14:00:00Z","ack_status":"pending"}""",
        ).toAlert().toAlertItem()
        assertEquals(AlertLevel.Risk, a.level)
    }

    @Test fun `a late reading is told in the past, and its hour is not its value`() {
        val late = "Às 14:05 a glicemia esteve em 52 mg/dL."
        assertEquals(52, com.voltikhealth.app.data.repo.glucoseIn(late))
        assertEquals(312, com.voltikhealth.app.data.repo.glucoseIn("A glicemia está em 312 mg/dL e a subir."))
        assertEquals(null, com.voltikhealth.app.data.repo.glucoseIn("Abra a Voltik às 14:05."))
        com.voltikhealth.app.domain.AppLanguage.english = true
        try {
            assertEquals("At 14:05 your glucose was 52 mg/dL.", com.voltikhealth.app.data.repo.alertMessage("critical_low", late))
            assertEquals("At 14:05 glucose was 52 mg/dL.", com.voltikhealth.app.data.repo.alertMessage("critical_low", late, own = false))
            assertEquals("At 14:05 glucose was very low.", com.voltikhealth.app.data.repo.alertMessage("critical_low", "Às 14:05 a glicemia esteve muito baixa.", own = false))
            assertEquals("Your glucose is 48 mg/dL.", com.voltikhealth.app.data.repo.alertMessage("critical_low", "A glicemia está em 48 mg/dL e a descer."))
        } finally {
            com.voltikhealth.app.domain.AppLanguage.english = false
        }
    }
}
