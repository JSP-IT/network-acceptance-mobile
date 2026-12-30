package fi.jspit.networkacceptance.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import fi.jspit.networkacceptance.AppContainer

private fun NavBackStackEntry.id(name: String) = arguments?.getLong(name) ?: 0L

/** An id of 0 means a new session or test. */
@Composable
fun AppNavigation(container: AppContainer, nav: NavHostController = rememberNavController()) {
    val finished by container.runs.finished.collectAsStateWithLifecycle()
    LaunchedEffect(finished) {
        finished?.let {
            container.runs.shown()
            nav.navigate("run/$it")
        }
    }
    val back: () -> Unit = { nav.popBackStack() }
    val session = navArgument("session") { type = NavType.LongType }
    NavHost(nav, startDestination = "sessions") {
        composable("sessions") {
            SessionsScreen(container, onOpen = { nav.navigate("session/$it") }, onNew = { nav.navigate("session/0/edit") }, onSettings = { nav.navigate("settings") })
        }
        composable("session/{session}/edit", listOf(session)) { entry ->
            val id = entry.id("session")
            SessionEditScreen(container, id, back) { saved ->
                nav.popBackStack()
                if (id == 0L) nav.navigate("session/$saved")
            }
        }
        composable("session/{session}", listOf(session)) { entry ->
            val id = entry.id("session")
            SessionScreen(
                container, id, back,
                onEdit = { nav.navigate("session/$id/edit") },
                onCheck = { nav.navigate("session/$id/check/$it") },
                onRun = { nav.navigate("run/$it") },
                onOpenCopy = {
                    nav.popBackStack()
                    nav.navigate("session/$it")
                },
            )
        }
        composable("session/{session}/check/{check}", listOf(session, navArgument("check") { type = NavType.LongType })) { entry ->
            CheckScreen(container, entry.id("session"), entry.id("check"), back)
        }
        composable("run/{run}", listOf(navArgument("run") { type = NavType.LongType })) { entry -> RunScreen(container, entry.id("run"), back) }
        composable("settings") { SettingsScreen(container, back, onLicences = { nav.navigate("licences") }) }
        composable("licences") { LicencesScreen(back) }
    }
}
