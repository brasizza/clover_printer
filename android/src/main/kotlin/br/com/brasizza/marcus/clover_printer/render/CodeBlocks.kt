package br.com.brasizza.marcus.clover_printer.render

import android.graphics.Canvas
import br.com.brasizza.marcus.clover_printer.ErrorCode
import br.com.brasizza.marcus.clover_printer.generated.AlignMessage
import br.com.brasizza.marcus.clover_printer.generated.BarcodeItemMessage
import br.com.brasizza.marcus.clover_printer.generated.BarcodeTextPositionMessage
import br.com.brasizza.marcus.clover_printer.generated.BarcodeTypeMessage
import br.com.brasizza.marcus.clover_printer.generated.QrCodeItemMessage
import br.com.brasizza.marcus.clover_printer.generated.QrCorrectionMessage
import br.com.brasizza.marcus.clover_printer.printerError
import com.google.zxing.EncodeHintType
import com.google.zxing.oned.CodaBarWriter
import com.google.zxing.oned.Code128Writer
import com.google.zxing.oned.Code39Writer
import com.google.zxing.oned.Code93Writer
import com.google.zxing.oned.EAN13Writer
import com.google.zxing.oned.EAN8Writer
import com.google.zxing.oned.ITFWriter
import com.google.zxing.oned.UPCEReader
import com.google.zxing.oned.UPCEWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/**
 * QR Code com quadradinhos de tamanho inteiro, sem suavização.
 *
 * Se o tamanho pedido não couber no papel, usa o maior que couber.
 */
internal class QrCodeBlock(item: QrCodeItemMessage, widthDots: Int) : ReceiptBlock {
    private val matrix = try {
        // O ZXing aceita conteúdo vazio e geraria um código que não diz nada.
        require(item.data.isNotEmpty()) { "Empty content" }
        Encoder.encode(item.data, item.correction.level(), hintsFor(item.data)).matrix
    } catch (e: Exception) {
        throw printerError(ErrorCode.INVALID_BARCODE, "The QR Code could not be generated.", e)
    }
    private val sizeModules = matrix.width + 2 * QUIET_MODULES
    private val scale = minOf(item.moduleDots.toInt(), widthDots / sizeModules)
    private val left: Int

    init {
        if (scale < 1) {
            throw printerError(ErrorCode.CONTENT_TOO_WIDE, "The QR Code does not fit the paper.")
        }
        left = item.align.offset(widthDots, height)
    }

    override val height: Int get() = sizeModules * scale

    override fun draw(canvas: Canvas) {
        val paint = blackPaint()
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y).toInt() != 1) continue
                val cellLeft = (left + (x + QUIET_MODULES) * scale).toFloat()
                val cellTop = ((y + QUIET_MODULES) * scale).toFloat()
                canvas.drawRect(cellLeft, cellTop, cellLeft + scale, cellTop + scale, paint)
            }
        }
    }

    private companion object {
        /** Borda branca exigida pela norma do QR Code. */
        const val QUIET_MODULES = 4

        fun QrCorrectionMessage.level() = when (this) {
            QrCorrectionMessage.L -> ErrorCorrectionLevel.L
            QrCorrectionMessage.M -> ErrorCorrectionLevel.M
            QrCorrectionMessage.Q -> ErrorCorrectionLevel.Q
            QrCorrectionMessage.H -> ErrorCorrectionLevel.H
        }

        /** Só declara UTF-8 quando precisa, porque alguns leitores antigos não entendem o aviso. */
        fun hintsFor(data: String): Map<EncodeHintType, Any> =
            if (data.all { it.code < 128 }) emptyMap() else mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
    }
}

/**
 * Código de barras com barras de largura inteira, sem suavização.
 *
 * Se a largura pedida não couber no papel, usa a maior que couber. Não desce para 1 ponto por
 * conta própria: a impressão sai, mas os leitores costumam falhar.
 */
internal class BarcodeBlock(item: BarcodeItemMessage, widthDots: Int) : ReceiptBlock {
    private val content = item.type.complete(item.data)
    private val modules: BooleanArray = try {
        require(content.isNotEmpty()) { "Empty content" }
        item.type.encode(content)
    } catch (e: Exception) {
        throw printerError(
            ErrorCode.INVALID_BARCODE,
            "The content is not valid for a ${item.type.name} barcode.",
            e,
        )
    }
    private val barHeight = item.heightDots.toInt()
    private val scale: Int
    private val barsLeft: Int
    private val textLeft: Int
    private val text: TextBlock?
    private val textAbove = item.textPosition == BarcodeTextPositionMessage.ABOVE

    init {
        val requested = item.moduleDots.toInt()
        scale = minOf(requested, widthDots / modules.size)
        if (scale < minOf(requested, MIN_READABLE_DOTS)) {
            throw printerError(
                ErrorCode.CONTENT_TOO_WIDE,
                "The barcode is too long for this paper. Use a QR Code or split it in two.",
            )
        }
        val barsWidth = modules.size * scale
        // A margem do papel completa a borda branca quando ela não cabe inteira aqui.
        val quiet = minOf(QUIET_MODULES * scale, (widthDots - barsWidth) / 2)
        val totalWidth = barsWidth + 2 * quiet
        textLeft = item.align.offset(widthDots, totalWidth)
        barsLeft = textLeft + quiet
        text = if (item.textPosition == BarcodeTextPositionMessage.NONE) {
            null
        } else {
            TextBlock(content, totalWidth, AlignMessage.CENTER)
        }
    }

    override val height: Int = 2 * MARGIN + barHeight + (text?.height ?: 0)

    override fun draw(canvas: Canvas) {
        val textHeight = text?.height ?: 0
        val barsTop = MARGIN + if (textAbove) textHeight else 0
        val paint = blackPaint()
        modules.forEachIndexed { index, black ->
            if (!black) return@forEachIndexed
            val left = (barsLeft + index * scale).toFloat()
            canvas.drawRect(
                left, barsTop.toFloat(), left + scale, (barsTop + barHeight).toFloat(), paint,
            )
        }
        if (text != null) {
            canvas.save()
            canvas.translate(
                textLeft.toFloat(),
                (if (textAbove) MARGIN else barsTop + barHeight).toFloat(),
            )
            text.draw(canvas)
            canvas.restore()
        }
    }

    private companion object {
        const val QUIET_MODULES = 10
        const val MIN_READABLE_DOTS = 2
        const val MARGIN = 8

        fun BarcodeTypeMessage.encode(content: String): BooleanArray = when (this) {
            BarcodeTypeMessage.CODE128 -> Code128Writer().encode(content)
            BarcodeTypeMessage.CODE39 -> Code39Writer().encode(content)
            BarcodeTypeMessage.CODE93 -> Code93Writer().encode(content)
            BarcodeTypeMessage.EAN13 -> EAN13Writer().encode(content)
            BarcodeTypeMessage.EAN8 -> EAN8Writer().encode(content)
            // UPC-A é um EAN-13 que começa com zero.
            BarcodeTypeMessage.UPC_A -> EAN13Writer().encode("0$content")
            BarcodeTypeMessage.UPC_E -> UPCEWriter().encode(content)
            BarcodeTypeMessage.ITF -> ITFWriter().encode(content)
            BarcodeTypeMessage.CODABAR -> CodaBarWriter().encode(content)
        }

        /** Acrescenta o dígito verificador se ele não veio, para o texto mostrar o código inteiro. */
        fun BarcodeTypeMessage.complete(data: String): String {
            if (!data.all { it in '0'..'9' }) return data
            return when {
                this == BarcodeTypeMessage.EAN13 && data.length == 12 -> data + checkDigit(data)
                this == BarcodeTypeMessage.EAN8 && data.length == 7 -> data + checkDigit(data)
                this == BarcodeTypeMessage.UPC_A && data.length == 11 -> data + checkDigit(data)
                this == BarcodeTypeMessage.UPC_E && data.length == 7 ->
                    data + checkDigit(UPCEReader.convertUPCEtoUPCA(data))
                else -> data
            }
        }

        fun checkDigit(digits: String): Int {
            val sum = digits.reversed().mapIndexed { index, digit ->
                digit.digitToInt() * if (index % 2 == 0) 3 else 1
            }.sum()
            return (10 - sum % 10) % 10
        }
    }
}
