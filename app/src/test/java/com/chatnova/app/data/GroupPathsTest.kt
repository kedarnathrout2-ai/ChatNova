package com.chatnova.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GroupPathsTest {

    @Test
    fun membershipIdIsUidThenGroupId() {
        assertEquals("abc_g1", GroupRepository.membershipId("abc", "g1"))
    }

    @Test
    fun membershipIdDiffersPerGroup() {
        assertNotEquals(
            GroupRepository.membershipId("abc", "g1"),
            GroupRepository.membershipId("abc", "g2"),
        )
    }

    @Test
    fun picturePathIsUnderGroupPictures() {
        assertEquals("group_pictures/g1/picture.jpg", GroupRepository.groupPicturePath("g1"))
    }

    @Test
    fun mediaPathHasGroupSenderAndMessage() {
        assertEquals(
            "group_media/g1/u9/m7/photo.jpg",
            GroupRepository.groupMediaPath("g1", "u9", "m7", "photo.jpg"),
        )
    }

    @Test
    fun thumbPathSitsBesideMedia() {
        val thumb = GroupRepository.groupThumbPath("g1", "u9", "m7")
        assertEquals("group_media/g1/u9/m7/thumb.jpg", thumb)
        assertEquals(
            GroupRepository.groupMediaPath("g1", "u9", "m7", "x.jpg").substringBeforeLast('/'),
            thumb.substringBeforeLast('/'),
        )
    }

    @Test
    fun mediaPathStaysInsideGroupFolder() {
        val path = GroupRepository.groupMediaPath("g1", "u9", "m7", "a.pdf")
        assertEquals(true, path.startsWith("group_media/g1/"))
    }
}
