package com.example.data.repository

import com.example.data.model.Business
import com.example.data.model.Expense
import com.example.data.model.InventoryItem
import com.example.data.model.OrderRecord
import com.example.data.model.PosTransaction
import com.example.data.model.Product
import com.example.data.model.Supplier
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

class AnalyticsAiRepository {
    private val model by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    fun streamBusinessInsights(
        business: Business,
        products: List<Product>,
        inventory: List<InventoryItem>,
        orders: List<OrderRecord>,
        posSales: List<PosTransaction>,
        expenses: List<Expense>,
        suppliers: List<Supplier>,
        question: String
    ): Flow<String> = flow {
        val onlineRevenue = orders.filter { it.orderStatus != "Cancelled" && it.orderStatus != "Refunded" }
            .sumOf { it.totalAmount }
        val posRevenue = posSales.filter { it.status == "Completed" }.sumOf { it.totalAmount }
        val totalExpenses = expenses.sumOf { it.amount }
        val lowStock = inventory.filter { it.availableStock <= it.minStockLevel }
            .take(10)
            .joinToString("; ") { "${it.productName} (avail=${it.availableStock}, min=${it.minStockLevel})" }
            .ifBlank { "None" }
        val supplierDues = suppliers.filter { it.outstandingBalance > 0.0 }
            .joinToString("; ") { "${it.name}: ₹${"%.0f".format(it.outstandingBalance)}" }
            .ifBlank { "None" }

        val topProducts = (orders.flatMap { it.items } + posSales.flatMap { it.items })
            .groupBy { it.productName }
            .mapValues { (_, lines) -> lines.sumOf { it.quantity } }
            .entries.sortedByDescending { it.value }
            .take(5)
            .joinToString("; ") { "${it.key} (${it.value} units)" }
            .ifBlank { "No sales recorded yet" }

        val prompt = """
            You are an analytical retail advisor for "${business.businessName}" (${business.categories.joinToString()}).
            Use ONLY the grounded store metrics below. Never invent numbers or claim to edit store data automatically.
            Explicitly label any forecast or reorder suggestion as an Estimate / Recommendation.

            Live Store Snapshot:
            - Total Products: ${products.size}
            - Online Orders (${orders.size}): Revenue ₹${"%.2f".format(onlineRevenue)}
            - POS Bills (${posSales.size}): Revenue ₹${"%.2f".format(posRevenue)}
            - Total Operating Expenses: ₹${"%.2f".format(totalExpenses)}
            - Top Selling Products: $topProducts
            - Low / Out-of-Stock Items: $lowStock
            - Supplier Dues: $supplierDues

            Owner Question: $question
        """.trimIndent()

        val responseBuffer = StringBuilder()
        withTimeout(60_000L) {
            model.generateContentStream(content { text(prompt) }).collect { chunk ->
                val text = chunk.text
                if (!text.isNullOrEmpty()) {
                    responseBuffer.append(text)
                    emit(responseBuffer.toString())
                }
            }
        }
    }.catch { err ->
        if (err is CancellationException) throw err
        throw err
    }
}
