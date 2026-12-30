package br.com.brasizza.marcus.clover_printer.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import br.com.brasizza.marcus.clover_printer.generated.AlignMessage
import br.com.brasizza.marcus.clover_printer.generated.TextSizeMessage

/**
 * Tamanho da fonte em pontos. Na fonte monoespaçada, cada caractere ocupa 60% disso. Os
 * valores dão uma largura inteira por caractere, para o arredondamento não roubar colunas:
 *
 * | Tamanho | Colunas em 58 mm (384) | Colunas em 80 mm (576) |
 * |---|---|---|
 * | SM | 42 | 64 |
 * | MD | 32 | 48 |
 * | LG | 21 | 32 |
 * | XL | 16 | 24 |
 */
internal val TextSizeMessage.dots: Float
    get() = when (this) {
        TextSizeMessage.SM -> 15f
        TextSizeMessage.MD -> 20f
        TextSizeMessage.LG -> 30f
        TextSizeMessage.XL -> 40f
    }

/** Texto monoespaçado, com quebra automática em [widthDots]. */
internal class TextBlock(
    text: String,
    private val widthDots: Int,
    align: AlignMessage = AlignMessage.LEFT,
    size: TextSizeMessage = TextSizeMessage.MD,
    bold: Boolean = false,
    underline: Boolean = false,
    private val inverted: Boolean = false,
) : ReceiptBlock {
    private val layout: StaticLayout

    init {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = if (inverted) Color.WHITE else Color.BLACK
            typeface = Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
            isUnderlineText = underline
            textSize = size.dots
        }
        layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, widthDots)
            .setTextDirection(TextDirectionHeuristics.LTR)
            .setAlignment(
                when (align) {
                    AlignMessage.LEFT -> Layout.Alignment.ALIGN_NORMAL
                    AlignMessage.CENTER -> Layout.Alignment.ALIGN_CENTER
                    AlignMessage.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                },
            )
            .build()
    }

    override val height: Int get() = layout.height

    override fun draw(canvas: Canvas) {
        if (inverted) canvas.drawRect(0f, 0f, widthDots.toFloat(), height.toFloat(), blackPaint())
        layout.draw(canvas)
    }
}
