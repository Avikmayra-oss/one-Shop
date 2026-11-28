package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val mobileNumber: String = "",
    val mobileVerified: Boolean = false,
    val email: String = "",
    val preferredLanguage: String = "en",
    val cityArea: String = "",
    val photoUri: String = "",
    val savedAddresses: List<String> = emptyList(),
    val favouriteShopIds: List<String> = emptyList(),
    val recentShopIds: List<String> = emptyList(),
    val promoNotifications: Boolean = true,
    val loyaltyPoints: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MobileInvitePointer(
    @DocumentId val id: String = "",
    val mobileNumber: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val branchId: String = "",
    val branchName: String = "",
    val employeeDocId: String = "",
    val designation: String = "",
    val permissions: List<String> = emptyList(),
    val ownerUid: String = "",
    val status: String = "Pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerMobile: String = "",
    val ownerEmail: String = "",
    val businessName: String = "",
    val categories: List<String> = emptyList(),
    val description: String = "",
    val logoUri: String = "",
    val contactNumber: String = "",
    val address: String = "",
    val area: String = "",
    val city: String = "",
    val state: String = "",
    val pinCode: String = "",
    val country: String = "India",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val operatingHours: String = "9:00 AM - 9:00 PM",
    val closingDays: String = "None",
    val deliveryEnabled: Boolean = true,
    val pickupEnabled: Boolean = true,
    val gstin: String = "",
    val documentNames: List<String> = emptyList(),
    val status: String = "Submitted",
    val rejectionReason: String = "",
    val subscriptionTier: String = "BASIC",
    val subscriptionStatus: String = "Trial",
    val creditEnabled: Boolean = true,
    val setupCompleted: Boolean = false,
    val staffUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Branch(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val branchName: String = "",
    val categories: List<String> = emptyList(),
    val address: String = "",
    val area: String = "",
    val city: String = "",
    val pinCode: String = "",
    val contactNumber: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val openingHours: String = "9:00 AM - 9:00 PM",
    val deliveryEnabled: Boolean = true,
    val deliveryFee: Double = 25.0,
    val minOrderAmount: Double = 100.0,
    val serviceableAreas: String = "",
    val active: Boolean = true,
    val businessApproved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusinessCategory(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val name: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val branchId: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val name: String = "",
    val categoryName: String = "General",
    val description: String = "",
    val sku: String = "",
    val barcode: String = "",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val discountPrice: Double = 0.0,
    val taxPercent: Double = 5.0,
    val unit: String = "pcs",
    val variants: List<String> = emptyList(),
    val imageUrl: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectivePrice: Double
        get() = if (discountPrice > 0.0 && discountPrice < sellingPrice) discountPrice else sellingPrice
}

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val branchId: String = "",
    val productId: String = "",
    val productName: String = "",
    val sku: String = "",
    val barcode: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val physicalStock: Long = 0L,
    val reservedStock: Long = 0L,
    val minStockLevel: Long = 5L,
    val damagedStock: Long = 0L,
    val expiryDate: String = "",
    val active: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val availableStock: Long
        get() = (physicalStock - reservedStock).coerceAtLeast(0L)
    val lowStockFlag: Boolean
        get() = availableStock in 1..minStockLevel
    val outOfStockFlag: Boolean
        get() = availableStock <= 0L
}

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
    val productId: String = "",
    val productName: String = "",
    val variant: String = "",
    val quantity: Long = 1L,
    val unitPrice: Double = 0.0,
    val taxPercent: Double = 0.0,
    val lineTotal: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class OrderRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val branchId: String = "",
    val branchName: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val customerUid: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val fulfillmentType: String = "Pickup",
    val deliveryAddress: String = "",
    val items: List<OrderLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val totalAmount: Double = 0.0,
    val couponCode: String = "",
    val paymentMethod: String = "Cash at Store",
    val paymentStatus: String = "Pending",
    val orderStatus: String = "Placed",
    val invoiceNumber: String = "",
    val assignedDeliveryUid: String = "",
    val assignedDeliveryName: String = "",
    val customerNotes: String = "",
    val statusHistory: List<String> = emptyList(),
    val returnStatus: String = "",
    val returnReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Employee(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val branchId: String = "",
    val branchName: String = "",
    val ownerUid: String = "",
    val employeeUid: String = "",
    val name: String = "",
    val mobileNumber: String = "",
    val designation: String = "Staff",
    val permissions: List<String> = emptyList(),
    val status: String = "Invited",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockMovement(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val branchId: String = "",
    val productId: String = "",
    val productName: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val delta: Long = 0L,
    val reason: String = "",
    val performedByUid: String = "",
    val referenceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockTransfer(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val sourceBranchId: String = "",
    val destinationBranchId: String = "",
    val productId: String = "",
    val productName: String = "",
    val quantity: Long = 0L,
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val status: String = "Dispatched",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PosTransaction(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val branchId: String = "",
    val branchName: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val cashierUid: String = "",
    val clientTransactionId: String = "",
    val invoiceNumber: String = "",
    val customerName: String = "Walk-in Customer",
    val customerMobile: String = "",
    val items: List<OrderLineItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paymentMethod: String = "Cash",
    val status: String = "Completed",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CashShift(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val branchId: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val employeeUid: String = "",
    val employeeName: String = "",
    val openingCash: Double = 0.0,
    val cashSales: Double = 0.0,
    val cashRefunds: Double = 0.0,
    val expectedCash: Double = 0.0,
    val actualCash: Double = 0.0,
    val difference: Double = 0.0,
    val status: String = "Open",
    @ServerTimestamp val openedAt: Timestamp? = null,
    val closedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val name: String = "",
    val contactNumber: String = "",
    val address: String = "",
    val email: String = "",
    val gstin: String = "",
    val notes: String = "",
    val outstandingBalance: Double = 0.0,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Purchase(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val branchId: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val items: List<OrderLineItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val status: String = "Received",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val branchId: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = "Other Expenses",
    val amount: Double = 0.0,
    val paymentMethod: String = "Cash",
    val notes: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreditEntry(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val customerUid: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val entryType: String = "CreditSale",
    val amount: Double = 0.0,
    val creditLimit: Double = 5000.0,
    val note: String = "",
    val correctionRequested: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Coupon(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val code: String = "",
    val discountType: String = "Percent",
    val discountValue: Double = 10.0,
    val minPurchase: Double = 0.0,
    val pointsPerHundred: Long = 1L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Enquiry(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val ownerUid: String = "",
    val staffUids: List<String> = emptyList(),
    val customerUid: String = "",
    val customerName: String = "",
    val subject: String = "",
    val message: String = "",
    val reply: String = "",
    val status: String = "Open",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Review(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerUid: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    val ownerReply: String = "",
    val reported: Boolean = false,
    val moderatedHidden: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "Order",
    val targetRoute: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val active: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class CartItem(
    val product: Product,
    val selectedVariant: String,
    val quantity: Int,
    val availableStock: Long
)
