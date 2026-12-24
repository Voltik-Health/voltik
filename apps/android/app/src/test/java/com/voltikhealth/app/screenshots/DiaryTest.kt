package com.voltikhealth.app.screenshots

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.voltikhealth.app.FIXED_CLOCK
import com.voltikhealth.app.LISBON
import com.voltikhealth.app.NOW
import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.data.repo.DemoData
import com.voltikhealth.app.data.repo.GlucoseRepository
import com.voltikhealth.app.data.repo.demoRepositories
import com.voltikhealth.app.data.session.SessionMode
import com.voltikhealth.app.data.repo.DiaryRepository
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.DiaryItem
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Role
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.ui.root.AppShell
import com.voltikhealth.app.ui.root.DiaryRoute
import com.voltikhealth.app.ui.root.HistoryRoute
import com.voltikhealth.app.ui.root.RootState
import com.voltikhealth.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

/** The example day is Friday, 27 November 2026, 14:05 (TestData.kt). */
abstract class DiaryBase : ShotsBase() {
    protected val data = DemoData(FIXED_CLOCK)
    protected val today = data.today
    protected val ranges = mutableListOf<Instant>()

    protected fun at(offset: Long, h: Int, m: Int = 0): Instant = today.plusDays(offset).atTime(h, m).atZone(LISBON).toInstant()
    protected fun sensor(at: Instant, value: Int, source: ReadingSource = ReadingSource.Sensor) = GlucoseReading(at.epochSecond, at, value, Trend.Stable, source)

    /** Opens the diary; [readings] replaces what the sensor of the example measured. */
    protected fun diary(start: Any = DiaryRoute, theme: ThemeMode = ThemeMode.Light, fontScale: Float = 1f, days: ((LocalDate) -> DiaryDay)? = null, readings: ((Instant, Instant) -> Result<List<GlucoseReading>>)? = null) {
        val repos = demoRepositories(data)
        val diary = if (days == null) repos.diary else object : DiaryRepository by repos.diary {
            override suspend fun day(date: LocalDate) = Result.success(days(date))
        }
        val glucose = object : GlucoseRepository by repos.glucose {
            override suspend fun range(from: Instant, to: Instant): Result<List<GlucoseReading>> {
                ranges += from
                return readings?.invoke(from, to) ?: repos.glucose.range(from, to)
            }
            override suspend fun manual(from: Instant, to: Instant) = repos.glucose.manual(from, to)
        }
        val ready = RootState.Ready(data.user, data.patient, Role.Patient, SessionMode.Demo, repos.copy(glucose = glucose, diary = diary))
        set(theme, fontScale) { AppShell(ready, NoRoot, FIXED_CLOCK, true, theme, start, false) }
        compose.waitForIdle()
    }

    protected fun day(start: String) = compose.onNode(SemanticsMatcher("day $start") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(start) } == true })
    protected fun plus(label: String) = compose.onNodeWithContentDescription(label).performScrollTo()
    protected fun row(text: String) = compose.onNode(hasText(text, substring = true) and hasClickAction())
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class DiaryTest : DiaryBase() {
    @Test fun `today opens on the meals, with eaten and planned apart`() {
        diary()
        day("Hoje").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithText("121 g").assertExists() // 30 + 12 + 14 + 65 eaten
        compose.onNodeWithText("69 g").assertExists() // 15 + 16 + 38 planned
        compose.onNodeWithText("190 g").assertDoesNotExist()
        compose.onNodeWithText("14 U").assertExists()
        row("Sopa de legumes").assertExists()
        shot("25_diary_today")
    }

    @Test fun `long-acting insulin never joins the rapid one`() {
        data.addInsulin(at(0, 9), 18.0, InsulinKind.Long)
        diary()
        compose.onNodeWithText("14 U").assertExists()
        compose.onNodeWithText("32 U").assertDoesNotExist()
        compose.onNodeWithText("insulina rápida").assertExists()
        row("Lenta").performScrollTo().assertExists()
    }

    @Test fun `yesterday, from the strip`() {
        diary()
        day("Ontem").performClick()
        day("Ontem").assertIsDisplayed().assertIsSelected()
        row("Bitoque com batata frita").performScrollTo().assertExists()
        compose.onNodeWithText("Já comi").assertDoesNotExist()
        shot("25_diary_yesterday")
    }

    @Test fun `tomorrow only has a plan`() {
        diary()
        day("Amanhã").performClick()
        compose.onNodeWithText("hidratos planeados").assertExists()
        for (t in listOf("Já comi", "Insulina", "Atividade", "Picadas", "hidratos comidos")) compose.onNodeWithText(t).assertDoesNotExist()
        compose.onNodeWithText("Sensor:", substring = true).assertDoesNotExist()
        shot("25_diary_tomorrow")
        compose.onNodeWithContentDescription("Planear lanche").performScrollTo().performClick()
        compose.onNodeWithText("Banana").performScrollTo().performClick()
        compose.onNodeWithText("Amanhã, 16:00").assertExists()
        compose.onNodeWithText("Guardar refeição").assertDoesNotExist()
        compose.onNodeWithText("Guardar para esse dia").performClick()
        compose.waitForIdle()
        assertEquals(at(1, 16), data.diaryDay(today.plusDays(1)).meals.getValue(MealSlot.Snack).single().at)
    }

    @Test fun `the plus of dinner opens dinner and asks nothing else`() {
        diary()
        plus("Registar jantar").performClick()
        compose.onNodeWithText("Jantar").assertIsDisplayed()
        compose.onNodeWithText("Banana").performScrollTo().performClick()
        compose.onNodeWithText("Pequeno-almoço").assertDoesNotExist() // which meal is not asked again
        compose.onNodeWithText("Hoje, 20:00").assertExists()
        compose.onNodeWithText("Guardar para esse dia").assertExists()
        shot("25_diary_plus_dinner")
        compose.onNodeWithText("Guardar para esse dia").performClick()
        compose.waitForIdle()
        val dinner = data.diaryDay(today).meals.getValue(MealSlot.Dinner)
        assertEquals(3, dinner.size)
        assertTrue(dinner.none { it.eaten })
    }

    @Test fun `the plus of lunch, at lunch time, saves lunch now`() {
        diary()
        plus("Registar almoço").performClick()
        compose.onNodeWithText("Maçã").performScrollTo().performClick()
        compose.onNodeWithText("Guardar refeição").performClick()
        compose.waitForIdle()
        val apple = data.diaryDay(today).meals.getValue(MealSlot.Lunch).single { it.foodName == "Maçã" }
        assertTrue(apple.eaten)
        assertEquals(NOW, apple.at)
        // Two lunches: each one with its hour.
        compose.onNodeWithText("14:05").performScrollTo().assertExists()
        compose.onNodeWithText("12:45").assertExists()
        shot("25_diary_two_lunches")
    }

    @Test fun `the plus of a past dinner uses the hour of dinner`() {
        diary()
        day("Ontem").performClick()
        plus("Registar jantar").performClick()
        compose.onNodeWithText("Maçã").performScrollTo().performClick()
        compose.onNodeWithText("Ontem, 20:00").assertExists()
        compose.onNodeWithText("Guardar para comer mais tarde").assertDoesNotExist()
        compose.onNodeWithText("Guardar refeição").performClick()
        compose.waitForIdle()
        assertEquals(at(-1, 20), data.diaryDay(today.minusDays(1)).meals.getValue(MealSlot.Dinner).single { it.foodName == "Maçã" }.at)
        day("Ontem").assertIsSelected()
    }

    @Test fun `touching a meal opens it to edit, and another food joins that same meal`() {
        diary()
        row("Sopa de legumes").performScrollTo().performClick()
        compose.onNodeWithText("Guardar alterações").assertExists()
        compose.onNodeWithText("Apagar refeição").assertExists()
        compose.onNodeWithText("Juntar outro alimento").performScrollTo().performClick()
        compose.onNodeWithText("Maçã").performScrollTo().performClick()
        shot("25_diary_join")
        compose.onNodeWithText("Guardar refeição").performClick()
        compose.waitForIdle()
        val lunch = data.diaryDay(today).meals.getValue(MealSlot.Lunch)
        assertEquals(3, lunch.size)
        assertEquals(setOf(at(0, 12, 45)), lunch.map { it.at }.toSet())
        assertTrue(lunch.all { it.eaten })
    }

    @Test fun `taking a food out keeps the amount changed in another`() {
        val before = data.diaryDay(today).meals.getValue(MealSlot.Breakfast)
        diary()
        row(before[0].foodName).performScrollTo().performClick()
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Aumentar"))[0].performScrollTo().performClick()
        compose.onNodeWithContentDescription("Tirar ${before[1].foodName}").performScrollTo().performClick()
        compose.onNodeWithText("Guardar alterações").performClick()
        compose.waitForIdle()
        val after = data.diaryDay(today).meals.getValue(MealSlot.Breakfast)
        assertEquals(before.size - 1, after.size)
        assertEquals(before[0].quantity + .5, after.single { it.foodName == before[0].foodName }.quantity, .001)
    }

    @Test fun `a dose, an activity and a finger-prick open to edit`() {
        data.addManual(104, at(0, 11, 30))
        diary()
        for ((text, button) in listOf("07:40" to "Apagar insulina", "esforço" to "Apagar atividade", "104\u00A0mg/dL" to "Apagar picada")) {
            row(text).performScrollTo().performClick()
            compose.onNodeWithText(button).assertExists()
            compose.onNodeWithContentDescription("Voltar").performClick()
            compose.waitForIdle()
        }
        shot("25_diary_records")
    }

    @Test fun `Já comi, and undo`() {
        diary()
        compose.onAllNodesWithText("Já comi").onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(data.diaryDay(today).meals.getValue(MealSlot.Snack).single().eaten)
        compose.onNodeWithText("Lanche: 15 g guardados").assertIsDisplayed()
        shot("25_diary_eaten")
        compose.onNodeWithText("Anular").performClick()
        compose.waitForIdle()
        val snack = data.diaryDay(today).meals.getValue(MealSlot.Snack).single()
        assertFalse(snack.eaten)
        assertEquals(at(0, 16), snack.at)
    }

    @Test fun `by the hour, and the choice stays on another day and after another tab`() {
        diary()
        compose.onNodeWithText("Por horas").performClick()
        compose.onAllNodesWithText("Insulina rápida").assertCountEquals(2) // one row per dose
        shot("25_diary_by_hour")
        day("Ontem").performClick()
        compose.onNodeWithText("Por horas").assertIsSelected()
        compose.onNodeWithText("Histórico").performClick()
        compose.onNodeWithText("Diário").performClick()
        compose.onNodeWithText("Por horas").assertIsSelected()
    }

    @Test fun `a day with nothing is quiet`() {
        diary()
        day("Quarta-feira, 25").performClick()
        compose.onNodeWithText("0 g").assertDoesNotExist()
        compose.onNodeWithText("Ainda não há registos").assertDoesNotExist()
        for (l in listOf("Registar pequeno-almoço", "Registar almoço", "Registar lanche", "Registar jantar", "Registar outra refeição", "Registar insulina", "Registar atividade")) plus(l).assertExists()
        shot("25_diary_empty")
        compose.onNodeWithText("Por horas").performScrollTo().performClick()
        compose.onNodeWithText("Ainda não há registos").assertExists()
        shot("25_diary_empty_by_hour")
    }

    @Test fun `the history opens the diary on its day, in the middle of the strip`() {
        diary(HistoryRoute)
        compose.onNodeWithText("Dia").performClick()
        compose.onNodeWithText("Outro dia").performClick()
        compose.onNode(hasText("quinta-feira, 5 de novembro", substring = true)).performClick() // in the calendar
        compose.onNodeWithText("OK").performClick()
        compose.waitForIdle()
        // The tabs scroll sideways too, so performScrollTo would move them and not the page.
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 900f) }
        compose.onNodeWithText("Refeições").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Ver o diário deste dia").performScrollTo().performClick()
        compose.waitForIdle()
        val node = day("Quinta-feira, 5").assertIsDisplayed().assertIsSelected().fetchSemanticsNode()
        val middle = compose.onNode(androidx.compose.ui.test.isRoot()).fetchSemanticsNode().boundsInRoot.center.x
        assertEquals(middle, node.boundsInRoot.center.x, 3f)
        shot("25_diary_from_history")
    }

    @Test fun `eaten and planned in the same meal stay two numbers`() {
        data.addFood(today, MealSlot.Lunch, data.foods.first { it.id == "f12" }, 1.0, eaten = false, at = at(0, 15))
        diary()
        compose.onNodeWithText("79 g comidos, 15 g planeados").performScrollTo().assertExists()
        compose.onNodeWithText("94 g", substring = true).assertDoesNotExist()
    }

    @Test fun `a meal nobody gave an hour to shows none, and no sensor`() {
        val item = DiaryItem("x", "Hidratos", 30.0, "g", 30.0, eaten = true, at = null)
        diary(days = { DiaryDay(it, mapOf(MealSlot.Breakfast to listOf(item)), emptyList(), emptyList()) }) { _, _ -> Result.success(listOf(sensor(at(0, 8), 112), sensor(at(0, 10), 140))) }
        row("Hidratos").assertExists()
        compose.onNodeWithText("08:00").assertDoesNotExist()
        compose.onNodeWithText("Sensor:", substring = true).assertDoesNotExist()
    }

    // ---------- the sensor around a meal ----------

    @Test fun `before and two hours after a meal, in one request`() {
        val all = listOf(
            sensor(at(0, 7, 59), 90), sensor(at(0, 8, 5), 112), sensor(at(0, 8, 15), 150), // breakfast at 08:10
            sensor(at(0, 10, 0), 160), sensor(at(0, 10, 9), 148), sensor(at(0, 10, 21), 130),
            sensor(at(0, 12, 45), 118), sensor(at(0, 14, 4), 170), // lunch at 12:45: two hours have not passed
        )
        diary { from, to -> Result.success(all.filter { it.measuredAt >= from && it.measuredAt < to }) }
        compose.onNodeWithText("Sensor: 112 antes, 148 duas horas depois").assertExists()
        compose.onNodeWithText("Sensor: 118 antes", substring = true).assertExists()
        assertEquals(listOf(at(-1, 23, 50)), ranges.filter { it == at(-1, 23, 50) || it == at(0, 0) }) // the home screen asks for its own
    }

    @Test fun `readings too far from the meal, or typed by hand, say nothing`() {
        val all = listOf(sensor(at(0, 7, 59), 90), sensor(at(0, 8, 11), 95), sensor(at(0, 9, 59), 120), sensor(at(0, 10, 21), 130), sensor(at(0, 8, 9), 101, ReadingSource.Fingerstick))
        diary { from, to -> Result.success(all.filter { it.measuredAt >= from && it.measuredAt < to }) }
        compose.onNodeWithText("Sensor:", substring = true).assertDoesNotExist()
        row("101\u00A0mg/dL").performScrollTo().assertExists()
    }

    @Test fun `without the sensor the diary goes on`() {
        diary { _, _ -> Result.failure(AppError.Offline) }
        row("Sopa de legumes").assertExists()
        compose.onNodeWithText("Sensor:", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Não foi possível ver as picadas agora.").performScrollTo().assertExists()
    }

    @Test fun dark() {
        diary(theme = ThemeMode.Dark)
        shot("25_diary_dark")
    }
}

/** Whole days on a tall screen, from top to bottom. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rPT-w393dp-h2400dp-xxhdpi", application = android.app.Application::class)
class DiaryFullPage : DiaryBase() {
    @Test fun today() { data.addManual(104, at(0, 11, 30)); diary(); shot("26_diary_today") }
    @Test fun todayDark() { data.addManual(104, at(0, 11, 30)); diary(theme = ThemeMode.Dark); shot("26_diary_today_dark") }
    @Test fun yesterday() { diary(); day("Ontem").performClick(); shot("26_diary_yesterday") }
    @Test fun tomorrow() { diary(); day("Amanhã").performClick(); shot("26_diary_tomorrow") }
    @Test fun byHour() { data.addManual(104, at(0, 11, 30)); diary(); compose.onNodeWithText("Por horas").performClick(); shot("26_diary_by_hour") }
    @Test fun largeText() { data.addManual(104, at(0, 11, 30)); diary(fontScale = 2f); shot("26_diary_today_200") }
    @Test fun largeTextEmpty() { data.addInsulin(at(-2, 9), 6.5, InsulinKind.Rapid); diary(fontScale = 2f); day("Quarta-feira, 25").performClick(); shot("26_diary_empty_200") }
    @Test fun largeTextByHour() { diary(fontScale = 2f); compose.onNodeWithText("Por horas").performClick(); shot("26_diary_by_hour_200") }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-w393dp-h2400dp-xxhdpi", application = android.app.Application::class)
class DiaryEnglish : DiaryBase() {
    @Test fun today() {
        diary()
        compose.onNodeWithText("carbs eaten").assertExists()
        compose.onNodeWithContentDescription("Log dinner").assertExists()
        compose.onAllNodesWithText("Planned").onLast().assertExists()
        shot("26_diary_english")
    }
    @Test fun tomorrow() { diary(); day("Tomorrow").performClick(); compose.onNodeWithText("carbs planned").assertExists(); shot("26_diary_english_tomorrow") }
}
