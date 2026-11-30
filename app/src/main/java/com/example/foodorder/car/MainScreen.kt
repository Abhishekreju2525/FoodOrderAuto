package com.example.foodorder.car

import androidx.annotation.DrawableRes
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.*
import com.example.foodorder.R
import com.example.foodorder.model.MenuItem
import com.example.foodorder.model.money
import com.example.foodorder.model.total
import com.example.foodorder.store.AppStore

/**
 * Root: TabTemplate with Menu (list), Stores, Cart (list, count in title) and Orders (list).
 * Tabs can't host map templates, so the Stores tab opens the POI map screen directly
 * and the tab bar stays on the previous tab; Back from the map returns there.
 */
class MainScreen(carContext: CarContext) : Screen(carContext) {
    private var activeTab = TAB_MENU

    init { invalidateOnStoreChange() }

    override fun onGetTemplate(): Template {
        val s = AppStore.state.value
        val content: Template = when (activeTab) {
            TAB_CART -> cart()
            TAB_ORDERS -> orders()
            else -> menu()
        }
        // Tabs have no badge API in the Car App Library, so the count goes in the title.
        val cartTitle = if (s.cartCount > 0) "Cart (${s.cartCount})" else "Cart"
        return TabTemplate.Builder(object : TabTemplate.TabCallback {
            override fun onTabSelected(tabContentId: String) {
                if (tabContentId == TAB_STORES) {
                    screenManager.push(StoresMapScreen(carContext))
                } else {
                    activeTab = tabContentId
                }
                invalidate() // re-asserts activeTab, so "Stores" never stays highlighted
            }
        })
            .setHeaderAction(Action.APP_ICON)
            .addTab(tab("Menu", R.drawable.ic_restaurant, TAB_MENU))
            .addTab(tab("Stores", R.drawable.ic_store, TAB_STORES))
            .addTab(tab(cartTitle, R.drawable.ic_cart, TAB_CART))
            .addTab(tab("Orders", R.drawable.ic_list, TAB_ORDERS))
            .setTabContents(TabContents.Builder(content).build())
            .setActiveTabContentId(activeTab)
            .build()
    }

    private fun tab(title: String, @DrawableRes icon: Int, id: String): Tab =
        Tab.Builder()
            .setTitle(title)
            // Selected tab's icon in brand green, the rest in the host's default color.
            .setIcon(carContext.icon(icon, if (id == activeTab) CarColor.PRIMARY else CarColor.DEFAULT))
            .setContentId(id)
            .build()

    /** Menu as a list so full names fit; "+" adds one to the cart, tapping the row opens the quantity picker. */
    private fun menu(): Template {
        val s = AppStore.state.value
        val list = ItemList.Builder()
        if (s.menu.isEmpty()) list.setNoItemsMessage("Menu is empty")
        s.menu.take(carContext.listLimit()).forEach { item ->
            val inCart = s.cartQty(item.id)
            val row = Row.Builder()
                .setTitle(item.name)
                .addText(item.details)
                .setImage(carContext.foodImage(item), Row.IMAGE_TYPE_LARGE)
                .setOnClickListener { screenManager.push(ItemScreen(carContext, item.id)) }
                .addAction(
                    Action.Builder()
                        .setIcon(carContext.icon(R.drawable.ic_add, CarColor.DEFAULT))
                        .setBackgroundColor(CarColor.PRIMARY)
                        .setOnClickListener { addOne(item) }
                        .build()
                )
//            if (inCart > 0) row.addText(coloredText("✓ $inCart in cart", CarColor.PRIMARY))
            list.addItem(row.build())
        }
        return ListTemplate.Builder().setSingleList(list.build()).build()
    }

    private fun addOne(item: MenuItem) {
        val inCart = AppStore.state.value.cartQty(item.id)
        val msg = if (inCart >= AppStore.MAX_QTY) {
            "You can add up to ${AppStore.MAX_QTY} of ${item.name}"
        } else {
            AppStore.addToCart(item, 1)
            "Added ${item.name} · ${inCart + 1} in cart"
        }
        CarToast.makeText(carContext, msg, CarToast.LENGTH_SHORT).show()
    }

    /**
     * Two sections: "Checkout" (a row styled to stand out: green icon, green text, filled green
     * button; rows can't have a background color) and "Items (n)" with − / + quantity buttons.
     * Rows may carry two buttons only from Car API 8; older hosts get just + (tap the row for more).
     */
    private fun cart(): Template {
        val cart = AppStore.state.value.cart
        if (cart.isEmpty()) {
            return ListTemplate.Builder().setSingleList(
                ItemList.Builder().setNoItemsMessage("Your cart is empty. Tap + on anything in the Menu.").build()
            ).build()
        }
        val checkout = { screenManager.push(FulfillmentScreen(carContext, cart)) }
        val checkoutList = ItemList.Builder().addItem(
            Row.Builder()
                .setTitle("Total ${cart.total().money()}")
                .addText(coloredText("${cart.sumOf { it.qty }} items · Ready to check out", CarColor.PRIMARY))
                .setImage(carContext.icon(R.drawable.ic_cart, CarColor.PRIMARY), Row.IMAGE_TYPE_ICON)
                .setOnClickListener(checkout)
                .addAction(
                    Action.Builder()
                        .setTitle("Checkout")
                        .setFlags(Action.FLAG_PRIMARY)
                        .setBackgroundColor(CarColor.PRIMARY)
                        .setOnClickListener(checkout)
                        .build()
                )
                .build()
        ).build()

        val twoButtons = carContext.carAppApiLevel >= 8
        val items = ItemList.Builder()
        cart.take(carContext.listLimit() - 1).forEach { line ->
            val item = line.item
            val row = Row.Builder()
                .setTitle(item.name)
                .addText("${line.qty} × ${item.price.money()}")
                .addText(coloredText(line.subtotal.money(), CarColor.PRIMARY))
                .setImage(carContext.foodImage(item), Row.IMAGE_TYPE_LARGE)
                .setOnClickListener { screenManager.push(ItemScreen(carContext, item.id)) }
            if (twoButtons) {
                row.addAction(
                    Action.Builder()
                        .setIcon(carContext.icon(R.drawable.ic_remove))
                        .setOnClickListener { changeQty(item, line.qty - 1) }
                        .build()
                )
            }
            row.addAction(
                Action.Builder()
                    .setIcon(carContext.icon(R.drawable.ic_add))
                    .setOnClickListener { changeQty(item, line.qty + 1) }
                    .build()
            )
            items.addItem(row.build())
        }

        return ListTemplate.Builder()
            .addSectionedList(SectionedItemList.create(checkoutList, "Checkout"))
            .addSectionedList(SectionedItemList.create(items.build(), "Items (${cart.size})"))
            .build()
    }

    private fun changeQty(item: MenuItem, qty: Int) {
        when {
            qty > AppStore.MAX_QTY ->
                CarToast.makeText(carContext, "You can add up to ${AppStore.MAX_QTY} of ${item.name}", CarToast.LENGTH_SHORT).show()
            qty <= 0 -> {
                AppStore.setCartQty(item, 0)
                CarToast.makeText(carContext, "Removed ${item.name}", CarToast.LENGTH_SHORT).show()
            }
            else -> AppStore.setCartQty(item, qty)
        }
    }

    /** "Order #1004" / items / where it is going and its live status. */
    private fun orders(): Template {
        val orders = AppStore.state.value.orders.take(carContext.listLimit())
        val list = ItemList.Builder()
        if (orders.isEmpty()) list.setNoItemsMessage("No orders yet")
        orders.forEach { o ->
            val row = Row.Builder()
                .setTitle(o.title)
                .addText(o.summary)
                .addText(statusLine("${o.placeText} · ", o.status))
                .setBrowsable(true)
                .setOnClickListener { screenManager.push(OrderDetailScreen(carContext, o.id)) }
            o.items.firstOrNull()?.let { row.setImage(carContext.foodImage(it.item), Row.IMAGE_TYPE_LARGE) }
            list.addItem(row.build())
        }
        return ListTemplate.Builder().setSingleList(list.build()).build()
    }

    private companion object {
        const val TAB_MENU = "menu"
        const val TAB_STORES = "stores"
        const val TAB_CART = "cart"
        const val TAB_ORDERS = "orders"
    }
}
