package com.example.foodorder.car

import android.text.SpannableString
import android.text.Spanned
import androidx.annotation.DrawableRes
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ForegroundCarColorSpan
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.foodorder.model.OrderStatus
import com.example.foodorder.model.photoRes
import com.example.foodorder.store.AppStore
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

fun CarContext.icon(@DrawableRes res: Int, tint: CarColor = CarColor.DEFAULT): CarIcon =
    CarIcon.Builder(IconCompat.createWithResource(this, res)).setTint(tint).build()

/** Untinted image (photo) from a bitmap resource. */
fun CarContext.photo(@DrawableRes res: Int): CarIcon =
    CarIcon.Builder(IconCompat.createWithResource(this, res)).build()

/** Food photo for a menu item, or the tinted restaurant icon as fallback. */
fun CarContext.foodImage(item: com.example.foodorder.model.MenuItem): CarIcon =
    item.photoRes()?.let { photo(it) } ?: icon(com.example.foodorder.R.drawable.ic_restaurant, CarColor.PRIMARY)

fun CarContext.listLimit(): Int =
    getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)

fun CarContext.gridLimit(): Int =
    getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_GRID)

/** Re-render this screen whenever the store changes (while the screen is visible). */
fun Screen.invalidateOnStoreChange() {
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            AppStore.state.drop(1).collect { invalidate() }
        }
    }
}

fun coloredText(text: String, color: CarColor): CharSequence = SpannableString(text).apply {
    setSpan(ForegroundCarColorSpan.create(color), 0, length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
}

/** "$prefix" in default color followed by the status in its color. */
fun statusLine(prefix: String, status: OrderStatus): CharSequence = SpannableString("$prefix${status.label}").apply {
    setSpan(ForegroundCarColorSpan.create(status.carColor()), prefix.length, length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
}

fun OrderStatus.carColor(): CarColor = when (this) {
    OrderStatus.PLACED -> CarColor.BLUE
    OrderStatus.PREPARING -> CarColor.YELLOW
    OrderStatus.READY -> CarColor.GREEN
    OrderStatus.DELIVERED -> CarColor.DEFAULT
    OrderStatus.CANCELLED -> CarColor.RED
}
