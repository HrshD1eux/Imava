package com.hrshd1eux.imava.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringLocalizationVerificationTest {

    private val expectedLocaleFolders = listOf(
        "values",
        "values-es",
        "values-pt",
        "values-pt-rBR",
        "values-de",
        "values-ru",
        "values-fr",
        "values-hi",
        "values-bn",
        "values-mr",
        "values-te",
        "values-ta",
        "values-gu"
    )

    private fun getResDir(): File {
        val candidates = listOf(
            File("src/main/res"),
            File("app/src/main/res"),
            File("../app/src/main/res")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: throw IllegalStateException("Could not find res directory in: $candidates")
    }

    private fun parseStringKeys(file: File): Set<String> {
        val keys = mutableSetOf<String>()
        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(file)
        val stringNodes = doc.getElementsByTagName("string")
        for (i in 0 until stringNodes.length) {
            val node = stringNodes.item(i)
            val nameAttr = node.attributes.getNamedItem("name")?.nodeValue
            if (!nameAttr.isNullOrBlank()) {
                keys.add(nameAttr)
            }
        }
        return keys
    }

    @Test
    fun testAllThirteenLocalesExist() {
        val resDir = getResDir()
        for (folder in expectedLocaleFolders) {
            val xmlFile = File(resDir, "$folder/strings.xml")
            assertTrue("Expected strings.xml to exist in $folder", xmlFile.exists())
        }
    }

    @Test
    fun testAllPhase3KeysArePresentAcrossAllLocales() {
        val resDir = getResDir()
        val defaultFile = File(resDir, "values/strings.xml")
        val defaultKeys = parseStringKeys(defaultFile)
        assertTrue("Default strings.xml should not be empty", defaultKeys.isNotEmpty())

        val requiredPhase3Keys = listOf(
            "items_selected_format",
            "lock_vault_now",
            "lock_vault_now_desc",
            "vault_security_settings",
            "vault_security_settings_desc",
            "menu_compress_images",
            "menu_compress_images_desc",
            "menu_manage_tags",
            "menu_manage_tags_desc",
            "menu_move_copy",
            "menu_move_copy_desc",
            "menu_create_pdf",
            "menu_create_pdf_desc",
            "menu_clean_copy",
            "menu_clean_copy_desc",
            "menu_lossless_rotate",
            "menu_lossless_rotate_desc",
            "menu_collage",
            "menu_collage_desc",
            "menu_compare",
            "menu_compare_desc",
            "menu_slideshow",
            "menu_slideshow_desc",
            "menu_print",
            "menu_print_desc",
            "menu_shift_timestamp",
            "menu_shift_timestamp_desc",
            "share_dialog_title",
            "share_choose_privacy",
            "share_strip_all",
            "share_strip_all_desc",
            "share_fuzz_gps",
            "share_fuzz_gps_desc",
            "share_full_metadata",
            "share_full_metadata_desc",
            "vault_hide_dialog_title",
            "vault_hide_dialog_message",
            "action_continue",
            "vault_setup_required_title",
            "vault_setup_required_message",
            "vault_setup_button",
            "restore_items_confirm_title",
            "restore_items_confirm_message",
            "trash_items_confirm_title",
            "trash_items_confirm_message",
            "delete_permanently_confirm_title",
            "delete_permanently_confirm_message",
            "new_album",
            "create_and_select",
            "copy_to_album",
            "move_to_album",
            "rename_file",
            "new_file_name",
            "enter_name",
            "filename_invalid_characters",
            "extension_preserved_format",
            "batch_rename_title",
            "rename_mode_numbered",
            "rename_mode_date_prefix",
            "rename_mode_find_replace",
            "rename_prefix",
            "rename_start_counter",
            "rename_date_prefix_desc",
            "rename_find_text",
            "rename_replace_with",
            "rename_live_preview",
            "rename_all_format",
            "rename_more_files_format",
            "bulk_compress_title",
            "bulk_compress_photos_selected",
            "bulk_compress_skipped_videos",
            "bulk_compress_desc",
            "target_size_per_photo",
            "custom_target_kb",
            "compressing_progress_format",
            "compress_button_format",
            "bulk_tag_applying_to",
            "bulk_tag_desc",
            "add_custom_tag",
            "add_custom_tag_hint",
            "active_tags_format",
            "no_tags_yet",
            "suggested_tags_title",
            "apply_tags",
            "scrub_album_title",
            "scrubbing_album_format",
            "scrubbing_progress_format",
            "scrub_album_warning",
            "scrub_preserve_date",
            "scrub_preserve_date_desc",
            "scrub_irreversible_warning",
            "scrub_photos_action",
            "edit_date_time_title",
            "edit_date_time_desc",
            "shift_relative",
            "set_exact_date",
            "direction_forward",
            "direction_backward",
            "unit_days",
            "unit_hours",
            "unit_mins",
            "unit_year",
            "unit_month",
            "unit_day",
            "unit_hour",
            "unit_minute",
            "action_apply",
            "app_locked_title",
            "app_locked_desc",
            "app_unlock_button"
        )

        for (folder in expectedLocaleFolders) {
            val xmlFile = File(resDir, "$folder/strings.xml")
            val localeKeys = parseStringKeys(xmlFile)
            for (key in requiredPhase3Keys) {
                assertTrue("Key '$key' is missing in $folder/strings.xml", localeKeys.contains(key))
            }
        }
    }

    @Test
    fun testAllPhase2BatchProgressKeysArePresentAcrossAllLocales() {
        val resDir = getResDir()
        val requiredPhase2Keys = listOf(
            "emptying_trash",
            "moving_media",
            "copying_media",
            "deleting_media"
        )

        for (folder in expectedLocaleFolders) {
            val xmlFile = File(resDir, "$folder/strings.xml")
            val localeKeys = parseStringKeys(xmlFile)
            for (key in requiredPhase2Keys) {
                assertTrue("Key '$key' is missing in $folder/strings.xml", localeKeys.contains(key))
            }
        }
    }

    private fun parseStringEntries(file: File): Map<String, String> {
        val entries = linkedMapOf<String, String>()
        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(file)
        val stringNodes = doc.getElementsByTagName("string")
        for (i in 0 until stringNodes.length) {
            val node = stringNodes.item(i)
            val nameAttr = node.attributes.getNamedItem("name")?.nodeValue
            if (!nameAttr.isNullOrBlank()) {
                entries[nameAttr] = node.textContent.orEmpty()
            }
        }
        return entries
    }

    private fun countPlaceholders(text: String): Map<String, Int> {
        val regex = Regex("""%(?:\d+\$)?[-+# 0,(]*(?:\d+)?(?:\.\d+)?[sdfcboxXeEgGaAtT%]""")
        return regex.findAll(text)
            .map { it.value }
            .filter { it != "%%" }
            .groupingBy { it }
            .eachCount()
    }

    private data class StringEntry(
        val value: String,
        val formatted: Boolean
    )

    private fun parseStringEntriesFull(file: File): Map<String, StringEntry> {
        val entries = linkedMapOf<String, StringEntry>()
        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(file)
        val stringNodes = doc.getElementsByTagName("string")
        for (i in 0 until stringNodes.length) {
            val node = stringNodes.item(i)
            val nameAttr = node.attributes.getNamedItem("name")?.nodeValue
            val formattedAttr = node.attributes.getNamedItem("formatted")?.nodeValue
            if (!nameAttr.isNullOrBlank()) {
                entries[nameAttr] = StringEntry(
                    value = node.textContent.orEmpty(),
                    formatted = formattedAttr != "false"
                )
            }
        }
        return entries
    }

    private fun extractTypedPlaceholders(text: String): List<Pair<Int, Char>> {
        val regex = Regex("""%(?:(\d+)\$)?[-+# 0,(]*(?:\d+)?(?:\.\d+)?([a-zA-Z%])""")
        var sequential = 1
        val result = mutableListOf<Pair<Int, Char>>()
        for (m in regex.findAll(text)) {
            val conv = m.groupValues[2].single()
            if (conv == '%') continue
            val idx = m.groupValues[1].toIntOrNull() ?: sequential++
            result.add(idx to conv.lowercaseChar())
        }
        return result
    }

    private fun assertFormatsWithoutCrash(localeTag: String, key: String, entry: StringEntry) {
        if (!entry.formatted) return
        val text = entry.value
        val hasPercent = text.contains('%')
        if (!hasPercent) return
        val placeholders = extractTypedPlaceholders(text)
        val maxIdx = placeholders.maxOfOrNull { it.first } ?: 0
        if (maxIdx == 0 && !text.contains("%%")) {
            // Standalone '%' with formatted!=false crashes String.format and fails Android Lint!
            throw AssertionError("Invalid lone '%' in $localeTag key '$key': \"$text\" (escape %% or set formatted=\"false\")")
        }
        val args = Array<Any>(maxIdx) { pos ->
            val conv = placeholders.firstOrNull { it.first == pos + 1 }?.second ?: 's'
            when (conv) {
                'd', 'i', 'o', 'x' -> 42
                'f', 'e', 'g' -> 3.14
                'c' -> 'A'
                'b' -> true
                else -> "sample"
            }
        }
        val locale = java.util.Locale.forLanguageTag(localeTag.removePrefix("values-").replace("-r", "-"))
        try {
            String.format(locale, text, *args)
        } catch (e: Exception) {
            throw AssertionError("String.format failed in $localeTag key '$key': \"$text\" -> ${e.message}", e)
        }
    }

    @Test
    fun testAllStringKeysFormatSafelyWithRealJavaFormatterAcrossAllLocales() {
        val resDir = getResDir()
        val baseEntries = parseStringEntriesFull(File(resDir, "values/strings.xml"))
        assertTrue("Expected base strings.xml to be populated", baseEntries.isNotEmpty())

        for ((key, entry) in baseEntries) {
            assertTrue("Base key '$key' must not be blank", entry.value.isNotBlank())
            assertFormatsWithoutCrash("values", key, entry)
        }

        for (folder in expectedLocaleFolders.drop(1)) {
            val localeEntries = parseStringEntriesFull(File(resDir, "$folder/strings.xml"))
            for ((key, entry) in localeEntries) {
                assertFormatsWithoutCrash(folder, key, entry)
            }
        }
    }

    @Test
    fun testAllStringKeysExistAndMatchPlaceholdersAcrossAllLocales() {
        val resDir = getResDir()
        val baseEntries = parseStringEntries(File(resDir, "values/strings.xml"))
        assertTrue("Expected base strings.xml to be populated", baseEntries.isNotEmpty())

        for ((key, value) in baseEntries) {
            assertTrue("Base key '$key' must not be blank", value.isNotBlank())
        }

        for (folder in expectedLocaleFolders.drop(1)) {
            val localeEntries = parseStringEntries(File(resDir, "$folder/strings.xml"))
            val missing = baseEntries.keys - localeEntries.keys
            val extra = localeEntries.keys - baseEntries.keys
            assertTrue("Missing keys in $folder/strings.xml: $missing", missing.isEmpty())
            assertTrue("Unexpected extra keys in $folder/strings.xml: $extra", extra.isEmpty())

            for ((key, baseValue) in baseEntries) {
                val locValue = localeEntries.getValue(key)
                assertTrue("Blank translation for '$key' in $folder/strings.xml", locValue.isNotBlank())
                assertEquals(
                    "Format placeholder mismatch for '$key' in $folder/strings.xml",
                    countPlaceholders(baseValue),
                    countPlaceholders(locValue)
                )
            }
        }
    }
}
