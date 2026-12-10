package io.github.zzzyyylllty.sertraline.hook

import ink.ptms.chemdah.api.event.InferItemHookEvent
import ink.ptms.chemdah.core.quest.selector.DataMatch
import ink.ptms.chemdah.core.quest.selector.Flags
import ink.ptms.chemdah.core.quest.selector.InferItem
import ink.ptms.chemdah.taboolib.module.kether.action.transform.CheckType
import ink.ptms.chemdah.util.asInt
import io.github.zzzyyylllty.sertraline.Sertraline
import io.github.zzzyyylllty.sertraline.Sertraline._api
import io.github.zzzyyylllty.sertraline.api.SertralineAPI
import io.github.zzzyyylllty.sertraline.api.SertralineItemAPI
import io.github.zzzyyylllty.sertraline.debugMode.devLog
import io.github.zzzyyylllty.sertraline.function.data.getSertralineId
import io.github.zzzyyylllty.sertraline.util.ItemTagUtil.parseMapNBT
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.ItemMeta
import taboolib.common.LifeCycle
import taboolib.common.platform.Ghost
import taboolib.common.platform.event.SubscribeEvent
import taboolib.module.kether.inferType
import taboolib.module.nms.getItemTag

@Ghost
@SubscribeEvent
fun chemdahItemHook(e: InferItemHookEvent) {
    when (e.id.lowercase()) {
        "sertraline", "depaz" -> {
            e.itemClass = ItemSertraline::class.java
        }
    }
}

class ItemSertraline(material: String, flags: List<Flags>, data: List<DataMatch>) : InferItem.Item(material, flags, data) {

    fun ItemStack.sID(): String {
        return this.getSertralineId() ?: "@vanilla"
    }

    /**
     * Numeric comparison for var/val matches. A missing or non-numeric side is "no match": it used to be
     * `"null".toDouble()`, which threw out of Chemdah's matcher for every item lacking the key.
     */
    private fun compareNumbers(value: Any?, expected: Any?, test: (Double, Double) -> Boolean): Boolean {
        val left = (value as? Number)?.toDouble() ?: value?.toString()?.toDoubleOrNull() ?: return false
        val right = (expected as? Number)?.toDouble() ?: expected?.toString()?.toDoubleOrNull() ?: return false
        return test(left, right)
    }

    override fun match(item: ItemStack): Boolean {
        return matchType(item.sID()) && matchMetaData(item)
    }

    override fun matchMetaData(item: ItemStack, itemMeta: ItemMeta?, dataMatch: DataMatch): Boolean {
        val key = dataMatch.key
        val matchValue = dataMatch.value
        val type = dataMatch.type
        return if (key.startsWith("var.")) {
            val tag = item.clone().getItemTag(true)
            val vars = tag["sertraline_data"]?.parseMapNBT()
            val value = vars?.get(key.substring("var.".length))
            when (type) {
                CheckType.EQUALS -> value == matchValue
                CheckType.EQUALS_NOT -> value != matchValue
                CheckType.EQUALS_NO_INFER -> value != matchValue
                CheckType.EQUALS_MEMORY -> value === matchValue
                CheckType.EQUALS_IGNORE_CASE -> value.toString().equals(matchValue.toString(), true)
                CheckType.GT -> compareNumbers(value, matchValue) { a, b -> a > b }
                CheckType.GTE -> compareNumbers(value, matchValue) { a, b -> a >= b }
                CheckType.LT -> compareNumbers(value, matchValue) { a, b -> a < b }
                CheckType.LTE -> compareNumbers(value, matchValue) { a, b -> a <= b }
                CheckType.CONTAINS -> value.toString().contains(matchValue.toString())
                CheckType.IN -> (matchValue as? List<*>?)?.contains(value) ?: false
            }
        } else if (key.startsWith("val.")) {
            val value = Sertraline.api().getValItemStack(item, key.substring("val.".length), null)
            when (type) {
                CheckType.EQUALS -> value == matchValue
                CheckType.EQUALS_NOT -> value != matchValue
                CheckType.EQUALS_NO_INFER -> value != matchValue
                CheckType.EQUALS_MEMORY -> value === matchValue
                CheckType.EQUALS_IGNORE_CASE -> value.toString().equals(matchValue.toString(), true)
                CheckType.GT -> compareNumbers(value, matchValue) { a, b -> a > b }
                CheckType.GTE -> compareNumbers(value, matchValue) { a, b -> a >= b }
                CheckType.LT -> compareNumbers(value, matchValue) { a, b -> a < b }
                CheckType.LTE -> compareNumbers(value, matchValue) { a, b -> a <= b }
                CheckType.CONTAINS -> value.toString().contains(matchValue.toString())
                CheckType.IN -> (matchValue as? List<*>?)?.contains(value) ?: false
            }
        }  else if (key.startsWith("tag")) {
            val sItem = SertralineItemAPI.getItemFromStack(item, null)
            val value = SertralineItemAPI.getTag(sItem)
            when (type) {
                CheckType.EQUALS -> {
                    if (matchValue.toString().startsWith("int:")) {
                        val amt = matchValue.toString().removePrefix("int:")
                        value.size == amt.asInt()
                    } else {
                        value.contains(matchValue.toString())
                    }
                }
                CheckType.EQUALS_NOT -> !value.contains(matchValue.toString())
                CheckType.EQUALS_NO_INFER -> !value.contains(matchValue.toString())
                CheckType.EQUALS_MEMORY -> value.contains(matchValue.toString())
                CheckType.EQUALS_IGNORE_CASE -> value.contains(matchValue.toString().lowercase())
                CheckType.GT -> value.size > matchValue.asInt()
                CheckType.GTE -> value.size >= matchValue.asInt()
                CheckType.LT -> value.size < matchValue.asInt()
                CheckType.LTE -> value.size <= matchValue.asInt()
                CheckType.CONTAINS -> value.toString().contains(matchValue.toString())
                CheckType.IN -> (matchValue as? List<*>?)?.contains(value) ?: false
            }
        } else {
            super.matchMetaData(item, itemMeta, dataMatch)
        }
    }
}