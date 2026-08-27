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
adb install -r app/build/outputs/apk/debug/app-debug.apk

ou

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

## Teste da Etapa 2 — Obtenção da localização GPS

### Funcionalidades implementadas

- **Serviço de localização nativo (`LocationProvider`):** compatível com `GPS_PROVIDER`, `NETWORK_PROVIDER` e `PASSIVE_PROVIDER` sem dependências do Google Play Services (100% offline).
- **Captura completa de parâmetros:** Latitude, Longitude, Precisão em metros (`accuracyMeters`), Altitude e Timestamp.
- **Tratamento de status:** detecção de GPS desligado e aviso caso não haja fix de satélite no momento.
- **Interface de teste:** card dedicado de GPS exibindo coordenadas com 6 casas decimais e precisão colorida (verde para <= 15m).

### Como testar

1. Toque no botão **"Obter GPS"**.
2. Verifique no card **Localização GPS (Etapa 2)** se a Latitude, Longitude e Precisão são atualizadas.

---

## Teste da Etapa 3 — Medição Completa (Wi-Fi + GPS Integrados)

### Funcionalidades implementadas

- **Medição unificada:** botão destacado **"REALIZAR MEDIÇÃO COMPLETA"** que captura as coordenadas GPS atuais e realiza a varredura Wi-Fi simultaneamente.
- **Estrutura de registro:** para cada AP detectado, gera um `WiFiMeasurement` com `ssid`, `bssid`, `dbm`, `frequencyMhz`, `channelWidth`, `latitude`, `longitude` e `timestamp`.
- **Armazenamento acumulativo em memória (`PointMeasurement`):** cada nova medição adiciona um novo ponto geográfico com número sequencial (`#1`, `#2`, etc.) sem sobrescrever os anteriores.
- **Painel de métricas da sessão em memória:**
  - Total de Pontos medidos.
  - Total de Medições Wi-Fi registradas.
  - Quantidade de Redes (SSID) / APs únicos detectados.
  - Horário da última coleta e botão para limpar a sessão em memória.
- **Abas de visualização:**
  - **Redes Wi-Fi:** visualização do último scan por SSID (melhor dBm) ou por AP/BSSID individual com detalhes de largura de banda.
  - **Pontos Coletados:** histórico de todos os pontos geográficos medidos, expansíveis para inspecionar cada rede Wi-Fi capturada naquela posição.

### Como testar

1. Toque em **"REALIZAR MEDIÇÃO COMPLETA"**.
2. Observe o registro do **Ponto #1** no painel de métricas e na aba **Pontos Coletados**.
3. Mude de posição ou realize uma nova medição e verifique que o contador sobe para **Pontos: 2**, **Pontos: 3** acumulando as medições.
4. Toque em qualquer ponto do histórico para expandir e verificar todas as redes detectadas com seus respectivos dBm, BSSID e largura de banda naquelas coordenadas.

## Teste da Etapa 4 — Persistência dos Dados (Room Database)

### Funcionalidades implementadas

- **Banco de Dados Local (`AppDatabase`):** Tabelas SQLite gerenciadas via Room para `SessionEntity`, `PointEntity` e `MeasurementEntity`.
- **Gerenciamento de Sessões:** Criação de novas sessões com nome e distância customizada, seleção de sessões existentes e exclusão com exclusão em cascata.
- **Card de Diagnóstico Persistente:** Exibe o total de pontos medidos, medições Wi-Fi e redes únicas salvas no banco de dados.

### Como testar

1. Crie uma nova sessão tocando no menu **Sessões → + Nova Sessão**.
2. Realize algumas medições manuais ou automáticas.
3. Feche completamente o aplicativo (remova dos apps recentes / finalize o processo).
4. Abra o aplicativo novamente.
5. Verifique no card de diagnóstico que os pontos e medições da sessão continuam presentes com suas coordenadas, SSIDs e dBm preservados.

---

## Teste da Etapa 5 — Exibição dos Pontos no Mapa (OSMDroid)

### Funcionalidades implementadas

- **Mapa OpenStreetMap Nativo:** Integração com OSMDroid com renderização fluida, zoom por toque e sem exigência de chave de API.
- **Marcador do Dispositivo:** Exibe a posição geográfica atual do usuário em tempo real.
- **Plotagem dos Pontos Medidos:** Pins circulares numerados (`#1`, `#2`, `#3`...) exibindo as coordenadas e precisão de cada medição.
- **Controles de Mapa:** Botão flutuante para centralizar a câmera na posição atual do dispositivo.

### Como testar

1. Abra a aba **Mapa**.
2. Verifique o mapa OpenStreetMap centralizado na sua região com o marcador azul de posição atual.
3. Conforme pontos são medidos, confirme que os marcadores numerados aparecem imediatamente sobre o mapa.
4. Toque no botão de mira (canto inferior direito) para centralizar a visualização na sua localização.

---

## Teste da Etapa 6 — Modo Manual de Medição

### Funcionalidades implementadas

- **Botão "MEDIR AGORA":** Dispara a captura imediata da posição GPS + varredura Wi-Fi em uma única operação.
- **Gravação Transacional:** Salva o ponto e todas as redes detectadas no banco de dados SQLite.
- **Feedback Visual:** Indicador de progresso e mensagem de confirmação com quantidade de redes salvas.

### Como testar

1. Na aba **Medição** ou na aba **Mapa**, toque em **MEDIR AGORA**.
2. Observe o feedback "Medindo GPS + Wi-Fi...".
3. Confirme que o novo ponto aparece na lista de pontos e é plotado no mapa imediatamente.

---

## Teste da Etapa 7 — Modo Automático Baseado em Distância

### Funcionalidades implementadas

- **Configuração de Distância:** Seletor de distância mínima entre coletas (1m, 2m, 5m, 10m, 20m).
- **Rastreamento Contínuo:** Monitora a movimentação do dispositivo via GPS e calcula a distância geodésica em tempo real (fórmula Haversine).
- **Disparo Automático:** Executa o scan Wi-Fi e grava um novo ponto assim que a distância configurada é atingida.
- **Controle de Estado:** Botões **INICIAR AUTO** (verde) e **PAUSAR AUTO** (vermelho).

### Como testar

1. Configure a distância para **5m** ou **10m**.
2. Toque em **INICIAR AUTO**.
3. Caminhe com o dispositivo: observe o indicador de distância acumulada subir.
4. Ao atingir a distância configurada, verifique o disparo automático da medição e a adição do novo ponto no mapa.

---

## Teste da Etapa 8 — Finalização da Sessão

### Funcionalidades implementadas

- **Botão "FINALIZAR":** Encerra a sessão ativa e interrompe o rastreamento automático.
- **Persistência de Término:** Registra o timestamp `finishedAt` no Room Database.
- **Modal de Resumo:** Exibe card de conclusão com o nome da sessão, total de pontos medidos, total de medições Wi-Fi e redes únicas identificadas.

### Como testar

1. Após coletar os pontos desejados, toque em **FINALIZAR**.
2. Verifique o modal de confirmação com o resumo completo da sessão.
3. Confirme que a sessão fica marcada com a tag **Finalizada** e os botões de medição são bloqueados para evitar alterações acidentais.

---

---

## Teste da Etapa 14 — Exportação das Medições em JSON

### Funcionalidades implementadas

- **Serializador JSON Estruturado (`JsonExporter`):** Gera o arquivo JSON no padrão exato com objeto `session` e array `networks` agrupado por SSID com BSSIDs, coordenadas, dBm, largura de banda, frequência e timestamps.
- **Compartilhamento Nativo:** Compartilhamento do arquivo `.json` via `Intent.ACTION_SEND` e `FileProvider` (compatível com Google Drive, WhatsApp, E-mail e gerenciadores de arquivos).
- **Prévia na Tela:** Exibição com destaque tipográfico da estrutura do JSON diretamente na aba **Exportação**.

### Como testar

1. Abra a aba **Exportação**.
2. Selecione a sessão desejada no topo.
3. Observe a prévia do JSON formatado com a sessão e as medições agrupadas por SSID.
4. Toque no botão **EXPORTAR E COMPARTILHAR JSON**.
5. Escolha o app de destino ou salve no armazenamento.
6. Abra o arquivo `.json` gerado para verificar se é válido e contém todos os dados.

---

## Teste da Etapa 9 — Seleção das Redes

### Funcionalidades implementadas

- **Listagem de SSIDs da Sessão (`NetworksScreen`):** Apresenta cada SSID com quantidade de medições, faixa de dBm (mínimo e máximo) e total de Access Points (BSSIDs).
- **Seleção Dinâmica:** Botões **Marcar Todas**, **Desmarcar** e checkboxes individuais por rede.

### Como testar

1. Abra a aba **Redes**.
2. Verifique a lista de SSIDs da sessão ativa com suas métricas.
3. Alterne checkboxes ou use os botões **Marcar Todas** / **Desmarcar** e confira a contagem de redes selecionadas no topo.

---

## Teste da Etapa 10 — Definição das Classes de dBm

### Funcionalidades implementadas

- **Limiares Customizáveis (`DbmThresholds`):**
  - Excelente: ≥ -50 dBm
  - Bom: -50 a -60 dBm
  - Regular: -60 a -70 dBm
  - Fraco: -70 a -80 dBm
  - Muito fraco: < -80 dBm
- **Modal de Ajuste:** Sliders interativos para personalizar os limiares e botão **Padrão** para restauração.

### Como testar

1. Na aba **Redes**, toque em **Classes dBm**.
2. Ajuste os sliders de limiar e toque em **Salvar**.
3. Toque novamente e selecione **Padrão** para restaurar os valores de fábrica.

---

## Teste da Etapa 11 — Geração do Mapa de Calor (Heatmap Engine)

### Funcionalidades implementadas

- **Renderização Nativa sobre OpenStreetMap (`HeatmapOverlay`):** Interpolação de calor com gradientes radiais ponderados por intensidade de sinal sobre o mapa OSMDroid.
- **Camadas Monocromáticas com Transparência:** Cada SSID possui sua própria layer de calor com transparência ajustável para visualização nítida das ruas e fundo do mapa.
- **Legenda de dBm:** Cores padronizadas por classes de intensidade de sinal.
- **Painel de Controle:** Ativar/desativar camadas individuais e ajustar a opacidade (10% a 100%).

### Como testar

1. Abra a aba **Heatmap**.
2. Observe as manchas de calor geradas para as redes com medições sobre o OpenStreetMap.
3. No painel inferior, confira a legenda de cores e ajuste a barra de **Opacidade** de uma camada: verifique que a transparência sobre o mapa atualiza imediatamente.
4. Toque no botão de mira para centralizar o mapa no centro geográfico das medições.

---

### Próximas etapas

**Etapa 12 (Controle de layers)**, **Etapa 13 (Legenda)**, **Etapas 15 e 16 (Exportação em PDF)**.




