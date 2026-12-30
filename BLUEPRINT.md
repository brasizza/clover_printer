# Blueprint: `clover_printer`

Plugin Flutter (Android, Kotlin, Pigeon) só para a impressora dos terminais Clover.
Status: **aprovado em 30/12/2026**, com a inclusão da trava para aparelhos que não são Clover (seção 5.1). Fases 1 a 4 implementadas e testadas em emulador. Falta validar em um Clover físico.

---

## 1. Resumo das decisões

| Tema | Decisão | Motivo |
|---|---|---|
| SDK | `com.clover.sdk:clover-android-sdk:343`, versão fixa | É a última no Maven Central (18/12/2026) |
| AAR local | **Não precisa** | O Gradle baixa tudo do Maven Central |
| Ponte | Pigeon 32.0.0, com métodos `suspend` e `Stream<T>` virando `Flow` | Tipado e sem mapas de string. Substitui MethodChannel e EventChannel manuais |
| Impressão | O Kotlin desenha o cupom em bitmap e envia **um único job** | O SDK só tem impressão nativa de texto sem estilo e de imagem |
| Envio | `PrintJobsConnector.print()`, que devolve o id do job | O `PrintJob.print()` usado no stub está depreciado e não dá retorno |
| Status | Stream por job e stream da impressora | O SDK expõe fila, imprimindo, concluído e erro |
| Sensor de papel | **Não existe no SDK** | Ver seção 5 |
| Aparelho que não é Clover | Exceção tratável, **nunca crash** | O mesmo app roda em várias frentes. Ver seção 5.1 |
| QR e código de barras | ZXing `core`, via Gradle | O SDK da Clover não gera nenhum dos dois |

---

## 2. O que encontrei nos projetos

### flutter-elgin: o que manter
- Fachada simples: `Elgin.printer.printString(...)`, `printQRCode`, `printBarCode`, `printImage`, `line`, `feed`.
- Tipos próprios para alinhamento, tamanho e correção, exceção própria e um exemplo com um botão por recurso.

### flutter-elgin: o que não repetir
- Os AARs são `compileOnly`, então cada app precisa copiá-los para `app/libs`.
- `isBold` e `isUnderline` saem do Dart, mas o Java nunca os lê. O negrito não funciona.
- O `default` do `switch` não tem `break`: um método desconhecido responde duas vezes.
- Tudo roda na main thread, e o `feed(1)` do `printString` não tem `await`.

### stub-clover: impressão atual
- Só imprime imagem (`ImagePrintJob2`), recebida em base64.
- Responde `"ok"` **antes** de imprimir. Conta nula, imagem inválida e falha de envio viram só log.
- Bitmap com mais de 2048 px de altura lança exceção, que é engolida.
- Usa `latest.release`: seus apps podem passar a compilar com a 343 sem ninguém decidir isso.
- **Vale reaproveitar:** o truque do fim do cupom (130 px em branco + 1 px preto), que evita o avanço grande de papel da Clover.

---

## 3. Paridade com o exemplo da Elgin

| Elgin | Clover | Como |
|---|---|---|
| `printString` (alinhamento, negrito, sublinhado, tamanho) | Sim | Desenhado no Kotlin |
| `line` | Sim | Linha sólida, tracejada ou com caractere |
| `feed` (pular linha) | Sim | Espaço em branco no bitmap |
| `printQRCode` | Sim | ZXing |
| `printBarCode` | Sim | ZXing: CODE128, CODE39, CODE93, EAN13, EAN8, UPCA, UPCE, ITF, CODABAR |
| `printImage` | Sim | Bytes diretos, sem base64. Redimensiona e fatia a cada 2048 px |
| Texto em colunas (só via ESC/POS na Elgin) | Sim, `row` | Ex.: item / qtd / valor |
| `printTEF` | Sim, `printText` | Texto monoespaçado com quebras preservadas |
| `statusSensor` | Parcial | Status do job e da impressora, sem sensor de papel |
| `libVersion` | Sim | Versão do SDK e modelo da impressora |
| `connect` / `disconnect` | Não precisa | O serviço da Clover gerencia a conexão |
| `cut` | Não | O SDK não expõe corte; o fim do job controla o avanço |
| `printRaw` (ESC/POS) | Não | O SDK não aceita bytes crus |
| `beep` | Fora da v1 | Novo na 343, só para impressoras com buzzer |
| Gaveta | Fora da v1 | Existe no SDK (`CashDrawers`), mas não é impressora |
| `printSAT` / `printNFCE` | Não | O app monta o cupom com os blocos acima |

---

## 4. API proposta

**Diferença importante em relação à Elgin:** na Clover, cada envio é um job com avanço de papel no fim.
Mandar linha por linha desperdiçaria papel e poderia intercalar com outro app. Por isso o cupom é montado e enviado de uma vez.

```dart
final receipt = CloverReceipt()
  ..text('LOJA EXEMPLO', align: CloverAlign.center, bold: true, size: CloverTextSize.xl)
  ..line()
  ..row([
    CloverColumn('2x Café', flex: 3),
    CloverColumn('R\$ 10,00', flex: 1, align: CloverAlign.right),
  ])
  ..feed(1)
  ..qrCode('https://...', size: 6, correction: CloverQrCorrection.m)
  ..barcode('7891234567895', type: CloverBarcodeType.ean13)
  ..image(bytes);

final job = await Clover.printer.print(receipt);  // aceito na fila
job.status.listen((state) => print(state.name));   // inQueue, printing, done, error, unknown
await job.done(timeout: const Duration(seconds: 30));
```

Atalhos com os nomes da Elgin, cada um gerando um cupom de um item:

```dart
await Clover.printer.printString('Olá', bold: true);
await Clover.printer.printQRCode('https://...');
await Clover.printer.printImage(bytes);
```

Status e apoio a testes:

```dart
final status = await Clover.printer.status();           // consulta única
Clover.printer.statusStream.listen((s) => ...);          // contínuo
final png = await Clover.printer.preview(receipt);       // PNG idêntico ao impresso
```

O `preview` usa o mesmo renderizador da impressão. Dá para ajustar layout em qualquer emulador, sem gastar papel.

### Contrato Pigeon (rascunho)

```dart
sealed class ReceiptItem {}
class TextItem extends ReceiptItem { /* texto, alinhamento, tamanho, negrito, sublinhado, invertido */ }
class RowItem extends ReceiptItem { /* colunas */ }
class LineItem extends ReceiptItem { /* estilo */ }
class QrCodeItem extends ReceiptItem { /* dados, tamanho, correção, alinhamento */ }
class BarcodeItem extends ReceiptItem { /* dados, tipo, altura, posição do texto */ }
class ImageItem extends ReceiptItem { /* bytes, alinhamento, largura, dithering */ }
class FeedItem extends ReceiptItem { /* linhas ou pontos */ }

@HostApi()
abstract class CloverPrinterHostApi {
  @async PrinterStatus getStatus();
  @async List<PrinterInfo> getPrinters();
  @async String print(ReceiptData receipt, PrintOptions options); // id do job
  @async Uint8List preview(ReceiptData receipt, int? widthDots);
  @async PrintJobState getJobState(String jobId);
  Stream<PrintJobEvent> watchJob(String jobId);
  Stream<PrinterStatus> watchStatus();
}
```

As classes geradas ficam internas. O app só vê a fachada, então trocar a versão do Pigeon não quebra ninguém.

---

## 5. Status: o que dá e o que não dá

**Por job**, com `ContentObserver` e consulta periódica como garantia:

| Estado | Significado |
|---|---|
| `inQueue` | Na fila |
| `printing` | Sendo enviado para a impressora |
| `done` | Enviado sem erro |
| `error` | Falhou, **mas a Clover vai tentar de novo sozinha** |
| `unknown` | Saiu da fila ou a consulta falhou (o SDK não diferencia); vale o último estado recebido |

**Da impressora:** é um Clover? O serviço responde? Há impressora de recibo configurada? Modelo, nome, largura em pontos e se é embutida.
Inclui também a atividade dos cupons enviados pelo app: `idle`, `busy`, `attention`.

Dois cuidados que o dev precisa conhecer:

1. **Não há aviso de "sem papel" ou "tampa aberta".** Procurei nos fontes da 316 e da 343 e não encontrei. O máximo é `attention`: um job nosso está em erro ou há mais de 1 minuto na fila.
2. **Nunca reimprimir automaticamente após `error` ou timeout.** O job continua na fila e o SDK não oferece cancelamento. Reenviar pode gerar cupom duplicado.

### 5.1 Trava para aparelhos que não são Clover

O mesmo app pode rodar em Stone, Cielo, Sunmi, celular comum, iOS ou web. Nesses casos o plugin não pode travar.

| Chamada | Fora de um Clover |
|---|---|
| `Clover.printer.isSupported` | Devolve `false`. Não lança exceção |
| `Clover.printer.status()` | Devolve `notCloverDevice`. Não lança exceção |
| `statusStream` (fase 4) | Emite `notCloverDevice` e encerra. Não emite erro |
| `print()` e atalhos | Lança `CloverPrinterException` com `code == notCloverDevice` |

```dart
if (await Clover.printer.isSupported) {
  await Clover.printer.print(receipt);
}

// ou
try {
  await Clover.printer.print(receipt);
} on CloverPrinterException catch (e) {
  if (e.code == CloverErrorCode.notCloverDevice) usarOutraImpressora();
}
```

São três camadas:

1. **Dart:** em iOS, web e desktop, nem chama o lado nativo.
2. **Kotlin, antes do SDK:** só segue se o fabricante for Clover ou se o Clover Engine estiver instalado (caso do emulador). Sem isso, o SDK ficaria até 9 segundos tentando conectar.
3. **Kotlin, em volta de tudo:** qualquer falha, inclusive de permissão ou classe ausente, vira exceção tratável no Dart.

O registro do plugin não toca no SDK da Clover, então abrir o app em outro aparelho não tem custo nem risco.

### Erros (`CloverPrinterException.code`)
`notCloverDevice`, `serviceUnavailable`, `noPrinterConfigured`, `emptyReceipt`, `invalidImage`, `invalidBarcode`, `contentTooWide`, `renderFailed`, `jobRejected`, `timeout`, `unknown`.

---

## 6. Renderização no Kotlin

- **Largura** lida da impressora (`numDotsWidth`), nunca fixa. Se a leitura falhar, usa 384.

| Aparelho | Papel | Pontos |
|---|---|---|
| Flex 3, Flex 4, Mini 2, Mini 3, Compact | 58 mm | 384 |
| Station 2018, Solo, Duo, Duo 2 | 80 mm | 576 |
| Flex Pocket | sem impressora | não se aplica |
| Kiosk | não consta na tabela da Clover | medir no aparelho |

- **Texto:** `StaticLayout`, com quebra automática, acentos e fonte monoespaçada como padrão.
- **QR e barras:** escala inteira por módulo, sem suavização, para não borrar a leitura.
- **Imagem:** fundo branco no lugar da transparência, redução proporcional e dithering opcional.
- **Altura:** fatias de até 2048 px no mesmo job.
- **Fim do cupom:** `tailFeedDots` configurável, com padrão 130 (valor do stub).
- **Execução:** fora da main thread, com um envio por vez, para manter a ordem.

> **Chave de acesso de 44 dígitos (NFC-e/SAT):** em CODE128 ela ocupa 277 módulos, sem a borda branca. Em 80 mm cabe com 2 pontos por barra, e a margem do papel completa a borda. Em 58 mm só caberia com 1 ponto, com leitura ruim, então o plugin lança `contentTooWide`. Para esse caso, use QR Code.

---

## 7. Estrutura

```
package-clover/
├── pigeons/clover_printer_api.dart        # contrato, fonte da verdade
├── lib/
│   ├── clover_printer.dart                # exports públicos
│   └── src/
│       ├── clover.dart                    # Clover.printer
│       ├── printer.dart                   # print, status, preview, atalhos
│       ├── receipt.dart                   # CloverReceipt
│       ├── print_job.dart                 # id, status, done()
│       ├── enums.dart / exceptions.dart
│       └── generated/clover_printer_api.g.dart
├── android/
│   ├── build.gradle.kts
│   └── src/main/kotlin/br/com/brasizza/marcus/clover_printer/
│       ├── CloverPrinterPlugin.kt         # só registro e ciclo de vida
│       ├── CloverPrinterHostApiImpl.kt    # Pigeon -> serviços
│       ├── PrintService.kt                # PrintJobsConnector, fila de envio
│       ├── StatusService.kt               # PrinterConnector, Flows
│       ├── render/                        # ReceiptRenderer, texto, QR/barras, imagem
│       └── generated/CloverPrinterApi.g.kt
├── test/                                  # Dart, com HostApi falsa
└── example/                               # app no estilo do exemplo da Elgin
```

O plugin usa só o `applicationContext`, sem Activity. Pode conviver com o `pos_package`, e cada chamada tem a própria resposta, sem o campo `result` compartilhado descrito no `DIAGNOSTICO_CLOVER_FISERV.md`.

### Gradle

```kotlin
android {
    namespace = "br.com.brasizza.marcus.clover_printer"
    compileSdk = 36
    defaultConfig { minSdk = 24 }
    compileOptions { /* Java 17 */ }
}

dependencies {
    implementation("com.clover.sdk:clover-android-sdk:343") {
        exclude(group = "com.google.code.gson", module = "gson")
    }
    implementation("com.google.code.gson:gson:2.9.1")   // sem "strictly"
    implementation("com.google.zxing:core:3.5.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
```

O que a 343 exige: Java 17, `compileSdk` 35 ou maior e compilador Kotlin 2.1 ou maior.
`epoc-pdv`, `epoc-lola-pdv` e `totem-app` já usam `compileSdk` 36 e Kotlin 2.1.0 ou 2.2.20.

O `exclude` do gson existe porque a 343 trava o gson em 2.9.1 (`strictly`), e seus apps usam 2.10.1 e 2.12.0. As classes de impressão não usam gson.

### Manifest
- `<queries>` para `com.clover.engine` e para os providers da Clover. Prevenção para Android 13 (Flex 4 e Compact) com `targetSdk` 30 ou maior, caso do `epoc-pdv`.
- `com.clover.permission.PRINTING`: o `epoc-pdv` declara, mas não a encontrei no SDK nem na página de permissões da Clover. Testar com e sem na fase 1.

---

## 8. Como testar

| Onde | O que cobre |
|---|---|
| Testes Dart | Montagem do cupom, erros, streams e timeout, com HostApi falsa |
| Testes Kotlin (Robolectric) | Largura, quebra, fatias de 2048 px, leitura do QR e das barras gerados |
| Qualquer emulador Android | `preview` na tela do exemplo |
| Emulador com o Clover Engine (sandbox) | Impressão completa: o driver de imagem da Clover salva PNG em `/sdcard/receipts` |
| Aparelho real | Avanço de papel, contraste, fim de papel e estados do job |

O exemplo terá um botão por recurso, como o da Elgin: texto, tamanhos, alinhamento, linha, colunas, pular linha, QR, barras, imagem de asset e da web, cupom completo, `preview`, status ao vivo e histórico de jobs.

---

## 9. Fases

| Fase | Entrega | Pronto quando |
|---|---|---|
| 1. Base | Plugin, Pigeon, Gradle com SDK 343, trava, `status()` e texto simples | Compila no exemplo e com o toolchain do `epoc-pdv`; não trava em Android comum; imprime uma linha em um Clover |
| 2. Cupom | Texto com estilo, linha, colunas, avanço, imagem, `preview` | Cupom completo sai em um só job |
| 3. Códigos | QR e barras | Lidos por leitor externo a partir do papel |
| 4. Status | Streams de job e de impressora, `done()` | Teste de papel acabando documentado em aparelho real |
| 5. Entrega | Exemplo, README, CHANGELOG, testes | Exemplo roda no aparelho e no emulador |

---

## 10. Riscos em aberto

1. **Versão do Clover Engine no aparelho.** O SDK só conversa com o serviço instalado. Consultas a recursos ausentes devem virar erro tratado, nunca crash.
2. **Comportamento sem papel.** A documentação só diz que o job com erro é reenviado. Precisa de teste real.
3. **Avanço de 130 px.** Foi calibrado no stub; pode variar entre Flex, Mini e Kiosk.
4. **`ContentObserver`.** O exemplo oficial usa, mas não confirmei em aparelho brasileiro. A consulta periódica cobre a falha.
5. **`targetSdk`.** A Clover recomenda 25 ou menor e aceita maiores se bem testados. Seus apps usam 29 e 36.

---

## 11. Decisões validadas

| # | Decisão | Definição |
|---|---|---|
| 1 | Nome do pacote | `clover_printer`, livre no pub.dev (`clover` já existe) |
| 2 | Cupom em um único job, com atalhos no estilo Elgin | Sim |
| 3 | Beep e gaveta | Fora da v1 |
| 4 | `preview` em PNG | Incluir: quase não custa e facilita muito os testes |
| 5 | Aparelho para testes | **Pendente:** falta saber o modelo disponível |

---

## Fontes

- [Maven Central: clover-android-sdk](https://repo1.maven.org/maven2/com/clover/sdk/clover-android-sdk/)
- [GitHub: clover-android-sdk](https://github.com/clover/clover-android-sdk)
- [Especificações dos aparelhos](https://docs.clover.com/docs/clover-devices-tech-specs)
- [Teste com imagens de recibo](https://docs.clover.com/docs/testing-with-printer-receipt-images)
- [Emulador Android](https://docs.clover.com/docs/setting-up-an-android-emulator)
- [Versões do Android SDK](https://docs.clover.com/docs/setting-android-sdk-versions)
- [Guias para o Brasil](https://docs.clover.com/dev/docs/developer-guides-for-latam-brazil)
- [Pigeon](https://pub.dev/packages/pigeon)
