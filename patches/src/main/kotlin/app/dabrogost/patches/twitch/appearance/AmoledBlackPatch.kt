package app.dabrogost.patches.twitch.appearance

import app.dabrogost.patches.shared.Constants.TWITCH_COMPATIBILITY
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.resourcePatch
import java.security.MessageDigest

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

        patchReactNativeBundle(get("assets/index.android.bundle", copy = true))
    }
}

// Twitch's React Native screens (home, settings, chat, login, dialogs) take their colors from
// hex strings in the Hermes bytecode string table, not from Android resources. Same-length
// in-place replacement keeps every offset valid; only the trailing SHA-1 needs refreshing.
private val reactNativeSurfaceColors = listOf("#0e0e10", "#18181b", "#1f1f23", "#26262c")

private fun patchReactNativeBundle(bundle: java.io.File) {
    if (!bundle.isFile) {
        throw PatchException("Could not find Twitch's React Native bundle")
    }

    val data = bundle.readBytes()
    val replacement = "#000000".toByteArray(Charsets.US_ASCII)
    var replaced = 0

    fun isHex(b: Byte): Boolean {
        val c = b.toInt().toChar()
        return c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
    }

    for (color in reactNativeSurfaceColors) {
        val needle = color.toByteArray(Charsets.US_ASCII)
        var i = 0
        while (i <= data.size - needle.size) {
            var match = true
            for (j in needle.indices) {
                if (data[i + j].toInt().toChar().lowercaseChar() != needle[j].toInt().toChar()) {
                    match = false
                    break
                }
            }
            val end = i + needle.size
            if (match && (end >= data.size || !isHex(data[end]))) {
                replacement.copyInto(data, i)
                replaced++
                i = end
            } else {
                i++
            }
        }
    }

    if (replaced == 0) {
        throw PatchException("Found no surface colors in Twitch's React Native bundle")
    }

    // Hermes bytecode ends with a SHA-1 of everything before it.
    val hashOffset = data.size - 20
    MessageDigest.getInstance("SHA-1").digest(data.copyOfRange(0, hashOffset))
        .copyInto(data, hashOffset)
    bundle.writeBytes(data)
}