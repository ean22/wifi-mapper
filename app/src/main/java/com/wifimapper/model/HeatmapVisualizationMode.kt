package com.wifimapper.model

enum class HeatmapVisualizationMode(
    val title: String,
    val description: String,
) {
    HEATMAP_RADIAL(
        title = "Gradiente Radial",
        description = "Gradientes gaussianos contínuos ponderados por dBm",
    ),
    REAL_POINTS(
        title = "Pontos Reais",
        description = "Marcadores discretos com cor da classe e valor de dBm",
    ),
    HEXAGON_GRID(
        title = "Grid Hexagonal",
        description = "Malha de hexágonos regulares com média de sinal",
    ),
    TRIANGULATION_SURFACE(
        title = "Triangulação",
        description = "Superfície interpolada contínua de Delaunay",
    ),
}
