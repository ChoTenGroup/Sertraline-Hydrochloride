package io.github.zzzyyylllty.sertraline.attribute

import io.github.zzzyyylllty.sertraline.attribute.data.AttributeType
import io.github.zzzyyylllty.sertraline.logger.warningL
import io.github.zzzyyylllty.sertraline.util.serialize.parseToMap
import java.io.File
import taboolib.common.platform.function.getDataFolder
import taboolib.common.platform.function.releaseResourceFile

internal object DefaultCombatPack {
    const val LEGACY_LISTENERS = "default-combat.yml"
    const val LEGACY_ATTRIBUTES = "default.yml"
    const val SETTINGS_FILE = "settings/default-combat.yml"

    enum class Stat(val key: String, val label: String, val base: Double = 0.0, val max: Double = 10_000.0) {
        PHYSICAL_DEFENSE("physical_defense", "物理防御"),
        MAGIC_DEFENSE("magic_defense", "魔法防御"),
        FIRE_DEFENSE("fire_defense", "火焰防御"),
        POISON_DEFENSE("poison_defense", "中毒防御"),
        FALL_DEFENSE("fall_defense", "摔落防御"),
        PHYSICAL_DAMAGE("physical_damage", "附加物理伤害"),
        MAGIC_DAMAGE("magic_damage", "附加魔法伤害"),
        FIRE_DAMAGE("fire_damage", "附加火焰伤害"),
        POISON_DAMAGE("poison_damage", "附加中毒伤害"),
        CRITICAL_CHANCE("critical_chance", "暴击概率", max = 1.0),
        CRITICAL_BONUS("critical_bonus", "暴击加成", base = 0.5, max = 10.0);

        val id = "sertraline:$key"

        fun definition(base: Double = this.base, min: Double = 0.0, max: Double = this.max) =
            AttributeType(id, label, defaultValue = base, minValue = min, maxValue = max)
    }

    data class Settings(
        val enabled: Boolean = true,
        val defenseScale: Double = 100.0,
        val criticalChanceCap: Double = 1.0,
        val criticalBonusCap: Double = 10.0,
        val types: Map<String, AttributeType> = Stat.entries.associate { it.id to it.definition() },
    )

    val defaults = Settings()
    val ids: Set<String> get() = defaults.types.keys

    fun isLegacyListener(id: String): Boolean =
        id == "default_combat_projectile_snapshot" || id == "default_combat_damage"

    fun warnLegacyFiles() {
        val folder = getDataFolder()
        for (path in listOf("attributes/$LEGACY_ATTRIBUTES", "global-listeners/$LEGACY_LISTENERS")) {
            if (File(folder, path).isFile) warningL("Attribute_Legacy_Combat_File", path, SETTINGS_FILE)
        }
    }

    fun loadSettings(): Settings {
        val file = File(getDataFolder(), SETTINGS_FILE)
        if (!file.isFile) releaseResourceFile(SETTINGS_FILE)
        val yaml = file.readText().removePrefix("\uFEFF")
        if (yaml.lineSequence().all { it.isBlank() || it.trimStart().startsWith('#') }) return defaults
        return try {
            parseSettings(requireNotNull(parseToMap(yaml, "yaml")) { "Expected a configuration mapping" })
        } catch (e: Exception) {
            throw IllegalArgumentException("$SETTINGS_FILE: ${e.message}", e)
        }
    }

    fun parseSettings(config: Map<*, *>): Settings {
        val enabled = config["enabled"]?.let {
            require(it is Boolean) { "enabled must be a boolean" }
            it
        } ?: defaults.enabled
        val scale = config.combatNumber("defense-scale", defaults.defenseScale)
        val chance = config.combatNumber("critical-chance-cap", defaults.criticalChanceCap)
        val bonus = config.combatNumber("critical-bonus-cap", defaults.criticalBonusCap)
        require(scale > 0.0) { "defense-scale must be positive" }
        require(chance in 0.0..1.0) { "critical-chance-cap must be between 0 and 1" }
        require(bonus >= 0.0) { "critical-bonus-cap must be nonnegative" }

        val attributes = config.section("attributes")
        val types = Stat.entries.associate { stat ->
            val node = attributes?.section(stat.key).orEmpty()
            val base = node.combatNumber("base", stat.base)
            val min = node.combatNumber("min", 0.0)
            val max = node.combatNumber("max", stat.max)
            require(min >= 0.0 && min <= max) { "Invalid bounds for attributes.${stat.key}" }
            stat.id to stat.definition(base, min, max)
        }
        return Settings(enabled, scale, chance, bonus, types)
    }

    private fun Map<*, *>.section(path: String): Map<*, *>? {
        val value = this[path] ?: return null
        return value as? Map<*, *> ?: error("$path must be a section")
    }

    private fun Map<*, *>.combatNumber(path: String, default: Double): Double {
        val raw = this[path] ?: return default
        val value = (raw as? Number)?.toDouble()
        require(value != null && value.isFinite()) { "$path must be a finite number" }
        return value
    }
}
