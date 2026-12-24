package com.voltikhealth.app.domain

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToInt

// The units on screen are the person's choice. Everything is kept, sent and compared in
// mg/dL, kilograms and centimetres: only the text changes, so no limit moves with the unit.

/** 1 mmol/L of glucose in mg/dL, the factor meters and reports use. */
const val MG_DL_PER_MMOL_L = 18.0

enum class GlucoseUnit(val label: String) { MgDl("mg/dL"), MmolL("mmol/L") }

enum class WeightUnit(val label: String) { Kg("kg"), Lb("lb") }

enum class HeightUnit { Cm, FtIn }

@Serializable
data class Units(
    val glucose: GlucoseUnit = GlucoseUnit.MgDl,
    val weight: WeightUnit = WeightUnit.Kg,
    val height: HeightUnit = HeightUnit.Cm,
)

/** One decimal, with the comma or the point of the app's language. */
private fun oneDecimal(tenths: Int): String = "${tenths / 10}${if (AppLanguage.english) "." else ","}${tenths % 10}"

/** "112" or "6,2": meters show mmol/L with one decimal, always. */
fun GlucoseUnit.number(mgDl: Int): String =
    if (this == GlucoseUnit.MgDl) "$mgDl" else oneDecimal((mgDl * 10 / MG_DL_PER_MMOL_L).roundToInt())

/** "112 mg/dL" or "6,2 mmol/L". */
fun GlucoseUnit.text(mgDl: Int): String = "${number(mgDl)} $label"

/** What someone typed, in mg/dL; null while it is not a number. */
fun GlucoseUnit.parse(typed: String): Int? =
    if (this == GlucoseUnit.MgDl) typed.toIntOrNull()
    else typed.replace(',', '.').takeIf { !it.endsWith('.') }?.toDoubleOrNull()?.let { (it * MG_DL_PER_MMOL_L).roundToInt() }

/** One step of a limit: 5 mg/dL, or 0.1 mmol/L. */
fun GlucoseUnit.step(mgDl: Int, up: Boolean): Int = when {
    this == GlucoseUnit.MgDl -> if (up) mgDl + 5 else mgDl - 5
    else -> (((mgDl * 10 / MG_DL_PER_MMOL_L).roundToInt() + if (up) 1 else -1) * MG_DL_PER_MMOL_L / 10).roundToInt()
}

private val WITH_UNIT = Regex("""(?:(\d{2,3})(\s*(?:e|a|and|to|-|–)\s*))?(\d{2,3})([\s\u00A0])mg/dL""")
private val BOUND = Regex("""([<>]\s?)(\d{2,3})(?=[:;)\s])""")

/**
 * A text that came written in mg/dL (the server's alerts, a report), in the person's unit.
 * Only numbers that say "mg/dL", and "<70" or ">180" in a text that says it, are converted.
 */
fun GlucoseUnit.inText(text: String): String {
    if (this == GlucoseUnit.MgDl || !text.contains("mg/dL")) return text
    val bounds = BOUND.replace(text) { m -> m.groupValues[1] + number(m.groupValues[2].toInt()) }
    return WITH_UNIT.replace(bounds) { m ->
        val (first, between, last, space) = m.destructured
        (if (first.isEmpty()) "" else number(first.toInt()) + between) + number(last.toInt()) + space + label
    }
}

private const val KG_PER_LB = 0.45359237
private const val CM_PER_INCH = 2.54

fun lbToKg(lb: Double): Double = Math.round(lb * KG_PER_LB * 100) / 100.0

/** With at most one decimal, as scales show it. */
fun kgToLb(kg: Double): Double = Math.round(kg / KG_PER_LB * 10) / 10.0

fun feetToCm(feet: Int, inches: Int): Int = ((feet * 12 + inches) * CM_PER_INCH).roundToInt()

/** Feet and whole inches. */
fun cmToFeet(cm: Int): Pair<Int, Int> = (cm / CM_PER_INCH).roundToInt().let { it / 12 to it % 12 }

/** "5′ 8″". */
fun feetText(cm: Int): String = cmToFeet(cm).let { (f, i) -> "$f′ ${abs(i)}″" }
