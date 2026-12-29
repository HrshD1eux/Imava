package com.hrshd1eux.imava.ui.common

/**
 * Centralized Compose test tag contract used across automated UI, accessibility,
 * multi-device layout, and end-to-end tests. Zero visual or runtime behavior impact.
 */
object ImavaTestTags {
    // Top-level Navigation
    const val NAV_BAR = "nav_bar"
    const val NAV_RAIL = "nav_rail"
    fun navTab(route: String) = "nav_tab_$route"

    // Screens
    const val SCREEN_PHOTOS = "screen_photos"
    const val SCREEN_ALBUMS = "screen_albums"
    const val SCREEN_SEARCH = "screen_search"
    const val SCREEN_SETTINGS = "screen_settings"
    const val SCREEN_DUPLICATE_FINDER = "screen_duplicate_finder"
    const val SCREEN_ABOUT_LEGAL = "screen_about_legal"
    const val SCREEN_PERMISSIONS = "screen_permissions"
    const val SCREEN_LICENSES = "screen_licenses"
    const val SCREEN_VAULT_SETUP = "screen_vault_setup"
    const val SCREEN_VAULT_SETTINGS = "screen_vault_settings"

    // Overlays
    const val OVERLAY_VIEWER = "overlay_viewer"
    const val OVERLAY_EDITOR = "overlay_editor"
    const val OVERLAY_COLLAGE = "overlay_collage"
    const val OVERLAY_COMPARE = "overlay_compare"
    const val OVERLAY_SLIDESHOW = "overlay_slideshow"
    const val OVERLAY_MEMORY_STORY = "overlay_memory_story"
    const val OVERLAY_STORAGE_DOCTOR = "overlay_storage_doctor"
    const val OVERLAY_APP_LOCK = "overlay_app_lock"

    // Timeline / Top Bar
    const val TIMELINE_GRID = "timeline_grid"
    const val TIMELINE_EMPTY = "timeline_empty"
    const val TIMELINE_SCRUBBER = "timeline_scrubber"
    const val TIMELINE_MORE_MENU = "timeline_more_menu"
    const val TIMELINE_EMPTY_TRASH_BTN = "timeline_empty_trash_btn"
    const val TIMELINE_SEARCH_BTN = "timeline_search_btn"
    const val TIMELINE_SORT_BTN = "timeline_sort_btn"
    fun chip(name: String) = "chip_$name"
    fun mediaTile(id: Long) = "media_tile_$id"
    fun albumCard(bucketId: Long) = "album_card_$bucketId"

    // Common Dialog Helpers
    const val DIALOG_CONFIRM = "dialog_confirm"
    const val DIALOG_CANCEL = "dialog_cancel"
    const val DIALOG_DISMISS = "dialog_dismiss"
    fun dialog(name: String) = "dialog_$name"
    fun menuItem(name: String) = "menu_item_$name"
    fun button(name: String) = "btn_$name"
    fun input(name: String) = "input_$name"
    fun toggle(name: String) = "toggle_$name"
}
