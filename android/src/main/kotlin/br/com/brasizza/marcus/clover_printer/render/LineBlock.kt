package br.com.brasizza.marcus.clover_printer.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import br.com.brasizza.marcus.clover_printer.generated.LineStyleMessage

/** Pinta em preto puro, sem suavizar as bordas. */
internal fun blackPaint() = Paint().apply {
    color = Color.BLACK
    isAntiAlias = false
}

/** Linha separadora na largura do papel. */
internal class LineBlock(
    private val style: LineStyleMessage,
    private val widthDots: Int,
) : ReceiptBlock {
    override val height: Int =
        2 * MARGIN + if (style == LineStyleMessage.DOUBLE) 3 * THICKNESS else THICKNESS

    override fun draw(canvas: Canvas) {
        when (style) {
            LineStyleMessage.SOLID -> canvas.segment(0, widthDots, MARGIN)
            LineStyleMessage.DOUBLE -> {
                canvas.segment(0, widthDots, MARGIN)
                canvas.segment(0, widthDots, MARGIN + 2 * THICKNESS)
            }
            LineStyleMessage.DASHED -> for (left in 0 until widthDots step 2 * DASH) {
                canvas.segment(left, minOf(left + DASH, widthDots), MARGIN)
            }
        }
    }

    private fun Canvas.segment(left: Int, right: Int, top: Int) = drawRect(
        left.toFloat(), top.toFloat(), right.toFloat(), (top + THICKNESS).toFloat(), blackPaint(),
    )

    private companion object {
        const val MARGIN = 10
        const val THICKNESS = 2
        const val DASH = 8
    }
}

/** Linhas em branco, com a altura do texto normal. */
internal class FeedBlock(lines: Int) : ReceiptBlock {
    override val height: Int = lines * LINE_HEIGHT

    override fun draw(canvas: Canvas) = Unit

    private companion object {
        const val LINE_HEIGHT = 24
    }
}
