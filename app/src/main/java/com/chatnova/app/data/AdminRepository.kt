package com.chatnova.app.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import java.util.Date

/** One user row for the admin users list. Public profile fields only. */
data class AdminUser(
    val uid: String,
    val fullName: String,
    val username: String,
    val photoUrl: String?,
    val createdAtMs: Long?,
    val suspended: Boolean,
)

/** One report waiting for review. */
data class AdminReport(
    val id: String,
    val reporterUid: String,
    val reportedUid: String,
    val reason: String,
    val details: String,
    val status: String,
    val createdAtMs: Long?,
)

/** A story of a reported user, for content review. */
data class AdminStory(
    val id: String,
    val kind: String,
    val snippet: String,
    val createdAtMs: Long?,
    val removed: Boolean,
)

/** Counts taken from the database right now. Nothing here is estimated or made up. */
data class AdminHealth(
    val totalUsers: Long,
    val newUsersLast24h: Long,
    val openReports: Long,
    val suspendedAccounts: Long,
    val activeStories: Long,
    val takenAtMs: Long,
)

/**
 * Admin panel data. Every call is a real Firestore read or write, and the rules decide what is allowed:
 * - admin read of users, reports, stories and account_status
 * - admin write of account_status (suspend), reports (status only) and stories (removed = true only)
 * The client check in isAdmin() only decides whether the admin entry is shown. It is not the security check.
 */
class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    private val users = db.collection("users")
    private val reports = db.collection("reports")
    private val stories = db.collection("stories")
    private val accountStatus = db.collection("account_status")

    /** True when the signed-in user has the admin custom claim or an admins/{uid} document. */
    suspend fun isAdmin(uid: String): Boolean {
        val user = auth.currentUser ?: return false
        if (user.uid != uid) return false
        val claim = user.getIdToken(false).await().claims["admin"] == true
        if (claim) return true
        return db.collection("admins").document(uid).get().await().exists()
    }

    /** Real counts for the health screen. Each number is one count query. */
    suspend fun health(): AdminHealth = coroutineScope {
        val nowMs = System.currentTimeMillis()
        val dayAgo = Timestamp(Date(nowMs - DAY_MS))
        val now = Timestamp(Date(nowMs))
        val totalUsers = async { count(users) }
        val newUsers = async { count(users.whereGreaterThan("createdAt", dayAgo)) }
        val openReports = async { count(reports.whereEqualTo("status", "open")) }
        val suspended = async { count(accountStatus.whereEqualTo("suspended", true)) }
        val active = async { count(stories.whereGreaterThan("expiresAt", now).whereEqualTo("removed", false)) }
        AdminHealth(
            totalUsers = totalUsers.await(),
            newUsersLast24h = newUsers.await(),
            openReports = openReports.await(),
            suspendedAccounts = suspended.await(),
            activeStories = active.await(),
            takenAtMs = nowMs,
        )
    }

    /** Newest users first. Users with no creation time are not listed by this query. */
    suspend fun recentUsers(limit: Long = USER_LIMIT): List<AdminUser> {
        val snap = users.orderBy("createdAt", Query.Direction.DESCENDING).limit(limit).get().await()
        val suspended = suspendedIds()
        return snap.documents.map { doc ->
            AdminUser(
                uid = doc.id,
                fullName = doc.getString("fullName").orEmpty(),
                username = doc.getString("username").orEmpty(),
                photoUrl = doc.getString("photoUrl"),
                createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time,
                suspended = doc.id in suspended,
            )
        }
    }

    /** Reports still waiting for review, oldest last. Uses the status + createdAt index. */
    suspend fun openReports(limit: Long = REPORT_LIMIT): List<AdminReport> {
        val snap = reports.whereEqualTo("status", "open")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .get()
            .await()
        return snap.documents.map { reportOf(it) }
    }

    /** Active stories of one user, so an admin can take one down. Removed ones are shown with a flag. */
    suspend fun activeStories(ownerUid: String, limit: Long = STORY_REVIEW_LIMIT): List<AdminStory> {
        val snap = stories
            .whereEqualTo("ownerUid", ownerUid)
            .whereGreaterThan("expiresAt", Timestamp.now())
            .limit(limit)
            .get()
            .await()
        return snap.documents.map { doc ->
            val kind = doc.getString("kind").orEmpty()
            val text = doc.getString("text").orEmpty()
            val caption = doc.getString("caption").orEmpty()
            AdminStory(
                id = doc.id,
                kind = kind,
                snippet = text.ifBlank { caption }.take(80),
                createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time,
                removed = doc.getBoolean("removed") == true,
            )
        }
    }

    /** Suspends or restores an account. Blocks creating new content while suspended (enforced by rules). */
    suspend fun setSuspended(adminUid: String, targetUid: String, suspended: Boolean) {
        accountStatus.document(targetUid).set(
            mapOf(
                "suspended" to suspended,
                "updatedAt" to FieldValue.serverTimestamp(),
                "updatedBy" to adminUid,
            ),
            SetOptions.merge(),
        ).await()
    }

    /** Moves a report to resolved or dismissed. Rules allow only these three fields to change. */
    suspend fun setReportStatus(adminUid: String, reportId: String, status: String) {
        require(status == STATUS_RESOLVED || status == STATUS_DISMISSED) { "Ye status allowed nahi hai." }
        reports.document(reportId).update(
            mapOf(
                "status" to status,
                "reviewedAt" to FieldValue.serverTimestamp(),
                "reviewedBy" to adminUid,
            ),
        ).await()
    }

    /** Takes a story down. Sets removed = true; the rules accept no other change from admins. */
    suspend fun takeDownStory(storyId: String) {
        stories.document(storyId).update("removed", true).await()
    }

    private suspend fun suspendedIds(): Set<String> =
        accountStatus.whereEqualTo("suspended", true).limit(STATUS_LIMIT).get().await()
            .documents.map { it.id }.toSet()

    private suspend fun count(query: Query): Long =
        query.count().get(AggregateSource.SERVER).await().count

    private fun reportOf(doc: DocumentSnapshot): AdminReport = AdminReport(
        id = doc.id,
        reporterUid = doc.getString("reporterUid").orEmpty(),
        reportedUid = doc.getString("reportedUid").orEmpty(),
        reason = doc.getString("reason").orEmpty(),
        details = doc.getString("details").orEmpty(),
        status = doc.getString("status").orEmpty(),
        createdAtMs = doc.getTimestamp("createdAt")?.toDate()?.time,
    )

    companion object {
        const val STATUS_RESOLVED = "resolved"
        const val STATUS_DISMISSED = "dismissed"
        const val USER_LIMIT = 100L
        const val REPORT_LIMIT = 50L
        const val STORY_REVIEW_LIMIT = 20L
        const val STATUS_LIMIT = 500L
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
