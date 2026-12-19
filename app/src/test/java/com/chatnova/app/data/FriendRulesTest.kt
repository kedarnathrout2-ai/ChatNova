package com.chatnova.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendRulesTest {

    @Test
    fun sendingRequestNeedsNoRelationYet() {
        assertEquals(RelationState.OUTGOING_REQUEST, FriendRules.next(RelationState.NONE, FriendAction.SEND_REQUEST))
        assertNull(FriendRules.next(RelationState.OUTGOING_REQUEST, FriendAction.SEND_REQUEST))
        assertNull(FriendRules.next(RelationState.FRIENDS, FriendAction.SEND_REQUEST))
    }

    @Test
    fun acceptAndRejectOnlyForIncomingRequests() {
        assertEquals(RelationState.FRIENDS, FriendRules.next(RelationState.INCOMING_REQUEST, FriendAction.ACCEPT))
        assertEquals(RelationState.NONE, FriendRules.next(RelationState.INCOMING_REQUEST, FriendAction.REJECT))
        assertNull(FriendRules.next(RelationState.NONE, FriendAction.ACCEPT))
        assertNull(FriendRules.next(RelationState.OUTGOING_REQUEST, FriendAction.ACCEPT))
    }

    @Test
    fun cancelOnlyMyOwnOutgoingRequest() {
        assertEquals(RelationState.NONE, FriendRules.next(RelationState.OUTGOING_REQUEST, FriendAction.CANCEL_REQUEST))
        assertNull(FriendRules.next(RelationState.INCOMING_REQUEST, FriendAction.CANCEL_REQUEST))
    }

    @Test
    fun removeOnlyFriends() {
        assertEquals(RelationState.NONE, FriendRules.next(RelationState.FRIENDS, FriendAction.REMOVE))
        assertNull(FriendRules.next(RelationState.NONE, FriendAction.REMOVE))
    }

    @Test
    fun blockWorksFromAnyStateExceptBlocked() {
        RelationState.values().filter { it != RelationState.BLOCKED }.forEach { state ->
            assertEquals(RelationState.BLOCKED, FriendRules.next(state, FriendAction.BLOCK))
        }
        assertNull(FriendRules.next(RelationState.BLOCKED, FriendAction.BLOCK))
    }

    @Test
    fun unblockReturnsToNone() {
        assertEquals(RelationState.NONE, FriendRules.next(RelationState.BLOCKED, FriendAction.UNBLOCK))
        assertNull(FriendRules.next(RelationState.FRIENDS, FriendAction.UNBLOCK))
    }

    @Test
    fun stateFromPrefersBlockThenFriendsThenRequests() {
        assertEquals(RelationState.BLOCKED, FriendRules.stateFrom(true, true, true, true))
        assertEquals(RelationState.FRIENDS, FriendRules.stateFrom(false, true, true, true))
        assertEquals(RelationState.INCOMING_REQUEST, FriendRules.stateFrom(false, false, true, true))
        assertEquals(RelationState.OUTGOING_REQUEST, FriendRules.stateFrom(false, false, false, true))
        assertEquals(RelationState.NONE, FriendRules.stateFrom(false, false, false, false))
    }

    @Test
    fun onlyFriendsCanMessage() {
        assertTrue(FriendRules.canMessage(RelationState.FRIENDS))
        RelationState.values().filter { it != RelationState.FRIENDS }.forEach {
            assertTrue(!FriendRules.canMessage(it))
        }
    }

    @Test
    fun availableActionsMatchTransitions() {
        assertEquals(
            listOf(FriendAction.SEND_REQUEST, FriendAction.BLOCK),
            FriendRules.available(RelationState.NONE),
        )
        assertEquals(listOf(FriendAction.UNBLOCK), FriendRules.available(RelationState.BLOCKED))
    }
}
