// Run on an Android device or emulator that is NOT a Clover:
//   flutter test integration_test/non_clover_device_test.dart
import 'package:clover_printer/clover_printer.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  // The Clover SDK would block for up to 9 s. The guard must answer right away.
  const fast = Duration(seconds: 1);

  testWidgets('isSupported returns false', (_) async {
    expect(await Clover.printer.isSupported.timeout(fast), isFalse);
  });

  testWidgets('status returns notCloverDevice', (_) async {
    final status = await Clover.printer.status().timeout(fast);
    expect(status.availability, CloverPrinterAvailability.notCloverDevice);
  });

  testWidgets('statusStream warns and closes', (_) async {
    final all = await Clover.printer.statusStream.toList().timeout(fast);
    expect(all.single.availability, CloverPrinterAvailability.notCloverDevice);
  });

  testWidgets('print always throws a catchable exception', (_) async {
    for (var i = 0; i < 3; i++) {
      await expectLater(
        Clover.printer.printString('test').timeout(fast),
        throwsA(
          isA<CloverPrinterException>().having(
            (e) => e.code,
            'code',
            CloverErrorCode.notCloverDevice,
          ),
        ),
      );
    }
  });
}
