package com.example.foodorder.car

import androidx.annotation.DrawableRes
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.*
import com.example.foodorder.R
import com.example.foodorder.model.Fulfillment
import com.example.foodorder.model.MenuItem
import com.example.foodorder.model.money
import com.example.foodorder.model.photoRes
import com.example.foodorder.model.total
import com.example.foodorder.store.AppStore

/**
 * Root: TabTemplate with Menu (grid), Stores, Cart (list, count in title) and Orders (list).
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
            else -> grid(s.menu, "Menu is empty")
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
        Tab.Builder().setTitle(title).setIcon(carContext.icon(icon)).setContentId(id).build()

    private fun grid(items: List<MenuItem>, empty: String): Template {
        val list = ItemList.Builder()
        if (items.isEmpty()) list.setNoItemsMessage(empty)
        val s = AppStore.state.value
        items.take(carContext.gridLimit()).forEach { item ->
            val inCart = s.cartQty(item.id)
            list.addItem(
                GridItem.Builder()
                    .setTitle(item.name)
                    .setText(if (inCart > 0) "${item.price.money()} · $inCart in cart" else item.price.money())
                    .setImage(carContext.foodImage(item), if (item.photoRes() != null) GridItem.IMAGE_TYPE_LARGE else GridItem.IMAGE_TYPE_ICON)
                    .setOnClickListener { screenManager.push(ItemScreen(carContext, item.id)) }
                    .build()
            )
        }
        return GridTemplate.Builder().setSingleList(list.build()).build()
    }

    private fun cart(): Template {
        val cart = AppStore.state.value.cart
        val list = ItemList.Builder()
        if (cart.isEmpty()) {
            list.setNoItemsMessage("Your cart is empty. Pick something from the Menu.")
        } else {
            val summary = "${cart.sumOf { it.qty }} items · ${cart.total().money()}"
            // Colored spans are only allowed in addText(), never in a Row title.
            list.addItem(
                Row.Builder()
                    .setTitle("Checkout · Delivery")
                    .addText(coloredText(summary, CarColor.PRIMARY))
                    .setImage(carContext.icon(R.drawable.ic_delivery, CarColor.PRIMARY), Row.IMAGE_TYPE_ICON)
                    .setBrowsable(true)
                    .setOnClickListener { screenManager.push(WalletScreen(carContext, cart, Fulfillment.DELIVERY)) }
                    .build()
            )
            list.addItem(
                Row.Builder()
                    .setTitle("Checkout · Store pickup")
                    .addText(coloredText("$summary · choose a store", CarColor.PRIMARY))
                    .setImage(carContext.icon(R.drawable.ic_store, CarColor.PRIMARY), Row.IMAGE_TYPE_ICON)
                    .setBrowsable(true)
                    .setOnClickListener { screenManager.push(StoresMapScreen(carContext, pickupLines = cart)) }
                    .build()
            )
            cart.take(carContext.listLimit() - 2).forEach { line ->
                list.addItem(
                    Row.Builder()
                        .setTitle("${line.qty}× ${line.item.name}")
                        .setImage(carContext.foodImage(line.item), Row.IMAGE_TYPE_LARGE)
                        .addText(line.subtotal.money())
                        .setBrowsable(true)
                        .setOnClickListener { screenManager.push(ItemScreen(carContext, line.item.id)) }
                        .build()
                )
            }
        }
        return ListTemplate.Builder().setSingleList(list.build()).build()
    }

    private fun orders(): Template {
        val orders = AppStore.state.value.orders.take(carContext.listLimit())
        val list = ItemList.Builder()
        if (orders.isEmpty()) list.setNoItemsMessage("No orders yet")
        orders.forEach { o ->
            list.addItem(
                Row.Builder()
                    .setTitle(o.summary)
                    .addText(statusLine("${o.total.money()} · ", o.status))
                    .setBrowsable(true)
                    .setOnClickListener { screenManager.push(OrderDetailScreen(carContext, o.id)) }
                    .build()
            )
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
