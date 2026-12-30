package fi.jspit.networkacceptance

import android.app.Application
import android.content.Context
import fi.jspit.networkacceptance.core.NetworkProber
import fi.jspit.networkacceptance.core.Prober
import fi.jspit.networkacceptance.data.AcceptanceDatabase
import fi.jspit.networkacceptance.data.AppSettings
import fi.jspit.networkacceptance.data.Repository
import fi.jspit.networkacceptance.data.RunController
import fi.jspit.networkacceptance.device.NetworkReader
import fi.jspit.networkacceptance.device.ReportFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The parts of the application, made once. Tests make their own with other parts. */
class AppContainer(
    context: Context,
    database: AcceptanceDatabase = AcceptanceDatabase.open(context),
    val reader: NetworkReader = NetworkReader(context),
    prober: Prober = NetworkProber("NetworkAcceptance/${BuildConfig.VERSION_NAME}", hasNetwork = { reader.hasNetwork }),
    val clock: () -> Long = System::currentTimeMillis,
    /** Saving goes on when the user leaves the screen. */
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    val settings = AppSettings(context)
    val repository = Repository(database, clock)
    val runs = RunController(scope, repository, prober, { reader.read(settings.preferences.value.saveWifiName) }, clock)
}

class App : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // Copies that were made for sharing are not needed after a restart.
        container.scope.launch(Dispatchers.IO) { ReportFiles(this@App).clear() }
    }
}
