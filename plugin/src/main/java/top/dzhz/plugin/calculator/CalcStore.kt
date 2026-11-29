package top.dzhz.plugin.calculator

import com.xjtu.toolbox.plugin.api.PluginContext

internal enum class CalcMode { Standard, Scientific }

/** 一个插件实例里共享的东西：两个页面（计算器、历史）看的是同一份状态。 */
internal class CalcStore(context: PluginContext) {
    val history = HistoryStore(context.dataDir())
    val state = CalcState(history::add)
    var mode = CalcMode.Standard
}
