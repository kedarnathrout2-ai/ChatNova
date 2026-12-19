package com.chatnova.app.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chatnova.app.data.AdminHealth
import com.chatnova.app.data.AdminRepository
import com.chatnova.app.data.AdminReport
import com.chatnova.app.data.AdminStory
import com.chatnova.app.data.AdminUser
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.friendlyError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AdminTab { HEALTH, USERS, REPORTS }

data class AdminState(
    val tab: AdminTab = AdminTab.HEALTH,
    val health: AdminHealth? = null,
    val healthLoading: Boolean = false,
    val healthError: String? = null,
    val users: List<AdminUser> = emptyList(),
    val usersLoading: Boolean = false,
    val usersError: String? = null,
    val reports: List<AdminReport> = emptyList(),
    val reportsLoading: Boolean = false,
    val reportsError: String? = null,
    /** Display names of reported users, keyed by uid. Missing names show as "User". */
    val names: Map<String, String> = emptyMap(),
    /** Active stories of a reported user, keyed by that user's uid. Loaded on request. */
    val stories: Map<String, List<AdminStory>> = emptyMap(),
    /** Key of the row whose action is running. Other action buttons wait until it finishes. */
    val busyKey: String? = null,
    val notice: String? = null,
    val actionError: String? = null,
)

/**
 * Admin panel. Every action calls the real repository; the rules decide what is allowed.
 * Shows real data only: no sample rows, no placeholder counts.
 */
class AdminViewModel(
    private val admin: AdminRepository,
    private val repos: Repositories,
    private val myUid: String,
) : ViewModel() {

    private val _state = MutableStateFlow(AdminState())
    val state: StateFlow<AdminState> = _state.asStateFlow()

    init {
        refreshHealth()
    }

    fun selectTab(tab: AdminTab) {
        _state.update { it.copy(tab = tab, notice = null, actionError = null) }
        when (tab) {
            AdminTab.HEALTH -> refreshHealth()
            AdminTab.USERS -> refreshUsers()
            AdminTab.REPORTS -> refreshReports()
        }
    }

    fun refreshHealth() {
        viewModelScope.launch {
            _state.update { it.copy(healthLoading = true, healthError = null) }
            guard { admin.health() }.fold(
                onSuccess = { h -> _state.update { it.copy(health = h, healthLoading = false) } },
                onFailure = { e -> _state.update { it.copy(healthLoading = false, healthError = friendlyError(e)) } },
            )
        }
    }

    fun refreshUsers() {
        viewModelScope.launch {
            _state.update { it.copy(usersLoading = true, usersError = null) }
            guard { admin.recentUsers() }.fold(
                onSuccess = { list -> _state.update { it.copy(users = list, usersLoading = false) } },
                onFailure = { e -> _state.update { it.copy(usersLoading = false, usersError = friendlyError(e)) } },
            )
        }
    }

    fun refreshReports() {
        viewModelScope.launch {
            _state.update { it.copy(reportsLoading = true, reportsError = null) }
            guard { admin.openReports() }.fold(
                onSuccess = { list ->
                    _state.update { it.copy(reports = list, reportsLoading = false) }
                    loadNames(list.map { it.reportedUid }.distinct())
                },
                onFailure = { e -> _state.update { it.copy(reportsLoading = false, reportsError = friendlyError(e)) } },
            )
        }
    }

    /** Suspends or restores an account. Users cannot suspend themselves. */
    fun setAccountSuspended(targetUid: String, suspended: Boolean) {
        if (_state.value.busyKey != null) return
        if (targetUid == myUid) {
            _state.update { it.copy(actionError = "Aap apna account suspend nahi kar sakte.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busyKey = "user:$targetUid", notice = null, actionError = null) }
            guard { admin.setSuspended(myUid, targetUid, suspended) }.fold(
                onSuccess = {
                    _state.update { s ->
                        s.copy(
                            busyKey = null,
                            users = s.users.map { u -> if (u.uid == targetUid) u.copy(suspended = suspended) else u },
                            notice = if (suspended) "Account band kar diya gaya." else "Account wapas chalu kar diya gaya.",
                        )
                    }
                },
                onFailure = { e -> _state.update { it.copy(busyKey = null, actionError = friendlyError(e)) } },
            )
        }
    }

    /** Moves a report to resolved or dismissed. It leaves the open list once saved. */
    fun setReportStatus(report: AdminReport, status: String) {
        if (_state.value.busyKey != null) return
        viewModelScope.launch {
            _state.update { it.copy(busyKey = "report:${report.id}", notice = null, actionError = null) }
            guard { admin.setReportStatus(myUid, report.id, status) }.fold(
                onSuccess = {
                    _state.update { s ->
                        s.copy(
                            busyKey = null,
                            reports = s.reports.filterNot { it.id == report.id },
                            notice = if (status == AdminRepository.STATUS_RESOLVED) "Report resolve ho gaya." else "Report dismiss ho gaya.",
                        )
                    }
                },
                onFailure = { e -> _state.update { it.copy(busyKey = null, actionError = friendlyError(e)) } },
            )
        }
    }

    /** Loads the active stories of a reported user so an admin can take one down. */
    fun loadStories(ownerUid: String) {
        if (_state.value.busyKey != null) return
        viewModelScope.launch {
            _state.update { it.copy(busyKey = "stories:$ownerUid", notice = null, actionError = null) }
            guard { admin.activeStories(ownerUid) }.fold(
                onSuccess = { list ->
                    _state.update { s ->
                        s.copy(busyKey = null, stories = s.stories + (ownerUid to list))
                    }
                },
                onFailure = { e -> _state.update { it.copy(busyKey = null, actionError = friendlyError(e)) } },
            )
        }
    }

    /** Takes a story down (removed = true). The story stays in the database for the record. */
    fun takeDownStory(ownerUid: String, story: AdminStory) {
        if (_state.value.busyKey != null) return
        viewModelScope.launch {
            _state.update { it.copy(busyKey = "story:${story.id}", notice = null, actionError = null) }
            guard { admin.takeDownStory(story.id) }.fold(
                onSuccess = {
                    _state.update { s ->
                        val updated = s.stories[ownerUid].orEmpty().map { st ->
                            if (st.id == story.id) st.copy(removed = true) else st
                        }
                        s.copy(
                            busyKey = null,
                            stories = s.stories + (ownerUid to updated),
                            notice = "Story hata diya gaya.",
                        )
                    }
                },
                onFailure = { e -> _state.update { it.copy(busyKey = null, actionError = friendlyError(e)) } },
            )
        }
    }

    private suspend fun loadNames(uids: List<String>) {
        val found = mutableMapOf<String, String>()
        for (uid in uids) {
            try {
                repos.users.getPublicProfile(uid)?.let { found[uid] = it.fullName.ifBlank { "User" } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Name stays unknown; the report is still shown.
            }
        }
        _state.update { it.copy(names = it.names + found) }
    }

    private suspend fun <T> guard(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        fun factory(repos: Repositories, myUid: String) = viewModelFactory {
            initializer { AdminViewModel(repos.admin, repos, myUid) }
        }
    }
}
