package br.com.brasizza.marcus.clover_printer

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Bundle
import br.com.brasizza.marcus.clover_printer.generated.PrintJobStateMessage
import br.com.brasizza.marcus.clover_printer.generated.PrinterActivityMessage
import com.clover.sdk.v1.printer.job.PrintJobsContract
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Fila de impressão falsa, no mesmo endereço da fila do Clover. O SDK usado é o real. */
class FakePrintJobsProvider : ContentProvider() {
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        check(method == PrintJobsContract.METHOD_GET_STATE)
        val state = states[extras!!.getString(PrintJobsContract.EXTRA_PRINTJOB_ID)!!] ?: return null
        return Bundle().apply { putInt(PrintJobsContract.RESULT_GET_STATE, state) }
    }

    override fun onCreate() = true
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0

    companion object {
        val states = ConcurrentHashMap<String, Int>()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33])
class PrintQueueTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val states = FakePrintJobsProvider.states
    private var now = 0L

    @Before
    fun setUp() {
        states.clear()
        Robolectric.setupContentProvider(FakePrintJobsProvider::class.java, "com.clover.printjobs")
    }

    private fun queue(pollMillis: Long = 20) = PrintQueue(context, pollMillis) { now }

    private fun test(block: suspend CoroutineScope.() -> Unit) =
        runBlocking { withTimeout(10_000) { block() } }

    /** Coleta em segundo plano e entrega um valor por vez. */
    private fun <T> CoroutineScope.collect(flow: Flow<T>): Channel<T> {
        val events = Channel<T>(Channel.UNLIMITED)
        launch(Dispatchers.Default) {
            flow.collect { events.send(it) }
            events.close()
        }
        return events
    }

    @Test
    fun `cupom passa pelos estados e o stream encerra em done`() = test {
        states["a"] = PrintJobsContract.STATE_IN_QUEUE
        val events = collect(queue().watch("a"))
        assertEquals(PrintJobStateMessage.IN_QUEUE, events.receive())
        states["a"] = PrintJobsContract.STATE_PRINTING
        assertEquals(PrintJobStateMessage.PRINTING, events.receive())
        states["a"] = PrintJobsContract.STATE_DONE
        assertEquals(PrintJobStateMessage.DONE, events.receive())
        assertTrue(events.receiveCatching().isClosed)
    }

    @Test
    fun `erro nao encerra, porque a Clover tenta de novo`() = test {
        states["a"] = PrintJobsContract.STATE_ERROR
        val events = collect(queue().watch("a"))
        assertEquals(PrintJobStateMessage.ERROR, events.receive())
        states["a"] = PrintJobsContract.STATE_DONE
        assertEquals(PrintJobStateMessage.DONE, events.receive())
        assertTrue(events.receiveCatching().isClosed)
    }

    @Test
    fun `cupom que saiu da fila encerra em unknown`() = test {
        assertEquals(listOf(PrintJobStateMessage.UNKNOWN), queue().watch("sumiu").toList())
    }

    @Test
    fun `aviso do provider chega sem esperar a proxima consulta`() = test {
        states["a"] = PrintJobsContract.STATE_IN_QUEUE
        val events = collect(queue(pollMillis = 3_600_000).watch("a"))
        assertEquals(PrintJobStateMessage.IN_QUEUE, events.receive())
        states["a"] = PrintJobsContract.STATE_DONE
        context.contentResolver.notifyChange(PrintJobsContract.AUTHORITY_URI, null)
        assertEquals(PrintJobStateMessage.DONE, events.receive())
    }

    @Test
    fun `para de observar a fila quando o stream termina`() = test {
        states["a"] = PrintJobsContract.STATE_DONE
        queue().watch("a").toList()
        val observers = shadowOf(context.contentResolver)
            .getContentObservers(PrintJobsContract.AUTHORITY_URI)
        assertEquals(0, observers.size)
    }

    @Test
    fun `atividade resume os cupons enviados pelo app`() = test {
        val queue = queue()
        assertEquals(PrinterActivityMessage.IDLE, queue.activity())

        states["a"] = PrintJobsContract.STATE_IN_QUEUE
        queue.track("a")
        assertEquals(PrinterActivityMessage.BUSY, queue.activity())

        states["b"] = PrintJobsContract.STATE_ERROR
        queue.track("b")
        assertEquals(PrinterActivityMessage.ATTENTION, queue.activity())

        states["a"] = PrintJobsContract.STATE_DONE
        states.remove("b")
        assertEquals(PrinterActivityMessage.IDLE, queue.activity())
    }

    @Test
    fun `cupom parado na fila pede atencao`() = test {
        val queue = queue()
        states["a"] = PrintJobsContract.STATE_IN_QUEUE
        queue.track("a")
        now = 60_000
        assertEquals(PrinterActivityMessage.BUSY, queue.activity())
        now = 60_001
        assertEquals(PrinterActivityMessage.ATTENTION, queue.activity())
    }

    @Test
    fun `atividade ao vivo muda assim que um cupom entra`() = test {
        val queue = queue(pollMillis = 3_600_000)
        val events = Channel<PrinterActivityMessage>(Channel.UNLIMITED)
        val job = launch(Dispatchers.Default) { queue.watchActivity().collect { events.send(it) } }
        assertEquals(PrinterActivityMessage.IDLE, events.receive())
        states["a"] = PrintJobsContract.STATE_PRINTING
        queue.track("a")
        assertEquals(PrinterActivityMessage.BUSY, events.receive())
        states["a"] = PrintJobsContract.STATE_DONE
        context.contentResolver.notifyChange(PrintJobsContract.AUTHORITY_URI, null)
        assertEquals(PrinterActivityMessage.IDLE, events.receive())
        job.cancel()
    }
}
