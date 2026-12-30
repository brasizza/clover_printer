import 'dart:async';

import 'package:clover_printer/clover_printer.dart';
import 'package:flutter/services.dart';

/// A button on the screen: the feature name and the receipt it builds.
class Demo {
  const Demo(this.label, this.build);

  final String label;
  final FutureOr<CloverReceipt> Function() build;
}

class DemoSection {
  const DemoSection(this.title, this.demos);

  final String title;
  final List<Demo> demos;
}

const _site = 'https://pub.dev';
const _webImage =
    'https://flutter.github.io/assets-for-api-docs/assets/widgets/owl.jpg';

/// 44 digits: too long for a barcode on 58 mm paper.
const _longCode = '12345678901234567890123456789012345678901234';

final demoSections = [
  DemoSection('Text', [
    Demo(
      'Normal',
      () => CloverReceipt()..text('Regular text: café, piñata, ação'),
    ),
    Demo('Bold', () => CloverReceipt()..text('Bold text', bold: true)),
    Demo(
      'Underline',
      () => CloverReceipt()..text('Underlined text', underline: true),
    ),
    Demo(
      'Inverted',
      () => CloverReceipt()..text(' Inverted text', inverted: true),
    ),
    Demo(
      'Long text',
      () => CloverReceipt()
        ..text(
          'Text wider than the paper wraps on its own.\n'
          'And \\n starts another line.',
        ),
    ),
  ]),
  DemoSection('Size', [
    Demo(
      'Small',
      () => CloverReceipt()..text('Size sm', size: CloverTextSize.sm),
    ),
    Demo(
      'Medium',
      () => CloverReceipt()..text('Size md', size: CloverTextSize.md),
    ),
    Demo(
      'Large',
      () => CloverReceipt()..text('Size lg', size: CloverTextSize.lg),
    ),
    Demo(
      'Extra large',
      () => CloverReceipt()..text('Size xl', size: CloverTextSize.xl),
    ),
  ]),
  DemoSection('Alignment', [
    Demo(
      'Left',
      () => CloverReceipt()..text('On the left', align: CloverAlign.left),
    ),
    Demo(
      'Center',
      () => CloverReceipt()..text('In the center', align: CloverAlign.center),
    ),
    Demo(
      'Right',
      () => CloverReceipt()..text('On the right', align: CloverAlign.right),
    ),
  ]),
  DemoSection('Line', [
    Demo('Solid', () => CloverReceipt()..line()),
    Demo('Dashed', () => CloverReceipt()..line(style: CloverLineStyle.dashed)),
    Demo('Double', () => CloverReceipt()..line(style: CloverLineStyle.double)),
  ]),
  DemoSection('Feed', [
    Demo(
      '1 line',
      () => CloverReceipt()
        ..text('Before')
        ..feed()
        ..text('After 1 line'),
    ),
    Demo(
      '5 lines',
      () => CloverReceipt()
        ..text('Before')
        ..feed(5)
        ..text('After 5 lines'),
    ),
  ]),
  DemoSection('Columns', [
    Demo(
      '2 columns',
      () => CloverReceipt()
        ..row([
          CloverColumn('Subtotal'),
          CloverColumn(r'$25.00', align: CloverAlign.right),
        ]),
    ),
    Demo(
      '3 columns',
      () => CloverReceipt()
        ..row([
          CloverColumn('Item', flex: 3),
          CloverColumn('Qty', align: CloverAlign.center),
          CloverColumn('Price', flex: 2, align: CloverAlign.right),
        ], bold: true)
        ..row([
          CloverColumn('Toasted cheese sandwich', flex: 3),
          CloverColumn('2', align: CloverAlign.center),
          CloverColumn('15.00', flex: 2, align: CloverAlign.right),
        ]),
    ),
  ]),
  DemoSection('QR Code', [
    Demo('Small', () => CloverReceipt()..qrCode(_site, size: 4)),
    Demo('Large', () => CloverReceipt()..qrCode(_site, size: 10)),
    Demo(
      'Left aligned',
      () => CloverReceipt()..qrCode(_site, align: CloverAlign.left),
    ),
    Demo(
      'High correction',
      () => CloverReceipt()..qrCode(_site, correction: CloverQrCorrection.h),
    ),
  ]),
  DemoSection('Barcode', [
    _barcode('CODE 128', 'ORDER-1234', CloverBarcodeType.code128),
    _barcode('CODE 39', 'CLOVER 39', CloverBarcodeType.code39),
    _barcode('CODE 93', 'CLOVER93', CloverBarcodeType.code93),
    _barcode('EAN-13', '7891234567895', CloverBarcodeType.ean13),
    _barcode('EAN-8', '96385074', CloverBarcodeType.ean8),
    _barcode('UPC-A', '036000291452', CloverBarcodeType.upcA),
    _barcode('UPC-E', '01234565', CloverBarcodeType.upcE),
    _barcode('ITF', '12345678901231', CloverBarcodeType.itf),
    _barcode('Codabar', '123456', CloverBarcodeType.codabar),
    Demo(
      'No text',
      () => CloverReceipt()
        ..barcode('ORDER-1234', textPosition: CloverBarcodeTextPosition.none),
    ),
  ]),
  DemoSection('Image', [
    Demo('From asset', () async => CloverReceipt()..image(await _logo())),
    Demo(
      'From web',
      () async => CloverReceipt()..image(await _download(_webImage)),
    ),
    Demo(
      'Width 120',
      () async => CloverReceipt()..image(await _logo(), width: 120),
    ),
    Demo(
      'No dithering',
      () async => CloverReceipt()..image(await _logo(), dither: false),
    ),
  ]),
  DemoSection('Full receipt', [
    const Demo('Sales receipt', _saleReceipt),
    Demo('Long receipt', () {
      final receipt = CloverReceipt();
      for (var i = 1; i <= 120; i++) {
        receipt.text('Line $i of 120');
      }
      return receipt;
    }),
  ]),
  DemoSection('Handled errors', [
    Demo('Empty receipt', CloverReceipt.new),
    Demo(
      'Invalid EAN-13',
      () => CloverReceipt()..barcode('123', type: CloverBarcodeType.ean13),
    ),
    Demo(
      'Invalid image',
      () => CloverReceipt()..image(Uint8List.fromList([1, 2, 3])),
    ),
    Demo('Long barcode (58 mm)', () => CloverReceipt()..barcode(_longCode)),
  ]),
];

Demo _barcode(String label, String data, CloverBarcodeType type) =>
    Demo(label, () => CloverReceipt()..barcode(data, type: type));

/// The whole receipt goes in a single job.
Future<CloverReceipt> _saleReceipt() async {
  return CloverReceipt()
    ..image(await _logo(), width: 140)
    ..text(
      'SAMPLE CAFÉ',
      align: CloverAlign.center,
      size: CloverTextSize.xl,
      bold: true,
    )
    ..text('100 Flower Street', align: CloverAlign.center)
    ..text('Tel. (555) 555-0100', align: CloverAlign.center)
    ..line(style: CloverLineStyle.double)
    ..row(_saleColumns('Item', 'Qty', 'Price'), bold: true)
    ..line(style: CloverLineStyle.dashed)
    ..row(_saleColumns('Drip coffee', '2', '6.00'))
    ..row(_saleColumns('Toasted cheese sandwich', '1', '9.50'))
    ..row(_saleColumns('Orange juice', '1', '5.00'))
    ..line()
    ..row(
      [
        CloverColumn('TOTAL'),
        CloverColumn(r'$20.50', flex: 2, align: CloverAlign.right),
      ],
      size: CloverTextSize.lg,
      bold: true,
    )
    ..row([
      CloverColumn('Credit card', flex: 2),
      CloverColumn('20.50', align: CloverAlign.right),
    ])
    ..feed()
    ..text(' ORDER 1234', size: CloverTextSize.lg, inverted: true)
    ..feed()
    ..barcode('ORDER-1234', height: 60, width: 2)
    ..qrCode(_site, size: 5)
    ..text('Thank you!', align: CloverAlign.center);
}

List<CloverColumn> _saleColumns(String item, String quantity, String price) => [
  CloverColumn(item, flex: 4),
  CloverColumn(quantity, align: CloverAlign.center),
  CloverColumn(price, flex: 2, align: CloverAlign.right),
];

Future<Uint8List> _logo() async =>
    Uint8List.sublistView(await rootBundle.load('assets/logo.png'));

Future<Uint8List> _download(String url) async =>
    Uint8List.sublistView(await NetworkAssetBundle(Uri.parse(url)).load(url));
