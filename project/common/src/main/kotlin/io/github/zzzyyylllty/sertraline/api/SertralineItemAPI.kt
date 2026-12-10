package io.github.zzzyyylllty.sertraline.api

import io.github.zzzyyylllty.sertraline.logger.ReloadCoordinator

import io.github.zzzyyylllty.sertraline.Sertraline
import io.github.zzzyyylllty.sertraline.data.AbstractSItem
import io.github.zzzyyylllty.sertraline.data.ExternalPluginSItem
import io.github.zzzyyylllty.sertraline.data.MinecraftSItem
import io.github.zzzyyylllty.sertraline.data.ModernSItem
import io.github.zzzyyylllty.sertraline.data.SItemFactory
import io.github.zzzyyylllty.sertraline.data.normalizeItemTags
import io.github.zzzyyylllty.sertraline.item.itemSerializer
import io.github.zzzyyylllty.sertraline.logger.warningS
import io.github.zzzyyylllty.sertraline.util.ItemTagUtil.parseMapNBT
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import taboolib.module.nms.getItemTag

/**
 * Item API for [AbstractSItem].
 *
 * Differences from the legacy [SertralineAPI]:
 * - Parameters and return values use `AbstractSItem`, supporting Sertraline, Minecraft, and external plugin items.
 * - Keys always use [AbstractSItem.storageKey] (a bare `ITEMID` for Sertraline,
 *   `minecraft::ITEMID` for Minecraft, and `provider::ITEMID` for external plugins).
 *
 * The legacy API remains available and is only marked as deprecated.
 */
public object SertralineItemAPI {

    /**
     * Looks up an item by ID.
     *
     * Accepts both bare Sertraline IDs (`ITEMID`) and namespaced references
     * (`minecraft::stone`, `provider::id`). Returns null if a namespaced reference is not registered.
     *
     * **No fallback from a namespaced reference to a bare key is performed.** Otherwise,
     * `getItem("myprovider::gun")` could resolve to a Sertraline item named `gun`, mixing items from different sources.
     */
    public fun getItem(id: String): AbstractSItem? {
        Sertraline.itemMap[id]?.let { return it }
        val parsed = SItemFactory.parse(id) ?: return null
        return Sertraline.itemMap[parsed.storageKey]
    }

    /**
     * Resolves an item from an ItemStack.
     *
     * Prefers the **instance in the registry**; if none is found, returns the instance parsed by
     * [itemSerializer] (private items with the `__`/`private:` prefix are not registered and are only available this way).
     * Therefore, the returned item is not guaranteed to be registered; use [isRegistered] to check.
     */
    public fun getItemFromStack(itemStack: ItemStack, player: Player? = null): AbstractSItem? {
        val template = itemSerializer(itemStack, player) ?: return null
        // No bare-`key` fallback: it made `getItemFromStack` return a *different source's* item that
        // merely shared the same local id (the very cross-source mix-up `getItem` avoids).
        return Sertraline.itemMap[template.storageKey] ?: template
    }

    /** All items in the current registry (an immutable snapshot keyed by the registry's actual keys). */
    public fun getAllItems(): Map<String, AbstractSItem> =
        java.util.Collections.unmodifiableMap(java.util.HashMap(Sertraline.itemMap))

    /** Returns only Sertraline items, keyed by [AbstractSItem.storageKey] (the bare key for Sertraline). */
    public fun getSertralineItems(): Map<String, ModernSItem> =
        getAllItems().values.filterIsInstance<ModernSItem>().associateBy { it.storageKey }

    /** Returns only Minecraft items, keyed by `minecraft::$key`. */
    public fun getMinecraftItems(): Map<String, MinecraftSItem> =
        getAllItems().values.filterIsInstance<MinecraftSItem>().associateBy { it.storageKey }

    /** Returns only external plugin items, keyed by `provider::$key`. */
    public fun getExternalItems(): Map<String, ExternalPluginSItem> =
        getAllItems().values.filterIsInstance<ExternalPluginSItem>().associateBy { it.storageKey }

    /** Whether the item is registered. */
    public fun isRegistered(id: String): Boolean = getItem(id) != null

    /**
     * Registers an item.
     *
     * Uses [AbstractSItem.storageKey] as the key by default, preventing same-named items from different sources from overwriting each other.
     * When [id] is supplied explicitly, the caller is responsible for avoiding conflicts with other entries.
     */
    public fun register(item: AbstractSItem, id: String = item.storageKey) {
        val previous = ReloadCoordinator.liveMutation { Sertraline.itemMap.put(id, item) }
        if (previous != null && previous !== item) {
            warningS(
                "[SertralineItemAPI] Registered item '$id' overwrote an existing entry " +
                    "(${previous.sItemType}:${previous.key}); use a distinct id if this was unintended"
            )
        }
    }

    /** Updates a registered item and returns the item it replaced. */
    public fun update(id: String, item: AbstractSItem): AbstractSItem? =
        ReloadCoordinator.liveMutation { Sertraline.itemMap.put(id, item) }

    /** Removes an item and returns the removed item. */
    public fun unregister(id: String): AbstractSItem? =
        ReloadCoordinator.liveMutation { Sertraline.itemMap.remove(id) }

    /** The number of currently registered items. */
    public fun getItemCount(): Int = Sertraline.itemMap.size

    /**
     * Resolves an item reference without querying the registry.
     * A bare ID resolves to a Sertraline item; `minecraft::x` / `provider::x` resolve to their respective sources.
     */
    public fun parse(reference: String): AbstractSItem? = SItemFactory.parse(reference)

    // ==================== Item Data ====================

    /**
     * Reads a val from a Sertraline item object (`sertraline:vals`).
     *
     * @return the val value, or null when the item is not a Sertraline item or the key is absent
     */
    public fun getVal(item: AbstractSItem?, valId: String): Any? {
        return (item?.getDeepData("sertraline:vals") as? Map<*, *>)?.get(valId)
    }

    /**
     * Reads a val from a Sertraline stack.
     *
     * Resolves the underlying item through [itemSerializer] first (full serialization and tag
     * processing), so template/dynamic vals are evaluated against the current stack.
     *
     * @param player player context for dynamic/template resolution; required only when the item
     *   contains placeholders or dynamics
     * @return the val value, or null when the stack is not a Sertraline item or the key is absent
     */
    public fun getValItemStack(itemStack: ItemStack, valId: String, player: Player? = null): Any? {
        val sItem = itemSerializer(itemStack, player) ?: return null
        return getVal(sItem, valId)
    }

    /**
     * Reads a persisted var from a Sertraline stack (`sertraline_data` in NBT).
     *
     * @return the var value, or null when the key is absent
     */
    public fun getVar(itemStack: ItemStack, varId: String): Any? {
        return itemStack.getItemTag(true)["sertraline_data"]?.parseMapNBT()?.get(varId)
    }

    /**
     * Returns all tags declared by a Sertraline item (`sertraline:tags`), normalized to a list.
     *
     * Configs may declare tags as a list, a single string, or a comma-separated string; all of
     * them are returned as a list here. Items without tags, and non-Sertraline items, return an
     * empty list.
     */
    public fun getTag(item: AbstractSItem?): List<String> {
        return normalizeItemTags(item?.getDeepData("sertraline:tags"))
    }

    /** Reads tags from a Sertraline stack via [getItemFromStack]. */
    public fun getTagItemStack(itemStack: ItemStack, player: Player? = null): List<String> {
        return getTag(getItemFromStack(itemStack, player))
    }

    /**
     * Checks whether a Sertraline item declares [tag] in its `sertraline:tags` list.
     *
     * The comparison ignores case, so `Food` and `food` match. Returns false for a blank tag or
     * an item without tags.
     */
    public fun hasTag(item: AbstractSItem?, tag: String): Boolean {
        if (tag.isBlank()) return false
        return getTag(item).any { it.equals(tag, ignoreCase = true) }
    }

    /** Checks whether a stack's Sertraline item declares [tag]. */
    public fun hasTagItemStack(itemStack: ItemStack, tag: String, player: Player? = null): Boolean {
        return hasTag(getItemFromStack(itemStack, player), tag)
    }

    // ==================== ID-based lookups ====================

    /**
     * Returns all tags of the item registered under [sItemID] (`sertraline:tags`).
     *
     * Accepts the same references as [getItem]; returns an empty list for an unknown ID.
     */
    public fun getTag(sItemID: String): List<String> = getTag(getItem(sItemID))

    /**
     * Reads a val from the item registered under [sItemID] (`sertraline:vals`).
     *
     * Accepts the same references as [getItem]; returns null for an unknown ID or an absent key.
     */
    public fun getVal(sItemID: String, valId: String): Any? = getVal(getItem(sItemID), valId)

    /**
     * Returns the source vars declared by the item registered under [sItemID] (`sertraline:vars`).
     *
     * Persisted vars live in the NBT of built stacks, so an item ID alone only exposes the
     * declaration from the item definition. The returned map is a snapshot; an unknown ID or an
     * item without vars yields an empty map.
     */
    public fun getVarSource(sItemID: String): Map<String, Any?> {
        val vars = getItem(sItemID)?.getDeepData("sertraline:vars") as? Map<*, *> ?: return emptyMap()
        return vars.entries.associate { it.key.toString() to it.value }
    }

    /** Reads a single source var declared by the item registered under [sItemID]. */
    public fun getVarSource(sItemID: String, varId: String): Any? = getVarSource(sItemID)[varId]

    /** Builds an item, returning AIR if construction fails. */
    public fun build(item: AbstractSItem, player: Player?): ItemStack = item.buildItem(player)
}
