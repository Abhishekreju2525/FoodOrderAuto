package com.example.foodorder

import android.app.Application
import com.example.foodorder.notify.OrderNotifier
import com.example.foodorder.notify.OrderWatcher
import com.example.foodorder.store.AppStore
import kotlinx.coroutines.MainScope

class FoodApp : Application() {
    private val appScope = MainScope()

    override fun onCreate() {
        super.onCreate()
        AppStore.init(this) // phone UI and Android Auto share this process + store
        OrderNotifier.createChannel(this)
        OrderWatcher.start(this, appScope) // local notifications, no push service
    }
}
