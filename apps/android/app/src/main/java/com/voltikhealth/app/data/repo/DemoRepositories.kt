package com.voltikhealth.app.data.repo

import com.voltikhealth.app.domain.AccountRow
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
import com.voltikhealth.app.domain.CodeState
import com.voltikhealth.app.domain.CompanyCode
import com.voltikhealth.app.domain.CompanyPanel
import com.voltikhealth.app.domain.Device
import com.voltikhealth.app.domain.DeviceKind
import com.voltikhealth.app.domain.DeviceStatus
import com.voltikhealth.app.domain.DiabetesType
import com.voltikhealth.app.domain.DiaryDay
import com.voltikhealth.app.domain.DiaryItem
import com.voltikhealth.app.domain.EmergencyContact
import com.voltikhealth.app.domain.Food
import com.voltikhealth.app.domain.FollowedPerson
import com.voltikhealth.app.domain.GlucoseReading
import com.voltikhealth.app.domain.GlucoseStatus
import com.voltikhealth.app.domain.InsulinDose
import com.voltikhealth.app.domain.InsulinKind
import com.voltikhealth.app.domain.Intensity
import com.voltikhealth.app.domain.InviteCode
import com.voltikhealth.app.domain.MealSlot
import com.voltikhealth.app.domain.NewPatient
import com.voltikhealth.app.domain.Organisation
import com.voltikhealth.app.domain.Patient
import com.voltikhealth.app.domain.PatientSummary
import com.voltikhealth.app.domain.Period
import com.voltikhealth.app.domain.PeriodStats
import com.voltikhealth.app.domain.PersonalData
import com.voltikhealth.app.domain.Prediction
import com.voltikhealth.app.domain.Professional
import com.voltikhealth.app.domain.ProfileType
import com.voltikhealth.app.domain.ReadingSource
import com.voltikhealth.app.domain.Report
import com.voltikhealth.app.domain.ShareToggle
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
import kotlin.random.Random

/**
 * The example data of the Android prototype (voltik-mobile-app.netlify.app), for the
 * staging app: Manuel Sousa (58, metalworker, type 1), his diary, reports, doctors and
 * Iris, plus the people of the other profiles. Everything lives in memory and starts
 * fresh on each demo session; nothing is sent anywhere. Not in the production app.
 */
class DemoData(private val clock: Clock = Clock.systemDefaultZone()) {
    private val zone: ZoneId = clock.zone
    val today: LocalDate get() = LocalDate.now(clock)
    private fun day(offset: Long): LocalDate = today.plusDays(offset)
    private fun at(offset: Long, h: Int, m: Int): Instant = day(offset).atTime(h, m).atZone(zone).toInstant()

    // ---------- people ----------

    val user = User("demo", "Manuel Sousa", "manuel.s@exemplo.pt", null, setOf(ProfileType.Patient))
    var thresholds = Thresholds()
    val patient: Patient get() = Patient(
        birthDate = today.minusYears(58).minusDays(40),
        diabetesType = DiabetesType.Type1,
        therapy = Therapy.MultipleDailyInjections,
        occupation = "Serralheiro",
        thresholds = thresholds,
    )

    val pros = listOf(
        Professional("Dra. Ana Ribeiro", "Endocrinologia"),
        Professional("Dr. Tiago Moura", "Medicina Geral e Familiar"),
        Professional("Enf.ª Carla Lopes", "Enfermagem — Diabetes"),
    )
    /** The next teleconsultation: in 13 days, 10:30. */
    val nextVisit: Instant get() = at(13, 10, 30)
    private val nextDay: Int get() = day(13).dayOfMonth

    // ---------- glucose ----------

    /** The last 3 hours, every 5 minutes, ending at 112 mg/dL (the prototype's G3H). */
    private val last3h: List<Int> by lazy {
        series(36, 7, 124, 14, 112).toMutableList().also { s ->
            listOf(125, 122, 120, 117, 115, 112).forEachIndexed { i, v -> s[s.size - 6 + i] = v }
        }
    }

    fun latest(): GlucoseReading = GlucoseReading(36, clock.instant().minusSeconds(60), 112, Trend.FallingSlow, ReadingSource.Sensor)

    fun range(from: Instant, to: Instant): List<GlucoseReading> {
        val end = clock.instant().minusSeconds(60)
        return last3h.mapIndexed { i, v ->
            GlucoseReading(i.toLong() + 1, end.minus(Duration.ofMinutes(5L * (last3h.size - 1 - i))), v, Trend.Stable, ReadingSource.Sensor)
        }.filter { !it.measuredAt.isBefore(from) && it.measuredAt.isBefore(to) }
    }

    val prediction = Prediction(98, 30, listOf(108, 104, 101, 99, 98, 98))

    fun series(period: Period): List<Int> = when (period) {
        Period.Day -> series(96, 11, 128, 34, 112)
        Period.Week -> series(168, 23, 132, 38, 118)
        Period.Month -> series(180, 41, 134, 40, 120)
        Period.Custom -> series(150, 57, 130, 36, 118)
    }

    fun stats(period: Period): PeriodStats = when (period) {
        Period.Day -> PeriodStats(84, 126, 0, 1)
        Period.Week -> PeriodStats(79, 131, 2, 4)
        Period.Month -> PeriodStats(76, 134, 5, 11)
        Period.Custom -> PeriodStats(78, 132, 3, 8)
    }

    // ---------- diary ----------

    val foods = listOf(
        Food("f1", "Arroz de pato", "prato", 65.0), Food("f2", "Bacalhau à Brás", "prato", 38.0),
        Food("f3", "Bacalhau com natas", "prato", 42.0), Food("f4", "Francesinha", "prato", 70.0),
        Food("f5", "Cozido à portuguesa", "prato", 48.0), Food("f6", "Bitoque com batata frita", "prato", 62.0),
        Food("f7", "Sopa de legumes", "taça", 14.0), Food("f8", "Caldo verde", "taça", 16.0),
        Food("f9", "Pão", "unidade", 28.0), Food("f10", "Pão com fiambre", "unidade", 30.0),
        Food("f11", "Café com leite", "copo", 12.0), Food("f12", "Maçã", "unidade", 15.0),
        Food("f13", "Banana", "unidade", 25.0), Food("f14", "Iogurte natural", "unidade", 7.0),
        Food("f15", "Pastel de nata", "unidade", 24.0), Food("f16", "Sumo de laranja", "copo", 22.0),
        Food("f17", "Massa à bolonhesa", "prato", 72.0), Food("f18", "Salada mista", "prato", 8.0),
    )

    private var nextId = 1
    private fun item(name: String, eaten: Boolean, q: Double = 1.0): DiaryItem {
        val f = foods.first { it.name == name }
        return DiaryItem("d${nextId++}", f.name, q, f.unit, f.carbsPerUnit * q, eaten)
    }

    private val diary = mutableMapOf<LocalDate, DiaryDay>()

    init {
        val d0 = day(0)
        diary[d0] = DiaryDay(
            d0,
            mapOf(
                MealSlot.Breakfast to listOf(item("Pão com fiambre", true), item("Café com leite", true)),
                MealSlot.Lunch to listOf(item("Sopa de legumes", true), item("Arroz de pato", true)),
                MealSlot.Snack to listOf(item("Maçã", false)),
                MealSlot.Dinner to listOf(item("Caldo verde", false), item("Bacalhau à Brás", false)),
            ),
            listOf(InsulinDose("i1", at(0, 7, 40), 6.0, InsulinKind.Rapid), InsulinDose("i2", at(0, 12, 50), 8.0, InsulinKind.Rapid)),
            listOf(ActivityEntry("a1", "Trabalho em oficina", at(0, 8, 0), 270, Intensity.Moderate, "08:00–12:30")),
        )
        val d1 = day(1)
        diary[d1] = DiaryDay(
            d1,
            mapOf(
                MealSlot.Breakfast to listOf(item("Pão", false), item("Café com leite", false)),
                MealSlot.Lunch to listOf(item("Cozido à portuguesa", false)),
                MealSlot.Dinner to listOf(item("Sopa de legumes", false)),
            ),
            emptyList(), emptyList(),
        )
        val dm1 = day(-1)
        diary[dm1] = DiaryDay(
            dm1,
            mapOf(
                MealSlot.Breakfast to listOf(item("Pão com fiambre", true)),
                MealSlot.Lunch to listOf(item("Bitoque com batata frita", true)),
                MealSlot.Snack to listOf(item("Iogurte natural", true)),
                MealSlot.Dinner to listOf(item("Bacalhau com natas", true)),
                MealSlot.Other to listOf(item("Pastel de nata", true)),
            ),
            listOf(
                InsulinDose("i3", at(-1, 7, 30), 6.0, InsulinKind.Rapid),
                InsulinDose("i4", at(-1, 13, 0), 9.0, InsulinKind.Rapid),
                InsulinDose("i5", at(-1, 20, 10), 7.0, InsulinKind.Rapid),
            ),
            listOf(ActivityEntry("a2", "Trabalho em obra", at(-1, 8, 0), 420, Intensity.Vigorous, "08:00–17:00")),
        )
    }

    fun diaryDay(date: LocalDate): DiaryDay = diary[date] ?: DiaryDay.empty(date)

    fun addFood(date: LocalDate, slot: MealSlot, food: Food, quantity: Double, eaten: Boolean) {
        val d = diaryDay(date)
        val it = DiaryItem("d${nextId++}", food.name, quantity, food.unit, food.carbsPerUnit * quantity, eaten)
        diary[date] = d.copy(meals = d.meals + (slot to (d.meals[slot].orEmpty() + it)))
    }

    fun markEaten(date: LocalDate, itemId: String) {
        val d = diaryDay(date)
        diary[date] = d.copy(meals = d.meals.mapValues { (_, items) -> items.map { if (it.id == itemId) it.copy(eaten = true) else it } })
    }

    fun addInsulin(at: Instant, units: Double, kind: InsulinKind) {
        val date = at.atZone(zone).toLocalDate()
        val d = diaryDay(date)
        diary[date] = d.copy(insulin = d.insulin + InsulinDose("i${nextId++}", at, units, kind))
    }

    fun addActivity(name: String, startedAt: Instant, minutes: Int, intensity: Intensity) {
        val date = startedAt.atZone(zone).toLocalDate()
        val d = diaryDay(date)
        diary[date] = d.copy(activities = d.activities + ActivityEntry("a${nextId++}", name, startedAt, minutes, intensity))
    }

    // ---------- alerts ----------

    private fun shortDate(d: LocalDate) = "${d.dayOfMonth} ${MON[d.monthValue - 1]}"

    fun recentAlerts(): List<AlertItem> = listOf(
        AlertItem("Hoje, 10:12", "Risco de descida previsto", "Comeu 15 g de hidratos. Valor estabilizou em 96 mg/dL.", AlertLevel.Warn),
        AlertItem("Ontem, 16:40", "Valor baixo", "68 mg/dL durante trabalho intenso. Recuperado em 20 min.", AlertLevel.Risk),
        AlertItem("${shortDate(day(-3))}, 22:05", "Valor alto", "212 mg/dL depois do jantar.", AlertLevel.Warn),
        AlertItem("${shortDate(day(-4))}, 11:30", "Sem ligação ao sensor", "8 min sem leituras. Ligação retomada.", AlertLevel.Plain),
    )

    /** The predicted-low alert that arrives shortly after entering as the patient. */
    var predictedLow: Alert? = Alert(
        id = "demo-alert",
        type = "predicted_low",
        severity = AlertSeverity.Warning,
        title = "Risco de hipoglicemia em cerca de 25 minutos",
        message = "Com o ritmo de trabalho atual, a glicemia vai descer.",
        suggestedAction = "Faça uma pausa e coma 15 g de hidratos, por exemplo uma maçã ou um pacote de bolachas.",
        triggeredAt = clock.instant(),
        pending = true,
    )

    // ---------- reports ----------

    private fun weekRange(k: Long): String {
        val end = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(1 + 7 * k)
        val start = end.minusDays(6)
        return if (start.month == end.month) "Semana de ${start.dayOfMonth} a ${shortDate(end)}" else "Semana de ${shortDate(start)} a ${shortDate(end)}"
    }

    val reports: List<Report> get() {
        val prev = today.withDayOfMonth(1).minusMonths(1)
        return listOf(
            report("r1", weekRange(0), PeriodStats(79, 131, 2, 4), "Nos dias de obra, a glicemia desceu em média 38 mg/dL durante a tarde."),
            report("r2", weekRange(1), PeriodStats(74, 138, 3, 6), "O esforço físico da manhã explica 2 dos 3 episódios baixos."),
            report("r3", "Mês de ${MONL[prev.monthValue - 1]}", PeriodStats(72, 140, 9, 19), "Menos episódios baixos a partir da 3.ª semana, depois de ajustar o lanche da manhã."),
        )
    }

    private fun report(id: String, title: String, s: PeriodStats, finding: String) = Report(
        id, title, s,
        simple = listOf(
            "Esta semana esteve **${s.timeInRangePct}% do tempo** dentro do seu intervalo. É um bom resultado.",
            finding,
            "Teve ${s.lowEpisodes} momentos com valores baixos, todos durante esforço físico. A minha sugestão: um lanche pequeno às 16h nos dias de obra.",
            "Se tiver dúvidas, fale com a Dra. Ana Ribeiro na consulta de dia $nextDay.",
        ),
        technical = listOf(
            "TIR 70–180 mg/dL: ${s.timeInRangePct}% (TBR <70: 3%; TAR >180: ${100 - s.timeInRangePct - 3}%). Glicemia média ${s.meanMgDl} mg/dL; GMI estimado 6,4%.",
            "${s.lowEpisodes} episódios de hipoglicemia de nível 1, concentrados entre as 15h e as 18h, com correlação forte com atividade física moderada a intensa (dados do wearable).",
            finding,
            "Sugestão para revisão clínica: ajuste do aporte de hidratos pré-esforço ou da dose prandial de almoço nos dias de trabalho físico.",
        ),
    )

    // ---------- doctor and messages ----------

    val upcoming = mutableListOf(
        Appointment("a1", pros[0], at(13, 10, 30)),
        Appointment("a2", pros[2], at(27, 15, 0)),
    )
    val past = listOf(
        Appointment("p1", pros[0], at(-77, 11, 0)),
        Appointment("p2", pros[1], at(-146, 9, 30)),
    )

    private val drChat = listOf(
        ChatMessage(false, "Bom dia, Manuel. Vi o relatório da última semana. Os valores da tarde nos dias de obra estão a descer bastante."),
        ChatMessage(true, "Bom dia, doutora. Sim, nos dias de obra sinto mais cansaço ao fim da tarde."),
        ChatMessage(false, "Vamos ajustar o lanche das 16h nesses dias. Falamos na consulta de dia $nextDay."),
    )

    val threads = linkedMapOf(
        "dr" to Thread("dr", "Dra. Ana Ribeiro", "AR", "Endocrinologia", drChat),
        "carla" to Thread("carla", "Enf.ª Carla Lopes", "CL", "Enfermagem — Diabetes", listOf(
            ChatMessage(false, "Olá Manuel, recebi o registo do sensor novo. Está tudo a funcionar?"),
            ChatMessage(true, "Sim, está tudo a ligar bem."),
        )),
        "avo" to Thread("avo", "Avó Maria", "MF", "Familiar acompanhada", listOf(
            ChatMessage(true, "Avó, vi que ao almoço ficou tudo bem. Já lanchou?"),
            ChatMessage(false, "Já sim, filha. Comi a torrada e o chá."),
        )),
        "eqavo" to Thread("eqavo", "Enf.ª Carla Lopes", "CL", "Equipa da Avó Maria", listOf(
            ChatMessage(false, "Olá Inês. Vou ligar à sua avó na sexta para rever os valores da noite."),
        )),
        "p_manuel" to Thread("p_manuel", "Manuel Sousa", "MS", "Paciente", drChat.map { it.copy(fromMe = !it.fromMe) }),
        "p_rui" to Thread("p_rui", "Rui Carvalho", "RC", "Paciente", listOf(
            ChatMessage(false, "Doutora, o sensor desligou-se duas vezes esta semana."),
        )),
    )

    fun send(id: String, text: String, attachment: String?): Thread {
        val t = threads.getValue(id)
        return t.copy(messages = t.messages + ChatMessage(true, text, attachment)).also { threads[id] = it }
    }

    // ---------- Iris ----------

    val irisGreeting = "Olá Manuel, sou a Iris. Esta semana esteve **79% do tempo** dentro do seu intervalo. Os valores descem ao fim da tarde nos dias de obra. Em que posso ajudar?"
    val irisInsight = "Nos dias de obra, a sua glicemia desce ao fim da tarde. Leve um lanche para as 16h e eu aviso-o antes de ser preciso."

    fun irisReply(q: String): String {
        val next = day(13)
        val replies = listOf(
            Regex("lanch|comer|hidrat", RegexOption.IGNORE_CASE) to "Para a tarde de obra, um lanche com cerca de 15 a 20 g de hidratos às 16h costuma chegar. Por exemplo, uma maçã ou uma banana pequena. Quer que o registe como planeado?",
            Regex("semana|resumo|correu", RegexOption.IGNORE_CASE) to "Esta semana esteve 79% do tempo dentro do intervalo. Os valores baixos aconteceram todos ao fim da tarde, em dias de obra. Fora isso, correu bem.",
            Regex("baix|hipo", RegexOption.IGNORE_CASE) to "O último valor baixo foi ontem às 16:40, com 68 mg/dL, durante trabalho intenso. Recuperou em 20 minutos. Hoje estou atenta a esse horário.",
            Regex("médic|medic|consulta|doutora", RegexOption.IGNORE_CASE) to "A próxima consulta é a ${next.dayOfMonth} de ${MONL[next.monthValue - 1]} às 10:30, por teleconsulta com a Dra. Ana Ribeiro. Posso enviar-lhe o relatório da semana antes disso.",
            Regex("insulin|dose", RegexOption.IGNORE_CASE) to "Não posso sugerir doses de insulina. Essa decisão é sempre da sua médica. Posso preparar um resumo para lhe mostrar na consulta.",
        )
        return replies.firstOrNull { it.first.containsMatchIn(q) }?.second
            ?: "Posso ajudar com a sua glicemia, refeições, relatórios e consultas. Experimente perguntar como correu a semana."
    }

    // ---------- profile ----------

    val emergency = mutableListOf(
        EmergencyContact("Inês Sousa", "Filha", "+351 912 345 678"),
        EmergencyContact("Pedro Sousa", "Filho", "+351 913 222 111"),
    )
    val caregivers = mutableListOf(
        Caregiver("Inês Sousa", "Filha", CarePermission.Full),
        Caregiver("Pedro Sousa", "Filho", CarePermission.AlertsOnly),
    )
    val shared = mutableListOf(
        ShareToggle("heart_rate", "Ritmo cardíaco", true),
        ShareToggle("steps", "Passos", true),
        ShareToggle("effort", "Nível de esforço", true),
        ShareToggle("sleep", "Sono", false),
    )

    val devices: List<Device> get() = listOf(
        Device("s1", DeviceKind.CgmSensor, "Sensor de glicemia", DeviceStatus.Active, 82, clock.instant().minusSeconds(60), clock.instant().plus(Duration.ofDays(9))),
        Device("w1", DeviceKind.Smartwatch, "Relógio", DeviceStatus.Active, 64, clock.instant().minusSeconds(240), null),
    )

    val personal: PersonalData get() = PersonalData("Manuel Sousa", 58, "Serralheiro", DiabetesType.Type1, "Metalúrgica do Vale", "Google · manuel.s@exemplo.pt")

    // ---------- caregiver (Inês Sousa) ----------

    val followed: List<FollowedPerson> by lazy {
        listOf(
            FollowedPerson("Avó Maria", "Maria Fernandes", "MF", 124, GlucoseStatus.InRange, "há 3 min", CarePermission.AlertsAndValues, series(36, 5, 126, 12, 124)),
            FollowedPerson("Pai", "Manuel Sousa", "MS", 112, GlucoseStatus.InRange, "há 2 min", CarePermission.Full, series(36, 6, 126, 12, 112)),
        )
    }

    fun followedAlerts(p: FollowedPerson): List<AlertItem> = if (p.shortName == "Avó Maria") listOf(
        AlertItem("Hoje, 11:02", "Risco de descida previsto", "A avó comeu e o valor estabilizou em 102 mg/dL.", AlertLevel.Warn),
        AlertItem("Ontem, 07:15", "Sem rede", "Telemóvel sem internet durante 40 min. Leituras enviadas depois.", AlertLevel.Plain),
    ) else recentAlerts().take(2)

    // ---------- health professional (Dra. Ana Ribeiro) ----------

    val patients = listOf(
        PatientSummary(0, "Manuel Sousa", "MS", 58, "Tipo 1", 79, 2, "há 2 min", 112, GlucoseStatus.InRange),
        PatientSummary(1, "Maria Fernandes", "MF", 81, "Tipo 2 (insulina)", 71, 4, "há 3 min", 124, GlucoseStatus.InRange),
        PatientSummary(2, "Joana Pires", "JP", 24, "Tipo 1", 86, 0, "há 1 min", 131, GlucoseStatus.InRange),
        PatientSummary(3, "Rui Carvalho", "RC", 45, "Tipo 1", 62, 7, "há 40 min", 74, GlucoseStatus.High),
        PatientSummary(4, "Fernando Alves", "FA", 67, "Tipo 2 (insulina)", 68, 3, "há 5 min", 186, GlucoseStatus.High),
        PatientSummary(5, "Sofia Martins", "SM", 33, "Tipo 1", 91, 0, "há 1 min", 104, GlucoseStatus.InRange),
    )

    val agenda: List<AgendaEntry> get() = listOf(
        AgendaEntry(LocalTime.of(9, 0), patients[2]),
        AgendaEntry(LocalTime.of(10, 30), patients[0]),
        AgendaEntry(LocalTime.of(11, 30), patients[3]),
        AgendaEntry(LocalTime.of(15, 0), patients[1]),
    )

    // ---------- company manager (Luís Teixeira) ----------

    val codes = mutableListOf(
        CompanyCode("MVALE-7Q4K", CodeState.Used, "Trabalhador #014", "31 dez 2026"),
        CompanyCode("MVALE-2HX9", CodeState.Used, "Trabalhador #015", "31 dez 2026"),
        CompanyCode("MVALE-P8N3", CodeState.Unused, null, "31 mar 2027"),
        CompanyCode("MVALE-Z5TR", CodeState.Unused, null, "31 mar 2027"),
        CompanyCode("MVALE-K1D7", CodeState.Expired, null, "31 ago 2026"),
    )

    fun panel() = CompanyPanel(
        company = "Metalúrgica do Vale", seatsUsed = 31, seats = 40,
        unusedCodes = codes.count { it.state == CodeState.Unused },
        daysWithoutAccidents = 47, sickLeaveChangePct = -38,
        alertsByTeam = listOf("Oficina" to 6, "Obra — Maia" to 9, "Obra — Valongo" to 4, "Armazém" to 2),
    )

    private val codeRandom = Random(clock.millis())
    fun generateCodes(n: Int) {
        val al = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        repeat(n) { codes.add(0, CompanyCode("MVALE-" + (1..4).map { al[codeRandom.nextInt(al.length)] }.joinToString(""), CodeState.Unused, null, "31 dez 2026")) }
    }

    // ---------- administrator ----------

    val accounts = mutableListOf(
        AccountRow(0, "Manuel Sousa", "manuel.s@exemplo.pt", "Paciente", "Metalúrgica do Vale", true),
        AccountRow(1, "Inês Sousa", "ines.sousa@exemplo.pt", "Cuidador", "—", true),
        AccountRow(2, "Ana Ribeiro", "ana.ribeiro@exemplo.pt", "Profissional de saúde", "Equipa clínica Voltik", true),
        AccountRow(3, "Luís Teixeira", "luis.t@metalvale.pt", "Gestor de empresa", "Metalúrgica do Vale", true),
        AccountRow(4, "Joana Pires", "joana.p@exemplo.pt", "Paciente", "—", true),
        AccountRow(5, "Carlos Dias", "carlos.d@exemplo.pt", "Paciente", "Construções Norte", false),
    )

    val organisations = listOf(
        Organisation("Metalúrgica do Vale", "Metalomecânica", 40, 31, "dez 2026"),
        Organisation("Construções Norte", "Construção civil", 120, 97, "mar 2027"),
        Organisation("Transportes Atlântico", "Logística", 25, 12, "jun 2027"),
    )

    companion object {
        val MON = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")
        val MONL = listOf("janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro")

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
            override suspend fun me() = Result.success(data.user)
            override suspend fun patient() = Result.success<Patient?>(data.patient)
            override suspend fun completeOnboarding(patient: NewPatient) = Result.success(data.patient)
            override suspend fun updateThresholds(thresholds: Thresholds): Result<Patient> {
                data.thresholds = thresholds
                return Result.success(data.patient)
            }
            override suspend fun deleteAccount() = Result.success(ok())
        },
        glucose = object : GlucoseRepository {
            override suspend fun latest() = Result.success<GlucoseReading?>(data.latest())
            override suspend fun range(from: Instant, to: Instant) = Result.success(data.range(from, to))
            override suspend fun prediction() = Result.success<Prediction?>(data.prediction)
            override suspend fun series(period: Period, from: LocalDate, to: LocalDate) = Result.success(data.series(period))
            override suspend fun stats(period: Period, from: LocalDate, to: LocalDate) = Result.success<PeriodStats?>(data.stats(period))
            override suspend fun addManual(valueMgDl: Int, measuredAt: Instant, idempotencyKey: String) = Result.success(ok())
        },
        alerts = object : AlertRepository {
            override suspend fun pending() = Result.success(listOfNotNull(data.predictedLow))
            override suspend fun since(from: Instant) = Result.success(emptyList<Alert>())
            override suspend fun acknowledge(id: String): Result<Alert> {
                val a = data.predictedLow ?: return Result.failure(com.voltikhealth.app.data.api.AppError.NotFound)
                data.predictedLow = null
                return Result.success(a.copy(pending = false))
            }
            override suspend fun recent() = Result.success(data.recentAlerts())
        },
        devices = object : DeviceRepository {
            override suspend fun devices() = Result.success(data.devices)
            override suspend fun shared() = Result.success(data.shared.toList())
            override suspend fun setShared(key: String, on: Boolean): Result<Unit> {
                val i = data.shared.indexOfFirst { it.key == key }
                if (i >= 0) data.shared[i] = data.shared[i].copy(on = on)
                return Result.success(ok())
            }
        },
        diary = object : DiaryRepository {
            override suspend fun day(date: LocalDate) = Result.success(data.diaryDay(date))
            override suspend fun foods(query: String) = Result.success(
                data.foods.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) },
            )
            override suspend fun addFood(date: LocalDate, slot: MealSlot, food: Food, quantity: Double, eaten: Boolean, idempotencyKey: String) =
                Result.success(data.addFood(date, slot, food, quantity, eaten))
            override suspend fun markEaten(date: LocalDate, itemId: String) = Result.success(data.markEaten(date, itemId))
            override suspend fun addInsulin(at: Instant, units: Double, kind: InsulinKind, idempotencyKey: String) =
                Result.success(data.addInsulin(at, units, kind))
            override suspend fun addActivity(name: String, startedAt: Instant, minutes: Int, intensity: Intensity, idempotencyKey: String) =
                Result.success(data.addActivity(name, startedAt, minutes, intensity))
            override suspend fun quickCarbs(grams: Int, at: Instant, idempotencyKey: String) =
                Result.success(data.addFood(at.atZone(ZoneId.systemDefault()).toLocalDate(), MealSlot.Other, data.foods.first { it.name == "Maçã" }, 1.0, true))
        },
        reports = object : ReportRepository {
            override suspend fun reports() = Result.success(data.reports)
            override suspend fun report(id: String) = data.reports.firstOrNull { it.id == id }?.let { Result.success(it) }
                ?: Result.failure(com.voltikhealth.app.data.api.AppError.NotFound)
            override suspend fun shareWithDoctor(id: String): Result<String> {
                val r = data.reports.first { it.id == id }
                data.send("dr", "Envio o relatório da Iris.", r.title)
                return Result.success("Dra. Ana Ribeiro")
            }
            override suspend fun pdfLink(id: String) = Result.success<String?>(null)
        },
        care = object : CareRepository {
            override suspend fun professionals() = Result.success(data.pros)
            override suspend fun upcoming() = Result.success(data.upcoming.sortedBy { it.at })
            override suspend fun past() = Result.success(data.past)
            override suspend fun book(professional: Professional, at: Instant): Result<Appointment> {
                val a = Appointment("b${data.upcoming.size + 1}", professional, at)
                data.upcoming.add(a)
                return Result.success(a)
            }
            override suspend fun threads() = Result.success(listOf(data.threads.getValue("dr"), data.threads.getValue("carla")))
            override suspend fun thread(id: String) = Result.success(data.threads.getValue(id))
            override suspend fun send(threadId: String, text: String, attachment: String?) = Result.success(data.send(threadId, text, attachment))
        },
        iris = object : IrisRepository {
            override suspend fun greeting() = Result.success(data.irisGreeting)
            override suspend fun insight() = Result.success<String?>(data.irisInsight)
            override suspend fun ask(question: String): Result<String> {
                kotlinx.coroutines.delay(1300)
                return Result.success(data.irisReply(question))
            }
        },
        circle = object : CircleRepository {
            override suspend fun personalData() = Result.success(data.personal)
            override suspend fun emergencyContacts() = Result.success(data.emergency.toList())
            override suspend fun addEmergencyContact(contact: EmergencyContact) = Result.success(data.emergency.add(contact).let { })
            override suspend fun removeEmergencyContact(index: Int) = Result.success(data.emergency.removeAt(index).let { })
            override suspend fun moveEmergencyContactUp(index: Int): Result<Unit> {
                if (index > 0) data.emergency.add(index - 1, data.emergency.removeAt(index))
                return Result.success(ok())
            }
            override suspend fun caregivers() = Result.success(data.caregivers.toList())
            override suspend fun revokeCaregiver(index: Int) = Result.success(data.caregivers.removeAt(index).let { })
            override suspend fun inviteCaregiver(permission: CarePermission) = Result.success(InviteCode("VK-4829", 48))
            override suspend fun subscription() = Result.success(Subscription("Plano empresarial", "Metalúrgica do Vale", true))
        },
        caregiver = object : CaregiverRepository {
            override suspend fun followed() = Result.success(data.followed)
            override suspend fun alertsFor(person: FollowedPerson) = Result.success(data.followedAlerts(person))
            override suspend fun threads() = Result.success(listOf(data.threads.getValue("avo"), data.threads.getValue("eqavo")))
        },
        professional = object : ProfessionalRepository {
            override suspend fun patients() = Result.success(data.patients)
            override suspend fun agenda() = Result.success(data.today.plusDays(13) to data.agenda)
            override suspend fun threads() = Result.success(listOf(data.threads.getValue("p_manuel"), data.threads.getValue("p_rui")))
            override suspend fun threadFor(patient: PatientSummary) = Result.success(if (patient.index == 3) "p_rui" else "p_manuel")
        },
        company = object : CompanyRepository {
            override suspend fun panel() = Result.success(data.panel())
            override suspend fun codes() = Result.success(data.codes.toList())
            override suspend fun generateCodes(count: Int) = Result.success(data.generateCodes(count))
            override suspend fun revokeCode(code: String): Result<Unit> {
                val i = data.codes.indexOfFirst { it.code == code }
                if (i >= 0) data.codes[i] = data.codes[i].copy(state = CodeState.Expired)
                return Result.success(ok())
            }
        },
        admin = object : AdminRepository {
            override suspend fun accounts() = Result.success(data.accounts.toList())
            override suspend fun setActive(index: Int, active: Boolean): Result<Unit> {
                data.accounts[index] = data.accounts[index].copy(active = active)
                return Result.success(ok())
            }
            override suspend fun organisations() = Result.success(data.organisations)
        },
        push = object : PushRepository {
            override suspend fun register(fcmToken: String) = Result.success("demo")
            override suspend fun unregister(id: String) = Result.success(ok())
        },
    )
}
