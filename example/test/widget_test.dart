import 'package:clover_printer_example/demos.dart';
import 'package:clover_printer_example/main.dart';
import 'package:clover_printer_example/status_demos.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart' show AlertDialog;

void main() {
  testWidgets('opens and warns when the device is not a Clover', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
    await tester.pumpWidget(const ExampleApp());
    await tester.pumpAndSettle();
    expect(find.text('This device is not a Clover'), findsOneWidget);

    await tester.tap(find.text('Print'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Bold'));
    await tester.pumpAndSettle();
    expect(find.textContaining('notCloverDevice'), findsOneWidget);

    for (final demo in statusDemos) {
      await tester.scrollUntilVisible(
        find.text(demo.label),
        -200,
        scrollable: find.byType(Scrollable).last,
      );
      await tester.tap(find.text(demo.label));
      await tester.pumpAndSettle();
      expect(find.text('Stream closed'), findsOneWidget);
      expect(
        find.descendant(
          of: find.byType(AlertDialog),
          matching: find.textContaining('This device is not a Clover'),
        ),
        findsOneWidget,
      );
      await tester.tap(find.text('Close'));
      await tester.pumpAndSettle();
    }
    debugDefaultTargetPlatformOverride = null;
  });

  testWidgets('fits the narrow screen of a Clover Flex', (tester) async {
    tester.view.physicalSize = const Size(720, 1280);
    tester.view.devicePixelRatio = 2;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(const ExampleApp());
    await tester.pumpAndSettle();
    for (final section in demoSections) {
      await tester.scrollUntilVisible(
        find.text(section.title),
        200,
        scrollable: find.byType(Scrollable).last,
      );
    }
    expect(tester.takeException(), isNull);
  });
}
