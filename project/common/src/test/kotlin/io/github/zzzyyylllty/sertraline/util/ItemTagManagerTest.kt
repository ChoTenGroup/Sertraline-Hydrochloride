package io.github.zzzyyylllty.sertraline.util

import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Server
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

class ItemTagManagerTest {
    private var oldServer: Server? = null
    private var serverReplaced = false
    private lateinit var tagClass: Class<*>
    private var tags: List<Any> = emptyList()

    @Before
    fun setup() {
        // The Legacy test runtime has no Bukkit Tag API.
        val available = runCatching { Class.forName("org.bukkit.Tag", false, Material::class.java.classLoader) }.getOrNull()
        assumeTrue(available != null)
        tagClass = available!!
        val field = Bukkit::class.java.getDeclaredField("server").also { it.isAccessible = true }
        oldServer = field.get(null) as? Server
        val server = Proxy.newProxyInstance(Server::class.java.classLoader, arrayOf(Server::class.java)) { _, method, args ->
            when (method.name) {
                // org.bukkit.Tag initializes its constants through Bukkit.getTag().
                // Returning null is sufficient for this registry bridge test.
                "getTag" -> null
                "getTags" -> {
                    assertEquals("items", args!![0])
                    assertEquals(Material::class.java, args[1])
                    tags
                }
                else -> throw UnsupportedOperationException(method.name)
            }
        }
        field.set(null, server)
        serverReplaced = true
        ItemTagManager.clear()
    }

    @After
    fun cleanup() {
        if (serverReplaced) {
            ItemTagManager.clear()
            Bukkit::class.java.getDeclaredField("server").also { it.isAccessible = true }.set(null, oldServer)
        }
    }

    @Test
    fun initializesVanillaTagsWithoutNmsClasses() {
        // This is the 26.3 regression: Bukkit tags must not resolve ResourceLocation/MinecraftKey.
        for (name in listOf("Identifier", "ResourceLocation", "MinecraftKey")) {
            assertFalse(runCatching { Class.forName("net.minecraft.resources.$name") }.isSuccess)
        }
        tags = listOf(
            tag("valuables", Material.EMERALD, Material.DIAMOND),
            tag("empty")
        )

        ItemTagManager.initializeVanillaTags()

        assertEquals(listOf("minecraft:diamond", "minecraft:emerald"), ItemTagManager.getItemsByTag("minecraft:valuables"))
        assertEquals(setOf("minecraft:valuables"), ItemTagManager.getAllTags())
        assertTrue(ItemTagManager.hasItemTag("minecraft:diamond", "minecraft:valuables"))
    }

    @Test
    fun reloadReplacesVanillaTagsAndPreservesCustomTags() {
        tags = listOf(tag("old", Material.DIAMOND))
        ItemTagManager.initializeVanillaTags()
        ItemTagManager.registerCustomTag("custom:valuables", listOf("minecraft:emerald"))

        tags = listOf(tag("new", Material.EMERALD))
        ItemTagManager.initializeVanillaTags()

        assertTrue(ItemTagManager.getItemsByTag("minecraft:old").isEmpty())
        assertEquals(listOf("minecraft:emerald"), ItemTagManager.getItemsByTag("minecraft:new"))
        assertEquals(listOf("minecraft:emerald"), ItemTagManager.getItemsByTag("custom:valuables"))
    }

    @Test
    fun customTagsMergeWithoutDuplicatesAndClearWithVanillaTags() {
        tags = listOf(tag("valuables", Material.DIAMOND))
        ItemTagManager.initializeVanillaTags()
        ItemTagManager.registerCustomTag("minecraft:valuables", listOf("minecraft:diamond"))
        ItemTagManager.addItemToCustomTag("minecraft:emerald", "minecraft:valuables")

        assertEquals(listOf("minecraft:diamond", "minecraft:emerald"), ItemTagManager.getItemsByTag("minecraft:valuables"))

        ItemTagManager.clear()
        assertTrue(ItemTagManager.getAllTags().isEmpty())
        assertTrue(ItemTagManager.getItemsByTag("minecraft:valuables").isEmpty())
    }

    private fun tag(path: String, vararg materials: Material): Any =
        Proxy.newProxyInstance(tagClass.classLoader, arrayOf(tagClass)) { _, method, _ ->
            when (method.name) {
                "getKey" -> NamespacedKey.minecraft(path)
                "getValues" -> materials.toSet()
                else -> throw UnsupportedOperationException(method.name)
            }
        }
}
