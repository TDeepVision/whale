package com.whale.app.ui.feature.settings.pages

import android.content.ActivityNotFoundException
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.whale.app.R
import com.whale.app.ui.feature.update.UpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AboutPageTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun allRowsAndDescriptionsAreVisible() {
        setContent()

        listOf(
            R.string.pref_readme,
            R.string.pref_release,
            R.string.pref_github_issue,
            R.string.pref_sponsor,
            R.string.pref_x,
            R.string.pref_credits,
            R.string.pref_auto_update,
            R.string.pref_version,
        ).forEach { assertVisible(context.getString(it)) }

        listOf(
            context.getString(R.string.pref_readme_desc),
            context.getString(R.string.pref_release_desc),
            context.getString(R.string.pref_github_issue_desc),
            context.getString(R.string.pref_sponsor_desc),
            context.getString(R.string.pref_credits_desc),
            context.getString(R.string.pref_check_for_updates_desc),
            AboutConfig.X_URL,
            "9.9.9-test",
        ).forEach { assertVisible(it) }
    }

    @Test
    fun rowsAreInOrderWithNothingElse() {
        val rows = listOf(
            R.string.pref_readme,
            R.string.pref_release,
            R.string.pref_github_issue,
            R.string.pref_sponsor,
            R.string.pref_x,
            R.string.pref_credits,
            R.string.pref_auto_update,
            R.string.pref_version,
            R.string.about_footer,
        ).map { context.getString(it) }
        setContent()

        rows.forEachIndexed { index, title ->
            composeRule.onNode(hasScrollAction()).performScrollToIndex(index)
            composeRule.onNodeWithText(title).assertIsDisplayed()
        }
        rows.zipWithNext().forEachIndexed { index, (upper, lower) ->
            composeRule.onNode(hasScrollAction()).performScrollToIndex(index)
            val upperTop = composeRule.onNodeWithText(upper).fetchSemanticsNode().positionInRoot.y
            val lowerTop = composeRule.onNodeWithText(lower).fetchSemanticsNode().positionInRoot.y
            assertTrue("$upper is above $lower", upperTop < lowerTop)
        }
        val pastEnd = runCatching { composeRule.onNode(hasScrollAction()).performScrollToIndex(rows.size) }
        assertTrue("no items after the footer", pastEnd.isFailure)
    }

    @Test
    fun titlesStartFromTheRightInRtl() {
        setContent()
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val title = composeRule.onNodeWithText(context.getString(R.string.pref_readme), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

        assertTrue(title.right > root.center.x)
        assertTrue(title.right <= root.right && title.left >= root.left)
    }

    @Test
    fun footerIsCenteredAndExact() {
        setContent()
        val text = "Whale by TDeepVision"
        assertVisible(text)
        val layouts = mutableListOf<TextLayoutResult>()
        val node = composeRule.onNodeWithText(text)
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

        val layout = layouts.single()
        assertEquals(ResolvedTextDirection.Ltr, layout.getParagraphDirection(0))
        val lineCenter = (layout.getLineLeft(0) + layout.getLineRight(0)) / 2
        assertEquals(layout.size.width / 2f, lineCenter, 2f)
    }

    @Test
    fun creditsRowOpensCredits() {
        var opened = 0
        setContent(onOpenCredits = { opened++ })
        val title = context.getString(R.string.pref_credits)
        scrollTo(title)
        composeRule.onNodeWithText(title).performClick()

        assertEquals(1, opened)
    }

    @Test
    fun linkRowsDoNotCrashWithoutAHandler() {
        val results = mutableListOf<Boolean>()
        setContent(onOpenUrl = { url -> results += launchUriSafely(url) { throw ActivityNotFoundException(it) } })
        listOf(
            R.string.pref_readme,
            R.string.pref_release,
            R.string.pref_github_issue,
            R.string.pref_sponsor,
            R.string.pref_x,
        ).forEach {
            val title = context.getString(it)
            scrollTo(title)
            composeRule.onNodeWithText(title).performClick()
        }

        assertEquals(List(5) { false }, results)
    }

    @Test
    fun autoUpdateRowTogglesTheSetting() {
        var auto by mutableStateOf(false)
        setContent(autoUpdate = { auto }, onAutoUpdateChange = { auto = it })

        val title = context.getString(R.string.pref_auto_update)
        scrollTo(title)
        composeRule.onNodeWithText(title).performClick()

        assertTrue(auto)
        composeRule.onNode(isToggleable()).assertIsOn()
    }

    @Test
    fun versionRowChecksForUpdatesAndShowsTheStatus() {
        var checks = 0
        setContent(updateStatus = UpdateStatus.UpToDate, onCheckForUpdate = { checks++ })

        val title = context.getString(R.string.pref_version)
        assertVisible("9.9.9-test\n" + context.getString(R.string.update_up_to_date))
        composeRule.onNodeWithText(title).performClick()

        assertEquals(1, checks)
    }

    @Test
    fun linkRowsOpenTheirUrls() {
        val opened = mutableListOf<String>()
        setContent(onOpenUrl = { opened += it })

        listOf(
            R.string.pref_readme,
            R.string.pref_release,
            R.string.pref_github_issue,
            R.string.pref_sponsor,
            R.string.pref_x,
        ).forEach { titleRes ->
            val title = context.getString(titleRes)
            scrollTo(title)
            composeRule.onNodeWithText(title).performClick()
        }

        assertEquals(
            listOf(
                AboutConfig.REPO_URL,
                AboutConfig.RELEASE_URL,
                AboutConfig.ISSUES_URL,
                AboutConfig.SPONSOR_URL,
                AboutConfig.X_URL,
            ),
            opened,
        )
    }

    private fun setContent(
        updateStatus: UpdateStatus = UpdateStatus.Idle,
        onCheckForUpdate: () -> Unit = {},
        autoUpdate: () -> Boolean = { false },
        onAutoUpdateChange: (Boolean) -> Unit = {},
        onOpenUrl: (String) -> Unit = {},
        onOpenCredits: () -> Unit = {},
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    AboutPageContent(
                        versionName = "9.9.9-test",
                        updateStatus = updateStatus,
                        autoUpdate = autoUpdate(),
                        onAutoUpdateChange = onAutoUpdateChange,
                        onOpenUrl = onOpenUrl,
                        onOpenCredits = onOpenCredits,
                        onCheckForUpdate = onCheckForUpdate,
                        onCopyVersion = {},
                        onNavigateBack = {},
                    )
                }
            }
        }
    }

    private fun assertVisible(text: String) {
        scrollTo(text)
        composeRule.onNodeWithText(text).performScrollTo().assertIsDisplayed()
    }

    private fun scrollTo(text: String) {
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText(text))
    }
}
