# DualSense Updater para Android

Atualiza o firmware do DualSense e do DualSense Edge por cabo USB. Por Bluetooth, só lê a versão.

> **BETA:** a gravação do firmware ainda está em BETA. Ela nunca foi testada em um controle real e vem
> desligada nesta versão. Uma falha durante a gravação pode inutilizar o controle.

## A gravação está em BETA e vem desligada

O protocolo foi lido nas DLLs do app Windows e testado só contra um controle simulado. Por isso o app faz
tudo, menos gravar: a tela "Atualizar firmware" mostra o bloqueio e o botão fica desligado.

Antes de liberar:

1. Capture o tráfego USB de uma atualização feita pelo app Windows.
2. Compare a captura com `FirmwareUpdater` e `UpdateReportFormat`.
3. Separe controles de teste das quatro séries, que possam ser perdidos. O efeito de uma gravação
   interrompida é desconhecido.

Depois, gere uma versão de teste com a gravação liberada:

```powershell
.\gradlew :app:assembleDebug "-Pdualsense.flashEnabled=true"
```

## Módulos

| Módulo | Camada | Responsabilidade |
|---|---|---|
| `domain` | Domínio | Modelos, regras, casos de uso e as interfaces que as outras camadas implementam |
| `protocol` | Dados | Reports HID, CRC, gravação e códigos de erro |
| `firmware` | Dados | `info.json`, download, cache e validação do `.bin` |
| `transport-usb` | Plataforma | USB Host, permissão, conexão e reconexão |
| `transport-bt` | Plataforma | Leitura da versão por Bluetooth, quando o Android libera a função oculta, e teste da luz. Não envia firmware |
| `update-service` | Plataforma | Serviço em primeiro plano e estado da atualização |
| `app` | Apresentação | Telas, navegação, ajustes e montagem das dependências (`AppContainer`) |

As dependências apontam para `domain`, que não conhece Android, USB nem rede. `domain`, `protocol` e
`firmware` são Kotlin puro e rodam em testes sem aparelho.

## Compilar e testar

Requer JDK 17 a 21 e o Android SDK 37 em `ANDROID_HOME`.

```powershell
.\gradlew test lint assembleDebug
```

O teste dos arquivos oficiais é opcional, porque eles não ficam no projeto:

```powershell
.\gradlew :firmware:test "-Pdualsense.firmwareDir=C:\pasta\com\os\bin"
```

## Ler a versão por Bluetooth

A leitura usa `BluetoothHidHost.getReport`, uma função oculta que o Android bloqueia para apps comuns. O app
detecta o bloqueio: se ela estiver liberada, lê a versão sozinho; se não, avisa. Este passo a passo também está no app, em **Ajustes > Como liberar pelo Termux**. Funciona
no próprio celular, sem PC e sem root, a partir do Android 12. O `adb` do Termux se conecta à depuração sem
fio do aparelho e reabre o app com a função liberada só para ele.

### Só na primeira vez

1. Instale o [Termux](https://f-droid.org/packages/com.termux/). O Termius é outro app e não serve.
2. No Termux, instale o `adb`:

   ```sh
   pkg install android-tools
   ```

3. Conecte o celular ao Wi-Fi. Em **Sobre o telefone**, toque sete vezes no número da versão para mostrar as
   opções do desenvolvedor. Nelas, ative **Depuração sem fio**.
4. Toque em **Parear dispositivo com código** e deixe a janela aberta, com o Termux em tela dividida. Use a
   porta mostrada nessa janela e digite o código quando o Termux pedir:

   ```sh
   adb pair localhost:PORTA
   ```

### Sempre que quiser ler a versão

5. Conecte o `adb` com a porta da tela principal de **Depuração sem fio**, que é diferente da do pareamento:

   ```sh
   adb connect localhost:PORTA
   ```

6. Conecte o controle por Bluetooth e reabra o app liberado:

   ```sh
   adb shell am instrument --no-hidden-api-checks dev.dualsense.update/dev.dualsense.update.app.BluetoothUnlock
   ```

O app abre e lê a versão. Se não abrir sozinho, toque no ícone dele. A liberação acaba quando o app é fechado.
Ao terminar, desative a **Depuração sem fio**.

| Problema | O que fazer |
|---|---|
| `INSTRUMENTATION_FAILED` | O app instalado é anterior à versão 0.2.0. Atualize o app |
| `failed to connect` | A porta mudou. Confira a tela principal de **Depuração sem fio** |
| `WRITE_SECURE_SETTINGS` | Só aparece ao mudar o `hidden_api_policy`, que este caminho não usa |

### Testes de desenvolvimento

**Ajustes > Testes de luz e leitura** só existe na versão debug. A release não tem a opção nem o código dos testes.

- **Luz por Bluetooth:** mostra vermelho, verde e roxo pela API pública `LightsManager`, sem Termux. Precisa do cabo
  desligado: no USB o app toma o controle do Android, que deixa de oferecer a luz.
- **Versão pelo canal de dados:** aparece com o cabo ligado. Pede o report `0x20` pelo endpoint de interrupção e escuta
  por uns 2 segundos. O HID não prevê leitura por esse canal, então o esperado é chegar só o report de botões (`0x01`).

A luz vai pelo canal de dados e o firmware usa feature reports, que vão pelo de controle, então ela não diz se a
gravação funcionaria. Nos testes de 2026-12-28, o controle ignorou a cor enviada pelo canal de controle, no USB e no
Bluetooth. Não use `BluetoothHidHost.sendData`: no Android 16 ele derruba o serviço de Bluetooth.

Funções ocultas podem mudar a cada versão do Android e são um risco de recusa na Play Store. Para uma versão
pública, avalie tirar o módulo `transport-bt`.
