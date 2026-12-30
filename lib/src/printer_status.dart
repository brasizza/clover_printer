/// Whether this device can print.
enum CloverPrinterAvailability {
  /// There is a receipt printer set up.
  ///
  /// The Clover SDK does not report an empty paper roll or an open cover.
  ready,

  /// The app is not running on a Clover.
  notCloverDevice,

  /// It is a Clover, but the print service did not respond.
  serviceUnavailable,

  /// It is a Clover, but no receipt printer is set up.
  noPrinterConfigured,
}

/// What the receipts sent by this app say about the printer.
///
/// Receipts sent by other apps, or before this app was opened, do not count.
enum CloverPrinterActivity {
  /// No pending receipt.
  idle,

  /// A receipt is queued or printing.
  busy,

  /// A receipt failed or has been queued for over a minute. Check paper, cover and
  /// connection.
  attention,
}

/// Details of the receipt printer.
class CloverPrinterInfo {
  const CloverPrinterInfo({
    required this.id,
    required this.name,
    required this.model,
    required this.widthDots,
    required this.isBuiltIn,
  });

  final String id;

  /// Name given by the merchant.
  final String name;
  final String model;

  /// Print width in dots: 384 on 58 mm paper, 576 on 80 mm.
  final int widthDots;

  /// `true` if the printer is part of the terminal.
  final bool isBuiltIn;

  @override
  String toString() => '$model ($widthDots dots)';
}

/// Result of `Clover.printer.status()` and `Clover.printer.statusStream`.
class CloverPrinterStatus {
  const CloverPrinterStatus(
    this.availability, {
    this.activity = CloverPrinterActivity.idle,
    this.printer,
    this.detail,
  });

  final CloverPrinterAvailability availability;
  final CloverPrinterActivity activity;

  /// Set when [isReady] is `true`.
  final CloverPrinterInfo? printer;

  /// Technical cause when the printer is not ready, for logging.
  final String? detail;

  bool get isReady => availability == CloverPrinterAvailability.ready;

  @override
  String toString() {
    final extra = printer ?? detail;
    return 'CloverPrinterStatus(${availability.name}, ${activity.name}'
        '${extra == null ? '' : ', $extra'})';
  }
}
