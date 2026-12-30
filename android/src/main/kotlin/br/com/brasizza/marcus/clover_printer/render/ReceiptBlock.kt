package br.com.brasizza.marcus.clover_printer.render

import android.graphics.Canvas
import br.com.brasizza.marcus.clover_printer.generated.AlignMessage

/** Parte do cupom que sabe a própria altura e se desenha a partir do topo do canvas. */
internal interface ReceiptBlock {
    val height: Int
    fun draw(canvas: Canvas)
}

/** Posição horizontal de um conteúdo de largura [contentWidth] dentro do papel. */
internal fun AlignMessage.offset(paperWidth: Int, contentWidth: Int): Int = when (this) {
    AlignMessage.LEFT -> 0
    AlignMessage.CENTER -> (paperWidth - contentWidth) / 2
    AlignMessage.RIGHT -> paperWidth - contentWidth
}
