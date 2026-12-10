package io.github.zzzyyylllty.sertraline.listener.attribute

import io.github.zzzyyylllty.sertraline.attribute.AttributeRegistry
import io.github.zzzyyylllty.sertraline.attribute.DefaultCombatPack.Settings
import io.github.zzzyyylllty.sertraline.attribute.DefaultCombatPack.Stat
import io.github.zzzyyylllty.sertraline.attribute.DefaultCombatPack.Stat.*
import io.github.zzzyyylllty.sertraline.attribute.SertralineAttributeEngine
import io.github.zzzyyylllty.sertraline.util.VersionHelper
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Projectile
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier
import org.bukkit.event.entity.ProjectileLaunchEvent
import taboolib.common.platform.event.EventPriority
import taboolib.common.platform.event.SubscribeEvent

internal interface CombatProjectileSnapshot {
    fun supports(projectile: Projectile): Boolean
    fun write(projectile: Projectile, values: Map<String, Double>)
    fun read(projectile: Projectile): ((Stat) -> Double)?
}

internal object DefaultCombatListener {
    // Entity persistent data and AbstractArrow are unavailable on the 1.12 compile surface.
    private val snapshots: CombatProjectileSnapshot? by lazy {
        if (!VersionHelper.isOrAbove114()) null
        else Class.forName("io.github.zzzyyylllty.sertraline.listener.attribute.PersistentCombatProjectileSnapshot")
            .getField("INSTANCE").get(null) as CombatProjectileSnapshot
    }

    @SubscribeEvent(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onLaunch(event: ProjectileLaunchEvent) {
        if (!AttributeRegistry.combatSettings.enabled || !SertralineAttributeEngine.enabled) return
        val storage = snapshots ?: return
        val projectile = event.entity
        if (!storage.supports(projectile)) return
        val shooter = projectile.shooter as? LivingEntity ?: return
        storage.write(projectile, refresh(shooter))
    }

    @Suppress("DEPRECATION")
    @SubscribeEvent(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onDamage(event: EntityDamageEvent) {
        val settings = AttributeRegistry.combatSettings
        if (!settings.enabled || !SertralineAttributeEngine.enabled) return
        val target = event.entity as? LivingEntity ?: return
        val cause = event.cause.name
        val defense = defenseFor(cause) ?: return
        val original = event.damage
        if (!original.isFinite() || original <= 0.0) return
        // Absorption can reduce final damage to zero before bonuses. Only a full shield block stops the rule.
        if (event.isApplicable(DamageModifier.BLOCKING) && event.getDamage(DamageModifier.BLOCKING) <= -original) return
        SertralineAttributeEngine.refresh(target)
        val damager = (event as? EntityDamageByEntityEvent)?.damager
        val offense: ((Stat) -> Double)? = when {
            (cause == "ENTITY_ATTACK" || cause == "ENTITY_SWEEP_ATTACK") && damager is LivingEntity -> {
                val values = refresh(damager)
                ({ stat: Stat -> values[stat.id] ?: 0.0 })
            }
            cause == "PROJECTILE" && damager is Projectile -> snapshots?.read(damager)
            else -> null
        }
        val targetValues = SertralineAttributeEngine.getAllWithDefaults(target)
        val damage = calculate(settings, original, defense, targetValues, offense, Math::random)
        if (damage.isFinite() && damage >= 0.0 && damage != original) event.damage = damage
    }

    private fun refresh(entity: LivingEntity): Map<String, Double> {
        SertralineAttributeEngine.refresh(entity)
        return SertralineAttributeEngine.getAllWithDefaults(entity)
    }

    internal fun defenseFor(cause: String): Stat? = when (cause) {
        "ENTITY_ATTACK", "ENTITY_SWEEP_ATTACK", "PROJECTILE", "CONTACT", "ENTITY_EXPLOSION",
        "BLOCK_EXPLOSION", "FALLING_BLOCK", "FLY_INTO_WALL", "THORNS" -> PHYSICAL_DEFENSE
        "MAGIC", "DRAGON_BREATH", "SONIC_BOOM", "WITHER" -> MAGIC_DEFENSE
        "FIRE", "FIRE_TICK", "LAVA", "HOT_FLOOR" -> FIRE_DEFENSE
        "POISON" -> POISON_DEFENSE
        "FALL" -> FALL_DEFENSE
        else -> null
    }

    private val damageTypes = listOf(
        PHYSICAL_DAMAGE to PHYSICAL_DEFENSE, MAGIC_DAMAGE to MAGIC_DEFENSE,
        FIRE_DAMAGE to FIRE_DEFENSE, POISON_DAMAGE to POISON_DEFENSE,
    )

    internal fun calculate(settings: Settings, original: Double, defense: Stat, target: Map<String, Double>,
                           offense: ((Stat) -> Double)?, random: () -> Double): Double {
        fun defend(amount: Double, stat: Stat): Double {
            val scale = settings.defenseScale
            val resistance = nonnegative(target[stat.id] ?: 0.0)
            if (resistance <= scale) return amount / (1.0 + resistance / scale)
            val ratio = scale / resistance
            return (amount * ratio) / (1.0 + ratio)
        }
        var damage = defend(original, defense)
        if (offense != null) {
            for ((attack, resist) in damageTypes) {
                val bonus = nonnegative(offense(attack))
                if (bonus > 0.0) damage += defend(bonus, resist)
            }
            val chance = nonnegative(offense(CRITICAL_CHANCE)).coerceAtMost(settings.criticalChanceCap)
            if (chance > 0.0 && random() < chance) {
                damage *= 1.0 + nonnegative(offense(CRITICAL_BONUS)).coerceAtMost(settings.criticalBonusCap)
            }
        }
        return damage
    }

    private fun nonnegative(value: Double): Double = if (value.isFinite()) value.coerceAtLeast(0.0) else 0.0
}
