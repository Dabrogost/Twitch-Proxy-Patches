package app.dabrogost.patches.twitch.appearance

import app.dabrogost.patches.shared.Constants.TWITCH_COMPATIBILITY
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.resourcePatch

private val darkSurfaceColors = listOf(
    "hinted_grey_1",
    "hinted_grey_2",
    "hinted_grey_3",
    "hinted_grey_4",
)

// Material 3 dark surface tokens used by dialogs, sheets and menus. Skipped if absent.
private val optionalDarkSurfaceColors = listOf(
    "m3_sys_color_dark_background",
    "m3_sys_color_dark_surface",
    "m3_sys_color_dark_surface_dim",
    "m3_sys_color_dark_surface_bright",
    "m3_sys_color_dark_surface_container",
    "m3_sys_color_dark_surface_container_high",
    "m3_sys_color_dark_surface_container_highest",
    "m3_sys_color_dark_surface_container_low",
    "m3_sys_color_dark_surface_container_lowest",
)

@Suppress("unused")
val twitchAmoledBlackPatch = resourcePatch(
    name = "Twitch AMOLED Black",
    description = "Replaces Twitch's dark gray base and elevated surfaces with pure black.",
    default = true,
) {
    compatibleWith(TWITCH_COMPATIBILITY)

    execute {
        val colorsFile = get("res/values/colors.xml", copy = true)
        if (!colorsFile.isFile) {
            throw PatchException("Could not find Twitch's color resources")
        }

        var xml = colorsFile.readText()
        for (colorName in darkSurfaceColors + optionalDarkSurfaceColors) {
            val colorEntry = Regex(
                "(<color\\s+name=\"${Regex.escape(colorName)}\"[^>]*>)(.*?)(</color>)",
                setOf(RegexOption.DOT_MATCHES_ALL),
            )
            val matches = colorEntry.findAll(xml).toList()
            if (matches.isEmpty() && colorName in optionalDarkSurfaceColors) continue
            if (matches.size != 1) {
                throw PatchException(
                    "Expected one dark color resource '$colorName', found ${matches.size}",
                )
            }
            xml = colorEntry.replace(xml) { match ->
                "${match.groupValues[1]}#000000${match.groupValues[3]}"
            }
        }
        colorsFile.writeText(xml)
    }
}
