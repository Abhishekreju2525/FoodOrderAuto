package com.example.foodorder.model

import androidx.annotation.DrawableRes
import com.example.foodorder.R

/** Image for a menu item (res/drawable-nodpi), or null to fall back to [emoji]. */
@DrawableRes
fun MenuItem.photoRes(): Int? = when (id) {
    "burger" -> R.drawable.food_burger
    "fries" -> R.drawable.food_fries
    "chicken" -> R.drawable.food_chicken
    "pizza" -> R.drawable.food_pizza
    "salad" -> R.drawable.food_salad
    "coffee" -> R.drawable.food_coffee
    "shake" -> R.drawable.food_shake
    "tacos" -> R.drawable.food_tacos
    else -> null
}

/** Attribution for the bundled food images. */
val PHOTO_CREDITS: List<String> = listOf(
    "Food illustrations: Microsoft Fluent Emoji (3D), © Microsoft Corporation, MIT License",
    "Composited onto a shared background tile and resized to 384×384",
)
