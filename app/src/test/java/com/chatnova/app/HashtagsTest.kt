package com.chatnova.app

import com.chatnova.app.util.Hashtags
import com.chatnova.app.util.TagCount
import org.junit.Assert.assertEquals
import org.junit.Test

class HashtagsTest {

    @Test
    fun extractsLowerCaseUniqueTagsInOrder() {
        val tags = Hashtags.extract("Hello #Kotlin and #kotlin #tag2 #tag2!")
        assertEquals(listOf("kotlin", "tag2"), tags)
    }

    @Test
    fun ignoresTooShortTags() {
        assertEquals(emptyList<String>(), Hashtags.extract("#a and # and #"))
    }

    @Test
    fun keepsHindiTagsWithVowelSigns() {
        assertEquals(listOf("हिंदी", "x_1"), Hashtags.extract("आज #हिंदी #x_1"))
    }

    @Test
    fun capsTagsPerPost() {
        val text = (1..15).joinToString(" ") { "#tag$it" }
        assertEquals(Hashtags.MAX_PER_POST, Hashtags.extract(text).size)
    }

    @Test
    fun trendingCountsEachPostOnceAndSortsStably() {
        val result = Hashtags.trending(
            listOf(listOf("a", "b", "a"), listOf("a"), listOf("b", "c")),
            limit = 2,
        )
        assertEquals(listOf(TagCount("a", 2), TagCount("b", 2)), result)
    }

    @Test
    fun trendingOnNoPostsIsEmpty() {
        assertEquals(emptyList<TagCount>(), Hashtags.trending(emptyList()))
    }
}
