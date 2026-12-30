package br.com.brasizza.marcus.clover_printer

import android.content.Context
import br.com.brasizza.marcus.clover_printer.generated.CloverPrinterError
import br.com.brasizza.marcus.clover_printer.generated.PrinterActivityMessage
import br.com.brasizza.marcus.clover_printer.generated.PrinterAvailabilityMessage
import br.com.brasizza.marcus.clover_printer.generated.PrinterInfoMessage
import br.com.brasizza.marcus.clover_printer.generated.PrinterStatusMessage
import br.com.brasizza.marcus.clover_printer.render.ReceiptRenderer
import com.clover.sdk.util.CloverAccount
import com.clover.sdk.v1.printer.Category
import com.clover.sdk.v1.printer.Printer
import com.clover.sdk.v1.printer.PrinterConnector
import com.clover.sdk.v1.printer.TypeDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

/** Impressora escolhida, com os dados que o Dart e o renderizador usam. */
internal class ReceiptPrinter(val printer: Printer, val info: PrinterInfoMessage)

internal fun statusOf(availability: PrinterAvailabilityMessage) =
    PrinterStatusMessage(availability, PrinterActivityMessage.IDLE)

/** Consulta as impressoras configuradas no Clover. */
internal class StatusService(private val context: Context, private val queue: PrintQueue) {

    suspend fun status(): PrinterStatusMessage = printerStatus().copy(activity = queue.activity())

    /** Emite o status atual e cada mudança, enquanto alguém estiver ouvindo. */
    fun watch(): Flow<PrinterStatusMessage> {
        val printer = flow {
            while (true) {
                emit(printerStatus())
                delay(PRINTER_POLL_MS)
            }
        }
        return combine(printer, queue.watchActivity()) { status, activity ->
            status.copy(activity = activity)
        }.distinctUntilChanged()
    }

    private suspend fun printerStatus(): PrinterStatusMessage = try {
        val found = findReceiptPrinter()
        if (found == null) {
            statusOf(PrinterAvailabilityMessage.NO_PRINTER_CONFIGURED)
        } else {
            statusOf(PrinterAvailabilityMessage.READY).copy(printer = found.info)
        }
    } catch (e: CloverPrinterError) {
        statusOf(PrinterAvailabilityMessage.SERVICE_UNAVAILABLE)
            .copy(detail = e.details?.toString() ?: e.message)
    }

    /**
     * Devolve a impressora de recibo, com preferência pela embutida, ou `null` se não houver.
     * Lança `serviceUnavailable` se o serviço da Clover não responder.
     */
    suspend fun findReceiptPrinter(): ReceiptPrinter? =
        translatingErrors(ErrorCode.SERVICE_UNAVAILABLE, "The print service did not respond.") {
            // Boxed em Result para separar "sem impressora" (null) de "tempo esgotado".
            val result = withTimeoutOrNull(SERVICE_TIMEOUT_MS) {
                runInterruptible(Dispatchers.IO) { Result.success(queryReceiptPrinter()) }
            } ?: throw printerError(
                ErrorCode.SERVICE_UNAVAILABLE,
                "The print service took too long to respond.",
            )
            result.getOrThrow()
        }

    private fun queryReceiptPrinter(): ReceiptPrinter? {
        val connector = PrinterConnector(context, CloverAccount.getAccount(context), null)
        try {
            val printers = connector.getPrinters(Category.RECEIPT).orEmpty()
            val candidates = printers.mapNotNull { describe(it, connector.typeDetailsOrNull(it)) }
            return candidates.firstOrNull { it.info.isBuiltIn } ?: candidates.firstOrNull()
        } finally {
            connector.disconnect()
        }
    }

    /** Os detalhes são opcionais: sem eles ainda dá para imprimir com a largura padrão. */
    private fun PrinterConnector.typeDetailsOrNull(printer: Printer): TypeDetails? = try {
        getPrinterTypeDetails(printer)
    } catch (_: Exception) {
        null
    }

    private fun describe(printer: Printer, details: TypeDetails?): ReceiptPrinter? {
        // Zero significa que a impressora não aceita imagem, e todo cupom é enviado como imagem.
        if (details != null && details.numDotsWidth <= 0) return null
        val typeName = printer.type?.name.orEmpty()
        return ReceiptPrinter(
            printer,
            PrinterInfoMessage(
                id = printer.uuid.orEmpty(),
                name = printer.name ?: typeName,
                model = details?.model ?: typeName,
                widthDots = (details?.numDotsWidth ?: ReceiptRenderer.DEFAULT_WIDTH_DOTS).toLong(),
                isBuiltIn = details?.isLocal ?: printer.mac.isNullOrEmpty(),
            ),
        )
    }

    private companion object {
        /** O SDK tenta conectar 3 vezes, por 3 segundos cada. */
        const val SERVICE_TIMEOUT_MS = 12_000L

        /** A Clover não avisa quando a impressora muda, então é preciso consultar. */
        const val PRINTER_POLL_MS = 15_000L
    }
}
