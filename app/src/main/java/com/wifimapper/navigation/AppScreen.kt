package com.wifimapper.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.ui.graphics.vector.ImageVector

sealed class AppScreen(
    val route: String,
    val title: String,
    val icon: ImageVector,
) {
    data object Home : AppScreen("home", "Início", Icons.Default.Home)

    data object Measurement : AppScreen("measurement", "Medição", Icons.Default.NetworkCheck)

    data object Map : AppScreen("map", "Mapa", Icons.Default.Map)

    data object Networks : AppScreen("networks", "Redes", Icons.Default.NetworkCheck)

    data object Heatmap : AppScreen("heatmap", "Heatmap", Icons.Default.Whatshot)

    data object Export : AppScreen("export", "Exportação", Icons.Default.Download)

    companion object {
        val bottomBarItems = listOf(Measurement, Map, Networks, Heatmap, Export)
    }
}
