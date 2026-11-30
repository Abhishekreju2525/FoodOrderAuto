package com.example.foodorder.car

import android.content.Intent
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.*
import com.example.foodorder.model.*

/** Row text starting with a host-formatted distance, e.g. "1.2 km · 80 Feet Rd". */
fun distanceText(store: Store): CharSequence = SpannableString("  · ${store.address}").apply {
    setSpan(
        DistanceSpan.create(Distance.create(store.distanceKm, Distance.UNIT_KILOMETERS)),
        0, 1, Spanned.SPAN_INCLUSIVE_INCLUSIVE,
    )
}

private fun Store.place(label: String): Place =
    Place.Builder(CarLocation.create(lat, lng))
        .setMarker(PlaceMarker.Builder().setLabel(label).setColor(CarColor.PRIMARY).build())
        .build()

/**
 * Nearby stores on a map (POI PlaceListMapTemplate).
 * - Browse mode ([pickupLines] == null): tapping a store opens its details.
 * - Pickup mode: tapping a store selects it and continues checkout to the summary.
 *   Main(Cart) -> Fulfillment -> this -> Summary -> Result = 5 templates (the limit).
 */
class StoresMapScreen(
    carContext: CarContext,
    private val pickupLines: List<OrderLine>? = null,
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val limit = carContext.getCarService(ConstraintManager::class.java)
            .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_PLACE_LIST)
        val list = ItemList.Builder()
        SAMPLE_STORES.take(limit).forEachIndexed { i, store ->
            list.addItem(
                Row.Builder()
                    .setTitle(store.name)
                    .addText(distanceText(store))
                    .addText(store.hours)
                    .setMetadata(Metadata.Builder().setPlace(store.place("${i + 1}")).build())
                    .setBrowsable(true)
                    .setOnClickListener {
                        if (pickupLines != null) {
                            screenManager.push(
                                SummaryScreen(carContext, pickupLines, Fulfillment.STORESIDE_PICKUP, store.id),
                            )
                        } else {
                            screenManager.push(StoreDetailScreen(carContext, store.id))
                        }
                    }
                    .build()
            )
        }
        val you = Place.Builder(CarLocation.create(SAMPLE_USER_LAT, SAMPLE_USER_LNG))
            .setMarker(PlaceMarker.Builder().setColor(CarColor.BLUE).build())
            .build()

        return PlaceListMapTemplate.Builder()
            .setTitle(if (pickupLines != null) "Choose pickup store" else "Nearby stores")
            .setHeaderAction(Action.BACK)
            .setAnchor(you)
            .setItemList(list.build())
            .build()
    }
}

/** Store details with Navigate and Call. */
class StoreDetailScreen(carContext: CarContext, private val storeId: String) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val s = storeById(storeId)
            ?: return MessageTemplate.Builder("Store not found").setHeaderAction(Action.BACK).build()

        val pane = Pane.Builder()
            .addRow(Row.Builder().setTitle(s.address).addText("${s.distanceKm.km()} away").build())
            .addRow(Row.Builder().setTitle("Hours").addText(s.hours).build())
            .addRow(Row.Builder().setTitle("Storeside pickup").addText("Choose it at checkout from the Cart tab").build())
            .addAction(
                Action.Builder().setTitle("Navigate").setFlags(Action.FLAG_PRIMARY).setOnClickListener {
                    carContext.startCarApp(Intent(CarContext.ACTION_NAVIGATE, Uri.parse("geo:${s.lat},${s.lng}")))
                }.build()
            )
            .addAction(
                Action.Builder().setTitle("Call").setOnClickListener {
                    carContext.startCarApp(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${s.phone}")))
                }.build()
            )
            .build()

        return PaneTemplate.Builder(pane).setTitle(s.name).setHeaderAction(Action.BACK).build()
    }
}
