package com.srijamalhar.thattu.data.dataset

import android.content.Context
import com.srijamalhar.thattu.core.dataset.RecordingInfo
import com.srijamalhar.thattu.core.dataset.TapLabel
import com.srijamalhar.thattu.core.dataset.WavFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Labelled tap recordings for training, laid out the way ml/thattu_ml/dataset.py reads them:
 * dataset/<label>/<floor>_<room>_<tile>_<date>.wav, with an optional .txt note beside each one.
 * Kept in app storage; nothing leaves the phone until the user shares the zip.
 */
class DatasetStore(private val context: Context) {

    private val root: File get() = File(context.filesDir, "dataset")

    suspend fun list(): List<RecordingInfo> = withContext(Dispatchers.IO) {
        TapLabel.entries.flatMap { label ->
            File(root, label.folder).listFiles { f -> f.extension == "wav" }.orEmpty()
                .sortedBy { it.lastModified() }
                .mapNotNull { RecordingInfo.parse("${label.folder}/${it.name}") }
        }
    }

    /** Saves a recording; a second recording of the same tile on the same day gets a numbered tile name. */
    suspend fun save(info: RecordingInfo, samples: FloatArray, sampleRate: Int, note: String): RecordingInfo = withContext(Dispatchers.IO) {
        var named = info
        var n = 2
        while (File(root, named.path).exists()) named = info.copy(tile = "${RecordingInfo.slug(info.tile)}-${n++}")
        val file = File(root, named.path)
        file.parentFile?.mkdirs()
        file.writeBytes(WavFile.encode(samples, sampleRate))
        if (note.isNotBlank()) File(file.parentFile, file.nameWithoutExtension + ".txt").writeText(note.trim() + "\n")
        named
    }

    suspend fun delete(info: RecordingInfo) = withContext(Dispatchers.IO) {
        val file = File(root, info.path)
        file.delete()
        File(file.parentFile, file.nameWithoutExtension + ".txt").delete()
    }

    /** Zips everything as data/<label>/... so it unpacks straight into ml/data for training. */
    suspend fun exportZip(): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val zip = File(dir, "thattu-taps-${LocalDate.now()}.zip")
        ZipOutputStream(zip.outputStream().buffered()).use { out ->
            root.walkTopDown().filter { it.isFile }.forEach { f ->
                out.putNextEntry(ZipEntry("data/" + f.relativeTo(root).invariantSeparatorsPath))
                f.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
        }
        zip
    }
}
