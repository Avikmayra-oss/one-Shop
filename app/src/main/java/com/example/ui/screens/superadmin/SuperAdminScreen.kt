package com.example.ui.screens.superadmin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.Business
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.StatusPill
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.SuperAdminUiState
import com.example.viewmodel.SuperAdminViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminScreen(
    authState: AuthUiState,
    state: SuperAdminUiState,
    vm: SuperAdminViewModel,
    onSwitchRole: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) } // 0: Queue, 1: Subscriptions, 2: Announcements, 3: Moderation
    var rejectTarget by remember { mutableStateOf<Business?>(null) }
    var rejectReason by remember { mutableStateOf("") }
    var subTarget by remember { mutableStateOf<Business?>(null) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { vm.start() }

    LaunchedEffect(state.bannerMessage, state.errorMessage) {
        val msg = state.bannerMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearMessages()
        }
    }

    val pendingCount = state.allBusinesses.count { it.status in listOf("Submitted", "UnderReview", "Draft") }
    val approvedCount = state.allBusinesses.count { it.status == "Approved" }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("ONE SHOP Super Admin")
                    }
                },
                actions = {
                    IconButton(onClick = onSwitchRole, modifier = Modifier.testTag("superadmin_switch_role")) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Role")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Verification ($pendingCount)") })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Plans (${state.allBusinesses.size})") })
                FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("Announcements (${state.announcements.size})") })
                FilterChip(selected = tab == 3, onClick = { tab = 3 }, label = { Text("Moderation (${state.reportedReviews.size})") })
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMetricCard(
                            title = "Total Businesses",
                            value = "${state.allBusinesses.size}",
                            icon = Icons.Default.Storefront,
                            onClick = { tab = 1 },
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            title = "Pending Review",
                            value = "$pendingCount",
                            icon = Icons.Default.PendingActions,
                            tint = MaterialTheme.colorScheme.secondary,
                            onClick = { tab = 0 },
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            title = "Approved Live",
                            value = "$approvedCount",
                            icon = Icons.Default.CheckCircle,
                            onClick = { tab = 1 },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                when (tab) {
                    0 -> {
                        if (state.allBusinesses.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = "No business applications yet",
                                    subtitle = "Submitted shops appear here for verification.",
                                    showIllustration = false
                                )
                            }
                        } else {
                            items(state.allBusinesses, key = { "sa_q_${it.id}" }) { biz ->
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(biz.businessName, style = MaterialTheme.typography.titleMedium)
                                                Text("${biz.ownerName} • ${biz.ownerMobile} • ${biz.city}", style = MaterialTheme.typography.bodySmall)
                                                Text("Categories: ${biz.categories.joinToString()}", style = MaterialTheme.typography.labelSmall)
                                            }
                                            StatusPill(label = biz.status)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (biz.status != "Approved") {
                                                Button(
                                                    onClick = { vm.updateApproval(biz, "Approved") },
                                                    modifier = Modifier.testTag("approve_biz_${biz.id}")
                                                ) { Text("Approve") }
                                            }
                                            if (biz.status != "Rejected") {
                                                OutlinedButton(
                                                    onClick = { rejectReason = ""; rejectTarget = biz },
                                                    modifier = Modifier.testTag("reject_biz_${biz.id}")
                                                ) { Text("Reject") }
                                            }
                                            if (biz.status == "Approved") {
                                                TextButton(onClick = { vm.updateApproval(biz, "Suspended", "Suspended by Super Admin") }) {
                                                    Text("Suspend", color = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        items(state.allBusinesses, key = { "sa_sub_${it.id}" }) { biz ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(biz.businessName, style = MaterialTheme.typography.titleMedium)
                                        Text("${biz.subscriptionTier} • ${biz.subscriptionStatus}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    OutlinedButton(onClick = { subTarget = biz }) { Text("Change Plan") }
                                }
                            }
                        }
                    }
                    2 -> {
                        item {
                            Button(onClick = { showAnnouncementDialog = true }, modifier = Modifier.testTag("new_announcement_button")) {
                                Text("+ New Global Announcement")
                            }
                        }
                        items(state.announcements, key = { it.id }) { ann ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ann.title, style = MaterialTheme.typography.titleSmall)
                                        Text(ann.message, style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = { vm.deleteAnnouncement(ann.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete")
                                    }
                                }
                            }
                        }
                    }
                    3 -> {
                        if (state.reportedReviews.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = "No reported reviews",
                                    subtitle = "Flagged customer reviews appear here for moderation.",
                                    showIllustration = false
                                )
                            }
                        } else {
                            items(state.reportedReviews, key = { it.id }) { rev ->
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("${rev.customerName} (${rev.rating}★)", style = MaterialTheme.typography.titleSmall)
                                        Text(rev.comment, style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { vm.moderateReview(rev, hide = true) }) { Text("Hide Review") }
                                            OutlinedButton(onClick = { vm.moderateReview(rev, hide = false) }) { Text("Keep Visible") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    rejectTarget?.let { biz ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = { Text("Reject ${biz.businessName}") },
            text = { OutlinedTextField(value = rejectReason, onValueChange = { rejectReason = it }, label = { Text("Reason / Requested Fixes") }) },
            confirmButton = {
                Button(onClick = { vm.updateApproval(biz, "Rejected", rejectReason); rejectTarget = null }) { Text("Reject") }
            },
            dismissButton = { TextButton(onClick = { rejectTarget = null }) { Text("Cancel") } }
        )
    }

    subTarget?.let { biz ->
        var tier by remember(biz) { mutableStateOf(biz.subscriptionTier) }
        var status by remember(biz) { mutableStateOf(biz.subscriptionStatus) }
        AlertDialog(
            onDismissRequest = { subTarget = null },
            title = { Text("Manage Plan • ${biz.businessName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tier")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("BASIC", "GROWTH", "PREMIUM").forEach { t ->
                            FilterChip(selected = tier == t, onClick = { tier = t }, label = { Text(t) })
                        }
                    }
                    Text("Status")
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Trial", "Active", "Grace", "Expired").forEach { s ->
                            FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { vm.updateSubscription(biz.id, tier, status); subTarget = null }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { subTarget = null }) { Text("Cancel") } }
        )
    }

    if (showAnnouncementDialog) {
        var title by remember { mutableStateOf("") }
        var msg by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            title = { Text("Publish Platform Announcement") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") })
                    OutlinedTextField(value = msg, onValueChange = { msg = it }, label = { Text("Message *") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.createAnnouncement(title, msg, authState.user?.uid.orEmpty())
                        showAnnouncementDialog = false
                    },
                    enabled = title.isNotBlank() && msg.isNotBlank()
                ) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showAnnouncementDialog = false }) { Text("Cancel") } }
        )
    }
}
