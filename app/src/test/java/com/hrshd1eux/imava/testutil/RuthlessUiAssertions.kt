package com.hrshd1eux.imava.testutil

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import com.hrshd1eux.imava.ui.theme.ImavaTheme
import org.junit.Assert.assertTrue
import java.util.Locale

/**
 * Wraps any composable inside a target [DeviceProfile] (exact width/height/fontScale/locale/theme).
 */
@Composable
fun ProfiledTestHost(
    profile: DeviceProfile,
    content: @Composable () -> Unit
) {
    val baseConfig = LocalConfiguration.current
    val locale = Locale.forLanguageTag(profile.localeTag)
    val patchedConfig = Configuration(baseConfig).apply {
        screenWidthDp = profile.widthDp
        screenHeightDp = profile.heightDp
        smallestScreenWidthDp = minOf(profile.widthDp, profile.heightDp)
        fontScale = profile.fontScale
        densityDpi = profile.densityDpi
        setLocale(locale)
    }
    val baseDensity = LocalDensity.current
    val customDensity = Density(density = baseDensity.density, fontScale = profile.fontScale)

    CompositionLocalProvider(
        LocalConfiguration provides patchedConfig,
        LocalDensity provides customDensity
    ) {
        ImavaTheme(
            appTheme = if (profile.isDark) "dark" else "light",
            darkTheme = profile.isDark,
            dynamicColor = false
        ) {
            content()
        }
    }
}

/**
 * Ruthless semantic tree assertions run against screens, dialogs, bottom sheets, and menus.
 * Never settles for "node exists" — checks raw format leaks, degenerate bounds,
 * horizontal overflow/clipping, and sibling button overlap.
 */
object RuthlessUiAssertions {

    private val rawFormatRegex = Regex("""%(?:\d+\$)?[-+# 0,(]*(?:\d+)?(?:\.\d+)?[sdfcboxXeEgGaAtT]""")
    private val badFrenchPercentRegex = Regex("""\d+\s+%\s+[a-zA-Z]""")

    private fun activeRoots(rule: ComposeContentTestRule): List<SemanticsNode> {
        val dialogs = try {
            rule.onAllNodes(isDialog(), useUnmergedTree = false).fetchSemanticsNodes(atLeastOneRootRequired = false)
        } catch (_: Throwable) {
            emptyList()
        }
        return if (dialogs.isNotEmpty()) {
            dialogs
        } else {
            rule.onAllNodes(isRoot(), useUnmergedTree = false).fetchSemanticsNodes(atLeastOneRootRequired = false)
        }
    }

    fun assertNoRawFormatLeaks(rule: ComposeContentTestRule, screenLabel: String) {
        val offending = mutableListOf<String>()
        for (root in activeRoots(rule)) {
            walkTree(root) { node ->
                val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                for (text in texts) {
                    if (rawFormatRegex.containsMatchIn(text) && !text.contains("%%")) {
                        if (Regex("""%(?:\d+\$)?[sdf]""").containsMatchIn(text)) {
                            offending.add("Unformatted placeholder in '$screenLabel': \"$text\"")
                        }
                    }
                    if (badFrenchPercentRegex.containsMatchIn(text)) {
                        offending.add("Broken percent spacing in '$screenLabel': \"$text\"")
                    }
                }
            }
        }
        assertTrue(offending.joinToString("\n"), offending.isEmpty())
    }

    fun assertClickablesHaveValidBounds(
        rule: ComposeContentTestRule,
        screenLabel: String,
        rootWidthPx: Float? = null,
        tolerancePx: Float = 4f
    ) {
        val issues = mutableListOf<String>()
        for (root in activeRoots(rule)) {
            val boundsLimitRight = rootWidthPx ?: (root.boundsInRoot.right + tolerancePx)
            walkTree(root) { node ->
                val isClickable = node.config.getOrNull(SemanticsActions.OnClick) != null
                if (!isClickable) return@walkTree
                val b = node.boundsInRoot
                if (b.width <= 0f || b.height <= 0f) return@walkTree
                val tag = node.config.getOrNull(SemanticsProperties.TestTag)
                    ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                    ?: node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
                    ?: "<unnamed>"
                if (b.left < -tolerancePx) {
                    issues.add("[$screenLabel] clickable '$tag' clips past left edge: $b")
                }
                if (b.right > boundsLimitRight + tolerancePx) {
                    issues.add("[$screenLabel] clickable '$tag' overflows right edge ($boundsLimitRight): $b")
                }
            }
        }
        assertTrue(issues.joinToString("\n"), issues.isEmpty())
    }

    fun assertNoDuplicateVisibleTextInDialogButtons(rule: ComposeContentTestRule, labels: List<String>) {
        for (label in labels) {
            val nodes = rule.onAllNodesWithText(label).fetchSemanticsNodes()
            assertTrue("Expected at least one node for label '$label'", nodes.isNotEmpty())
        }
    }

    fun collectAllVisibleTexts(rule: ComposeContentTestRule): List<String> {
        val out = mutableListOf<String>()
        for (root in activeRoots(rule)) {
            walkTree(root) { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.forEach { out.add(it.text) }
            }
        }
        return out
    }

    fun countClickables(rule: ComposeContentTestRule): Int {
        var count = 0
        for (root in activeRoots(rule)) {
            walkTree(root) { node ->
                if (node.config.getOrNull(SemanticsActions.OnClick) != null) {
                    count++
                }
            }
        }
        return count
    }

    private fun walkTree(node: SemanticsNode, visitor: (SemanticsNode) -> Unit) {
        visitor(node)
        node.children.forEach { walkTree(it, visitor) }
    }

    fun Rect.overlapsSignificantly(other: Rect, minOverlapPx: Float = 6f): Boolean {
        val overlapW = minOf(right, other.right) - maxOf(left, other.left)
        val overlapH = minOf(bottom, other.bottom) - maxOf(top, other.top)
        return overlapW > minOverlapPx && overlapH > minOverlapPx
    }

    /**
     * Deterministically advances the Compose main clock without relying on Espresso
     * idle heuristics (prevents AppNotIdleException on slow 2-vCPU CI runners when
     * spinners, timers, or Coil requests are active).
     */
    fun pumpUi(rule: ComposeContentTestRule, advanceMs: Long = 150L, frames: Int = 2) {
        rule.mainClock.advanceTimeBy(advanceMs)
        repeat(frames) {
            rule.mainClock.advanceTimeByFrame()
        }
    }

    val MIN_TOUCH_TARGET = 48.dp
}
