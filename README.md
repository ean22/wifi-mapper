# WiFi Mapper

Aplicativo Android para mapeamento de intensidade de sinal Wi-Fi em posições geográficas.

**Etapa atual:** 1 — Scanner de redes Wi-Fi.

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

## Teste da Etapa 1 — Scanner de redes Wi-Fi

### Funcionalidades implementadas

- **Solicitação e gestão de permissões:** `ACCESS_FINE_LOCATION` e `NEARBY_WIFI_DEVICES` (Android 13+).
- **Scanner Wi-Fi:** varredura em tempo real com recepção via `BroadcastReceiver`.
- **Extração de largura de banda e canal:** detecção de 20 MHz, 40 MHz, 80 MHz, 160 MHz, 80+80 MHz e 320 MHz, além de identificação da banda (2.4 GHz, 5 GHz, 6 GHz).
- **Estratégia para múltiplos BSSIDs com mesmo SSID:**
  - Preservação total de todos os BSSIDs e seus atributos individuais.
  - **Modo por Rede (SSID):** agrupa todos os APs sob o mesmo SSID, calcula o melhor dBm da rede e permite expandir para visualizar cada AP individual.
  - **Modo por AP (BSSID):** lista detalhada de cada Access Point individualmente (ideal para análise de repetidores, nós mesh e APs).
- **Diagnóstico do scan:** contagem de redes únicas (SSID), total de Access Points (BSSID), horário exato do último scan e aviso de limitação/throttling do Android.
- **Tratamento de casos especiais:** detecção de SSIDs ocultos/anônimos e tratamento quando o Wi-Fi está desligado.

### Como testar

1. Abra o aplicativo em um dispositivo físico com Wi-Fi ativado.
2. Na aba **Medição**, toque em **Escanear redes**.
3. Se solicitado, conceda as permissões de localização / dispositivos próximos.
4. Aguarde a conclusão do escaneamento.
5. No card de **Diagnóstico**, confira a contagem de Redes (SSID), Access Points (BSSID) e horário do scan.
6. Alterne entre os botões **Por Rede (SSID)** e **Por AP (BSSID)**:
   - No modo **Por Rede (SSID)**: toque em uma rede com múltiplos APs para expandir e verificar cada BSSID associado com seu respectivo sinal e largura de banda.
   - No modo **Por AP (BSSID)**: confira as tags com Banda (ex: `5 GHz`), Largura (ex: `80 MHz`) e Frequência (ex: `5180 MHz`).
7. Teste também com o Wi-Fi desligado para verificar a mensagem amigável de erro.

### Resultado esperado

- As redes Wi-Fi ao alcance são listadas com seus respectivos níveis de sinal em dBm.
- A largura de banda de cada canal é exibida corretamente.
- Redes com múltiplos APs são agrupadas no modo SSID pelo melhor dBm, sem perda dos BSSIDs individuais.
- O modo BSSID exibe cada ponto de acesso individualmente.

### Próxima etapa

**Etapa 2 — Obtenção da localização GPS:** captura de latitude, longitude, precisão e horário de atualização.

