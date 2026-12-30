import 'dart:async';

import 'package:clover_printer/clover_printer.dart';
import 'package:clover_printer/src/generated/clover_printer_api.g.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

class FakeHostApi extends CloverPrinterHostApi {
  Object supported = true;
  Object status = PrinterStatusMessage(
    availability: PrinterAvailabilityMessage.ready,
    activity: PrinterActivityMessage.busy,
    printer: PrinterInfoMessage(
      id: 'p1',
      name: 'Balcão',
      model: 'Clover Flex',
      widthDots: 384,
      isBuiltIn: true,
    ),
  );
  Object jobId = 'job-1';
  final calls = <String>[];
  ReceiptMessage? lastReceipt;
  Object png = Uint8List.fromList([1, 2, 3]);
  int? lastWidthDots;

  T _answer<T>(String call, Object value) {
    calls.add(call);
    if (value is T) return value as T;
    throw value;
  }

  @override
  Future<bool> isSupported() async => _answer('isSupported', supported);

  @override
  Future<PrinterStatusMessage> getStatus() async =>
      _answer('getStatus', status);

  @override
  Future<String> print(ReceiptMessage receipt) async {
    lastReceipt = receipt;
    return _answer('print', jobId);
  }

  Stream<PrinterStatusMessage> statuses = const Stream.empty();
  Stream<PrintJobStateMessage> jobStates = const Stream.empty();
  String? watchedJob;

  @override
  Stream<PrinterStatusMessage> watchStatus() {
    calls.add('watchStatus');
    return statuses;
  }

  @override
  Stream<PrintJobStateMessage> watchJob(String jobId) {
    calls.add('watchJob');
    watchedJob = jobId;
    return jobStates;
  }

  @override
  Future<Uint8List> preview(ReceiptMessage receipt, int? widthDots) async {
    lastReceipt = receipt;
    lastWidthDots = widthDots;
    return _answer('preview', png);
  }
}

Matcher throwsCode(CloverErrorCode code) =>
    throwsA(isA<CloverPrinterException>().having((e) => e.code, 'code', code));

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late FakeHostApi api;
  late CloverPrinter printer;

  setUp(() {
    debugDefaultTargetPlatformOverride = TargetPlatform.android;
    api = FakeHostApi();
    printer = CloverPrinter.withApi(api);
  });
  tearDown(() => debugDefaultTargetPlatformOverride = null);

  group('fora de um Clover', () {
    test('Android comum: exceção tratável, sem chamar a impressão', () async {
      api.supported = false;
      expect(await printer.isSupported, isFalse);
      expect(
        (await printer.status()).availability,
        CloverPrinterAvailability.notCloverDevice,
      );
      await expectLater(
        printer.printString('x'),
        throwsCode(CloverErrorCode.notCloverDevice),
      );
      expect(api.calls, everyElement('isSupported'));
    });

    for (final platform in TargetPlatform.values) {
      if (platform == TargetPlatform.android) continue;
      test('${platform.name}: nem chama o lado nativo', () async {
        debugDefaultTargetPlatformOverride = platform;
        expect(await printer.isSupported, isFalse);
        expect((await printer.status()).isReady, isFalse);
        await expectLater(
          printer.printString('x'),
          throwsCode(CloverErrorCode.notCloverDevice),
        );
        expect(api.calls, isEmpty);
      });
    }

    test('plugin não registrado: canal real sem resposta', () async {
      final unregistered = CloverPrinter();
      expect(await unregistered.isSupported, isFalse);
      await expectLater(
        unregistered.printString('x'),
        throwsCode(CloverErrorCode.notCloverDevice),
      );
    });

    test('falha de canal não fica guardada', () async {
      api.supported = PlatformException(code: 'channel-error');
      expect(await printer.isSupported, isFalse);
      api.supported = true;
      expect(await printer.isSupported, isTrue);
    });
  });

  group('em um Clover', () {
    test('status traz os dados da impressora', () async {
      final status = await printer.status();
      expect(status.isReady, isTrue);
      expect(status.printer!.widthDots, 384);
      expect(status.activity, CloverPrinterActivity.busy);
    });

    test('status não lança quando o nativo falha', () async {
      api.status = PlatformException(code: 'unknown', message: 'falhou');
      final status = await printer.status();
      expect(status.availability, CloverPrinterAvailability.serviceUnavailable);
      expect(status.detail, contains('falhou'));
    });

    test('print envia todos os itens em um job', () async {
      final job = await printer.print(
        CloverReceipt(tailFeedDots: 50)
          ..text('a')
          ..text('b'),
      );
      expect(job.id, 'job-1');
      expect(api.lastReceipt!.tailFeedDots, 50);
      expect(api.lastReceipt!.items.map((i) => (i as TextItemMessage).text), [
        'a',
        'b',
      ]);
    });

    test('cupom vazio não chega ao nativo', () async {
      await expectLater(
        printer.print(CloverReceipt()),
        throwsCode(CloverErrorCode.emptyReceipt),
      );
      expect(api.calls, isNot(contains('print')));
    });

    test('código nativo vira CloverErrorCode', () async {
      for (final code in CloverErrorCode.values) {
        api.jobId = PlatformException(code: code.name, message: 'm');
        await expectLater(printer.printString('x'), throwsCode(code));
      }
    });

    test('código desconhecido vira unknown', () async {
      api.jobId = PlatformException(code: 'NoClassDefFoundError');
      await expectLater(
        printer.printString('x'),
        throwsCode(CloverErrorCode.unknown),
      );
    });
  });

  group('itens do cupom', () {
    Future<List<ReceiptItemMessage>> itemsOf(CloverReceipt receipt) async {
      await printer.print(receipt);
      return api.lastReceipt!.items;
    }

    test('todas as opções públicas existem no canal', () async {
      final receipt = CloverReceipt();
      for (final align in CloverAlign.values) {
        receipt.text('x', align: align);
      }
      for (final size in CloverTextSize.values) {
        receipt.text('x', size: size);
      }
      for (final style in CloverLineStyle.values) {
        receipt.line(style: style);
      }
      for (final correction in CloverQrCorrection.values) {
        receipt.qrCode('x', correction: correction);
      }
      for (final type in CloverBarcodeType.values) {
        receipt.barcode('x', type: type);
      }
      for (final position in CloverBarcodeTextPosition.values) {
        receipt.barcode('x', textPosition: position);
      }
      expect(
        (await itemsOf(
          receipt,
        )).whereType<BarcodeItemMessage>().map((i) => i.type),
        containsAll(BarcodeTypeMessage.values),
      );
    });

    test('os valores chegam ao canal na ordem', () async {
      final bytes = Uint8List.fromList([9]);
      final items = await itemsOf(
        CloverReceipt()
          ..text(
            'a',
            align: CloverAlign.right,
            size: CloverTextSize.xl,
            bold: true,
            underline: true,
            inverted: true,
          )
          ..row([
            CloverColumn('b', flex: 3),
            CloverColumn('c', align: CloverAlign.right),
          ], bold: true)
          ..line(style: CloverLineStyle.dashed)
          ..feed(4)
          ..qrCode('d', size: 9, correction: CloverQrCorrection.h)
          ..barcode('e', type: CloverBarcodeType.itf, height: 50, width: 4)
          ..image(bytes, width: 99, dither: false),
      );
      expect(items, [
        TextItemMessage(
          text: 'a',
          align: AlignMessage.right,
          size: TextSizeMessage.xl,
          bold: true,
          underline: true,
          inverted: true,
        ),
        RowItemMessage(
          columns: [
            ColumnMessage(text: 'b', flex: 3, align: AlignMessage.left),
            ColumnMessage(text: 'c', flex: 1, align: AlignMessage.right),
          ],
          size: TextSizeMessage.md,
          bold: true,
        ),
        LineItemMessage(style: LineStyleMessage.dashed),
        FeedItemMessage(lines: 4),
        QrCodeItemMessage(
          data: 'd',
          moduleDots: 9,
          correction: QrCorrectionMessage.h,
          align: AlignMessage.center,
        ),
        BarcodeItemMessage(
          data: 'e',
          type: BarcodeTypeMessage.itf,
          heightDots: 50,
          moduleDots: 4,
          textPosition: BarcodeTextPositionMessage.below,
          align: AlignMessage.center,
        ),
        ImageItemMessage(
          bytes: bytes,
          align: AlignMessage.center,
          dither: false,
          widthDots: 99,
        ),
      ]);
    });

    test('cada atalho envia um cupom de um item', () async {
      final shortcuts = <Type, Future<CloverPrintJob> Function()>{
        TextItemMessage: () => printer.printString('x', bold: true),
        RowItemMessage: () => printer.printRow([CloverColumn('x')]),
        LineItemMessage: () => printer.line(),
        FeedItemMessage: () => printer.feed(2),
        QrCodeItemMessage: () => printer.printQRCode('x'),
        BarcodeItemMessage: () => printer.printBarCode('x'),
        ImageItemMessage: () => printer.printImage(Uint8List(1)),
      };
      for (final MapEntry(key: type, value: shortcut) in shortcuts.entries) {
        await shortcut();
        expect(api.lastReceipt!.items.single.runtimeType, type);
      }
    });

    test('argumento inválido em atalho chega pelo Future', () async {
      await expectLater(printer.feed(0), throwsRangeError);
      await expectLater(printer.printQRCode('x', size: 0), throwsRangeError);
      await expectLater(printer.printRow([]), throwsArgumentError);
    });
  });

  group('stream da impressora', () {
    test('repassa cada mudança', () async {
      api.statuses = Stream.fromIterable([
        for (final activity in PrinterActivityMessage.values)
          PrinterStatusMessage(
            availability: PrinterAvailabilityMessage.ready,
            activity: activity,
          ),
      ]);
      expect(
        await printer.statusStream.map((s) => s.activity).toList(),
        CloverPrinterActivity.values,
      );
    });

    test('fora de um Clover avisa e encerra, sem erro', () async {
      api.supported = false;
      final all = await printer.statusStream.toList();
      expect(
        all.single.availability,
        CloverPrinterAvailability.notCloverDevice,
      );
      expect(api.calls, ['isSupported']);
    });

    test('falha do nativo vira status, não erro', () async {
      api.statuses = Stream.error(PlatformException(code: 'channel-error'));
      final all = await printer.statusStream.toList();
      expect(
        all.single.availability,
        CloverPrinterAvailability.serviceUnavailable,
      );
    });

    test('cancelar para o lado nativo na hora', () async {
      var cancelled = false;
      final native = StreamController<PrinterStatusMessage>(
        onCancel: () => cancelled = true,
      );
      api.statuses = native.stream;
      final subscription = printer.statusStream.listen((_) {});
      await pumpEventQueue();
      await subscription.cancel();
      expect(cancelled, isTrue);
    });
  });

  group('stream do cupom', () {
    test('emite os estados do cupom impresso', () async {
      api.jobStates = Stream.fromIterable(PrintJobStateMessage.values);
      final job = await printer.printString('x');
      expect(await job.status.toList(), CloverPrintJobState.values);
      expect(api.watchedJob, 'job-1');
    });

    test('done devolve o estado final', () async {
      for (final last in [
        PrintJobStateMessage.done,
        PrintJobStateMessage.unknown,
      ]) {
        api.jobStates = Stream.fromIterable([PrintJobStateMessage.error, last]);
        expect((await printer.job('a').done()).name, last.name);
      }
    });

    test('done estoura o tempo, conta o último estado e cancela', () async {
      var cancelled = false;
      final native = StreamController<PrintJobStateMessage>(
        onCancel: () => cancelled = true,
      )..add(PrintJobStateMessage.error);
      api.jobStates = native.stream;
      await expectLater(
        printer.job('a').done(timeout: const Duration(milliseconds: 50)),
        throwsA(
          isA<CloverPrinterException>()
              .having((e) => e.code, 'code', CloverErrorCode.timeout)
              .having((e) => e.details, 'details', contains('error')),
        ),
      );
      await pumpEventQueue();
      expect(cancelled, isTrue);
    });

    test('falha chega como CloverPrinterException', () async {
      api.jobStates = Stream.error(PlatformException(code: 'unknown'));
      await expectLater(
        printer.job('a').status,
        emitsError(isA<CloverPrinterException>()),
      );
      api.jobStates = Stream.error(PlatformException(code: 'unknown'));
      await expectLater(
        printer.job('a').done(),
        throwsCode(CloverErrorCode.unknown),
      );
    });

    test('fora de um Clover, erro tratável', () async {
      api.supported = false;
      await expectLater(
        printer.job('a').done(),
        throwsCode(CloverErrorCode.notCloverDevice),
      );
      expect(api.calls, isNot(contains('watchJob')));
    });
  });

  group('prévia', () {
    test('funciona em Android que não é Clover', () async {
      api.supported = false;
      final png = await printer.preview(
        CloverReceipt()..text('x'),
        widthDots: 576,
      );
      expect(png, [1, 2, 3]);
      expect(api.lastWidthDots, 576);
    });

    test('fora do Android lança exceção tratável', () async {
      debugDefaultTargetPlatformOverride = TargetPlatform.iOS;
      await expectLater(
        printer.preview(CloverReceipt()..text('x')),
        throwsCode(CloverErrorCode.notCloverDevice),
      );
      expect(api.calls, isEmpty);
    });

    test('erro do nativo é convertido', () async {
      api.png = PlatformException(code: 'invalidBarcode');
      await expectLater(
        printer.preview(CloverReceipt()..barcode('x')),
        throwsCode(CloverErrorCode.invalidBarcode),
      );
      await expectLater(
        printer.preview(CloverReceipt()),
        throwsCode(CloverErrorCode.emptyReceipt),
      );
    });
  });

  test('tailFeedDots fora do limite é recusado', () {
    expect(() => CloverReceipt(tailFeedDots: -1), throwsRangeError);
    expect(() => CloverReceipt(tailFeedDots: 2049), throwsRangeError);
  });
}
