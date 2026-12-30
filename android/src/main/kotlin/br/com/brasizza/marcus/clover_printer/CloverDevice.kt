package br.com.brasizza.marcus.clover_printer

import android.content.Context
import android.os.Build

/**
 * Diz se este aparelho tem os serviços da Clover, sem usar nenhuma classe do SDK.
 *
 * Em um aparelho comum, o SDK bloqueia por até 9 segundos tentando conectar. Por isso esta
 * checagem precisa vir antes de qualquer chamada a ele.
 */
internal object CloverDevice {
    const val ENGINE_PACKAGE = "com.clover.engine"
    private const val MANUFACTURER = "Clover"

    fun isSupported(context: Context): Boolean =
        Build.MANUFACTURER.equals(MANUFACTURER, ignoreCase = true) || isEngineInstalled(context)

    /** Cobre o emulador de desenvolvimento, que não se identifica como Clover. */
    private fun isEngineInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(ENGINE_PACKAGE, 0)
        true
    } catch (_: Exception) {
        false
    }
}
