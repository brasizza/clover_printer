import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import 'clover_exception.dart';
import 'generated/clover_printer_api.g.dart';
import 'print_job.dart';
import 'printer_status.dart';
import 'receipt.dart';
import 'receipt_options.dart';

/// Clover receipt printer. Use it through `Clover.printer`.
///
/// It is safe in an app that also runs on other devices. Outside a Clover, [isSupported]
/// returns `false`, [status] and [statusStream] return `notCloverDevice`, and the print
/// methods throw [CloverPrinterException]. None of them crashes the app.
class CloverPrinter {
  CloverPrinter() : _api = CloverPrinterHostApi();

  /// Lets tests replace the native channel.
  @visibleForTesting
  CloverPrinter.withApi(this._api);

  final CloverPrinterHostApi _api;

  // The device does not change at runtime. Only native answers are cached.
  bool? _supported;

  /// `true` if the app is running on a Clover. Never throws.
  Future<bool> get isSupported async {
    // On iOS, web and desktop there is no native side to ask.
    if (!_isAndroid) return false;
    try {
      return _supported ??= await _api.isSupported();
    } on PlatformException {
      return false;
    } on MissingPluginException {
      return false;
    }
  }

  /// Checks the printer. Never throws: a failure comes in the status itself.
  Future<CloverPrinterStatus> status() async {
    if (!await isSupported) {
      return const CloverPrinterStatus(
        CloverPrinterAvailability.notCloverDevice,
      );
    }
    try {
      return _statusFrom(await _api.getStatus());
    } on PlatformException catch (e) {
      return _unavailable(e);
    }
  }

  /// Emits the current status and every change. Never emits an error: a failure comes in the
  /// status itself.
  ///
  /// Outside a Clover, emits `notCloverDevice` and closes. Each read of this property opens
  /// a new single-subscription stream. Polling only runs while someone is listening.
  Stream<CloverPrinterStatus> get statusStream async* {
    if (!await isSupported) {
      yield const CloverPrinterStatus(
        CloverPrinterAvailability.notCloverDevice,
      );
      return;
    }
    // `yield*` forwards a cancel right away. An `await for` would only stop at the next event.
    yield* _api
        .watchStatus()
        .map(_statusFrom)
        .transform(
          StreamTransformer.fromHandlers(
            handleError: (error, stackTrace, sink) {
              sink.add(_unavailable(error));
            },
          ),
        );
  }

  /// Follows a receipt that was already sent, by its [CloverPrintJob.id].
  ///
  /// Useful if the app saved the id and was reopened. Clover removes old receipts from the
  /// queue, and in that case the state is `unknown`.
  CloverPrintJob job(String id) =>
      CloverPrintJob(id, watch: () => _watchJob(id));

  /// Sends the receipt and returns the job as soon as Clover accepts it into the queue.
  ///
  /// Throws [CloverPrinterException] on any failure.
  Future<CloverPrintJob> print(CloverReceipt receipt) async {
    if (!await isSupported) throw _notCloverDevice;
    _checkNotEmpty(receipt);
    return job(await _translatingErrors(() => _api.print(receipt.toMessage())));
  }

  /// Draws the receipt as a PNG, just like the printed one, without the final feed.
  ///
  /// Works on any Android device, even if it is not a Clover. Without [widthDots], uses the
  /// printer width or 384 dots (58 mm). For 80 mm, use 576.
  ///
  /// Throws [CloverPrinterException] on any failure.
  Future<Uint8List> preview(CloverReceipt receipt, {int? widthDots}) async {
    if (widthDots != null) {
      RangeError.checkValueInInterval(widthDots, 64, 2048, 'widthDots');
    }
    if (!_isAndroid) {
      throw const CloverPrinterException(
        CloverErrorCode.notCloverDevice,
        'The preview only works on Android.',
      );
    }
    _checkNotEmpty(receipt);
    return _translatingErrors(
      () => _api.preview(receipt.toMessage(), widthDots),
    );
  }

  // Shortcuts. Each call is a separate receipt, with a paper feed at the end. They are
  // `async` so that an invalid argument also arrives through the Future.

  /// Prints a receipt with just [text]. See [CloverReceipt.text].
  Future<CloverPrintJob> printString(
    String text, {
    CloverAlign align = CloverAlign.left,
    CloverTextSize size = CloverTextSize.md,
    bool bold = false,
    bool underline = false,
    bool inverted = false,
  }) async => print(
    CloverReceipt()..text(
      text,
      align: align,
      size: size,
      bold: bold,
      underline: underline,
      inverted: inverted,
    ),
  );

  /// Prints a receipt with just columns. See [CloverReceipt.row].
  Future<CloverPrintJob> printRow(
    List<CloverColumn> columns, {
    CloverTextSize size = CloverTextSize.md,
    bool bold = false,
  }) async => print(CloverReceipt()..row(columns, size: size, bold: bold));

  /// Prints a separator line. See [CloverReceipt.line].
  Future<CloverPrintJob> line({
    CloverLineStyle style = CloverLineStyle.solid,
  }) async => print(CloverReceipt()..line(style: style));

  /// Feeds [lines] blank lines. See [CloverReceipt.feed].
  Future<CloverPrintJob> feed([int lines = 1]) async =>
      print(CloverReceipt()..feed(lines));

  /// Prints a receipt with just a QR Code. See [CloverReceipt.qrCode].
  Future<CloverPrintJob> printQRCode(
    String data, {
    int size = 6,
    CloverQrCorrection correction = CloverQrCorrection.m,
    CloverAlign align = CloverAlign.center,
  }) async => print(
    CloverReceipt()
      ..qrCode(data, size: size, correction: correction, align: align),
  );

  /// Prints a receipt with just a barcode. See [CloverReceipt.barcode].
  Future<CloverPrintJob> printBarCode(
    String data, {
    CloverBarcodeType type = CloverBarcodeType.code128,
    int height = 80,
    int width = 3,
    CloverBarcodeTextPosition textPosition = CloverBarcodeTextPosition.below,
    CloverAlign align = CloverAlign.center,
  }) async => print(
    CloverReceipt()..barcode(
      data,
      type: type,
      height: height,
      width: width,
      textPosition: textPosition,
      align: align,
    ),
  );

  /// Prints a receipt with just an image. See [CloverReceipt.image].
  Future<CloverPrintJob> printImage(
    Uint8List bytes, {
    int? width,
    CloverAlign align = CloverAlign.center,
    bool dither = true,
  }) async => print(
    CloverReceipt()..image(bytes, width: width, align: align, dither: dither),
  );

  Stream<CloverPrintJobState> _watchJob(String id) async* {
    if (!await isSupported) throw _notCloverDevice;
    yield* _api
        .watchJob(id)
        .map((state) => CloverPrintJobState.values.byName(state.name))
        .handleError(
          (Object error, StackTrace stackTrace) => Error.throwWithStackTrace(
            CloverPrinterException.fromPlatform(error as PlatformException),
            stackTrace,
          ),
          test: (error) => error is PlatformException,
        );
  }

  static const _notCloverDevice = CloverPrinterException(
    CloverErrorCode.notCloverDevice,
    'This device is not a Clover.',
  );

  static bool get _isAndroid =>
      !kIsWeb && defaultTargetPlatform == TargetPlatform.android;

  static void _checkNotEmpty(CloverReceipt receipt) {
    if (receipt.isEmpty) {
      throw const CloverPrinterException(
        CloverErrorCode.emptyReceipt,
        'The receipt is empty.',
      );
    }
  }

  static Future<T> _translatingErrors<T>(Future<T> Function() call) async {
    try {
      return await call();
    } on PlatformException catch (e, stackTrace) {
      Error.throwWithStackTrace(
        CloverPrinterException.fromPlatform(e),
        stackTrace,
      );
    }
  }

  static CloverPrinterStatus _unavailable(Object error) => CloverPrinterStatus(
    CloverPrinterAvailability.serviceUnavailable,
    detail: error is PlatformException
        ? CloverPrinterException.fromPlatform(error).toString()
        : error.toString(),
  );

  static CloverPrinterStatus _statusFrom(PrinterStatusMessage message) {
    final printer = message.printer;
    return CloverPrinterStatus(
      switch (message.availability) {
        PrinterAvailabilityMessage.ready => CloverPrinterAvailability.ready,
        PrinterAvailabilityMessage.notCloverDevice =>
          CloverPrinterAvailability.notCloverDevice,
        PrinterAvailabilityMessage.serviceUnavailable =>
          CloverPrinterAvailability.serviceUnavailable,
        PrinterAvailabilityMessage.noPrinterConfigured =>
          CloverPrinterAvailability.noPrinterConfigured,
      },
      activity: CloverPrinterActivity.values.byName(message.activity.name),
      printer: printer == null
          ? null
          : CloverPrinterInfo(
              id: printer.id,
              name: printer.name,
              model: printer.model,
              widthDots: printer.widthDots,
              isBuiltIn: printer.isBuiltIn,
            ),
      detail: message.detail,
    );
  }
}
