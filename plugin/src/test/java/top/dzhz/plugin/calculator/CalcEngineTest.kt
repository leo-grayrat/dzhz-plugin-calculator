package top.dzhz.plugin.calculator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CalcEngineTest {
    private fun eval(text: String, deg: Boolean = true) = Eval.evaluate(text, deg).toDouble()

    @Test fun arithmetic() {
        assertEquals(14.0, eval("2+3*4"), 1e-9)
        assertEquals(512.0, eval("2^3^2"), 1e-9)
        assertEquals(-4.0, eval("-2^2"), 1e-9)
        assertEquals(56.0, eval("FACT(8)/(FACT(5)*FACT(3))"), 1e-9)
        assertEquals(3.8285714285714287, eval("(3.7*4+4.0*3)/(4+3)"), 1e-9)
        assertEquals(1e15, eval("1E+12*1000"), 1.0)
        assertEquals(110.0, eval("100*1.1"), 1e-9)
        assertEquals(1.0, eval("10%3"), 1e-9)
    }

    @Test fun scientific() {
        assertEquals(3.0, eval("LOG10(1000)"), 1e-9)
        assertEquals(0.3010299956639812, eval("LOG10(2)"), 1e-12)
        assertEquals(1.0, eval("LOG(E)"), 1e-9)
        assertEquals(Math.E, eval("E^1"), 1e-9)
        assertEquals(4.0, eval("SQRT(16)"), 1e-9)
        assertEquals(-3.0, eval("CBRT(-27)"), 1e-9)
        assertEquals(0.5, eval("SIN(30)"), 1e-9)
        assertEquals(-0.9880316240928618, eval("SIN(30)", false), 1e-9)
        assertEquals(1.0, eval("SIN(PI/2)", false), 1e-9)
        assertEquals(45.0, eval("ASIN(0.7071067811865476)"), 1e-9)
        assertEquals(32.5, eval("SIN(30)+SQRT(16)*2^3"), 1e-9)
    }

    @Test fun errors() {
        for (text in listOf("1/0", "2+", "FACT(-1)", "FACT(1.5)", "FACT(1001)", "TRUE", "RANDOM()")) {
            assertThrows(text, CalcException::class.java) { Eval.evaluate(text, true) }
        }
    }

    @Test fun keyboardAndHistory() {
        val records = mutableListOf<Triple<String, String, Boolean>>()
        val state = CalcState { expr, result, deg -> records.add(Triple(expr, result, deg)) }
        for (key in listOf("k:2", "k:+", "k:3", "k:*", "k:4", "k:=")) state.press(key)
        assertEquals("14", state.result)
        assertEquals(Triple("2+3*4", "14", true), records.single())
        state.press("k:sq")
        state.press("k:=")
        assertEquals("196", state.result)
        state.fill("SIN(30)", true)
        assertEquals("0.5", state.result)
        state.angleDeg = false
        assertEquals(-0.9880316240928618, state.result.toDouble(), 1e-9)
        state.press("k:ac")
        state.press("f:log")
        for (key in listOf("k:1", "k:0", "k:0", "k:0", "k:=")) state.press(key)
        assertEquals("3", state.result)
        state.fill("100+10")
        state.press("k:%")
        state.press("k:=")
        assertEquals("1.1", state.result)
    }
}
