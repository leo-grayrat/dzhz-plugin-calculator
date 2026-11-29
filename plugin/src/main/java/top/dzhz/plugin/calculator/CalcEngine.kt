package top.dzhz.plugin.calculator

import com.ezylang.evalex.EvaluationException
import com.ezylang.evalex.Expression
import com.ezylang.evalex.config.ExpressionConfiguration
import com.ezylang.evalex.config.MapBasedFunctionDictionary
import com.ezylang.evalex.data.EvaluationValue
import com.ezylang.evalex.functions.AbstractFunction
import com.ezylang.evalex.functions.FunctionParameter
import com.ezylang.evalex.functions.basic.FactFunction
import com.ezylang.evalex.operators.OperatorIfc
import com.ezylang.evalex.parser.Token
import java.math.BigDecimal
import java.math.MathContext

internal class CalcException(message: String) : Exception(message)

internal object Eval {
    const val MAX_LENGTH = 512
    private val degrees = configuration(true)
    private val radians = configuration(false)

    private fun configuration(deg: Boolean): ExpressionConfiguration {
        val standard = ExpressionConfiguration.defaultConfiguration().functionDictionary
        val functions = MapBasedFunctionDictionary()
        for (name in listOf("ABS", "LOG", "LOG10", "SQRT", "ROUND", "FLOOR", "CEILING")) {
            functions.addFunction(name, standard.getFunction(name))
        }
        for (name in listOf("SIN", "COS", "TAN", "ASIN", "ACOS", "ATAN")) {
            functions.addFunction(name, standard.getFunction(if (deg) name else name + "R"))
        }
        functions.addFunction("FACT", CheckedFactorial())
        functions.addFunction("CBRT", CubeRoot())
        return ExpressionConfiguration.builder()
            .functionDictionary(functions)
            .mathContext(MathContext.DECIMAL128)
            .powerOfPrecedence(OperatorIfc.OPERATOR_PRECEDENCE_POWER_HIGHER)
            .maxRecursionDepth(1000)
            .arraysAllowed(false)
            .structuresAllowed(false)
            .build()
    }

    fun evaluate(expression: String, deg: Boolean): BigDecimal {
        if (expression.isBlank()) throw CalcException("还没输入")
        if (expression.length > MAX_LENGTH) throw CalcException("表达式太长")
        return try {
            val value = Expression(expression, if (deg) degrees else radians).evaluate()
            if (!value.isNumberValue) throw CalcException("结果不是数字")
            value.numberValue ?: throw CalcException("结果不是数字")
        } catch (e: CalcException) {
            throw e
        } catch (e: Exception) {
            throw CalcException(e.message ?: "表达式有误")
        }
    }
}

// EvalEx 的 FACT 会将小数截断为整数；保持原计算器的非负整数限制，计算仍交给库。
@FunctionParameter(name = "base")
private class CheckedFactorial : FactFunction() {
    override fun evaluate(
        expression: Expression, functionToken: Token, vararg parameterValues: EvaluationValue,
    ): EvaluationValue {
        val n = parameterValues[0].numberValue ?: throw EvaluationException(functionToken, "阶乘要整数")
        if (n.signum() < 0 || n > BigDecimal(1000) || n.stripTrailingZeros().scale() > 0) {
            throw EvaluationException(functionToken, "阶乘需要 0 到 1000 的整数")
        }
        return super.evaluate(expression, functionToken, *parameterValues)
    }
}

@FunctionParameter(name = "value")
private class CubeRoot : AbstractFunction() {
    override fun evaluate(
        expression: Expression, functionToken: Token, vararg parameterValues: EvaluationValue,
    ): EvaluationValue = expression.convertDoubleValue(Math.cbrt(parameterValues[0].numberValue.toDouble()))
}

internal fun formatResult(value: BigDecimal): String {
    val rounded = value.round(MathContext(12, java.math.RoundingMode.HALF_EVEN)).stripTrailingZeros()
    if (rounded.signum() == 0) return "0"
    val magnitude = rounded.abs()
    return if (magnitude >= BigDecimal("1E12") || magnitude < BigDecimal("1E-9")) {
        rounded.toString()
    } else {
        rounded.toPlainString()
    }
}
