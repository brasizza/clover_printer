# clover_printer

**English** | [Português](README.pt-BR.md)

Flutter plugin for the receipt printer of Clover terminals. Android, Kotlin and Pigeon.

> Under development. Not yet tested on a physical Clover device.

## Usage

Build the whole receipt and send it once:

```dart
import 'package:clover_printer/clover_printer.dart';

final receipt = CloverReceipt()
  ..text('SAMPLE CAFÉ', align: CloverAlign.center, size: CloverTextSize.xl, bold: true)
  ..line()
  ..row([
    CloverColumn('2x Coffee', flex: 3),
    CloverColumn(r'$6.00', flex: 2, align: CloverAlign.right),
  ])
  ..feed()
  ..barcode('7891234567895', type: CloverBarcodeType.ean13)
  ..qrCode('https://example.com')
  ..image(logoBytes, width: 200);

try {
  final job = await Clover.printer.print(receipt);
  debugPrint('Queued: ${job.id}');
} on CloverPrinterException catch (e) {
  debugPrint('${e.code.name}: ${e.message}');
}
```

| On the receipt | Shortcut on `Clover.printer` | Options |
|---|---|---|
| `text` | `printString` | alignment, size, bold, underline, inverted |
| `row` | `printRow` | columns with flex and alignment |
| `line` | `line` | solid, dashed, double |
| `feed` | `feed` | number of lines |
| `qrCode` | `printQRCode` | size, correction, alignment |
| `barcode` | `printBarCode` | 9 types, height, width, text position |
| `image` | `printImage` | width, alignment, dithering |

Each shortcut is a separate receipt, with a paper feed at the end. For several lines, use
`CloverReceipt`.

### Characters per line

| Size | 58 mm (384 dots) | 80 mm (576 dots) |
|---|---|---|
| `sm` | 42 | 64 |
| `md` (default) | 32 | 48 |
| `lg` | 21 | 32 |
| `xl` | 16 | 24 |

### Preview

`preview` returns a PNG drawn by the same code that prints. It works on any Android device, so you
can adjust the receipt on an emulator without wasting paper:

```dart
final png = await Clover.printer.preview(receipt, widthDots: 576);
```

## Status

### Receipt

```dart
final job = await Clover.printer.print(receipt);

// Every change:
job.status.listen((state) => debugPrint(state.name));

// Or just the result:
final state = await job.done(timeout: const Duration(seconds: 30));
```

| State | Meaning |
|---|---|
| `inQueue` | Queued, waiting for the printer |
| `printing` | Being sent to the printer |
| `done` | Sent with no errors. Closes the stream |
| `error` | Failed, but Clover retries on its own |
| `unknown` | Left the queue, or Clover stopped responding. Closes the stream |

`done()` throws `CloverPrinterException` with `timeout` if it takes too long. The receipt **stays in
the queue**. To follow a receipt after the app is reopened, save `job.id` and use
`Clover.printer.job(id)`.

### Printer

```dart
final status = await Clover.printer.status();          // once
Clover.printer.statusStream.listen((status) { ... });  // every change
```

`availability` tells whether you can print: `ready`, `notCloverDevice`, `serviceUnavailable` or
`noPrinterConfigured`. `activity` sums up the receipts sent by the app since it was opened:

| Activity | Meaning |
|---|---|
| `idle` | No pending receipt |
| `busy` | A receipt is queued or printing |
| `attention` | A receipt failed or has been queued for over a minute. Check paper, cover and connection |

A receipt change shows up right away. A printer change can take up to 15 seconds. Each read of
`status` or `statusStream` opens a new stream, so keep it outside `build`.

## One app, many devices

The plugin can stay in an app that also runs on other terminals, phones, iOS or the web.

| Call | Outside a Clover |
|---|---|
| `Clover.printer.isSupported` | `false`, no exception |
| `Clover.printer.status()` | `notCloverDevice`, no exception |
| `Clover.printer.statusStream` | Emits `notCloverDevice` and closes, no error |
| `print()` and the shortcuts | `CloverPrinterException` with `code == notCloverDevice` |
| `preview()` | Works on Android. On other platforms, throws `CloverPrinterException` |

```dart
if (await Clover.printer.isSupported) {
  await Clover.printer.print(receipt);
} else {
  // use the other device's printer
}
```

## Good to know

- `print()` returns when the receipt **enters the queue**, not when the paper comes out.
- Do not resend a receipt that is already queued. Clover retries on its own, so it could print twice.
- The Clover SDK does not report an empty paper roll or an open cover.
- The Clover SDK has no paper cut or raw ESC/POS command.
- A 44-digit CODE 128 barcode does not fit 58 mm paper and throws `contentTooWide`. Use a QR Code.
- Error messages are in English. To show them in another language, map `CloverPrinterException.code`.

## App requirements

- Flutter 3.38 or later
- `minSdk` 24 and `compileSdk` 35 or later
- Java 17 and Kotlin 2.1 or later

The Clover SDK comes through Gradle. There is no AAR to copy and no R8 rule to add.

## Example

The [example](example) has one button per feature. On a device that is not a Clover, it shows the
receipts on screen instead of printing them.

## Development

After editing `pigeons/clover_printer_api.dart`:

```bash
dart run pigeon --input pigeons/clover_printer_api.dart
```

Dart tests:

```bash
flutter test
```

Kotlin tests, inside `example/android`:

```bash
./gradlew :clover_printer:testDebugUnitTest
```

Tests on an Android device that is not a Clover, inside `example`. The first one checks the behavior
outside a Clover, and the second one draws the receipt of every example button:

```bash
flutter test integration_test/non_clover_device_test.dart
```

```bash
flutter test integration_test/demos_test.dart
```

## License

[MIT](LICENSE)
