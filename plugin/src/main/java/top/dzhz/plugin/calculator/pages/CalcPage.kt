package top.dzhz.plugin.calculator.pages

import com.xjtu.toolbox.plugin.api.PluginPage
import com.xjtu.toolbox.plugin.api.UiAlign
import com.xjtu.toolbox.plugin.api.UiBadgeNode
import com.xjtu.toolbox.plugin.api.UiBadgeTone
import com.xjtu.toolbox.plugin.api.UiButtonNode
import com.xjtu.toolbox.plugin.api.UiButtonStyle
import com.xjtu.toolbox.plugin.api.UiCardNode
import com.xjtu.toolbox.plugin.api.UiColumnNode
import com.xjtu.toolbox.plugin.api.UiFillWidthNode
import com.xjtu.toolbox.plugin.api.UiGridNode
import com.xjtu.toolbox.plugin.api.UiNode
import com.xjtu.toolbox.plugin.api.UiRichTextNode
import com.xjtu.toolbox.plugin.api.UiRowNode
import com.xjtu.toolbox.plugin.api.UiScrollRowNode
import com.xjtu.toolbox.plugin.api.UiTextColor
import com.xjtu.toolbox.plugin.api.UiTextNode
import com.xjtu.toolbox.plugin.api.UiTextSpan
import com.xjtu.toolbox.plugin.api.UiTextStyle
import com.xjtu.toolbox.plugin.api.UiWeightNode
import top.dzhz.plugin.calculator.CalcMode
import top.dzhz.plugin.calculator.CalcState
import top.dzhz.plugin.calculator.CalcStore

/** 计算器主页面：显示区 + 模式切换 + 键盘。科学模式多一条函数条和一行记忆键。 */
internal class CalcPage(private val store: CalcStore) : PluginPage() {

    override fun id(): String = "calc"

    override fun onResume() {
        // 从历史页回填过表达式的话，切回来要重画
        invalidate()
    }

    override fun onAction(actionId: String, value: String?) {
        when (actionId) {
            "mode:std" -> store.mode = CalcMode.Standard
            "mode:sci" -> store.mode = CalcMode.Scientific
            "angle" -> store.state.angleDeg = !store.state.angleDeg
            "second" -> store.state.second = !store.state.second
            else -> store.state.press(actionId)
        }
        invalidate()
    }

    override fun render(): UiNode {
        val children = mutableListOf<UiNode>()
        children.add(displayCard(store.state))
        children.add(modeRow(store.mode))
        if (store.mode == CalcMode.Scientific) {
            children.add(functionStrip(store.state))
            children.add(memoryRow(store.state))
        }
        children.add(keypad())
        return UiColumnNode(children, spacingDp = 10)
    }

    private fun displayCard(state: CalcState): UiNode {
        val status = mutableListOf<UiNode>()
        state.memoryBadge?.let { status.add(UiBadgeNode(it, UiBadgeTone.Accent)) }
        if (state.second) status.add(UiBadgeNode("2nd", UiBadgeTone.Neutral))
        status.add(
            UiButtonNode(
                label = if (state.angleDeg) "DEG" else "RAD",
                actionId = "angle",
                style = UiButtonStyle.Plain,
            ),
        )
        val lines = listOf(
            UiRowNode(status, spacingDp = 8, horizontal = UiAlign.End, vertical = UiAlign.Center),
            expressionNode(state.expression),
            UiTextNode(
                text = state.result,
                style = resultStyle(state.result),
                bold = true,
                maxLines = 1,
                color = if (state.error.isNotBlank()) UiTextColor.Error else null,
            ),
        )
        return UiCardNode(
            child = UiFillWidthNode(UiColumnNode(lines, spacingDp = 6, alignment = UiAlign.End)),
            paddingDp = 18,
        )
    }

    /** 表达式拆成「数字」和「运算符 / 函数名」两种颜色，一眼能看出算到哪。 */
    private fun expressionNode(expr: String): UiNode {
        if (expr.isBlank()) {
            return UiTextNode(" ", style = UiTextStyle.Caption, secondary = true)
        }
        val text = if (expr.length > 42) "…" + expr.takeLast(41) else expr
        val spans = TOKEN_RE.findAll(text).map { match ->
            val token = match.value
            val number = token.first().isDigit() || token.first() == '.'
            UiTextSpan(token, color = if (number) null else UiTextColor.Secondary)
        }.toList()
        return UiRichTextNode(spans = spans, style = UiTextStyle.Caption)
    }

    private fun modeRow(mode: CalcMode): UiNode = UiRowNode(
        children = listOf(
            UiButtonNode(
                "标准",
                "mode:std",
                if (mode == CalcMode.Standard) UiButtonStyle.Tonal else UiButtonStyle.Plain,
            ),
            UiButtonNode(
                "科学",
                "mode:sci",
                if (mode == CalcMode.Scientific) UiButtonStyle.Tonal else UiButtonStyle.Plain,
            ),
        ),
        spacingDp = 8,
    )

    private fun functionStrip(state: CalcState): UiNode {
        val keys = if (state.second) SECOND_KEYS else NORMAL_KEYS
        return UiScrollRowNode(
            children = keys.map { UiButtonNode(it.label, it.action, UiButtonStyle.Tonal) },
            spacingDp = 8,
        )
    }

    private fun memoryRow(state: CalcState): UiNode {
        val keys = listOf(
            Key("2nd", "second"),
            Key(if (state.angleDeg) "DEG" else "RAD", "angle"),
            Key("MC", "m:mc"),
            Key("MR", "m:mr"),
            Key("M+", "m:m+"),
            Key("M−", "m:m-"),
        )
        return UiRowNode(
            children = keys.map {
                UiWeightNode(1f, UiButtonNode(it.label, it.action, UiButtonStyle.Tonal, fillWidth = true))
            },
            spacingDp = 6,
        )
    }

    private fun keypad(): UiNode = UiGridNode(
        columns = 4,
        children = listOf(
            key("AC", "k:ac"), key("⌫", "k:del"), key("÷100", "k:%"), key("÷", "k:/", true),
            key("7", "k:7"), key("8", "k:8"), key("9", "k:9"), key("×", "k:*", true),
            key("4", "k:4"), key("5", "k:5"), key("6", "k:6"), key("−", "k:-", true),
            key("1", "k:1"), key("2", "k:2"), key("3", "k:3"), key("+", "k:+", true),
            key("±", "k:neg"), key("0", "k:0"), key(".", "k:."), key("=", "k:=", true),
        ),
    )

    private fun key(label: String, action: String, filled: Boolean = false) = UiButtonNode(
        label = label,
        actionId = action,
        style = if (filled) UiButtonStyle.Filled else UiButtonStyle.Tonal,
        fillWidth = true,
    )

    private fun resultStyle(text: String): UiTextStyle = when {
        text.length <= 8 -> UiTextStyle.Display
        text.length <= 14 -> UiTextStyle.Title
        else -> UiTextStyle.Body
    }

    private class Key(val label: String, val action: String)

    private companion object {
        val TOKEN_RE = Regex("[0-9.]+|[^0-9.]+")

        val NORMAL_KEYS = listOf(
            Key("sin", "f:SIN("), Key("cos", "f:COS("), Key("tan", "f:TAN("),
            Key("ln", "f:LOG("), Key("log₁₀", "f:LOG10("), Key("√", "f:SQRT("),
            Key("x²", "k:sq"), Key("xʸ", "k:pow"), Key("1/x", "k:inv"), Key("n!", "k:!"),
            Key("π", "k:pi"), Key("e", "k:e"), Key("(", "k:("), Key(")", "k:)"),
        )

        val SECOND_KEYS = listOf(
            Key("asin", "f:ASIN("), Key("acos", "f:ACOS("), Key("atan", "f:ATAN("),
            Key("eˣ", "f:E^("), Key("10ˣ", "f:10^("), Key("∛", "f:CBRT("),
            Key("x³", "k:cube"), Key("xʸ", "k:pow"), Key("1/x", "k:inv"), Key("n!", "k:!"),
            Key("π", "k:pi"), Key("e", "k:e"), Key("(", "k:("), Key(")", "k:)"),
        )
    }
}
