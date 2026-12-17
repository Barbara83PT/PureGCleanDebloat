package io.pureg.adb

import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Executor defensivo para callbacks do [android.net.nsd.NsdManager].
 *
 * O `NsdManager` submete trabalho a este executor a partir da sua `ConnectivityThread`
 * (por exemplo em `registerServiceInfoCallback`). Se o executor for desligado com
 * `shutdown()/shutdownNow()` enquanto o sistema ainda tem tarefas pendentes, o Android lança
 * `RejectedExecutionException` nessa thread e termina a aplicação.
 *
 * Esta implementação garante que:
 * 1. Nunca propaga `RejectedExecutionException` (nem qualquer outra exceção) ao chamador.
 * 2. Ignora silenciosamente tarefas submetidas depois de [shutdown] ter sido chamado.
 * 3. Nunca desliga o executor subjacente — o pool é partilhado e vive com o processo.
 */
class NsdSafeExecutor(
    private val delegate: Executor = sharedExecutor,
) : Executor {

    private val closed = AtomicBoolean(false)

    val isShutdown: Boolean get() = closed.get()

    override fun execute(command: Runnable) {
        if (closed.get()) return
        try {
            delegate.execute {
                if (closed.get()) return@execute
                try {
                    command.run()
                } catch (_: Throwable) {
                    // Um callback do NsdManager nunca deve derrubar a ConnectivityThread.
                }
            }
        } catch (_: RejectedExecutionException) {
            // Executor subjacente indisponível: ignorar em vez de propagar.
        } catch (_: Throwable) {
            // Idem para qualquer outra falha de agendamento.
        }
    }

    /**
     * Marca a sessão como fechada. As tarefas tardias passam a ser ignoradas,
     * mas o executor partilhado continua ativo para futuras sessões.
     */
    fun shutdown() {
        closed.set(true)
    }

    companion object {
        private val sharedExecutor: Executor by lazy {
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "PureG-NsdCallback").apply { isDaemon = true }
            }
        }
    }
}
