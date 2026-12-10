package io.github.zzzyyylllty.sertraline.util

import com.google.common.base.Strings
import io.github.zzzyyylllty.sertraline.data.Action
import org.bukkit.Color
import com.cryptomorin.xseries.XItemStack
import java.util.*

class ComplexTypeHelper(val input: Any?) {
    /**
     * Script lines given either as a list or as a single (possibly multi-line) string. A scalar used to be
     * dropped by the list cast, which turned `condition: "..."` into "no condition" - the action then ran
     * unconditionally.
     */
    private fun asLines(raw: Any?): List<String>? = when (raw) {
        null -> null
        is List<*> -> raw.mapNotNull { it?.toString() }
        is String -> raw.textLines().ifEmpty { null }
        else -> listOf(raw.toString())
    }

    fun getAsActions(): Map<String, List<Action>>? {
        val content = input as? Map<*,*> ?: return null

        val actions = LinkedHashMap<String, List<Action>>()
        content.forEach {
            val rawList = (it.value as? List<*>)?.filterIsInstance<Map<*, *>>()
            val list = mutableListOf<Action>()
            rawList?.forEach { it ->
                list.add(Action(
                    asLines(it["condition"]),
                    it["async"] as? Boolean?,
                    asLines(it["kether"]),
                    it["javascript"] as? String?,
                    it["jexl"] as? String?,
                    it["fluxon"] as? String?,
                    it["graaljs"] as? String?,
                    asLines(it["mythic"])
                    // it["kotlinscript"] as? String?,
                ))
            }
            actions[it.key.toString()] = list
        }
        return actions
    }
    fun parseColor(): Color? {
        var str = input.toString()
        if (Strings.isNullOrEmpty(str)) return null
        val rgb = str!!.replace(" ", "").split(',')
        if (rgb.size == 3) {
            return Color.fromRGB(
                    rgb[0].toInt(),
                    rgb[1].toInt(),
                    rgb[2].toInt(),
            )
        }
        // If we read a number that starts with 0x, SnakeYAML has already converted it to base-10
        try {
            return Color.fromRGB(str.toInt())
        } catch (ignored: NumberFormatException) {
        }
        // Trim any prefix, parseInt only accepts digits
        if (str.startsWith("#")) {
            str = str.substring(1)
        }
        return try {
            Color.fromRGB(str.toInt(16))
        } catch (e: NumberFormatException) {
            null
        }
    }


}

fun Any.toBooleanTolerance(): Boolean {
    return when (this) {
        is Boolean -> this
        is Int -> this > 0
        is String -> this.lowercase() == "true" || this == "1"
        is Double -> this > 0.0
        is Float -> this > 0.0
        is Byte -> (this == 1.toByte())
        is Short -> this > 0
        is Long -> this > 0
        else -> this.toString().toBooleanStrictOrNull() ?: false
    }
}