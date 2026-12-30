package br.com.brasizza.marcus.clover_printer

import android.content.Context
import android.content.pm.PackageInfo
import br.com.brasizza.marcus.clover_printer.generated.CloverPrinterError
import br.com.brasizza.marcus.clover_printer.generated.PrinterAvailabilityMessage
import br.com.brasizza.marcus.clover_printer.generated.ReceiptMessage
import br.com.brasizza.marcus.clover_printer.render.textItem
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33])
class CloverPrinterHostApiImplTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val api = CloverPrinterHostApiImpl(context)
    private val receipt = ReceiptMessage(listOf(textItem("oi")), 130)

    private fun printErrorCode(message: ReceiptMessage = receipt): String =
        assertThrows(CloverPrinterError::class.java) { runBlocking { api.print(message) } }.code

    @Test
    fun `aparelho comum nao e suportado e responde sem esperar o SDK`() {
        val start = System.nanoTime()
        assertFalse(api.isSupported())
        assertEquals(
            PrinterAvailabilityMessage.NOT_CLOVER_DEVICE,
            runBlocking { api.getStatus() }.availability,
        )
        assertEquals("notCloverDevice", printErrorCode())
        // O stream da impressora avisa e encerra. O do cupom encerra com o erro tratável.
        assertEquals(
            listOf(PrinterAvailabilityMessage.NOT_CLOVER_DEVICE),
            runBlocking { api.watchStatus().toList() }.map { it.availability },
        )
        val jobError = assertThrows(CloverPrinterError::class.java) {
            runBlocking { api.watchJob("job").toList() }
        }
        assertEquals("notCloverDevice", jobError.code)
        assertTrue((System.nanoTime() - start) / 1_000_000 < 1_000)
    }

    @Test
    fun `reconhece Clover pelo fabricante`() {
        ShadowBuild.setManufacturer("Clover")
        assertTrue(api.isSupported())
    }

    @Test
    fun `reconhece o emulador pelo Clover Engine instalado`() {
        shadowOf(context.packageManager).installPackage(
            PackageInfo().apply { packageName = CloverDevice.ENGINE_PACKAGE },
        )
        assertTrue(api.isSupported())
    }

    // Lento de propósito: usa o SDK real, que demora a desistir quando o serviço não existe.
    @Test
    fun `Clover sem servico vira erro tratavel`() {
        ShadowBuild.setManufacturer("Clover")
        assertEquals("serviceUnavailable", printErrorCode())
    }

    @Test
    fun `cupom vazio e recusado antes do SDK`() {
        ShadowBuild.setManufacturer("Clover")
        assertEquals("emptyReceipt", printErrorCode(ReceiptMessage(emptyList(), 130)))
    }

    @Test
    fun `previa funciona em aparelho comum e devolve um PNG`() {
        val png = runBlocking { api.preview(receipt, null) }
        assertEquals(listOf(0x89, 'P'.code, 'N'.code, 'G'.code), png.take(4).map { it.toInt() and 0xFF })
    }

    @Test
    fun `ate um Error do Java vira erro tratavel`() {
        val error = assertThrows(CloverPrinterError::class.java) {
            translatingErrors(ErrorCode.UNKNOWN, "falhou") { throw NoClassDefFoundError("x") }
        }
        assertEquals("unknown", error.code)
        assertEquals("NoClassDefFoundError: x", error.details)
    }
}
