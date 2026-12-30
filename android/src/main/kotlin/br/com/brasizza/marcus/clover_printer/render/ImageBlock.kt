package br.com.brasizza.marcus.clover_printer.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import br.com.brasizza.marcus.clover_printer.ErrorCode
import br.com.brasizza.marcus.clover_printer.generated.ImageItemMessage
import br.com.brasizza.marcus.clover_printer.printerError

/** Imagem em fundo branco, reduzida para caber no papel. */
internal class ImageBlock(item: ImageItemMessage, widthDots: Int) : ReceiptBlock {
    private val bitmap: Bitmap
    private val left: Int

    init {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(item.bytes, 0, item.bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw invalidImage()

        val width = minOf(item.widthDots?.toInt() ?: bounds.outWidth, widthDots)
        val height = maxOf(1, (bounds.outHeight.toLong() * width / bounds.outWidth).toInt())
        val options = BitmapFactory.Options().apply {
            // Fotos grandes já são lidas em tamanho menor, para não estourar a memória.
            inSampleSize = Integer.highestOneBit(maxOf(1, bounds.outWidth / width))
        }
        val source = BitmapFactory.decodeByteArray(item.bytes, 0, item.bytes.size, options)
            ?: throw invalidImage()
        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        Canvas(bitmap).drawBitmap(
            source, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG),
        )
        source.recycle()
        if (item.dither) dither(bitmap)
        left = item.align.offset(widthDots, width)
    }

    override val height: Int get() = bitmap.height

    override fun draw(canvas: Canvas) = canvas.drawBitmap(bitmap, left.toFloat(), 0f, null)

    private fun invalidImage() =
        printerError(ErrorCode.INVALID_IMAGE, "The image could not be read.")

    private companion object {
        /** Floyd-Steinberg: troca os tons de cinza por pontos pretos mais ou menos próximos. */
        fun dither(bitmap: Bitmap) {
            val width = bitmap.width
            val row = IntArray(width)
            // Uma coluna extra de cada lado evita tratar as bordas à parte.
            var current = FloatArray(width + 2)
            var next = FloatArray(width + 2)
            for (y in 0 until bitmap.height) {
                bitmap.getPixels(row, 0, width, 0, y, width, 1)
                for (x in 0 until width) {
                    val gray = luminance(row[x]) + current[x + 1]
                    val black = gray < 128
                    row[x] = if (black) Color.BLACK else Color.WHITE
                    val error = gray - if (black) 0 else 255
                    current[x + 2] += error * 7 / 16
                    next[x] += error * 3 / 16
                    next[x + 1] += error * 5 / 16
                    next[x + 2] += error / 16
                }
                bitmap.setPixels(row, 0, width, 0, y, width, 1)
                current = next.also { next = current }
                next.fill(0f)
            }
        }

        fun luminance(color: Int): Float =
            0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)
    }
}
