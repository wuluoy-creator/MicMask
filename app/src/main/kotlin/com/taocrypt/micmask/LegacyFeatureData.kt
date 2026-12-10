package com.taocrypt.micmask

import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/** Data from removed features that can still exist after an upgrade or in an older backup. */
internal object LegacyFeatureData {
    const val OLD_TARGETS = "qqInjectTarget"
    const val LIVE_TARGETS = "live_targets"
    val notificationChannels = listOf("micmask_link", "micmask_floating")

    private val oldKeys = setOf(
        OLD_TARGETS, "fx", "live_mode", "voice_tab", "pitch_gain", "pitch_semis", "grid_layout",
        "packsOff", "qqAutoSend", "qqHeadsetMode", "qqInjectMode", "routeMigrated", "ai_index_cap",
    )
    private val oldPrefixes = listOf("fx_", "ai_postfx", "user_presets_", "link_", "ts_", "sfx_", "tts", "float_")

    fun obsoletePreference(file: String, key: String): Boolean = when (file) {
        "micmask", "live" -> key in oldKeys || oldPrefixes.any { key.startsWith(it) }
        "ui" -> key.startsWith("fold_link_") || key.startsWith("fold_sfx_")
        else -> false
    }

    fun targetsToMigrate(values: Map<String, *>): String? =
        if (LIVE_TARGETS in values) null else values[OLD_TARGETS] as? String

    private val privatePaths = listOf(
        "sounds", "tts", "tts_ref", "tts_library", "output/tts", "ext/tts", "plugins/tailscale",
        "logs/tailscale-plugin.log", "logs/tailscale-stderr.log", "qq_pending.txt",
    )
    private val debugFiles = listOf(
        "TTSAUTORUN", "tts_text.txt", "tts_emo.txt", "tts_seed.txt", "tts_threads.txt", "tts_uipath.txt",
        "LOOPTEST", "looptest_result.txt", "qq_dump.txt",
    )

    fun removeFiles(filesDir: File, cacheDir: File, externalDirs: List<File>): List<String> {
        val paths = privatePaths.map { File(filesDir, it) } +
            externalDirs.flatMap { dir -> (privatePaths + debugFiles).map { File(dir, it) } } +
            listOf("tailscale", "share-import", "selftest.pcm").map { File(cacheDir, it) } +
            cacheDir.listFiles().orEmpty().filter { file ->
                val name = file.name
                name.startsWith("sfx_") || name.startsWith("mim3_") ||
                    (name.startsWith("in_") && name.endsWith(".mim3")) ||
                    (name.startsWith("inject_") && name.endsWith(".pcm"))
            }
        return paths.distinct().mapNotNull { path ->
            runCatching { deleteTree(path.toPath()) }.exceptionOrNull()?.let { path.name }
        }
    }

    private fun deleteTree(path: Path) {
        if (Files.notExists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return
        Files.walkFileTree(path, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.deleteIfExists(file)
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, error: IOException?): FileVisitResult {
                if (error != null) throw error
                Files.deleteIfExists(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }
}
