import 'printer.dart';

/// Entry point of the plugin.
abstract final class Clover {
  /// The terminal's receipt printer.
  static final CloverPrinter printer = CloverPrinter();
}
