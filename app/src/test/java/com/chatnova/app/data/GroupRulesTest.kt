package com.chatnova.app.data

import com.chatnova.app.data.GroupRules.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupRulesTest {

    @Test
    fun nameMustBeNonEmptyAndShort() {
        assertEquals("Group ka naam likhiye.", GroupRules.validateName("  "))
        assertNull(GroupRules.validateName(" Family "))
        assertEquals(
            "Group ka naam ${GroupRules.NAME_MAX} akshar tak ho sakta hai.",
            GroupRules.validateName("a".repeat(GroupRules.NAME_MAX + 1)),
        )
    }

    @Test
    fun onlyMembersPost() {
        assertTrue(GroupRules.canPost(Role.MEMBER))
        assertTrue(GroupRules.canPost(Role.ADMIN))
        assertFalse(GroupRules.canPost(null))
    }

    @Test
    fun onlyAdminsAddOrRemove() {
        val members = setOf("a", "b")
        assertTrue(GroupRules.canAddMember(Role.ADMIN, "c", "admin", members))
        assertFalse(GroupRules.canAddMember(Role.MEMBER, "c", "b", members))
        assertFalse(GroupRules.canAddMember(Role.ADMIN, "a", "admin", members))
        assertFalse(GroupRules.canAddMember(Role.ADMIN, "admin", "admin", members))
        assertTrue(GroupRules.canRemoveMember(Role.ADMIN, "admin", "b"))
        assertFalse(GroupRules.canRemoveMember(Role.ADMIN, "admin", "admin"))
        assertFalse(GroupRules.canRemoveMember(Role.MEMBER, "b", "a"))
    }

    @Test
    fun memberLimitStopsAdds() {
        val full = (1..GroupRules.MAX_MEMBERS).map { "m$it" }.toSet()
        assertFalse(GroupRules.canAddMember(Role.ADMIN, "new", "admin", full))
    }

    @Test
    fun lastAdminCannotLeave() {
        assertFalse(GroupRules.canLeave(Role.ADMIN, adminCount = 1))
        assertTrue(GroupRules.canLeave(Role.ADMIN, adminCount = 2))
        assertTrue(GroupRules.canLeave(Role.MEMBER, adminCount = 1))
        assertFalse(GroupRules.canLeave(null, adminCount = 1))
    }

    @Test
    fun onlyAdminDeletesGroup() {
        assertTrue(GroupRules.canDeleteGroup(Role.ADMIN))
        assertFalse(GroupRules.canDeleteGroup(Role.MEMBER))
        assertFalse(GroupRules.canDeleteGroup(null))
    }

    @Test
    fun promoteAndDemoteRules() {
        assertTrue(GroupRules.canPromote(Role.ADMIN, "admin", "b", Role.MEMBER))
        assertFalse(GroupRules.canPromote(Role.ADMIN, "admin", "admin", Role.ADMIN))
        assertTrue(GroupRules.canDemote(Role.ADMIN, "admin", "b", Role.ADMIN, adminCount = 2))
        assertFalse(GroupRules.canDemote(Role.ADMIN, "admin", "b", Role.ADMIN, adminCount = 1))
    }

    @Test
    fun roleParsing() {
        assertEquals(Role.ADMIN, Role.fromRaw("admin"))
        assertEquals(Role.MEMBER, Role.fromRaw("member"))
        assertNull(Role.fromRaw("owner"))
    }
}
