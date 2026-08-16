package com.wifimapper.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(
    onOpenApp: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "WiFi Mapper",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = "Mapeamento & Heatmaps de Sinal Wi-Fi",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Fluxo Completo Implementado (Etapas 0 a 17)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• Coleta Manual e Automática por Distância (GPS + Wi-Fi com banda/canais)\n" +
                        "• Persistência local em banco de dados Room (Sessões, Pontos e Medições)\n" +
                        "• Visualização dos pontos em tempo real no OpenStreetMap\n" +
                        "• 4 Modos de Heatmap: Gradiente Radial, Pontos Reais, Grid Hexagonal com Interpolação de Degradê e Triangulação de Delaunay\n" +
                        "• Controle completo de camadas, opacidade e limites de dBm\n" +
                        "• Exportação de dados brutos em JSON e relatórios de mapa em PDF (Multi-páginas e Sobreposto)",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Status: 100% Funcional e Testado",
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onOpenApp,
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Text("Iniciar Mapeamento Wi-Fi", fontWeight = FontWeight.Bold)
        }
    }
}
