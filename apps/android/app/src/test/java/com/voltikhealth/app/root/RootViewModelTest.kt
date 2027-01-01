package com.voltikhealth.app.root

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.domain.DexcomAnswer
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.push.CareNotice
import com.voltikhealth.app.push.Notifications
import com.voltikhealth.app.push.OpenAlert
import com.voltikhealth.app.push.Pushed
import com.voltikhealth.app.ui.root.AgendaRoute
import com.voltikhealth.app.ui.root.AlertsRoute
import com.voltikhealth.app.ui.root.CaregiverAlertsRoute
import com.voltikhealth.app.ui.root.DevicesRoute
import com.voltikhealth.app.ui.root.DoctorRoute
import com.voltikhealth.app.ui.root.FollowedPersonRoute
import com.voltikhealth.app.ui.root.JoinRoute
import com.voltikhealth.app.ui.root.MessagesRoute
import com.voltikhealth.app.ui.root.Notice
import com.voltikhealth.app.ui.root.PatientFileRoute
import com.voltikhealth.app.ui.root.RecheckRoute
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.root.SignupChoice
import com.voltikhealth.app.ui.root.SubscriptionRoute
import com.voltikhealth.app.ui.root.ThreadRoute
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
    /** How often the app asked whose account this is; "/me/patient" and the like are other questions. */
    private fun accountAsked() = asked.count { it == "GET /v1/me" }

    /** The answer that is on its way arrives, and whatever it changes is done. */
    private fun settle() { repeat(5) { tick(); Thread.sleep(10) }; await { container.session.prefs.first() } }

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

    /** A professional may wait days for the profile: until the API knows whose the phone is, it gets the alerts of the one before. */
    @Test fun `the alerts of this phone are of who signed in, also before they have a profile`() {
        pushToken = "fcm-1"
        answers["POST /v1/me/push-tokens"] = 201 to """{"id":"t1","platform":"android","is_active":true}"""
        signedInBefore("caregiver", saved = Role.Caregiver)
        launch()
        state<RootState.Ready>()
        waitFor("the first account") { askedFor("POST /v1/me/push-tokens") == 1 }
        await { container.session.clear(keepAlerts = true) } // only expired: their alerts still come

        profiles(id = "u2")
        signIn(SignupChoice(Role.Professional))
        state<RootState.ChooseProfile>()
        waitFor("the second account") { askedFor("POST /v1/me/push-tokens") == 2 }
        assertTrue(asked.last { "push-tokens" in it }, "fcm-1" in asked.last { "push-tokens" in it })
    }

    @Test fun `the first profile of an account asks for the alerts again, in case it failed before`() {
        pushToken = "fcm-1"
        answers["POST /v1/me/push-tokens"] = 503 to ""
        answers["POST /v1/care-invites/accept"] = 200 to JOINED
        profiles()
        launch()
        signIn()
        state<RootState.ChooseProfile>()
        waitFor("the first try") { askedFor("POST /v1/me/push-tokens") == 1 }
        await { root.joinFirst("K7MQ2XRP") }.getOrThrow()
        waitFor("another try") { askedFor("POST /v1/me/push-tokens") == 2 }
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

    /** The server accepted it, the answer got lost, and the next try says that there is no such code. */
    @Test fun `a code that had already worked opens the profile it brought`() {
        profiles()
        answers["POST /v1/care-invites/accept"] = 404 to """{"code":"invite_not_found","message":"x"}"""
        launch()
        signIn()
        val before = state<RootState.ChooseProfile>()
        assertTrue(await { root.joinFirst("K7MQ2XRP") }.isFailure)
        answers["GET /v1/me"] = 503 to ""
        assertEquals("without an answer nothing is said of the code", AppError.Server, await { root.checkProfile() }.exceptionOrNull())
        assertSame(before, root.state.value)
        profiles("caregiver")
        assertTrue(await { root.checkProfile() }.getOrThrow())
        assertEquals(Role.Caregiver, state<RootState.Ready>().role)
    }

    @Test fun `an answer that comes after they signed out opens nothing`() {
        profiles()
        answers["POST /v1/care-invites/accept"] = 200 to JOINED
        launch()
        signIn()
        state<RootState.ChooseProfile>()
        // On the server's thread: the answer goes only after the phone signed out.
        changes["POST /v1/care-invites/accept"] = {
            root.signOut()
            val end = System.nanoTime() + java.time.Duration.ofSeconds(5).toNanos()
            while (root.state.value !is RootState.SignedOut && System.nanoTime() < end) Thread.sleep(2)
        }
        await { root.joinFirst("K7MQ2XRP") }
        repeat(5) { tick() }
        assertTrue("${root.state.value}", root.state.value is RootState.SignedOut)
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
        assertFalse(await { root.checkProfile() }.getOrThrow())
        assertTrue(root.state.value is RootState.ChooseProfile)

        profiles("health_professional")
        assertTrue(await { root.checkProfile() }.getOrThrow())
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

    @Test fun `a new profile opens when a code turns out to have worked`() {
        signedInBefore("patient")
        launch()
        val before = state<RootState.Ready>()
        assertFalse(await { root.openNewProfile() }.getOrThrow())
        assertEquals("nothing is new", before, root.state.value)
        answers["GET /v1/me"] = 503 to ""
        assertEquals(AppError.Server, await { root.openNewProfile() }.exceptionOrNull())
        assertEquals(before, root.state.value)

        profiles("patient", "caregiver")
        assertTrue(await { root.openNewProfile() }.getOrThrow())
        val ready = state<RootState.Ready>()
        assertEquals(Role.Caregiver, ready.role)
        assertEquals(listOf(Role.Patient, Role.Caregiver), ready.roles)
        assertEquals("next time it opens as before", Role.Patient, prefs.role)
        assertFalse("only once", await { root.openNewProfile() }.getOrThrow())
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

    @Test fun `a message opens its conversation, and an appointment opens the doctor`() {
        signedInBefore("caregiver", "patient", saved = Role.Caregiver)
        launch()
        state<RootState.Ready>()
        root.openAlert(OpenAlert(CareNotice.CHAT + "c1"))
        val ready = state<RootState.Ready>()
        assertEquals(Role.Patient, ready.role)
        assertEquals(ThreadRoute("c1"), ready.open)
        root.openAlert(OpenAlert(CareNotice.VISIT + "v1"))
        assertEquals(DoctorRoute, state<RootState.Ready>().open)
    }

    @Test fun `the message of a patient opens the tab of the professional, also when they are a patient too`() {
        signedInBefore("health_professional", "patient", saved = Role.Patient)
        launch()
        state<RootState.Ready>()
        root.openAlert(OpenAlert(CareNotice.PRO + CareNotice.CHAT + "c1"))
        val ready = state<RootState.Ready>()
        assertEquals(Role.Professional, ready.role)
        assertEquals(MessagesRoute, ready.open)
        root.openAlert(OpenAlert(CareNotice.PRO + CareNotice.VISIT + "v1"))
        assertEquals(AgendaRoute, state<RootState.Ready>().open)
    }

    @Test fun `back from Dexcom, the account is connected in the devices of the patient`() {
        signedInBefore("caregiver", "patient", saved = Role.Caregiver)
        answers["GET /v1/me"] = 503 to ""
        launch()
        assertEquals(AppError.Server, state<RootState.LoadFailed>().error)
        root.openDexcom(DexcomAnswer("c", "s")) // waits for the account
        assertTrue(root.state.value is RootState.LoadFailed)
        profiles("caregiver", "patient")
        root.retry()
        val ready = state<RootState.Ready>()
        assertEquals(Role.Patient, ready.role)
        assertEquals(DevicesRoute, ready.open)
        assertEquals(DexcomAnswer("c", "s"), ready.requests.dexcom)
        assertEquals("next time it opens as before", Role.Caregiver, prefs.role)
    }

    @Test fun `the answer of Dexcom never passes to the next person who signs in`() {
        signedInBefore("patient")
        answers["GET /v1/me"] = 503 to ""
        launch()
        root.openDexcom(DexcomAnswer("c", "s"))
        root.signOut()
        state<RootState.SignedOut>()
        profiles("patient")
        signIn()
        assertNull(state<RootState.Ready>().requests.dexcom)
    }

    @Test fun `who is not a patient has no Dexcom account to connect`() {
        signedInBefore("caregiver")
        launch()
        val before = state<RootState.Ready>()
        root.openDexcom(DexcomAnswer("c", "s"))
        assertSame(before, root.state.value)
        assertNull(before.requests.dexcom)
    }

    @Test fun `a message never opens the alerts of a caregiver`() {
        signedInBefore("caregiver")
        launch()
        val before = state<RootState.Ready>()
        root.openAlert(OpenAlert(CareNotice.CHAT + "c1"))
        settle()
        assertEquals(before, root.state.value)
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
        assertEquals(1, accountAsked())
        root.openAlert(OpenAlert("a1", P2))
        assertEquals(before, root.state.value)
        waitFor("the question about the account") { accountAsked() == 2 }
        settle()
        assertEquals(before, root.state.value)
        // It is not kept for later: starting to follow someone must not open an old alert.
        profiles("patient", "caregiver")
        root.refreshAccount()
        val after = state<RootState.Ready> { it.roles.size == 2 }
        assertEquals(Role.Patient, after.role)
        assertNull(after.open)
    }

    @Test fun `an alert about someone they started to follow on another phone opens that person`() {
        signedInBefore("patient")
        launch()
        state<RootState.Ready>()
        profiles("patient", "caregiver")
        root.openAlert(OpenAlert("a1", P2))
        val ready = state<RootState.Ready> { it.open != null }
        assertEquals(Role.Caregiver, ready.role)
        assertEquals(FollowedPersonRoute(P2), ready.open)
        assertEquals("next time it opens as before", Role.Patient, prefs.role)
    }

    @Test fun `the same, for who had no profile on this phone`() {
        profiles()
        launch()
        signIn()
        state<RootState.ChooseProfile>()
        profiles("caregiver")
        root.openAlert(OpenAlert("a1", P2))
        assertEquals(FollowedPersonRoute(P2), state<RootState.Ready>().open)
    }

    @Test fun `the same, before choosing between the profiles`() {
        signedInBefore("patient", "health_professional")
        launch()
        state<RootState.PickRole>()
        profiles("patient", "health_professional", "caregiver")
        root.openAlert(OpenAlert("a1", P2))
        assertEquals(FollowedPersonRoute(P2), state<RootState.Ready>().open)
    }

    @Test fun `without a profile and without an answer the alert opens nothing, and they stay where they were`() {
        profiles()
        launch()
        signIn()
        state<RootState.ChooseProfile>()
        root.startOnboarding()
        val questions = state<RootState.Onboarding>()
        val times = accountAsked()
        root.openAlert(OpenAlert("a1", P2))
        waitFor("the question") { accountAsked() == times + 1 }
        settle()
        assertEquals("what they already answered is not lost", questions, root.state.value)
        answers["GET /v1/me"] = 503 to ""
        root.openAlert(OpenAlert("a1", P2))
        waitFor("the question, again") { accountAsked() == times + 2 }
        settle()
        assertEquals(questions, root.state.value)
    }

    @Test fun `the session turns out to have expired, and the alert opens once they sign in again`() {
        signedInBefore("patient")
        launch()
        state<RootState.Ready>()
        answers["GET /v1/me"] = 401 to """{"code":"unauthorized","message":"x"}"""
        root.openAlert(OpenAlert("a1", P2))
        assertEquals(Notice.SessionExpired, state<RootState.SignedOut>().notice)
        profiles("patient", "caregiver")
        signIn()
        assertEquals(FollowedPersonRoute(P2), state<RootState.Ready>().open)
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
