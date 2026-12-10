package io.github.zzzyyylllty.sertraline.listener.attribute

import io.github.zzzyyylllty.sertraline.attribute.DefaultCombatPack.Stat
import io.github.zzzyyylllty.sertraline.attribute.DefaultCombatPack.Stat.*
import org.bukkit.NamespacedKey
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Projectile
import org.bukkit.persistence.PersistentDataType

internal object PersistentCombatProjectileSnapshot : CombatProjectileSnapshot {
    // Preserve the v3.13.3.0 keys and value type, including arrows saved before an upgrade.
    private val keys = listOf(PHYSICAL_DAMAGE, MAGIC_DAMAGE, FIRE_DAMAGE, POISON_DAMAGE, CRITICAL_CHANCE, CRITICAL_BONUS)
        .associateWith { NamespacedKey("sertraline", "combat/${it.key}") }

    override fun supports(projectile: Projectile): Boolean = projectile is AbstractArrow

    override fun write(projectile: Projectile, values: Map<String, Double>) {
        val data = projectile.persistentDataContainer
        for ((stat, key) in keys) {
            data.set(key, PersistentDataType.DOUBLE, values[stat.id]?.takeIf { it.isFinite() } ?: 0.0)
        }
    }

    override fun read(projectile: Projectile): ((Stat) -> Double)? {
        if (!supports(projectile)) return null
        val data = projectile.persistentDataContainer
        return { stat ->
            val key = keys.getValue(stat)
            if (data.has(key, PersistentDataType.DOUBLE)) data.get(key, PersistentDataType.DOUBLE) ?: 0.0 else 0.0
        }
    }
}
