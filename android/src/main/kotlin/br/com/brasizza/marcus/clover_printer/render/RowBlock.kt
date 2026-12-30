package br.com.brasizza.marcus.clover_printer.render

import android.graphics.Canvas
import br.com.brasizza.marcus.clover_printer.ErrorCode
import br.com.brasizza.marcus.clover_printer.generated.RowItemMessage
import br.com.brasizza.marcus.clover_printer.printerError

/** Colunas lado a lado. Cada uma quebra o texto dentro da própria largura. */
internal class RowBlock(item: RowItemMessage, widthDots: Int) : ReceiptBlock {
    private class Cell(val left: Int, val text: TextBlock)

    private val cells: List<Cell>

    init {
        // Um caractere entre as colunas, para os textos não encostarem.
        val gap = (item.size.dots * CHAR_WIDTH_RATIO).toInt()
        val usable = widthDots - gap * (item.columns.size - 1)
        val totalFlex = item.columns.sumOf { it.flex }
        var flexBefore = 0L
        cells = item.columns.mapIndexed { index, column ->
            // Calcular pelas bordas evita perder pontos no arredondamento de cada coluna.
            val left = usable * flexBefore / totalFlex
            flexBefore += column.flex
            val width = (usable * flexBefore / totalFlex - left).toInt()
            if (width < gap) {
                throw printerError(ErrorCode.CONTENT_TOO_WIDE, "The columns do not fit the paper.")
            }
            Cell(
                left.toInt() + gap * index,
                TextBlock(column.text, width, column.align, item.size, item.bold),
            )
        }
    }

    override val height: Int = cells.maxOf { it.text.height }

    override fun draw(canvas: Canvas) = cells.forEach { cell ->
        canvas.save()
        canvas.translate(cell.left.toFloat(), 0f)
        cell.text.draw(canvas)
        canvas.restore()
    }

    private companion object {
        const val CHAR_WIDTH_RATIO = 0.6f
    }
}
