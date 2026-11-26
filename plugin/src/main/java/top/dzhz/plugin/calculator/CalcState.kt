package top.dzhz.plugin.calculator

import java.math.BigDecimal
import java.math.MathContext

/**
 * 计算器的全部输入状态：一串记号 + 显示用的两行字。
 *
 * 每按一个键都会尽量「预演」一次求值，成功就把结果放到大字上；失败就保留上一次的结果，
 * 免得打到一半满屏「错误」。
 */
internal class CalcState(private val history: HistoryStore) {

    val tokens = mutableListOf<Tok>()

    var expression: String = ""
    var result: String = "0"
    var error: String = ""
    var justEvaluated = false
    var angleDeg = true
    var second = false

    private var memory: BigDecimal? = null
    private var lastResult: BigDecimal? = null

    val memoryBadge: String?
        get() = memory?.let { "M " + formatResult(it) }

    fun press(key: String) {
        if (key.length == 3 && key.startsWith("k:") && key[2] in '0'..'9') {
            digit(key[2])
            return
        }
        if (key.startsWith("f:")) {
            function(key.substring(2))
            return
        }
        when (key) {
            "k:." -> dot()
            "k:+" -> operator('+')
            "k:-" -> operator('-')
            "k:*" -> operator('×')
            "k:/" -> operator('÷')
            "k:=" -> equals()
            "k:ac" -> clearAll()
            "k:del" -> backspace()
            "k:neg" -> negate()
            "k:%" -> postfix(Tok.Percent)
            "k:!" -> postfix(Tok.Fact)
            "k:(" -> openParen()
            "k:)" -> closeParen()
            "k:sq" -> powerOf(2)
            "k:cube" -> powerOf(3)
            "k:pow" -> {
                if (endsAtom()) {
                    tokens.add(Tok.Op('^'))
                    refresh()
                }
            }

            "k:inv" -> reciprocal()
            "k:pi" -> constant("π")
            "k:e" -> constant("e")
            "m:mc" -> memory = null
            "m:mr" -> recall()
            "m:m+" -> memoryAdd(1)
            "m:m-" -> memoryAdd(-1)
            else -> return
        }
    }

    /** 从历史记录里把一条表达式放回来。 */
    fun fill(exprText: String) {
        val scanned = try {
            Scanner.scan(exprText)
        } catch (e: CalcException) {
            return
        }
        if (scanned.isEmpty()) return
        tokens.clear()
        tokens.addAll(scanned)
        justEvaluated = false
        refresh()
    }

    // ---- 按键实现 ----

    private fun lastTok(): Tok? = tokens.lastOrNull()

    private fun endsAtom(): Boolean {
        val t = lastTok() ?: return false
        return t is Tok.Num || t is Tok.Close || t is Tok.Const || t === Tok.Fact || t === Tok.Percent
    }

    private fun freshIfEvaluated() {
        if (justEvaluated) {
            tokens.clear()
            expression = ""
            justEvaluated = false
        }
    }

    private fun digit(d: Char) {
        freshIfEvaluated()
        val t = lastTok()
        if (t is Tok.Num) {
            when {
                t.text == "0" -> tokens[tokens.size - 1] = Tok.Num(d.toString())
                t.text == "-0" -> tokens[tokens.size - 1] = Tok.Num("-$d")
                t.text.length < 18 -> tokens[tokens.size - 1] = Tok.Num(t.text + d)
            }
            refresh()
            return
        }
        if (t != null && (t is Tok.Close || t is Tok.Const || t === Tok.Fact || t === Tok.Percent)) {
            tokens.add(Tok.Op('×'))
        }
        tokens.add(Tok.Num(d.toString()))
        refresh()
    }

    private fun dot() {
        freshIfEvaluated()
        val t = lastTok()
        if (t is Tok.Num) {
            if (!t.text.contains('.')) tokens[tokens.size - 1] = Tok.Num(t.text + ".")
        } else {
            if (t != null && (t is Tok.Close || t is Tok.Const || t === Tok.Fact || t === Tok.Percent)) {
                tokens.add(Tok.Op('×'))
            }
            tokens.add(Tok.Num("0."))
        }
        refresh()
    }

    private fun operator(c: Char) {
        if (justEvaluated) {
            val v = lastResult
            tokens.clear()
            if (v != null) tokens.add(Tok.Num(plainNumber(v)))
            justEvaluated = false
        }
        val t = lastTok() ?: return
        if (t is Tok.Op) {
            tokens[tokens.size - 1] = Tok.Op(c)
            refresh()
            return
        }
        if (t === Tok.Open) return
        tokens.add(Tok.Op(c))
        refresh()
    }

    private fun equals() {
        if (tokens.isEmpty()) return
        while (tokens.size > 1 && tokens.last() is Tok.Op) tokens.removeAt(tokens.size - 1)
        val missing = tokens.count { it === Tok.Open } - tokens.count { it === Tok.Close }
        repeat(maxOf(0, missing)) { tokens.add(Tok.Close) }
        val exprText = tokens.display()
        try {
            val v = Eval.evaluate(tokens, angleDeg)
            val text = formatResult(v)
            lastResult = v
            expression = exprText
            result = text
            error = ""
            history.add(exprText, text)
            tokens.clear()
            tokens.add(Tok.Num(plainNumber(v)))
            justEvaluated = true
        } catch (e: CalcException) {
            error = e.message ?: "错误"
            result = "错误"
        }
    }

    private fun clearAll() {
        tokens.clear()
        expression = ""
        result = "0"
        error = ""
        justEvaluated = false
        lastResult = null
    }

    private fun backspace() {
        if (justEvaluated) {
            clearAll()
            return
        }
        if (tokens.isEmpty()) return
        tokens.removeAt(tokens.size - 1)
        if (tokens.isNotEmpty() && tokens.last() is Tok.Fn) tokens.removeAt(tokens.size - 1)
        if (tokens.isNotEmpty() && tokens.last() is Tok.Op && tokens.size == 1) tokens.removeAt(tokens.size - 1)
        refresh()
    }

    private fun negate() {
        val t = lastTok()
        if (t is Tok.Num) {
            tokens[tokens.size - 1] = Tok.Num(if (t.text.startsWith("-")) t.text.substring(1) else "-" + t.text)
            refresh()
            return
        }
        if (tokens.isEmpty()) return
        tokens.add(Tok.Op('-'))
        refresh()
    }

    private fun postfix(tok: Tok) {
        if (!endsAtom()) return
        tokens.add(tok)
        refresh()
    }

    private fun openParen() {
        if (endsAtom()) tokens.add(Tok.Op('×'))
        tokens.add(Tok.Open)
        refresh()
    }

    private fun closeParen() {
        val missing = tokens.count { it === Tok.Open } - tokens.count { it === Tok.Close }
        if (missing <= 0) return
        val t = lastTok() ?: return
        if (t === Tok.Open || t is Tok.Op) return
        tokens.add(Tok.Close)
        refresh()
    }

    private fun powerOf(n: Int) {
        if (!endsAtom()) return
        tokens.add(Tok.Op('^'))
        tokens.add(Tok.Num(n.toString()))
        refresh()
    }

    /** 1/x：把刚输入的那一整个原子包进 1÷( ) 里。 */
    private fun reciprocal() {
        if (tokens.isEmpty()) return
        val end = tokens.size
        var start = -1
        val last = tokens[end - 1]
        if (last === Tok.Close) {
            var depth = 1
            var j = end - 2
            while (j >= 0) {
                if (tokens[j] === Tok.Close) depth++
                if (tokens[j] === Tok.Open) {
                    depth--
                    if (depth == 0) {
                        start = j
                        break
                    }
                }
                j--
            }
            if (start > 0 && tokens[start - 1] is Tok.Fn) start--
        } else {
            var j = end - 1
            while (j >= 0 && (tokens[j] === Tok.Fact || tokens[j] === Tok.Percent)) j--
            if (j >= 0 && (tokens[j] is Tok.Num || tokens[j] is Tok.Const)) start = j
        }
        if (start < 0) return
        val atom = tokens.subList(start, end).toList()
        repeat(end - start) { tokens.removeAt(start) }
        val wrapped = mutableListOf<Tok>()
        wrapped.add(Tok.Num("1"))
        wrapped.add(Tok.Op('÷'))
        wrapped.add(Tok.Open)
        wrapped.addAll(atom)
        wrapped.add(Tok.Close)
        tokens.addAll(start, wrapped)
        refresh()
    }

    private fun constant(name: String) {
        if (endsAtom()) tokens.add(Tok.Op('×'))
        tokens.add(Tok.Const(name))
        refresh()
    }

    private fun function(name: String) {
        if (endsAtom()) tokens.add(Tok.Op('×'))
        tokens.add(Tok.Fn(name))
        tokens.add(Tok.Open)
        refresh()
    }

    private fun memoryAdd(sign: Int) {
        val v = try {
            if (tokens.isEmpty()) lastResult ?: return else Eval.evaluate(tokens, angleDeg)
        } catch (e: CalcException) {
            lastResult ?: return
        }
        memory = (memory ?: BigDecimal.ZERO).add(if (sign > 0) v else v.negate(), MathContext.DECIMAL64)
    }

    private fun recall() {
        val m = memory ?: return
        if (endsAtom()) tokens.add(Tok.Op('×'))
        tokens.add(Tok.Num(plainNumber(m)))
        refresh()
    }

    /** 重新算一遍预览。算不出来不算错，保留上一帧的结果。 */
    private fun refresh() {
        expression = tokens.display()
        if (tokens.isEmpty()) {
            result = "0"
            error = ""
            return
        }
        try {
            result = formatResult(Eval.evaluate(tokens, angleDeg))
            error = ""
        } catch (e: CalcException) {
            // 表达式还没写完，保持上一个结果
        }
    }
}
