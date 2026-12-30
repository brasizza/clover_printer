import 'dart:typed_data';

import 'generated/clover_printer_api.g.dart';
import 'receipt_options.dart';

/// A receipt printed in one go.
///
/// ```dart
/// final receipt = CloverReceipt()
///   ..text('SAMPLE STORE', align: CloverAlign.center, bold: true)
///   ..line()
///   ..row([
///     CloverColumn('2x Coffee', flex: 3),
///     CloverColumn(r'$10.00', flex: 2, align: CloverAlign.right),
///   ])
///   ..qrCode('https://example.com');
/// ```
class CloverReceipt {
  /// [tailFeedDots] is the blank space at the end, so the paper clears the tear bar.
  CloverReceipt({this.tailFeedDots = defaultTailFeedDots}) {
    RangeError.checkValueInInterval(
      tailFeedDots,
      0,
      maxTailFeedDots,
      'tailFeedDots',
    );
  }

  static const int defaultTailFeedDots = 130;
  static const int maxTailFeedDots = 2048;

  final int tailFeedDots;
  final List<ReceiptItemMessage> _items = [];

  bool get isEmpty => _items.isEmpty;

  /// Adds text. Long lines wrap on their own and `\n` is respected.
  ///
  /// [inverted] prints white letters on a black band.
  void text(
    String text, {
    CloverAlign align = CloverAlign.left,
    CloverTextSize size = CloverTextSize.md,
    bool bold = false,
    bool underline = false,
    bool inverted = false,
  }) {
    _items.add(
      TextItemMessage(
        text: text,
        align: _align(align),
        size: _size(size),
        bold: bold,
        underline: underline,
        inverted: inverted,
      ),
    );
  }

  /// Adds side-by-side columns, such as item, quantity and price.
  void row(
    List<CloverColumn> columns, {
    CloverTextSize size = CloverTextSize.md,
    bool bold = false,
  }) {
    if (columns.isEmpty) {
      throw ArgumentError.value(columns, 'columns', 'Provide at least one');
    }
    _items.add(
      RowItemMessage(
        columns: [
          for (final column in columns)
            ColumnMessage(
              text: column.text,
              flex: column.flex,
              align: _align(column.align),
            ),
        ],
        size: _size(size),
        bold: bold,
      ),
    );
  }

  /// Adds a separator line across the paper.
  void line({CloverLineStyle style = CloverLineStyle.solid}) {
    _items.add(
      LineItemMessage(style: LineStyleMessage.values.byName(style.name)),
    );
  }

  /// Skips [lines] blank lines.
  void feed([int lines = 1]) {
    RangeError.checkValueInInterval(lines, 1, 100, 'lines');
    _items.add(FeedItemMessage(lines: lines));
  }

  /// Adds a QR Code.
  ///
  /// [size] goes from 1 to 16 and is the width of each module, in dots. If the code does
  /// not fit the paper, it shrinks until it does.
  void qrCode(
    String data, {
    int size = 6,
    CloverQrCorrection correction = CloverQrCorrection.m,
    CloverAlign align = CloverAlign.center,
  }) {
    RangeError.checkValueInInterval(size, 1, 16, 'size');
    _items.add(
      QrCodeItemMessage(
        data: data,
        moduleDots: size,
        correction: QrCorrectionMessage.values.byName(correction.name),
        align: _align(align),
      ),
    );
  }

  /// Adds a barcode.
  ///
  /// [height] is the height of the bars, in dots. [width] goes from 1 to 6 and is the width
  /// of the thinnest bar. It shrinks down to 2 if the code does not fit the paper. If it
  /// still does not fit, printing throws `contentTooWide`.
  void barcode(
    String data, {
    CloverBarcodeType type = CloverBarcodeType.code128,
    int height = 80,
    int width = 3,
    CloverBarcodeTextPosition textPosition = CloverBarcodeTextPosition.below,
    CloverAlign align = CloverAlign.center,
  }) {
    RangeError.checkValueInInterval(height, 16, 1000, 'height');
    RangeError.checkValueInInterval(width, 1, 6, 'width');
    _items.add(
      BarcodeItemMessage(
        data: data,
        type: BarcodeTypeMessage.values.byName(type.name),
        heightDots: height,
        moduleDots: width,
        textPosition: BarcodeTextPositionMessage.values.byName(
          textPosition.name,
        ),
        align: _align(align),
      ),
    );
  }

  /// Adds a PNG, JPEG or WebP image from the [bytes] of the file.
  ///
  /// [width] is the width in dots. Without it, the original size is used. Either way, the
  /// image shrinks to fit the paper. [dither] simulates shades of gray with black dots;
  /// turn it off if the image is already pure black and white.
  void image(
    Uint8List bytes, {
    int? width,
    CloverAlign align = CloverAlign.center,
    bool dither = true,
  }) {
    if (width != null) {
      RangeError.checkValueInInterval(width, 1, 4096, 'width');
    }
    _items.add(
      ImageItemMessage(
        bytes: bytes,
        align: _align(align),
        dither: dither,
        widthDots: width,
      ),
    );
  }

  // The public enums and the channel ones share the same names. A test ensures it.
  static AlignMessage _align(CloverAlign align) =>
      AlignMessage.values.byName(align.name);

  static TextSizeMessage _size(CloverTextSize size) =>
      TextSizeMessage.values.byName(size.name);
}

/// Conversion for the native channel. Internal use.
extension CloverReceiptMessage on CloverReceipt {
  ReceiptMessage toMessage() =>
      ReceiptMessage(items: List.of(_items), tailFeedDots: tailFeedDots);
}
