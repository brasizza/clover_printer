import 'dart:async';

import 'clover_exception.dart';

/// State of a receipt in the Clover queue.
enum CloverPrintJobState {
  /// Queued, waiting for the printer.
  inQueue,

  /// Being sent to the printer.
  printing,

  /// Sent to the printer with no errors.
  done,

  /// Failed, but Clover retries on its own. Do not send the receipt again.
  error,

  /// Left the queue, or Clover stopped responding. The last state received is what counts.
  unknown;

  /// `true` if the state no longer changes.
  bool get isFinal => this == done || this == unknown;
}

/// A receipt accepted into the Clover print queue.
///
/// Being queued does not mean it has been printed. To find out, use [status] or [done].
class CloverPrintJob {
  /// [watch] opens the stream of states. Apps only need to create this object in tests.
  const CloverPrintJob(
    this.id, {
    required Stream<CloverPrintJobState> Function() watch,
  }) : _watch = watch;

  /// Clover's identifier for the job.
  final String id;

  final Stream<CloverPrintJobState> Function() _watch;

  /// Emits the current state and every change. Closes on `done` or `unknown`.
  ///
  /// Each read of this property opens a new single-subscription stream. A failure arrives
  /// as a [CloverPrinterException].
  Stream<CloverPrintJobState> get status => _watch();

  /// Waits for the receipt to finish and returns `done` or `unknown`.
  ///
  /// Throws [CloverPrinterException] with `timeout` after [timeout]. Even then, the receipt
  /// **stays in the queue** and may print later. Sending it again may print it twice.
  Future<CloverPrintJobState> done({
    Duration timeout = const Duration(seconds: 30),
  }) async {
    CloverPrintJobState? last;
    final finished = Completer<CloverPrintJobState>();
    final subscription = status.listen(
      (state) => last = state,
      onError: finished.completeError,
      onDone: () => finished.complete(last ?? CloverPrintJobState.unknown),
      cancelOnError: true,
    );
    try {
      return await finished.future.timeout(
        timeout,
        onTimeout: () => throw CloverPrinterException(
          CloverErrorCode.timeout,
          'The receipt has not finished printing. It is still in the queue.',
          details: 'Last state: ${last?.name ?? 'none'}',
        ),
      );
    } finally {
      unawaited(subscription.cancel());
    }
  }

  @override
  String toString() => 'CloverPrintJob($id)';
}
