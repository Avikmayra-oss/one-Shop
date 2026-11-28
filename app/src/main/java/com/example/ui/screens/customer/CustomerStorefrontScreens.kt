package com.example.ui.screens.customer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.LatLngPoint
import com.example.core.LocationHelper
import com.example.core.ShopBranchMapDialog
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.BusinessCategories
import com.example.data.model.Coupon
import com.example.data.model.CreditEntry
import com.example.data.model.Enquiry
import com.example.data.model.InventoryItem
import com.example.data.model.Product
import com.example.data.model.Review
import com.example.localization.LocalAppCopy
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatInr
import com.example.viewmodel.AuthUiState
import com.example.viewmodel.CustomerUiState
import java.util.Locale

@Composable
fun CustomerHomeContent(
    authState: AuthUiState,
    customerState: CustomerUiState,
    onCategorySelected: (String) -> Unit,
    onVisitBranch: (Branch) -> Unit,
    onToggleFavourite: (String) -> Unit
) {
    val copy = LocalAppCopy.current
    val cats = remember { listOf("All") + BusinessCategories.all }
    val favIds = authState.profile?.favouriteShopIds.orEmpty()

    val filteredBranches = remember(
        customerState.branches,
        customerState.businesses,
        customerState.selectedCategory,
        customerState.customerLocation
    ) {
        customerState.branches.filter { br ->
            customerState.selectedCategory == "All" ||
                br.categories.any { it.equals(customerState.selectedCategory, ignoreCase = true) }
        }.sortedBy { br ->
            val loc = customerState.customerLocation
            if (loc != null && br.latitude != 0.0 && br.longitude != 0.0) {
                LocationHelper.distanceKm(loc.latitude, loc.longitude, br.latitude, br.longitude)
            } else {
                9999.0
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (authState.announcements.isNotEmpty()) {
            item {
                val ann = authState.announcements.first()
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Campaign, contentDescription = null)
                        Column {
                            Text(ann.title, style = MaterialTheme.typography.titleSmall)
                            Text(ann.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                cats.forEach { cat ->
                    FilterChip(
                        selected = customerState.selectedCategory == cat,
                        onClick = { onCategorySelected(cat) },
                        label = { Text(cat) }
                    )
                }
            }
        }

        item {
            Text(copy.nearbyShops, style = MaterialTheme.typography.titleLarge)
        }

        if (filteredBranches.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No verified shops found nearby",
                    subtitle = "Once local businesses are approved by ONE SHOP Admin, they appear here automatically."
                )
            }
        } else {
            items(filteredBranches, key = { it.id }) { branch ->
                val biz = customerState.businesses.firstOrNull { it.id == branch.businessId }
                ShopBranchCard(
                    branch = branch,
                    business = biz,
                    customerLocation = customerState.customerLocation,
                    isFavourite = favIds.contains(branch.businessId),
                    onToggleFavourite = { onToggleFavourite(branch.businessId) },
                    onVisit = { onVisitBranch(branch) }
                )
            }
        }
    }
}

@Composable
fun ShopBranchCard(
    branch: Branch,
    business: Business?,
    customerLocation: LatLngPoint?,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onVisit: () -> Unit
) {
    val copy = LocalAppCopy.current
    val distKm = customerLocation?.let {
        LocationHelper.distanceKm(it.latitude, it.longitude, branch.latitude, branch.longitude)
    } ?: -1.0

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shop_card_${branch.id}")
            .clickable(onClick = onVisit),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = MaterialTheme.shapes.large
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (!business?.logoUri.isNullOrBlank()) {
                        AsyncImage(
                            model = business?.logoUri,
                            contentDescription = branch.businessName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Storefront, contentDescription = null)
                            }
                        }
                    }
                    Column {
                        Text(
                            branch.businessName.ifBlank { business?.businessName.orEmpty() },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${branch.branchName} • ${branch.area.ifBlank { branch.city }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onToggleFavourite) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favourite shop",
                        tint = if (isFavourite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                branch.categories.take(2).forEach { cat -> StatusPill(label = cat) }
                if (distKm >= 0.0) {
                    StatusPill(
                        label = String.format(Locale.US, "%.1f km", distKm),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                if (branch.deliveryEnabled) {
                    StatusPill(label = "Delivery")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Hours: ${branch.openingHours}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onVisit, modifier = Modifier.testTag("visit_shop_${branch.id}")) {
                    Text(copy.visitShop)
                }
            }
        }
    }
}

@Composable
fun CustomerSearchContent(
    customerState: CustomerUiState,
    onSearchChange: (String) -> Unit,
    onVisitBranch: (Branch) -> Unit,
    onOpenProduct: (Product) -> Unit,
    onAddToCart: (Product) -> Unit
) {
    val q = customerState.searchQuery.trim()
    val matchingBranches = remember(customerState.branches, q) {
        if (q.isBlank()) customerState.branches else customerState.branches.filter {
            it.businessName.contains(q, true) ||
                it.branchName.contains(q, true) ||
                it.city.contains(q, true) ||
                it.area.contains(q, true) ||
                it.categories.any { c -> c.contains(q, true) }
        }
    }
    val matchingProducts = remember(customerState.products, customerState.branches, q) {
        val approvedBranchIds = customerState.branches.map { it.id }.toSet()
        customerState.products.filter { prod ->
            prod.branchId in approvedBranchIds && (
                q.isBlank() ||
                    prod.name.contains(q, true) ||
                    prod.categoryName.contains(q, true) ||
                    prod.sku.contains(q, true)
                )
        }.take(40)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = customerState.searchQuery,
                onValueChange = onSearchChange,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text("Search products, categories, or shops") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_search_input")
            )
        }

        if (matchingBranches.isNotEmpty()) {
            item { Text("Shops (${matchingBranches.size})", style = MaterialTheme.typography.titleMedium) }
            items(matchingBranches.take(6), key = { "sr_br_${it.id}" }) { br ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onVisitBranch(br) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(br.businessName, style = MaterialTheme.typography.titleSmall)
                            Text("${br.branchName} • ${br.city}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onVisitBranch(br) }) { Text("Visit") }
                    }
                }
            }
        }

        item { Text("Products (${matchingProducts.size})", style = MaterialTheme.typography.titleMedium) }
        if (matchingProducts.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No matching products",
                    subtitle = "Try another keyword or clear your search filter.",
                    showIllustration = false
                )
            }
        } else {
            items(matchingProducts, key = { "sr_pd_${it.id}" }) { prod ->
                val br = customerState.branches.firstOrNull { it.id == prod.branchId }
                val inv = customerState.inventory.firstOrNull {
                    it.branchId == prod.branchId && it.productId == prod.id
                }
                val avail = inv?.availableStock ?: 0L
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenProduct(prod) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(prod.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${br?.businessName.orEmpty()} • ${prod.categoryName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${formatInr(prod.effectivePrice)} • Stock: $avail",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = { onAddToCart(prod) },
                            enabled = avail > 0L
                        ) {
                            Text(if (avail > 0L) "Add" else "Out")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorefrontScreen(
    branch: Branch,
    business: Business?,
    allBusinessBranches: List<Branch>,
    products: List<Product>,
    inventory: List<InventoryItem>,
    coupons: List<Coupon>,
    reviews: List<Review>,
    enquiries: List<Enquiry>,
    creditEntries: List<CreditEntry>,
    customerLocation: LatLngPoint?,
    isFavourite: Boolean,
    cartCount: Int,
    onSwitchBranch: (Branch) -> Unit,
    onToggleFavourite: () -> Unit,
    onBack: () -> Unit,
    onOpenCart: () -> Unit,
    onOpenProductDetail: (Product) -> Unit,
    onAddToCart: (Product, String) -> Unit,
    onSubmitReview: (Long, String) -> Unit,
    onSendEnquiry: (String, String) -> Unit,
    onRequestCreditCorrection: (String, String) -> Unit
) {
    var selectedCategory by remember { mutableStateOf("All") }
    var search by remember { mutableStateOf("") }
    var showMapDialog by remember { mutableStateOf(false) }
    var showEnquiryDialog by remember { mutableStateOf(false) }
    var showReviewDialog by remember { mutableStateOf(false) }
    var showCreditDialog by remember { mutableStateOf(false) }

    val categories = remember(products) {
        listOf("All") + products.map { it.categoryName }.distinct().sorted()
    }
    val filteredProducts = remember(products, selectedCategory, search) {
        products.filter { p ->
            (selectedCategory == "All" || p.categoryName == selectedCategory) &&
                (search.isBlank() || p.name.contains(search, true) || p.description.contains(search, true))
        }
    }
    val avgRating = remember(reviews) {
        if (reviews.isEmpty()) 0.0 else reviews.map { it.rating }.average()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("storefront_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(
                            branch.businessName.ifBlank { business?.businessName.orEmpty() },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(branch.branchName, style = MaterialTheme.typography.labelSmall)
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavourite) {
                        Icon(
                            if (isFavourite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favourite"
                        )
                    }
                    // Top-Right Store Map Icon
                    IconButton(
                        onClick = { showMapDialog = true },
                        modifier = Modifier.testTag("storefront_map_button")
                    ) {
                        Icon(Icons.Default.Map, contentDescription = "View Shop on Map")
                    }
                    IconButton(onClick = onOpenCart, modifier = Modifier.testTag("storefront_cart_button")) {
                        Box {
                            Icon(Icons.Default.ShoppingCart, contentDescription = "Cart")
                            if (cartCount > 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondary,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Text(
                                        "$cartCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(branch.address, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Open: ${branch.openingHours} • Min Order: ${formatInr(branch.minOrderAmount)} • Delivery Fee: ${formatInr(branch.deliveryFee)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (allBusinessBranches.size > 1) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                allBusinessBranches.forEach { br ->
                                    FilterChip(
                                        selected = br.id == branch.id,
                                        onClick = { onSwitchBranch(br) },
                                        label = { Text(br.branchName) }
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showEnquiryDialog = true },
                                modifier = Modifier.weight(1f).testTag("storefront_enquire_button")
                            ) {
                                Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Enquire")
                            }
                            OutlinedButton(
                                onClick = { showReviewDialog = true },
                                modifier = Modifier.weight(1f).testTag("storefront_review_button")
                            ) {
                                Icon(Icons.Default.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(if (avgRating > 0) " ${String.format(Locale.US, "%.1f", avgRating)}★" else " Review")
                            }
                            OutlinedButton(
                                onClick = { showCreditDialog = true },
                                modifier = Modifier.weight(1f).testTag("storefront_udhaar_button")
                            ) {
                                Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Udhaar")
                            }
                        }
                    }
                }
            }

            if (coupons.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        coupons.forEach { cpn ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.LocalOffer, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(
                                        "${cpn.code}: ${if (cpn.discountType == "Percent") "${cpn.discountValue.toInt()}% OFF" else "₹${cpn.discountValue.toInt()} OFF"}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    label = { Text("Search in ${branch.businessName}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No products available",
                        subtitle = "This branch hasn't published active products in this category yet.",
                        showIllustration = false
                    )
                }
            } else {
                items(filteredProducts, key = { it.id }) { prod ->
                    val inv = inventory.firstOrNull { it.productId == prod.id }
                    val avail = inv?.availableStock ?: 0L
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProductDetail(prod) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (prod.imageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = prod.imageUrl,
                                    contentDescription = prod.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(prod.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${prod.categoryName} • ${prod.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        formatInr(prod.effectivePrice),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (prod.discountPrice > 0.0 && prod.discountPrice < prod.sellingPrice) {
                                        Text(
                                            formatInr(prod.sellingPrice),
                                            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.LineThrough),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        label = when {
                                            avail <= 0L -> "Out of Stock"
                                            avail <= (inv?.minStockLevel ?: 5L) -> "Low ($avail left)"
                                            else -> "In Stock ($avail)"
                                        },
                                        containerColor = if (avail <= 0L) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = if (avail <= 0L) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Button(
                                onClick = { onAddToCart(prod, prod.variants.firstOrNull().orEmpty()) },
                                enabled = avail > 0L,
                                modifier = Modifier.testTag("add_cart_${prod.id}")
                            ) {
                                Icon(Icons.Default.AddShoppingCart, contentDescription = "Add", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (reviews.isNotEmpty()) {
                item { Text("Verified Customer Reviews (${reviews.size})", style = MaterialTheme.typography.titleMedium) }
                items(reviews.take(5), key = { it.id }) { rev ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(rev.customerName, style = MaterialTheme.typography.titleSmall)
                                Text("${rev.rating} ★", color = MaterialTheme.colorScheme.secondary)
                            }
                            if (rev.comment.isNotBlank()) Text(rev.comment, style = MaterialTheme.typography.bodySmall)
                            if (rev.ownerReply.isNotBlank()) {
                                Text(
                                    "Owner reply: ${rev.ownerReply}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (enquiries.isNotEmpty()) {
                item { Text("Your Enquiries (${enquiries.size})", style = MaterialTheme.typography.titleMedium) }
                items(enquiries.take(4), key = { it.id }) { enq ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(enq.subject, style = MaterialTheme.typography.titleSmall)
                                StatusPill(label = enq.status)
                            }
                            Text(enq.message, style = MaterialTheme.typography.bodySmall)
                            if (enq.reply.isNotBlank()) {
                                Text("Shop reply: ${enq.reply}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMapDialog) {
        ShopBranchMapDialog(
            shopName = branch.businessName,
            branchName = branch.branchName,
            address = branch.address,
            branchLat = branch.latitude,
            branchLng = branch.longitude,
            customerLocation = customerLocation,
            onDismiss = { showMapDialog = false }
        )
    }

    if (showEnquiryDialog) {
        var subject by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showEnquiryDialog = false },
            title = { Text("Send Enquiry to ${branch.businessName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true)
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Message / Stock Question") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (message.isNotBlank()) {
                            onSendEnquiry(subject.ifBlank { "Store Enquiry" }, message)
                            showEnquiryDialog = false
                        }
                    },
                    enabled = message.isNotBlank()
                ) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { showEnquiryDialog = false }) { Text("Cancel") } }
        )
    }

    if (showReviewDialog) {
        var rating by remember { mutableLongStateOf(5L) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReviewDialog = false },
            title = { Text("Rate ${branch.businessName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1L..5L).forEach { r ->
                            IconButton(onClick = { rating = r }) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = "$r stars",
                                    tint = if (r <= rating) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Write your experience") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSubmitReview(rating, comment)
                        showReviewDialog = false
                    }
                ) { Text("Post Review") }
            },
            dismissButton = { TextButton(onClick = { showReviewDialog = false }) { Text("Cancel") } }
        )
    }

    if (showCreditDialog) {
        val balance = creditEntries.sumOf { if (it.entryType == "CreditSale") it.amount else -it.amount }
        var correctionNote by remember { mutableStateOf("") }
        var selectedEntryId by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreditDialog = false },
            title = { Text("My Udhaar / Credit Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Net Outstanding: ${formatInr(balance)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (creditEntries.isEmpty()) {
                        Text("No Udhaar ledger entries at this shop yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        creditEntries.take(6).forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedEntryId = entry.id },
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${entry.entryType} • ${entry.note}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(formatInr(entry.amount), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (selectedEntryId.isNotBlank()) {
                            OutlinedTextField(
                                value = correctionNote,
                                onValueChange = { correctionNote = it },
                                label = { Text("Request correction for selected entry") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (selectedEntryId.isNotBlank() && correctionNote.isNotBlank()) {
                    Button(
                        onClick = {
                            onRequestCreditCorrection(selectedEntryId, correctionNote)
                            showCreditDialog = false
                        }
                    ) { Text("Send Request") }
                } else {
                    TextButton(onClick = { showCreditDialog = false }) { Text("Close") }
                }
            }
        )
    }
}

@Composable
fun ProductDetailDialog(
    product: Product,
    availableStock: Long,
    onAddToCart: (variant: String, quantity: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedVariant by remember { mutableStateOf(product.variants.firstOrNull().orEmpty()) }
    var qty by remember { mutableIntStateOf(1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(product.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (product.imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = product.imageUrl,
                        contentDescription = product.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }
                Text(product.description.ifBlank { "Sold by local verified store • SKU ${product.sku}" })
                Text(
                    "Price: ${formatInr(product.effectivePrice)} (${product.taxPercent}% tax) • Available: $availableStock",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (product.variants.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        product.variants.forEach { v ->
                            FilterChip(
                                selected = selectedVariant == v,
                                onClick = { selectedVariant = v },
                                label = { Text(v) }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { if (qty > 1) qty-- }) { Text("-") }
                    Text("$qty", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { if (qty < availableStock) qty++ }) { Text("+") }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAddToCart(selectedVariant, qty) },
                enabled = availableStock > 0L
            ) {
                Text(if (availableStock > 0L) "Add $qty to Cart" else "Out of Stock")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
