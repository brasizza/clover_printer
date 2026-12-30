package br.com.brasizza.marcus.clover_printer

import br.com.brasizza.marcus.clover_printer.generated.CloverPrinterError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

/** Códigos lidos pelo Dart em `CloverErrorCode`. Os dois lados precisam ter os mesmos nomes. */
internal enum class ErrorCode(val value: String) {
    NOT_CLOVER_DEVICE("notCloverDevice"),
    SERVICE_UNAVAILABLE("serviceUnavailable"),
    NO_PRINTER_CONFIGURED("noPrinterConfigured"),
    EMPTY_RECEIPT("emptyReceipt"),
    INVALID_IMAGE("invalidImage"),
    INVALID_BARCODE("invalidBarcode"),
    CONTENT_TOO_WIDE("contentTooWide"),
    RENDER_FAILED("renderFailed"),
    JOB_REJECTED("jobRejected"),
    UNKNOWN("unknown"),
}

internal fun printerError(code: ErrorCode, message: String, cause: Throwable? = null) =
    CloverPrinterError(code.value, message, cause?.describe())

internal fun Throwable.describe(): String =
    message?.let { "${javaClass.simpleName}: $it" } ?: javaClass.simpleName

/**
 * Converte qualquer falha de [block] em um erro tratável no Dart.
 *
 * Captura [Throwable] de propósito: um serviço ausente ou desatualizado também pode gerar
 * `SecurityException` ou `NoClassDefFoundError`, e nada disso pode derrubar o app.
 */
internal inline fun <T> translatingErrors(code: ErrorCode, message: String, block: () -> T): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: CloverPrinterError) {
        throw e
    } catch (e: Throwable) {
        throw printerError(code, message, e)
    }

/** O mesmo que [translatingErrors], para um stream. */
internal fun <T> Flow<T>.translatingErrors(code: ErrorCode, message: String): Flow<T> =
    catch { throw it as? CloverPrinterError ?: printerError(code, message, it) }
