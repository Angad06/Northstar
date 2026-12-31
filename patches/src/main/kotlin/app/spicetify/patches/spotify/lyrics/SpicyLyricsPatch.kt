package app.spicetify.patches.spotify.lyrics

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.spicetify.patches.spotify.settings.enableSetting
import app.spicetify.patches.spotify.settings.settingsPatch
import app.spicetify.patches.spotify.spotifyCompatibility

private const val DEFAULTS_CLASS = "Lapp/spicetify/extension/spotify/lyrics/SpicyLyricsDefaults;"

@Suppress("unused")
val spicyLyricsPatch = bytecodePatch(
    name = "Spicy EX lyrics",
    description = "Adds animated word/line-synced lyrics from AMLL TTML DB, LRCLIB, and optional SpicyLyrics.org " +
        "(with personal client key), featuring an AGSL mesh-gradient background, tap-to-seek, 30-day cache, " +
        "and a floating Lyrics button. Adapted from amarinne/spicy-ex (AGPL-3.0).",
    default = true,
) {
    compatibleWith(spotifyCompatibility)
    dependsOn(settingsPatch)

    val animatedBackground by booleanOption(
        key = "animatedBackground",
        default = true,
        title = "Animated shader background",
        description = "Use an AGSL animated mesh-gradient backdrop on Android 13+ (gradient fallback on older Android).",
        required = true,
    )

    val showFloatingPill by booleanOption(
        key = "showFloatingPill",
        default = true,
        title = "Floating Lyrics pill",
        description = "Show a quick-open Lyrics button on Spotify's main screen.",
        required = true,
    )

    val enableAmllTtml by booleanOption(
        key = "enableAmllTtml",
        default = true,
        title = "Enable AMLL TTML DB",
        description = "Fetch word/syllable-synced TTML lyrics by Spotify track ID.",
        required = true,
    )

    val enableLrclib by booleanOption(
        key = "enableLrclib",
        default = true,
        title = "Enable LRCLIB",
        description = "Fetch line-synced LRC and plain fallback lyrics with remaster/remix normalization.",
        required = true,
    )

    execute {
        val defaults = mutableClassDefBy(DEFAULTS_CLASS)
        defaults.replaceBoolReturn("defaultAnimatedBackground", animatedBackground != false)
        defaults.replaceBoolReturn("defaultShowFloatingPill", showFloatingPill != false)
        defaults.replaceBoolReturn("defaultEnableAmll", enableAmllTtml != false)
        defaults.replaceBoolReturn("defaultEnableLrclib", enableLrclib != false)

        enableSetting("spicyLyrics")
    }
}

private fun app.morphe.patcher.util.proxy.mutableTypes.MutableClass.replaceBoolReturn(
    methodName: String,
    value: Boolean,
) {
    val method = methods.single { it.name == methodName }
    method.replaceInstruction(0, "const/4 v0, ${if (value) 1 else 0}")
}
