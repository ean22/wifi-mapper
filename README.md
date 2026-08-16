# WiFi Mapper

Aplicativo Android para mapeamento de intensidade de sinal Wi-Fi em posições geográficas.

**Etapa atual:** 0 — Definição da arquitetura e projeto base.

## Arquitetura

Arquitetura simples em camadas, preparada para crescer etapa a etapa:

```text
UI (Compose)
  └── ViewModels (a partir da Etapa 1)
        └── Repositories (a partir da Etapa 4)
              ├── Data sources locais (Room — Etapa 4)
              ├── Wi-Fi scanner (Etapa 1)
              ├── Location provider (Etapa 2)
              └── Export services (Etapas 14–16)
```

### Telas

| Tela | Rota | Responsabilidade |
|------|------|------------------|
| Início | `home` | Boas-vindas e validação do projeto |
| Medição | `measurement` | Coleta manual/automática de medições |
| Mapa | `map` | Pontos medidos e posição atual |
| Redes | `networks` | Seleção de SSIDs para heatmaps |
| Heatmap | `heatmap` | Layers, transparência e legenda |
| Exportação | `export` | JSON e PDF |

### Entidades de domínio

```kotlin
WiFiMeasurement   // id, ssid, bssid, dbm, latitude, longitude, timestamp
MeasurementSession // id, name, startedAt, finishedAt, minDistanceMeters, mode
WiFiNetwork       // ssid, bssid, measurementCount, minDbm, maxDbm
MeasurementMode   // AUTOMATIC_DISTANCE | MANUAL_BUTTON
```

### Decisões técnicas

| Aspecto | Escolha | Motivo |
|---------|---------|--------|
| UI | Jetpack Compose + Material 3 | Menos boilerplate, telas simples |
| Navegação | Navigation Compose | Bottom bar entre as 5 áreas principais |
| Persistência | Room (Etapa 4) | Offline, estável, integração Android |
| Mapa | OSMDroid + OpenStreetMap (Etapa 5) | Gratuito, offline parcial, sem API key |
| minSdk | 26 | Wi-Fi scan moderno e APIs de localização |
| Linguagem | Kotlin | Padrão Android atual |

## Estrutura de arquivos

```text
wifi-mapper/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       └── java/com/wifimapper/
│           ├── MainActivity.kt
│           ├── model/                    # Entidades de domínio
│           │   ├── MeasurementMode.kt
│           │   ├── MeasurementSession.kt
│           │   ├── WiFiMeasurement.kt
│           │   └── WiFiNetwork.kt
│           ├── navigation/               # Rotas e NavHost
│           │   ├── AppScreen.kt
│           │   └── WiFiMapperNavHost.kt
│           └── ui/                       # Telas Compose
│               ├── components/
│               ├── export/
│               ├── heatmap/
│               ├── home/
│               ├── map/
│               ├── measurement/
│               ├── networks/
│               └── theme/
├── build.gradle.kts
├── settings.gradle.kts
└── gradle/
```

Pastas previstas para etapas futuras (ainda não criadas):

```text
data/          # Room entities, DAOs, repositórios
service/       # WiFiScanner, LocationProvider, HeatmapEngine
viewmodel/     # Lógica de cada tela
export/        # JsonExporter, PdfExporter
```

## Como executar

### Pré-requisitos

- Android Studio Ladybug (2024.2+) ou mais recente
- JDK 17+
- Android SDK 35
- Dispositivo físico ou emulador Android 8.0+ (API 26+)

### Passos

1. Abra o Android Studio.
2. **File → Open** e selecione a pasta `wifi mapper cursor`.
3. Aguarde o Gradle sincronizar (primeira vez pode demorar).
4. Conecte um dispositivo ou inicie um emulador.
5. Clique em **Run** (▶) ou use `./gradlew installDebug`.

### Linha de comando

```bash
cd "/home/eduardo-alves-nunes/Documents/wifi mapper cursor"
./gradlew assembleDebug
./gradlew installDebug   # requer dispositivo conectado
```

## Teste da Etapa 0

### Funcionalidade implementada

- Projeto Android configurado com Gradle, Compose e Navigation.
- Entidades de domínio definidas (`WiFiMeasurement`, `MeasurementSession`, `WiFiNetwork`).
- Navegação entre as 5 áreas principais com placeholders.
- Tela inicial confirmando que o app está funcionando.

### Como testar

1. Abra o aplicativo no dispositivo/emulador.
2. Verifique a tela inicial com título **WiFi Mapper** e card **Etapa 0 concluída**.
3. Toque em **Explorar estrutura do app**.
4. Navegue pelas abas inferiores: Medição, Mapa, Redes, Heatmap, Exportação.
5. Confirme que cada tela exibe seu placeholder com a etapa prevista.

### Resultado esperado

- App abre sem crash.
- Tela inicial mostra status "funcionando".
- Bottom navigation alterna entre as 5 telas placeholder.
- Nenhuma funcionalidade de Wi-Fi, GPS ou mapa está ativa ainda.

### Possíveis problemas

- **Gradle sync falha:** verifique JDK 17+ e conexão com internet na primeira sincronização.
- **SDK não encontrado:** configure `local.properties` com `sdk.dir=/caminho/para/Android/Sdk`.
- **Emulador lento:** prefira dispositivo físico para testes futuros de GPS/Wi-Fi.

## Próxima etapa

**Etapa 1 — Scanner de redes Wi-Fi:** permissões, scan e lista de redes com SSID, BSSID e dBm.
