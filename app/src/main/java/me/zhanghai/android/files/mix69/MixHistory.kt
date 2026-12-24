package me.zhanghai.android.files.mix69

import org.json.JSONArray

/** Folders that were visited and files that were opened, newest first (side panel > History). */
object MixHistory {
    private const val MAX = 200
    private var cache: ArrayList<String>? = null

    fun list(): List<String> = all().toList()

    private fun all(): ArrayList<String> = cache ?: ArrayList<String>().also { l ->
        runCatching {
            val a = JSONArray(MixPrefs.str("history", "[]"))
            for (i in 0 until a.length()) l.add(a.getString(i))
        }
        cache = l
    }

    fun add(path: String) {
        if (!MixPrefs.drawerHistory) return
        val l = all()
        if (l.firstOrNull() == path) return
        l.remove(path)
        l.add(0, path)
        while (l.size > MAX) l.removeAt(l.size - 1)
        MixPrefs.putStr("history", JSONArray(l).toString())
    }

    fun remove(path: String) {
        all().remove(path)
        MixPrefs.putStr("history", JSONArray(all()).toString())
    }

    fun clear() {
        cache = ArrayList()
        MixPrefs.putStr("history", null)
    }
}
