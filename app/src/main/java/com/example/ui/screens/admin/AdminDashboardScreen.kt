package com.example.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SalesTrendChart
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCompactInr
import com.example.viewmodel.AdminUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AdminDashboardScreen(
    state: AdminUiState,
    onNavigateTab: (Int) -> Unit,
    onNavigateModule: (String) -> Unit
) {
    val branchId = state.selectedBranchId
    val filteredOrders = remember(state.orders, branchId) {
        state.orders.filter { branchId == "ALL" || it.branchId == branchId }
    }
    val filteredPos = remember(state.posTransactions, branchId) {
        state.posTransactions.filter { branchId == "ALL" || it.branchId == branchId }
    }
    val filteredInv = remember(state.inventory, branchId) {
        state.inventory.filter { branchId == "ALL" || it.branchId == branchId }
    }
    val filteredExpenses = remember(state.expenses, branchId) {
        state.expenses.filter { branchId == "ALL" || it.branchId == branchId }
    }

    val startOfToday = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }.timeInMillis / 1000L
    }

    val todaySales = remember(filteredOrders, filteredPos, startOfToday) {
        val ord = filteredOrders
            .filter { (it.createdAt?.seconds ?: 0L) >= startOfToday && it.orderStatus !in listOf("Cancelled", "Refunded") }
            .sumOf { it.totalAmount }
        val pos = filteredPos
            .filter { (it.createdAt?.seconds ?: 0L) >= startOfToday && it.status == "Completed" }
            .sumOf { it.totalAmount }
        ord + pos
    }

    val totalRevenue = remember(filteredOrders, filteredPos) {
        filteredOrders.filter { it.orderStatus !in listOf("Cancelled", "Refunded") }.sumOf { it.totalAmount } +
            filteredPos.filter { it.status == "Completed" }.sumOf { it.totalAmount }
    }
    val totalExpenses = remember(filteredExpenses) { filteredExpenses.sumOf { it.amount } }
    val netProfit = totalRevenue - totalExpenses
    val cashInHand = state.openCashShift?.expectedCash ?: filteredPos.filter { it.paymentMethod == "Cash" }.sumOf { it.totalAmount }
    val receivables = remember(state.creditEntries) {
        state.creditEntries.sumOf { if (it.entryType == "CreditSale") it.amount else -it.amount }.coerceAtLeast(0.0)
    }
    val payables = remember(state.suppliers) { state.suppliers.sumOf { it.outstandingBalance } }
    val lowStockList = remember(filteredInv) { filteredInv.filter { it.availableStock <= it.minStockLevel } }
    val pendingOrders = remember(filteredOrders) {
        filteredOrders.filter { it.orderStatus in listOf("Placed", "Accepted", "Processing") }
    }

    val chartPoints = remember(filteredOrders, filteredPos) {
        val fmt = SimpleDateFormat("dd MMM", Locale.getDefault())
        val map = linkedMapOf<String, Double>()
        for (daysAgo in 4 downTo 0) {
            val d = Date(System.currentTimeMillis() - daysAgo * 86_400_000L)
            map[fmt.format(d)] = 0.0
        }
        filteredOrders.filter { it.orderStatus !in listOf("Cancelled", "Refunded") }.forEach { o ->
            val key = fmt.format(Date((o.createdAt?.seconds ?: (System.currentTimeMillis() / 1000)) * 1000))
            if (map.containsKey(key)) map[key] = (map[key] ?: 0.0) + o.totalAmount
        }
        filteredPos.filter { it.status == "Completed" }.forEach { p ->
            val key = fmt.format(Date((p.createdAt?.seconds ?: (System.currentTimeMillis() / 1000)) * 1000))
            if (map.containsKey(key)) map[key] = (map[key] ?: 0.0) + p.totalAmount
        }
        map.entries.map { it.key to it.value }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(state.business?.businessName.orEmpty(), style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Plan: ${state.business?.subscriptionTier ?: "BASIC"} • ${state.branches.size} branch(es)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(label = state.business?.status ?: "Approved")
            }
        }

        // Quick Actions Row
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onNavigateTab(2) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PointOfSale, contentDescription = null)
                    Text(" New Bill")
                }
                OutlinedButton(onClick = { onNavigateModule("ai") }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Text(" AI Advisor")
                }
            }
        }

        // 8 Clickable KPI Cards (4 rows x 2 columns)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Today's Sales",
                        value = formatCompactInr(todaySales),
                        icon = Icons.Default.TrendingUp,
                        onClick = { onNavigateModule("reports") },
                        modifier = Modifier.weight(1f),
                        testTag = "kpi_today_sales"
                    )
                    KpiMetricCard(
                        title = "Total Orders",
                        value = "${filteredOrders.size + filteredPos.size}",
                        icon = Icons.Default.ShoppingBag,
                        tint = MaterialTheme.colorScheme.secondary,
                        onClick = { onNavigateTab(3) },
                        modifier = Modifier.weight(1f),
                        testTag = "kpi_total_orders"
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Net Profit",
                        value = formatCompactInr(netProfit),
                        icon = Icons.Default.AttachMoney,
                        onClick = { onNavigateModule("reports") },
                        modifier = Modifier.weight(1f),
                        testTag = "kpi_net_profit"
                    )
                    KpiMetricCard(
                        title = "Cash Register",
                        value = formatCompactInr(cashInHand),
                        icon = Icons.Default.AccountBalanceWallet,
                        onClick = { onNavigateTab(2) },
                        modifier = Modifier.weight(1f),
                        testTag = "kpi_cash_register"
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Receivables (Udhaar)",
                        value = formatCompactInr(receivables),
                        icon = Icons.Default.ReceiptLong,
                        tint = MaterialTheme.colorScheme.secondary,
                        onClick = { onNavigateModule("credit") },
                        modifier = Modifier.weight(1f),
                        testTag = "kpi_receivables"
                    )
                    KpiMetricCard(
                        title = "Supplier Payables",
                        value = formatCompactInr(payables),
                        icon = Icons.Default.Store,
                        tint = MaterialTheme.colorScheme.tertiary,
                        onClick = { onNavigateModule("suppliers") },
                        modifier = Modifier.weight(1f),
                        testTag = "kpi_payables"
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Low Stock Alerts",
                        value = "${lowStockList.size}",
                        icon = Icons.Default.Warning,
                        tint = MaterialTheme.colorScheme.tertiary,
                        onClick = { onNavigateModule("inventory") },
                        modifier = Modifier.weight(1f),
                        testTag = "kpi_low_stock"
                    )
                    KpiMetricCard(
                        title = "Expenses",
                        value = formatCompactInr(totalExpenses),
                        icon = Icons.Default.MoneyOff,
                        tint = MaterialTheme.colorScheme.tertiary,
                        onClick = { onNavigateModule("expenses") },
                        modifier = Modifier.weight(1f),
                        testTag = "kpi_expenses"
                    )
                }
            }
        }

        // Sales Trend Chart Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("5-Day Revenue Trend", style = MaterialTheme.typography.titleMedium)
                    SalesTrendChart(points = chartPoints)
                }
            }
        }

        // Quick Module Shortcuts
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onNavigateTab(1) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.AddBox, contentDescription = null)
                    Text(" Products")
                }
                OutlinedButton(onClick = { onNavigateModule("inventory") }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Inventory, contentDescription = null)
                    Text(" Inventory")
                }
            }
        }

        // Pending Orders & Low Stock Alerts
        if (pendingOrders.isNotEmpty() || lowStockList.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Attention Required", style = MaterialTheme.typography.titleMedium)
                        if (pendingOrders.isNotEmpty()) {
                            Text("${pendingOrders.size} active online order(s) awaiting fulfillment.")
                        }
                        lowStockList.take(4).forEach { inv ->
                            Text(
                                "• Low stock: ${inv.productName} (${inv.availableStock} left, min ${inv.minStockLevel})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }
        }
    }
}
