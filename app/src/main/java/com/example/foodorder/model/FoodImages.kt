package com.example.foodorder.model

import androidx.annotation.DrawableRes
import com.example.foodorder.R

/** Photo for a menu item (res/drawable-nodpi), or null to fall back to [emoji]. */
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

/** Attribution for the bundled photos (Wikimedia Commons). Each was cropped to a square and resized. */
val PHOTO_CREDITS: List<String> = listOf(
    "Cheeseburger with onions at Hatfield Heath Festival 2017.jpg by Acabashi (CC BY-SA 4.0)",
    "French fries 3.jpg by Sri2161k (CC BY-SA 4.0)",
    "Chicken sandwich.jpg by Tmannya (CC BY-SA 3.0)",
    "Margherita Originale.JPG by Mario56 (CC BY-SA 3.0)",
    "Caesar Salad - Purezza 2023-11-22.jpg by Andy Li (CC0)",
    "Iced Coffee in Glass - Sunshine Coffee - Laramie Cafe (53838344552).jpg by Tony Webster (CC BY 2.0)",
    "Chocolate milkshake.jpg by Hegde Neha (CC BY-SA 4.0)",
    "Fish tacos in Pittsburg.jpg by Douglas Muth (CC BY-SA 2.0)",
)
