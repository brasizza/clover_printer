package br.com.brasizza.marcus.clover_printer

import android.content.Context
import android.graphics.Bitmap
import br.com.brasizza.marcus.clover_printer.generated.ReceiptMessage
import br.com.brasizza.marcus.clover_printer.render.ReceiptRenderer
import com.clover.sdk.v1.printer.Printer
import com.clover.sdk.v1.printer.job.ImagePrintJob2
import com.clover.sdk.v1.printer.job.PrintJobsConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Desenha o cupom e o coloca na fila de impressão do Clover. */
internal class PrintService(
    private val context: Context,
    private val statusService: StatusService,
    private val queue: PrintQueue,
) {
    // Um envio por vez, para os cupons saírem na ordem em que foram pedidos.
    private val sending = Mutex()

    /** Devolve o id do job. O retorno indica que ele entrou na fila, não que já foi impresso. */
    suspend fun print(receipt: ReceiptMessage): String {
        if (receipt.items.isEmpty()) {
            throw printerError(ErrorCode.EMPTY_RECEIPT, "The receipt is empty.")
        }
        return sending.withLock {
            val target = statusService.findReceiptPrinter() ?: throw printerError(
                ErrorCode.NO_PRINTER_CONFIGURED,
                "No receipt printer is set up on this Clover.",
            )
            withContext(Dispatchers.IO) {
                val pages = translatingErrors(ErrorCode.RENDER_FAILED, "Failed to draw the receipt.") {
                    ReceiptRenderer(target.info.widthDots.toInt())
                        .render(receipt.items, receipt.tailFeedDots.toInt())
                }
                try {
                    enqueue(target.printer, pages).also(queue::track)
                } finally {
                    pages.forEach(Bitmap::recycle)
                }
            }
        }
    }

    private fun enqueue(printer: Printer, pages: List<Bitmap>): String {
        val job = ImagePrintJob2.Builder(context).apply { pages.forEach { bitmap(it) } }.build()
        // O SDK só registra em log quando não consegue gravar as imagens. Sem esta checagem,
        // um cupom vazio seria enviado como se estivesse tudo certo.
        if (job.imageFiles.size != pages.size) {
            throw printerError(ErrorCode.JOB_REJECTED, "Clover did not accept the receipt images.")
        }
        return PrintJobsConnector(context).print(printer, job)
            ?: throw printerError(ErrorCode.JOB_REJECTED, "Clover did not queue the receipt.")
    }
}
