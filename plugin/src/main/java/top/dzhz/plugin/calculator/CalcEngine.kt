package top.dzhz.plugin.calculator

import ch.obermuhlner.math.big.BigDecimalMath
import com.ezylang.evalex.EvaluationException
import com.ezylang.evalex.Expression
import com.ezylang.evalex.config.ExpressionConfiguration
import com.ezylang.evalex.config.MapBasedFunctionDictionary
import com.ezylang.evalex.config.MapBasedOperatorDictionary
import com.ezylang.evalex.data.EvaluationValue
import com.ezylang.evalex.functions.AbstractFunction
import com.ezylang.evalex.functions.FunctionParameter
import com.ezylang.evalex.functions.FunctionIfc
import com.ezylang.evalex.functions.basic.FactFunction
import com.ezylang.evalex.operators.OperatorIfc
import com.ezylang.evalex.operators.InfixOperator
import com.ezylang.evalex.operators.arithmetic.InfixPowerOfOperator
import com.ezylang.evalex.parser.Token
import java.math.BigDecimal
import java.math.MathContext

internal class CalcException(message: String) : Exception(message)

internal object Eval {
    const val MAX_LENGTH = 512
    private val degrees = configuration(true)
    private val radians = configuration(false)

    private fun configuration(deg: Boolean): ExpressionConfiguration {
        val defaults = ExpressionConfiguration.defaultConfiguration()
        val standard = defaults.functionDictionary
        val operators = MapBasedOperatorDictionary()
        for (name in listOf("+", "-")) {
            operators.addOperator(name, defaults.operatorDictionary.getPrefixOperator(name))
        }
        for (name in listOf("+", "-", "*", "/", "%")) {
            operators.addOperator(name, defaults.operatorDictionary.getInfixOperator(name))
        }
        operators.addOperator("^", DecimalPower())
        val functions = MapBasedFunctionDictionary()
        for (name in listOf("ABS", "LOG", "LOG10")) {
            functions.addFunction(name, standard.getFunction(name))
        }
        for (name in listOf("SIN", "COS", "ASIN", "ACOS", "ATAN")) {
            functions.addFunction(name, standard.getFunction(if (deg) name else name + "R"))
        }
        functions.addFunction("TAN", CheckedTangent(deg, standard.getFunction(if (deg) "TAN" else "TANR")))
        functions.addFunction("FACT", CheckedFactorial())
        functions.addFunction("SQRT", SquareRoot())
        functions.addFunction("CBRT", CubeRoot())
        return ExpressionConfiguration.builder()
            .functionDictionary(functions)
            .operatorDictionary(operators)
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
            val parsed = Expression(expression, if (deg) degrees else radians)
            // 使用 EvalEx 已解析的节点，只允许数学字面量与常量，禁止字符串参与运算。
            for (node in parsed.allASTNodes) {
                val token = node.token
                if (token.type == Token.TokenType.STRING_LITERAL ||
                    (token.type == Token.TokenType.VARIABLE_OR_CONSTANT &&
                        !token.value.equals("PI", true) && !token.value.equals("E", true))) {
                    throw CalcException("仅支持数字、PI、E 和数学函数")
                }
            }
            val value = parsed.evaluate()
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

// 仅做定义域检查，正切求值仍由 EvalEx 完成。
@FunctionParameter(name = "value")
private class CheckedTangent(private val degrees: Boolean, private val delegate: FunctionIfc) : AbstractFunction() {
    override fun evaluate(
        expression: Expression, functionToken: Token, vararg parameterValues: EvaluationValue,
    ): EvaluationValue {
        val angle = parameterValues[0].numberValue.toDouble()
        val radians = if (degrees) Math.toRadians(angle) else angle
        if (kotlin.math.abs(Math.cos(radians)) < 1e-12) {
            throw EvaluationException(functionToken, "正切不存在")
        }
        return delegate.evaluate(expression, functionToken, *parameterValues)
    }
}

// EvalEx 3.8.0 的负指数倒数使用固定小数位数，改由 big-math 求值。
// 继承库的运算符优先级，保留右结合；限制极端输入，避免高精度运算无限扩大。
@InfixOperator(precedence = OperatorIfc.OPERATOR_PRECEDENCE_POWER, leftAssociative = false)
private class DecimalPower : InfixPowerOfOperator() {
    override fun evaluate(
        expression: Expression, operatorToken: Token, vararg operands: EvaluationValue,
    ): EvaluationValue {
        if (operands.any { !it.isNumberValue }) {
            throw EvaluationException.ofUnsupportedDataTypeInOperation(operatorToken)
        }
        val base = operands[0].numberValue
        val exponent = operands[1].numberValue
        checkMagnitude(base, operatorToken)
        if (exponent.abs() > BigDecimal(10000)) {
            throw EvaluationException(operatorToken, "指数绝对值不能超过 10000")
        }
        return expression.convertValue(BigDecimalMath.pow(base, exponent, expression.configuration.mathContext))
    }
}

@FunctionParameter(name = "value", nonNegative = true)
private class SquareRoot : AbstractFunction() {
    override fun evaluate(
        expression: Expression, functionToken: Token, vararg parameterValues: EvaluationValue,
    ): EvaluationValue = expression.convertValue(
        scaledRoot(parameterValues[0].numberValue, 2, expression.configuration.mathContext, functionToken),
    )
}

@FunctionParameter(name = "value")
private class CubeRoot : AbstractFunction() {
    override fun evaluate(
        expression: Expression, functionToken: Token, vararg parameterValues: EvaluationValue,
    ): EvaluationValue {
        val value = parameterValues[0].numberValue
        val root = scaledRoot(value.abs(), 3, expression.configuration.mathContext, functionToken)
        return expression.convertValue(if (value.signum() < 0) root.negate() else root)
    }
}

// 将输入缩放到正常数量级，避免 big-math 使用 Double 初值时下溢。
// Android 12（minSdk 31）没有 BigDecimal.sqrt，复用已有依赖处理两种根。
private fun scaledRoot(value: BigDecimal, degree: Int, context: MathContext, token: Token): BigDecimal {
    if (value.signum() == 0) return BigDecimal.ZERO
    checkMagnitude(value, token)
    val shift = Math.floorDiv(BigDecimalMath.exponent(value), degree)
    val normalized = value.scaleByPowerOfTen(-degree * shift)
    val root = if (degree == 2) BigDecimalMath.sqrt(normalized, context)
        else BigDecimalMath.root(normalized, BigDecimal(degree), context)
    return root.scaleByPowerOfTen(shift)
}

private fun checkMagnitude(value: BigDecimal, token: Token) {
    if (value.signum() != 0 && kotlin.math.abs(value.precision().toLong() - value.scale()) > 10000) {
        throw EvaluationException(token, "数值量级超出计算范围")
    }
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
