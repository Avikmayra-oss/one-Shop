package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.local.CachedProductEntity
import com.example.data.local.OfflinePosDatabase
import com.example.data.local.OfflinePosSaleEntity
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.CartItem
import com.example.data.model.CashShift
import com.example.data.model.CreditEntry
import com.example.data.model.Expense
import com.example.data.model.InventoryItem
import com.example.data.model.OrderLineItem
import com.example.data.model.PosTransaction
import com.example.data.model.Product
import com.example.data.model.Purchase
import com.example.data.model.Supplier
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class OfflineLineDto(
    val productId: String,
    val productName: String,
    val variant: String,
    val quantity: Long,
    val unitPrice: Double,
    val taxPercent: Double,
    val lineTotal: Double
)

class OperationsRepository(private val context: Context) {
    private val db: FirebaseFirestore = FirestoreProvider.get(context)
    private val offlineDao = OfflinePosDatabase.getInstance(context).offlinePosDao()
    private val json = Json { ignoreUnknownKeys = true }

    fun isNetworkOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun observeCachedProducts(branchId: String): Flow<List<CachedProductEntity>> =
        offlineDao.observeCachedProducts(branchId)

    fun observePendingOfflineSales(businessId: String): Flow<List<OfflinePosSaleEntity>> =
        offlineDao.observePendingSales(businessId)

    suspend fun cacheBranchProductsForOffline(
        businessId: String,
        branchId: String,
        products: List<Product>,
        inventory: List<InventoryItem>
    ) {
        val invMap = inventory.filter { it.branchId == branchId }.associateBy { it.productId }
        val entities = products.filter { it.branchId == branchId && it.active }.map { p ->
            CachedProductEntity(
                productId = p.id,
                businessId = businessId,
                branchId = branchId,
                name = p.name,
                sku = p.sku,
                barcode = p.barcode,
                sellingPrice = p.effectivePrice,
                taxPercent = p.taxPercent,
                availableStock = invMap[p.id]?.availableStock ?: 0L
            )
        }
        offlineDao.upsertProducts(entities)
    }

    fun observePosTransactions(
        businessId: String,
        viewerUid: String,
        isOwner: Boolean
    ): Flow<List<PosTransaction>> = callbackFlow {
        val base = db.collection("businesses").document(businessId).collection("posTransactions")
        val query = if (isOwner) base.whereEqualTo("ownerUid", viewerUid) else base.whereArrayContains("staffUids", viewerUid)
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/posTransactions")
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(PosTransaction::class.java, FirestoreProvider.estimateOption)
            }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeCashShifts(
        businessId: String,
        viewerUid: String,
        isOwner: Boolean
    ): Flow<List<CashShift>> = callbackFlow {
        val base = db.collection("businesses").document(businessId).collection("cashShifts")
        val query = if (isOwner) base.whereEqualTo("ownerUid", viewerUid) else base.whereArrayContains("staffUids", viewerUid)
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/cashShifts")
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(CashShift::class.java, FirestoreProvider.estimateOption)
            }?.sortedByDescending { it.openedAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun openCashShift(
        business: Business,
        branchId: String,
        employeeUid: String,
        employeeName: String,
        openingCash: Double
    ): Result<String> {
        return try {
            val shiftId = FirestoreProvider.newId("shf")
            db.collection("businesses").document(business.id)
                .collection("cashShifts").document(shiftId)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "branchId" to branchId,
                        "ownerUid" to business.ownerUid,
                        "staffUids" to business.staffUids,
                        "employeeUid" to employeeUid,
                        "employeeName" to employeeName,
                        "openingCash" to openingCash.coerceAtLeast(0.0),
                        "cashSales" to 0.0,
                        "cashRefunds" to 0.0,
                        "expectedCash" to openingCash.coerceAtLeast(0.0),
                        "actualCash" to 0.0,
                        "difference" to 0.0,
                        "status" to "Open",
                        "openedAt" to serverTs()
                    )
                ).await()
            Result.success(shiftId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "cashShifts")
            Result.failure(e)
        }
    }

    suspend fun closeCashShift(
        businessId: String,
        shift: CashShift,
        actualCash: Double
    ): Result<Unit> {
        return try {
            val expected = shift.openingCash + shift.cashSales - shift.cashRefunds
            val diff = actualCash - expected
            db.collection("businesses").document(businessId)
                .collection("cashShifts").document(shift.id)
                .update(
                    mapOf(
                        "expectedCash" to expected,
                        "actualCash" to actualCash,
                        "difference" to diff,
                        "status" to "Closed",
                        "closedAt" to serverTs()
                    )
                ).await()

            if (kotlin.math.abs(diff) > 1.0 && shift.ownerUid.isNotBlank()) {
                val notifId = FirestoreProvider.newId("notif")
                db.collection("notifications").document(notifId).set(
                    mapOf(
                        "recipientUid" to shift.ownerUid,
                        "title" to "Cash Register Discrepancy",
                        "body" to "${shift.employeeName} closed shift with ₹${"%.2f".format(diff)} variance.",
                        "category" to "CashShift",
                        "targetRoute" to "pos",
                        "read" to false,
                        "createdAt" to serverTs()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "cashShifts/${shift.id}")
            Result.failure(e)
        }
    }

    suspend fun createPosSale(
        business: Business,
        branch: Branch,
        cashierUid: String,
        customerName: String,
        customerMobile: String,
        cartItems: List<CartItem>,
        discountAmount: Double,
        paymentMethod: String,
        openShift: CashShift?
    ): Result<PosTransaction> {
        if (cartItems.isEmpty()) return Result.failure(IllegalArgumentException("Bill has no items"))
        val clientTxId = FirestoreProvider.newId("pos")
        val invoiceNumber = "POS-${System.currentTimeMillis().toString().takeLast(6)}"
        val lines = cartItems.map { item ->
            val sub = item.product.effectivePrice * item.quantity
            OrderLineItem(
                productId = item.product.id,
                productName = item.product.name,
                variant = item.selectedVariant,
                quantity = item.quantity.toLong(),
                unitPrice = item.product.effectivePrice,
                taxPercent = item.product.taxPercent,
                lineTotal = sub
            )
        }
        val subtotal = lines.sumOf { it.lineTotal }
        val taxAmount = lines.sumOf { it.lineTotal * (it.taxPercent / 100.0) }
        val total = (subtotal - discountAmount + taxAmount).coerceAtLeast(0.0)

        // Offline cash-only queue via Room
        if (!isNetworkOnline() && paymentMethod == "Cash") {
            val dtos = lines.map {
                OfflineLineDto(it.productId, it.productName, it.variant, it.quantity, it.unitPrice, it.taxPercent, it.lineTotal)
            }
            val entity = OfflinePosSaleEntity(
                clientTransactionId = clientTxId,
                businessId = business.id,
                branchId = branch.id,
                branchName = branch.branchName,
                ownerUid = business.ownerUid,
                cashierUid = cashierUid,
                invoiceNumber = invoiceNumber,
                customerName = customerName.ifBlank { "Walk-in Customer" },
                customerMobile = customerMobile,
                itemsJson = json.encodeToString(dtos),
                subtotal = subtotal,
                discountAmount = discountAmount,
                taxAmount = taxAmount,
                totalAmount = total,
                paymentMethod = "Cash"
            )
            offlineDao.insertOfflineSale(entity)
            return Result.success(
                PosTransaction(
                    id = clientTxId,
                    businessId = business.id,
                    branchId = branch.id,
                    branchName = branch.branchName,
                    ownerUid = business.ownerUid,
                    staffUids = business.staffUids,
                    cashierUid = cashierUid,
                    clientTransactionId = clientTxId,
                    invoiceNumber = invoiceNumber,
                    customerName = customerName.ifBlank { "Walk-in Customer" },
                    customerMobile = customerMobile,
                    items = lines,
                    subtotal = subtotal,
                    discountAmount = discountAmount,
                    taxAmount = taxAmount,
                    totalAmount = total,
                    paymentMethod = "Cash",
                    status = "QueuedOffline"
                )
            )
        }

        return commitPosSaleToFirestore(
            businessId = business.id,
            branchId = branch.id,
            branchName = branch.branchName,
            ownerUid = business.ownerUid,
            staffUids = business.staffUids,
            cashierUid = cashierUid,
            clientTxId = clientTxId,
            invoiceNumber = invoiceNumber,
            customerName = customerName.ifBlank { "Walk-in Customer" },
            customerMobile = customerMobile,
            lines = lines,
            subtotal = subtotal,
            discountAmount = discountAmount,
            taxAmount = taxAmount,
            total = total,
            paymentMethod = paymentMethod,
            openShift = openShift
        )
    }

    private suspend fun commitPosSaleToFirestore(
        businessId: String,
        branchId: String,
        branchName: String,
        ownerUid: String,
        staffUids: List<String>,
        cashierUid: String,
        clientTxId: String,
        invoiceNumber: String,
        customerName: String,
        customerMobile: String,
        lines: List<OrderLineItem>,
        subtotal: Double,
        discountAmount: Double,
        taxAmount: Double,
        total: Double,
        paymentMethod: String,
        openShift: CashShift?
    ): Result<PosTransaction> {
        return try {
            db.runTransaction { tx ->
                val invSnapshots = lines.map { line ->
                    val invRef = db.collection("inventory").document("${branchId}_${line.productId}")
                    line to (invRef to tx.get(invRef))
                }

                for ((line, invPair) in invSnapshots) {
                    val (_, snap) = invPair
                    if (snap.exists()) {
                        val phys = snap.getLong("physicalStock") ?: 0L
                        val res = snap.getLong("reservedStock") ?: 0L
                        if (phys - res < line.quantity) {
                            throw IllegalStateException("Insufficient stock for ${line.productName}")
                        }
                    }
                }

                for ((line, invPair) in invSnapshots) {
                    val (invRef, snap) = invPair
                    if (snap.exists()) {
                        val phys = snap.getLong("physicalStock") ?: 0L
                        tx.update(
                            invRef,
                            mapOf("physicalStock" to (phys - line.quantity), "updatedAt" to serverTs())
                        )
                    }
                }

                val posRef = db.collection("businesses").document(businessId)
                    .collection("posTransactions").document(clientTxId)
                tx.set(
                    posRef,
                    mapOf(
                        "businessId" to businessId,
                        "branchId" to branchId,
                        "branchName" to branchName,
                        "ownerUid" to ownerUid,
                        "staffUids" to staffUids,
                        "cashierUid" to cashierUid,
                        "clientTransactionId" to clientTxId,
                        "invoiceNumber" to invoiceNumber,
                        "customerName" to customerName,
                        "customerMobile" to customerMobile,
                        "items" to lines.map {
                            mapOf(
                                "productId" to it.productId,
                                "productName" to it.productName,
                                "variant" to it.variant,
                                "quantity" to it.quantity,
                                "unitPrice" to it.unitPrice,
                                "taxPercent" to it.taxPercent,
                                "lineTotal" to it.lineTotal
                            )
                        },
                        "subtotal" to subtotal,
                        "discountAmount" to discountAmount,
                        "taxAmount" to taxAmount,
                        "totalAmount" to total,
                        "paymentMethod" to paymentMethod,
                        "status" to "Completed",
                        "createdAt" to serverTs()
                    )
                )

                if (openShift != null && paymentMethod == "Cash") {
                    val shiftRef = db.collection("businesses").document(businessId)
                        .collection("cashShifts").document(openShift.id)
                    val newCashSales = openShift.cashSales + total
                    tx.update(
                        shiftRef,
                        mapOf(
                            "cashSales" to newCashSales,
                            "expectedCash" to (openShift.openingCash + newCashSales - openShift.cashRefunds)
                        )
                    )
                }
            }.await()

            for (line in lines) {
                try {
                    val movId = FirestoreProvider.newId("mov")
                    db.collection("businesses").document(businessId)
                        .collection("stockMovements").document(movId)
                        .set(
                            mapOf(
                                "businessId" to businessId,
                                "branchId" to branchId,
                                "productId" to line.productId,
                                "productName" to line.productName,
                                "ownerUid" to ownerUid,
                                "staffUids" to staffUids,
                                "delta" to -line.quantity,
                                "reason" to "POS sale $invoiceNumber",
                                "performedByUid" to cashierUid,
                                "referenceId" to clientTxId,
                                "createdAt" to serverTs()
                            )
                        ).await()
                } catch (_: Exception) {
                }
            }

            if (paymentMethod == "Credit / Udhaar") {
                try {
                    val creditId = FirestoreProvider.newId("crd")
                    db.collection("businesses").document(businessId)
                        .collection("creditEntries").document(creditId)
                        .set(
                            mapOf(
                                "businessId" to businessId,
                                "businessName" to branchName,
                                "ownerUid" to ownerUid,
                                "staffUids" to staffUids,
                                "customerUid" to "",
                                "customerName" to customerName,
                                "customerMobile" to customerMobile,
                                "entryType" to "CreditSale",
                                "amount" to total,
                                "creditLimit" to 5000.0,
                                "note" to "POS Bill $invoiceNumber",
                                "correctionRequested" to "",
                                "createdAt" to serverTs()
                            )
                        ).await()
                } catch (_: Exception) {
                }
            }

            Result.success(
                PosTransaction(
                    id = clientTxId,
                    businessId = businessId,
                    branchId = branchId,
                    branchName = branchName,
                    ownerUid = ownerUid,
                    staffUids = staffUids,
                    cashierUid = cashierUid,
                    clientTransactionId = clientTxId,
                    invoiceNumber = invoiceNumber,
                    customerName = customerName,
                    customerMobile = customerMobile,
                    items = lines,
                    subtotal = subtotal,
                    discountAmount = discountAmount,
                    taxAmount = taxAmount,
                    totalAmount = total,
                    paymentMethod = paymentMethod,
                    status = "Completed"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posTransactions")
            Result.failure(e)
        }
    }

    suspend fun syncPendingOfflineSales(business: Business): Int {
        if (!isNetworkOnline()) return 0
        val pending = offlineDao.getAllPendingSales().filter { it.businessId == business.id }
        var synced = 0
        for (item in pending) {
            val existing = db.collection("businesses").document(business.id)
                .collection("posTransactions").document(item.clientTransactionId)
                .get().await()
            if (existing.exists()) {
                offlineDao.markSaleSynced(item.clientTransactionId)
                synced++
                continue
            }
            val dtos = json.decodeFromString<List<OfflineLineDto>>(item.itemsJson)
            val lines = dtos.map {
                OrderLineItem(it.productId, it.productName, it.variant, it.quantity, it.unitPrice, it.taxPercent, it.lineTotal)
            }
            val res = commitPosSaleToFirestore(
                businessId = item.businessId,
                branchId = item.branchId,
                branchName = item.branchName,
                ownerUid = item.ownerUid,
                staffUids = business.staffUids,
                cashierUid = item.cashierUid,
                clientTxId = item.clientTransactionId,
                invoiceNumber = item.invoiceNumber,
                customerName = item.customerName,
                customerMobile = item.customerMobile,
                lines = lines,
                subtotal = item.subtotal,
                discountAmount = item.discountAmount,
                taxAmount = item.taxAmount,
                total = item.totalAmount,
                paymentMethod = item.paymentMethod,
                openShift = null
            )
            if (res.isSuccess) {
                offlineDao.markSaleSynced(item.clientTransactionId)
                synced++
            }
        }
        return synced
    }

    // --- SUPPLIERS & PURCHASES ---
    fun observeSuppliers(businessId: String, viewerUid: String, isOwner: Boolean): Flow<List<Supplier>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("suppliers")
            val query = if (isOwner) base.whereEqualTo("ownerUid", viewerUid) else base.whereArrayContains("staffUids", viewerUid)
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "suppliers")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Supplier::class.java, FirestoreProvider.estimateOption)
                }?.sortedBy { it.name } ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    suspend fun saveSupplier(supplier: Supplier): Result<Unit> {
        return try {
            val col = db.collection("businesses").document(supplier.businessId).collection("suppliers")
            if (supplier.id.isBlank()) {
                val id = FirestoreProvider.newId("sup")
                col.document(id).set(
                    mapOf(
                        "businessId" to supplier.businessId,
                        "ownerUid" to supplier.ownerUid,
                        "staffUids" to supplier.staffUids,
                        "name" to supplier.name.trim(),
                        "contactNumber" to supplier.contactNumber.trim(),
                        "address" to supplier.address.trim(),
                        "email" to supplier.email.trim(),
                        "gstin" to supplier.gstin.trim(),
                        "notes" to supplier.notes.trim(),
                        "outstandingBalance" to supplier.outstandingBalance,
                        "active" to true,
                        "createdAt" to serverTs(),
                        "updatedAt" to serverTs()
                    )
                ).await()
            } else {
                col.document(supplier.id).update(
                    mapOf(
                        "name" to supplier.name.trim(),
                        "contactNumber" to supplier.contactNumber.trim(),
                        "address" to supplier.address.trim(),
                        "email" to supplier.email.trim(),
                        "gstin" to supplier.gstin.trim(),
                        "notes" to supplier.notes.trim(),
                        "outstandingBalance" to supplier.outstandingBalance,
                        "active" to supplier.active,
                        "staffUids" to supplier.staffUids,
                        "updatedAt" to serverTs()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "suppliers")
            Result.failure(e)
        }
    }

    fun observePurchases(businessId: String, viewerUid: String, isOwner: Boolean): Flow<List<Purchase>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("purchases")
            val query = if (isOwner) base.whereEqualTo("ownerUid", viewerUid) else base.whereArrayContains("staffUids", viewerUid)
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "purchases")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Purchase::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    suspend fun recordPurchase(
        business: Business,
        branchId: String,
        supplier: Supplier,
        product: Product,
        quantity: Long,
        unitCost: Double,
        paidAmount: Double,
        receiveImmediately: Boolean,
        performedByUid: String
    ): Result<Unit> {
        return try {
            val purId = FirestoreProvider.newId("pur")
            val total = quantity * unitCost
            val status = if (receiveImmediately) "Received" else "Pending"
            val line = OrderLineItem(
                productId = product.id,
                productName = product.name,
                variant = "",
                quantity = quantity,
                unitPrice = unitCost,
                taxPercent = 0.0,
                lineTotal = total
            )

            db.collection("businesses").document(business.id)
                .collection("purchases").document(purId)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "branchId" to branchId,
                        "supplierId" to supplier.id,
                        "supplierName" to supplier.name,
                        "ownerUid" to business.ownerUid,
                        "staffUids" to business.staffUids,
                        "items" to listOf(
                            mapOf(
                                "productId" to line.productId,
                                "productName" to line.productName,
                                "variant" to "",
                                "quantity" to line.quantity,
                                "unitPrice" to line.unitPrice,
                                "taxPercent" to 0.0,
                                "lineTotal" to line.lineTotal
                            )
                        ),
                        "totalAmount" to total,
                        "paidAmount" to paidAmount.coerceAtLeast(0.0),
                        "status" to status,
                        "createdAt" to serverTs(),
                        "updatedAt" to serverTs()
                    )
                ).await()

            val unpaid = (total - paidAmount).coerceAtLeast(0.0)
            if (unpaid > 0.0) {
                db.collection("businesses").document(business.id)
                    .collection("suppliers").document(supplier.id)
                    .update(
                        mapOf(
                            "outstandingBalance" to (supplier.outstandingBalance + unpaid),
                            "updatedAt" to serverTs()
                        )
                    ).await()
            }

            if (receiveImmediately) {
                receivePurchaseIntoInventory(business, branchId, product.id, product.name, quantity, purId, performedByUid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "purchases")
            Result.failure(e)
        }
    }

    suspend fun markPurchaseReceived(
        business: Business,
        purchase: Purchase,
        performedByUid: String
    ): Result<Unit> {
        return try {
            db.collection("businesses").document(business.id)
                .collection("purchases").document(purchase.id)
                .update(mapOf("status" to "Received", "updatedAt" to serverTs()))
                .await()
            purchase.items.forEach { item ->
                receivePurchaseIntoInventory(
                    business,
                    purchase.branchId,
                    item.productId,
                    item.productName,
                    item.quantity,
                    purchase.id,
                    performedByUid
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun receivePurchaseIntoInventory(
        business: Business,
        branchId: String,
        productId: String,
        productName: String,
        quantity: Long,
        refId: String,
        performedByUid: String
    ) {
        val invRef = db.collection("inventory").document("${branchId}_$productId")
        val snap = invRef.get().await()
        if (snap.exists()) {
            val phys = snap.getLong("physicalStock") ?: 0L
            invRef.update(mapOf("physicalStock" to (phys + quantity), "updatedAt" to serverTs())).await()
        }
        val movId = FirestoreProvider.newId("mov")
        db.collection("businesses").document(business.id)
            .collection("stockMovements").document(movId)
            .set(
                mapOf(
                    "businessId" to business.id,
                    "branchId" to branchId,
                    "productId" to productId,
                    "productName" to productName,
                    "ownerUid" to business.ownerUid,
                    "staffUids" to business.staffUids,
                    "delta" to quantity,
                    "reason" to "Supplier purchase",
                    "performedByUid" to performedByUid,
                    "referenceId" to refId,
                    "createdAt" to serverTs()
                )
            ).await()
    }

    // --- EXPENSES ---
    fun observeExpenses(businessId: String, viewerUid: String, isOwner: Boolean): Flow<List<Expense>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("expenses")
            val query = if (isOwner) base.whereEqualTo("ownerUid", viewerUid) else base.whereArrayContains("staffUids", viewerUid)
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "expenses")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Expense::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    suspend fun addExpense(
        business: Business,
        branchId: String,
        title: String,
        category: String,
        amount: Double,
        paymentMethod: String,
        notes: String,
        createdByUid: String
    ): Result<Unit> {
        return try {
            val id = FirestoreProvider.newId("exp")
            db.collection("businesses").document(business.id)
                .collection("expenses").document(id)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "branchId" to branchId,
                        "ownerUid" to business.ownerUid,
                        "staffUids" to business.staffUids,
                        "title" to title.trim(),
                        "category" to category,
                        "amount" to amount,
                        "paymentMethod" to paymentMethod,
                        "notes" to notes.trim(),
                        "createdByUid" to createdByUid,
                        "createdAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "expenses")
            Result.failure(e)
        }
    }

    // --- BUSINESS CREDIT / UDHAAR LEDGER ---
    fun observeCreditEntries(businessId: String, viewerUid: String, isOwner: Boolean): Flow<List<CreditEntry>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("creditEntries")
            val query = if (isOwner) base.whereEqualTo("ownerUid", viewerUid) else base.whereArrayContains("staffUids", viewerUid)
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "creditEntries")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(CreditEntry::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    suspend fun addCreditEntry(
        business: Business,
        customerUid: String,
        customerName: String,
        customerMobile: String,
        entryType: String,
        amount: Double,
        creditLimit: Double,
        note: String
    ): Result<Unit> {
        return try {
            val id = FirestoreProvider.newId("crd")
            db.collection("businesses").document(business.id)
                .collection("creditEntries").document(id)
                .set(
                    mapOf(
                        "businessId" to business.id,
                        "businessName" to business.businessName,
                        "ownerUid" to business.ownerUid,
                        "staffUids" to business.staffUids,
                        "customerUid" to customerUid,
                        "customerName" to customerName.trim(),
                        "customerMobile" to AuthRepository.normalizeMobile(customerMobile),
                        "entryType" to entryType,
                        "amount" to amount,
                        "creditLimit" to creditLimit,
                        "note" to note.trim(),
                        "correctionRequested" to "",
                        "createdAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "creditEntries")
            Result.failure(e)
        }
    }
}
