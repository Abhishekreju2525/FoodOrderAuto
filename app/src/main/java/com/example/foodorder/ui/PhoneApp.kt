package com.example.foodorder.ui

import android.app.Activity
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.foodorder.R
import com.example.foodorder.model.*
import com.example.foodorder.notify.OrderNotifier
import com.example.foodorder.store.AppStore
import kotlinx.coroutines.launch
import java.util.Locale

// ---- Theme ----

private data class Palette(val id: String, val label: String, val light: ColorScheme, val dark: ColorScheme)

private fun scheme(dark: Boolean, p: Long, pc: Long, s: Long, sc: Long, t: Long): ColorScheme {
    val on = if (dark) Color(0xFF1C1B1F) else Color.White
    val onC = if (dark) Color(0xFFF4EFF4) else Color(0xFF1C1B1F)
    return if (dark) darkColorScheme(
        primary = Color(p), onPrimary = on, primaryContainer = Color(pc), onPrimaryContainer = onC,
        secondary = Color(s), onSecondary = on, secondaryContainer = Color(sc), onSecondaryContainer = onC,
        tertiary = Color(t),
    ) else lightColorScheme(
        primary = Color(p), onPrimary = on, primaryContainer = Color(pc), onPrimaryContainer = onC,
        secondary = Color(s), onSecondary = on, secondaryContainer = Color(sc), onSecondaryContainer = onC,
        tertiary = Color(t),
    )
}

private val PALETTES = listOf(
    Palette(
        "green", "Green",
        scheme(false, 0xFF107C41, 0xFFC4EED2, 0xFFB86E00, 0xFFFFDDB3, 0xFF2B6A4F),
        scheme(true, 0xFF4CD08A, 0xFF005228, 0xFFFFC266, 0xFF633F00, 0xFF8FD5B0),
    ),
    Palette(
        "saffron", "Saffron",
        scheme(false, 0xFFC2410C, 0xFFFFDBCB, 0xFF00796B, 0xFFC8EFE9, 0xFFA15C00),
        scheme(true, 0xFFFFB68A, 0xFF6E2A00, 0xFF6FD6C8, 0xFF00463F, 0xFFFFB95C),
    ),
    Palette(
        "mint", "Mint",
        scheme(false, 0xFF00796B, 0xFFB9F2E7, 0xFF4A6360, 0xFFCCE8E3, 0xFF44617A),
        scheme(true, 0xFF5FDBC6, 0xFF00504A, 0xFFB1CCC7, 0xFF334B48, 0xFFACCAE6),
    ),
    Palette(
        "berry", "Berry",
        scheme(false, 0xFFA4005C, 0xFFFFD9E4, 0xFF74565F, 0xFFFFD9E2, 0xFF7C5635),
        scheme(true, 0xFFFFB1C9, 0xFF7A0044, 0xFFE2BDC6, 0xFF5A3F47, 0xFFEFBD94),
    ),
    Palette(
        "ocean", "Ocean",
        scheme(false, 0xFF0061A4, 0xFFD1E4FF, 0xFF535F70, 0xFFD7E3F7, 0xFF6B5778),
        scheme(true, 0xFF9ECAFF, 0xFF00497D, 0xFFBBC7DB, 0xFF3C4858, 0xFFD7BDE4),
    ),
)
private const val DYNAMIC = "dynamic"

@Composable
fun FoodTheme(content: @Composable () -> Unit) {
    val state by AppStore.state.collectAsState()
    val dark = when (state.darkMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val colors = if (state.themeId == DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        val p = PALETTES.firstOrNull { it.id == state.themeId } ?: PALETTES[0]
        if (dark) p.dark else p.light
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = colors) {
        Surface(color = MaterialTheme.colorScheme.background, content = content)
    }
}

// ---- Shell ----

private enum class PhoneTab(val label: String, @DrawableRes val icon: Int) {
    MENU("Menu", R.drawable.ic_restaurant),
    CART("Cart", R.drawable.ic_cart),
    ORDERS("Orders", R.drawable.ic_list),
    SETTINGS("Settings", R.drawable.ic_tune),
}

@Composable
fun PhoneApp() {
    val state by AppStore.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(PhoneTab.MENU) }
    val snackbar = remember { SnackbarHostState() }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                PhoneTab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = {
                            BadgedBox(badge = {
                                if (t == PhoneTab.CART && state.cartCount > 0) Badge { Text("${state.cartCount}") }
                            }) { Icon(painterResource(t.icon), contentDescription = t.label) }
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                PhoneTab.MENU -> MenuTab(state)
                PhoneTab.CART -> CartTab(state, snackbar, onBrowse = { tab = PhoneTab.MENU }, onOrdered = { tab = PhoneTab.ORDERS })
                PhoneTab.ORDERS -> OrdersTab(state)
                PhoneTab.SETTINGS -> SettingsTab(state)
            }
        }
    }
}

// ---- Shared pieces ----

@Composable
private fun Screen(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
)

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))

/** Food photo (bundled PNG), or the item's emoji on a tinted tile when there is none. */
@Composable
private fun FoodThumb(item: MenuItem?, size: Int = 64) = Box(
    Modifier.size(size.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer),
    contentAlignment = Alignment.Center,
) {
    val photo = item?.photoRes()
    if (photo != null) {
        Image(painterResource(photo), contentDescription = item.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else {
        Text(item?.emoji ?: "🍽️", fontSize = (size / 2).sp)
    }
}

@Composable
private fun Stepper(qty: Int, onChange: (Int) -> Unit) = Surface(
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.primary,
    contentColor = MaterialTheme.colorScheme.onPrimary,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("−") { onChange(qty - 1) }
        Text("$qty", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 22.dp))
        StepButton("+", enabled = qty < AppStore.MAX_QTY) { onChange(qty + 1) }
    }
}

@Composable
private fun StepButton(label: String, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.size(38.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Text(label, style = MaterialTheme.typography.titleLarge) }

// ---- Menu ----

@Composable
private fun MenuTab(state: StoreState) {
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    val items = state.menu.filter { !favoritesOnly || it.isFavorite }
    Screen {
        item { Hero() }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !favoritesOnly, onClick = { favoritesOnly = false }, label = { Text("All") })
                FilterChip(
                    selected = favoritesOnly, onClick = { favoritesOnly = true }, label = { Text("Favorites") },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_star), null, Modifier.size(18.dp)) },
                )
            }
        }
        items(items, key = { it.id }) { MenuCard(it, state.cartQty(it.id)) }
    }
}

@Composable
private fun Hero() {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(c.primary, c.tertiary)))
            .padding(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("DriveBite", color = c.onPrimary, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Hot food, brought to your car. Order here, in Android Auto, or just ask Gemini.",
                color = c.onPrimary.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun MenuCard(item: MenuItem, qty: Int) {
    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            FoodThumb(item)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (item.isFavorite) {
                        Spacer(Modifier.width(4.dp))
                        Icon(painterResource(R.drawable.ic_star), "Favorite", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                    }
                }
                Text(item.price.money(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                if (item.extras.isNotEmpty()) {
                    Text(item.extras.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (qty == 0) {
                FilledTonalButton(onClick = { AppStore.addToCart(item) }) { Text("Add") }
            } else {
                Stepper(qty) { AppStore.setCartQty(item, it) }
            }
        }
    }
}

// ---- Cart ----

@Composable
private fun CartTab(state: StoreState, snackbar: SnackbarHostState, onBrowse: () -> Unit, onOrdered: () -> Unit) {
    if (state.cart.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("🛒", fontSize = 64.sp)
            Text("Your cart is empty", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
            Text("Add a few favorites and check out here or from your car.", textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
            Button(onClick = onBrowse) { Text("Browse menu") }
        }
        return
    }

    val scope = rememberCoroutineScope()
    var fulfillment by rememberSaveable { mutableStateOf(Fulfillment.DELIVERY) }
    var storeId by rememberSaveable { mutableStateOf(SAMPLE_STORES.first().id) }
    val pickup = fulfillment == Fulfillment.STORESIDE_PICKUP
    val total = state.cart.total()
    val wallet = state.wallets.firstOrNull { it.id == state.selectedWalletId }

    Screen {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Your cart", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { AppStore.clearCart() }) { Text("Clear") }
            }
        }
        items(state.cart, key = { it.item.id }) { line ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    FoodThumb(line.item, 52)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(line.item.name, fontWeight = FontWeight.SemiBold)
                        Text("${line.item.price.money()} × ${line.qty} = ${line.subtotal.money()}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Stepper(line.qty) { AppStore.setCartQty(line.item, it) }
                }
            }
        }
        item { SectionTitle("How do you want it?") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Fulfillment.entries.forEach { f ->
                    FilterChip(
                        selected = fulfillment == f, onClick = { fulfillment = f },
                        label = { Text(f.label) },
                        leadingIcon = {
                            Icon(painterResource(if (f == Fulfillment.DELIVERY) R.drawable.ic_delivery else R.drawable.ic_store), null, Modifier.size(18.dp))
                        },
                    )
                }
            }
        }
        if (pickup) {
            item { SectionTitle("Pickup store") }
            items(SAMPLE_STORES, key = { "st-" + it.id }) { st ->
                SelectCard(selected = st.id == storeId, onClick = { storeId = st.id }) {
                    Column(Modifier.weight(1f)) {
                        Text(st.name)
                        Text(st.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(st.distanceKm.km(), color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp))
                }
            }
        }
        item { SectionTitle("Pay with") }
        items(state.wallets, key = { "w-" + it.id }) { w ->
            val low = w.balance < total
            val selected = w.id == state.selectedWalletId
            OutlinedCard(
                onClick = { AppStore.selectWallet(w.id) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                border = if (selected) CardDefaults.outlinedCardBorder().copy(brush = Brush.linearGradient(
                    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary))) else CardDefaults.outlinedCardBorder(),
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = selected, onClick = { AppStore.selectWallet(w.id) })
                    Text(w.name, Modifier.weight(1f))
                    Text(
                        if (low) "${w.balance.money()} · low" else w.balance.money(),
                        color = if (low) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }
        }
        item {
            Card(
                Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BillRow("Items", "${state.cartCount}")
                    BillRow(if (pickup) "Pickup · ${storeById(storeId)?.name}" else fulfillment.label, "Free")
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    BillRow("Total", total.money(), bold = true)
                }
            }
        }
        item {
            val canPay = wallet != null && wallet.balance >= total
            Button(
                onClick = {
                    val result = AppStore.placeOrder(state.cart, fulfillment, wallet?.id, clearCart = true, storeId = if (pickup) storeId else null)
                    scope.launch {
                        snackbar.showSnackbar(result.fold({ "Order placed · ${it.total.money()}" }, { it.message ?: "Order failed" }))
                    }
                    if (result.isSuccess) onOrdered()
                },
                enabled = canPay,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(if (canPay) "Place order · ${total.money()}" else "Choose a payment method with enough balance",
                    fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SelectCard(selected: Boolean, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) = OutlinedCard(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    border = if (selected) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else CardDefaults.outlinedCardBorder(),
) {
    Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        content()
    }
}

@Composable
private fun BillRow(label: String, value: String, bold: Boolean = false) = Row {
    val w = if (bold) FontWeight.Bold else FontWeight.Normal
    Text(label, Modifier.weight(1f), fontWeight = w)
    Text(value, fontWeight = w)
}

// ---- Orders ----

@Composable
private fun OrdersTab(state: StoreState) = Screen {
    item { Text("Orders", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
    if (state.orders.isEmpty()) item { Text("No orders yet", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    items(state.orders, key = { it.id }) { OrderCard(it) }
}

@Composable
private fun OrderCard(o: Order) {
    ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            FoodThumb(o.items.firstOrNull()?.item, 52)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(o.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(o.status)
                }
                Text(o.summary, style = MaterialTheme.typography.bodyMedium)
                Text("${o.total.money()} · ${o.placeText} · ${o.walletName}", style = MaterialTheme.typography.bodyMedium)
                Text(o.dateMillis.dateTime(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatusBadge(status: OrderStatus) {
    val c = status.color()
    Surface(color = c.copy(alpha = 0.18f), shape = RoundedCornerShape(50)) {
        Text(
            status.label, color = c, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

private fun OrderStatus.color(): Color = when (this) {
    OrderStatus.PLACED -> Color(0xFF1E88E5)
    OrderStatus.PREPARING -> Color(0xFFF57C00)
    OrderStatus.READY -> Color(0xFF2E7D32)
    OrderStatus.DELIVERED -> Color(0xFF757575)
    OrderStatus.CANCELLED -> Color(0xFFC62828)
}

// ---- Settings (appearance + test controls) ----

@Composable
private fun SettingsTab(state: StoreState) = Screen {
    item { Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
    item { SectionTitle("Color theme") }
    item {
        val dark = MaterialTheme.colorScheme.background.let { (it.red + it.green + it.blue) < 1.5f }
        val options = PALETTES.map { Triple(it.id, it.label, if (dark) it.dark.primary else it.light.primary) } +
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                listOf(Triple(DYNAMIC, "Wallpaper", if (dark) dynamicDarkColorScheme(LocalContext.current).primary
                else dynamicLightColorScheme(LocalContext.current).primary))
            } else emptyList()
        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(options, key = { it.first }) { (id, label, color) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { AppStore.setTheme(id) }) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(color)
                            .then(if (state.themeId == id) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { if (state.themeId == id) Icon(painterResource(R.drawable.ic_check), null, tint = Color.White) }
                    Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
    }
    item { SectionTitle("Appearance") }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (id, label) ->
                FilterChip(selected = state.darkMode == id, onClick = { AppStore.setDarkMode(id) }, label = { Text(label) })
            }
        }
    }
    item { SectionTitle("Notifications") }
    item {
        val ctx = LocalContext.current
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Demo: auto-progress new orders")
                    Text("Placed → Preparing → Ready → Delivered, every 8 s, with a notification at each step",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = state.demoAutoProgress, onCheckedChange = { AppStore.setDemoAutoProgress(it) })
            }
            OutlinedButton(onClick = { OrderNotifier.test(ctx) }, enabled = OrderNotifier.canNotify(ctx), modifier = Modifier.fillMaxWidth()) {
                Text(if (OrderNotifier.canNotify(ctx)) "Send test notification" else "Notifications are off (allow them in Android settings)")
            }
        }
    }
    item { SectionTitle("Test controls · wallet balances") }
    items(state.wallets, key = { it.id }) { BalanceField(it) }
    item { SectionTitle("Test controls · order status") }
    items(state.orders, key = { "s-" + it.id }) { StatusPicker(it) }
    item { SectionTitle("Photo credits") }
    item {
        Text(
            "Image credits:\n" + PHOTO_CREDITS.joinToString("\n") { "• $it" },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    item {
        Button(
            onClick = { AppStore.reset() },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Reset mock data") }
    }
}

private fun Double.plain(): String = String.format(Locale.US, "%.2f", this)

@Composable
private fun BalanceField(wallet: Wallet) {
    var text by remember(wallet.id) { mutableStateOf(wallet.balance.plain()) }
    // Sync when the balance changes elsewhere (order placed in the car, reset).
    LaunchedEffect(wallet.balance) {
        if (text.toDoubleOrNull() != wallet.balance) text = wallet.balance.plain()
    }
    OutlinedTextField(
        value = text,
        onValueChange = { v ->
            text = v
            v.toDoubleOrNull()?.takeIf { it >= 0 }?.let { AppStore.setWalletBalance(wallet.id, it) }
        },
        label = { Text(wallet.name) },
        prefix = { Text("₹") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun StatusPicker(order: Order) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(order.summary, Modifier.weight(1f), maxLines = 2)
        Box {
            TextButton(onClick = { open = true }) { Text(order.status.label) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                OrderStatus.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.label) },
                        onClick = { AppStore.setOrderStatus(order.id, s); open = false },
                    )
                }
            }
        }
    }
}
