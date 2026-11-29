package top.dzhz.plugin.calculator

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 计算内核自测。
 *
 * 重点盯住那些「算错了也不报错」的地方：函数映射、对数的底、三角函数的单位。
 * 跑法：`./gradlew :plugin:testDebugUnitTest`（CI 每次构建都会跑）。
 */
class CalcEngineTest {

    private fun eval(expr: String, deg: Boolean = true): Double =
        Eval.evaluate(Scanner.scan(expr), deg).toDouble()

    private fun assertClose(expected: Double, actual: Double, delta: Double = 1e-9, expr: String = "") =
        assertEquals("$expr 算出来是 $actual，应该是 $expected", expected, actual, delta)

    @Test
    fun log10IsBaseTenLogarithm() {
        // 曾经的 bug：log10 被映射成 10ˣ，于是 log10(1000) 溢出报「超出范围」，
        // 而 log10(2) 会静默返回 100。
        assertClose(3.0, eval("log10(1000)"), expr = "log10(1000)")
        assertClose(1.0, eval("log10(10)"), expr = "log10(10)")
        assertClose(0.0, eval("log10(1)"), expr = "log10(1)")
        assertClose(0.30102999566398120, eval("log10(2)"), 1e-12, "log10(2)")
    }

    @Test
    fun logIsBaseTenAndLnIsNatural() {
        assertClose(3.0, eval("log(1000)"), expr = "log(1000)")
        assertClose(1.0, eval("ln(e)"), expr = "ln(e)")
    }

    @Test
    fun expIsEToThePower() {
        assertClose(Math.exp(1.0), eval("exp(1)"), 1e-12, "exp(1)")
    }

    @Test
    fun trigFollowsAngleMode() {
        assertClose(0.5, eval("sin(30)", deg = true), 1e-12, "sin(30) 角度制")
        assertClose(-0.9880316240928618, eval("sin(30)", deg = false), 1e-12, "sin(30) 弧度制")
        assertClose(1.0, eval("sin(pi/2)", deg = false), 1e-12, "sin(pi/2)")
        assertClose(45.0, eval("asin(0.7071067811865476)", deg = true), 1e-9, "asin 按角度制回")
    }

    @Test
    fun basicsStillWork() {
        assertClose(120.0, eval("5!"), expr = "5!")
        assertClose(56.0, eval("8!/(5!*3!)"), expr = "8!/(5!*3!)")
        assertClose(1.4142135623730951, eval("2^0.5"), 1e-9, "2^0.5")
        assertClose(3.8285714285714287, eval("(3.7*4+4.0*3)/(4+3)"), 1e-9, "(3.7*4+4.0*3)/(4+3)")
        assertClose(32.5, eval("sin(30)+sqrt(16)*2^3"), 1e-9, "sin(30)+√16×2³")
    }

    @Test
    fun scanNormalisesFunctionNames() {
        assertEquals("log(1000)", Scanner.scan("log10(1000)").display())
        assertEquals("√(16)", Scanner.scan("sqrt(16)").display())
        assertEquals("∛(27)", Scanner.scan("cbrt(27)").display())
    }
}
