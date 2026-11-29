package top.dzhz.plugin.calculator

import com.xjtu.toolbox.plugin.api.PluginTool
import org.json.JSONObject

/**
 * 小岱工具：把一句数学表达式算出来。用的是计算器同一个内核。
 *
 * 三角函数的角度 / 弧度是个必须说清楚的事：不传 `angle` 就跟随界面上那个 DEG/RAD 开关，
 * 传了就按传的算；只要表达式里用了三角函数，结果后面会注明这次用的是哪一种。
 */
internal class CalcTool(private val store: CalcStore) : PluginTool {

    override fun name(): String = "calc"

    override fun execute(argsJson: String): String {
        val args = try {
            JSONObject(argsJson.ifBlank { "{}" })
        } catch (e: Exception) {
            JSONObject()
        }
        val expression = args.optString("expression")
        if (expression.isBlank()) return "缺少 expression 参数"

        val deg = when (args.optString("angle").trim().lowercase()) {
            "", "auto" -> store.state.angleDeg
            "deg", "degree", "degrees", "角度", "角度制" -> true
            "rad", "radian", "radians", "弧度", "弧度制" -> false
            else -> return "angle 只能是 deg（角度制）或 rad（弧度制）"
        }

        return try {
            val tokens = Scanner.scan(expression)
            if (tokens.isEmpty()) return "expression 是空的"
            val value = Eval.evaluate(tokens, deg)
            buildString {
                append(tokens.display())
                append(" = ")
                append(formatResult(value))
                if (tokens.any { it is Tok.Fn && it.name in ANGLE_FNS }) {
                    append(if (deg) "（角度制）" else "（弧度制）")
                }
            }
        } catch (e: CalcException) {
            "算不出来：" + (e.message ?: "表达式有误")
        }
    }

    private companion object {
        /** 这些函数吃 / 吐的角度受 DEG / RAD 影响。 */
        val ANGLE_FNS = setOf("sin", "cos", "tan", "asin", "acos", "atan")
    }
}
