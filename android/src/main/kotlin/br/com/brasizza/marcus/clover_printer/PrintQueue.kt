package br.com.brasizza.marcus.clover_printer

import android.content.Context
import android.database.ContentObserver
import android.os.SystemClock
import br.com.brasizza.marcus.clover_printer.generated.PrintJobStateMessage
import br.com.brasizza.marcus.clover_printer.generated.PrinterActivityMessage
import com.clover.sdk.v1.printer.job.PrintJobsConnector
import com.clover.sdk.v1.printer.job.PrintJobsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** Acompanha na fila do Clover os cupons enviados por este app. */
internal class PrintQueue(
    private val context: Context,
    private val pollMillis: Long = POLL_MS,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private val connector = PrintJobsConnector(context)

    /** Cupons ainda sem resultado final, com o horário em que entraram na fila. */
    private val pending = MutableStateFlow<Map<String, Long>>(emptyMap())

    fun track(jobId: String) = pending.update { it + (jobId to clock()) }

    /** Emite o estado atual e cada mudança. Encerra quando não há mais o que esperar. */
    fun watch(jobId: String): Flow<PrintJobStateMessage> =
        changes().map { stateOf(jobId) }.distinctUntilChanged().transformWhile { state ->
            emit(state)
            !state.isFinal
        }

    fun watchActivity(): Flow<PrinterActivityMessage> =
        merge(changes(), pending.map {}).conflate().map { activity() }.distinctUntilChanged()

    suspend fun activity(): PrinterActivityMessage {
        var activity = PrinterActivityMessage.IDLE
        for ((jobId, queuedAt) in pending.value) {
            val state = stateOf(jobId)
            if (state.isFinal) {
                pending.update { it - jobId }
                continue
            }
            val stuck = clock() - queuedAt > STUCK_MS
            val current = if (state == PrintJobStateMessage.ERROR || stuck) {
                PrinterActivityMessage.ATTENTION
            } else {
                PrinterActivityMessage.BUSY
            }
            activity = maxOf(activity, current)
        }
        return activity
    }

    private suspend fun stateOf(jobId: String): PrintJobStateMessage =
        when (runInterruptible(Dispatchers.IO) { connector.getState(jobId) }) {
            PrintJobsContract.STATE_IN_QUEUE -> PrintJobStateMessage.IN_QUEUE
            PrintJobsContract.STATE_PRINTING -> PrintJobStateMessage.PRINTING
            PrintJobsContract.STATE_DONE -> PrintJobStateMessage.DONE
            PrintJobsContract.STATE_ERROR -> PrintJobStateMessage.ERROR
            // O SDK devolve null tanto se o cupom saiu da fila quanto se a consulta falhou.
            else -> PrintJobStateMessage.UNKNOWN
        }

    /** `ERROR` não é final: a Clover tenta imprimir de novo sozinha. */
    private val PrintJobStateMessage.isFinal: Boolean
        get() = this == PrintJobStateMessage.DONE || this == PrintJobStateMessage.UNKNOWN

    /** Emite ao começar, quando a fila avisa que mudou e, por garantia, a cada [pollMillis]. */
    private fun changes(): Flow<Unit> = callbackFlow {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            resolver.registerContentObserver(PrintJobsContract.AUTHORITY_URI, true, observer)
        } catch (_: SecurityException) {
            // O Clover pode negar o aviso. A consulta periódica continua funcionando.
        }
        launch {
            while (true) {
                send(Unit)
                delay(pollMillis)
            }
        }
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    private companion object {
        /** Intervalo sugerido na documentação do SDK. */
        const val POLL_MS = 5_000L

        /** Depois disso, um cupom ainda na fila indica impressora parada ou desligada. */
        const val STUCK_MS = 60_000L
    }
}
