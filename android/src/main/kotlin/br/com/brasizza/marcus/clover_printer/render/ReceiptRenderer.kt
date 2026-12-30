package br.com.brasizza.marcus.clover_printer.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import br.com.brasizza.marcus.clover_printer.generated.BarcodeItemMessage
import br.com.brasizza.marcus.clover_printer.generated.FeedItemMessage
import br.com.brasizza.marcus.clover_printer.generated.ImageItemMessage
import br.com.brasizza.marcus.clover_printer.generated.LineItemMessage
import br.com.brasizza.marcus.clover_printer.generated.QrCodeItemMessage
import br.com.brasizza.marcus.clover_printer.generated.ReceiptItemMessage
import br.com.brasizza.marcus.clover_printer.generated.RowItemMessage
import br.com.brasizza.marcus.clover_printer.generated.TextItemMessage

/** Transforma os itens do cupom em bitmaps. */
internal class ReceiptRenderer(private val widthDots: Int) {

    /** Páginas prontas para um único job, já com o avanço de papel no fim. */
    fun render(items: List<ReceiptItemMessage>, tailFeedDots: Int): List<Bitmap> {
        val blocks = items.map(::blockFor)
        val totalHeight = blocks.sumOf { it.height }
        val pages = mutableListOf<Bitmap>()
        try {
            for (top in 0 until totalHeight step MAX_PAGE_HEIGHT) {
                pages += drawPage(blocks, top, minOf(MAX_PAGE_HEIGHT, totalHeight - top))
            }
            // A ordem importa: primeiro o avanço em branco, depois o ponto preto. O ponto no
            // fim evita o avanço grande que a Clover faz sozinha (calibrado no stub-clover).
            if (tailFeedDots > 0) pages += blankBitmap(tailFeedDots, tailFeedDots)
            pages += blankBitmap(1, 1).apply { eraseColor(Color.BLACK) }
            return pages
        } catch (e: Throwable) {
            pages.forEach(Bitmap::recycle)
            throw e
        }
    }

    /** O mesmo desenho da impressão em um só bitmap, sem o avanço do fim. */
    fun preview(items: List<ReceiptItemMessage>): Bitmap {
        val blocks = items.map(::blockFor)
        return drawPage(blocks, 0, blocks.sumOf { it.height })
    }

    private fun blockFor(item: ReceiptItemMessage): ReceiptBlock = when (item) {
        is TextItemMessage -> TextBlock(
            item.text, widthDots, item.align, item.size, item.bold, item.underline, item.inverted,
        )
        is RowItemMessage -> RowBlock(item, widthDots)
        is LineItemMessage -> LineBlock(item.style, widthDots)
        is FeedItemMessage -> FeedBlock(item.lines.toInt())
        is QrCodeItemMessage -> QrCodeBlock(item, widthDots)
        is BarcodeItemMessage -> BarcodeBlock(item, widthDots)
        is ImageItemMessage -> ImageBlock(item, widthDots)
    }

    private fun drawPage(blocks: List<ReceiptBlock>, top: Int, height: Int): Bitmap {
        val page = blankBitmap(widthDots, height)
        val canvas = Canvas(page)
        var blockTop = 0
        for (block in blocks) {
            val blockBottom = blockTop + block.height
            if (blockBottom > top && blockTop < top + height) {
                canvas.save()
                canvas.translate(0f, (blockTop - top).toFloat())
                block.draw(canvas)
                canvas.restore()
            }
            blockTop = blockBottom
        }
        return page
    }

    private fun blankBitmap(width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    companion object {
        /** Altura máxima aceita por `ImagePrintJob2`. Acima disso o SDK lança exceção. */
        const val MAX_PAGE_HEIGHT = 2048

        /** Papel de 58 mm: Flex, Mini e Compact. */
        const val DEFAULT_WIDTH_DOTS = 384
    }
}
