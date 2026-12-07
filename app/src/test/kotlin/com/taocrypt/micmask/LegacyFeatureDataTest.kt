package com.taocrypt.micmask

import java.io.File
import java.nio.file.Files
import org.junit.Test

class LegacyFeatureDataTest {
    @Test
    fun removesOnlyOwnedLegacyFiles() {
        val root = Files.createTempDirectory("legacy-feature-data").toFile()
        try {
            val files = File(root, "files")
            val external = File(root, "external")
            val cache = File(root, "cache")
            val retired = listOf(File(files, "sounds/custom/audio.pcm"), File(files, "plugins/tailscale/state/node"),
                File(external, "tts_library/item.wav"), File(external, "tts/.ortcache/weights.ort"),
                File(external, "output/tts/debug.wav"), File(external, "qq_pending.txt"), File(cache, "sfx_123.mp3"))
            val retained = listOf(File(files, "models/voice.onnx"), File(files, "voiceprint/voiceprint.bin"),
                File(external, "recordings/input.wav"), File(external, "output/result.wav"), File(cache, "previews/source.wav"),
                File(root, "Music/MicMask/export.wav"))
            (retired + retained).forEach { it.parentFile!!.mkdirs(); it.writeText("sample") }
            check(LegacyFeatureData.removeFiles(files, cache, listOf(external)).isEmpty())
            check(retired.none { it.exists() })
            check(retained.all { it.readText() == "sample" })
            check(LegacyFeatureData.removeFiles(files, cache, listOf(external)).isEmpty())
        } finally { root.deleteRecursively() }
    }

    @Test
    fun migratesTheManualTargetsOnlyWhenNeeded() {
        check(LegacyFeatureData.targetsToMigrate(mapOf("qqInjectTarget" to "")) == "")
        check(LegacyFeatureData.targetsToMigrate(mapOf("qqInjectTarget" to "old", "live_targets" to "current")) == null)
        check(LegacyFeatureData.obsoletePreference("micmask", "qqInjectTarget"))
        check(!LegacyFeatureData.obsoletePreference("micmask", "scope_auto"))
        check(!LegacyFeatureData.obsoletePreference("micmask", "self_ok"))
    }
}
