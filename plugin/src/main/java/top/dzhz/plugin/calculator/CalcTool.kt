package top.dzhz.plugin.calculator

import com.xjtu.toolbox.plugin.api.PluginTool
import org.json.JSONObject

/** 小岱工具：把一句数学表达式算出来。用的是计算器同一个内核。 */
internal class CalcTool(private val store: CalcStore) : PluginTool {

    override fun name(): String = "calc"

    override fun execute(argsJson: String): String {
        val expression = try {
            JSONObject(argsJson.ifBlank { "{}" }).optString("expression")
        } catch (e: Exception) {
            ""
        }
        if (expression.isBlank()) return "缺少 expression 参数"
        return try {
            val tokens = Scanner.scan(expression)
            if (tokens.isEmpty()) return "expression 是空的"
            val value = Eval.evaluate(tokens, store.state.angleDeg)
            tokens.display() + " = " + formatResult(value)
        } catch (e: CalcException) {
            "算不出来：" + (e.message ?: "表达式有误")
        }
    }
}
