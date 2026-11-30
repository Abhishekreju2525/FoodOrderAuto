package com.example.foodorder.notify

import android.content.Context
import com.example.foodorder.model.OrderStatus
import com.example.foodorder.store.AppStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Watches the shared store and notifies on new orders and status changes, whichever surface caused
 * them (car, phone, Gemini, test controls). With demo mode on, each new order advances
 * Placed -> Preparing -> Ready -> Delivered every [STEP_MS], standing in for a real backend.
 */
object OrderWatcher {
    private const val STEP_MS = 8_000L
    private val demoJobs = HashMap<String, Job>()

    fun start(ctx: Context, scope: CoroutineScope) = scope.launch {
        var prev: Map<String, OrderStatus>? = null
        AppStore.state.collect { s ->
            val before = prev
            prev = s.orders.associate { it.id to it.status }
            if (before == null) return@collect // first emission: just remember
            val added = s.orders.filter { it.id !in before }
            if (added.size == 1) { // more than one at once = "Reset mock data", don't spam
                val o = added.single()
                OrderNotifier.orderUpdate(ctx, o)
                if (s.demoAutoProgress) demoJobs[o.id] = scope.launch { autoProgress(o.id) }
            }
            s.orders.filter { before[it.id] != null && before[it.id] != it.status }
                .forEach { OrderNotifier.orderUpdate(ctx, it) }
        }
    }

    private suspend fun autoProgress(orderId: String) {
        for (next in listOf(OrderStatus.PREPARING, OrderStatus.READY, OrderStatus.DELIVERED)) {
            delay(STEP_MS)
            val cur = AppStore.state.value.orders.firstOrNull { it.id == orderId } ?: return
            if (cur.status == OrderStatus.CANCELLED || cur.status.ordinal >= next.ordinal) continue
            AppStore.setOrderStatus(orderId, next)
        }
        demoJobs.remove(orderId)
    }
}
