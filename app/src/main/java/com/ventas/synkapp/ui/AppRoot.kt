package com.ventas.synkapp.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ventas.synkapp.ui.history.HistoryScreen
import com.ventas.synkapp.ui.inventory.InventoryScreen
import com.ventas.synkapp.ui.product.ProductFormScreen
import com.ventas.synkapp.ui.sell.SellScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("inventory", "Inventario", Icons.AutoMirrored.Filled.List),
    Tab("sell", "Vender", Icons.Default.ShoppingCart),
    Tab("history", "Ventas", Icons.Default.DateRange)
)

@Composable
fun AppRoot() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    Scaffold(
        bottomBar = {
            if (tabs.any { it.route == route }) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo("inventory") { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = "inventory",
            modifier = Modifier
                .padding(inner)
                .consumeWindowInsets(inner)
        ) {
            composable("inventory") {
                InventoryScreen(
                    onAdd = { nav.navigate("product/0") },
                    onEdit = { id -> nav.navigate("product/$id") }
                )
            }
            composable("sell") { SellScreen() }
            composable("history") { HistoryScreen() }
            composable(
                route = "product/{id}",
                arguments = listOf(navArgument("id") { type = NavType.LongType })
            ) { entry ->
                ProductFormScreen(
                    productId = entry.arguments?.getLong("id") ?: 0L,
                    onDone = { nav.popBackStack() }
                )
            }
        }
    }
}
