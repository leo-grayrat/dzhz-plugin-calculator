package top.dzhz.plugin.calculator

import java.math.BigDecimal
import java.math.MathContext

/** 键盘只编辑 EvalEx 表达式；解析、优先级和求值均交给 EvalEx。 */
internal class CalcState(private val record: (String, String, Boolean) -> Unit) {
    private var input = ""
    private val undo = mutableListOf<String>()
    private var memory: BigDecimal? = null
    private var lastResult: BigDecimal? = null

    var expression = ""
        private set
    var result = "0"
        private set
    var error = ""
        private set
    private var justEvaluated = false
    var angleDeg = true
        set(value) {
            field = value
            if (!justEvaluated) refresh()
        }
    var second = false

    val memoryBadge: String?
        get() = memory?.let { "M " + formatResult(it) }

    fun press(key: String) {
        if (key.length == 3 && key.startsWith("k:") && key[2] in '0'..'9') {
            digit(key[2].toString())
            return
        }
        if (key.startsWith("f:")) {
            val prefix = when (key.substring(2)) {
                "sin", "cos", "tan", "asin", "acos", "atan" -> key.substring(2).uppercase() + "("
                "ln" -> "LOG("
                "log" -> "LOG10("
                "√" -> "SQRT("
                "∛" -> "CBRT("
                "eˣ" -> "E^("
                "10ˣ" -> "10^("
                else -> return
            }
            fresh()
            appendAtom(prefix)
            return
        }
        when (key) {
            "k:." -> digit(".")
            "k:+", "k:-", "k:*", "k:/" -> operator(key[2])
            "k:=" -> equals()
            "k:ac" -> clear()
            "k:del" -> backspace()
            "k:neg" -> wrap("-(", ")")
            "k:%" -> wrap("(", ")/100")
            "k:!" -> wrap("FACT(", ")")
            "k:(" -> { fresh(); appendAtom("(") }
            "k:)" -> if (input.count { it == '(' } > input.count { it == ')' }) edit(input + ")")
            "k:sq" -> wrap("(", ")^2")
            "k:cube" -> wrap("(", ")^3")
            "k:pow" -> operator('^')
            "k:inv" -> wrap("1/(", ")")
            "k:pi" -> { fresh(); appendAtom("PI") }
            "k:e" -> { fresh(); appendAtom("E") }
            "m:mc" -> memory = null
            "m:mr" -> memory?.let { fresh(); appendAtom("(" + it.toString() + ")") }
            "m:m+", "m:m-" -> {
                val value = runCatching { Eval.evaluate(completed(), angleDeg) }.getOrNull() ?: return
                memory = (memory ?: BigDecimal.ZERO).add(
                    if (key == "m:m+") value else value.negate(), MathContext.DECIMAL128,
                )
            }
        }
    }

    /** 历史记录直接回填库的表达式；旧格式由历史页回填原记录的结果。 */
    fun fill(exprText: String, deg: Boolean = angleDeg) {
        if (exprText.length > Eval.MAX_LENGTH) return
        clear()
        angleDeg = deg
        edit(exprText)
    }

    private fun fresh() {
        if (justEvaluated) clear()
    }

    private fun clear() {
        input = ""
        undo.clear()
        justEvaluated = false
        lastResult = null
        refresh()
    }

    private fun edit(next: String) {
        if (next == input || next.length > Eval.MAX_LENGTH) return
        if (undo.size >= Eval.MAX_LENGTH) undo.removeAt(0)
        undo.add(input)
        input = next
        justEvaluated = false
        refresh()
    }

    private fun backspace() {
        if (justEvaluated) { clear(); return }
        input = if (undo.isEmpty()) input.dropLast(1) else undo.removeAt(undo.lastIndex)
        refresh()
    }

    private fun endsValue() = input.lastOrNull()?.let {
        it.isDigit() || it == '.' || it == ')' || it.isLetter()
    } == true

    private fun appendAtom(atom: String) {
        edit(input + (if (endsValue()) "*" else "") + atom)
    }

    private fun digit(d: String) {
        fresh()
        val multiply = input.endsWith(")") || input.endsWith("PI") || input.endsWith("E")
        if (d == "." && !multiply) {
            val tail = input.takeLastWhile { it.isDigit() || it == '.' }
            if (tail.contains('.')) return
            edit(input + if (tail.isEmpty()) "0." else ".")
        } else {
            edit(input + (if (multiply) "*" else "") + (if (d == ".") "0." else d))
        }
    }

    private fun operator(op: Char) {
        if (justEvaluated) {
            input = lastResult?.let { if (it.signum() < 0) "($it)" else it.toString() } ?: ""
            undo.clear()
            justEvaluated = false
        }
        val last = input.lastOrNull()
        when {
            endsValue() -> edit(input + op)
            op == '-' && (last == null || last == '(' || last in "*/^") -> edit(input + op)
            last != null && last in "+-*/^" && input.length > 1 -> edit(input.dropLast(1) + op)
        }
    }

    // 只补键盘输入尚未关闭的括号，不做语法分析。
    private fun completed(): String = input + ")".repeat(
        (input.count { it == '(' } - input.count { it == ')' }).coerceAtLeast(0),
    )

    // 一元按键统一作用于当前整条表达式，避免自行解析最后一个操作数。
    private fun wrap(prefix: String, suffix: String) {
        val text = completed()
        if (runCatching { Eval.evaluate(text, angleDeg) }.isFailure) return
        edit(prefix + text + suffix)
    }

    private fun equals() {
        if (input.isBlank()) return
        val text = completed()
        try {
            val value = Eval.evaluate(text, angleDeg)
            val display = formatResult(value)
            record(text, display, angleDeg)
            expression = text
            result = display
            error = ""
            lastResult = value
            input = value.toString()
            undo.clear()
            justEvaluated = true
        } catch (e: CalcException) {
            error = e.message ?: "错误"
            result = "错误"
        }
    }

    private fun refresh() {
        expression = input
        error = ""
        if (input.isBlank()) {
            result = "0"
            return
        }
        try {
            result = formatResult(Eval.evaluate(completed(), angleDeg))
        } catch (_: CalcException) {
            // 输入尚未完成时保留上一帧的预览。
        }
    }
}
