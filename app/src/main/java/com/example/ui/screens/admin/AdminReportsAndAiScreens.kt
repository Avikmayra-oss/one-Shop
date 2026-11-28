package com.example.ui.screens.admin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.InvoiceDocumentData
import com.example.core.InvoiceLine
import com.example.core.InvoicePdfHelper
import com.example.ui.components.StatusPill
import com.example.ui.components.formatInr
import com.example.viewmodel.AdminUiState
import com.example.viewmodel.AdminViewModel
import java.util.Calendar

@Composable
fun AdminReportsScreen(state: AdminUiState) {
    val context = LocalContext.current
    var rangePreset by remember { mutableStateOf("This Month") }

    val (startSec, endSec) = remember(rangePreset) {
        val cal = Calendar.getInstance()
        val now = System.currentTimeMillis() / 1000L
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        val todayStart = cal.timeInMillis / 1000L
        when (rangePreset) {
            "Today" -> todayStart to (now + 60)
            "Yesterday" -> (todayStart - 86400L) to todayStart
            "This Week" -> (todayStart - 6 * 86400L) to (now + 60)
            "Previous Month" -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val thisMonthStart = cal.timeInMillis / 1000L
                cal.add(Calendar.MONTH, -1)
                (cal.timeInMillis / 1000L) to thisMonthStart
            }
            else -> { // This Month
                cal.set(Calendar.DAY_OF_MONTH, 1)
                (cal.timeInMillis / 1000L) to (now + 60)
            }
        }
    }

    val branchFilter = state.selectedBranchId
    val orders = remember(state.orders, branchFilter, startSec, endSec) {
        state.orders.filter {
            (branchFilter == "ALL" || it.branchId == branchFilter) &&
                it.orderStatus !in listOf("Cancelled", "Refunded") &&
                (it.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L)) in startSec..endSec
        }
    }
    val posBills = remember(state.posTransactions, branchFilter, startSec, endSec) {
        state.posTransactions.filter {
            (branchFilter == "ALL" || it.branchId == branchFilter) &&
                it.status == "Completed" &&
                (it.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L)) in startSec..endSec
        }
    }
    val expenses = remember(state.expenses, branchFilter, startSec, endSec) {
        state.expenses.filter {
            (branchFilter == "ALL" || it.branchId == branchFilter) &&
                (it.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L)) in startSec..endSec
        }
    }

    val onlineSales = orders.sumOf { it.totalAmount }
    val posSales = posBills.sumOf { it.totalAmount }
    val totalRevenue = onlineSales + posSales
    val taxCollected = orders.sumOf { it.taxAmount } + posBills.sumOf { it.taxAmount }
    val prodCostMap = remember(state.products) { state.products.associate { it.id to it.purchasePrice } }
    val estCogs = (orders.flatMap { it.items } + posBills.flatMap { it.items }).sumOf { line ->
        (prodCostMap[line.productId] ?: 0.0) * line.quantity
    }
    val grossProfit = totalRevenue - estCogs
    val totalExpenses = expenses.sumOf { it.amount }
    val netProfit = grossProfit - totalExpenses
    val receivables = state.creditEntries.sumOf { if (it.entryType == "CreditSale") it.amount else -it.amount }.coerceAtLeast(0.0)
    val payables = state.suppliers.sumOf { it.outstandingBalance }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Financial Reports & P&L", style = MaterialTheme.typography.headlineSmall)

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Today", "Yesterday", "This Week", "This Month", "Previous Month").forEach { preset ->
                FilterChip(
                    selected = rangePreset == preset,
                    onClick = { rangePreset = preset },
                    label = { Text(preset) }
                )
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = MaterialTheme.shapes.large) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportLine("Online Sales (${orders.size})", formatInr(onlineSales))
                ReportLine("POS Sales (${posBills.size})", formatInr(posSales))
                ReportLine("Total Revenue", formatInr(totalRevenue), bold = true)
                ReportLine("Tax Collected", formatInr(taxCollected))
                ReportLine("Estimated COGS", formatInr(estCogs))
                ReportLine("Gross Profit", formatInr(grossProfit), bold = true)
                ReportLine("Operating Expenses (${expenses.size})", formatInr(totalExpenses))
                HorizontalDivider()
                ReportLine("Net Profit ($rangePreset)", formatInr(netProfit), bold = true)
                ReportLine("Customer Udhaar Receivables", formatInr(receivables))
                ReportLine("Supplier Payables", formatInr(payables))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    val csv = InvoicePdfHelper.exportCsvReport(
                        context = context,
                        filename = "OneShop_Report_${rangePreset.replace(" ", "_")}.csv",
                        headers = listOf("Metric", "Amount (INR)"),
                        rows = listOf(
                            listOf("Period", rangePreset),
                            listOf("Online Sales", "%.2f".format(onlineSales)),
                            listOf("POS Sales", "%.2f".format(posSales)),
                            listOf("Total Revenue", "%.2f".format(totalRevenue)),
                            listOf("Tax Collected", "%.2f".format(taxCollected)),
                            listOf("Estimated COGS", "%.2f".format(estCogs)),
                            listOf("Gross Profit", "%.2f".format(grossProfit)),
                            listOf("Expenses", "%.2f".format(totalExpenses)),
                            listOf("Net Profit", "%.2f".format(netProfit)),
                            listOf("Receivables", "%.2f".format(receivables)),
                            listOf("Payables", "%.2f".format(payables))
                        )
                    )
                    InvoicePdfHelper.shareFile(context, csv, "text/csv", "Export CSV Report")
                },
                modifier = Modifier.weight(1f).testTag("export_csv_button")
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Text(" Export CSV")
            }
            Button(
                onClick = {
                    val pdf = InvoicePdfHelper.generateInvoicePdf(
                        context,
                        InvoiceDocumentData(
                            invoiceNumber = "RPT-${rangePreset.replace(" ", "").uppercase()}",
                            businessName = state.business?.businessName ?: "ONE SHOP",
                            branchName = state.activeBranch?.branchName ?: "All Branches",
                            branchAddress = state.business?.address.orEmpty(),
                            dateMillis = System.currentTimeMillis(),
                            customerName = "Financial Statement ($rangePreset)",
                            customerMobile = "",
                            lines = listOf(
                                InvoiceLine("Online Sales (${orders.size})", 1, onlineSales, 0.0, onlineSales),
                                InvoiceLine("POS Sales (${posBills.size})", 1, posSales, 0.0, posSales),
                                InvoiceLine("Estimated COGS", 1, estCogs, 0.0, estCogs),
                                InvoiceLine("Operating Expenses", 1, totalExpenses, 0.0, totalExpenses)
                            ),
                            subtotal = totalRevenue,
                            discount = estCogs + totalExpenses,
                            tax = taxCollected,
                            deliveryFee = 0.0,
                            grandTotal = netProfit,
                            paymentMethod = "P&L Summary",
                            paymentStatus = "Verified"
                        )
                    )
                    InvoicePdfHelper.printPdfFile(context, pdf, "OneShop_PL_$rangePreset")
                },
                modifier = Modifier.weight(1f).testTag("print_report_pdf_button")
            ) {
                Icon(Icons.Default.Print, contentDescription = null)
                Text(" Print PDF")
            }
        }
    }
}

@Composable
private fun ReportLine(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium)
        Text(value, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, color = if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun AdminAiAdvisorScreen(state: AdminUiState, adminVm: AdminViewModel) {
    var prompt by remember { mutableStateOf("Summarize today's store performance, low-stock reorder estimates, and top-selling items.") }
    val presets = listOf(
        "What should I reorder first?",
        "Summarize my sales vs expenses",
        "Which products are driving top sales?"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("AI Business Advisor", style = MaterialTheme.typography.headlineSmall)
        }
        Text(
            "Powered by Firebase AI Logic. Forecasts and reorder suggestions are clearly labeled estimates based on your live store metrics.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { q ->
                FilterChip(
                    selected = prompt == q,
                    onClick = { prompt = q; adminVm.askAiAssistant(q) },
                    label = { Text(q) }
                )
            }
        }

        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text("Ask a question about your store") },
            modifier = Modifier.fillMaxWidth().testTag("ai_prompt_input")
        )

        Button(
            onClick = { adminVm.askAiAssistant(prompt) },
            enabled = prompt.isNotBlank() && !state.aiLoading,
            modifier = Modifier.fillMaxWidth().testTag("ai_ask_button")
        ) {
            if (state.aiLoading) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("Analyze Store Data")
            }
        }

        state.aiError?.let { err ->
            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.medium) {
                Text(err, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.padding(12.dp))
            }
        }

        if (state.aiResponse.isNotBlank()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = MaterialTheme.shapes.large) {
                Text(state.aiResponse, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
fun AdminBusinessSettingsScreen(
    state: AdminUiState,
    adminVm: AdminViewModel,
    onRegisterNewBusiness: () -> Unit
) {
    val biz = state.business ?: return
    var name by remember(biz) { mutableStateOf(biz.businessName) }
    var desc by remember(biz) { mutableStateOf(biz.description) }
    var hours by remember(biz) { mutableStateOf(biz.operatingHours) }
    var delivery by remember(biz) { mutableStateOf(biz.deliveryEnabled) }
    var pickup by remember(biz) { mutableStateOf(biz.pickupEnabled) }
    var credit by remember(biz) { mutableStateOf(biz.creditEnabled) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Business Settings & Subscription", style = MaterialTheme.typography.headlineSmall)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Current Plan: ${biz.subscriptionTier}", style = MaterialTheme.typography.titleMedium)
                    StatusPill(label = biz.subscriptionStatus)
                }
                Text("Plan upgrades are managed securely by ONE SHOP Super Admin.", style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Business Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("Operating Hours") }, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Delivery Enabled")
            Switch(checked = delivery, onCheckedChange = { delivery = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Store Pickup Enabled")
            Switch(checked = pickup, onCheckedChange = { pickup = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Customer Credit / Udhaar Allowed")
            Switch(checked = credit, onCheckedChange = { credit = it })
        }
        Button(
            onClick = { adminVm.updateBusinessSettings(name, desc, hours, delivery, pickup, credit) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save Business Settings") }
        OutlinedButton(onClick = onRegisterNewBusiness, modifier = Modifier.fillMaxWidth()) {
            Text("Register Another Business")
        }
    }
}
