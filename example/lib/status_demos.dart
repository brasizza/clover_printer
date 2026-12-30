import 'package:clover_printer/clover_printer.dart';

/// A button in the Status section: the feature name and the lines it shows.
class StatusDemo {
  const StatusDemo(this.label, this.events);

  final String label;
  final Stream<String> Function() events;
}

final statusDemos = [
  StatusDemo('Check once', () async* {
    yield describeStatus(await Clover.printer.status());
  }),
  StatusDemo(
    'Live printer',
    () => Clover.printer.statusStream.map(describeStatus),
  ),
  StatusDemo('Live receipt', () async* {
    final job = await Clover.printer.printString('Live status test');
    yield 'Accepted into the queue: ${job.id}';
    yield* job.status.map(describeJob);
  }),
  StatusDemo('Wait for receipt', () async* {
    final job = await Clover.printer.printString('done() test');
    yield 'Waiting up to 30 seconds...';
    yield describeJob(await job.done());
  }),
];

String describeStatus(CloverPrinterStatus status) =>
    switch (status.availability) {
      CloverPrinterAvailability.ready => switch (status.activity) {
        CloverPrinterActivity.idle => 'Printer ready',
        CloverPrinterActivity.busy => 'Printing',
        CloverPrinterActivity.attention => 'Check the printer',
      },
      CloverPrinterAvailability.notCloverDevice =>
        'This device is not a Clover',
      CloverPrinterAvailability.serviceUnavailable =>
        'The Clover service did not respond',
      CloverPrinterAvailability.noPrinterConfigured => 'No printer set up',
    };

String describeJob(CloverPrintJobState state) => switch (state) {
  CloverPrintJobState.inQueue => 'In queue',
  CloverPrintJobState.printing => 'Printing',
  CloverPrintJobState.done => 'Printed',
  CloverPrintJobState.error => 'Failed, Clover will retry',
  CloverPrintJobState.unknown => 'Left the queue without a result',
};
