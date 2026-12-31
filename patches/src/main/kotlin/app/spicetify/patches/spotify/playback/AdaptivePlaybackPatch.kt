package app.spicetify.patches.spotify.playback

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.spicetify.patches.spotify.extensions.playerBridgePatch
import app.spicetify.patches.spotify.settings.enableSetting
import app.spicetify.patches.spotify.settings.settingsPatch
import app.spicetify.patches.spotify.spotifyCompatibility

private const val ADAPTIVE_CLASS = "Lapp/spicetify/extension/spotify/extensions/AdaptivePlayback;"

@Suppress("unused")
val adaptivePlaybackPatch = bytecodePatch(
    name = "Adaptive playback",
    description = "Pauses Spotify when media volume is turned to 0 (or muted) and automatically resumes " +
        "when you turn volume back up. Toggle anytime in Spicetify settings under Playback. " +
        "Changes apply immediately without restarting.",
    default = true,
) {
    compatibleWith(spotifyCompatibility)
    dependsOn(settingsPatch, playerBridgePatch)

    val enabledByDefault by booleanOption(
        key = "enabledByDefault",
        default = true,
        title = "Enabled by default",
        description = "Start with adaptive playback turned on. You can toggle it anytime in Spicetify settings.",
        required = true,
    )

    execute {
        val defaultValue = if (enabledByDefault == true) 1 else 0
        mutableClassDefBy(ADAPTIVE_CLASS).methods.single { it.name == "defaultEnabled" }
            .replaceInstruction(0, "const/4 v0, $defaultValue")
        enableSetting("adaptivePlayback")
    }
}
