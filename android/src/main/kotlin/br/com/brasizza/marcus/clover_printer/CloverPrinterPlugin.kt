package br.com.brasizza.marcus.clover_printer

import br.com.brasizza.marcus.clover_printer.generated.CloverPrinterHostApi
import io.flutter.embedding.engine.plugins.FlutterPlugin

/**
 * Registra o canal. Não toca no SDK da Clover aqui: este código roda na abertura do app em
 * qualquer aparelho, inclusive nos que não são Clover.
 */
class CloverPrinterPlugin : FlutterPlugin {
    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        CloverPrinterHostApi.setUp(
            binding.binaryMessenger,
            CloverPrinterHostApiImpl(binding.applicationContext),
        )
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        CloverPrinterHostApi.setUp(binding.binaryMessenger, null)
    }
}
