# clover_printer

[English](README.md) | **Português**

Impressora dos terminais Clover no Flutter. Android, Kotlin e Pigeon.

> Em desenvolvimento. Ainda não foi testado em um Clover físico. Veja o
> [BLUEPRINT.md](BLUEPRINT.md) para as próximas fases.

## Uso

Monte o cupom inteiro e envie uma vez:

```dart
import 'package:clover_printer/clover_printer.dart';

final receipt = CloverReceipt()
  ..text('CAFÉ EXEMPLO', align: CloverAlign.center, size: CloverTextSize.xl, bold: true)
  ..line()
  ..row([
    CloverColumn('2x Café', flex: 3),
    CloverColumn(r'R$ 12,00', flex: 2, align: CloverAlign.right),
  ])
  ..feed()
  ..barcode('7891234567895', type: CloverBarcodeType.ean13)
  ..qrCode('https://exemplo.com')
  ..image(logoBytes, width: 200);

try {
  final job = await Clover.printer.print(receipt);
  debugPrint('Na fila: ${job.id}');
} on CloverPrinterException catch (e) {
  debugPrint('${e.code.name}: ${e.message}');
}
```

| No cupom | Atalho em `Clover.printer` | Opções |
|---|---|---|
| `text` | `printString` | alinhamento, tamanho, negrito, sublinhado, invertido |
| `row` | `printRow` | colunas com peso e alinhamento |
| `line` | `line` | sólida, tracejada, dupla |
| `feed` | `feed` | quantidade de linhas |
| `qrCode` | `printQRCode` | tamanho, correção, alinhamento |
| `barcode` | `printBarCode` | 9 tipos, altura, largura, posição do texto |
| `image` | `printImage` | largura, alinhamento, pontilhado |

Cada atalho é um cupom separado, com avanço de papel no fim. Para várias linhas, use
`CloverReceipt`.

### Caracteres por linha

| Tamanho | 58 mm (384 pontos) | 80 mm (576 pontos) |
|---|---|---|
| `sm` | 42 | 64 |
| `md` (padrão) | 32 | 48 |
| `lg` | 21 | 32 |
| `xl` | 16 | 24 |

### Prévia

`preview` devolve um PNG com o mesmo desenho da impressão. Funciona em qualquer Android, então dá
para ajustar o cupom no emulador, sem gastar papel:

```dart
final png = await Clover.printer.preview(receipt, widthDots: 576);
```

## Status

### Do cupom

```dart
final job = await Clover.printer.print(receipt);

// Cada mudança:
job.status.listen((state) => debugPrint(state.name));

// Ou só o resultado:
final state = await job.done(timeout: const Duration(seconds: 30));
```

| Estado | Significado |
|---|---|
| `inQueue` | Na fila, esperando a impressora |
| `printing` | Sendo enviado para a impressora |
| `done` | Enviado sem erro. Encerra o stream |
| `error` | Falhou, mas a Clover vai tentar de novo sozinha |
| `unknown` | Saiu da fila ou a Clover parou de responder. Encerra o stream |

`done()` lança `CloverPrinterException` com `timeout` se demorar demais. O cupom **continua na fila**.
Para acompanhar um cupom depois de reabrir o app, guarde o `job.id` e use `Clover.printer.job(id)`.

### Da impressora

```dart
final status = await Clover.printer.status();          // uma vez
Clover.printer.statusStream.listen((status) { ... });  // cada mudança
```

`availability` diz se dá para imprimir: `ready`, `notCloverDevice`, `serviceUnavailable` ou
`noPrinterConfigured`. `activity` resume os cupons enviados pelo app desde que ele abriu:

| Atividade | Significado |
|---|---|
| `idle` | Nenhum cupom pendente |
| `busy` | Há cupom na fila ou imprimindo |
| `attention` | Há cupom com erro ou há mais de 1 minuto na fila. Confira papel, tampa e conexão |

Uma mudança de cupom aparece na hora. Uma mudança na impressora pode levar até 15 segundos. Cada
leitura de `status` ou `statusStream` abre um stream novo: guarde-o fora do `build`.

## O mesmo app em vários aparelhos

O plugin pode ficar em um app que também roda em outros terminais, em celulares, no iOS ou na web.

| Chamada | Fora de um Clover |
|---|---|
| `Clover.printer.isSupported` | `false`, sem exceção |
| `Clover.printer.status()` | `notCloverDevice`, sem exceção |
| `Clover.printer.statusStream` | Emite `notCloverDevice` e encerra, sem erro |
| `print()` e os atalhos | `CloverPrinterException` com `code == notCloverDevice` |
| `preview()` | Funciona no Android. Nas outras plataformas, lança `CloverPrinterException` |

```dart
if (await Clover.printer.isSupported) {
  await Clover.printer.print(receipt);
} else {
  // use a impressora do outro terminal
}
```

## Cuidados

- `print()` retorna quando o cupom **entra na fila**, não quando o papel sai.
- Não reenvie um cupom que já entrou na fila. O Clover tenta de novo sozinho, e o cupom sairia duplicado.
- O SDK da Clover não informa falta de papel nem tampa aberta.
- O SDK da Clover não tem corte de papel nem ESC/POS.
- Uma chave de acesso de 44 dígitos em CODE 128 não cabe em 58 mm e lança `contentTooWide`. Use QR Code.
- As mensagens de erro são em inglês. Para mostrar em português, use o `CloverPrinterException.code`.

## Requisitos do app

- Flutter 3.38 ou maior
- `minSdk` 24 e `compileSdk` 35 ou maior
- Java 17 e Kotlin 2.1 ou maior

O SDK da Clover vem pelo Gradle. Não é preciso copiar AAR nem configurar o R8.

## Exemplo

O [exemplo](example) tem um botão por função. Em um aparelho que não é Clover, ele mostra os cupons
na tela em vez de imprimir.

## Desenvolvimento

Depois de editar `pigeons/clover_printer_api.dart`:

```bash
dart run pigeon --input pigeons/clover_printer_api.dart
```

Testes Dart:

```bash
flutter test
```

Testes Kotlin, dentro de `example/android`:

```bash
./gradlew :clover_printer:testDebugUnitTest
```

Testes em um Android que não é Clover, dentro de `example`. O primeiro confere a trava e o segundo
desenha o cupom de cada botão do exemplo:

```bash
flutter test integration_test/non_clover_device_test.dart
```

```bash
flutter test integration_test/demos_test.dart
```

## Licença

[MIT](LICENSE)
