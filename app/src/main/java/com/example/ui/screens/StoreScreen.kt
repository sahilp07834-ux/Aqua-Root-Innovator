package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.OrderEntity
import com.example.model.CartItem
import com.example.model.PaymentMethod
import com.example.model.StoreCatalog
import com.example.model.StoreProduct
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAquaRootColors
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(
    cartQuantities: Map<String, Int>,
    orders: List<OrderEntity>,
    lastPlacedOrder: OrderEntity?,
    onAddToCart: (StoreProduct) -> Unit,
    onUpdateQuantity: (String, Int) -> Unit,
    onPlaceOrder: (name: String, phone: String, address: String, payment: PaymentMethod) -> Unit,
    onDismissLastOrder: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalAquaRootColors.current
    val inrFormat = remember { NumberFormat.getIntegerInstance(Locale("en", "IN")) }

    var showCheckoutSheet by rememberSaveable { mutableStateOf(false) }
    var selectedSection by rememberSaveable { mutableStateOf("catalog") } // "catalog" or "orders"

    val cartItems: List<CartItem> = remember(cartQuantities) {
        StoreCatalog.mapNotNull { product ->
            val q = cartQuantities[product.id] ?: 0
            if (q > 0) CartItem(product, q) else null
        }
    }
    val cartCount = cartItems.sumOf { it.quantity }
    val cartTotal = cartItems.sumOf { it.product.priceInr * it.quantity }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section Switcher + Cart Banner
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = selectedSection == "catalog",
                        onClick = { selectedSection = "catalog" },
                        label = { Text("Hardware Kits (${StoreCatalog.size})") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("store_tab_catalog")
                    )
                    FilterChip(
                        selected = selectedSection == "orders",
                        onClick = { selectedSection = "orders" },
                        label = { Text("My Orders (${orders.size})") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("store_tab_orders")
                    )
                }
            }

            if (selectedSection == "catalog") {
                if (cartCount > 0) {
                    item {
                        GlassCard(highlightBorder = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ShoppingCart,
                                        contentDescription = "Shopping Cart",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column {
                                        Text(
                                            text = "$cartCount item(s) in Cart",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "Total: ₹${inrFormat.format(cartTotal)}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Button(
                                    onClick = { showCheckoutSheet = true },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("checkout_button")
                                ) {
                                    Text("Checkout")
                                }
                            }
                        }
                    }
                }

                items(StoreCatalog, key = { it.id }) { product ->
                    val qty = cartQuantities[product.id] ?: 0
                    ProductCatalogCard(
                        product = product,
                        quantity = qty,
                        formattedPrice = "₹${inrFormat.format(product.priceInr)}",
                        onAddToCart = { onAddToCart(product) },
                        onIncrement = { onUpdateQuantity(product.id, 1) },
                        onDecrement = { onUpdateQuantity(product.id, -1) }
                    )
                }
            } else {
                if (orders.isEmpty()) {
                    item {
                        GlassCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ReceiptLong,
                                    contentDescription = "No orders yet",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No Orders Placed Yet",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Order an AQUA ROOT INNOVATOR kit from the catalog to generate your #ARI-XXXX tracking ID.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(orders, key = { it.orderId }) { order ->
                        OrderHistoryCard(
                            order = order,
                            formattedTotal = "₹${inrFormat.format(order.totalInr)}",
                            onConfirmEmail = { launchOrderEmail(context, order, onShowSnackbar) },
                            onShareWhatsApp = { launchOrderWhatsApp(context, order, onShowSnackbar) }
                        )
                    }
                }
            }
        }
    }

    if (showCheckoutSheet) {
        CheckoutBottomSheet(
            cartItems = cartItems,
            totalInr = cartTotal,
            formattedTotal = "₹${inrFormat.format(cartTotal)}",
            onDismiss = { showCheckoutSheet = false },
            onSubmitOrder = { name, phone, address, payment ->
                onPlaceOrder(name, phone, address, payment)
                showCheckoutSheet = false
                selectedSection = "orders"
            }
        )
    }

    if (lastPlacedOrder != null) {
        AlertDialog(
            onDismissRequest = onDismissLastOrder,
            icon = {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Order Confirmed",
                    tint = ext.optimalGreen,
                    modifier = Modifier.size(36.dp)
                )
            },
            title = {
                Text(
                    text = "Order ${lastPlacedOrder.orderId} Placed!",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Saved to My Orders. Total: ₹${inrFormat.format(lastPlacedOrder.totalInr)} (${lastPlacedOrder.paymentMethod})",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = lastPlacedOrder.itemsSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { launchOrderEmail(context, lastPlacedOrder, onShowSnackbar) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("confirm_email_dialog_button")
                    ) {
                        Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Confirm via Email")
                    }
                    OutlinedButton(
                        onClick = { launchOrderWhatsApp(context, lastPlacedOrder, onShowSnackbar) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("whatsapp_dialog_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("WhatsApp Order Summary")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissLastOrder) {
                    Text("Done")
                }
            }
        )
    }
}

@Composable
private fun ProductCatalogCard(
    product: StoreProduct,
    quantity: Int,
    formattedPrice: String,
    onAddToCart: () -> Unit,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit
) {
    GlassCard {
        Box {
            Image(
                painter = painterResource(id = product.imageRes),
                contentDescription = product.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = product.badge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = product.name,
            style = MaterialTheme.typography.titleLarge
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = product.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))
        product.specs.forEach { spec ->
            Text(
                text = "• $spec",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formattedPrice,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary
            )

            if (quantity == 0) {
                Button(
                    onClick = onAddToCart,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_to_cart_${product.id}")
                ) {
                    Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add to Cart")
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDecrement,
                            modifier = Modifier.testTag("decrement_${product.id}")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Decrease quantity")
                        }
                        Text(
                            text = quantity.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        IconButton(
                            onClick = onIncrement,
                            modifier = Modifier.testTag("increment_${product.id}")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Increase quantity")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckoutBottomSheet(
    cartItems: List<CartItem>,
    totalInr: Int,
    formattedTotal: String,
    onDismiss: () -> Unit,
    onSubmitOrder: (String, String, String, PaymentMethod) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var paymentMethod by rememberSaveable { mutableStateOf(PaymentMethod.UPI) }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Checkout • AQUA ROOT Store",
                style = MaterialTheme.typography.headlineSmall
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    cartItems.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${item.quantity}x ${item.product.name}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "₹${item.product.priceInr * item.quantity}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Payable Total", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = formattedTotal,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorText = null },
                label = { Text("Customer Full Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checkout_name_input")
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it; errorText = null },
                label = { Text("Phone Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checkout_phone_input")
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it; errorText = null },
                label = { Text("Delivery Address & PIN Code") },
                minLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checkout_address_input")
            )

            Text(
                text = "Payment Method",
                style = MaterialTheme.typography.titleSmall
            )
            PaymentMethod.entries.forEach { method ->
                Surface(
                    onClick = { paymentMethod = method },
                    shape = RoundedCornerShape(12.dp),
                    color = if (paymentMethod == method) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payment_${method.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = paymentMethod == method,
                            onClick = { paymentMethod = method }
                        )
                        Icon(
                            imageVector = if (method == PaymentMethod.UPI) Icons.Filled.Payments else Icons.Filled.LocalShipping,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(method.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = method.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    when {
                        name.isBlank() -> errorText = "Please enter your customer name."
                        phone.filter { it.isDigit() }.length < 10 -> errorText = "Please enter a valid 10-digit phone number."
                        address.isBlank() -> errorText = "Please enter your delivery address."
                        totalInr <= 0 -> errorText = "Cart is empty."
                        else -> onSubmitOrder(name, phone, address, paymentMethod)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("place_order_button")
            ) {
                Text("Place Order • $formattedTotal")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun OrderHistoryCard(
    order: OrderEntity,
    formattedTotal: String,
    onConfirmEmail: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    val ext = LocalAquaRootColors.current
    val fmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = order.orderId,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.primary
            )
            StatusPill(
                label = order.status,
                dotColor = ext.optimalGreen,
                containerColor = ext.optimalContainer,
                contentColor = ext.optimalGreen
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = order.itemsSummary, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${order.customerName} • ${order.phone}\n${order.deliveryAddress}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${order.paymentMethod} • ${fmt.format(Date(order.createdAtMs))}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formattedTotal,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onConfirmEmail,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("order_email_${order.orderId}")
            ) {
                Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Email Confirm", maxLines = 1)
            }
            Button(
                onClick = onShareWhatsApp,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("order_whatsapp_${order.orderId}")
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("WhatsApp", maxLines = 1)
            }
        }
    }
}

private fun buildOrderSummaryText(order: OrderEntity): String = """
    AQUA ROOT INNOVATOR - Order Confirmation
    Order ID: ${order.orderId}
    Customer: ${order.customerName}
    Phone: ${order.phone}
    Address: ${order.deliveryAddress}
    Items: ${order.itemsSummary}
    Payment: ${order.paymentMethod}
    Total: ₹${order.totalInr}
""".trimIndent()

private fun launchOrderEmail(
    context: Context,
    order: OrderEntity,
    onShowSnackbar: (String) -> Unit
) {
    val subject = "Order Confirmation ${order.orderId} - AQUA ROOT INNOVATOR"
    val body = buildOrderSummaryText(order)
    val uri = Uri.parse(
        "mailto:ARI.Delivery.in@gmail.com?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
    )
    val intent = Intent(Intent.ACTION_SENDTO, uri)
    runCatching { context.startActivity(intent) }
        .onFailure { onShowSnackbar("No email app found. Delivery Desk: ARI.Delivery.in@gmail.com") }
}

private fun launchOrderWhatsApp(
    context: Context,
    order: OrderEntity,
    onShowSnackbar: (String) -> Unit
) {
    val text = buildOrderSummaryText(order)
    val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=${Uri.encode(text)}"))
    runCatching { context.startActivity(waIntent) }
        .onFailure {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            runCatching { context.startActivity(Intent.createChooser(fallback, "Share Order Summary")) }
                .onFailure { onShowSnackbar("Could not open WhatsApp or Share sheet.") }
        }
}
