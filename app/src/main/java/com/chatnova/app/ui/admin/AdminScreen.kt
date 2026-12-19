package com.chatnova.app.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chatnova.app.data.AdminReport
import com.chatnova.app.data.AdminRepository
import com.chatnova.app.data.AdminStory
import com.chatnova.app.data.AdminUser
import com.chatnova.app.data.Repositories
import com.chatnova.app.ui.components.EmptyState
import com.chatnova.app.ui.components.ErrorLine
import com.chatnova.app.ui.components.FullScreenLoading
import com.chatnova.app.ui.components.ProfileAvatar
import com.chatnova.app.util.TimeFormat

private fun tabLabel(tab: AdminTab): String = when (tab) {
    AdminTab.HEALTH -> "Health"
    AdminTab.USERS -> "Users"
    AdminTab.REPORTS -> "Reports"
}

/** Admin panel. Only opened from the profile tab when the signed-in user is an admin. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    repos: Repositories,
    myUid: String,
    onBack: () -> Unit,
) {
    val vm: AdminViewModel = viewModel(
        key = "admin_$myUid",
        factory = AdminViewModel.factory(repos, myUid),
    )
    val state by vm.state.collectAsState()
    val tabs = AdminTab.entries

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Admin panel") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            TabRow(selectedTabIndex = tabs.indexOf(state.tab)) {
                tabs.forEach { tab ->
                    Tab(
                        selected = state.tab == tab,
                        onClick = { vm.selectTab(tab) },
                        text = { Text(tabLabel(tab)) },
                    )
                }
            }
            ErrorLine(
                text = state.actionError,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            state.notice?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            when (state.tab) {
                AdminTab.HEALTH -> HealthPane(state = state, onRefresh = { vm.refreshHealth() })
                AdminTab.USERS -> UsersPane(
                    state = state,
                    myUid = myUid,
                    onRefresh = { vm.refreshUsers() },
                    onSetSuspended = { uid, suspended -> vm.setAccountSuspended(uid, suspended) },
                )
                AdminTab.REPORTS -> ReportsPane(
                    state = state,
                    onRefresh = { vm.refreshReports() },
                    onLoadStories = { uid -> vm.loadStories(uid) },
                    onSetStatus = { report, status -> vm.setReportStatus(report, status) },
                    onSuspend = { uid -> vm.setAccountSuspended(uid, true) },
                    onTakeDown = { uid, story -> vm.takeDownStory(uid, story) },
                )
            }
        }
    }
}

@Composable
private fun HealthPane(state: AdminState, onRefresh: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onRefresh, enabled = !state.healthLoading) {
                Text("Dobara load karein")
            }
            if (state.healthLoading) {
                Spacer(Modifier.width(12.dp))
                CircularProgressIndicator(modifier = Modifier.height(24.dp))
            }
        }
        ErrorLine(text = state.healthError)
        val h = state.health
        if (h == null) {
            if (!state.healthLoading && state.healthError == null) {
                Text("Abhi numbers nahi aaye.", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            Text(
                text = "Ye numbers abhi ke database se aaye hain. Akhri baar: ${TimeFormat.listTime(h.takenAtMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StatCard("Total users", h.totalUsers)
            StatCard("Naye users (last 24 ghante)", h.newUsersLast24h)
            StatCard("Open reports", h.openReports)
            StatCard("Suspended accounts", h.suspendedAccounts)
            StatCard("Active stories", h.activeStories)
        }
    }
}

@Composable
private fun StatCard(label: String, value: Long) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun UsersPane(
    state: AdminState,
    myUid: String,
    onRefresh: () -> Unit,
    onSetSuspended: (String, Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onRefresh, enabled = !state.usersLoading) {
                Text("Dobara load karein")
            }
        }
        ErrorLine(text = state.usersError, modifier = Modifier.padding(vertical = 8.dp))
        when {
            state.usersLoading && state.users.isEmpty() -> FullScreenLoading()
            state.users.isEmpty() && state.usersError == null -> EmptyState(
                icon = Icons.Filled.Info,
                title = "Koi user nahi mila",
                body = "Database mein abhi koi profile nahi hai.",
                modifier = Modifier.fillMaxSize(),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.users, key = { it.uid }) { user ->
                    UserRow(
                        user = user,
                        isSelf = user.uid == myUid,
                        enabled = state.busyKey == null,
                        onSetSuspended = onSetSuspended,
                    )
                }
            }
        }
    }
}

@Composable
private fun UserRow(
    user: AdminUser,
    isSelf: Boolean,
    enabled: Boolean,
    onSetSuspended: (String, Boolean) -> Unit,
) {
    val name = user.fullName.ifBlank { "User" }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileAvatar(photoUrl = user.photoUrl, name = name, avatarSize = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "@${user.username}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                user.createdAtMs?.let {
                    Text(
                        text = "Joined: ${TimeFormat.listTime(it)}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                if (user.suspended) {
                    Text(
                        text = "Suspended",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (!isSelf) {
                if (user.suspended) {
                    OutlinedButton(
                        onClick = { onSetSuspended(user.uid, false) },
                        enabled = enabled,
                    ) { Text("Restore") }
                } else {
                    Button(
                        onClick = { onSetSuspended(user.uid, true) },
                        enabled = enabled,
                    ) { Text("Suspend") }
                }
            }
        }
    }
}

@Composable
private fun ReportsPane(
    state: AdminState,
    onRefresh: () -> Unit,
    onLoadStories: (String) -> Unit,
    onSetStatus: (AdminReport, String) -> Unit,
    onSuspend: (String) -> Unit,
    onTakeDown: (String, AdminStory) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onRefresh, enabled = !state.reportsLoading) {
                Text("Dobara load karein")
            }
        }
        ErrorLine(text = state.reportsError, modifier = Modifier.padding(vertical = 8.dp))
        when {
            state.reportsLoading && state.reports.isEmpty() -> FullScreenLoading()
            state.reports.isEmpty() && state.reportsError == null -> EmptyState(
                icon = Icons.Filled.Info,
                title = "Koi open report nahi",
                body = "Jab koi report aayega, yahan dikhega.",
                modifier = Modifier.fillMaxSize(),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.reports, key = { it.id }) { report ->
                    ReportCard(
                        report = report,
                        reportedName = state.names[report.reportedUid] ?: "User",
                        stories = state.stories[report.reportedUid],
                        enabled = state.busyKey == null,
                        onLoadStories = onLoadStories,
                        onSetStatus = onSetStatus,
                        onSuspend = onSuspend,
                        onTakeDown = onTakeDown,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportCard(
    report: AdminReport,
    reportedName: String,
    stories: List<AdminStory>?,
    enabled: Boolean,
    onLoadStories: (String) -> Unit,
    onSetStatus: (AdminReport, String) -> Unit,
    onSuspend: (String) -> Unit,
    onTakeDown: (String, AdminStory) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Text(
                text = "Reported user: $reportedName",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(text = "Reason: ${report.reason}", style = MaterialTheme.typography.bodyMedium)
            if (report.details.isNotBlank()) {
                Text(text = report.details, style = MaterialTheme.typography.bodyMedium)
            }
            report.createdAtMs?.let {
                Text(
                    text = TimeFormat.listTime(it),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    onClick = { onLoadStories(report.reportedUid) },
                    enabled = enabled,
                ) { Text("Stories dekho") }
                TextButton(
                    onClick = { onSetStatus(report, AdminRepository.STATUS_DISMISSED) },
                    enabled = enabled,
                ) { Text("Dismiss") }
                TextButton(
                    onClick = { onSetStatus(report, AdminRepository.STATUS_RESOLVED) },
                    enabled = enabled,
                ) { Text("Resolve") }
            }
            Button(
                onClick = { onSuspend(report.reportedUid) },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Is user ka account suspend karein") }

            stories?.let { list ->
                Spacer(Modifier.height(8.dp))
                if (list.isEmpty()) {
                    Text(
                        text = "Is user ki koi active story nahi hai.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                list.forEach { story ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = story.snippet.ifBlank { story.kind },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            story.createdAtMs?.let {
                                Text(
                                    text = TimeFormat.listTime(it),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        if (story.removed) {
                            Text(
                                text = "Hata diya gaya",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            OutlinedButton(
                                onClick = { onTakeDown(report.reportedUid, story) },
                                enabled = enabled,
                            ) { Text("Story hataayein") }
                        }
                    }
                }
            }
        }
    }
}
