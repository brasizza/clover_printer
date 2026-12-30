import 'dart:async';
import 'dart:typed_data';

import 'package:clover_printer/clover_printer.dart';
import 'package:material_ui/material_ui.dart';

import 'demos.dart';
import 'status_demos.dart';

void main() => runApp(const ExampleApp());

class ExampleApp extends StatelessWidget {
  const ExampleApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Clover Printer',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(colorSchemeSeed: Colors.green),
      home: const HomePage(),
    );
  }
}

/// What the buttons do with the receipt.
enum Output {
  print('Print'),
  preview58('Preview 58 mm', widthDots: 384),
  preview80('Preview 80 mm', widthDots: 576);

  const Output(this.label, {this.widthDots});

  final String label;
  final int? widthDots;
}

class HomePage extends StatefulWidget {
  const HomePage({super.key});

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  late final StreamSubscription<CloverPrinterStatus> _statusSubscription;
  CloverPrinterStatus? _status;
  Output? _chosenOutput;
  bool _busy = false;

  /// Without a printer ready, the screen starts on the preview.
  Output get _output =>
      _chosenOutput ??
      (_status?.isReady ?? false ? Output.print : Output.preview58);

  @override
  void initState() {
    super.initState();
    // `statusStream` never emits an error, so it does not need `onError`.
    _statusSubscription = Clover.printer.statusStream.listen(
      (status) => setState(() => _status = status),
    );
  }

  @override
  void dispose() {
    _statusSubscription.cancel();
    super.dispose();
  }

  Future<void> _run(Demo demo) async {
    setState(() => _busy = true);
    try {
      final receipt = await demo.build();
      final widthDots = _output.widthDots;
      if (widthDots == null) {
        final job = await Clover.printer.print(receipt);
        _showMessage('Receipt queued: ${job.id}');
      } else {
        final png = await Clover.printer.preview(receipt, widthDots: widthDots);
        _showPreview(demo.label, png);
      }
    } on CloverPrinterException catch (e) {
      // An app that runs on several devices could switch to another printer here.
      _showMessage('${e.message} (${e.code.name})');
    } catch (e) {
      // Not from the printer. Example: no internet to download the image.
      _showMessage('Could not build the receipt: $e');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _showMessage(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(content: Text(message)));
  }

  void _showPreview(String title, Uint8List png) {
    if (!mounted) return;
    showDialog<void>(
      context: context,
      builder: (context) => _PreviewDialog(title: title, png: png),
    );
  }

  void _runStatus(StatusDemo demo) {
    showDialog<void>(
      context: context,
      builder: (context) => _EventsDialog(demo: demo),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Clover Printer')),
      body: Column(
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
            child: Column(
              children: [
                _StatusCard(status: _status),
                const SizedBox(height: 8),
                SegmentedButton<Output>(
                  showSelectedIcon: false,
                  segments: [
                    for (final output in Output.values)
                      ButtonSegment(value: output, label: Text(output.label)),
                  ],
                  selected: {_output},
                  onSelectionChanged: (selected) =>
                      setState(() => _chosenOutput = selected.single),
                ),
              ],
            ),
          ),
          const Divider(height: 1),
          Expanded(
            child: ListView(
              padding: const EdgeInsets.all(16),
              children: [
                _Section(
                  title: 'Status',
                  buttons: {
                    for (final demo in statusDemos)
                      demo.label: () => _runStatus(demo),
                  },
                ),
                for (final section in demoSections)
                  _Section(
                    title: section.title,
                    buttons: {
                      for (final demo in section.demos)
                        demo.label: _busy ? null : () => _run(demo),
                    },
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _Section extends StatelessWidget {
  const _Section({required this.title, required this.buttons});

  final String title;
  final Map<String, VoidCallback?> buttons;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(title, style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 4),
          Wrap(
            spacing: 8,
            runSpacing: 4,
            children: [
              for (final MapEntry(key: label, value: onPressed)
                  in buttons.entries)
                FilledButton.tonal(onPressed: onPressed, child: Text(label)),
            ],
          ),
        ],
      ),
    );
  }
}

class _StatusCard extends StatelessWidget {
  const _StatusCard({required this.status});

  final CloverPrinterStatus? status;

  @override
  Widget build(BuildContext context) {
    final status = this.status;
    final detail = status?.printer?.toString() ?? status?.detail;
    return Card(
      margin: EdgeInsets.zero,
      child: ListTile(
        leading: const Icon(Icons.print_outlined),
        title: Text(status == null ? 'Checking...' : describeStatus(status)),
        subtitle: detail == null ? null : Text(detail),
      ),
    );
  }
}

/// Shows each event as it arrives. Closing the dialog cancels the stream.
class _EventsDialog extends StatefulWidget {
  const _EventsDialog({required this.demo});

  final StatusDemo demo;

  @override
  State<_EventsDialog> createState() => _EventsDialogState();
}

class _EventsDialogState extends State<_EventsDialog> {
  late final StreamSubscription<String> _subscription;
  final _lines = <String>[];
  bool _finished = false;

  @override
  void initState() {
    super.initState();
    _subscription = widget.demo.events().listen(
      _add,
      onError: (Object error) => _add(
        error is CloverPrinterException
            ? '${error.message} (${error.code.name})'
            : '$error',
      ),
      onDone: () => setState(() => _finished = true),
    );
  }

  @override
  void dispose() {
    _subscription.cancel();
    super.dispose();
  }

  void _add(String line) {
    final time = TimeOfDay.now().format(context);
    setState(() => _lines.add('$time  $line'));
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(widget.demo.label),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (final line in _lines) Text(line),
            const SizedBox(height: 12),
            Text(
              _finished ? 'Stream closed' : 'Listening...',
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ],
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: const Text('Close'),
        ),
      ],
    );
  }
}

class _PreviewDialog extends StatelessWidget {
  const _PreviewDialog({required this.title, required this.png});

  final String title;
  final Uint8List png;

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(title),
      content: SingleChildScrollView(
        child: DecoratedBox(
          decoration: BoxDecoration(
            border: Border.all(color: Theme.of(context).colorScheme.outline),
          ),
          child: Image.memory(png),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: const Text('Close'),
        ),
      ],
    );
  }
}
