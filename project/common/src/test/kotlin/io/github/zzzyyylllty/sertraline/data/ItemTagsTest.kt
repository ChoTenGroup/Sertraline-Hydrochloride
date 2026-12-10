package io.github.zzzyyylllty.sertraline.data

import io.github.zzzyyylllty.sertraline.Sertraline
import io.github.zzzyyylllty.sertraline.api.SertralineItemAPI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemTagsTest {

    @Test
    fun normalizesListForm() {
        assertEquals(listOf("material", "food"), normalizeItemTags(listOf("material", "food")))
    }

    @Test
    fun normalizesSingleValueAndCommaSeparatedString() {
        assertEquals(listOf("material"), normalizeItemTags("material"))
        assertEquals(listOf("material", "food"), normalizeItemTags("material, food"))
        assertEquals(listOf("material", "food"), normalizeItemTags("  material ,, food  "))
    }

    @Test
    fun normalizesMissingAndBlankValues() {
        assertTrue(normalizeItemTags(null).isEmpty())
        assertTrue(normalizeItemTags("").isEmpty())
        assertEquals(listOf("food"), normalizeItemTags(listOf(null, " ", "food")))
    }

    @Test
    fun apiReadsTagsFromItemData() {
        val item = ModernSItem("tagged_item")
        item.data["sertraline"] = linkedMapOf("tags" to listOf("material", "Food"))

        assertEquals(listOf("material", "Food"), SertralineItemAPI.getTag(item))
        assertTrue(SertralineItemAPI.hasTag(item, "food"))
        assertTrue(SertralineItemAPI.hasTag(item, "MATERIAL"))
        assertFalse(SertralineItemAPI.hasTag(item, "weapon"))
        assertFalse(SertralineItemAPI.hasTag(item, " "))
    }

    @Test
    fun untaggedItemHasNoTags() {
        val item = ModernSItem("plain_item")

        assertTrue(SertralineItemAPI.getTag(item).isEmpty())
        assertFalse(SertralineItemAPI.hasTag(item, "material"))
        assertTrue(SertralineItemAPI.getTag(null).isEmpty())
    }

    @Test
    fun idBasedLookupsNeedNoItemOrPlayer() {
        val id = "id_lookup_item"
        val item = ModernSItem(id)
        item.data["sertraline"] = linkedMapOf(
            "tags" to listOf("material", "food"),
            "vals" to linkedMapOf("attack" to 5),
            "vars" to linkedMapOf("count" to 0, "name" to "plain"),
        )
        Sertraline.itemMap[id] = item
        try {
            assertEquals(listOf("material", "food"), SertralineItemAPI.getTag(id))
            assertEquals(5, SertralineItemAPI.getVal(id, "attack"))
            assertEquals(mapOf("count" to 0, "name" to "plain"), SertralineItemAPI.getVarSource(id))
            assertEquals(0, SertralineItemAPI.getVarSource(id, "count"))
        } finally {
            Sertraline.itemMap.remove(id)
        }
    }

    @Test
    fun idBasedLookupsReturnEmptyForUnknownIds() {
        assertTrue(SertralineItemAPI.getTag("missing_item").isEmpty())
        assertNull(SertralineItemAPI.getVal("missing_item", "attack"))
        assertTrue(SertralineItemAPI.getVarSource("missing_item").isEmpty())
        assertNull(SertralineItemAPI.getVarSource("missing_item", "count"))
    }
}
