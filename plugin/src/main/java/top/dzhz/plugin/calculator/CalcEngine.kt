package top.dzhz.plugin.calculator

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** 表达式里的一个记号。输入状态机按「记号」增删，显示时再拼回字符串。 */
internal sealed class Tok {
    class Num(val text: String) : Tok()
    class Op(val c: Char) : Tok()
    class Fn(val name: String) : Tok()
    class Const(val name: String) : Tok()
    object Open : Tok()
    object Close : Tok()
    object Fact : Tok()
    object Percent : Tok()
}

internal fun List<Tok>.display(): String {
    val sb = StringBuilder()
    for (t in this) {
        when (t) {
            is Tok.Num -> sb.append(t.text)
            is Tok.Op -> sb.append(t.c)
            is Tok.Fn -> sb.append(t.name)
            is Tok.Const -> sb.append(t.name)
            Tok.Open -> sb.append('(')
            Tok.Close -> sb.append(')')
            Tok.Fact -> sb.append('!')
            Tok.Percent -> sb.append('%')
        }
    }
    return sb.toString()
}

internal class CalcException(message: String) : Exception(message)

private sealed class CalcNode {
    class Val(val v: BigDecimal) : CalcNode()
    class Cst(val name: String) : CalcNode()
    class Neg(val n: CalcNode) : CalcNode()
    class Bin(val c: Char, val l: CalcNode, val r: CalcNode) : CalcNode()
    class Post(val c: Char, val n: CalcNode) : CalcNode()
    class Call(val name: String, val n: CalcNode) : CalcNode()
}

/** 递归下降：表达式 → 加减 → 乘除（含隐式乘）→ 一元 → 幂 → 后缀 → 原子。 */
private class Parser(private val toks: List<Tok>) {

    private var i = 0

    fun parse(): CalcNode {
        val n = expr()
        if (i < toks.size) throw CalcException("表达式多出符号")
        return n
    }

    private fun peek(): Tok? = if (i < toks.size) toks[i] else null

    private fun expr(): CalcNode {
        var left = term()
        while (true) {
            val t = peek()
            if (t is Tok.Op && (t.c == '+' || t.c == '-')) {
                i++
                left = CalcNode.Bin(t.c, left, term())
            } else {
                break
            }
        }
        return left
    }

    private fun term(): CalcNode {
        var left = unary()
        while (true) {
            val t = peek() ?: break
            if (t is Tok.Op && (t.c == '×' || t.c == '÷')) {
                i++
                left = CalcNode.Bin(t.c, left, unary())
            } else if (t is Tok.Num || t is Tok.Const || t is Tok.Fn || t === Tok.Open) {
                // 隐式乘：2π、2(3+1)、3sin(30)
                left = CalcNode.Bin('×', left, unary())
            } else {
                break
            }
        }
        return left
    }

    private fun unary(): CalcNode {
        val t = peek()
        if (t is Tok.Op && t.c == '-') {
            i++
            return CalcNode.Neg(unary())
        }
        if (t is Tok.Op && t.c == '+') {
            i++
            return unary()
        }
        return power()
    }

    private fun power(): CalcNode {
        val base = postfix()
        val t = peek()
        if (t is Tok.Op && t.c == '^') {
            i++
            return CalcNode.Bin('^', base, unary())
        }
        return base
    }

    private fun postfix(): CalcNode {
        var n = primary()
        while (true) {
            val t = peek() ?: break
            if (t === Tok.Fact) {
                i++
                n = CalcNode.Post('!', n)
            } else if (t === Tok.Percent) {
                i++
                n = CalcNode.Post('%', n)
            } else {
                break
            }
        }
        return n
    }

    private fun primary(): CalcNode {
        val t = peek() ?: throw CalcException("表达式不完整")
        when (t) {
            is Tok.Num -> {
                i++
                return CalcNode.Val(t.text.toBigDecimalOrNull() ?: throw CalcException("数字有误"))
            }

            is Tok.Const -> {
                i++
                return CalcNode.Cst(t.name)
            }

            Tok.Open -> {
                i++
                val n = expr()
                if (peek() === Tok.Close) i++
                return n
            }

            is Tok.Fn -> {
                i++
                val name = t.name
                if (peek() === Tok.Open) {
                    i++
                    val n = expr()
                    if (peek() === Tok.Close) i++
                    return CalcNode.Call(name, n)
                }
                // 允许 sin30 这种不写括号的
                return CalcNode.Call(name, postfix())
            }

            else -> throw CalcException("这里不该有符号")
        }
    }
}

internal object Eval {

    private val MC = MathContext(34, RoundingMode.HALF_EVEN)
    private val LIMIT = BigDecimal(999)
    private val HUNDRED = BigDecimal(100)
    private val PI = BigDecimal("3.141592653589793238462643383279503")
    private val E = BigDecimal("2.718281828459045235360287471352662")

    fun evaluate(tokens: List<Tok>, deg: Boolean): BigDecimal {
        val clean = tokens.toMutableList()
        // 输入过程中可能攒了没配对的右括号，求值前把它们拿掉
        while (clean.count { it === Tok.Close } > clean.count { it === Tok.Open }) {
            val idx = clean.indexOfLast { it === Tok.Close }
            if (idx < 0) break
            clean.removeAt(idx)
        }
        if (clean.isEmpty()) throw CalcException("还没输入")
        return value(Parser(clean).parse(), deg)
    }

    private fun value(n: CalcNode, deg: Boolean): BigDecimal = when (n) {
        is CalcNode.Val -> n.v
        is CalcNode.Cst -> if (n.name == "π") PI else E
        is CalcNode.Neg -> value(n.n, deg).negate()
        is CalcNode.Bin -> bin(n, deg)
        is CalcNode.Post -> post(n, deg)
        is CalcNode.Call -> call(n, deg)
    }

    private fun bin(n: CalcNode.Bin, deg: Boolean): BigDecimal {
        val l = value(n.l, deg)
        val right = n.r
        // 100 + 10% 要算成 110，不是 100.1
        if ((n.c == '+' || n.c == '-') && right is CalcNode.Post && right.c == '%') {
            val pct = l.multiply(value(right.n, deg)).divide(HUNDRED, MC)
            return if (n.c == '+') l.add(pct, MC) else l.subtract(pct, MC)
        }
        val r = value(right, deg)
        return when (n.c) {
            '+' -> l.add(r, MC)
            '-' -> l.subtract(r, MC)
            '×' -> l.multiply(r, MC)
            '÷' -> if (r.signum() == 0) throw CalcException("不能除以 0") else l.divide(r, MC)
            '^' -> pow(l, r)
            else -> throw CalcException("不认识的运算符")
        }
    }

    private fun pow(l: BigDecimal, r: BigDecimal): BigDecimal {
        val e = r.stripTrailingZeros()
        if (e.scale() <= 0 && e.abs() <= LIMIT) {
            val k = e.toInt()
            return try {
                if (k >= 0) l.pow(k, MC) else BigDecimal.ONE.divide(l.pow(-k, MC), MC)
            } catch (ex: ArithmeticException) {
                throw CalcException("不能除以 0")
            }
        }
        val d = Math.pow(l.toDouble(), r.toDouble())
        return fromDouble(d)
    }

    private fun post(n: CalcNode.Post, deg: Boolean): BigDecimal {
        val v = value(n.n, deg)
        return when (n.c) {
            '%' -> v.divide(HUNDRED, MC)
            '!' -> factorial(v)
            else -> throw CalcException("不认识的运算符")
        }
    }

    private fun factorial(v: BigDecimal): BigDecimal {
        val s = v.stripTrailingZeros()
        if (s.scale() > 0) throw CalcException("阶乘要整数")
        val n = s.toInt()
        if (n < 0) throw CalcException("阶乘要非负")
        if (n > 1000) throw CalcException("数字太大")
        var acc = BigDecimal.ONE
        for (k in 2..n) acc = acc.multiply(BigDecimal(k), MC)
        return acc
    }

    private fun call(n: CalcNode.Call, deg: Boolean): BigDecimal {
        val v = value(n.n, deg)
        val d = v.toDouble()
        return when (n.name) {
            "sin" -> trig(sin(rad(d, deg)))
            "cos" -> trig(cos(rad(d, deg)))
            "tan" -> {
                val r = rad(d, deg)
                if (abs(cos(r)) < 1e-12) throw CalcException("正切不存在")
                trig(tan(r))
            }

            "asin" -> if (d < -1.0 || d > 1.0) {
                throw CalcException("超出定义域")
            } else {
                fromDouble(degOut(Math.asin(d), deg))
            }

            "acos" -> if (d < -1.0 || d > 1.0) {
                throw CalcException("超出定义域")
            } else {
                fromDouble(degOut(Math.acos(d), deg))
            }

            "atan" -> fromDouble(degOut(Math.atan(d), deg))
            "ln" -> if (d <= 0.0) throw CalcException("对数定义域") else fromDouble(Math.log(d))
            "log" -> if (d <= 0.0) throw CalcException("对数定义域") else fromDouble(Math.log10(d))
            "eˣ" -> fromDouble(Math.exp(d))
            "10ˣ" -> fromDouble(Math.pow(10.0, d))
            "√" -> if (d < 0.0) throw CalcException("负数不能开平方") else fromDouble(Math.sqrt(d))
            "∛" -> fromDouble(Math.cbrt(d))
            else -> throw CalcException("不认识的函数 ${n.name}")
        }
    }

    private fun rad(d: Double, deg: Boolean) = if (deg) Math.toRadians(d) else d

    private fun degOut(d: Double, deg: Boolean) = if (deg) Math.toDegrees(d) else d

    /** sin(180°) 算出来是 1.2E-16，抹平成 0。 */
    private fun trig(d: Double): BigDecimal = if (abs(d) < 1e-12) BigDecimal.ZERO else fromDouble(d)

    private fun fromDouble(d: Double): BigDecimal {
        if (!d.isFinite()) throw CalcException("超出范围")
        return BigDecimal(d, MC)
    }
}

/** 把一段文本扫成记号：给小岱工具和「历史回填」用。 */
internal object Scanner {

    private val NAMES = listOf(
        "asin", "acos", "atan", "sqrt", "cbrt", "log10", "sin", "cos", "tan",
        "log", "ln", "exp", "pi", "√", "∛", "π", "e",
    )

    fun scan(src: String): List<Tok> {
        val out = mutableListOf<Tok>()
        var i = 0
        while (i < src.length) {
            val c = src[i]
            when {
                c.isWhitespace() || c == ',' || c == '_' -> i++

                c.isDigit() || c == '.' -> {
                    val sb = StringBuilder()
                    while (i < src.length && (src[i].isDigit() || src[i] == '.')) {
                        sb.append(src[i])
                        i++
                    }
                    val text = sb.toString()
                    if (text == "." || text.count { it == '.' } > 1) throw CalcException("数字写错了：$text")
                    out.add(Tok.Num(text))
                }

                c == '+' -> {
                    out.add(Tok.Op('+'))
                    i++
                }

                c == '-' || c == '−' || c == '–' -> {
                    out.add(Tok.Op('-'))
                    i++
                }

                c == '*' || c == '×' || c == '·' || c == 'x' || c == 'X' -> {
                    out.add(Tok.Op('×'))
                    i++
                }

                c == '/' || c == '÷' -> {
                    out.add(Tok.Op('÷'))
                    i++
                }

                c == '^' -> {
                    out.add(Tok.Op('^'))
                    i++
                }

                c == '(' -> {
                    out.add(Tok.Open)
                    i++
                }

                c == ')' -> {
                    out.add(Tok.Close)
                    i++
                }

                c == '!' -> {
                    out.add(Tok.Fact)
                    i++
                }

                c == '%' -> {
                    out.add(Tok.Percent)
                    i++
                }

                else -> {
                    val hit = NAMES.firstOrNull { src.startsWith(it, i, ignoreCase = true) }
                        ?: throw CalcException("看不懂的符号：$c")
                    i += hit.length
                    when (hit.lowercase(Locale.US)) {
                        "pi", "π" -> out.add(Tok.Const("π"))
                        "e" -> out.add(Tok.Const("e"))
                        "sqrt", "√" -> out.add(Tok.Fn("√"))
                        "cbrt", "∛" -> out.add(Tok.Fn("∛"))
                        "exp" -> out.add(Tok.Fn("eˣ"))
                        "log10" -> out.add(Tok.Fn("log"))
                        else -> out.add(Tok.Fn(hit.lowercase(Locale.US)))
                    }
                }
            }
        }
        return out
    }
}

private val SCI_HI = BigDecimal("1E12")
private val SCI_LO = BigDecimal("1E-9")

/** 结果怎么显示：最多 12 位有效数字，太大太小转科学计数法。 */
internal fun formatResult(v: BigDecimal): String {
    if (v.signum() == 0) return "0"
    val abs = v.abs()
    val r = v.round(MathContext(12, RoundingMode.HALF_EVEN)).stripTrailingZeros()
    if (abs >= SCI_HI || abs < SCI_LO) {
        val d = r.toDouble()
        if (!d.isFinite()) return r.toString()
        return sci(d)
    }
    var s = r.toPlainString()
    if (s == "-0") s = "0"
    val dot = s.indexOf('.')
    if (dot >= 0 && s.length - dot - 1 > 10) s = s.substring(0, dot + 11)
    if (s.endsWith(".")) s = s.dropLast(1)
    return s
}

/** 结果再拿来参与下一次运算时的写法，必须能被解析回来。 */
internal fun plainNumber(v: BigDecimal): String {
    val abs = v.abs()
    if (abs != BigDecimal.ZERO && (abs >= SCI_HI || abs < SCI_LO)) {
        val d = v.toDouble()
        if (d.isFinite()) return sci(d)
    }
    return v.stripTrailingZeros().toPlainString()
}

private fun sci(d: Double): String {
    var s = String.format(Locale.US, "%.9E", d)
    val e = s.indexOf('E')
    if (e < 0) return s
    var m = s.substring(0, e).trimEnd('0').trimEnd('.')
    if (m == "-0") m = "0"
    val exp = s.substring(e + 1).toInt()
    return m + "E" + exp
}
