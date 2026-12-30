// Run on an Android device or emulator that is NOT a Clover:
//   flutter test integration_test/demos_test.dart
import 'dart:ui';

import 'package:clover_printer/clover_printer.dart';
import 'package:clover_printer_example/demos.dart';
import 'package:flutter/painting.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';

Future<Image> _preview(CloverReceipt receipt, int widthDots) async {
  final png = await Clover.printer.preview(receipt, widthDots: widthDots);
  return decodeImageFromList(png);
}

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  const expectedErrors = {
    'Empty receipt': CloverErrorCode.emptyReceipt,
    'Invalid EAN-13': CloverErrorCode.invalidBarcode,
    'Invalid image': CloverErrorCode.invalidImage,
    'Long barcode (58 mm)': CloverErrorCode.contentTooWide,
  };

  testWidgets('every button builds a preview or the expected error', (_) async {
    for (final section in demoSections) {
      for (final demo in section.demos) {
        final receipt = await demo.build();
        final expected = expectedErrors[demo.label];
        if (expected == null) {
          final image = await _preview(receipt, 384);
          expect(image.width, 384, reason: demo.label);
          expect(image.height, greaterThan(0), reason: demo.label);
        } else {
          await expectLater(
            _preview(receipt, 384),
            throwsA(
              isA<CloverPrinterException>().having(
                (e) => e.code,
                'code',
                expected,
              ),
            ),
            reason: demo.label,
          );
        }
      }
    }
  });

  testWidgets('the device font matches the documented columns', (_) async {
    const columns = {
      CloverTextSize.sm: (42, 64),
      CloverTextSize.md: (32, 48),
      CloverTextSize.lg: (21, 32),
      CloverTextSize.xl: (16, 24),
    };
    Future<int> height(int chars, CloverTextSize size, int width) async {
      final receipt = CloverReceipt()..text('0' * chars, size: size);
      return (await _preview(receipt, width)).height;
    }

    for (final MapEntry(key: size, value: (narrow, wide)) in columns.entries) {
      for (final (width, count) in [(384, narrow), (576, wide)]) {
        final oneLine = await height(1, size, width);
        final reason = '${size.name} at $width';
        expect(await height(count, size, width), oneLine, reason: reason);
        expect(
          await height(count + 1, size, width),
          greaterThan(oneLine),
          reason: reason,
        );
      }
    }
  });
}
