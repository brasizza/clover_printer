import 'package:pigeon/pigeon.dart';

// Contract between Dart and Kotlin. After editing, run at the plugin root:
//   dart run pigeon --input pigeons/clover_printer_api.dart
//
// The generated classes are internal. Apps only use the facade in `lib/`.
@ConfigurePigeon(
  PigeonOptions(
    dartPackageName: 'clover_printer',
    dartOut: 'lib/src/generated/clover_printer_api.g.dart',
    kotlinOut:
        'android/src/main/kotlin/br/com/brasizza/marcus/clover_printer/generated/CloverPrinterApi.g.kt',
    kotlinOptions: KotlinOptions(
      package: 'br.com.brasizza.marcus.clover_printer.generated',
      errorClassName: 'CloverPrinterError',
    ),
  ),
)
/// Whether this device can print.
enum PrinterAvailabilityMessage {
  /// There is a receipt printer ready to take receipts.
  ready,

  /// The device is not a Clover.
  notCloverDevice,

  /// It is a Clover, but the print service did not respond.
  serviceUnavailable,

  /// It is a Clover, but no receipt printer is set up.
  noPrinterConfigured,
}

/// What the receipts sent by this app say about the printer.
enum PrinterActivityMessage {
  /// No pending receipt.
  idle,

  /// A receipt is queued or printing.
  busy,

  /// A receipt failed or has been queued for too long.
  attention,
}

enum PrintJobStateMessage {
  inQueue,
  printing,
  done,

  /// Failed, but Clover retries on its own.
  error,

  /// Left the queue without reporting a result.
  unknown,
}

class PrinterInfoMessage {
  PrinterInfoMessage({
    required this.id,
    required this.name,
    required this.model,
    required this.widthDots,
    required this.isBuiltIn,
  });

  String id;
  String name;
  String model;
  int widthDots;
  bool isBuiltIn;
}

class PrinterStatusMessage {
  PrinterStatusMessage({
    required this.availability,
    required this.activity,
    this.printer,
    this.detail,
  });

  PrinterAvailabilityMessage availability;
  PrinterActivityMessage activity;
  PrinterInfoMessage? printer;

  /// Technical cause when the printer is not ready.
  String? detail;
}

enum AlignMessage { left, center, right }

enum TextSizeMessage { sm, md, lg, xl }

enum LineStyleMessage { solid, dashed, double }

enum QrCorrectionMessage { l, m, q, h }

enum BarcodeTypeMessage {
  code128,
  code39,
  code93,
  ean13,
  ean8,
  upcA,
  upcE,
  itf,
  codabar,
}

enum BarcodeTextPositionMessage { none, above, below }

sealed class ReceiptItemMessage {}

class TextItemMessage extends ReceiptItemMessage {
  TextItemMessage({
    required this.text,
    required this.align,
    required this.size,
    required this.bold,
    required this.underline,
    required this.inverted,
  });

  String text;
  AlignMessage align;
  TextSizeMessage size;
  bool bold;
  bool underline;

  /// White letters on a black background.
  bool inverted;
}

class ColumnMessage {
  ColumnMessage({required this.text, required this.flex, required this.align});

  String text;

  /// The column's share of the paper width.
  int flex;
  AlignMessage align;
}

class RowItemMessage extends ReceiptItemMessage {
  RowItemMessage({
    required this.columns,
    required this.size,
    required this.bold,
  });

  List<ColumnMessage> columns;
  TextSizeMessage size;
  bool bold;
}

class LineItemMessage extends ReceiptItemMessage {
  LineItemMessage({required this.style});

  LineStyleMessage style;
}

class FeedItemMessage extends ReceiptItemMessage {
  FeedItemMessage({required this.lines});

  int lines;
}

class QrCodeItemMessage extends ReceiptItemMessage {
  QrCodeItemMessage({
    required this.data,
    required this.moduleDots,
    required this.correction,
    required this.align,
  });

  String data;

  /// Maximum size of each module, in dots. Shrinks if it does not fit the paper.
  int moduleDots;
  QrCorrectionMessage correction;
  AlignMessage align;
}

class BarcodeItemMessage extends ReceiptItemMessage {
  BarcodeItemMessage({
    required this.data,
    required this.type,
    required this.heightDots,
    required this.moduleDots,
    required this.textPosition,
    required this.align,
  });

  String data;
  BarcodeTypeMessage type;
  int heightDots;

  /// Maximum width of the thinnest bar, in dots. Shrinks if it does not fit the paper.
  int moduleDots;
  BarcodeTextPositionMessage textPosition;
  AlignMessage align;
}

class ImageItemMessage extends ReceiptItemMessage {
  ImageItemMessage({
    required this.bytes,
    required this.align,
    required this.dither,
    this.widthDots,
  });

  /// Image file (PNG, JPEG or WebP), not base64.
  Uint8List bytes;
  AlignMessage align;

  /// Simulates shades of gray with black dots.
  bool dither;

  /// Null uses the original size, limited to the paper width.
  int? widthDots;
}

class ReceiptMessage {
  ReceiptMessage({required this.items, required this.tailFeedDots});

  List<ReceiptItemMessage> items;

  /// Blank feed at the end of the receipt, in printer dots.
  int tailFeedDots;
}

@HostApi()
abstract class CloverPrinterHostApi {
  /// Answers without touching the Clover SDK.
  bool isSupported();

  @async
  PrinterStatusMessage getStatus();

  /// Sends the receipt in a single job and returns its id.
  @async
  String print(ReceiptMessage receipt);

  /// Emits the current status and every change, until Dart cancels.
  Stream<PrinterStatusMessage> watchStatus();

  /// Emits the receipt's current state and every change. Closes on `done` or `unknown`.
  Stream<PrintJobStateMessage> watchJob(String jobId);

  /// Draws the receipt as a PNG with the same code used to print. Works on any Android.
  ///
  /// Without [widthDots], uses the printer width or 384 dots.
  @async
  Uint8List preview(ReceiptMessage receipt, int? widthDots);
}
