package com.hrshd1eux.imava.testutil

/**
 * Device form-factor & accessibility profile matrix covering compact phones,
 * large font scale, standard phones, large phones, landscape short-height phones,
 * unfolded foldables (>= 600dp NavigationRail/dual-pane breakpoint), and tablets.
 */
data class DeviceProfile(
    val name: String,
    val widthDp: Int,
    val heightDp: Int,
    val densityDpi: Int = 420,
    val fontScale: Float = 1.0f,
    val isDark: Boolean = false,
    val localeTag: String = "en"
) {
    val isTabletOrRail: Boolean get() = widthDp >= 600

    companion object {
        val SMALL_PHONE = DeviceProfile("small_320x568", 320, 568, densityDpi = 320)
        val SMALL_PHONE_LARGE_FONT = DeviceProfile("small_320x568_font1.5", 320, 568, densityDpi = 320, fontScale = 1.5f)
        val STANDARD_PHONE = DeviceProfile("standard_360x800", 360, 800, densityDpi = 480)
        val LARGE_PHONE = DeviceProfile("large_412x915", 412, 915, densityDpi = 560)
        val PIXEL_6_PRO = DeviceProfile("pixel6pro_412x892", 412, 892, densityDpi = 560)
        val PHONE_LANDSCAPE = DeviceProfile("landscape_800x360", 800, 360, densityDpi = 480)
        val FOLDABLE_UNFOLDED = DeviceProfile("foldable_673x841", 673, 841, densityDpi = 420)
        val TABLET_PORTRAIT = DeviceProfile("tablet_port_800x1280", 800, 1280, densityDpi = 320)
        val TABLET_LANDSCAPE = DeviceProfile("tablet_land_1280x800", 1280, 800, densityDpi = 320)

        val ALL: List<DeviceProfile> = listOf(
            SMALL_PHONE,
            SMALL_PHONE_LARGE_FONT,
            STANDARD_PHONE,
            LARGE_PHONE,
            PIXEL_6_PRO,
            PHONE_LANDSCAPE,
            FOLDABLE_UNFOLDED,
            TABLET_PORTRAIT,
            TABLET_LANDSCAPE
        )

        val TORTURE_LOCALES: List<String> = listOf("en", "de", "fr", "ru", "es", "hi", "bn", "ta")
    }
}
