package com.example.foodorder.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import com.example.foodorder.BuildConfig
import com.example.foodorder.notify.OrderNotifier
import com.example.foodorder.store.AppStore

/** Entry point for Android Auto. Category (POI) is declared in the manifest intent-filter. */
class FoodCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator =
        if (BuildConfig.DEBUG) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR // DHU / sideloaded testing
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }

    override fun onCreateSession(): Session = FoodSession()
}

class FoodSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        AppStore.init(carContext)
        val orderId = orderIdFrom(intent) ?: return MainScreen(carContext)
        // Opened from a notification: keep Main underneath so Back works.
        carContext.getCarService(ScreenManager::class.java).push(MainScreen(carContext))
        return OrderDetailScreen(carContext, orderId)
    }

    /** Notification tapped while the app is already open in the car. */
    override fun onNewIntent(intent: Intent) {
        val sm = carContext.getCarService(ScreenManager::class.java)
        sm.popToRoot()
        orderIdFrom(intent)?.let { sm.push(OrderDetailScreen(carContext, it)) }
    }

    /** drivebite://order/<id> from OrderNotifier. */
    private fun orderIdFrom(intent: Intent): String? = intent.data
        ?.takeIf { it.scheme == OrderNotifier.SCHEME && it.host == "order" }
        ?.lastPathSegment
}
