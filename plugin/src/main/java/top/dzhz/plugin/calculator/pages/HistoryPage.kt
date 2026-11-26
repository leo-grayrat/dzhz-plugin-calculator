package top.dzhz.plugin.calculator.pages

import com.xjtu.toolbox.plugin.api.PluginPage
import com.xjtu.toolbox.plugin.api.UiButtonNode
import com.xjtu.toolbox.plugin.api.UiButtonStyle
import com.xjtu.toolbox.plugin.api.UiColumnNode
import com.xjtu.toolbox.plugin.api.UiDividerNode
import com.xjtu.toolbox.plugin.api.UiEmptyNode
import com.xjtu.toolbox.plugin.api.UiListItemNode
import com.xjtu.toolbox.plugin.api.UiNode
import com.xjtu.toolbox.plugin.api.UiTextNode
import com.xjtu.toolbox.plugin.api.UiTextStyle
import top.dzhz.plugin.calculator.CalcStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 历史记录页：点一条就把表达式放回计算器，清空要连点两次。 */
internal class HistoryPage(private val store: CalcStore) : PluginPage() {

    private var confirmClear = false

    override fun id(): String = "history"

    override fun onResume() {
        confirmClear = false
        invalidate()
    }

    override fun onAction(actionId: String, value: String?) {
        when {
            actionId == "h:clear" -> {
                if (confirmClear) {
                    store.history.clear()
                    confirmClear = false
                } else {
                    confirmClear = true
                }
            }

            actionId.startsWith("h:fill:") -> {
                val index = actionId.removePrefix("h:fill:").toIntOrNull() ?: return
                val entry = store.history.list().getOrNull(index) ?: return
                store.state.fill(entry.expr)
                confirmClear = false
            }

            else -> return
        }
        invalidate()
    }

    override fun render(): UiNode {
        val items = store.history.list()
        val children = mutableListOf<UiNode>()
        if (items.isEmpty()) {
            children.add(UiEmptyNode("还没有历史记录", "在计算器里按 = 就会记一条"))
        } else {
            children.add(
                UiTextNode("最近 ${items.size} 条，点一条放回计算器", style = UiTextStyle.Caption, secondary = true),
            )
            items.forEachIndexed { index, entry ->
                children.add(
                    UiListItemNode(
                        title = entry.result,
                        subtitle = entry.expr,
                        trailing = timeText(entry.at),
                        actionId = "h:fill:$index",
                    ),
                )
            }
            children.add(UiDividerNode())
            children.add(
                UiButtonNode(
                    label = if (confirmClear) "再点一次确认清空" else "清空历史",
                    actionId = "h:clear",
                    style = UiButtonStyle.Plain,
                    fillWidth = true,
                ),
            )
        }
        return UiColumnNode(children, spacingDp = 6)
    }

    private fun timeText(at: Long): String =
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(at))
}
