package com.voltikhealth.app.root

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.push.OpenAlert
import com.voltikhealth.app.push.Pushed
import com.voltikhealth.app.ui.root.AlertsRoute
import com.voltikhealth.app.ui.root.CaregiverAlertsRoute
import com.voltikhealth.app.ui.root.FollowedPersonRoute
import com.voltikhealth.app.ui.root.JoinRoute
import com.voltikhealth.app.ui.root.Notice
import com.voltikhealth.app.ui.root.PatientFileRoute
import com.voltikhealth.app.ui.root.RecheckRoute
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.SignupChoice
import com.voltikhealth.app.ui.root.SubscriptionRoute
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** What the app opens after a sign-in, a tapped notification or a change in who follows whom (UC007). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "pt-rPT", application = Application::class)
class RootViewModelTest : PhoneTest() {
    // ---------- after signing in ----------

    @Test fun `who has diabetes opens on their own values`() {
        profiles("patient")
        answers["GET /v1/me/emergency-contacts"] = 200 to """{"items":[{"id":"c1","full_name":"Joana Sousa","relationship":"Mulher","phone":"+351913456789","call_priority":1,"notify_by_sms":true}]}"""
        launch()
        signIn()
        val ready = state<RootState.Ready>()
        assertEquals(Role.Patient, ready.role)
        assertEquals(listOf(Role.Patient), ready.roles)
        assertNull(ready.open)
        waitFor("who to call, for a low without internet") { prefs.contacts.isNotEmpty() }
        assertEquals("Joana Sousa", prefs.contacts.single().name)
        assertEquals("a push is about someone else when it is not about this one", P1, prefs.patientId)
        assertEquals(Role.Patient, prefs.role)
    }

    @Test fun `a caregiver has no patient profile, and nothing asks for one`() {
        signedInBefore("caregiver")
        launch()
        val ready = state<RootState.Ready>()
        assertEquals(Role.Caregiver, ready.role)
        assertNull(ready.patient)
        assertEquals("their own low is not theirs to see", 0, askedFor("GET /v1/me/patient"))
        assertEquals(0, askedFor("GET /v1/me/emergency-contacts"))
        assertNull(prefs.patientId)
    }

    @Test fun `several profiles are asked about once, and the choice stays`() {
        profiles("caregiver", "patient")
        launch()
        signIn()
        val pick = state<RootState.PickRole>()
        assertEquals("their own values first", listOf(Role.Patient, Role.Caregiver), pick.ready.roles)
        assertNull("nothing is chosen yet", prefs.role)

        root.switchRole(Role.Caregiver)
        val ready = state<RootState.Ready>()
        assertEquals(Role.Caregiver, ready.role)
        assertNotNull("their own alerts still arrive", ready.patient)
        waitFor("the choice") { prefs.role == Role.Caregiver }

        launch()
        assertEquals(Role.Caregiver, state<RootState.Ready>().role)
    }

    @Test fun `a profile that is gone gives way to the first of the others`() {
        signedInBefore("patient", "health_professional", saved = Role.Caregiver)
        launch()
        assertEquals(Role.Patient, state<RootState.Ready>().role)
        assertEquals(Role.Patient, prefs.role)
    }

    @Test fun `what an alert of their own opens is not a choice of profile`() {
        signedInBefore("caregiver", "patient", saved = Role.Caregiver)
        launch()
        state<RootState.Ready>()
        root.switchRole(Role.Patient, RecheckRoute, remember = false)
        val ready = state<RootState.Ready>()
        assertEquals(Role.Patient, ready.role)
        assertEquals(RecheckRoute, ready.open)
        assertEquals(Role.Caregiver, prefs.role)
    }

    @Test fun `a role the account does not have cannot be opened`() {
        signedInBefore("patient")
        launch()
        val before = state<RootState.Ready>()
        root.switchRole(Role.Professional)
        assertSame(before, root.state.value)
    }

    @Test fun `the account cannot be loaded, and then it can`() {
        signedInBefore("patient")
        answers["GET /v1/me"] = 503 to ""
        launch()
        assertEquals(AppError.Server, state<RootState.LoadFailed>().error)
        root.openAlert(OpenAlert("a1")) // a notification tapped meanwhile waits
        assertTrue(root.state.value is RootState.LoadFailed)
        profiles("patient")
        root.retry()
        assertEquals(AlertsRoute, state<RootState.Ready>().open)
    }

    @Test fun `someone else signs in on this phone, without the choices of the one before`() {
        signedInBefore("caregiver", saved = Role.Caregiver)
        launch()
        state<RootState.Ready>()
        await { container.session.clear(keepAlerts = true) }
        profiles("caregiver", "patient", id = "u2")
        signIn()
        state<RootState.PickRole>()
        assertEquals("u2", prefs.owner)
        assertNull(prefs.role)
    }

    @Test fun `the example data opens as the profile chosen on the first screen`() {
        launch()
        state<RootState.SignedOut>()
        root.startDemo(Role.Caregiver)
        val ready = state<RootState.Ready>()
        assertEquals(SessionMode.Demo, ready.mode)
        assertEquals(Role.Caregiver, ready.role)
        assertEquals("nothing to change to", listOf(Role.Caregiver), ready.roles)
        assertEquals(emptyList<String>(), asked)
    }

    // ---------- a new account ----------

    @Test fun `a new caregiver goes on with the code, and lands on the person`() {
        profiles()
        answers["POST /v1/care-invites/accept"] = 200 to JOINED
        launch()
        signIn(SignupChoice(Role.Caregiver, "K7MQ 2XRP"))
        val choose = state<RootState.ChooseProfile>()
        assertEquals(SignupChoice(Role.Caregiver, "K7MQ 2XRP"), choose.start)
        assertFalse(choose.lost)
        assertEquals("«Criar conta» says that it accepts the terms", 1, askedFor("POST /v1/me/consents"))

        assertEquals("Maria Sousa", await { root.joinFirst("K7MQ 2XRP") }.getOrThrow().name)
        val ready = state<RootState.Ready>()
        assertEquals(Role.Caregiver, ready.role)
        assertEquals(FollowedPersonRoute(P2), ready.open)
        assertNull(ready.patient)
        waitFor("what opens next time") { prefs.role == Role.Caregiver }
        val calls = asked.filter { it.startsWith("POST /v1/me/consents") || it.startsWith("POST /v1/care-invites") }
        assertEquals("the terms always before the code", "POST /v1/care-invites/accept {\"code\":\"K7MQ 2XRP\"}", calls.last())
        assertEquals(3, calls.size)
    }

    @Test fun `a code that does not work leaves them where they were`() {
        profiles()
        answers["POST /v1/care-invites/accept"] = 404 to """{"code":"invite_not_found","message":"x"}"""
        launch()
        signIn(SignupChoice(Role.Caregiver, "K7MQ2XRP"))
        val before = state<RootState.ChooseProfile>()
        assertEquals(AppError.Rejected(404, "invite_not_found"), await { root.joinFirst("K7MQ2XRP") }.exceptionOrNull())
        assertSame(before, root.state.value)
    }

    @Test fun `without the terms the code is not used`() {
        profiles()
        answers["POST /v1/me/consents"] = 409 to """{"code":"document_outdated","message":"x"}"""
        launch()
        signIn()
        state<RootState.ChooseProfile>()
        assertEquals("only «Criar conta» accepts them by itself", 0, askedFor("POST /v1/me/consents"))
        assertEquals(AppError.Rejected(409, "document_outdated"), await { root.joinFirst("K7MQ2XRP") }.exceptionOrNull())
        assertEquals(0, askedFor("POST /v1/care-invites/accept"))
    }

    @Test fun `a health professional waits until the team activates the profile`() {
        profiles()
        launch()
        signIn(SignupChoice(Role.Professional))
        assertEquals(Role.Professional, state<RootState.ChooseProfile>().start?.role)
        assertFalse(await { root.checkActivated() }.getOrThrow())
        assertTrue(root.state.value is RootState.ChooseProfile)

        profiles("health_professional")
        assertTrue(await { root.checkActivated() }.getOrThrow())
        assertEquals(Role.Professional, state<RootState.Ready>().role)
    }

    @Test fun `a clinician's code opens the patient's file`() {
        signedInBefore("health_professional", "patient", saved = Role.Patient)
        launch()
        state<RootState.Ready>()
        root.joined(JoinedPatient(P2, "Maria Sousa", InviteKind.Professional, null))
        val ready = state<RootState.Ready> { it.role == Role.Professional }
        assertEquals(PatientFileRoute(P2), ready.open)
    }

    @Test fun `the questions, with the code of a company at the end`() {
        profiles()
        answers["POST /v1/me/patient"] = 201 to PATIENT
        launch()
        signIn(SignupChoice(Role.Patient, "VOLTIK26"))
        assertEquals("they accept the terms with the questions", 0, askedFor("POST /v1/me/consents"))
        assertEquals("VOLTIK26", state<RootState.Onboarding>().code)

        root.leaveOnboarding()
        val choose = state<RootState.ChooseProfile>()
        root.startOnboarding()
        assertEquals("the code is not lost by going back", "VOLTIK26", state<RootState.Onboarding>().code)
        assertEquals(choose, state<RootState.Onboarding>().back)

        await { root.completeOnboarding(NewPatient(LocalDate.of(1968, 3, 2), DiabetesType.Type1, null, null)) }.getOrThrow()
        val ready = state<RootState.Ready>()
        assertEquals(Role.Patient, ready.role)
        assertEquals(SubscriptionRoute("VOLTIK26"), ready.open)
        waitFor("whose the alerts are") { prefs.patientId == P1 && prefs.role == Role.Patient }
    }

    @Test fun `a patient who never answered the questions gets them`() {
        signedInBefore("patient")
        answers["GET /v1/me/patient"] = 404 to """{"code":"patient_profile_not_found","message":"x"}"""
        launch()
        state<RootState.Onboarding>()
        root.leaveOnboarding()
        state<RootState.ChooseProfile>()
    }

    @Test fun `a caregiver who also has diabetes answers the questions and gets their own values`() {
        signedInBefore("caregiver", saved = Role.Caregiver)
        answers["POST /v1/me/patient"] = 201 to PATIENT
        launch()
        val before = state<RootState.Ready>()
        root.startPatientProfile()
        state<RootState.Onboarding>()
        root.leaveOnboarding()
        assertEquals("going back leaves everything as it was", before, state<RootState.Ready>())

        root.startPatientProfile()
        await { root.completeOnboarding(NewPatient(LocalDate.of(1968, 3, 2), DiabetesType.Type1, null, null)) }.getOrThrow()
        val ready = state<RootState.Ready>()
        assertEquals(Role.Patient, ready.role)
        assertEquals(listOf(Role.Patient, Role.Caregiver), ready.roles)
        assertSame("the session goes on", before.requests, ready.requests)
    }

    @Test fun `creating an account that already exists still uses the code`() {
        profiles("patient")
        launch()
        signIn(SignupChoice(Role.Caregiver, "K7MQ2XRP"))
        val ready = state<RootState.Ready>()
        assertEquals(Role.Patient, ready.role)
        assertEquals(JoinRoute("K7MQ2XRP"), ready.open)

        await { container.session.clear() }
        signIn(SignupChoice(Role.Patient, "VOLTIK26"))
        assertEquals(SubscriptionRoute("VOLTIK26"), state<RootState.Ready>().open)
    }

    @Test fun `what was chosen in Criar conta does not reach a later sign-in`() {
        profiles("patient")
        launch()
        state<RootState.SignedOut>()
        root.signingIn(SignupChoice(Role.Caregiver, "K7MQ2XRP")) // and then they closed Google's window
        signIn()
        assertNull(state<RootState.Ready>().open)
    }

    // ---------- who follows whom ----------

    @Test fun `joining someone opens them, and next time the app opens as before`() {
        signedInBefore("patient")
        launch()
        state<RootState.Ready>()
        root.joined(JoinedPatient(P2, "Maria Sousa", InviteKind.Caregiver, null))
        val ready = state<RootState.Ready>()
        assertEquals(Role.Caregiver, ready.role)
        assertEquals(FollowedPersonRoute(P2), ready.open)
        assertEquals(listOf(Role.Patient, Role.Caregiver), ready.roles)
        assertEquals(Role.Patient, prefs.role)

        root.opened()
        assertNull("only once", state<RootState.Ready>().open)
    }

    @Test fun `following no one any more`() {
        signedInBefore("caregiver", "patient", saved = Role.Caregiver)
        launch()
        state<RootState.Ready>()
        profiles("patient")
        root.refreshAccount()
        val ready = state<RootState.Ready> { it.role == Role.Patient }
        assertEquals(listOf(Role.Patient), ready.roles)
        waitFor("what opens next time") { prefs.role == Role.Patient }
    }

    @Test fun `following no one any more, with no other profile`() {
        signedInBefore("caregiver", saved = Role.Caregiver)
        launch()
        state<RootState.Ready>()
        profiles()
        root.refreshAccount()
        assertTrue(state<RootState.ChooseProfile>().lost)
        // And after closing the app.
        launch()
        assertTrue(state<RootState.ChooseProfile>().lost)
    }

    @Test fun `without an answer about the account nothing changes`() {
        signedInBefore("caregiver", saved = Role.Caregiver)
        launch()
        val before = state<RootState.Ready>()
        answers["GET /v1/me"] = 503 to ""
        root.refreshAccount()
        waitFor("the question") { askedFor("GET /v1/me") == 2 }
        await { container.session.prefs.first() }
        assertEquals(before, root.state.value)
    }

    @Test fun `a push about the care team asks for the account and the lists again`() {
        signedInBefore("patient")
        launch()
        val before = state<RootState.Ready>()
        val version = before.requests.version
        profiles("patient", "health_professional")
        container.onPushed(Pushed.CareTeam)
        val ready = state<RootState.Ready> { it.roles.size == 2 }
        assertEquals("they stay where they are", Role.Patient, ready.role)
        assertTrue(ready.requests.version > version)
        // An alert only refreshes the lists.
        val times = askedFor("GET /v1/me")
        val now = ready.requests.version
        container.onPushed(Pushed.Alerts)
        waitFor("the lists") { ready.requests.version > now }
        assertEquals(times, askedFor("GET /v1/me"))
    }

    // ---------- a tapped notification ----------

    @Test fun `their own alert opens their own values`() {
        signedInBefore("caregiver", "patient", saved = Role.Caregiver)
        launch()
        assertEquals(Role.Caregiver, state<RootState.Ready>().role)
        root.openAlert(OpenAlert("a1"))
        val ready = state<RootState.Ready>()
        assertEquals(Role.Patient, ready.role)
        assertEquals(AlertsRoute, ready.open)
        root.openAlert(OpenAlert(Notifications.RECHECK_ID))
        assertEquals(RecheckRoute, state<RootState.Ready>().open)
        assertEquals("next time it opens as before", Role.Caregiver, prefs.role)
    }

    @Test fun `an alert about someone they follow opens that person`() {
        signedInBefore("caregiver", "patient", saved = Role.Patient)
        launch()
        state<RootState.Ready>()
        root.openAlert(OpenAlert("a1", P2))
        val ready = state<RootState.Ready>()
        assertEquals(Role.Caregiver, ready.role)
        assertEquals(FollowedPersonRoute(P2), ready.open)
        assertEquals(Role.Patient, prefs.role)
    }

    @Test fun `the notification opened the app, which was closed`() {
        signedInBefore("caregiver", "patient", saved = Role.Patient)
        launch()
        root.openAlert(OpenAlert("a1", P2))
        assertEquals(RootState.Loading, root.state.value)
        val ready = state<RootState.Ready>()
        assertEquals(Role.Caregiver, ready.role)
        assertEquals(FollowedPersonRoute(P2), ready.open)
        // Only that once.
        launch()
        assertNull(state<RootState.Ready>().open)
    }

    @Test fun `the alert does not wait for a choice of profile`() {
        signedInBefore("caregiver", "patient")
        launch()
        state<RootState.PickRole>()
        root.openAlert(OpenAlert("a1", P2))
        assertEquals(FollowedPersonRoute(P2), state<RootState.Ready>().open)
        assertNull("they are asked the next time", prefs.role)
    }

    @Test fun `an older server does not say who the alert is about`() {
        signedInBefore("caregiver")
        launch()
        state<RootState.Ready>()
        root.openAlert(OpenAlert("a1"))
        assertEquals(CaregiverAlertsRoute, state<RootState.Ready>().open)
    }

    @Test fun `an alert about someone they no longer follow opens the app as usual`() {
        signedInBefore("patient")
        launch()
        val before = state<RootState.Ready>()
        root.openAlert(OpenAlert("a1", P2))
        assertEquals(before, root.state.value)
    }

    @Test fun `after the session expires the alert opens once they sign in again`() {
        signedInBefore("caregiver", saved = Role.Caregiver)
        answers["GET /v1/me"] = 401 to """{"code":"unauthorized","message":"x"}"""
        launch()
        assertEquals(Notice.SessionExpired, state<RootState.SignedOut>().notice)
        root.openAlert(OpenAlert("a1", P2))
        assertTrue(root.state.value is RootState.SignedOut)
        profiles("caregiver")
        signIn()
        assertEquals(FollowedPersonRoute(P2), state<RootState.Ready>().open)
    }

    @Test fun `the alert of the one before does not open for the next person`() {
        signedInBefore("caregiver", saved = Role.Caregiver)
        answers["GET /v1/me"] = 401 to """{"code":"unauthorized","message":"x"}"""
        launch()
        state<RootState.SignedOut>()
        root.openAlert(OpenAlert("a1", P2))
        profiles("caregiver", id = "u2")
        signIn()
        assertNull(state<RootState.Ready>().open)
    }
}
