package com.example.domain

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.model.TransactionType
import com.example.ui.theme.Amber300
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Cyan300
import com.example.ui.theme.CyanSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.Fuchsia300
import com.example.ui.theme.FuchsiaSurface
import com.example.ui.theme.Indigo300
import com.example.ui.theme.IndigoSurface
import com.example.ui.theme.Orange300
import com.example.ui.theme.OrangeSurface
import com.example.ui.theme.Pink300
import com.example.ui.theme.PinkSurface
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky300
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Teal300
import com.example.ui.theme.TealSurface
import com.example.ui.theme.Violet300
import com.example.ui.theme.VioletSurface
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc800

object Categories {
    val EXPENSE_CATEGORIES = listOf(
        "Essentials",
        "Food & Drink",
        "Shopping",
        "Subscription",
        "Transportation",
        "Entertainment",
        "Debt",
        "Other"
    )

    val ALL_CATEGORIES = EXPENSE_CATEGORIES + listOf("Income")

    data class CategoryStyle(
        val icon: ImageVector,
        val tint: Color,
        val background: Color
    )

    fun styleFor(category: String, type: TransactionType = TransactionType.EXPENSE): CategoryStyle {
        if (type == TransactionType.TRANSFER) {
            return CategoryStyle(Icons.Outlined.SwapHoriz, Zinc300, Zinc800)
        }
        if (type == TransactionType.INCOME || category == "Income") {
            return CategoryStyle(Icons.Outlined.AttachMoney, Emerald400, EmeraldSurface)
        }
        return when (category) {
            "Essentials" -> CategoryStyle(Icons.Outlined.Home, Sky300, SkySurface)
            "Food & Drink" -> CategoryStyle(Icons.Outlined.Restaurant, Amber300, AmberSurface)
            "Shopping" -> CategoryStyle(Icons.Outlined.ShoppingBag, Pink300, PinkSurface)
            "Subscription" -> CategoryStyle(Icons.Outlined.Repeat, Violet300, VioletSurface)
            "Transportation" -> CategoryStyle(Icons.Outlined.DirectionsCar, Cyan300, CyanSurface)
            "Entertainment" -> CategoryStyle(Icons.Outlined.Movie, Fuchsia300, FuchsiaSurface)
            "Debt", "Credit Card Payment" -> CategoryStyle(Icons.Outlined.AccountBalance, Rose400, RoseSurface)
            "Interest" -> CategoryStyle(Icons.Outlined.Percent, Orange300, OrangeSurface)
            "Adjustment" -> CategoryStyle(Icons.Outlined.Tune, Indigo300, IndigoSurface)
            "Savings Transfer" -> CategoryStyle(Icons.Outlined.Savings, Teal300, TealSurface)
            "Refund" -> CategoryStyle(Icons.AutoMirrored.Outlined.Undo, Emerald400, EmeraldSurface)
            else -> CategoryStyle(Icons.Outlined.LocalOffer, Zinc300, Zinc800)
        }
    }
}
