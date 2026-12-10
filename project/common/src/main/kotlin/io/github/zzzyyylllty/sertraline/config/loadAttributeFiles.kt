package io.github.zzzyyylllty.sertraline.config

import io.github.zzzyyylllty.sertraline.attribute.*
import io.github.zzzyyylllty.sertraline.attribute.data.*
import io.github.zzzyyylllty.sertraline.config.common.SertralineSettings
import io.github.zzzyyylllty.sertraline.logger.infoL
import io.github.zzzyyylllty.sertraline.logger.warningL
import taboolib.common.platform.function.getDataFolder
import taboolib.common.platform.function.releaseResourceFile
import java.io.File

/** Load, validate, then publish. */
fun loadAttributeFiles(context: LoadContext? = null) {
    val regex = SertralineSettings.fileLoadAttribute
    val folder = File(getDataFolder(), "attributes")
    if (!folder.exists()) {
        releaseResourceFile("attributes/examples.yml")
        releaseResourceFile("attributes/default-legacy.yml")
    }
    val combat = DefaultCombatPack.loadSettings()
    val legacyAttributes = File(folder, DefaultCombatPack.LEGACY_ATTRIBUTES).absoluteFile.normalize()
    val types = linkedMapOf<String, AttributeType>()
    val operations = linkedMapOf<String, AttributeExpression>()
    val files = safeWalkDirectory(folder, maxDepth = 10) { it.isFile && regex.matches(it.name) }
    // Let a new file take over entries copied out of the legacy file during migration.
    for (file in files.sortedWith(compareBy<File> { it == legacyAttributes }.thenBy { it.path })) {
        val legacy = file == legacyAttributes
        val migratedTypes = if (legacy) types.keys.toSet() else emptySet()
        val migratedOperations = if (legacy) operations.keys.toSet() else emptySet()
        try {
            val raw = multiExtensionLoader(file, context) ?: continue
            val map = TemplateManager.resolveInMap(raw, context)
            require(map["attribute_operations"] == null || map["attribute_operations"] is Map<*, *>) { "Invalid attribute_operations" }
            val opNodes = map["attribute_operations"] as? Map<*, *> ?: emptyMap<Any, Any>()
            for ((key, value) in opNodes) {
                val id = AttributeDefinitionParser.operation(key.toString())
                if (id in migratedOperations) continue
                require(AttributeRegistry.isValidId(id) && id !in DEFAULT_OPERATIONS) { "Invalid operation: $id" }
                val node = value as? Map<*, *> ?: error("Invalid operation: $id")
                require(operations.put(id, AttributeDefinitionParser.expression(node["expression"])) == null) { "Duplicate operation: $id" }
            }
            val definitions = if (map.containsKey("attributes")) {
                map["attributes"] as? Map<*, *> ?: error("Invalid attributes")
            } else map.filterKeys { it != "attribute_operations" }
            val moved = mutableListOf<String>()
            for ((key, value) in definitions) {
                val id = AttributeRegistry.normalizeId(key.toString())
                if (id in DefaultCombatPack.ids) {
                    moved += id
                    continue
                }
                if (id in migratedTypes) continue
                val type = AttributeDefinitionParser.parse(id, value as? Map<*, *> ?: error("Invalid attribute: $key"))
                require(types.put(type.id, type) == null) { "Duplicate attribute: ${type.id}" }
            }
            if (moved.isNotEmpty() && !legacy) {
                warningL("Attribute_Legacy_Combat_Definitions", file.relativeTo(folder.absoluteFile.normalize()).path,
                    moved.joinToString(), DefaultCombatPack.SETTINGS_FILE)
            }
        } catch (ex: Exception) {
            throw IllegalArgumentException("${file.name}: ${ex.message}", ex)
        }
    }
    val snapshot = AttributeRegistry.configSnapshot(types, operations, combat)
    if (context == null) AttributeRegistry.publishConfig(types, operations, combat)
    else {
        context.attributeTypes = types
        context.attributeOperations = operations
        context.attributes = snapshot
        context.combatSettings = combat
    }
    infoL("Attribute_Load", snapshot.types.size, types.size)
}

fun loadAttribute(key: String, arg: Map<String, Any?>): Boolean =
    AttributeRegistry.register(AttributeDefinitionParser.parse(key, arg), RegistrationSource.CONFIG)
