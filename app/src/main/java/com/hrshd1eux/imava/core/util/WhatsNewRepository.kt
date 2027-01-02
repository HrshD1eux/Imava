package com.hrshd1eux.imava.core.util

import com.hrshd1eux.imava.R

enum class WhatsNewCategory(val label: String, val iconChar: String) {
    SECURITY("Security & Privacy", "🛡️"),
    PERFORMANCE("Performance", "⚡"),
    STORAGE("Storage & Sync", "💾"),
    FEATURES("Features & UX", "✨"),
    FIXES("Bug Fixes", "🛠️")
}

data class WhatsNewItem(
    val titleRes: Int,
    val descRes: Int,
    val category: WhatsNewCategory
)

data class VersionRelease(
    val version: String,
    val isCurrent: Boolean = false,
    val items: List<WhatsNewItem>
)

object WhatsNewRepository {

    fun sanitizeVersion(version: String): String {
        return version.trim().substringBefore("-").substringBefore("+")
    }

    val CURRENT_VERSION_NAME: String
        get() = try {
            sanitizeVersion(com.hrshd1eux.imava.BuildConfig.VERSION_NAME).ifBlank { "1.1.147" }
        } catch (_: Throwable) {
            "1.1.147"
        }

    fun getReleases(currentVersion: String = CURRENT_VERSION_NAME): List<VersionRelease> {
        val v0 = sanitizeVersion(currentVersion).ifBlank { "1.1.147" }
        val v1 = getPreviousVersion(v0, 1)
        val v2 = getPreviousVersion(v0, 2)

        return listOf(
            VersionRelease(
                version = v0,
                isCurrent = true,
                items = getItemsForVersion(v0)
            ),
            VersionRelease(
                version = v1,
                isCurrent = false,
                items = getItemsForVersion(v1)
            ),
            VersionRelease(
                version = v2,
                isCurrent = false,
                items = getItemsForVersion(v2)
            )
        )
    }

    fun getPreviousVersion(version: String, stepsBack: Int): String {
        val clean = sanitizeVersion(version)
        val regex = Regex("""^(\d+\.\d+\.)(\d+)$""")
        val match = regex.matchEntire(clean)
        return if (match != null) {
            val prefix = match.groupValues[1]
            val patch = match.groupValues[2].toIntOrNull() ?: 0
            val prevPatch = maxOf(0, patch - stepsBack)
            "$prefix$prevPatch"
        } else {
            clean
        }
    }

    fun getItemsForVersion(version: String): List<WhatsNewItem> {
        val clean = sanitizeVersion(version)
        val patch = clean.substringAfterLast(".").toIntOrNull() ?: 0
        return when {
            patch >= 153 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v153_vault_coil_fix_title,
                    descRes = R.string.wn_v153_vault_coil_fix_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v153_responsive_progress_bar_title,
                    descRes = R.string.wn_v153_responsive_progress_bar_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v153_locked_album_paths_title,
                    descRes = R.string.wn_v153_locked_album_paths_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v153_e2e_vault_tests_title,
                    descRes = R.string.wn_v153_e2e_vault_tests_desc,
                    category = WhatsNewCategory.PERFORMANCE
                )
            )
            patch == 152 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v152_fast_movie_purge_title,
                    descRes = R.string.wn_v152_fast_movie_purge_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v152_scoped_purge_fix_title,
                    descRes = R.string.wn_v152_scoped_purge_fix_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v152_delete_progress_toast_title,
                    descRes = R.string.wn_v152_delete_progress_toast_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v152_trash_tests_title,
                    descRes = R.string.wn_v152_trash_tests_desc,
                    category = WhatsNewCategory.SECURITY
                )
            )
            patch == 151 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v151_editor_confirm_pano_title,
                    descRes = R.string.wn_v151_editor_confirm_pano_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v151_drop_ui_history_title,
                    descRes = R.string.wn_v151_drop_ui_history_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v151_vault_integrity_title,
                    descRes = R.string.wn_v151_vault_integrity_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v151_trash_albums_date_title,
                    descRes = R.string.wn_v151_trash_albums_date_desc,
                    category = WhatsNewCategory.PERFORMANCE
                )
            )
            patch == 150 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v150_tag_paging_fix_title,
                    descRes = R.string.wn_v150_tag_paging_fix_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v150_tag_delete_rename_title,
                    descRes = R.string.wn_v150_tag_delete_rename_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v150_data_safety_hardening_title,
                    descRes = R.string.wn_v150_data_safety_hardening_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v150_test_coverage_expansion_title,
                    descRes = R.string.wn_v150_test_coverage_expansion_desc,
                    category = WhatsNewCategory.PERFORMANCE
                )
            )
            patch == 149 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v149_viewer_editor_matrix_title,
                    descRes = R.string.wn_v149_viewer_editor_matrix_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v149_ui_test_stability_title,
                    descRes = R.string.wn_v149_ui_test_stability_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v149_string_audit_title,
                    descRes = R.string.wn_v149_string_audit_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v149_test_tags_wiring_title,
                    descRes = R.string.wn_v149_test_tags_wiring_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 148 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v148_audit_data_safety_title,
                    descRes = R.string.wn_v148_audit_data_safety_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v148_paging_db_stability_title,
                    descRes = R.string.wn_v148_paging_db_stability_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v148_vault_drop_fixes_title,
                    descRes = R.string.wn_v148_vault_drop_fixes_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v148_test_suite_lint_title,
                    descRes = R.string.wn_v148_test_suite_lint_desc,
                    category = WhatsNewCategory.FEATURES
                )
            )
            patch == 147 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v147_video_hours_format_title,
                    descRes = R.string.wn_v147_video_hours_format_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v147_trim_dialog_hours_title,
                    descRes = R.string.wn_v147_trim_dialog_hours_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v147_single_line_badge_title,
                    descRes = R.string.wn_v147_single_line_badge_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v147_duration_tests_title,
                    descRes = R.string.wn_v147_duration_tests_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 146 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v146_paging_parity_title,
                    descRes = R.string.wn_v146_paging_parity_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v146_thumbnail_cancel_title,
                    descRes = R.string.wn_v146_thumbnail_cancel_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v146_viewer_back_scroll_title,
                    descRes = R.string.wn_v146_viewer_back_scroll_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v146_regression_tests_title,
                    descRes = R.string.wn_v146_regression_tests_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 145 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v145_smooth_grid_perf_title,
                    descRes = R.string.wn_v145_smooth_grid_perf_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v145_drag_select_fix_title,
                    descRes = R.string.wn_v145_drag_select_fix_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v145_temp_move_recovery_title,
                    descRes = R.string.wn_v145_temp_move_recovery_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v145_legal_disclaimer_title,
                    descRes = R.string.wn_v145_legal_disclaimer_desc,
                    category = WhatsNewCategory.SECURITY
                )
            )
            patch == 144 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v144_full_storage_scan_title,
                    descRes = R.string.wn_v144_full_storage_scan_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v144_thumbdata_carving_title,
                    descRes = R.string.wn_v144_thumbdata_carving_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v144_image_only_recovery_title,
                    descRes = R.string.wn_v144_image_only_recovery_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v144_carving_tests_l10n_title,
                    descRes = R.string.wn_v144_carving_tests_l10n_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 143 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v143_recovery_scanner_title,
                    descRes = R.string.wn_v143_recovery_scanner_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v143_recovery_dialog_previews_title,
                    descRes = R.string.wn_v143_recovery_dialog_previews_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v143_move_out_quick_dest_title,
                    descRes = R.string.wn_v143_move_out_quick_dest_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v143_recovery_tests_title,
                    descRes = R.string.wn_v143_recovery_tests_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 142 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v142_scoped_move_safety_title,
                    descRes = R.string.wn_v142_scoped_move_safety_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v142_lost_media_recovery_title,
                    descRes = R.string.wn_v142_lost_media_recovery_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v142_instant_empty_states_title,
                    descRes = R.string.wn_v142_instant_empty_states_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v142_move_rollback_and_tests_title,
                    descRes = R.string.wn_v142_move_rollback_and_tests_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 141 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v141_vault_backup_and_share_title,
                    descRes = R.string.wn_v141_vault_backup_and_share_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v141_video_trim_gif_title,
                    descRes = R.string.wn_v141_video_trim_gif_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v141_gestures_and_viewer_title,
                    descRes = R.string.wn_v141_gestures_and_viewer_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v141_webdav_tofu_perf_title,
                    descRes = R.string.wn_v141_webdav_tofu_perf_desc,
                    category = WhatsNewCategory.STORAGE
                )
            )
            patch == 140 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v140_whatsapp_sharing_title,
                    descRes = R.string.wn_v140_whatsapp_sharing_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v140_delete_toast_clarity_title,
                    descRes = R.string.wn_v140_delete_toast_clarity_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v140_rounded_icons_empty_states_title,
                    descRes = R.string.wn_v140_rounded_icons_empty_states_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v140_emoji_cleanup_and_tests_title,
                    descRes = R.string.wn_v140_emoji_cleanup_and_tests_desc,
                    category = WhatsNewCategory.SECURITY
                )
            )
            patch == 139 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v139_nominatim_tap_title,
                    descRes = R.string.wn_v139_nominatim_tap_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v139_notifications_lazy_title,
                    descRes = R.string.wn_v139_notifications_lazy_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v139_editor_save_feedback_title,
                    descRes = R.string.wn_v139_editor_save_feedback_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v139_viewer_and_perm_cleanup_title,
                    descRes = R.string.wn_v139_viewer_and_perm_cleanup_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 138 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v138_repro_builds_title,
                    descRes = R.string.wn_v138_repro_builds_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v138_dual_flavor_ci_title,
                    descRes = R.string.wn_v138_dual_flavor_ci_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v138_updater_asset_filter_title,
                    descRes = R.string.wn_v138_updater_asset_filter_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v138_fdroid_sync_v138_title,
                    descRes = R.string.wn_v138_fdroid_sync_v138_desc,
                    category = WhatsNewCategory.STORAGE
                )
            )
            patch == 137 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v137_title_branding_title,
                    descRes = R.string.wn_v137_title_branding_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v137_fdroid_manifest_sync_title,
                    descRes = R.string.wn_v137_fdroid_manifest_sync_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v137_ci_flavors_title,
                    descRes = R.string.wn_v137_ci_flavors_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v137_changelog_parity_title,
                    descRes = R.string.wn_v137_changelog_parity_desc,
                    category = WhatsNewCategory.STORAGE
                )
            )
            patch == 136 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v136_fdroid_flavor_title,
                    descRes = R.string.wn_v136_fdroid_flavor_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v136_dep_info_privacy_title,
                    descRes = R.string.wn_v136_dep_info_privacy_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v136_build_hygiene_title,
                    descRes = R.string.wn_v136_build_hygiene_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v136_fastlane_docs_title,
                    descRes = R.string.wn_v136_fastlane_docs_desc,
                    category = WhatsNewCategory.STORAGE
                )
            )
            patch == 135 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v135_docs_banner_title,
                    descRes = R.string.wn_v135_docs_banner_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v135_repo_hygiene_title,
                    descRes = R.string.wn_v135_repo_hygiene_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v135_release_sync_title,
                    descRes = R.string.wn_v135_release_sync_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v135_boot_scan_stability_title,
                    descRes = R.string.wn_v135_boot_scan_stability_desc,
                    category = WhatsNewCategory.PERFORMANCE
                )
            )
            patch == 134 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v134_on_demand_scan_title,
                    descRes = R.string.wn_v134_on_demand_scan_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v134_smart_timestamp_gating_title,
                    descRes = R.string.wn_v134_smart_timestamp_gating_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v134_zero_io_boot_title,
                    descRes = R.string.wn_v134_zero_io_boot_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v134_albums_quick_scan_title,
                    descRes = R.string.wn_v134_albums_quick_scan_desc,
                    category = WhatsNewCategory.FEATURES
                )
            )
            patch == 133 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v133_room_db_persistence_title,
                    descRes = R.string.wn_v133_room_db_persistence_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v133_zero_rescan_boot_title,
                    descRes = R.string.wn_v133_zero_rescan_boot_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v133_database_migration_v11_title,
                    descRes = R.string.wn_v133_database_migration_v11_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v133_lazy_deletion_sync_title,
                    descRes = R.string.wn_v133_lazy_deletion_sync_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 132 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v132_ghost_thumb_purger_title,
                    descRes = R.string.wn_v132_ghost_thumb_purger_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v132_target_app_discovery_title,
                    descRes = R.string.wn_v132_target_app_discovery_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v132_delete_resurrection_fix_title,
                    descRes = R.string.wn_v132_delete_resurrection_fix_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v132_cache_init_perf_title,
                    descRes = R.string.wn_v132_cache_init_perf_desc,
                    category = WhatsNewCategory.PERFORMANCE
                )
            )
            patch == 131 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v131_nomedia_accuracy_title,
                    descRes = R.string.wn_v131_nomedia_accuracy_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v131_instant_hidden_title,
                    descRes = R.string.wn_v131_instant_hidden_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v131_broad_format_title,
                    descRes = R.string.wn_v131_broad_format_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v131_perf_optimization_title,
                    descRes = R.string.wn_v131_perf_optimization_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 130 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v129_whats_new_rule_title,
                    descRes = R.string.wn_v129_whats_new_rule_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v129_audit_hook_title,
                    descRes = R.string.wn_v129_audit_hook_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v129_lang_parity_title,
                    descRes = R.string.wn_v129_lang_parity_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v129_unit_test_title,
                    descRes = R.string.wn_v129_unit_test_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 129 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v128_deepscan_persist_title,
                    descRes = R.string.wn_v128_deepscan_persist_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v128_lowend_perf_title,
                    descRes = R.string.wn_v128_lowend_perf_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v128_btree_index_title,
                    descRes = R.string.wn_v128_btree_index_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v128_album_streamline_title,
                    descRes = R.string.wn_v128_album_streamline_desc,
                    category = WhatsNewCategory.FEATURES
                )
            )
            patch == 128 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v127_reload_loop_title,
                    descRes = R.string.wn_v127_reload_loop_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v127_sql_index_title,
                    descRes = R.string.wn_v127_sql_index_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v127_memory_cache_title,
                    descRes = R.string.wn_v127_memory_cache_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v127_album_stall_title,
                    descRes = R.string.wn_v127_album_stall_desc,
                    category = WhatsNewCategory.PERFORMANCE
                )
            )
            patch in 124..127 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v125_autobackup_title,
                    descRes = R.string.wn_v125_autobackup_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v125_restore_prompt_title,
                    descRes = R.string.wn_v125_restore_prompt_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v125_video_share_title,
                    descRes = R.string.wn_v125_video_share_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v125_instant_timeline_title,
                    descRes = R.string.wn_v125_instant_timeline_desc,
                    category = WhatsNewCategory.PERFORMANCE
                )
            )
            patch == 123 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v123_adaptive_title,
                    descRes = R.string.wn_v123_adaptive_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v120_drop_history_title,
                    descRes = R.string.wn_v120_drop_history_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v121_updater_title,
                    descRes = R.string.wn_v121_updater_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v121_perm_title,
                    descRes = R.string.wn_v121_perm_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 122 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v120_drop_history_title,
                    descRes = R.string.wn_v120_drop_history_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v121_whats_new_title,
                    descRes = R.string.wn_v121_whats_new_desc,
                    category = WhatsNewCategory.FEATURES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v121_updater_title,
                    descRes = R.string.wn_v121_updater_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v121_perm_title,
                    descRes = R.string.wn_v121_perm_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            patch == 121 || patch == 120 -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v120_keystore_title,
                    descRes = R.string.wn_v120_keystore_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v120_vault_iso_title,
                    descRes = R.string.wn_v120_vault_iso_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v120_shake_title,
                    descRes = R.string.wn_v120_shake_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v120_drop_limit_title,
                    descRes = R.string.wn_v120_drop_limit_desc,
                    category = WhatsNewCategory.SECURITY
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v120_trash_title,
                    descRes = R.string.wn_v120_trash_desc,
                    category = WhatsNewCategory.STORAGE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v120_dup_title,
                    descRes = R.string.wn_v120_dup_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v120_zoom_title,
                    descRes = R.string.wn_v120_zoom_desc,
                    category = WhatsNewCategory.PERFORMANCE
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v120_stealth_title,
                    descRes = R.string.wn_v120_stealth_desc,
                    category = WhatsNewCategory.FIXES
                )
            )
            else -> listOf(
                WhatsNewItem(
                    titleRes = R.string.wn_v119_vault_cache_title,
                    descRes = R.string.wn_v119_vault_cache_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v119_decoy_loading_title,
                    descRes = R.string.wn_v119_decoy_loading_desc,
                    category = WhatsNewCategory.FIXES
                ),
                WhatsNewItem(
                    titleRes = R.string.wn_v119_atomic_delete_title,
                    descRes = R.string.wn_v119_atomic_delete_desc,
                    category = WhatsNewCategory.SECURITY
                )
            )
        }
    }
}
