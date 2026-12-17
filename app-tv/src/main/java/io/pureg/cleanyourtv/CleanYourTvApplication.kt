package io.pureg.cleanyourtv

import android.app.Application
import android.content.Context
import io.pureg.cleanyourtv.ui.CleanYourTvController
import io.pureg.cleanyourtv.updater.GitHubUpdaterController

/**
 * Contentor de dependências partilhado ao nível da [Application] entre [io.pureg.cleanyourtv.ui.CleanYourTvActivity]
 * e [io.pureg.cleanyourtv.bridge.CleanYourTvBridgeService], eliminando instâncias duplicadas de
 * [CleanYourTvController], [io.pureg.cleanyourtv.adb.LocalAdbEngine] e [io.pureg.cleanyourtv.cleanyourtv.DebloatHistoryStore].
 */
class CleanYourTvAppContainer(context: Context) {
    private val appContext = context.applicationContext

    val controller: CleanYourTvController by lazy {
        CleanYourTvController(appContext)
    }

    val updaterController: GitHubUpdaterController by lazy {
        GitHubUpdaterController(appContext)
    }

    fun shutdown() {
        runCatching { updaterController.stopPhoneTokenBridge() }
        runCatching { controller.shutdown() }
    }
}

class CleanYourTvApplication : Application() {

    val container: CleanYourTvAppContainer by lazy {
        CleanYourTvAppContainer(this)
    }

    override fun onTerminate() {
        container.shutdown()
        super.onTerminate()
    }
}
