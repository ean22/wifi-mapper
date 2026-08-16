package com.wifimapper.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.wifimapper.ui.export.ExportScreen
import com.wifimapper.ui.heatmap.HeatmapScreen
import com.wifimapper.ui.home.HomeScreen
import com.wifimapper.ui.map.MapScreen
import com.wifimapper.ui.measurement.MeasurementScreen
import com.wifimapper.ui.networks.NetworksScreen

import androidx.lifecycle.viewmodel.compose.viewModel
import com.wifimapper.ui.measurement.MeasurementViewModel

@Composable
fun WiFiMapperNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute != AppScreen.Home.route
    val sharedMeasurementViewModel: MeasurementViewModel = viewModel()

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    AppScreen.bottomBarItems.forEach { screen ->
                        NavigationBarItem(
                            selected = currentRoute == screen.route,
                            onClick = {
                                navController.navigate(screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(screen.icon, contentDescription = screen.title) },
                            label = { Text(screen.title) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppScreen.Home.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(AppScreen.Home.route) {
                HomeScreen(
                    onOpenApp = {
                        navController.navigate(AppScreen.Measurement.route) {
                            popUpTo(AppScreen.Home.route) { inclusive = false }
                        }
                    },
                )
            }
            composable(AppScreen.Measurement.route) { MeasurementScreen(viewModel = sharedMeasurementViewModel) }
            composable(AppScreen.Map.route) { MapScreen(viewModel = sharedMeasurementViewModel) }
            composable(AppScreen.Networks.route) { NetworksScreen() }
            composable(AppScreen.Heatmap.route) { HeatmapScreen() }
            composable(AppScreen.Export.route) { ExportScreen() }
        }
    }
}
