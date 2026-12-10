package io.github.zzzyyylllty.sertraline.attribute

import io.github.zzzyyylllty.sertraline.attribute.DefaultCombatPack.Stat.*
import io.github.zzzyyylllty.sertraline.attribute.api.SertralineAttributeAPI
import io.github.zzzyyylllty.sertraline.attribute.data.AttributeExpression
import io.github.zzzyyylllty.sertraline.attribute.data.AttributeType
import io.github.zzzyyylllty.sertraline.listener.attribute.DefaultCombatListener
import io.github.zzzyyylllty.sertraline.util.serialize.parseToMap
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DefaultCombatPackTest {
    @Test fun shippedSettingsMatchTheCodeRegisteredDefaults() {
        val root = File(System.getProperty("sertraline.root"))
        val settings = File(root, "project/common-files/src/main/resources/${DefaultCombatPack.SETTINGS_FILE}")
        assertEquals(DefaultCombatPack.defaults, DefaultCombatPack.parseSettings(parseToMap(settings.readText(), "yaml")!!))
        assertTrue(DefaultCombatPack.ids.all(SertralineAttributeAPI::isBuiltin))
        assertFalse(SertralineAttributeAPI.unregister(PHYSICAL_DAMAGE.id))
    }

    @Test fun settingsAreValidatedBeforeTheRegistryChanges() {
        val attributes = mutableMapOf("base" to 30, "min" to 5, "max" to 50)
        val config = mapOf("enabled" to false, "defense-scale" to 200, "attributes" to mapOf("physical_defense" to attributes))
        val candidate = DefaultCombatPack.parseSettings(config)
        val live = AttributeRegistry.snapshot()
        val preview = AttributeRegistry.configSnapshot(emptyMap(), emptyMap(), candidate)
        assertFalse(candidate.enabled)
        assertEquals(30.0, preview.types.getValue(PHYSICAL_DEFENSE.id).base.value, 0.0)
        assertSame(live, AttributeRegistry.snapshot())

        attributes["min"] = 60
        assertThrows(IllegalArgumentException::class.java) { DefaultCombatPack.parseSettings(config) }
        assertSame(live, AttributeRegistry.snapshot())
    }

    @Test fun nativeDamagePreservesDefenseBonusAndCriticalOrder() {
        val target = mapOf(PHYSICAL_DEFENSE.id to 100.0, FIRE_DEFENSE.id to 50.0)
        val offense = mapOf(FIRE_DAMAGE to 6.0, CRITICAL_CHANCE to 1.0, CRITICAL_BONUS to 0.5)
        val settings = DefaultCombatPack.defaults
        assertEquals(13.5, DefaultCombatListener.calculate(settings, 10.0, PHYSICAL_DEFENSE, target,
            { offense[it] ?: 0.0 }, { 0.25 }), 1e-9)
        assertEquals(5.0, DefaultCombatListener.calculate(settings, 10.0, PHYSICAL_DEFENSE, target, null,
            { error("Environmental damage cannot crit") }), 1e-9)
        assertEquals(9.0, DefaultCombatListener.calculate(settings.copy(criticalChanceCap = 0.25),
            10.0, PHYSICAL_DEFENSE, target, { offense[it] ?: 0.0 }, { 0.25 }), 1e-9)
        assertNull(DefaultCombatListener.defenseFor("VOID"))
        assertEquals(PHYSICAL_DEFENSE, DefaultCombatListener.defenseFor("THORNS"))
        assertEquals(FALL_DEFENSE, DefaultCombatListener.defenseFor("FALL"))
    }

    @Test fun finiteDefenseInputsDoNotOverflowDamageCalculation() {
        val settings = DefaultCombatPack.defaults.copy(defenseScale = 1e308)
        val target = mapOf(PHYSICAL_DEFENSE.id to 1e308)
        assertEquals(5.0, DefaultCombatListener.calculate(settings, 10.0, PHYSICAL_DEFENSE, target,
            null, { error("Environmental damage cannot crit") }), 0.0)
        assertEquals(10.0, DefaultCombatListener.calculate(settings, 10.0, PHYSICAL_DEFENSE, emptyMap(),
            null, { error("Environmental damage cannot crit") }), 0.0)
    }

    @Test fun publicBatchRegistrationSupportsDependenciesAndRejectsPartialUpdates() {
        val base = AttributeType("combat_test:base", "Base")
        val derived = AttributeType("combat_test:derived", "Derived", derived = AttributeExpression("combat_test:base * 2"))
        val invalid = derived.copy(id = "combat_test:invalid", derived = AttributeExpression("combat_test:missing"))
        try {
            assertFalse(SertralineAttributeAPI.registerAttributes(listOf(base, invalid)))
            assertFalse(SertralineAttributeAPI.isRegistered(base.id))
            assertTrue(SertralineAttributeAPI.registerAttributes(listOf(derived, base)))
            assertTrue(SertralineAttributeAPI.isRegistered(derived.id))
            assertFalse(SertralineAttributeAPI.registerAttribute(CRITICAL_CHANCE.id, "Override"))
        } finally {
            SertralineAttributeAPI.unregister(derived.id)
            SertralineAttributeAPI.unregister(base.id)
        }
    }
}
