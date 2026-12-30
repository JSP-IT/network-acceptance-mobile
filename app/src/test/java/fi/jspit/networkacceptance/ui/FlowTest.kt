package fi.jspit.networkacceptance.ui

import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import fi.jspit.networkacceptance.AppContainer
import fi.jspit.networkacceptance.core.Check
import fi.jspit.networkacceptance.core.Measurement
import fi.jspit.networkacceptance.core.Outcome
import fi.jspit.networkacceptance.core.Prober
import fi.jspit.networkacceptance.data.AcceptanceDatabase
import fi.jspit.networkacceptance.ui.theme.AppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class FlowTest {
    @get:Rule val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = AcceptanceDatabase.open(context, null)
    private val probed = mutableListOf<Check>()
    private val container = AppContainer(context, db, prober = Prober { c, _ ->
        probed += c
        Measurement(Outcome.OK, 1_798_617_600_000, 12, listOf("192.0.2.10"))
    })

    @After fun close() = db.close()

    private fun waitFor(tag: String) = rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun type(tag: String, text: String) = rule.onNodeWithTag(tag).performScrollTo().performTextInput(text)

    private fun click(tag: String) {
        waitFor(tag)
        rule.onNodeWithTag(tag).performClick()
    }

    @Test
    fun `from an empty application to a result`() {
        rule.setContent { AppTheme { AppNavigation(container) } }
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("newSession")).fetchSemanticsNodes().isNotEmpty() }
        click("newSession")
        waitFor("name")
        rule.onNodeWithTag("save").assertIsNotEnabled()
        type("name", "New office")
        type("authorization", "Order 1234")
        rule.onNodeWithTag("save").performScrollTo().performClick()

        waitFor("addCheck")
        rule.onNodeWithTag("start").assertIsNotEnabled()
        click("addCheck")
        waitFor("target")
        type("target", "192.0.2.0/24")
        type("port", "443")
        rule.onNodeWithTag("save").performScrollTo().performClick()
        rule.onNodeWithText("Address ranges cannot be tested.", substring = true).assertExists()
        rule.onNodeWithTag("target").performScrollTo().performTextReplacement("192.0.2.10")
        rule.onNodeWithTag("save").performScrollTo().performClick()

        waitFor("start")
        rule.waitUntil(5_000) { runCatching { rule.onNodeWithTag("start").assertIsEnabled() }.isSuccess }
        click("start")
        rule.onNodeWithTag("confirmStart").assertIsNotEnabled()
        assertTrue("nothing may be contacted before the permission", probed.isEmpty())
        click("allowed")
        rule.onNodeWithTag("confirmStart").performClick()

        waitFor("export")
        rule.onNodeWithText("All tests passed").assertExists()
        assertEquals(listOf("192.0.2.10:443"), probed.map { it.target })
    }

    @Test
    fun `without a permission there is no start button`() {
        rule.setContent { AppTheme { AppNavigation(container) } }
        click("newSession")
        waitFor("name")
        type("name", "No permission")
        rule.onNodeWithTag("save").performScrollTo().performClick()
        waitFor("addPermission")
        rule.onNodeWithTag("start").assertDoesNotExist()
    }
}
