package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.Announcement
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.BusinessCategories
import com.example.data.model.BusinessCategory
import com.example.data.model.Employee
import com.example.data.model.InventoryItem
import com.example.data.model.Product
import com.example.data.model.Review
import com.example.data.model.StockMovement
import com.example.data.model.StockTransfer
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class CsvImportResult(
    val importedCount: Int,
    val errors: List<String>
)

class BusinessRepository(private val context: Context) {
    private val db: FirebaseFirestore = FirestoreProvider.get(context)

    suspend fun registerBusiness(
        business: Business,
        branch: Branch,
        isDraft: Boolean
    ): Result<String> {
        return try {
            val bizId = business.id.ifBlank { FirestoreProvider.newId("biz") }
            val branchId = branch.id.ifBlank { FirestoreProvider.newId("br") }
            val status = if (isDraft) "Draft" else "Submitted"

            val bizPayload = mapOf(
                "ownerUid" to business.ownerUid,
                "ownerName" to business.ownerName.trim(),
                "ownerMobile" to AuthRepository.normalizeMobile(business.ownerMobile),
                "ownerEmail" to business.ownerEmail.trim(),
                "businessName" to business.businessName.trim(),
                "categories" to business.categories,
                "description" to business.description.trim(),
                "logoUri" to business.logoUri,
                "contactNumber" to business.contactNumber.trim(),
                "address" to business.address.trim(),
                "area" to business.area.trim(),
                "city" to business.city.trim(),
                "state" to business.state.trim(),
                "pinCode" to business.pinCode.trim(),
                "country" to business.country.ifBlank { "India" },
                "latitude" to business.latitude,
                "longitude" to business.longitude,
                "operatingHours" to business.operatingHours.trim(),
                "closingDays" to business.closingDays.trim(),
                "deliveryEnabled" to business.deliveryEnabled,
                "pickupEnabled" to business.pickupEnabled,
                "gstin" to business.gstin.trim(),
                "documentNames" to business.documentNames,
                "status" to status,
                "rejectionReason" to "",
                "subscriptionTier" to "BASIC",
                "subscriptionStatus" to "Trial",
                "creditEnabled" to business.creditEnabled,
                "setupCompleted" to false,
                "staffUids" to emptyList<String>(),
                "createdAt" to serverTs(),
                "updatedAt" to serverTs()
            )
            db.collection("businesses").document(bizId).set(bizPayload).await()

            val branchPayload = mapOf(
                "businessId" to bizId,
                "businessName" to business.businessName.trim(),
                "ownerUid" to business.ownerUid,
                "staffUids" to emptyList<String>(),
                "branchName" to branch.branchName.ifBlank { "Main Branch" }.trim(),
                "categories" to business.categories,
                "address" to branch.address.ifBlank { business.address }.trim(),
                "area" to branch.area.ifBlank { business.area }.trim(),
                "city" to branch.city.ifBlank { business.city }.trim(),
                "pinCode" to branch.pinCode.ifBlank { business.pinCode }.trim(),
                "contactNumber" to branch.contactNumber.ifBlank { business.contactNumber }.trim(),
                "latitude" to if (branch.latitude != 0.0) branch.latitude else business.latitude,
                "longitude" to if (branch.longitude != 0.0) branch.longitude else business.longitude,
                "openingHours" to branch.openingHours.ifBlank { business.operatingHours }.trim(),
                "deliveryEnabled" to business.deliveryEnabled,
                "deliveryFee" to branch.deliveryFee,
                "minOrderAmount" to branch.minOrderAmount,
                "serviceableAreas" to branch.serviceableAreas.trim(),
                "active" to true,
                "businessApproved" to false,
                "createdAt" to serverTs(),
                "updatedAt" to serverTs()
            )
            db.collection("branches").document(branchId).set(branchPayload).await()

            // Seed default categories for the business
            val primaryCat = business.categories.firstOrNull().orEmpty()
            val defaults = BusinessCategories.defaultProductCategoriesFor(primaryCat)
            defaults.forEach { catName ->
                val catId = FirestoreProvider.newId("cat")
                db.collection("businesses").document(bizId)
                    .collection("categories").document(catId)
                    .set(
                        mapOf(
                            "businessId" to bizId,
                            "ownerUid" to business.ownerUid,
                            "staffUids" to emptyList<String>(),
                            "name" to catName,
                            "active" to true,
                            "createdAt" to serverTs()
                        )
                    ).await()
            }

            Result.success(bizId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "businesses")
            Result.failure(e)
        }
    }

    suspend fun resubmitBusiness(business: Business): Result<Unit> {
        return try {
            db.collection("businesses").document(business.id).update(
                mapOf(
                    "ownerName" to business.ownerName.trim(),
                    "ownerMobile" to AuthRepository.normalizeMobile(business.ownerMobile),
                    "ownerEmail" to business.ownerEmail.trim(),
                    "businessName" to business.businessName.trim(),
                    "categories" to business.categories,
                    "description" to business.description.trim(),
                    "logoUri" to business.logoUri,
                    "contactNumber" to business.contactNumber.trim(),
                    "address" to business.address.trim(),
                    "area" to business.area.trim(),
                    "city" to business.city.trim(),
                    "state" to business.state.trim(),
                    "pinCode" to business.pinCode.trim(),
                    "country" to business.country.ifBlank { "India" },
                    "latitude" to business.latitude,
                    "longitude" to business.longitude,
                    "operatingHours" to business.operatingHours.trim(),
                    "closingDays" to business.closingDays.trim(),
                    "deliveryEnabled" to business.deliveryEnabled,
                    "pickupEnabled" to business.pickupEnabled,
                    "gstin" to business.gstin.trim(),
                    "documentNames" to business.documentNames,
                    "status" to "Submitted",
                    "updatedAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}")
            Result.failure(e)
        }
    }

    suspend fun updateBusinessSettings(
        businessId: String,
        businessName: String,
        description: String,
        operatingHours: String,
        deliveryEnabled: Boolean,
        pickupEnabled: Boolean,
        creditEnabled: Boolean
    ): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId).update(
                mapOf(
                    "businessName" to businessName.trim(),
                    "description" to description.trim(),
                    "operatingHours" to operatingHours.trim(),
                    "deliveryEnabled" to deliveryEnabled,
                    "pickupEnabled" to pickupEnabled,
                    "creditEnabled" to creditEnabled,
                    "updatedAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId")
            Result.failure(e)
        }
    }

    suspend fun markSetupCompleted(businessId: String): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId).update(
                mapOf("setupCompleted" to true, "updatedAt" to serverTs())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeBranchesForBusiness(
        businessId: String,
        viewerUid: String,
        isOwner: Boolean
    ): Flow<List<Branch>> = callbackFlow {
        val query = if (isOwner) {
            db.collection("branches").whereEqualTo("ownerUid", viewerUid)
        } else {
            db.collection("branches").whereArrayContains("staffUids", viewerUid)
        }
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.LIST, "branches")
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(Branch::class.java, FirestoreProvider.estimateOption)
            }?.filter { it.businessId == businessId } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun saveBranch(branch: Branch, businessApproved: Boolean): Result<String> {
        return try {
            val branchId = branch.id.ifBlank { FirestoreProvider.newId("br") }
            if (branch.id.isBlank()) {
                val payload = mapOf(
                    "businessId" to branch.businessId,
                    "businessName" to branch.businessName,
                    "ownerUid" to branch.ownerUid,
                    "staffUids" to branch.staffUids,
                    "branchName" to branch.branchName.trim(),
                    "categories" to branch.categories,
                    "address" to branch.address.trim(),
                    "area" to branch.area.trim(),
                    "city" to branch.city.trim(),
                    "pinCode" to branch.pinCode.trim(),
                    "contactNumber" to branch.contactNumber.trim(),
                    "latitude" to branch.latitude,
                    "longitude" to branch.longitude,
                    "openingHours" to branch.openingHours.trim(),
                    "deliveryEnabled" to branch.deliveryEnabled,
                    "deliveryFee" to branch.deliveryFee,
                    "minOrderAmount" to branch.minOrderAmount,
                    "serviceableAreas" to branch.serviceableAreas.trim(),
                    "active" to branch.active,
                    "businessApproved" to businessApproved,
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
                db.collection("branches").document(branchId).set(payload).await()
            } else {
                val updates = mapOf(
                    "branchName" to branch.branchName.trim(),
                    "businessName" to branch.businessName,
                    "categories" to branch.categories,
                    "address" to branch.address.trim(),
                    "area" to branch.area.trim(),
                    "city" to branch.city.trim(),
                    "pinCode" to branch.pinCode.trim(),
                    "contactNumber" to branch.contactNumber.trim(),
                    "latitude" to branch.latitude,
                    "longitude" to branch.longitude,
                    "openingHours" to branch.openingHours.trim(),
                    "deliveryEnabled" to branch.deliveryEnabled,
                    "deliveryFee" to branch.deliveryFee,
                    "minOrderAmount" to branch.minOrderAmount,
                    "serviceableAreas" to branch.serviceableAreas.trim(),
                    "active" to branch.active,
                    "businessApproved" to businessApproved,
                    "staffUids" to branch.staffUids,
                    "updatedAt" to serverTs()
                )
                db.collection("branches").document(branchId).update(updates).await()
            }
            Result.success(branchId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "branches")
            Result.failure(e)
        }
    }

    fun observeCategories(businessId: String, viewerUid: String, isOwner: Boolean): Flow<List<BusinessCategory>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("categories")
            val query = if (isOwner) {
                base.whereEqualTo("ownerUid", viewerUid)
            } else {
                base.whereEqualTo("active", true)
            }
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/categories")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(BusinessCategory::class.java, FirestoreProvider.estimateOption)
                }?.sortedBy { it.name } ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    suspend fun saveCategory(
        businessId: String,
        ownerUid: String,
        staffUids: List<String>,
        name: String,
        existingId: String = "",
        active: Boolean = true
    ): Result<Unit> {
        return try {
            val col = db.collection("businesses").document(businessId).collection("categories")
            if (existingId.isBlank()) {
                val id = FirestoreProvider.newId("cat")
                col.document(id).set(
                    mapOf(
                        "businessId" to businessId,
                        "ownerUid" to ownerUid,
                        "staffUids" to staffUids,
                        "name" to name.trim(),
                        "active" to true,
                        "createdAt" to serverTs()
                    )
                ).await()
            } else {
                col.document(existingId).update(
                    mapOf("name" to name.trim(), "active" to active, "staffUids" to staffUids)
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/$businessId/categories")
            Result.failure(e)
        }
    }

    fun observeProductsForBusiness(
        businessId: String,
        viewerUid: String,
        isOwner: Boolean
    ): Flow<List<Product>> = callbackFlow {
        val query = if (isOwner) {
            db.collection("products").whereEqualTo("ownerUid", viewerUid)
        } else {
            db.collection("products").whereArrayContains("staffUids", viewerUid)
        }
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.LIST, "products")
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(Product::class.java, FirestoreProvider.estimateOption)
            }?.filter { it.businessId == businessId }?.sortedBy { it.name } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeInventoryForBusiness(
        businessId: String,
        viewerUid: String,
        isOwner: Boolean
    ): Flow<List<InventoryItem>> = callbackFlow {
        val query = if (isOwner) {
            db.collection("inventory").whereEqualTo("ownerUid", viewerUid)
        } else {
            db.collection("inventory").whereArrayContains("staffUids", viewerUid)
        }
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.LIST, "inventory")
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(InventoryItem::class.java, FirestoreProvider.estimateOption)
            }?.filter { it.businessId == businessId }?.sortedBy { it.productName } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun saveProductWithInventory(
        product: Product,
        initialStock: Long,
        minStockLevel: Long,
        expiryDate: String,
        performedByUid: String
    ): Result<String> {
        return try {
            val isNew = product.id.isBlank()
            val productId = if (isNew) FirestoreProvider.newId("prod") else product.id
            val sku = product.sku.ifBlank { "SKU-${productId.takeLast(6).uppercase()}" }

            if (isNew) {
                val prodPayload = mapOf(
                    "businessId" to product.businessId,
                    "branchId" to product.branchId,
                    "ownerUid" to product.ownerUid,
                    "staffUids" to product.staffUids,
                    "name" to product.name.trim(),
                    "categoryName" to product.categoryName.ifBlank { "General" },
                    "description" to product.description.trim(),
                    "sku" to sku,
                    "barcode" to product.barcode.trim(),
                    "purchasePrice" to product.purchasePrice,
                    "sellingPrice" to product.sellingPrice,
                    "discountPrice" to product.discountPrice,
                    "taxPercent" to product.taxPercent,
                    "unit" to product.unit.ifBlank { "pcs" },
                    "variants" to product.variants,
                    "imageUrl" to product.imageUrl,
                    "active" to product.active,
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
                db.collection("products").document(productId).set(prodPayload).await()

                val invId = "${product.branchId}_$productId"
                val invPayload = mapOf(
                    "businessId" to product.businessId,
                    "branchId" to product.branchId,
                    "productId" to productId,
                    "productName" to product.name.trim(),
                    "sku" to sku,
                    "barcode" to product.barcode.trim(),
                    "ownerUid" to product.ownerUid,
                    "staffUids" to product.staffUids,
                    "physicalStock" to initialStock.coerceAtLeast(0L),
                    "reservedStock" to 0L,
                    "minStockLevel" to minStockLevel.coerceAtLeast(0L),
                    "damagedStock" to 0L,
                    "expiryDate" to expiryDate.trim(),
                    "active" to product.active,
                    "updatedAt" to serverTs()
                )
                db.collection("inventory").document(invId).set(invPayload).await()

                if (initialStock > 0L) {
                    val movId = FirestoreProvider.newId("mov")
                    db.collection("businesses").document(product.businessId)
                        .collection("stockMovements").document(movId)
                        .set(
                            mapOf(
                                "businessId" to product.businessId,
                                "branchId" to product.branchId,
                                "productId" to productId,
                                "productName" to product.name.trim(),
                                "ownerUid" to product.ownerUid,
                                "staffUids" to product.staffUids,
                                "delta" to initialStock,
                                "reason" to "Opening stock",
                                "performedByUid" to performedByUid,
                                "referenceId" to productId,
                                "createdAt" to serverTs()
                            )
                        ).await()
                }
            } else {
                db.collection("products").document(productId).update(
                    mapOf(
                        "branchId" to product.branchId,
                        "name" to product.name.trim(),
                        "categoryName" to product.categoryName.ifBlank { "General" },
                        "description" to product.description.trim(),
                        "sku" to sku,
                        "barcode" to product.barcode.trim(),
                        "purchasePrice" to product.purchasePrice,
                        "sellingPrice" to product.sellingPrice,
                        "discountPrice" to product.discountPrice,
                        "taxPercent" to product.taxPercent,
                        "unit" to product.unit.ifBlank { "pcs" },
                        "variants" to product.variants,
                        "imageUrl" to product.imageUrl,
                        "active" to product.active,
                        "staffUids" to product.staffUids,
                        "updatedAt" to serverTs()
                    )
                ).await()

                val invId = "${product.branchId}_$productId"
                val invRef = db.collection("inventory").document(invId)
                val snap = invRef.get().await()
                if (snap.exists()) {
                    invRef.update(
                        mapOf(
                            "productName" to product.name.trim(),
                            "sku" to sku,
                            "barcode" to product.barcode.trim(),
                            "minStockLevel" to minStockLevel.coerceAtLeast(0L),
                            "expiryDate" to expiryDate.trim(),
                            "active" to product.active,
                            "staffUids" to product.staffUids,
                            "updatedAt" to serverTs()
                        )
                    ).await()
                }
            }
            Result.success(productId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "products")
            Result.failure(e)
        }
    }

    suspend fun toggleProductActive(product: Product): Result<Unit> {
        return try {
            val nextActive = !product.active
            db.collection("products").document(product.id).update(
                mapOf("active" to nextActive, "updatedAt" to serverTs())
            ).await()
            val invId = "${product.branchId}_${product.id}"
            val invRef = db.collection("inventory").document(invId)
            if (invRef.get().await().exists()) {
                invRef.update(mapOf("active" to nextActive, "updatedAt" to serverTs())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "products/${product.id}")
            Result.failure(e)
        }
    }

    suspend fun importProductsCsv(
        businessId: String,
        branchId: String,
        ownerUid: String,
        staffUids: List<String>,
        existingSkus: Set<String>,
        csvText: String
    ): CsvImportResult {
        val lines = csvText.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return CsvImportResult(0, listOf("CSV input is empty"))

        val errors = mutableListOf<String>()
        val seenSkus = existingSkus.map { it.lowercase() }.toMutableSet()
        var imported = 0

        val startIdx = if (lines.first().lowercase().contains("name") && lines.first().lowercase().contains("sku")) 1 else 0
        for (i in startIdx until lines.size) {
            val cols = lines[i].split(",").map { it.trim().trim('"') }
            val rowNum = i + 1
            if (cols.size < 4) {
                errors.add("Row $rowNum: Expected at least Name,SKU,SellingPrice,Stock")
                continue
            }
            val name = cols[0]
            val sku = cols[1]
            val price = cols[2].toDoubleOrNull()
            val stock = cols[3].toLongOrNull()
            val category = cols.getOrNull(4).orEmpty().ifBlank { "General" }
            val purchasePrice = cols.getOrNull(5)?.toDoubleOrNull() ?: 0.0
            val taxPercent = cols.getOrNull(6)?.toDoubleOrNull() ?: 5.0
            val barcode = cols.getOrNull(7).orEmpty()

            if (name.isBlank() || sku.isBlank()) {
                errors.add("Row $rowNum: Missing name or SKU")
                continue
            }
            if (price == null || price < 0.0) {
                errors.add("Row $rowNum ($sku): Invalid selling price")
                continue
            }
            if (stock == null || stock < 0L) {
                errors.add("Row $rowNum ($sku): Invalid opening stock")
                continue
            }
            if (!seenSkus.add(sku.lowercase())) {
                errors.add("Row $rowNum ($sku): Duplicate SKU skipped")
                continue
            }

            val res = saveProductWithInventory(
                product = Product(
                    businessId = businessId,
                    branchId = branchId,
                    ownerUid = ownerUid,
                    staffUids = staffUids,
                    name = name,
                    categoryName = category,
                    sku = sku,
                    barcode = barcode,
                    purchasePrice = purchasePrice,
                    sellingPrice = price,
                    taxPercent = taxPercent,
                    active = true
                ),
                initialStock = stock,
                minStockLevel = 5L,
                expiryDate = "",
                performedByUid = ownerUid
            )
            if (res.isSuccess) imported++ else errors.add("Row $rowNum ($sku): ${res.exceptionOrNull()?.message}")
        }
        return CsvImportResult(imported, errors)
    }

    suspend fun adjustInventoryStock(
        item: InventoryItem,
        delta: Long,
        damagedDelta: Long,
        minStockLevel: Long,
        expiryDate: String,
        reason: String,
        performedByUid: String
    ): Result<Unit> {
        return try {
            val newPhysical = (item.physicalStock + delta).coerceAtLeast(item.reservedStock)
            val newDamaged = (item.damagedStock + damagedDelta).coerceAtLeast(0L)
            db.collection("inventory").document(item.id).update(
                mapOf(
                    "physicalStock" to newPhysical,
                    "damagedStock" to newDamaged,
                    "minStockLevel" to minStockLevel.coerceAtLeast(0L),
                    "expiryDate" to expiryDate.trim(),
                    "updatedAt" to serverTs()
                )
            ).await()

            val effectiveDelta = newPhysical - item.physicalStock
            if (effectiveDelta != 0L || damagedDelta != 0L) {
                val movId = FirestoreProvider.newId("mov")
                db.collection("businesses").document(item.businessId)
                    .collection("stockMovements").document(movId)
                    .set(
                        mapOf(
                            "businessId" to item.businessId,
                            "branchId" to item.branchId,
                            "productId" to item.productId,
                            "productName" to item.productName,
                            "ownerUid" to item.ownerUid,
                            "staffUids" to item.staffUids,
                            "delta" to effectiveDelta,
                            "reason" to reason.ifBlank { "Manual adjustment" }.take(100),
                            "performedByUid" to performedByUid,
                            "referenceId" to item.id,
                            "createdAt" to serverTs()
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "inventory/${item.id}")
            Result.failure(e)
        }
    }

    fun observeStockMovements(businessId: String, viewerUid: String, isOwner: Boolean): Flow<List<StockMovement>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("stockMovements")
            val query = if (isOwner) {
                base.whereEqualTo("ownerUid", viewerUid)
            } else {
                base.whereArrayContains("staffUids", viewerUid)
            }
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/stockMovements")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(StockMovement::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L }?.take(80) ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    fun observeStockTransfers(businessId: String, viewerUid: String, isOwner: Boolean): Flow<List<StockTransfer>> =
        callbackFlow {
            val base = db.collection("businesses").document(businessId).collection("stockTransfers")
            val query = if (isOwner) {
                base.whereEqualTo("ownerUid", viewerUid)
            } else {
                base.whereArrayContains("staffUids", viewerUid)
            }
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/stockTransfers")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(StockTransfer::class.java, FirestoreProvider.estimateOption)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    suspend fun dispatchStockTransfer(
        sourceItem: InventoryItem,
        destBranchId: String,
        quantity: Long,
        performedByUid: String
    ): Result<Unit> {
        if (quantity <= 0L) return Result.failure(IllegalArgumentException("Quantity must be positive"))
        if (sourceItem.availableStock < quantity) {
            return Result.failure(IllegalStateException("Insufficient available stock in source branch"))
        }
        return try {
            val transferId = FirestoreProvider.newId("trf")
            db.runTransaction { tx ->
                val srcRef = db.collection("inventory").document(sourceItem.id)
                val srcSnap = tx.get(srcRef)
                val currPhys = srcSnap.getLong("physicalStock") ?: 0L
                val currRes = srcSnap.getLong("reservedStock") ?: 0L
                if (currPhys - currRes < quantity) {
                    throw IllegalStateException("Insufficient available stock")
                }
                tx.update(srcRef, mapOf("physicalStock" to (currPhys - quantity), "updatedAt" to serverTs()))

                val trfRef = db.collection("businesses").document(sourceItem.businessId)
                    .collection("stockTransfers").document(transferId)
                tx.set(
                    trfRef,
                    mapOf(
                        "businessId" to sourceItem.businessId,
                        "sourceBranchId" to sourceItem.branchId,
                        "destinationBranchId" to destBranchId,
                        "productId" to sourceItem.productId,
                        "productName" to sourceItem.productName,
                        "quantity" to quantity,
                        "ownerUid" to sourceItem.ownerUid,
                        "staffUids" to sourceItem.staffUids,
                        "status" to "Dispatched",
                        "createdByUid" to performedByUid,
                        "createdAt" to serverTs(),
                        "updatedAt" to serverTs()
                    )
                )
            }.await()

            val movId = FirestoreProvider.newId("mov")
            db.collection("businesses").document(sourceItem.businessId)
                .collection("stockMovements").document(movId)
                .set(
                    mapOf(
                        "businessId" to sourceItem.businessId,
                        "branchId" to sourceItem.branchId,
                        "productId" to sourceItem.productId,
                        "productName" to sourceItem.productName,
                        "ownerUid" to sourceItem.ownerUid,
                        "staffUids" to sourceItem.staffUids,
                        "delta" to -quantity,
                        "reason" to "Branch transfer out",
                        "performedByUid" to performedByUid,
                        "referenceId" to transferId,
                        "createdAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stockTransfers")
            Result.failure(e)
        }
    }

    suspend fun completeStockTransfer(transfer: StockTransfer, performedByUid: String): Result<Unit> {
        return try {
            val destInvId = "${transfer.destinationBranchId}_${transfer.productId}"
            val destRef = db.collection("inventory").document(destInvId)
            val existing = destRef.get().await()
            if (existing.exists()) {
                val curr = existing.getLong("physicalStock") ?: 0L
                destRef.update(
                    mapOf("physicalStock" to (curr + transfer.quantity), "updatedAt" to serverTs())
                ).await()
            } else {
                destRef.set(
                    mapOf(
                        "businessId" to transfer.businessId,
                        "branchId" to transfer.destinationBranchId,
                        "productId" to transfer.productId,
                        "productName" to transfer.productName,
                        "sku" to "TRF-${transfer.productId.takeLast(5).uppercase()}",
                        "barcode" to "",
                        "ownerUid" to transfer.ownerUid,
                        "staffUids" to transfer.staffUids,
                        "physicalStock" to transfer.quantity,
                        "reservedStock" to 0L,
                        "minStockLevel" to 5L,
                        "damagedStock" to 0L,
                        "expiryDate" to "",
                        "active" to true,
                        "updatedAt" to serverTs()
                    )
                ).await()
            }
            db.collection("businesses").document(transfer.businessId)
                .collection("stockTransfers").document(transfer.id)
                .update(mapOf("status" to "Completed", "updatedAt" to serverTs()))
                .await()

            val movId = FirestoreProvider.newId("mov")
            db.collection("businesses").document(transfer.businessId)
                .collection("stockMovements").document(movId)
                .set(
                    mapOf(
                        "businessId" to transfer.businessId,
                        "branchId" to transfer.destinationBranchId,
                        "productId" to transfer.productId,
                        "productName" to transfer.productName,
                        "ownerUid" to transfer.ownerUid,
                        "staffUids" to transfer.staffUids,
                        "delta" to transfer.quantity,
                        "reason" to "Branch transfer in",
                        "performedByUid" to performedByUid,
                        "referenceId" to transfer.id,
                        "createdAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "stockTransfers/${transfer.id}")
            Result.failure(e)
        }
    }

    fun observeEmployees(businessId: String, ownerUid: String): Flow<List<Employee>> = callbackFlow {
        val reg = db.collection("businesses").document(businessId)
            .collection("employees")
            .whereEqualTo("ownerUid", ownerUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "businesses/$businessId/employees")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Employee::class.java, FirestoreProvider.estimateOption)
                }?.sortedBy { it.name } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun inviteOrUpdateEmployee(
        business: Business,
        branch: Branch,
        existingEmployee: Employee?,
        name: String,
        mobileNumber: String,
        designation: String,
        permissions: List<String>
    ): Result<Unit> {
        return try {
            val cleanMobile = AuthRepository.normalizeMobile(mobileNumber)
            val empId = existingEmployee?.id?.takeIf { it.isNotBlank() } ?: FirestoreProvider.newId("emp")
            val empCol = db.collection("businesses").document(business.id).collection("employees")

            if (existingEmployee == null) {
                empCol.document(empId).set(
                    mapOf(
                        "businessId" to business.id,
                        "branchId" to branch.id,
                        "branchName" to branch.branchName,
                        "ownerUid" to business.ownerUid,
                        "employeeUid" to "",
                        "name" to name.trim(),
                        "mobileNumber" to cleanMobile,
                        "designation" to designation.trim(),
                        "permissions" to permissions,
                        "status" to "Invited",
                        "createdAt" to serverTs(),
                        "updatedAt" to serverTs()
                    )
                ).await()

                db.collection("mobileInvites").document(cleanMobile).set(
                    mapOf(
                        "mobileNumber" to cleanMobile,
                        "businessId" to business.id,
                        "businessName" to business.businessName,
                        "branchId" to branch.id,
                        "branchName" to branch.branchName,
                        "employeeDocId" to empId,
                        "designation" to designation.trim(),
                        "permissions" to permissions,
                        "ownerUid" to business.ownerUid,
                        "status" to "Pending",
                        "createdAt" to serverTs(),
                        "updatedAt" to serverTs()
                    )
                ).await()
            } else {
                empCol.document(empId).update(
                    mapOf(
                        "branchId" to branch.id,
                        "branchName" to branch.branchName,
                        "name" to name.trim(),
                        "designation" to designation.trim(),
                        "permissions" to permissions,
                        "status" to existingEmployee.status,
                        "updatedAt" to serverTs()
                    )
                ).await()

                val invRef = db.collection("mobileInvites").document(cleanMobile)
                if (invRef.get().await().exists()) {
                    invRef.update(
                        mapOf(
                            "branchId" to branch.id,
                            "branchName" to branch.branchName,
                            "designation" to designation.trim(),
                            "permissions" to permissions,
                            "status" to if (existingEmployee.status == "Active") "Accepted" else "Pending",
                            "updatedAt" to serverTs()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "businesses/${business.id}/employees")
            Result.failure(e)
        }
    }

    suspend fun revokeEmployee(businessId: String, employee: Employee): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId)
                .collection("employees").document(employee.id)
                .update(mapOf("status" to "Revoked", "updatedAt" to serverTs()))
                .await()

            if (employee.employeeUid.isNotBlank()) {
                db.collection("businesses").document(businessId).update(
                    mapOf(
                        "staffUids" to FieldValue.arrayRemove(employee.employeeUid),
                        "updatedAt" to serverTs()
                    )
                ).await()
            }

            if (employee.mobileNumber.isNotBlank()) {
                val invRef = db.collection("mobileInvites").document(employee.mobileNumber)
                if (invRef.get().await().exists()) {
                    invRef.update(mapOf("status" to "Revoked", "updatedAt" to serverTs())).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId/employees/${employee.id}")
            Result.failure(e)
        }
    }

    // --- SUPER ADMIN PORTAL ---
    fun observeAllBusinessesForSuperAdmin(): Flow<List<Business>> = callbackFlow {
        val reg = db.collection("businesses").addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.LIST, "businesses")
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(Business::class.java, FirestoreProvider.estimateOption)
            }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun updateBusinessApprovalBySuperAdmin(
        business: Business,
        newStatus: String,
        rejectionReason: String
    ): Result<Unit> {
        return try {
            db.collection("businesses").document(business.id).update(
                mapOf(
                    "status" to newStatus,
                    "rejectionReason" to rejectionReason.trim(),
                    "updatedAt" to serverTs()
                )
            ).await()

            val approved = newStatus == "Approved"
            val branches = db.collection("branches")
                .whereEqualTo("businessId", business.id)
                .get()
                .await()
            branches.documents.forEach { br ->
                br.reference.update(
                    mapOf("businessApproved" to approved, "updatedAt" to serverTs())
                ).await()
            }

            val notifId = FirestoreProvider.newId("notif")
            db.collection("notifications").document(notifId).set(
                mapOf(
                    "recipientUid" to business.ownerUid,
                    "title" to "Business Status: $newStatus",
                    "body" to if (approved) {
                        "${business.businessName} is approved and live to nearby customers!"
                    } else {
                        "${business.businessName} status updated to $newStatus. ${rejectionReason.trim()}"
                    },
                    "category" to "Approval",
                    "targetRoute" to "admin",
                    "read" to false,
                    "createdAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}")
            Result.failure(e)
        }
    }

    suspend fun updateSubscriptionBySuperAdmin(
        businessId: String,
        tier: String,
        subStatus: String
    ): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId).update(
                mapOf(
                    "subscriptionTier" to tier,
                    "subscriptionStatus" to subStatus,
                    "updatedAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId")
            Result.failure(e)
        }
    }

    fun observeAllAnnouncementsForSuperAdmin(): Flow<List<Announcement>> = callbackFlow {
        val reg = db.collection("announcements").addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.LIST, "announcements")
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(Announcement::class.java, FirestoreProvider.estimateOption)
            }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun createAnnouncement(title: String, message: String, uid: String): Result<Unit> {
        return try {
            val id = FirestoreProvider.newId("ann")
            db.collection("announcements").document(id).set(
                mapOf(
                    "title" to title.trim(),
                    "message" to message.trim(),
                    "active" to true,
                    "createdByUid" to uid,
                    "createdAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "announcements")
            Result.failure(e)
        }
    }

    suspend fun deleteAnnouncement(id: String): Result<Unit> {
        return try {
            db.collection("announcements").document(id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchReportedReviews(businessIds: List<String>): List<Review> {
        val out = mutableListOf<Review>()
        for (bizId in businessIds) {
            try {
                val snap = db.collection("businesses").document(bizId)
                    .collection("reviews")
                    .whereEqualTo("reported", true)
                    .get()
                    .await()
                out += snap.documents.mapNotNull {
                    it.toObject(Review::class.java, FirestoreProvider.estimateOption)
                }
            } catch (e: Exception) {
                Log.w("BusinessRepository", "Review fetch skip for $bizId: ${e.message}")
            }
        }
        return out
    }

    suspend fun moderateReview(businessId: String, reviewId: String, hide: Boolean): Result<Unit> {
        return try {
            db.collection("businesses").document(businessId)
                .collection("reviews").document(reviewId)
                .update(
                    mapOf(
                        "moderatedHidden" to hide,
                        "reported" to false,
                        "updatedAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncStaffUidsForDocs(
        collectionName: String,
        docIds: List<String>,
        staffUids: List<String>
    ) {
        docIds.forEach { docId ->
            try {
                db.collection(collectionName).document(docId).update(
                    mapOf("staffUids" to staffUids, "updatedAt" to serverTs())
                ).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }
}
