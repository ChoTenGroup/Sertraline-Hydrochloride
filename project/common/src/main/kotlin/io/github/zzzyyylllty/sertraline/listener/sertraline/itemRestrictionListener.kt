package io.github.zzzyyylllty.sertraline.listener.sertraline

import io.github.zzzyyylllty.sertraline.config.common.SertralineSettings
import io.github.zzzyyylllty.sertraline.Sertraline.itemMap
import io.github.zzzyyylllty.sertraline.compat.PlatformCompat
import io.github.zzzyyylllty.sertraline.debugMode.devLog
import io.github.zzzyyylllty.sertraline.util.minimessage.toComponent
import org.bukkit.Keyed
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.enchantment.EnchantItemEvent
import org.bukkit.event.enchantment.PrepareItemEnchantEvent
import org.bukkit.event.inventory.BrewEvent
import org.bukkit.event.inventory.CraftItemEvent
import org.bukkit.event.inventory.FurnaceSmeltEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.inventory.PrepareAnvilEvent
import org.bukkit.event.inventory.PrepareItemCraftEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import taboolib.common.platform.event.EventPriority
import taboolib.common.platform.event.SubscribeEvent
import taboolib.module.nms.getItemTag

/**
 * RestrictMode for common adapter lock options.
 *
 * FALSE   — do not block
 * VANILLA — block only vanilla (minecraft namespace) recipes
 * TRUE    — block all recipes/operations
 */
enum class RestrictMode {
    FALSE,
    VANILLA,
    TRUE;

    companion object {
        fun fromString(s: String): RestrictMode? {
            return when (s.trim().lowercase()) {
                "true", "yes" -> TRUE
                "false", "no" -> FALSE
                "vanilla" -> VANILLA
                else -> try {
                    valueOf(s.uppercase())
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }
    }
}

// ── helpers ──────────────────────────────────────────────────────────

private fun getRestrictMode(item: ItemStack, key: String): RestrictMode? {
    if (item.type == Material.AIR) return null
    val tag = item.getItemTag(true)
    val sId = tag["sertraline_id"]?.asString() ?: return null
    val sItem = itemMap[sId] ?: return null
    val raw = sItem.getDeepData("common:$key")?.toString() ?: return null
    return RestrictMode.fromString(raw)
}

private fun isVanillaRecipe(recipe: Any?): Boolean {
    if (recipe == null) return true // conservative: treat unknown as vanilla
    if (recipe !is Keyed) return true
    return recipe.key.namespace == "minecraft"
}

private fun shouldBlock(mode: RestrictMode, isVanilla: Boolean): Boolean {
    return when (mode) {
        RestrictMode.TRUE -> true
        RestrictMode.VANILLA -> isVanilla
        RestrictMode.FALSE -> false
    }
}

// internal: also used by the handlers in itemSmithingRestriction.kt / itemTradeRestriction.kt
internal fun sendBlockMessage(player: Player, key: String) {
    val msg = SertralineSettings.rawString("messages.common.$key", "")
    if (!msg.isNullOrEmpty()) {
        PlatformCompat.sendComponent(player, msg.toComponent())
    }
}

private fun checkItemsForBlock(
    items: Array<out ItemStack?>,
    checkKey: String,
    isVanilla: Boolean,
): Boolean {
    for (item in items) {
        if (item == null || item.type == Material.AIR) continue
        val mode = getRestrictMode(item, checkKey) ?: continue
        if (shouldBlock(mode, isVanilla)) return true
    }
    return false
}

internal fun checkItemForBlock(
    item: ItemStack?,
    checkKey: String,
    isVanilla: Boolean,
): Boolean {
    if (item == null || item.type == Material.AIR) return false
    val mode = getRestrictMode(item, checkKey) ?: return false
    return shouldBlock(mode, isVanilla)
}

// ── crafting table ───────────────────────────────────────────────────

@SubscribeEvent(priority = EventPriority.HIGHEST)
fun onCommonPrepareCraft(event: PrepareItemCraftEvent) {
    val player = event.view.player as? Player ?: return
    val isVanilla = isVanillaRecipe(event.recipe)

    if (checkItemsForBlock(event.inventory.matrix, "disable-crafting", isVanilla)) {
        event.inventory.result = null
        // Only when something would have been crafted: the event fires on every grid change.
        if (event.recipe != null) sendBlockMessage(player, "crafting-blocked")
    }
}

@SubscribeEvent(priority = EventPriority.HIGHEST)
fun onCommonCraftItem(event: CraftItemEvent) {
    val player = event.whoClicked as? Player ?: return
    val isVanilla = isVanillaRecipe(event.recipe)

    if (checkItemsForBlock(event.inventory.matrix, "disable-crafting", isVanilla)) {
        event.isCancelled = true
        sendBlockMessage(player, "crafting-blocked")
    }
}

// ── furnace smelting ─────────────────────────────────────────────────

@SubscribeEvent(priority = EventPriority.HIGHEST)
fun onFurnaceSmelt(event: FurnaceSmeltEvent) {
    // FurnaceSmeltEvent does not expose recipe API in 1.21.4,
    // so VANILLA and TRUE both block smelting.
    val mode = getRestrictMode(event.source, "disable-smelting") ?: return
    if (mode != RestrictMode.FALSE) {
        devLog("Blocked furnace smelting for ${event.source.type}")
        event.isCancelled = true
    }
}

@SubscribeEvent(priority = EventPriority.HIGHEST, ignoreCancelled = true)
fun onCommonPrepareEnchant(event: PrepareItemEnchantEvent) {
    if (checkItemForBlock(event.item, "disable-enchanting", isVanilla = true)) {
        event.isCancelled = true
        sendBlockMessage(event.enchanter, "enchanting-blocked")
    }
}

@SubscribeEvent(priority = EventPriority.HIGHEST, ignoreCancelled = true)
fun onCommonEnchant(event: EnchantItemEvent) {
    if (checkItemForBlock(event.item, "disable-enchanting", isVanilla = true)) {
        event.isCancelled = true
        sendBlockMessage(event.enchanter, "enchanting-blocked")
    }
}

private fun hasRestrictedAnvilInput(inventory: Inventory): Boolean =
    checkItemForBlock(inventory.getItem(0), "disable-anvil", isVanilla = true) ||
        checkItemForBlock(inventory.getItem(1), "disable-anvil", isVanilla = true)

@SubscribeEvent(priority = EventPriority.HIGHEST)
fun onCommonPrepareAnvil(event: PrepareAnvilEvent) {
    if (hasRestrictedAnvilInput(event.inventory)) {
        event.result = null
    }
}

@SubscribeEvent(priority = EventPriority.HIGHEST, ignoreCancelled = true)
fun onCommonBrew(event: BrewEvent) {
    val inventory = event.contents
    val key = "disable-brewing"
    if (checkItemForBlock(inventory.ingredient, key, isVanilla = true) ||
        (0..2).any { checkItemForBlock(inventory.getItem(it), key, isVanilla = true) }
    ) {
        event.isCancelled = true
    }
}

@SubscribeEvent(priority = EventPriority.HIGHEST, ignoreCancelled = true)
fun onCommonTakeRestrictedResult(event: InventoryClickEvent) {
    val inventory = event.view.topInventory
    val message = when {
        inventory.type == InventoryType.ANVIL && event.rawSlot == 2 && hasRestrictedAnvilInput(inventory) ->
            "anvil-blocked"
        // Use the type name so the shared listener still loads on servers predating the stonecutter.
        inventory.type.name == "STONECUTTER" && event.rawSlot == 1 &&
            checkItemForBlock(inventory.getItem(0), "disable-stonecutting", isVanilla = true) ->
            "stonecutting-blocked"
        else -> return
    }
    event.isCancelled = true
    (event.whoClicked as? Player)?.let { sendBlockMessage(it, message) }
}

// villager trading / smithing table restrictions live in itemTradeRestriction.kt / itemSmithingRestriction.kt
// (TradeSelectEvent 1.14+ / SmithItemEvent 1.16+, excluded from the legacy12 build surface)
