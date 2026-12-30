import 'package:flutter/services.dart';

/// Why printing failed.
enum CloverErrorCode {
  /// The app is not running on a Clover.
  notCloverDevice,

  /// The Clover print service did not respond.
  serviceUnavailable,

  /// No receipt printer is set up on the terminal.
  noPrinterConfigured,

  /// The receipt has no items.
  emptyReceipt,

  /// The bytes are not an image that Android can read.
  invalidImage,

  /// The content is not valid for the chosen barcode or QR Code.
  invalidBarcode,

  /// The barcode or the columns do not fit the paper width.
  contentTooWide,

  /// The receipt could not be drawn.
  renderFailed,

  /// Clover did not accept the receipt into the queue.
  jobRejected,

  /// The receipt did not finish in time. It is still in the Clover queue.
  timeout,

  /// Unexpected failure. See [CloverPrinterException.details].
  unknown,
}

/// The only exception thrown by the plugin.
///
/// It is an [Exception], so a regular `try/catch` handles it and the app keeps running.
class CloverPrinterException implements Exception {
  const CloverPrinterException(this.code, this.message, {this.details});

  /// Converts an error from the native side. Internal use.
  factory CloverPrinterException.fromPlatform(PlatformException error) {
    return CloverPrinterException(
      CloverErrorCode.values.asNameMap()[error.code] ?? CloverErrorCode.unknown,
      error.message ?? 'Unexpected printer failure.',
      details: error.details?.toString(),
    );
  }

  final CloverErrorCode code;

  /// Short description in English. To show it in another language, map [code].
  final String message;

  /// Technical cause, for logging.
  final String? details;

  @override
  String toString() {
    final cause = details == null ? '' : ' ($details)';
    return 'CloverPrinterException(${code.name}): $message$cause';
  }
}
