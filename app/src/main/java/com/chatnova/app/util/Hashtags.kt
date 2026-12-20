package com.chatnova.app.util

/** A hashtag and how many posts in the counted set use it. */
data class TagCount(val tag: String, val count: Int)

object Hashtags {
    const val MAX_PER_POST = 10
    private const val MIN_LENGTH = 2
    private const val MAX_LENGTH = 30

    // Letters, combining marks (Hindi vowel signs are marks) and digits in any script, plus underscore.
    private val pattern = Regex("#([\\p{L}\\p{M}\\p{N}_]{$MIN_LENGTH,$MAX_LENGTH})")

    /** Tags without the #, lower case, in order of first appearance, without repeats. */
    fun extract(text: String): List<String> =
        pattern.findAll(text)
            .map { it.groupValues[1].lowercase() }
            .distinct()
            .take(MAX_PER_POST)
            .toList()

    /**
     * Most used tags across the given posts. Each post counts a tag once.
     * Ties are ordered by the tag name, so the order is stable between refreshes.
     */
    fun trending(postTags: List<List<String>>, limit: Int = 5): List<TagCount> {
        val counts = HashMap<String, Int>()
        postTags.forEach { tags ->
            tags.distinct().forEach { tag -> counts[tag] = (counts[tag] ?: 0) + 1 }
        }
        return counts.map { TagCount(it.key, it.value) }
            .sortedWith(compareByDescending<TagCount> { it.count }.thenBy { it.tag })
            .take(limit)
    }
}
