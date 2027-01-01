package app.spicetify.patches.spotify.navigation

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.stringOption
import app.spicetify.patches.spotify.settings.enableSetting
import app.spicetify.patches.spotify.settings.settingsPatch
import app.spicetify.patches.spotify.spotifyCompatibility

private const val DEFAULTS_CLASS = "Lapp/spicetify/extension/spotify/glass/SpotifyGlassDefaults;"

@Suppress("unused")
val liquidGlassNavBarPatch = bytecodePatch(
    name = "Liquid Glass navigation bar",
    description = "Replaces Spotify's bottom navigation bar with southstar21's floating iOS 26-style Liquid Glass, " +
        "Material 3 Expressive, or Solid bar with live blur, edge refraction, jelly physics, and the full Garage " +
        "editor — plus optional Liquid Glass styling everywhere across the mini-player bar, circular header buttons, " +
        "action pills, filter chips, and glossy accent play buttons. Automatically adapts to your active Spicetify theme.",
    default = true,
) {
    compatibleWith(spotifyCompatibility)
    dependsOn(settingsPatch)

    val barStyle by stringOption(
        key = "barStyle",
        default = "Liquid Glass",
        values = mapOf(
            "Liquid Glass" to "Liquid Glass",
            "Material 3 Expressive" to "Material 3 Expressive",
            "Solid" to "Solid",
        ),
        title = "Default bar style",
        description = "Initial style shown on first launch. You can switch anytime in Spicetify settings.",
        required = true,
    )

    val blurRadius by intOption(
        key = "blurRadius",
        default = 4,
        values = mapOf(
            "Clear" to 2,
            "Default" to 4,
            "Frosted" to 12,
        ),
        title = "Blur radius",
        description = "Blur applied to content behind the Liquid Glass bar, in dp.",
        required = true,
    ) { it!! in 0..40 }

    val refractionStrength by intOption(
        key = "refractionStrength",
        default = 60,
        values = mapOf(
            "Off" to 0,
            "Subtle" to 30,
            "Default" to 60,
            "Strong" to 100,
        ),
        title = "Refraction strength",
        description = "How strongly the glass edge bends content behind it (0-100, Android 13+).",
        required = true,
    ) { it!! in 0..100 }

    val southstar21Style by booleanOption(
        key = "southstar21Style",
        default = true,
        title = "southstar21 style",
        description = "Thicker glass with a wobbling jelly refraction drop when pressing or dragging tabs.",
        required = true,
    )

    val syncWithSpicetifyTheme by booleanOption(
        key = "syncWithSpicetifyTheme",
        default = true,
        title = "Match Spicetify theme",
        description = "Tint the navigation bar using your active Spicetify theme colors.",
        required = true,
    )

    val glassEverywhere by booleanOption(
        key = "glassEverywhere",
        default = true,
        title = "Liquid Glass everywhere",
        description = "Also apply Liquid Glass to the mini-player bar, circular header buttons, action pills, chips, and accent play buttons.",
        required = true,
    )

    execute {
        val styleIndex = when (barStyle) {
            "Solid" -> 0
            "Material 3 Expressive" -> 2
            else -> 1
        }
        val blur = blurRadius ?: 4
        val refraction = refractionStrength ?: 60
        val ss21 = if (southstar21Style == true) 1 else 0
        val syncTheme = if (syncWithSpicetifyTheme == true) 1 else 0
        val everywhere = if (glassEverywhere == true) 1 else 0

        val defaults = mutableClassDefBy(DEFAULTS_CLASS)
        defaults.replaceConstReturn("defaultStyle", styleIndex)
        defaults.replaceConstReturn("defaultBlurRadiusDp", blur)
        defaults.replaceConstReturn("defaultRefractionPercent", refraction)
        defaults.replaceConstReturn("defaultSouthstar21Style", ss21)
        defaults.replaceConstReturn("defaultSyncTheme", syncTheme)
        defaults.replaceConstReturn("defaultGlassEverywhere", everywhere)

        enableSetting("liquidGlassNavBar")
    }
}

private fun app.morphe.patcher.util.proxy.mutableTypes.MutableClass.replaceConstReturn(
    methodName: String,
    value: Int,
) {
    val method = methods.single { it.name == methodName }
    val instruction = if (value in -8..7) {
        "const/4 v0, $value"
    } else {
        "const/16 v0, $value"
    }
    method.replaceInstruction(0, instruction)
}
