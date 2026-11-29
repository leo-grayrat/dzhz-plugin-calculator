package top.dzhz.plugin.calculator

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal class HistoryEntry(val expr: String, val result: String, val at: Long, val angleDeg: Boolean? = null)

/** 历史记录，存在插件自己的 dataDir 里，覆盖安装不丢。 */
internal class HistoryStore(dir: String) {

    private val file = File(dir, "history.json")
    private val items = mutableListOf<HistoryEntry>()

    init {
        load()
    }

    fun list(): List<HistoryEntry> = items

    fun add(expr: String, result: String, angleDeg: Boolean) {
        if (expr.isBlank() || result.isBlank()) return
        items.add(0, HistoryEntry(expr, result, System.currentTimeMillis(), angleDeg))
        while (items.size > LIMIT) items.removeAt(items.size - 1)
        save()
    }

    fun clear() {
        items.clear()
        save()
    }

    private fun load() {
        try {
            if (!file.isFile) return
            val arr = JSONArray(file.readText())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                items.add(HistoryEntry(o.optString("expr"), o.optString("result"), o.optLong("at"),
                    if (o.has("angleDeg") && !o.isNull("angleDeg")) o.optBoolean("angleDeg") else null))
            }
        } catch (e: Exception) {
            // 文件坏了就当没有历史，不影响用
        }
    }

    private fun save() {
        try {
            val arr = JSONArray()
            for (item in items) {
                arr.put(
                    JSONObject()
                        .put("expr", item.expr)
                        .put("result", item.result)
                        .put("at", item.at)
                        .put("angleDeg", item.angleDeg ?: JSONObject.NULL),
                )
            }
            file.writeText(arr.toString())
        } catch (e: Exception) {
            // 存不进去也不该让计算器崩
        }
    }

    private companion object {
        const val LIMIT = 100
    }
}
