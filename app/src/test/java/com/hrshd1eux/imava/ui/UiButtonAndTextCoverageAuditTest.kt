package com.hrshd1eux.imava.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Automated, ruthless UI coverage auditor.
 * Scans every screen/dialog `.kt` file under `app/src/main/java/.../ui/` and reports:
 * 1. Exact button, AlertDialog, Dialog, ModalBottomSheet, DropdownMenu, MenuItem, and R.string.* counts
 * 2. Whether that UI file is referenced in any test file under `app/src/test/` or `app/src/androidTest/`
 * 3. Hard failure if ANY `R.string.*` key referenced anywhere in `ui/` is missing in `values/strings.xml`
 */
class UiButtonAndTextCoverageAuditTest {

    private fun findRepoRoot(): File {
        val candidates = listOf(File("."), File(".."))
        return candidates.firstOrNull { File(it, "app/src/main/java/com/hrshd1eux/imava/ui").isDirectory }
            ?: error("Could not locate repository root from ${File(".").absolutePath}")
    }

    private fun parseBaseStringKeys(stringsXml: File): Set<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stringsXml)
        val nodes = doc.getElementsByTagName("string")
        return buildSet {
            for (i in 0 until nodes.length) {
                nodes.item(i).attributes.getNamedItem("name")?.nodeValue?.let { add(it) }
            }
        }
    }

    @Test
    fun allUiReferencedStringResources_existInBaseStringsXml_andReportExactCoverageMatrix() {
        val root = findRepoRoot()
        val uiDir = File(root, "app/src/main/java/com/hrshd1eux/imava/ui")
        val testDirs = listOf(
            File(root, "app/src/test/java"),
            File(root, "app/src/androidTest/java")
        )
        val composableDeclRegex = Regex("""@Composable\s+(?:private\s+|internal\s+|public\s+)?fun\s+([A-Z][a-zA-Z0-9_]*)\s*\(""")
        val allTestSources = testDirs.flatMap { dir ->
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "kt" && it.name != "UiButtonAndTextCoverageAuditTest.kt" }
                .map { it.readText() }
                .toList()
        }
        val combinedTests = allTestSources.joinToString("\n")

        val baseKeys = parseBaseStringKeys(File(root, "app/src/main/res/values/strings.xml"))
        val missingKeys = mutableListOf<String>()
        val buttonRegex = Regex("""\b(Button|OutlinedButton|TextButton|FilledTonalButton|IconButton|FloatingActionButton|ExtendedFloatingActionButton|SmallFloatingActionButton)\s*\(""")
        val rStringRegex = Regex("""R\.string\.([a-zA-Z0-9_]+)""")
        val alertRegex = Regex("""\bAlertDialog\s*\(""")
        val dialogRegex = Regex("""\bDialog\s*\(""")
        val sheetRegex = Regex("""\bModalBottomSheet\s*\(""")
        val menuRegex = Regex("""\bDropdownMenu\s*\(""")
        val menuItemRegex = Regex("""\bDropdownMenuItem\s*\(""")

        var totalButtons = 0
        var coveredButtons = 0
        var totalPopups = 0
        var coveredPopups = 0
        val uncoveredFiles = mutableListOf<String>()
        val uiFiles = uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()

        for (file in uiFiles) {
            val rel = file.relativeTo(uiDir).path.replace('\\', '/')
            val content = file.readText()
            val btns = buttonRegex.findAll(content).count()
            val popups = alertRegex.findAll(content).count() +
                dialogRegex.findAll(content).count() +
                sheetRegex.findAll(content).count() +
                menuRegex.findAll(content).count()
            val menuItems = menuItemRegex.findAll(content).count()

            // Verify every R.string.* referenced in this UI file exists
            for (m in rStringRegex.findAll(content)) {
                val key = m.groupValues[1]
                if (key !in baseKeys) {
                    missingKeys.add("$rel -> R.string.$key")
                }
            }

            if (btns == 0 && popups == 0 && menuItems == 0) continue
            totalButtons += btns
            totalPopups += popups

            val symbol = file.nameWithoutExtension
            val declaredComposables = composableDeclRegex.findAll(content).map { it.groupValues[1] }.distinct().toList()
            val mountedComposables = declaredComposables.filter { name ->
                Regex("""\b${Regex.escape(name)}\s*\(""").containsMatchIn(combinedTests)
            }
            val isReferencedInTests = mountedComposables.isNotEmpty() ||
                Regex("""\b${Regex.escape(symbol)}\s*\(""").containsMatchIn(combinedTests)
            if (isReferencedInTests) {
                coveredButtons += btns
                coveredPopups += popups
            } else {
                uncoveredFiles.add("$rel (buttons=$btns, popups=$popups, menuItems=$menuItems, composables=${declaredComposables.joinToString("/")})")
            }
        }

        val btnPct = if (totalButtons > 0) (coveredButtons * 100.0 / totalButtons) else 100.0
        val popupPct = if (totalPopups > 0) (coveredPopups * 100.0 / totalPopups) else 100.0

        println("=== UI BUTTON & POPUP COVERAGE AUDIT ===")
        println("Buttons in test-mounted UI files: $coveredButtons / $totalButtons (${"%.1f".format(btnPct)}%)")
        println("Popups/Sheets/Menus in test-mounted UI files: $coveredPopups / $totalPopups (${"%.1f".format(popupPct)}%)")
        if (uncoveredFiles.isNotEmpty()) {
            println("UNCOVERED UI FILES (${uncoveredFiles.size}):")
            uncoveredFiles.forEach { println("  - $it") }
        } else {
            println("ALL UI files with buttons/popups are referenced in automated tests!")
        }

        assertTrue(
            "UI files reference missing R.string keys:\n${missingKeys.joinToString("\n")}",
            missingKeys.isEmpty()
        )
        assertTrue(
            "Expected >= 75% of buttons to reside in test-mounted UI files, got ${"%.1f".format(btnPct)}%.\nUncovered:\n${uncoveredFiles.joinToString("\n")}",
            btnPct >= 75.0
        )
    }
}
