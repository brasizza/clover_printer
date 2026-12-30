package br.com.brasizza.marcus.clover_printer

import android.content.Context
import android.graphics.Bitmap
import br.com.brasizza.marcus.clover_printer.generated.CloverPrinterHostApi
import br.com.brasizza.marcus.clover_printer.generated.PrintJobStateMessage
import br.com.brasizza.marcus.clover_printer.generated.PrinterAvailabilityMessage
import br.com.brasizza.marcus.clover_printer.generated.PrinterStatusMessage
import br.com.brasizza.marcus.clover_printer.generated.ReceiptMessage
import br.com.brasizza.marcus.clover_printer.render.ReceiptRenderer
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/** Aplica a trava de aparelho e repassa para os serviços. */
internal class CloverPrinterHostApiImpl(private val context: Context) : CloverPrinterHostApi {
    // `lazy` evita carregar classes do SDK em aparelhos que não são Clover.
    private val queue by lazy { PrintQueue(context) }
    private val statusService by lazy { StatusService(context, queue) }
    private val printService by lazy { PrintService(context, statusService, queue) }

    override fun isSupported(): Boolean = CloverDevice.isSupported(context)

    override suspend fun getStatus(): PrinterStatusMessage {
        if (!isSupported()) {
            return statusOf(PrinterAvailabilityMessage.NOT_CLOVER_DEVICE)
        }
        return translatingErrors(ErrorCode.UNKNOWN, "Failed to check the printer.") {
            statusService.status()
        }
    }

    override fun watchStatus(): Flow<PrinterStatusMessage> {
        if (!isSupported()) return flowOf(statusOf(PrinterAvailabilityMessage.NOT_CLOVER_DEVICE))
        return statusService.watch()
            .translatingErrors(ErrorCode.UNKNOWN, "Failed to watch the printer.")
    }

    override fun watchJob(jobId: String): Flow<PrintJobStateMessage> {
        if (!isSupported()) return flow { throw notCloverDevice() }
        return queue.watch(jobId)
            .translatingErrors(ErrorCode.UNKNOWN, "Failed to watch the receipt.")
    }

    override suspend fun print(receipt: ReceiptMessage): String {
        if (!isSupported()) throw notCloverDevice()
        return translatingErrors(ErrorCode.UNKNOWN, "Unexpected failure while printing.") {
            printService.print(receipt)
        }
    }

    // Não exige um Clover: só desenha, sem usar o SDK. Assim dá para ajustar o cupom no emulador.
    override suspend fun preview(receipt: ReceiptMessage, widthDots: Long?): ByteArray =
        translatingErrors(ErrorCode.RENDER_FAILED, "Failed to draw the receipt.") {
            if (receipt.items.isEmpty()) {
                throw printerError(ErrorCode.EMPTY_RECEIPT, "The receipt is empty.")
            }
            val width = widthDots
                ?: getStatus().printer?.widthDots
                ?: ReceiptRenderer.DEFAULT_WIDTH_DOTS.toLong()
            withContext(Dispatchers.Default) {
                val bitmap = ReceiptRenderer(width.toInt()).preview(receipt.items)
                try {
                    ByteArrayOutputStream().use { output ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                        output.toByteArray()
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        }

    private fun notCloverDevice() =
        printerError(ErrorCode.NOT_CLOVER_DEVICE, "This device is not a Clover.")
}
