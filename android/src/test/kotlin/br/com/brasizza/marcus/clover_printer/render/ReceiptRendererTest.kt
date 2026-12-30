package br.com.brasizza.marcus.clover_printer.render

import android.graphics.Bitmap
import android.graphics.Color
import br.com.brasizza.marcus.clover_printer.generated.AlignMessage
import br.com.brasizza.marcus.clover_printer.generated.BarcodeItemMessage
import br.com.brasizza.marcus.clover_printer.generated.BarcodeTextPositionMessage
import br.com.brasizza.marcus.clover_printer.generated.BarcodeTypeMessage
import br.com.brasizza.marcus.clover_printer.generated.CloverPrinterError
import br.com.brasizza.marcus.clover_printer.generated.ColumnMessage
import br.com.brasizza.marcus.clover_printer.generated.FeedItemMessage
import br.com.brasizza.marcus.clover_printer.generated.ImageItemMessage
import br.com.brasizza.marcus.clover_printer.generated.LineItemMessage
import br.com.brasizza.marcus.clover_printer.generated.LineStyleMessage
import br.com.brasizza.marcus.clover_printer.generated.QrCodeItemMessage
import br.com.brasizza.marcus.clover_printer.generated.QrCorrectionMessage
import br.com.brasizza.marcus.clover_printer.generated.ReceiptItemMessage
import br.com.brasizza.marcus.clover_printer.generated.RowItemMessage
import br.com.brasizza.marcus.clover_printer.generated.TextItemMessage
import br.com.brasizza.marcus.clover_printer.generated.TextSizeMessage
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal fun textItem(
    text: String,
    align: AlignMessage = AlignMessage.LEFT,
    size: TextSizeMessage = TextSizeMessage.MD,
    bold: Boolean = false,
    underline: Boolean = false,
    inverted: Boolean = false,
) = TextItemMessage(text, align, size, bold, underline, inverted)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class ReceiptRendererTest {
    private fun draw(vararg items: ReceiptItemMessage, width: Int = 384): Bitmap =
        ReceiptRenderer(width).preview(items.toList())

    private fun Bitmap.pixels() =
        IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private fun Bitmap.ink() = pixels().count { Color.red(it) < 128 }

    /** Primeira e última coluna com tinta. */
    private fun Bitmap.inkColumns(): IntRange {
        val columns = pixels().withIndex().filter { Color.red(it.value) < 128 }.map { it.index % width }
        return columns.min()..columns.max()
    }

    private fun Bitmap.read(format: BarcodeFormat): String {
        // O papel tem margem fora da área impressa. A borda branca aqui faz o papel dela.
        val margin = 40
        val paper = Bitmap.createBitmap(width + 2 * margin, height + 2 * margin, Bitmap.Config.ARGB_8888)
        paper.eraseColor(Color.WHITE)
        paper.setPixels(pixels(), 0, width, margin, margin, width, height)
        val source = RGBLuminanceSource(paper.width, paper.height, paper.pixels())
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(format),
            DecodeHintType.TRY_HARDER to true,
        )
        return MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    }

    private fun errorCode(block: () -> Unit) =
        assertThrows(CloverPrinterError::class.java) { block() }.code

    private fun qr(data: String, dots: Long = 6, align: AlignMessage = AlignMessage.CENTER) =
        QrCodeItemMessage(data, dots, QrCorrectionMessage.M, align)

    private fun barcode(
        data: String,
        type: BarcodeTypeMessage,
        dots: Long = 2,
        position: BarcodeTextPositionMessage = BarcodeTextPositionMessage.BELOW,
    ) = BarcodeItemMessage(data, type, 80, dots, position, AlignMessage.CENTER)

    private fun image(color: Int, width: Int, height: Int, target: Long?, dither: Boolean) =
        ImageItemMessage(
            ByteArrayOutputStream().also {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    .apply { eraseColor(color) }
                    .compress(Bitmap.CompressFormat.PNG, 100, it)
            }.toByteArray(),
            AlignMessage.CENTER, dither, target,
        )

    // Páginas

    @Test
    fun `texto curto gera uma pagina na largura do papel, avanco e ponto final`() {
        val pages = ReceiptRenderer(384).render(listOf(textItem("Olá")), 130)
        assertEquals(3, pages.size)
        assertEquals(384, pages[0].width)
        assertTrue(pages[0].ink() > 0)
        assertEquals(130, pages[1].height)
        assertEquals(Color.BLACK, pages[2].getPixel(0, 0))
    }

    @Test
    fun `cupom longo e fatiado dentro do limite do SDK sem perder nada`() {
        val items = List(200) { textItem("linha $it") }
        val pages = ReceiptRenderer(384).render(items, 0).dropLast(1)
        val whole = ReceiptRenderer(384).preview(items)
        assertTrue(pages.size > 1)
        assertTrue(pages.all { it.height <= ReceiptRenderer.MAX_PAGE_HEIGHT })
        assertEquals(whole.height, pages.sumOf { it.height })
        assertEquals(whole.ink(), pages.sumOf { it.ink() })
    }

    // Texto

    @Test
    fun `colunas de cada tamanho em 58 mm e 80 mm`() {
        val columns = mapOf(
            TextSizeMessage.SM to (42 to 64),
            TextSizeMessage.MD to (32 to 48),
            TextSizeMessage.LG to (21 to 32),
            TextSizeMessage.XL to (16 to 24),
        )
        for ((size, expected) in columns) {
            for ((width, count) in listOf(384 to expected.first, 576 to expected.second)) {
                fun height(chars: Int) = draw(textItem("0".repeat(chars), size = size), width = width).height
                assertEquals("$size em $width", height(1), height(count))
                assertTrue("$size em $width", height(count + 1) > height(1))
            }
        }
    }

    @Test
    fun `negrito, sublinhado e invertido mudam o desenho`() {
        val normal = draw(textItem("Teste")).ink()
        assertTrue(draw(textItem("Teste", bold = true)).ink() > normal)
        assertTrue(draw(textItem("Teste", underline = true)).ink() > normal)
        val inverted = draw(textItem("Teste", inverted = true))
        assertTrue(inverted.ink() > inverted.width * inverted.height / 2)
    }

    @Test
    fun `alinhamento posiciona o texto`() {
        fun columns(align: AlignMessage) = draw(textItem("ABC", align = align)).inkColumns()
        assertTrue(columns(AlignMessage.LEFT).last < 60)
        assertTrue(columns(AlignMessage.RIGHT).first > 324)
        val center = columns(AlignMessage.CENTER)
        assertEquals(192.0, (center.first + center.last) / 2.0, 6.0)
    }

    // Colunas, linha e avanço

    @Test
    fun `colunas ocupam o papel todo e nao encostam`() {
        val row = RowItemMessage(
            listOf(
                ColumnMessage("M".repeat(60), 3, AlignMessage.LEFT),
                ColumnMessage("R$ 10,00", 1, AlignMessage.RIGHT),
            ),
            TextSizeMessage.MD, false,
        )
        val bitmap = draw(row)
        assertTrue(bitmap.inkColumns().last > 365)
        assertTrue(bitmap.height > draw(textItem("M")).height)
        // Usável: 384 - 12 = 372. A primeira coluna termina em 279 e o vão vai até 291.
        val gapInk = bitmap.pixels().withIndex()
            .count { Color.red(it.value) < 128 && it.index % 384 in 280..290 }
        assertEquals(0, gapInk)
    }

    @Test
    fun `colunas demais viram erro tratavel`() {
        val row = RowItemMessage(
            List(30) { ColumnMessage("x", 1, AlignMessage.LEFT) }, TextSizeMessage.XL, false,
        )
        assertEquals("contentTooWide", errorCode { draw(row) })
    }

    @Test
    fun `linhas vao de ponta a ponta`() {
        val solid = draw(LineItemMessage(LineStyleMessage.SOLID))
        assertEquals(0..383, solid.inkColumns())
        assertEquals(2 * solid.ink(), draw(LineItemMessage(LineStyleMessage.DOUBLE)).ink())
        assertEquals(solid.ink() / 2, draw(LineItemMessage(LineStyleMessage.DASHED)).ink())
    }

    @Test
    fun `pular linha so acrescenta branco`() {
        val feed = draw(FeedItemMessage(3))
        assertEquals(0, feed.ink())
        assertEquals(3 * draw(FeedItemMessage(1)).height, feed.height)
    }

    // QR Code

    @Test
    fun `QR Code impresso pode ser lido`() {
        for (data in listOf("https://exemplo.com/a?b=1", "Ação, café e pão", "https://nfce.exemplo/?p=" + "1234567890".repeat(20))) {
            assertEquals(data, draw(qr(data)).read(BarcodeFormat.QR_CODE))
        }
    }

    @Test
    fun `QR Code grande diminui ate caber`() {
        val bitmap = draw(qr("x".repeat(300), dots = 16))
        assertEquals(384, bitmap.width)
        assertTrue(bitmap.height <= 384)
        assertEquals("x".repeat(300), bitmap.read(BarcodeFormat.QR_CODE))
    }

    @Test
    fun `QR Code vazio ou grande demais vira erro tratavel`() {
        assertEquals("invalidBarcode", errorCode { draw(qr("")) })
        assertEquals("invalidBarcode", errorCode { draw(qr("x".repeat(5000))) })
    }

    // Código de barras

    @Test
    fun `todos os tipos de codigo de barras podem ser lidos`() {
        val cases = listOf(
            Triple(BarcodeTypeMessage.CODE128, "PEDIDO-1234", BarcodeFormat.CODE_128),
            Triple(BarcodeTypeMessage.CODE39, "CLOVER 39", BarcodeFormat.CODE_39),
            Triple(BarcodeTypeMessage.CODE93, "CLOVER93", BarcodeFormat.CODE_93),
            Triple(BarcodeTypeMessage.EAN13, "7891234567895", BarcodeFormat.EAN_13),
            Triple(BarcodeTypeMessage.EAN8, "96385074", BarcodeFormat.EAN_8),
            Triple(BarcodeTypeMessage.UPC_A, "036000291452", BarcodeFormat.UPC_A),
            Triple(BarcodeTypeMessage.UPC_E, "01234565", BarcodeFormat.UPC_E),
            Triple(BarcodeTypeMessage.ITF, "12345678901231", BarcodeFormat.ITF),
            Triple(BarcodeTypeMessage.CODABAR, "123456", BarcodeFormat.CODABAR),
        )
        assertEquals(BarcodeTypeMessage.entries.toSet(), cases.map { it.first }.toSet())
        for ((type, data, format) in cases) {
            assertEquals(type.name, data, draw(barcode(data, type)).read(format))
        }
    }

    @Test
    fun `digito verificador e acrescentado quando falta`() {
        for ((type, partial, full) in listOf(
            Triple(BarcodeTypeMessage.EAN13, "789123456789", "7891234567895"),
            Triple(BarcodeTypeMessage.EAN8, "9638507", "96385074"),
            Triple(BarcodeTypeMessage.UPC_A, "03600029145", "036000291452"),
            Triple(BarcodeTypeMessage.UPC_E, "0123456", "01234565"),
        )) {
            assertTrue(type.name, draw(barcode(partial, type)).sameAs(draw(barcode(full, type))))
        }
    }

    @Test
    fun `texto do codigo de barras muda a altura`() {
        fun height(position: BarcodeTextPositionMessage) =
            draw(barcode("ABC", BarcodeTypeMessage.CODE128, position = position)).height
        assertTrue(height(BarcodeTextPositionMessage.BELOW) > height(BarcodeTextPositionMessage.NONE))
        assertEquals(height(BarcodeTextPositionMessage.BELOW), height(BarcodeTextPositionMessage.ABOVE))
    }

    @Test
    fun `chave de 44 digitos cabe em 80 mm e e recusada em 58 mm`() {
        val key = barcode("35170900246872000134590002121801051011580881", BarcodeTypeMessage.CODE128, dots = 3)
        assertEquals(key.data, draw(key, width = 576).read(BarcodeFormat.CODE_128))
        assertEquals("contentTooWide", errorCode { draw(key) })
    }

    @Test
    fun `conteudo invalido do codigo de barras vira erro tratavel`() {
        val accepted = listOf(
            BarcodeTypeMessage.EAN13 to "7891234567890", // dígito verificador errado
            BarcodeTypeMessage.EAN13 to "ABC",
            BarcodeTypeMessage.UPC_E to "9999999",
            BarcodeTypeMessage.ITF to "123",
            BarcodeTypeMessage.CODE128 to "",
            BarcodeTypeMessage.CODE128 to "ação",
        ).filter { (type, data) ->
            val error = runCatching { draw(barcode(data, type)) }.exceptionOrNull()
            (error as? CloverPrinterError)?.code != "invalidBarcode"
        }
        assertEquals(emptyList<Any>(), accepted)
    }

    // Imagem

    @Test
    fun `imagem maior que o papel e reduzida na proporcao`() {
        val bitmap = draw(image(Color.BLACK, 1600, 800, target = null, dither = false))
        assertEquals(384 to 192, bitmap.width to bitmap.height)
        assertEquals(384 * 192, bitmap.ink())
    }

    @Test
    fun `imagem pequena mantem o tamanho e respeita a largura pedida`() {
        assertEquals(50, draw(image(Color.BLACK, 100, 50, target = null, dither = false)).height)
        val resized = draw(image(Color.BLACK, 100, 50, target = 200, dither = false))
        assertEquals(100, resized.height)
        assertEquals(92..291, resized.inkColumns())
    }

    @Test
    fun `cinza vira pontos pretos e transparente fica branco`() {
        val gray = draw(image(Color.rgb(128, 128, 128), 200, 200, target = null, dither = true))
        assertTrue(gray.pixels().all { it == Color.BLACK || it == Color.WHITE })
        assertEquals(20_000.0, gray.ink().toDouble(), 1_000.0)
        assertEquals(0, draw(image(Color.TRANSPARENT, 200, 200, target = null, dither = true)).ink())
    }

    @Test
    fun `arquivo que nao e imagem vira erro tratavel`() {
        for (bytes in listOf(ByteArray(0), "isto não é uma imagem".toByteArray())) {
            val item = ImageItemMessage(bytes, AlignMessage.LEFT, true)
            assertEquals("invalidImage", errorCode { draw(item) })
        }
    }
}
