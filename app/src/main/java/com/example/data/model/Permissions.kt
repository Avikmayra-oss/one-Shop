package com.example.data.model

enum class AppRole {
    CUSTOMER,
    BUSINESS_ADMIN,
    PARTNER_EMPLOYEE,
    SUPER_ADMIN
}

enum class EmployeePermission(val label: String) {
    VIEW_PRODUCTS("View Products"),
    ADD_PRODUCTS("Add Products"),
    EDIT_PRODUCTS("Edit Products"),
    ARCHIVE_PRODUCTS("Deactivate Products"),
    VIEW_STOCK("View Stock"),
    ADJUST_STOCK("Adjust Stock"),
    STOCK_TRANSFER("Stock Transfer"),
    CREATE_BILLS("POS Billing"),
    APPLY_DISCOUNTS("Apply Discounts"),
    PROCESS_ORDERS("Process Orders"),
    MANAGE_ENQUIRIES("Manage Enquiries"),
    MANAGE_SUPPLIERS("Manage Suppliers"),
    ENTER_PURCHASES("Enter Purchases"),
    VIEW_REPORTS("View Reports"),
    VIEW_CUSTOMERS("View Customer Records"),
    MANAGE_DELIVERIES("Manage Deliveries"),
    MANAGE_CREDIT("Manage Credit / Udhaar");

    companion object {
        fun fromString(raw: String): EmployeePermission? =
            entries.firstOrNull { it.name == raw }

        fun defaultCashier(): List<EmployeePermission> = listOf(
            VIEW_PRODUCTS, VIEW_STOCK, CREATE_BILLS, PROCESS_ORDERS, VIEW_CUSTOMERS
        )

        fun defaultInventoryClerk(): List<EmployeePermission> = listOf(
            VIEW_PRODUCTS, ADD_PRODUCTS, EDIT_PRODUCTS, VIEW_STOCK, ADJUST_STOCK, ENTER_PURCHASES
        )

        fun defaultOrderDelivery(): List<EmployeePermission> = listOf(
            PROCESS_ORDERS, MANAGE_ENQUIRIES, MANAGE_DELIVERIES
        )
    }
}

object BusinessCategories {
    val all = listOf(
        "Grocery",
        "Clothing",
        "Electronics",
        "Hardware",
        "Medical",
        "Stationery",
        "Mobile & Accessories",
        "Restaurants",
        "General Stores",
        "Furniture",
        "Beauty & Personal Care",
        "Other Businesses"
    )

    fun defaultProductCategoriesFor(businessCategory: String): List<String> = when {
        businessCategory.contains("Grocery", true) -> listOf("Grains & Staples", "Dairy & Bakery", "Beverages", "Snacks", "Fresh Produce")
        businessCategory.contains("Clothing", true) -> listOf("Men's Wear", "Women's Wear", "Kids", "Footwear", "Accessories")
        businessCategory.contains("Electronics", true) || businessCategory.contains("Mobile", true) -> listOf("Smartphones", "Audio", "Chargers & Cables", "Appliances", "Accessories")
        businessCategory.contains("Medical", true) -> listOf("Medicines", "Wellness", "Personal Hygiene", "First Aid", "Baby Care")
        businessCategory.contains("Restaurants", true) -> listOf("Meals", "Starters", "Beverages", "Desserts", "Combos")
        else -> listOf("Popular Items", "Daily Essentials", "Value Packs", "New Arrivals")
    }
}

object ExpenseCategories {
    val all = listOf(
        "Rent",
        "Electricity",
        "Salaries",
        "Transport",
        "Maintenance",
        "Marketing",
        "Packaging",
        "Other Expenses"
    )
}
