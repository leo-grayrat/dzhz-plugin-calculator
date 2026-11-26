package top.dzhz.plugin.calculator

import com.xjtu.toolbox.plugin.api.Plugin
import com.xjtu.toolbox.plugin.api.PluginContext
import com.xjtu.toolbox.plugin.api.PluginEntry
import com.xjtu.toolbox.plugin.api.PluginPage
import com.xjtu.toolbox.plugin.api.PluginTool
import top.dzhz.plugin.calculator.pages.CalcPage
import top.dzhz.plugin.calculator.pages.HistoryPage

/** plugin.json 里 dex.entryClass 指向这个类，必须有无参构造。 */
class CalcPlugin : PluginEntry {
    override fun create(context: PluginContext): Plugin = Impl(context)
}

private class Impl(context: PluginContext) : Plugin {

    private val store = CalcStore(context)
    private val pageList: List<PluginPage> = listOf(CalcPage(store), HistoryPage(store))
    private val toolList: List<PluginTool> = listOf(CalcTool(store))

    override fun pages(): List<PluginPage> = pageList

    override fun tools(): List<PluginTool> = toolList
}
