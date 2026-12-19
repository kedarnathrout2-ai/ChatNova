package com.chatnova.app.data

/**
 * Pure group rules. The same checks are enforced in firestore.rules
 * (membership doc exists, role == 'admin'). These functions keep the app's buttons consistent with that.
 */
object GroupRules {
    /** Matches validGroupName in firestore.rules (1 to 50 characters). */
    const val NAME_MAX = 50
    const val MAX_MEMBERS = 256

    enum class Role {
        ADMIN,
        MEMBER;

        companion object {
            fun fromRaw(raw: String?): Role? = when (raw) {
                "admin" -> ADMIN
                "member" -> MEMBER
                else -> null
            }
        }
    }

    /** Returns an error line, or null when the name is usable. */
    fun validateName(name: String): String? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> "Group ka naam likhiye."
            trimmed.length > NAME_MAX -> "Group ka naam $NAME_MAX akshar tak ho sakta hai."
            else -> null
        }
    }

    /** Any member can post, if the membership exists. */
    fun canPost(role: Role?): Boolean = role != null

    fun canAddMember(actorRole: Role?, candidateUid: String, actorUid: String, members: Set<String>): Boolean =
        actorRole == Role.ADMIN &&
            candidateUid != actorUid &&
            candidateUid !in members &&
            members.size < MAX_MEMBERS

    /** Admins remove other people. To leave, a member uses canLeave. */
    fun canRemoveMember(actorRole: Role?, actorUid: String, targetUid: String): Boolean =
        actorRole == Role.ADMIN && actorUid != targetUid

    fun canPromote(actorRole: Role?, actorUid: String, targetUid: String, targetRole: Role?): Boolean =
        actorRole == Role.ADMIN && actorUid != targetUid && targetRole == Role.MEMBER

    fun canDemote(actorRole: Role?, actorUid: String, targetUid: String, targetRole: Role?, adminCount: Int): Boolean =
        actorRole == Role.ADMIN && actorUid != targetUid && targetRole == Role.ADMIN && adminCount > 1

    /** Leaving is allowed for anyone, except the last admin, who must make another admin first. */
    fun canLeave(role: Role?, adminCount: Int): Boolean = when (role) {
        null -> false
        Role.ADMIN -> adminCount > 1
        Role.MEMBER -> true
    }

    fun canDeleteGroup(role: Role?): Boolean = role == Role.ADMIN

    /** Only admins may change the name or the picture. */
    fun canEditInfo(role: Role?): Boolean = role == Role.ADMIN
}
