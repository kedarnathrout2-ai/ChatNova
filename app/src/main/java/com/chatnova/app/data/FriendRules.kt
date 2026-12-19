package com.chatnova.app.data

/** Where two people stand, seen from the signed-in user's side. */
enum class RelationState { NONE, OUTGOING_REQUEST, INCOMING_REQUEST, FRIENDS, BLOCKED }

enum class FriendAction { SEND_REQUEST, CANCEL_REQUEST, ACCEPT, REJECT, REMOVE, BLOCK, UNBLOCK }

/**
 * Pure rules for friendship. No Firebase here, so these are unit tested.
 * The Firestore rules enforce the same transitions on the server.
 */
object FriendRules {

    /** New state after the action, or null when the action is not allowed from this state. */
    fun next(state: RelationState, action: FriendAction): RelationState? = when (action) {
        FriendAction.SEND_REQUEST -> if (state == RelationState.NONE) RelationState.OUTGOING_REQUEST else null
        FriendAction.CANCEL_REQUEST -> if (state == RelationState.OUTGOING_REQUEST) RelationState.NONE else null
        FriendAction.ACCEPT -> if (state == RelationState.INCOMING_REQUEST) RelationState.FRIENDS else null
        FriendAction.REJECT -> if (state == RelationState.INCOMING_REQUEST) RelationState.NONE else null
        FriendAction.REMOVE -> if (state == RelationState.FRIENDS) RelationState.NONE else null
        FriendAction.BLOCK -> if (state == RelationState.BLOCKED) null else RelationState.BLOCKED
        FriendAction.UNBLOCK -> if (state == RelationState.BLOCKED) RelationState.NONE else null
    }

    /** Actions the screen may offer for this state. */
    fun available(state: RelationState): List<FriendAction> =
        FriendAction.values().filter { next(state, it) != null }

    /**
     * Picks one state from the documents that exist. A block I placed wins, then friendship,
     * then pending requests in either direction.
     */
    fun stateFrom(
        blockedByMe: Boolean,
        areFriends: Boolean,
        incomingPending: Boolean,
        outgoingPending: Boolean,
    ): RelationState = when {
        blockedByMe -> RelationState.BLOCKED
        areFriends -> RelationState.FRIENDS
        incomingPending -> RelationState.INCOMING_REQUEST
        outgoingPending -> RelationState.OUTGOING_REQUEST
        else -> RelationState.NONE
    }

    /** Chats open only between friends. */
    fun canMessage(state: RelationState): Boolean = state == RelationState.FRIENDS
}
