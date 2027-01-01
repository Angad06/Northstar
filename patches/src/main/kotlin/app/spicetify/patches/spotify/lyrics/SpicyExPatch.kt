package app.spicetify.patches.spotify.lyrics

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.spicetify.patches.spotify.extensions.playerBridgePatch
import app.spicetify.patches.spotify.settings.enableSetting
import app.spicetify.patches.spotify.settings.settingsPatch
import app.spicetify.patches.spotify.spotifyCompatibility
import java.io.File

private const val ASSET_MANIFEST = "/spicyex/manifest.txt"
private const val TARGET_ASSET_DIR = "assets/spicyex"

private val spicyExResourcesPatch = resourcePatch {
    execute {
        val anchor = SpicyExPatchAnchor::class.java
        val manifestStream = anchor.getResourceAsStream(ASSET_MANIFEST)
            ?: error("Missing Spicy EX asset manifest: $ASSET_MANIFEST")
        val paths = manifestStream.bufferedReader().useLines { lines ->
            lines.map(String::trim).filter(String::isNotEmpty).toList()
        }
        val root = get(".")
        for (relPath in paths) {
            val resourcePath = "/spicyex/$relPath"
            val outFile = File(root, "$TARGET_ASSET_DIR/$relPath")
            outFile.parentFile?.mkdirs()
            val input = anchor.getResourceAsStream(resourcePath)
                ?: error("Missing Spicy EX bundled asset: $resourcePath")
            input.use { src ->
                outFile.outputStream().use { dst ->
                    src.copyTo(dst)
                }
            }
        }
    }
}

private object SpicyExPatchAnchor

@Suppress("unused")
val spicyExPatch = bytecodePatch(
    name = "Spicy EX lyrics",
    description = "Adds Spicy EX animated synced lyrics, Now Playing player cards (Live Lyric Card, Theater View, " +
        "Artwork Lyrics Overlay), animated Share Cards, 30+ AGSL Paper Shaders, multiple lyrics providers " +
        "(LRCLIB, AMLL, QQ Music, NetEase, SpicyLyrics.org, local TTML), offline/AI readings & translation. " +
        "Android Auto lyrics are not included because they require hooking a separate root/LSPosed app.",
    default = true,
) {
    compatibleWith(spotifyCompatibility)
    dependsOn(settingsPatch, playerBridgePatch, spicyExResourcesPatch)

    execute {
        enableSetting("spicyEx")
    }
}
