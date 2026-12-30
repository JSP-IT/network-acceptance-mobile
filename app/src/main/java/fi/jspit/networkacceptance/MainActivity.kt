package fi.jspit.networkacceptance

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.jspit.networkacceptance.ui.AppNavigation
import fi.jspit.networkacceptance.ui.theme.AppTheme

/** The only activity. AppCompat provides the per-app language on all supported Android versions. */
class MainActivity : AppCompatActivity() {
    private val container get() = (application as App).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val preferences by container.settings.preferences.collectAsStateWithLifecycle()
            AppTheme(preferences.theme) { AppNavigation(container) }
        }
    }

    /** No tests in the background. Turning the phone does not count as leaving. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) container.runs.cancel()
    }
}
