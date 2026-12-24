package com.voltikhealth.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Everything is kept in mg/dL, kg and cm: only the text changes. */
class UnitsTest {
    @Test fun `mmol per litre has one decimal and rounds like meters do`() {
        assertEquals("112", GlucoseUnit.MgDl.number(112))
        assertEquals("6,2", GlucoseUnit.MmolL.number(112))
        assertEquals("3,9", GlucoseUnit.MmolL.number(70))
        assertEquals("10,0", GlucoseUnit.MmolL.number(180))
        assertEquals("3,0", GlucoseUnit.MmolL.number(54))
    }

    @Test fun `typed values go back to mg per dL`() {
        assertEquals(112, GlucoseUnit.MgDl.parse("112"))
        assertEquals(112, GlucoseUnit.MmolL.parse("6,2"))
        assertEquals(112, GlucoseUnit.MmolL.parse("6.2"))
        assertNull(GlucoseUnit.MmolL.parse("6,"))
        assertNull(GlucoseUnit.MgDl.parse(""))
    }

    @Test fun `only glucose is converted inside a text`() {
        val u = GlucoseUnit.MmolL
        assertEquals("Valor baixo, 3,8 mmol/L", u.inText("Valor baixo, 68 mg/dL"))
        assertEquals("cerca de 4,3 mmol/L daqui a 30 minutos, entre 3,2 e 5,3 mmol/L.", u.inText("cerca de 78 mg/dL daqui a 30 minutos, entre 58 e 96 mg/dL."))
        assertEquals("TIR 3,9–10,0 mmol/L: 79%; TBR <3,9: 4%.", u.inText("TIR 70–180 mg/dL: 79%; TBR <70: 4%."))
        assertEquals("Voltou ao fim de 40 minutos.", u.inText("Voltou ao fim de 40 minutos."))
        assertEquals("Valor baixo, 68 mg/dL", GlucoseUnit.MgDl.inText("Valor baixo, 68 mg/dL"))
    }
}
