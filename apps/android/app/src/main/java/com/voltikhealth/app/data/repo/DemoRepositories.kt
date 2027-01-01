package com.voltikhealth.app.data.repo

import com.voltikhealth.app.data.api.AppError
import com.voltikhealth.app.domain.CareClinician
import com.voltikhealth.app.domain.CareInvite
import com.voltikhealth.app.domain.CareTeam
import com.voltikhealth.app.domain.DayChart
import com.voltikhealth.app.domain.DayRecord
import com.voltikhealth.app.domain.DexcomAnswer
import com.voltikhealth.app.domain.FollowedAlert
import com.voltikhealth.app.domain.FollowedDay
import com.voltikhealth.app.domain.InviteKind
import com.voltikhealth.app.domain.JoinedPatient
import com.voltikhealth.app.domain.LastValue
import com.voltikhealth.app.domain.PlanSource
import com.voltikhealth.app.domain.SeriesPoint
import com.voltikhealth.app.domain.relationName
import com.voltikhealth.app.domain.heldPrick
import com.voltikhealth.app.domain.classify
import com.voltikhealth.app.domain.forSearch
import com.voltikhealth.app.domain.dayPartsOf
import com.voltikhealth.app.domain.gmi
import com.voltikhealth.app.domain.variationPct
import com.voltikhealth.app.domain.typicalDay
import com.voltikhealth.app.domain.writeReport
import com.voltikhealth.app.domain.periodStats
import com.voltikhealth.app.domain.Clinical
import com.voltikhealth.app.domain.Availability
import com.voltikhealth.app.domain.SyncResult
import com.voltikhealth.app.domain.MeterActivity
import com.voltikhealth.app.domain.LinkedMeter
import com.voltikhealth.app.domain.AppLanguage
import com.voltikhealth.app.domain.DayParts
import com.voltikhealth.app.domain.PatientFile
import com.voltikhealth.app.domain.tr
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.voltikhealth.app.domain.ActivityEntry
import com.voltikhealth.app.domain.AgendaEntry
import com.voltikhealth.app.domain.Alert
import com.voltikhealth.app.domain.AlertItem
import com.voltikhealth.app.domain.AlertLevel
import com.voltikhealth.app.domain.AlertSeverity
import com.voltikhealth.app.domain.Appointment
import com.voltikhealth.app.domain.CarePermission
import com.voltikhealth.app.domain.Caregiver
import com.voltikhealth.app.domain.ChatMessage
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.DiaryItem
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.Food
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.GMI_DAYS
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.InsulinDose
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.Intensity
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.PatientSummary
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.PersonalData
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.IrisRating
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.HealthSupport
import com.voltikhealth.app.domain.HeartRate
import com.voltikhealth.app.domain.ShareKind
import com.voltikhealth.app.domain.ShareToggle
import com.voltikhealth.app.domain.WatchSharing
import com.voltikhealth.app.domain.FoundMeter
import com.voltikhealth.app.domain.MeterError
import com.voltikhealth.app.domain.MeterReadResult
import com.voltikhealth.app.domain.MeterReadiness
import com.voltikhealth.app.domain.MeterStatus
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import com.voltikhealth.app.domain.Subscription
import com.voltikhealth.app.domain.Therapy
import com.voltikhealth.app.domain.Thread
import com.voltikhealth.app.domain.Thresholds
import com.voltikhealth.app.domain.Trend
import com.voltikhealth.app.domain.User
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The example data of the Android prototype (voltik-mobile-app.netlify.app), for the
 * staging app: Manuel Sousa (58, metalworker, type 1), his diary, reports, doctors and
 * Iris, plus the people of the caregiver and health professional profiles. Everything lives in memory and starts
 * fresh on each demo session; nothing is sent anywhere. Not in the production app.
 */
/** The example meter's id and address. */
private const val METER = "example-meter"

class DemoData(val clock: Clock = Clock.systemDefaultZone()) {
    val zone: ZoneId = clock.zone
    val today: LocalDate get() = LocalDate.now(clock)
    private fun day(offset: Long): LocalDate = today.plusDays(offset)
    private fun at(offset: Long, h: Int, m: Int): Instant = day(offset).atTime(h, m).atZone(zone).toInstant()

    // ---------- people ----------

    var user = User("demo", "Manuel Sousa", "manuel.s@exemplo.pt", null, setOf(ProfileType.Patient), "+351912000111")
        private set
    /** What "Dados pessoais" changed in this session of the example. */
    private var edited: com.voltikhealth.app.domain.PatientEdit? = null
    fun edit(e: com.voltikhealth.app.domain.ProfileEdit) {
        user = user.copy(fullName = e.fullName, phone = e.phone)
        edited = e.patient ?: edited
    }
    var thresholds = Thresholds()
    val patient: Patient get() = Patient(
        birthDate = edited?.birthDate ?: today.minusYears(58).minusDays(40),
        diabetesType = edited?.diabetesType ?: DiabetesType.Type1,
        therapy = if (edited != null) edited?.therapy else Therapy.MultipleDailyInjections,
        occupation = if (edited != null) edited?.occupation else tr("Serralheiro", "Metalworker"),
        thresholds = thresholds,
        gender = if (edited != null) edited?.gender else com.voltikhealth.app.domain.Gender.Male,
        weightKg = if (edited != null) edited?.weightKg else 78.0,
        heightCm = if (edited != null) edited?.heightCm else 172,
    )

    val pros: List<Professional> get() = listOf(
        Professional(tr("Dra. Ana Ribeiro", "Dr Ana Ribeiro"), tr("Endocrinologia", "Endocrinology")),
        Professional(tr("Dr. Tiago Moura", "Dr Tiago Moura"), tr("Medicina Geral e Familiar", "Family medicine")),
        Professional(tr("Enf.ª Carla Lopes", "Nurse Carla Lopes"), tr("Enfermagem, diabetes", "Diabetes nursing")),
    )

    // ---------- glucose ----------

    /** The last 3 hours, every 5 minutes, ending at 112 mg/dL (the prototype's G3H). */
    private val last3h: List<Int> by lazy {
        series(36, 7, 124, 14, 112).toMutableList().also { s ->
            listOf(125, 122, 120, 117, 115, 112).forEachIndexed { i, v -> s[s.size - 6 + i] = v }
        }
    }

    /** Fingerstick values the person logged in this session. */
    private val manual = mutableListOf<GlucoseReading>()

    fun latest(): GlucoseReading {
        val sensor = GlucoseReading(36, clock.instant().minusSeconds(60), 112, Trend.FallingSlow, ReadingSource.Sensor)
        return manual.filter { it.measuredAt.isAfter(sensor.measuredAt) }.maxByOrNull { it.measuredAt } ?: sensor
    }

    /**
     * Every reading between two moments. The last 24 hours are the prototype's (every 15 min
     * until 3 hours ago, then every 5 min); older days have a curve of their own.
     */
    fun range(from: Instant, to: Instant): List<GlucoseReading> {
        // The curve ends when the example was opened, so the past does not move while it is used.
        val end = opened.minusSeconds(60)
        val since = steady(end, clock.instant().minusSeconds(60), 112)
        val recent = last3h.mapIndexed { i, v ->
            GlucoseReading(1000L + i, end.minus(Duration.ofMinutes(5L * (last3h.size - 1 - i))), v, Trend.Stable, ReadingSource.Sensor)
        }
        // Before that, each day has its own curve, which joins the last 3 hours without a jump.
        val firstRecent = recent.first()
        val older = mutableListOf<GlucoseReading>()
        var date = from.atZone(zone).toLocalDate()
        while (date.atStartOfDay(zone).toInstant().isBefore(minOf(firstRecent.measuredAt, to))) {
            older += dayCurve(date).filter { it.measuredAt.isBefore(firstRecent.measuredAt) }.map {
                val near = 1.0 - Duration.between(it.measuredAt, firstRecent.measuredAt).toMinutes() / 60.0
                if (near <= 0) it else it.copy(valueMgDl = (it.valueMgDl * (1 - near) + firstRecent.valueMgDl * near).toInt())
            }
            date = date.plusDays(1)
        }
        return (older + recent + since + manual).filter { !it.measuredAt.isBefore(from) && it.measuredAt.isBefore(to) }.sortedBy { it.measuredAt }
    }

    /** Readings around [value] every 5 minutes after [from]: what came in while the example was open. */
    private fun steady(from: Instant, to: Instant, value: Int): List<GlucoseReading> =
        generateSequence(1L) { it + 1 }.map { from.plusSeconds(it * 300) }.takeWhile { !it.isAfter(to) }
            .mapIndexed { i, at -> GlucoseReading(5000L + i, at, value + (i * 7) % 5 - 2, Trend.Stable, ReadingSource.Sensor) }.toList()

    /**
     * One day of one person, every 5 minutes: calm nights, a rise after each meal and, on the days in
     * [Curve.lows], a low in the afternoon. What the alerts tell happened, happens here.
     */
    private fun dayCurve(date: LocalDate, who: Int = 0): List<GlucoseReading> = curves.getOrPut(who to date) {
        val shape = CURVES[who]
        val r = rng(date.toEpochDay().toInt() + who * 7_919)
        val ago = java.time.temporal.ChronoUnit.DAYS.between(date, today).toInt()
        val told = if (who == 0) TOLD[ago].orEmpty() else emptyList()
        val rise = shape.rise(ago) * (.85 + .3 * r())
        val dip = if (shape.lows(ago)) shape.dip else 8.0
        fun bump(h: Double, at: Double, width: Double, height: Double) = height * kotlin.math.exp(-((h - at) / width) * ((h - at) / width))
        (0 until 288).map { i ->
            val minute = i * 5
            val h = minute / 60.0
            val wave = shape.base + rise * (bump(h, 9.7, 1.2, 38.0) + bump(h, 14.3, 1.3, 42.0) + bump(h, 21.6, 1.4, 48.0)) - bump(h, 16.9, 0.6, dip) + (r() - .5) * 6
            val next = told.indexOfFirst { it.first >= minute }
            val v = when {
                next < 0 || told.first().first > minute -> wave
                told[next].first == minute -> told[next].second.toDouble()
                else -> told[next - 1].let { (m, was) -> was + (told[next].second - was) * (minute - m).toDouble() / (told[next].first - m) }
            }
            GlucoseReading(date.toEpochDay() * 1000 + i, date.atStartOfDay(zone).plusMinutes(minute.toLong()).toInstant(), v.toInt().coerceIn(45, 330), Trend.Stable, ReadingSource.Sensor)
        }
    }

    private val curves = mutableMapOf<Pair<Int, LocalDate>, List<GlucoseReading>>()

    fun start(d: LocalDate): Instant = d.atStartOfDay(zone).toInstant()

    /** The figures of some days, always from the readings on the charts. */
    fun stats(from: LocalDate, to: LocalDate): PeriodStats? {
        val end = minOf(start(to.plusDays(1)), clock.instant())
        return periodStats(range(start(from), end).filter { it.source == ReadingSource.Sensor }, start(from), end)
    }

    fun addManual(value: Int, at: Instant) { manual += GlucoseReading(9_000_000L + nextId++, at, value, Trend.Unknown, ReadingSource.Fingerstick) }
    fun deleteManual(id: Long) { manual.removeAll { it.id == id } }

    /** The example forecast: a slow fall, coherent with the predicted-low alert that follows. */
    val prediction = Prediction(
        78, 30, listOf(108, 101, 95, 89, 83, 78),
        ciLowMgDl = 58, ciHighMgDl = 96, predictedRisk = "imminent_hypoglycemia",
    )

    /** The lows the person logged in this session, by the days on screen. */
    fun loggedLows(from: LocalDate, to: LocalDate = today): Int =
        manual.count { it.valueMgDl < thresholds.targetMin && it.measuredAt.atZone(zone).toLocalDate() in from..to }

    fun stats(period: Period): PeriodStats = stats(if (period == Period.Day) today else today.minusDays(if (period == Period.Week) 6 else 29), today)!!

    fun series(from: LocalDate, to: LocalDate): List<Int> =
        RemoteGlucoseRepository.downsample(range(start(from), start(to.plusDays(1))).filter { it.source == ReadingSource.Sensor }.map { it.valueMgDl }, RemoteGlucoseRepository.CHART_POINTS)

    // ---------- diary ----------

    /** The example dishes, in both languages. The diary keeps their ids, so it changes language with the app. */
    val foods: List<Food> get() = listOf(
        food("f1", 65.0, "Arroz de pato", "Duck rice", PLATE), food("f2", 38.0, "Bacalhau à Brás", "Cod with egg and potato", PLATE),
        food("f3", 42.0, "Bacalhau com natas", "Cod with cream", PLATE), food("f4", 70.0, "Francesinha", "Francesinha sandwich", PLATE),
        food("f5", 48.0, "Cozido à portuguesa", "Portuguese stew", PLATE), food("f6", 62.0, "Bitoque com batata frita", "Steak with chips", PLATE),
        food("f7", 14.0, "Sopa de legumes", "Vegetable soup", BOWL), food("f8", 16.0, "Caldo verde", "Kale soup", BOWL),
        food("f9", 28.0, "Pão", "Bread roll", UNIT), food("f10", 30.0, "Pão com fiambre", "Ham sandwich", UNIT),
        food("f11", 12.0, "Café com leite", "Milky coffee", CUP), food("f12", 15.0, "Maçã", "Apple", UNIT),
        food("f13", 25.0, "Banana", "Banana", UNIT), food("f14", 7.0, "Iogurte natural", "Plain yoghurt", UNIT),
        food("f15", 24.0, "Pastel de nata", "Custard tart", UNIT), food("f16", 22.0, "Sumo de laranja", "Orange juice", CUP),
        food("f17", 72.0, "Massa à bolonhesa", "Pasta bolognese", PLATE), food("f18", 8.0, "Salada mista", "Mixed salad", PLATE),
        food("f19", 40.0, "Arroz branco", "White rice", PLATE), food("f20", 0.0, "Frango grelhado", "Grilled chicken", PLATE),
        food("f21", 0.0, "Pescada cozida", "Boiled hake", PLATE), food("f22", 0.0, "Peixe grelhado", "Grilled fish", PLATE),
        food("f23", 34.0, "Batata cozida", "Boiled potatoes", PLATE), food("f24", 8.0, "Legumes cozidos", "Boiled vegetables", PLATE),
        food("f25", 30.0, "Feijão", "Beans", PLATE), food("f26", 0.0, "Ovo cozido", "Boiled egg", UNIT),
        food("f27", 18.0, "Canja de galinha", "Chicken soup with rice", BOWL), food("f28", 12.0, "Laranja", "Orange", UNIT),
        food("f29", 17.0, "Pera", "Pear", UNIT), food("f30", 5.0, "Bolacha Maria", "Marie biscuit", UNIT),
        food("f31", 10.0, "Leite meio-gordo", "Semi-skimmed milk", CUP), food("f32", 0.0, "Queijo", "Cheese", SLICE),
        food("f33", 14.0, "Torrada", "Toast", UNIT),
        food("f34", 27.0, "Papas de aveia", "Porridge", BOWL), food("f35", 0.0, "Chá sem açúcar", "Tea, no sugar", CUP),
    )

    private fun food(id: String, carbs: Double, pt: String, en: String, unit: Pair<String, String>) = Food(id, tr(pt, en), tr(unit.first, unit.second), carbs)

    private var nextId = 1
    /** The example dish behind a diary item, to say its name in the language on screen. */
    private val foodOf = mutableMapOf<String, String>()
    private fun item(id: String, at: Instant, q: Double = 1.0): DiaryItem {
        val f = foods.first { it.id == id }
        val key = "d${nextId++}"
        foodOf[key] = id
        // Nothing of the example is "eaten" in the future, whatever the time it is opened.
        return DiaryItem(key, f.name, q, f.unit, f.carbsPerUnit * q, eaten = !at.isAfter(clock.instant()), at = at)
    }

    private val diary = mutableMapOf<LocalDate, DiaryDay>()

    init {
        val now = clock.instant()
        fun day(offset: Long, meals: Map<MealSlot, List<DiaryItem>>, insulin: List<InsulinDose>, activities: List<ActivityEntry>) {
            diary[day(offset)] = DiaryDay(day(offset), meals, insulin.filter { !it.at.isAfter(now) }, activities.filter { !it.startedAt.isAfter(now) })
        }
        day(
            0,
            mapOf(
                MealSlot.Breakfast to listOf(item("f10", at(0, 8, 10)), item("f11", at(0, 8, 10))),
                MealSlot.Lunch to listOf(item("f7", at(0, 12, 45)), item("f1", at(0, 12, 45))),
                MealSlot.Snack to listOf(item("f12", at(0, 16, 0))),
                MealSlot.Dinner to listOf(item("f8", at(0, 20, 0)), item("f2", at(0, 20, 0))),
            ),
            listOf(InsulinDose("i1", at(0, 7, 40), 6.0, InsulinKind.Rapid), InsulinDose("i2", at(0, 12, 40), 8.0, InsulinKind.Rapid)),
            listOf(ActivityEntry("a1", WORKSHOP, at(0, 8, 0), 270, Intensity.Moderate)),
        )
        day(
            1,
            mapOf(
                MealSlot.Breakfast to listOf(item("f9", at(1, 8, 0)), item("f11", at(1, 8, 0))),
                MealSlot.Lunch to listOf(item("f5", at(1, 13, 0))),
                MealSlot.Dinner to listOf(item("f7", at(1, 20, 0))),
            ),
            emptyList(), emptyList(),
        )
        day(
            -1,
            mapOf(
                MealSlot.Breakfast to listOf(item("f10", at(-1, 7, 45))),
                MealSlot.Lunch to listOf(item("f6", at(-1, 13, 10))),
                MealSlot.Snack to listOf(item("f14", at(-1, 17, 0))),
                MealSlot.Dinner to listOf(item("f3", at(-1, 20, 20)), item("f15", at(-1, 20, 20))),
            ),
            listOf(
                InsulinDose("i3", at(-1, 7, 30), 6.0, InsulinKind.Rapid),
                InsulinDose("i4", at(-1, 13, 0), 9.0, InsulinKind.Rapid),
                InsulinDose("i5", at(-1, 20, 10), 7.0, InsulinKind.Rapid),
                InsulinDose("i6", at(-1, 22, 30), 18.0, InsulinKind.Long),
            ),
            listOf(ActivityEntry("a2", SITE, at(-1, 14, 30), 150, Intensity.Vigorous)),
        )
    }

    private fun stored(date: LocalDate): DiaryDay = diary[date] ?: DiaryDay.empty(date)

    fun diaryDay(date: LocalDate): DiaryDay {
        val d = stored(date)
        val byId = foods.associateBy { it.id }
        return d.copy(
            meals = d.meals.mapValues { (_, items) -> items.map { i -> foodOf[i.id]?.let(byId::get)?.let { i.copy(foodName = it.name, unit = it.unit) } ?: i } },
            activities = d.activities.map { a -> ACTIVITY_NAMES.firstOrNull { it.first == a.name || it.second == a.name }?.let { a.copy(name = tr(it.first, it.second)) } ?: a },
        )
    }

    /** What was eaten or planned on the days around today, most recent first. */
    fun recentFoods(): List<Food> {
        val byId = foods.associateBy { it.id }
        return (0L downTo -3L).flatMap { diaryDay(day(it)).items.asReversed() }
            .map { i -> foodOf[i.id]?.let(byId::get) ?: Food(i.id, i.foodName, i.unit, if (i.quantity > 0) i.carbs / i.quantity else i.carbs) }
            .distinctBy { it.name }
    }

    fun addFood(date: LocalDate, slot: MealSlot, food: Food, quantity: Double, eaten: Boolean, at: Instant? = null): String {
        val d = stored(date)
        val key = "d${nextId++}"
        if (foods.any { it.id == food.id }) foodOf[key] = food.id
        val hour = when (slot) { MealSlot.Breakfast -> 8; MealSlot.Lunch -> 13; MealSlot.Snack -> 16; MealSlot.Dinner -> 20; MealSlot.Other -> 11 }
        val it = DiaryItem(key, food.name, quantity, food.unit, food.carbsPerUnit * quantity, eaten, at ?: date.atTime(hour, 0).atZone(zone).toInstant())
        diary[date] = d.copy(meals = d.meals + (slot to (d.meals[slot].orEmpty() + it)))
        return key
    }

    private fun changeItems(date: LocalDate, change: (DiaryItem) -> DiaryItem?) {
        val d = stored(date)
        diary[date] = d.copy(meals = d.meals.mapValues { (_, items) -> items.mapNotNull(change) })
    }

    /** "Já comi": now, or the planned time on another day. */
    fun markEaten(date: LocalDate, itemId: String) = changeItems(date) { i ->
        if (i.id == itemId) i.copy(eaten = true, at = if (date == today) clock.instant() else i.at) else i
    }

    fun updateFood(date: LocalDate, id: String, quantity: Double, at: Instant?) = changeItems(date) { i ->
        if (i.id == id) i.copy(quantity = quantity, carbs = if (i.quantity > 0) i.carbs / i.quantity * quantity else i.carbs, at = at ?: i.at) else i
    }

    fun deleteFood(date: LocalDate, id: String) = changeItems(date) { i -> i.takeIf { it.id != id } }

    fun addInsulin(at: Instant, units: Double, kind: InsulinKind): String {
        val date = at.atZone(zone).toLocalDate()
        val d = stored(date)
        val id = "i${nextId++}"
        diary[date] = d.copy(insulin = d.insulin + InsulinDose(id, at, units, kind))
        return id
    }

    fun deleteInsulin(id: String) = diary.keys.toList().forEach { k -> diary[k] = stored(k).let { d -> d.copy(insulin = d.insulin.filter { it.id != id }) } }

    fun updateInsulin(dose: InsulinDose) {
        deleteInsulin(dose.id)
        val date = dose.at.atZone(zone).toLocalDate()
        diary[date] = stored(date).let { it.copy(insulin = it.insulin + dose) }
    }

    fun addActivity(name: String, startedAt: Instant, minutes: Int, intensity: Intensity): String {
        val date = startedAt.atZone(zone).toLocalDate()
        val d = stored(date)
        val id = "a${nextId++}"
        diary[date] = d.copy(activities = d.activities + ActivityEntry(id, name, startedAt, minutes, intensity))
        return id
    }

    fun deleteActivity(id: String) = diary.keys.toList().forEach { k -> diary[k] = stored(k).let { d -> d.copy(activities = d.activities.filter { it.id != id }) } }

    fun updateActivity(activity: ActivityEntry) {
        deleteActivity(activity.id)
        val date = activity.startedAt.atZone(zone).toLocalDate()
        diary[date] = stored(date).let { it.copy(activities = it.activities + activity) }
    }

    // ---------- alerts ----------

    private fun shortDate(d: LocalDate) = DateTimeFormatter.ofPattern("d MMM", if (AppLanguage.english) Locale.UK else Locale.forLanguageTag("pt-PT")).format(d).replace(".", "")

    /** Finger-pricks to act on, logged in this session. */
    private fun outOfRange() = manual.filter { it.valueMgDl < thresholds.targetMin || it.valueMgDl > thresholds.criticalHigh }

    fun recentAlerts(): List<AlertItem> = (outOfRange().map {
        val low = it.valueMgDl < thresholds.targetMin
        AlertItem(null, if (low) tr("Valor baixo, ${it.valueMgDl} mg/dL", "Low, ${it.valueMgDl} mg/dL") else tr("Valor muito alto, ${it.valueMgDl} mg/dL", "Very high, ${it.valueMgDl} mg/dL"), tr("Picada no dedo.", "Finger-prick."), AlertLevel.Risk, it.measuredAt)
    } + listOfNotNull(
        predictedLowSeen?.let { AlertItem(null, tr("Risco de valor baixo", "Risk of a low"), tr("Já viu este alerta.", "You have seen this alert."), AlertLevel.Warn, it) },
        AlertItem(null, tr("Risco de valor baixo", "Risk of a low"), tr("Viu o alerta a tempo. O valor ficou em 96 mg/dL.", "You saw the alert in time. It settled at 96 mg/dL."), AlertLevel.Warn, at(0, 10, 12)),
        AlertItem(null, tr("Valor baixo, 68 mg/dL", "Low, 68 mg/dL"), tr("Durante trabalho físico. Tratado em 20 minutos.", "During physical work. Treated in 20 minutes."), AlertLevel.Risk, at(-1, 16, 40)),
        AlertItem(null, tr("Risco de valor alto", "Risk of a high"), tr("Depois do jantar. Chegou a 212 mg/dL e voltou ao intervalo às 23:40.", "After dinner. It reached 212 mg/dL and was back in range at 23:40."), AlertLevel.Warn, at(-3, 22, 5)),
        AlertItem(null, tr("Sensor sem ligação", "Sensor disconnected"), tr("Voltou ao fim de 8 minutos.", "Back after 8 minutes."), AlertLevel.Plain, at(-4, 11, 30)),
    ) + lowsOf(0).filter { it.at!!.isBefore(start(today.minusDays(1))) }).filter { !it.at!!.isAfter(clock.instant()) }.sortedByDescending { it.at }

    /** The lows of the last seven days, each at its lowest reading. */
    private fun lowsOf(who: Int): List<AlertItem> = (0L..6L).mapNotNull { ago ->
        val low = dayCurve(today.minusDays(ago), who).filter { it.valueMgDl < Clinical.DEFAULT_TARGET_MIN && !it.measuredAt.isAfter(clock.instant()) }
        val least = low.minByOrNull { it.valueMgDl } ?: return@mapNotNull null
        val minutes = low.size * 5
        AlertItem(null, if (least.valueMgDl <= Clinical.CRITICAL_LOW) tr("Valor muito baixo, ${least.valueMgDl} mg/dL", "Very low, ${least.valueMgDl} mg/dL") else tr("Valor baixo, ${least.valueMgDl} mg/dL", "Low, ${least.valueMgDl} mg/dL"), tr("Voltou ao intervalo ao fim de $minutes minutos.", "Back in range after $minutes minutes."), AlertLevel.Risk, least.measuredAt)
    }

    /** When the example was opened: the alert of now keeps its hour. */
    private val opened: Instant = clock.instant()

    private val predictedLowDone get() = predictedLowSeen != null
    private var predictedLowSeen: Instant? = null

    /** The predicted-low alert that arrives shortly after entering as the patient. */
    val predictedLow: Alert? get() = if (predictedLowDone || prediction.contradictedBy(latest(), thresholds)) null else Alert(
        id = "demo-alert",
        type = "predicted_low",
        severity = AlertSeverity.Warning,
        title = tr("Risco de glicemia baixa", "Risk of low glucose"),
        message = tr("Previsão experimental: cerca de 78 mg/dL daqui a 30 minutos, entre 58 e 96 mg/dL.", "Experimental forecast: about 78 mg/dL in 30 minutes, between 58 and 96 mg/dL."),
        suggestedAction = tr("Meça com uma picada e siga o plano que combinou com o seu médico.", "Check with a finger-prick and follow the plan agreed with your doctor."),
        triggeredAt = clock.instant(),
        pending = true,
    )

    fun acknowledgePredictedLow(): Alert? = predictedLow?.copy(pending = false).also { predictedLowSeen = predictedLowSeen ?: clock.instant() }

    /** Raised "now" each time, so the example alert never ages out of the sheet. */
    fun pendingAlerts(): List<Alert> = listOfNotNull(predictedLow)

    // ---------- reports ----------

    private fun weekRange(k: Long): String {
        val end = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(1 + 7 * k)
        val start = end.minusDays(6)
        val first = if (start.month == end.month) "${start.dayOfMonth}" else shortDate(start)
        return tr("Semana de $first a ${shortDate(end)}", "Week of $first to ${shortDate(end)}")
    }

    val reports: List<Report> get() {
        val prev = today.withDayOfMonth(1).minusMonths(1)
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(7)
        return listOf(
            report("r1", weekRange(0), monday, monday.plusDays(6)),
            report("r2", weekRange(1), monday.minusDays(7), monday.minusDays(1)),
            report("r3", reportTitle("month", prev, prev.plusMonths(1).minusDays(1)), prev, prev.plusMonths(1).minusDays(1)),
        )
    }

    private fun report(id: String, title: String, from: LocalDate, to: LocalDate): Report {
        val days = java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1
        val r = writeReport(id, from, to, stats(from, to)!!, stats(from.minusDays(days), from.minusDays(1)), range(start(from), start(to.plusDays(1))), zone)
        val work = if (r.stats.lowEpisodes == 0) emptyList() else listOf(tr("Os valores baixos foram em dias de trabalho físico.", "The lows were on days of physical work."))
        return r.copy(title = title, simple = r.simple.dropLast(work.size) + work + r.simple.takeLast(work.size), technical = r.technical + work)
    }

    // ---------- doctor and messages ----------

    /** One appointment by video, seen from both sides: who with ([pro], [patient]) and when. */
    private data class Visit(val id: String, val pro: Int, val patient: Int, val at: Instant, val reason: Pair<String, String>?)

    private fun workDay(n: Int): Long = generateSequence(1L) { it + 1 }.filter { today.plusDays(it).dayOfWeek.value <= 5 }.elementAt(n - 1)

    private val visits: MutableList<Visit> = run {
        fun v(id: String, pro: Int, patient: Int, day: Long, h: Int, m: Int, pt: String? = null, en: String = "") = Visit(id, pro, patient, at(day, h, m), pt?.let { it to en })
        mutableListOf(
            v("a1", 0, 0, workDay(2), 10, 30, "Valores baixos nas tardes de trabalho", "Lows on work afternoons"),
            v("a2", 2, 0, workDay(18), 15, 0),
            v("v1", 0, 2, 0, 9, 0, "Rotina", "Routine"), v("v2", 0, 5, 0, 10, 30, "Rotina", "Routine"),
            v("v3", 0, 3, 0, 11, 30, "Valores baixos frequentes", "Frequent lows"), v("v4", 0, 1, 0, 15, 0, "Rotina", "Routine"),
            v("v5", 0, 4, workDay(1), 9, 30, "Valores altos depois do jantar", "Highs after dinner"), v("v6", 0, 2, workDay(1), 14, 0, "Rotina", "Routine"),
            v("v7", 0, 3, workDay(4), 11, 0, "Rever o plano", "Review the plan"),
        )
    }
    private fun Visit.toAppointment() = Appointment(id, pros[pro], at, reason?.let { tr(it.first, it.second) })
    val upcoming: List<Appointment> get() = visits.filter { it.patient == 0 && it.at.isAfter(clock.instant().minusSeconds(3600)) }.sortedBy { it.at }.map { it.toAppointment() }
    fun book(professional: Professional, at: Instant, reason: String?): Appointment =
        Visit("a${100 + nextId++}", proIndex(professional), 0, at, reason?.let { it to it }).also { visits += it }.toAppointment()

    private fun proIndex(p: Professional) = pros.indexOfFirst { it.name == p.name }.coerceAtLeast(0)

    fun move(id: String, at: Instant): Appointment? {
        val i = visits.indexOfFirst { it.id == id }
        if (i < 0) return null
        visits[i] = visits[i].copy(at = at)
        return visits[i].toAppointment()
    }

    fun cancel(id: String): Boolean = visits.removeAll { it.id == id }

    /** When Dra. Ana sees patients; the others keep the usual hours. */
    var availability = Availability()

    fun slots(pro: Int, date: LocalDate): List<LocalTime> {
        val taken = visits.filter { it.pro == pro && it.at.atZone(zone).toLocalDate() == date }.map { it.at.atZone(zone).toLocalTime() }
        val a = if (pro == 0) availability else Availability()
        return a.slots(date).filter { s ->
            !date.atTime(s).atZone(zone).toInstant().isBefore(clock.instant()) &&
                taken.none { s < it.plusMinutes(a.minutes.toLong()) && it < s.plusMinutes(a.minutes.toLong()) }
        }
    }
    fun slots(pro: Professional, date: LocalDate) = slots(proIndex(pro), date)

    fun threadOf(p: Professional): String = THREADS[proIndex(p)]

    val past: List<Appointment> get() = listOf(Appointment("p1", pros[0], at(-34, 11, 0)), Appointment("p2", pros[1], at(-146, 9, 30)))

    private fun drChat() = listOf(
        ChatMessage(false, tr("Bom dia, Manuel. Vi os valores das tardes de trabalho. Vamos ver o lanche das 16h na consulta.", "Good morning, Manuel. I saw your readings on work afternoons. Let’s look at your 4 pm snack at the appointment."), at = at(-1, 9, 14), read = true),
        ChatMessage(true, tr("Bom dia, doutora. Obrigado. Nesses dias fico mais cansado.", "Good morning, doctor. Thank you. I feel more tired on those days."), at = at(-1, 9, 32), read = true),
    )

    /** What the person wrote in this session, by conversation. */
    private val sent = mutableMapOf<String, List<ChatMessage>>()

    fun thread(id: String): Thread {
        val ana = pros[0]; val carla = pros[2]
        val patient = tr("Doente", "Patient")
        val t = when (id) {
            "dr" -> Thread(id, ana.name, "AR", ana.specialty, drChat())
            "carla" -> Thread(id, carla.name, "CL", carla.specialty, listOf(
                ChatMessage(false, tr("Olá, Manuel. Já recebi os dados do sensor novo. Está tudo a funcionar?", "Hello, Manuel. I got the data from the new sensor. Is everything working?"), at = at(-3, 15, 20), read = true),
                ChatMessage(true, tr("Sim, está tudo a ligar bem.", "Yes, it is all connecting well."), at = at(-3, 15, 41), read = true),
            ))
            "tiago" -> pros[1].let { m ->
                Thread(id, m.name, "TM", m.specialty, listOf(
                    ChatMessage(false, tr("Bom dia, Manuel. As análises estão bem. Falamos melhor na próxima consulta.", "Good morning, Manuel. Your blood tests are fine. We will talk more at the next appointment."), at = at(-12, 10, 5), read = true),
                    ChatMessage(true, tr("Obrigado, doutor.", "Thank you, doctor."), at = at(-12, 12, 30), read = true),
                ))
            }
            "avo" -> Thread(id, tr("Avó Maria", "Grandma Maria"), "MF", tr("Familiar", "Relative"), listOf(
                ChatMessage(true, tr("Avó, já comeu alguma coisa?", "Grandma, have you eaten?"), at = at(-1, 16, 42), read = true),
                ChatMessage(false, tr("Já lanchei, filha. Comi a torrada e o chá.", "I had my snack, dear. Toast and tea."), at = at(-1, 16, 50), read = true),
            ), phone = "+351 220 123 456")
            "pai" -> Thread(id, tr("Pai", "Dad"), "MS", tr("Familiar", "Relative"), listOf(
                ChatMessage(false, tr("Estou bem, já comi.", "I am fine, I have eaten."), at = at(-1, 17, 5), read = true),
            ), phone = "+351 910 456 789")
            "eqavo" -> Thread(id, carla.name, "CL", tr("Equipa da Maria", "Maria’s team"), listOf(
                ChatMessage(false, tr("Sobre a Maria: ligo-lhe na sexta.", "About Maria: I will call her on Friday."), at = at(-3, 11, 0), read = true),
            ))
            "p_rui" -> Thread(id, "Rui Carvalho", "RC", patient, listOf(
                ChatMessage(false, tr("Doutora, o sensor desligou-se outra vez.", "Doctor, the sensor disconnected again."), at = at(-1, 18, 12)),
            ))
            "p_manuel" -> Thread(id, "Manuel Sousa", "MS", patient, drChat().map { it.copy(fromMe = !it.fromMe) })
            else -> patients.firstOrNull { patientThread(it.id) == id }.let { p -> Thread(id, p?.name.orEmpty(), p?.initials.orEmpty(), patient, emptyList()) }
        }
        return t.copy(messages = t.messages + sent[id].orEmpty())
    }

    fun send(id: String, text: String, attachment: String?): Thread {
        sent[id] = sent[id].orEmpty() + ChatMessage(true, text, attachment, at = clock.instant())
        return thread(id)
    }

    // ---------- Iris ----------

    private fun insulinToday(): String {
        val doses = stored(today).insulin
        fun sum(k: InsulinKind) = doses.filter { it.kind == k }.sumOf { it.units }.let { if (it % 1.0 == 0.0) "${it.toInt()}" else "$it".replace(".", tr(",", ".")) }
        return if (doses.isEmpty()) tr("Hoje ainda não registou insulina.", "You have not logged any insulin today.")
        else tr("No Diário de hoje estão ${sum(InsulinKind.Rapid)} U de insulina rápida e ${sum(InsulinKind.Long)} U de lenta. É só o que registou: pode faltar alguma.", "Today's Diary has ${sum(InsulinKind.Rapid)} U of rapid insulin and ${sum(InsulinKind.Long)} U of long-acting. That is only what you logged: something may be missing.")
    }

    /** The last seven days, with the numbers of the history. */
    private fun weekInWords(): String {
        val now = stats(Period.Week); val was = stats(today.minusDays(13), today.minusDays(7))!!
        val better = now.timeInRangePct > was.timeInRangePct
        val lows = now.lowEpisodes + loggedLows(today.minusDays(6))
        return (if (better) tr("Correu melhor. ", "It went better. ") else "") +
            tr("Esteve ${now.timeInRangePct}% do tempo no intervalo; na semana anterior foram ${was.timeInRangePct}%.", "You were in range ${now.timeInRangePct}% of the time; the week before it was ${was.timeInRangePct}%.") + "\n\n" +
            tr("Teve $lows valores baixos, quase sempre à tarde, em dias de trabalho físico.", "You had $lows lows, mostly in the afternoon, on days of physical work.")
    }

    val irisGreeting: String get() = tr("Olá, Manuel. Posso resumir os seus registos e dizer-lhe quando é a consulta. O que quer saber?", "Hello, Manuel. I can sum up your records and tell you when your appointment is. What would you like to know?")

    /** Paragraphs apart become messages apart, one after the other. */
    fun irisReply(q: String): String {
        val visit = upcoming.firstOrNull()
        val day = visit?.at?.atZone(zone)?.let { "${shortDate(it.toLocalDate())}, ${"%02d:%02d".format(it.hour, it.minute)}" }
        fun has(words: String) = Regex(words, RegexOption.IGNORE_CASE).containsMatchIn(q)
        return when {
            // What was logged is a fact, not advice; anything about what to take goes to the next line.
            has("quant|how much|how many") && has("\\btomei\\b|registei|did i take|have i taken|i logged") && has("insulin|unidade|units") && !has("posso|devo|mais|should|can i|more|another") -> insulinToday()
            // Doses first: no other word in the question may get past this.
            has("insulin|dose|unidade|units|bolus") -> tr("Não posso sugerir doses de insulina. Quem decide é a sua médica.\n\nPosso mostrar-lhe os registos para levar à consulta.", "I cannot suggest insulin doses. Your doctor decides.\n\nI can show you your records to take to the appointment.")
            has("lanch|comer|hidrat|snack|eat|carb") -> tr("Não lhe posso dizer quanto comer. Siga o que combinou com a sua médica.\n\nNas tardes de trabalho os seus valores costumam baixar. Vale a pena falar disso na consulta.", "I cannot tell you how much to eat. Follow what you agreed with your doctor.\n\nYour readings tend to drop on work afternoons. It is worth raising at the appointment.")
            has("tempo no intervalo|time in range") -> tr("É a parte do dia em que a sua glicemia esteve entre 70 e 180 mg/dL. Quanto mais alta a percentagem, mais tempo esteve bem.\n\nO objetivo certo para si é o que combinou com a sua médica.", "It is the part of the day your glucose was between 70 and 180 mg/dL. The higher the percentage, the longer it was where it should be.\n\nThe right goal for you is the one agreed with your doctor.")
            has("cetona|keton") -> tr("São substâncias que o corpo produz quando usa gordura em vez de açúcar, por exemplo se faltar insulina. Medem-se com tiras próprias.\n\nCom a glicemia muito alta, siga o seu plano. Se tiver cetonas altas ou vómitos, ligue para o 112.", "They are substances the body makes when it uses fat instead of sugar, for example when insulin is missing. You measure them with special strips.\n\nWith very high glucose, follow your plan. With high ketones or vomiting, call 112.")
            has("semana|resumo|correu|week|summary") -> weekInWords()
            has("porqu|por que|\\bwhy") -> latest().let { r ->
                val t = "%02d:%02d".format(r.measuredAt.atZone(zone).hour, r.measuredAt.atZone(zone).minute)
                tr("Não consigo dizer a causa. O último valor é ${r.valueMgDl} mg/dL, às $t.\n\nVeja no Diário o que comeu, a insulina e a atividade das últimas horas. Se tiver dúvidas, meça com uma picada.", "I cannot tell you the cause. Your last reading is ${r.valueMgDl} mg/dL, at $t.\n\nCheck the food, insulin and activity of the last few hours in your Diary. If in doubt, use a finger-prick.")
            }
            has("baix|hipo|\\blow|hypo") -> manual.filter { it.valueMgDl < thresholds.targetMin && it.measuredAt.isAfter(at(-1, 16, 40)) }.maxByOrNull { it.measuredAt }?.let { r ->
                val z = r.measuredAt.atZone(zone); val t = "%02d:%02d".format(z.hour, z.minute); val now = z.toLocalDate() == today
                tr("Foi ${if (now) "hoje" else "ontem"} às $t, com ${r.valueMgDl} mg/dL, numa picada no dedo.", "It was ${if (now) "today" else "yesterday"} at $t, at ${r.valueMgDl} mg/dL, from a finger-prick.") +
                    if (heldPrick(manual, thresholds, clock.instant())?.id == r.id) tr("\n\nAinda não registou outra medição. Siga o seu plano para o valor baixo e volte a fazer uma picada.", "\n\nYou have not logged another measurement since. Follow your plan for a low and do another finger-prick.") else ""
            } ?: tr("Foi ontem às 16:40, com 68 mg/dL, durante trabalho físico. Voltou ao intervalo em 20 minutos.", "It was yesterday at 16:40, at 68 mg/dL, during physical work. You were back in range in 20 minutes.")
            has("médic|medic|consulta|doutora|visit|doctor|appointment") -> if (visit == null) tr("Não tem consultas marcadas.", "You have no appointments booked.") else tr("A próxima é a $day, por vídeo, com a ${visit.professional.name}.", "The next one is on $day, by video, with ${visit.professional.name}.")
            else -> tr("Ainda não sei responder a isso. Pode perguntar como correu a semana, quando foi o último valor baixo ou quando é a consulta.", "I cannot answer that yet. You can ask how the week went, when the last low was or when your appointment is.")
        }
    }

    // ---------- profile ----------

    private var nextPerson = 1

    /** Relations are kept in Portuguese and shown in the language of the app. */
    private val emergencyList = mutableListOf(
        EmergencyContact("Inês Sousa", "Filha", "+351912345678", "c1"),
        EmergencyContact("Pedro Sousa", "Filho", "+351913222111", "c2"),
    )
    fun contacts(): List<EmergencyContact> = emergencyList.map { it.copy(relation = relationName(it.relation)) }
    fun addContact(c: EmergencyContact): EmergencyContact = c.copy(id = "c${100 + nextPerson++}").also { emergencyList += it }
    fun updateContact(c: EmergencyContact) = emergencyList.replaceAll { if (it.id == c.id) c else it }
    fun removeContact(id: String) = emergencyList.removeAll { it.id == id }
    fun orderContacts(ids: List<String>) = emergencyList.sortBy { ids.indexOf(it.id) }

    private val caregivers = mutableListOf(
        Caregiver("l1", "Inês Sousa", "Filha", CarePermission.Full),
        Caregiver("l2", "Pedro Sousa", "Filho", CarePermission.AlertsOnly),
    )
    private var followedByAna = true
    fun team() = CareTeam(
        caregivers.map { it.copy(relation = relationName(it.relation)) },
        if (followedByAna) listOf(CareClinician("f1", pros[0].name, pros[0].specialty, tr("Clínica de exemplo", "Example clinic"), day(-34))) else emptyList(),
    )
    fun setPermission(id: String, permission: CarePermission) = caregivers.replaceAll { if (it.id == id) it.copy(permission = permission) else it }
    fun revokeCaregiver(id: String) = caregivers.removeAll { it.id == id }
    fun endFollowUp() { followedByAna = false }

    private val inviteList = mutableListOf<CareInvite>()
    fun invites(): List<CareInvite> = inviteList.map { it.copy(relation = relationName(it.relation)) }
    fun invite(kind: InviteKind, permission: CarePermission?, relation: String): CareInvite {
        val n = nextPerson++
        val code = List(2) { i -> List(4) { k -> CODE_LETTERS[(n * 7 + i * 11 + k * 5) % CODE_LETTERS.length] }.joinToString("") }.joinToString("")
        return CareInvite("n$n", kind, code, permission, relation, clock.instant().plus(Duration.ofHours(72))).also { inviteList += it }
    }
    fun cancelInvite(id: String) = inviteList.removeAll { it.id == id }

    val subscription: Subscription get() = Subscription(tr("Plano da empresa", "Company plan"), "Metalúrgica do Vale", true, PlanSource.Company, today.plusMonths(7).with(TemporalAdjusters.lastDayOfMonth()))

    val shared = mutableListOf(
        ShareToggle(ShareKind.HeartRate, true),
        ShareToggle(ShareKind.Steps, true),
        ShareToggle(ShareKind.Effort, true),
        ShareToggle(ShareKind.Glucose, false),
        ShareToggle(ShareKind.Sleep, false),
    )

    /** When the person last touched "Sincronizar agora"; before that, the watch synced 4 minutes ago. */
    private var syncedAt: Instant? = null
    val lastSync: Instant get() = syncedAt ?: clock.instant().minusSeconds(60)
    fun sync(): SyncResult { syncedAt = clock.instant(); return SyncResult.Done }

    val removedDevices = mutableSetOf<String>()
    val devices: List<Device> get() = listOf<Device?>(
        Device("s1", DeviceKind.CgmSensor, tr("Sensor de glicemia", "Glucose sensor"), DeviceStatus.Active, 82, clock.instant().minusSeconds(60), clock.instant().plus(Duration.ofDays(9)), clock.instant().minus(Duration.ofDays(5))),
        Device("w1", DeviceKind.Smartwatch, tr("Relógio de exemplo", "Example watch"), DeviceStatus.Active, 64, lastSync, null),
        Device(METER, DeviceKind.Glucometer, meterModel, DeviceStatus.Active, null, meterReadAt, null).takeIf { meterReadAt != null },
    ).filterNotNull().filter { it.id !in removedDevices }

    // ---------- the example meter: found and read like a real one, without Bluetooth ----------

    private val meterModel: String get() = tr("Medidor de exemplo", "Example meter")
    private var meterReadAt: Instant? = null
    private var meterValue: GlucoseReading? = null
    val meterStatus = kotlinx.coroutines.flow.MutableStateFlow(MeterStatus())
    fun foundMeter() = FoundMeter(METER, meterModel)

    fun readMeter(address: String, fromNow: Boolean): MeterReadResult {
        val now = clock.instant()
        val first = meterReadAt == null
        // Two finger-pricks of the last days the first time, nothing new after that.
        if (first && !fromNow) {
            addManual(131, now.minus(Duration.ofHours(46)))
            val last = now.minus(Duration.ofHours(27))
            addManual(118, last)
            meterValue = manual.last()
        }
        meterReadAt = now
        val result = MeterReadResult(if (first && !fromNow) 2 else 0, emptyMap())
        meterStatus.value = MeterStatus(
            listOf(LinkedMeter(address, meterModel, meterValue?.valueMgDl, meterValue?.measuredAt, reported = true, deviceId = METER)), activity = MeterActivity.Read(result, now),
        )
        return result
    }

    fun remove(device: Device) {
        if (device.id == METER) {
            meterReadAt = null
            meterValue = null
            meterStatus.value = MeterStatus()
        } else removedDevices += device.id
    }

    /** Of the watch, only while the person lets it share the heart rate. */
    val heartRate: HeartRate? get() =
        if ("w1" !in removedDevices && shared.any { it.kind == ShareKind.HeartRate && it.on }) HeartRate(72, lastSync) else null

    val irisInsight: String get() = tr(
        "Nas tardes de trabalho a sua glicemia costuma baixar entre as 15:00 e as 18:00. Vale a pena falar disto na próxima consulta.",
        "On work afternoons your glucose usually goes down between 15:00 and 18:00. It is worth mentioning at your next appointment.",
    )

    val personal: PersonalData get() = PersonalData(user.fullName, java.time.Period.between(patient.birthDate, today).years, patient.occupation, patient.diabetesType, "Metalúrgica do Vale", "manuel.s@exemplo.pt")

    // ---------- caregiver (Inês Sousa) ----------

    private var joined = false
    /** Who the caregiver stopped following in this session. */
    private val left = mutableSetOf<String>()

    private fun value(who: Int, trend: Trend = Trend.Stable) = NOWS[who].let { n -> LastValue(n.value, clock.instant().minus(Duration.ofMinutes(n.minutes)), trend, classify(n.value, Thresholds())) }

    /** The last hours of someone, in the quarters of an hour the API gives. */
    private fun points(who: Int, hours: Long): List<SeriesPoint> = clock.instant().let { now -> quarters(patientRange(who, now.minus(Duration.ofHours(hours)), now.plusSeconds(1))) }

    private fun quarters(readings: List<GlucoseReading>): List<SeriesPoint> =
        readings.groupBy { it.measuredAt.epochSecond / 900 }.map { (quarter, r) ->
            SeriesPoint(Instant.ofEpochSecond(quarter * 900 + 450), r.map { it.valueMgDl }.average().roundToInt(), r.minOf { it.valueMgDl }, r.maxOf { it.valueMgDl })
        }.sortedBy { it.at }

    val followed: List<FollowedPerson> get() = listOfNotNull(
        FollowedPerson(
            PEOPLE[1], "k1", tr("Avó Maria", "Grandma Maria"), "Maria Fernandes", CarePermission.AlertsAndValues, value(1), points(1, 3),
            phone = "+351 220 123 456", summary = tr("Noite calma, sem alertas", "Quiet night, no alerts"), threadId = "avo",
        ),
        FollowedPerson(
            PEOPLE[0], "k0", tr("Pai", "Dad"), "Manuel Sousa", CarePermission.Full, value(0, Trend.FallingSlow), points(0, 3),
            pending = pendingAlerts().size, phone = "+351 910 456 789", summary = tr("Um valor baixo ontem, tratado", "One low yesterday, treated"), threadId = "pai", atRisk = true,
        ),
        if (joined) FollowedPerson(
            UNCLE, "k9", tr("Tio Jorge", "Uncle Jorge"), "Jorge Sousa", CarePermission.AlertsAndValues,
            LastValue(138, clock.instant(), Trend.Stable, GlucoseStatus.InRange), uncle(3), summary = tr("Acabou de se juntar", "Just joined"),
        ) else null,
    ).filter { it.id !in left }

    private fun uncle(hours: Int): List<SeriesPoint> {
        val end = clock.instant().epochSecond / 900
        return List(hours * 4) { i -> (128 + i % 4 * 3).let { v -> SeriesPoint(Instant.ofEpochSecond((end - hours * 4 + 1 + i) * 900 - 450), v, v - 2, v + 2) } }
    }

    /** The last 24 hours of a followed person; what they do not share is null, as in the API. */
    fun followedDay(id: String): FollowedDay? {
        val p = followed.firstOrNull { it.id == id } ?: return null
        val now = clock.instant()
        val from = now.minus(Duration.ofHours(24))
        val who = PEOPLE.indexOf(id)
        return FollowedDay(
            name = p.fullName, permission = p.permission, thresholds = Thresholds(), latest = p.latest,
            series = if (who < 0) uncle(24) else points(who, 24),
            heartRate = if (who == 0) heartRate else null,
            prediction = if (who == 0) prediction else null,
            alerts = alertsOf(p),
            records = if (p.permission != CarePermission.Full) null else listOf(-1L, 0L).map { diaryDay(day(it)) }.flatMap { d ->
                d.meals.flatMap { (slot, items) -> items.filter { it.eaten && it.at != null }.groupBy { it.at!! }.map { (at, same) -> DayRecord.Meal(at, slot, same) } } +
                    d.insulin.map { DayRecord.Insulin(it.at, it) } + d.activities.map { DayRecord.Activity(it.startedAt, it) }
            }.filter { !it.at.isBefore(from) && !it.at.isAfter(now) }.sortedByDescending { it.at },
        )
    }

    /** With 6 letters or digits any code works, once. */
    fun join(code: String): JoinedPatient? {
        if (code.count { it.isLetterOrDigit() } < 6 || joined) return null
        joined = true
        return JoinedPatient(UNCLE, "Jorge Sousa", InviteKind.Caregiver, CarePermission.AlertsAndValues)
    }

    fun leave(id: String) { left += id }

    fun followedAlerts(p: FollowedPerson): List<AlertItem> = if (p.id == PEOPLE[1]) listOf(
        AlertItem(null, tr("Valor alto, 192 mg/dL", "High, 192 mg/dL"), tr("Depois do jantar. Voltou ao intervalo em 1 hora.", "After dinner. Back in range within an hour."), AlertLevel.Warn, at(-1, 21, 10)),
    ) + lowsOf(1).filter { it.at!!.isBefore(at(-1, 21, 10)) } else if (p.id == PEOPLE[0]) listOf(
        AlertItem(null, tr("Risco de valor baixo", "Risk of a low"), tr("Viu o alerta a tempo. O valor ficou em 96 mg/dL.", "He saw the alert in time. It settled at 96 mg/dL."), AlertLevel.Warn, at(0, 10, 12)),
        AlertItem(null, tr("Valor baixo, 68 mg/dL", "Low, 68 mg/dL"), tr("Tratou e subiu em 20 minutos.", "He treated it and it rose in 20 minutes."), AlertLevel.Risk, at(-1, 16, 40)),
    ).plus(lowsOf(0).filter { it.at!!.isBefore(start(today.minusDays(1))) }).filter { !it.at!!.isAfter(clock.instant()) } else emptyList()

    /** The same, and first the alert of now that nobody confirmed yet. */
    private fun alertsOf(p: FollowedPerson): List<Alert> =
        (if (p.id == PEOPLE[0]) pendingAlerts() else emptyList()) + followedAlerts(p).mapIndexed { i, a ->
            val type = when (a.level) { AlertLevel.Risk -> "critical_low"; AlertLevel.Warn -> "predicted_low"; AlertLevel.Plain -> "sensor_disconnected" }
            Alert("${p.id}-$i", type, if (a.level == AlertLevel.Risk) AlertSeverity.Critical else AlertSeverity.Warning, a.title, a.detail, null, a.at!!, pending = false)
        }

    fun pendingOf(id: String): List<Alert> = followed.filter { it.id == id }.flatMap { alertsOf(it) }.filter { it.pending }

    fun everyAlert(): List<FollowedAlert> = followed.flatMap { p -> alertsOf(p).map { FollowedAlert(p.id, p.shortName, it) } }.sortedByDescending { it.alert.triggeredAt }

    // ---------- health professional (Dra. Ana Ribeiro) ----------

    /** What each example patient has now: the reading and how long ago it came. */
    private data class Now(val value: Int, val minutes: Long)

    /** Every reading of a patient between two moments, joined to the one they have now. */
    fun patientRange(who: Int, from: Instant, to: Instant): List<GlucoseReading> {
        if (who == 0) return range(from, to).filter { it.source == ReadingSource.Sensor }
        val now = NOWS[who]
        val last = opened.minus(Duration.ofMinutes(now.minutes))
        val out = mutableListOf<GlucoseReading>()
        var date = from.atZone(zone).toLocalDate()
        while (start(date).isBefore(minOf(to, last))) {
            // Rui's sensor lost the nights of some days.
            val gap = CURVES[who].gap(java.time.temporal.ChronoUnit.DAYS.between(date, today).toInt())
            out += dayCurve(date, who).filter { !it.measuredAt.isAfter(last) && !(gap && it.measuredAt.atZone(zone).hour < 14) }.map {
                val near = 1.0 - Duration.between(it.measuredAt, last).toMinutes() / 120.0
                if (near <= 0) it else it.copy(valueMgDl = (it.valueMgDl * (1 - near) + now.value * near).toInt())
            }
            date = date.plusDays(1)
        }
        out += steady(last, clock.instant().minus(Duration.ofMinutes(now.minutes)), now.value)
        return out.filter { !it.measuredAt.isBefore(from) && it.measuredAt.isBefore(to) }
    }

    private fun patientStats(who: Int, from: LocalDate, to: LocalDate): PeriodStats? {
        val end = minOf(start(to.plusDays(1)), clock.instant())
        return periodStats(patientRange(who, start(from), end), start(from), end)
    }

    fun patientAlerts(who: Int): List<AlertItem> = if (who == 0) recentAlerts() else {
        val now = NOWS[who]
        listOfNotNull(
            if (now.minutes > 30) AlertItem(null, tr("Sem leituras há ${now.minutes} min", "No readings for ${now.minutes} min"), tr("O sensor deixou de enviar valores.", "The sensor stopped sending values."), AlertLevel.Warn, clock.instant().minus(Duration.ofMinutes(now.minutes))) else null,
            if (now.value > Clinical.DEFAULT_TARGET_MAX) AlertItem(null, tr("Valor alto, ${now.value} mg/dL", "High, ${now.value} mg/dL"), highSince(who).let { t -> lasted(t).let { (pt, en) -> tr("Acima do intervalo há $pt.", "Above range for $en.") } }, AlertLevel.Warn, highSince(who)) else null,
        ) + lowsOf(who)
    }

    /** Since when a patient has been above range without a break, up to a day. */
    private fun highSince(who: Int): Instant = clock.instant().let { now ->
        patientRange(who, now.minus(Duration.ofHours(24)), now.plusSeconds(1)).takeLastWhile { it.valueMgDl > Clinical.DEFAULT_TARGET_MAX }.firstOrNull()?.measuredAt ?: now
    }

    private fun lasted(since: Instant): Pair<String, String> = Duration.between(since, clock.instant()).toMinutes().let { m ->
        if (m < 60) "$m min" to "$m min" else (m / 60).let { h -> (if (h == 1L) "1 hora" else "$h horas") to (if (h == 1L) "1 hour" else "$h hours") }
    }

    /** Two weeks of figures for the list, worked out once. */
    private val fortnight by lazy { NOWS.indices.map { patientStats(it, today.minusDays(14), today.minusDays(1))!! } }

    /** The place of a patient in the example's lists. */
    fun indexOf(id: String): Int = PEOPLE.indexOf(id)

    val patients: List<PatientSummary> get() {
        val same = tr("Sem alterações", "No changes")
        fun patient(i: Int, name: String, age: Int, type: DiabetesType, note: String? = null, reason: String? = null, trend: Trend = Trend.Stable): PatientSummary {
            val s = fortnight[i]
            // What is happening now and nobody confirmed: a sensor without values, a high value, a warning of a low.
            val open = if (i == 0) pendingAlerts().size else listOf(NOWS[i].minutes > 30, NOWS[i].value > Clinical.DEFAULT_TARGET_MAX).count { it }
            val critical = lowsOf(i).count { it.at!!.isAfter(clock.instant().minus(Duration.ofDays(7))) && it.title.startsWith(tr("Valor muito baixo", "Very low")) }
            return PatientSummary(
                PEOPLE[i], name, age, type, value(i, trend), s.timeInRangePct, s.belowPct, open, critical, reason,
                note ?: when (s.lowEpisodes) { 0 -> same; 1 -> tr("1 valor baixo em 14 dias", "1 low in 14 days"); else -> tr("${s.lowEpisodes} valores baixos em 14 dias", "${s.lowEpisodes} lows in 14 days") },
                s.lowEpisodes,
            )
        }
        val rui = fortnight[3].lowEpisodes
        return listOf(
            patient(0, "Manuel Sousa", 58, DiabetesType.Type1, tr("Valores baixos à tarde", "Lows in the afternoon"), trend = Trend.FallingSlow),
            patient(1, "Maria Fernandes", 81, DiabetesType.Type2),
            patient(2, "Joana Pires", 24, DiabetesType.Type1),
            patient(3, "Rui Carvalho", 45, DiabetesType.Type1, reason = tr("$rui valores baixos em 14 dias, sem dados há 40 min", "$rui lows in 14 days, no data for 40 min"), trend = Trend.Unknown),
            patient(4, "Fernando Alves", 67, DiabetesType.Type2, reason = lasted(highSince(4)).let { (pt, en) -> tr("186 mg/dL agora, alto há $pt", "186 mg/dL now, high for $en") }),
            patient(5, "Sofia Martins", 33, DiabetesType.Type1),
        )
    }

    /** The last 24 hours of a patient, for the chart. */
    fun lastDay(who: Int) = DayChart(Thresholds(), points(who, 24))

    /** The chosen days in the shape of a clinical report, all of it from the readings. */
    fun file(who: Int, from: LocalDate = today.minusDays(14), to: LocalDate = today.minusDays(1)): PatientFile {
        val end = minOf(start(to.plusDays(1)), clock.instant())
        val list = patientRange(who, start(from), end)
        val s = periodStats(list, start(from), end)
        val afternoon = list.count { it.valueMgDl < Clinical.DEFAULT_TARGET_MIN && it.measuredAt.atZone(zone).hour in 12..17 } * 2 > list.count { it.valueMgDl < Clinical.DEFAULT_TARGET_MIN }
        val long = java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1 >= GMI_DAYS
        return PatientFile(
            from, to, s, s?.takeIf { long }?.let { gmi(it.meanMgDl) }, variationPct(list), typicalDay(list, zone),
            if (patients[who].diabetesType == DiabetesType.Type1) Therapy.MultipleDailyInjections else Therapy.OralMedication,
            if (s != null && s.lowEpisodes > 2 && afternoon) tr("Valores baixos entre as 12:00 e as 18:00", "Lows between 12:00 and 18:00") to tr("Foi nestas horas a maioria do tempo com valores baixos. Veja no diário o que comeu e a atividade desses dias.", "Most of the time in lows was at these hours. See in the diary what they ate and did on those days.") else null,
        )
    }

    // ---------- reports about someone else ----------

    /** Only the days are in the id, so the numbers are always worked out from the readings. */
    fun patientReport(who: Int, from: LocalDate, to: LocalDate): Report? {
        val days = java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1
        val list = patientRange(who, start(from), minOf(start(to.plusDays(1)), clock.instant()))
        val now = patientStats(who, from, to) ?: return null
        return writeReport("$MADE${PEOPLE[who]}:${from.toEpochDay()}:${to.toEpochDay()}", from, to, now, patientStats(who, from.minusDays(days), from.minusDays(1)), list, zone)
    }

    fun reportOf(patient: String, id: String): Report? = if (id.startsWith(MADE)) id.split(':').let { patientReport(indexOf(patient), LocalDate.ofEpochDay(it[2].toLong()), LocalDate.ofEpochDay(it[3].toLong())) }
        else reports.firstOrNull { patient == PEOPLE[0] && it.id == id }

    /** What a patient logged: Manuel's own diary; for the others, a plain day of the example dishes. */
    fun patientDiary(who: Int, date: LocalDate): DiaryDay {
        if (who == 0) return diaryDay(date)
        if (date.isAfter(today)) return DiaryDay.empty(date)
        val byId = foods.associateBy { it.id }
        fun meal(h: Int, m: Int, vararg ids: String): List<DiaryItem> {
            val at = date.atTime(h, m).atZone(zone).toInstant()
            return if (at.isAfter(clock.instant())) emptyList() else ids.map { id -> byId.getValue(id).let { DiaryItem("x$who$h$id", it.name, 1.0, it.unit, it.carbsPerUnit, true, at) } }
        }
        val lunch = listOf("f2", "f17", "f5", "f6", "f3")[(who + date.dayOfYear) % 5]
        return DiaryDay(
            date, mapOf(MealSlot.Breakfast to meal(8, 30, "f9", "f11"), MealSlot.Lunch to meal(13, 0, "f7", lunch), MealSlot.Snack to meal(16, 30, "f14"), MealSlot.Dinner to meal(20, 0, "f8", "f20", "f19")),
            emptyList(), emptyList(),
        )
    }

    fun agenda(date: LocalDate): List<AgendaEntry> {
        val p = patients
        return visits.filter { it.pro == 0 && it.at.atZone(zone).toLocalDate() == date }.sortedBy { it.at }.map {
            AgendaEntry(it.id, date, it.at.atZone(zone).toLocalTime(), p[it.patient], it.reason?.let { r -> tr(r.first, r.second) }.orEmpty(), done = clock.instant().isAfter(it.at.plusSeconds(2400)))
        }
    }

    fun patientThread(id: String) = "p_$id"

    /** The conversations with patients: the two of the example, and whoever was written to since. */
    fun patientThreads(): List<Thread> = listOf(PEOPLE[3], PEOPLE[0]).let { two -> two + PEOPLE.filter { it !in two && patientThread(it) in sent } }.map { thread(patientThread(it)) }

    /** The doctor moves or cancels an appointment: the patient reads it in the conversation. */
    fun moveFor(id: String, date: LocalDate, time: LocalTime): Boolean {
        val v = visits.firstOrNull { it.id == id } ?: return false
        move(id, date.atTime(time).atZone(zone).toInstant())
        send(patientThread(PEOPLE[v.patient]), tr("A sua consulta passou para ${shortDate(date)}, às ${"%02d:%02d".format(time.hour, time.minute)}.", "Your appointment is now on ${shortDate(date)}, at ${"%02d:%02d".format(time.hour, time.minute)}."), null)
        return true
    }

    fun cancelFor(id: String, message: String): Boolean {
        val v = visits.firstOrNull { it.id == id } ?: return false
        cancel(id)
        if (message.isNotBlank()) send(patientThread(PEOPLE[v.patient]), message, null)
        return true
    }

    companion object {
        /**
         * How the days of an example person look: [base] at rest, how much meals raise it ([rise]), the days
         * ([lows]) with a low in the afternoon and how deep it is ([dip]), and days without half of the data ([gap]).
         */
        private class Curve(val base: Double, val rise: (Int) -> Double, val dip: Double = 8.0, val gap: (Int) -> Boolean = { false }, val lows: (Int) -> Boolean = { false })
        private val CURVES = listOf(
            // Manuel, after physical work: 2 lows this week, 3 the week before; yesterday's is told in [TOLD].
            Curve(106.0, { if (it < 7) 2.6 else if (it < 14) 3.2 else 2.9 }, 50.0) { it in setOf(5, 8, 10, 12) || (it > 14 && it % 7 in setOf(1, 4, 5)) },
            Curve(122.0, { 2.5 }, 66.0) { it == 6 || it > 14 && it % 11 == 0 },
            Curve(108.0, { 2.2 }),
            Curve(104.0, { 3.9 }, 60.0, gap = { it > 0 && it % 2 == 1 }) { it > 0 && it !in setOf(3, 9) },
            Curve(134.0, { 2.2 }, 78.0) { it in setOf(2, 7, 11) || it > 14 && it % 6 == 0 },
            Curve(104.0, { 2.1 }),
        )
        /** The ids of the example people: the first two are also who the caregiver follows. */
        private val PEOPLE = listOf("manuel", "maria", "joana", "rui", "fernando", "sofia")
        private const val UNCLE = "jorge"
        /** A report made in the example, by its days. */
        private const val MADE = "made:"
        private const val CODE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val NOWS = listOf(Now(112, 1), Now(124, 3), Now(131, 1), Now(74, 40), Now(186, 5), Now(104, 1))
        /** The conversations with each of [pros]. */
        private val THREADS = listOf("dr", "tiago", "carla")
        /** What the alerts tell, by days ago: minute of the day and value. */
        private val TOLD = mapOf(
            0 to listOf(490 to 124, 545 to 162, 570 to 148, 610 to 104, 625 to 90, 635 to 91, 645 to 96, 690 to 114),
            1 to listOf(960 to 116, 980 to 88, 990 to 76, 1000 to 68, 1010 to 69, 1020 to 73, 1040 to 90, 1065 to 108),
            2 to listOf(0 to 162, 60 to 126, 120 to 113),
            3 to listOf(1230 to 160, 1265 to 180, 1325 to 212, 1370 to 198, 1415 to 181, 1420 to 178, 1435 to 166),
        )
        private val PLATE = "prato" to "plate"
        private val BOWL = "taça" to "bowl"
        private val UNIT = "unidade" to "portion"
        private val SLICE = "fatia" to "slice"
        private val CUP = "copo" to "cup"
        private const val WORKSHOP = "Trabalho na oficina"
        private const val SITE = "Trabalho físico"
        /** The names of the activity screen and of the example, in both languages. */
        private val ACTIVITY_NAMES = listOf(
            WORKSHOP to "Workshop job", SITE to "Physical work", "Caminhar" to "Walking", "Correr" to "Running", "Bicicleta" to "Cycling",
            "Ginásio" to "Gym", "Jardim" to "Gardening", "Outra" to "Other",
        )
        /** The prototype's seeded random numbers (mulberry32), so the charts look the same. */
        internal fun rng(seed0: Int): () -> Double {
            var seed = seed0
            return {
                seed += 0x6D2B79F5
                var t = (seed xor (seed ushr 15)) * (1 or seed)
                t = (t + ((t xor (t ushr 7)) * (61 or t))) xor t
                ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL) / 4294967296.0
            }
        }

        /** The prototype's glucose curve: meals as a sine, noise, and an optional end value. */
        fun series(n: Int, seed: Int, base: Int, amp: Int, endVal: Int? = null): List<Int> {
            val r = rng(seed)
            val out = IntArray(n)
            var v = base.toDouble()
            for (i in 0 until n) {
                val meal = sin(i.toDouble() / n * PI * 6 + seed) * amp
                v += (base + meal - v) * 0.25 + (r() - .5) * 10
                out[i] = max(58, min(235, Math.round(v).toInt()))
            }
            if (endVal != null) {
                val k = min(8, n)
                for (j in 0 until k) {
                    val i = n - k + j
                    out[i] = Math.round(out[i] + (endVal - out[i]) * ((j + 1).toDouble() / k)).toInt()
                }
            }
            return out.toList()
        }
    }
}

/** The repositories over [DemoData]. A short delay makes loading states visible, like a real phone. */
fun demoRepositories(data: DemoData = DemoData()): Repositories {
    val ok = { Unit }
    return Repositories(
        account = object : AccountRepository {
            override suspend fun signInWithGoogle(idToken: String) = Result.success(data.user)
            override suspend fun signInWithMicrosoft(idToken: String) = Result.success(data.user)
            override suspend fun me() = Result.success(data.user)
            override suspend fun patient() = Result.success<Patient?>(data.patient)
            override suspend fun completeOnboarding(patient: NewPatient) = Result.success(data.patient)
            override suspend fun updateThresholds(thresholds: Thresholds): Result<Patient> {
                data.thresholds = thresholds
                return Result.success(data.patient)
            }
            override suspend fun updateProfile(user: com.voltikhealth.app.domain.User, patient: Patient?, edit: com.voltikhealth.app.domain.ProfileEdit): Result<Pair<com.voltikhealth.app.domain.User, Patient?>> {
                // The caregiver and the professional of the example are not in DemoData.
                if (edit.patient == null) return Result.success(user.copy(fullName = edit.fullName, phone = edit.phone) to patient)
                data.edit(edit)
                return Result.success(data.user to data.patient)
            }
            override suspend fun acceptInvite(code: String): Result<JoinedPatient> =
                data.join(code)?.let { Result.success(it) } ?: Result.failure(AppError.Rejected(404, "invite_not_found"))
            override suspend fun acceptTerms() = Result.success(ok())
            override suspend fun deleteAccount() = Result.success(ok())
        },
        glucose = object : GlucoseRepository {
            override suspend fun latest() = Result.success<GlucoseReading?>(data.latest())
            override suspend fun range(from: Instant, to: Instant) = Result.success(data.range(from, to))
            override suspend fun prediction() = Result.success<Prediction?>(data.prediction)
            override suspend fun series(period: Period, from: LocalDate, to: LocalDate) = Result.success(data.series(from, to))
            override suspend fun stats(period: Period, from: LocalDate, to: LocalDate) =
                Result.success(data.stats(from, to)?.let { s -> s.copy(lowEpisodes = s.lowEpisodes + data.loggedLows(from, to)) })
            override suspend fun addManual(valueMgDl: Int, measuredAt: Instant, idempotencyKey: String) = Result.success(data.addManual(valueMgDl, measuredAt))
            override suspend fun deleteManual(id: Long) = Result.success(data.deleteManual(id))
            override suspend fun dayParts(from: LocalDate, to: LocalDate, thresholds: Thresholds) = Result.success(
                dayPartsOf(data.range(data.start(from), data.start(to.plusDays(1))).filter { it.source == ReadingSource.Sensor }, thresholds, data.zone),
            )
        },
        alerts = object : AlertRepository {
            override suspend fun pending() = Result.success(data.pendingAlerts())
            override suspend fun since(from: Instant) = Result.success(emptyList<Alert>())
            override suspend fun acknowledge(id: String): Result<Alert> {
                return data.acknowledgePredictedLow()?.let { Result.success(it) } ?: Result.failure(AppError.NotFound)
            }
            override suspend fun recent() = Result.success(data.recentAlerts())
        },
        meters = object : MeterRepository {
            override val status = data.meterStatus
            override fun readiness(toSearch: Boolean) = MeterReadiness.Ready
            override fun search() = kotlinx.coroutines.flow.flow {
                kotlinx.coroutines.delay(1_500)
                emit(listOf(data.foundMeter()))
            }
            override suspend fun read(address: String, fromNow: Boolean): Result<MeterReadResult> {
                data.meterStatus.value = data.meterStatus.value.copy(activity = MeterActivity.Reading(address))
                // Like the real one, it goes on when the person leaves the screen.
                return kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    kotlinx.coroutines.delay(1_200)
                    Result.success(data.readMeter(address, fromNow))
                }
            }
        },
        devices = object : DeviceRepository {
            override suspend fun devices() = Result.success(data.devices)
            override suspend fun remove(device: Device) = Result.success(data.remove(device))
            override suspend fun latestHeartRate() = Result.success(data.heartRate)
            override suspend fun sharing() = Result.success(
                WatchSharing(HealthSupport.Available, data.shared.toList(), lastSyncAt = data.lastSync, removedWatch = "w1" in data.removedDevices),
            )
            override suspend fun setShared(kinds: Set<ShareKind>, on: Boolean): Result<Unit> {
                data.shared.replaceAll { if (it.kind in kinds) it.copy(on = on) else it }
                return Result.success(ok())
            }
            override suspend fun reconnectWatches(): Result<Unit> {
                data.removedDevices -= "w1"
                return Result.success(ok())
            }
            override suspend fun syncNow() = Result.success(data.sync())
            // The example data has no account anywhere. The screen says so.
            override suspend fun startDexcom(replace: Boolean) = Result.failure<String>(AppError.NotFound)
            override suspend fun finishDexcom(answer: DexcomAnswer) = Result.failure<Device>(AppError.NotFound)
            override val sharingChanges = emptyFlow<Unit>()
        },
        diary = object : DiaryRepository {
            override suspend fun day(date: LocalDate) = Result.success(data.diaryDay(date))
            override suspend fun foods(query: String) = Result.success(
                data.foods.filter { matches(it.name, query) },
            )
            override suspend fun addFood(date: LocalDate, slot: MealSlot, food: Food, quantity: Double, eaten: Boolean, idempotencyKey: String, at: Instant?) =
                Result.success(data.addFood(date, slot, food, quantity, eaten, at))
            override suspend fun recentFoods() = Result.success(data.recentFoods())
            override suspend fun updateFood(date: LocalDate, item: DiaryItem, quantity: Double, at: Instant?) = Result.success(data.updateFood(date, item.id, quantity, at))
            override suspend fun deleteFood(date: LocalDate, item: DiaryItem) = Result.success(data.deleteFood(date, item.id))
            override suspend fun updateInsulin(dose: InsulinDose) = Result.success(data.updateInsulin(dose))
            override suspend fun deleteInsulin(id: String) = Result.success(data.deleteInsulin(id))
            override suspend fun updateActivity(activity: ActivityEntry) = Result.success(data.updateActivity(activity))
            override suspend fun deleteActivity(id: String) = Result.success(data.deleteActivity(id))
            override suspend fun markEaten(date: LocalDate, itemId: String, at: Instant?) = Result.success(data.markEaten(date, itemId))
            override suspend fun addInsulin(at: Instant, units: Double, kind: InsulinKind, idempotencyKey: String) =
                Result.success(data.addInsulin(at, units, kind))
            override suspend fun addActivity(name: String, startedAt: Instant, minutes: Int, intensity: Intensity, idempotencyKey: String) =
                Result.success(data.addActivity(name, startedAt, minutes, intensity))
        },
        reports = object : ReportRepository {
            override suspend fun reports() = Result.success(data.reports)
            override suspend fun report(id: String) = data.reports.firstOrNull { it.id == id }?.let { Result.success(it) }
                ?: Result.failure(AppError.NotFound)
            override suspend fun share(report: Report, to: Professional): Result<String> {
                val id = data.threadOf(to)
                data.send(id, tr("Envio o relatório.", "Here is the report."), report.title)
                return Result.success(id)
            }
            override suspend fun pdfLink(id: String) = Result.success<String?>(null)
            override suspend fun explain(id: String) = report(id)
            override suspend fun reportsOf(patientId: String) = Result.success(if (data.indexOf(patientId) == 0) data.reports else emptyList())
            override suspend fun reportOf(patientId: String, id: String): Result<Report> = data.reportOf(patientId, id)?.let { Result.success(it) } ?: gone()
            override suspend fun createFor(patientId: String, from: LocalDate, to: LocalDate): Result<Report> =
                data.patientReport(data.indexOf(patientId), from, to)?.let { Result.success(it) } ?: Result.failure(AppError.Rejected(409, "no_readings"))
        },
        care = object : CareRepository {
            override suspend fun professionals() = Result.success(data.pros)
            override suspend fun upcoming() = Result.success(data.upcoming)
            override suspend fun past() = Result.success(data.past)
            override suspend fun book(professional: Professional, at: Instant, reason: String?) = Result.success(data.book(professional, at, reason))
            override suspend fun threads() = Result.success(data.pros.map { data.thread(data.threadOf(it)) })
            override suspend fun thread(id: String, known: Thread?) = Result.success(data.thread(id))
            override suspend fun send(threadId: String, text: String, attachment: Report?) = Result.success(data.send(threadId, text, attachment?.title).let { })
            override suspend fun slots(professional: Professional, date: LocalDate) = Result.success(data.slots(professional, date))
            override suspend fun reschedule(id: String, at: Instant): Result<Moved> = data.move(id, at)?.let { Result.success(Moved(it)) } ?: gone()
            override suspend fun cancel(id: String): Result<Unit> = if (data.cancel(id)) Result.success(ok()) else gone()
            override suspend fun threadWith(professional: Professional) = Result.success(data.threadOf(professional))
        },
        iris = object : IrisRepository {
            override suspend fun greeting() = Result.success(data.irisGreeting)
            override suspend fun insight() = Result.success<String?>(data.irisInsight)
            override suspend fun ask(question: String): Result<IrisAnswer> {
                kotlinx.coroutines.delay(900)
                return Result.success(IrisAnswer(null, data.irisReply(question)))
            }
            override suspend fun rate(id: String, rating: IrisRating) = Result.success(ok())
            override suspend fun setConsent(on: Boolean) = Result.success(ok())
        },
        circle = object : CircleRepository {
            override suspend fun personalData() = Result.success(data.personal)
            override suspend fun emergencyContacts() = Result.success(data.contacts())
            override suspend fun addContact(contact: EmergencyContact) = Result.success(data.addContact(contact))
            override suspend fun updateContact(before: EmergencyContact, after: EmergencyContact) = Result.success(after.also(data::updateContact))
            override suspend fun removeContact(id: String) = Result.success(data.removeContact(id).let { })
            override suspend fun orderContacts(ids: List<String>) = Result.success(data.orderContacts(ids).let { data.contacts() })
            override suspend fun team() = Result.success(data.team())
            override suspend fun setPermission(caregiverId: String, permission: CarePermission) = Result.success(data.setPermission(caregiverId, permission))
            override suspend fun revokeCaregiver(caregiverId: String, reason: String?) = Result.success(data.revokeCaregiver(caregiverId).let { })
            override suspend fun endFollowUp(clinicianId: String) = Result.success(data.endFollowUp())
            override suspend fun invites() = Result.success(data.invites())
            override suspend fun invite(kind: InviteKind, permission: CarePermission?, relation: String) = Result.success(data.invite(kind, permission, relation))
            override suspend fun cancelInvite(id: String) = Result.success(data.cancelInvite(id).let { })
            override suspend fun subscription() = Result.success(data.subscription)
            override suspend fun redeemCompanyCode(code: String): Result<Subscription> = Result.failure(AppError.Rejected(409, "already_licensed"))
        },
        caregiver = object : CaregiverRepository {
            override suspend fun followed() = Result.success(data.followed)
            override suspend fun day(personId: String): Result<FollowedDay> = data.followedDay(personId)?.let { Result.success(it) } ?: Result.failure(AppError.NoAccess)
            override suspend fun alerts() = Result.success(data.everyAlert())
            override suspend fun pendingOf(personId: String) = Result.success(data.pendingOf(personId))
            override suspend fun leave(person: FollowedPerson) = Result.success(data.leave(person.id))
            override suspend fun threads() = Result.success(listOf(data.thread("avo"), data.thread("pai"), data.thread("eqavo")))
        },
        professional = object : ProfessionalRepository {
            override suspend fun patients() = Result.success(data.patients)
            override suspend fun file(patientId: String, from: LocalDate, to: LocalDate) = Result.success(data.file(data.indexOf(patientId), from, to))
            override suspend fun lastDay(patientId: String) = Result.success(data.lastDay(data.indexOf(patientId)))
            override suspend fun diary(patientId: String, date: LocalDate) = Result.success(data.patientDiary(data.indexOf(patientId), date))
            override suspend fun alerts(patientId: String) = Result.success(data.patientAlerts(data.indexOf(patientId)))
            override suspend fun agenda(date: LocalDate) = Result.success(data.agenda(date))
            override suspend fun reschedule(id: String, date: LocalDate, time: LocalTime): Result<Unit> = if (data.moveFor(id, date, time)) Result.success(ok()) else gone()
            override suspend fun cancel(id: String, message: String): Result<Unit> = if (data.cancelFor(id, message)) Result.success(ok()) else gone()
            override suspend fun slots(date: LocalDate) = Result.success(data.slots(0, date))
            override suspend fun availability() = Result.success(data.availability)
            override suspend fun setAvailability(availability: Availability): Result<Unit> { data.availability = availability; return Result.success(ok()) }
            override suspend fun threads() = Result.success(data.patientThreads())
            override suspend fun threadFor(patientId: String) = Result.success(data.patientThread(patientId))
        },
        push = object : PushRepository {
            override suspend fun register(fcmToken: String) = Result.success("demo")
            override suspend fun unregister(id: String) = Result.success(ok())
        },
    )
}

/** Every word of [query] starts a word of [name], without minding accents or the plural. */
internal fun matches(name: String, query: String): Boolean {
    fun words(s: String) = forSearch(s).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    val own = words(name)
    return words(query).all { q -> own.any { it.startsWith(if (q.length > 3) q.removeSuffix("s") else q) } }
}

/** Something that is not in the example any more. */
private fun <T> gone(): Result<T> = Result.failure(AppError.NotFound)
