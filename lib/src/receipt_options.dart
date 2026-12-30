/// Horizontal position on the paper.
enum CloverAlign { left, center, right }

/// Text size, with the characters per line on 58 mm and 80 mm paper.
enum CloverTextSize {
  /// 42 / 64 characters.
  sm,

  /// 32 / 48 characters. This is the default.
  md,

  /// 21 / 32 characters.
  lg,

  /// 16 / 24 characters.
  xl,
}

/// Style of the separator line.
enum CloverLineStyle { solid, dashed, double }

/// How much of the QR Code can be damaged and still be read.
enum CloverQrCorrection {
  /// About 7%.
  l,

  /// About 15%.
  m,

  /// About 25%.
  q,

  /// About 30%.
  h,
}

/// Barcode type.
///
/// In [ean13], [ean8], [upcA] and [upcE], the check digit is optional.
enum CloverBarcodeType {
  /// ASCII letters, digits and symbols.
  code128,

  /// Uppercase letters, digits and a few symbols.
  code39,
  code93,

  /// 12 or 13 digits.
  ean13,

  /// 7 or 8 digits.
  ean8,

  /// 11 or 12 digits.
  upcA,

  /// 7 or 8 digits.
  upcE,

  /// An even number of digits.
  itf,
  codabar,
}

/// Where to write the barcode content.
enum CloverBarcodeTextPosition { none, above, below }

/// A column of `CloverReceipt.row`.
class CloverColumn {
  /// [flex] is the column's share of the paper width, as in `Expanded`.
  CloverColumn(this.text, {this.flex = 1, this.align = CloverAlign.left}) {
    RangeError.checkValueInInterval(flex, 1, 100, 'flex');
  }

  final String text;
  final int flex;
  final CloverAlign align;
}
