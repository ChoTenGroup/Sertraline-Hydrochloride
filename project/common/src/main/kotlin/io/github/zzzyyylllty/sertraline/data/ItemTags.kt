package io.github.zzzyyylllty.sertraline.data

/**
 * Normalizes the raw `sertraline:tags` value into a list of tag names.
 *
 * Item configs may declare tags as a list (`tags: [material, food]`), as a single string
 * (`tags: material`) or as a comma-separated string (`tags: material, food`). Every form is
 * normalized to a list here so consumers only ever see one shape. Blank entries are dropped,
 * so a missing or empty value yields an empty list.
 */
public fun normalizeItemTags(raw: Any?): List<String> = when (raw) {
    null -> emptyList()
    is String -> raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    is Iterable<*> -> raw.mapNotNull { it?.toString()?.trim() }.filter { it.isNotEmpty() }
    is Array<*> -> raw.mapNotNull { it?.toString()?.trim() }.filter { it.isNotEmpty() }
    else -> listOfNotNull(raw.toString().trim().ifEmpty { null })
}
