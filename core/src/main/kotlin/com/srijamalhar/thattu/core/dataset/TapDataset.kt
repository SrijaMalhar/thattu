package com.srijamalhar.thattu.core.dataset

import java.time.LocalDate

enum class TapLabel(val folder: String) { SOLID("solid"), HOLLOW("hollow") }

/** One saved recording, as the protocol names it: <floor>_<room>_<tile>_<date>.wav under data/<label>/. */
data class RecordingInfo(val label: TapLabel, val floor: String, val room: String, val tile: String, val date: LocalDate, val taps: Int) {
    val fileName: String get() = "${slug(floor)}_${slug(room)}_${slug(tile)}_$date.wav"
    val path: String get() = "${label.folder}/$fileName"

    companion object {
        /** Lower-case letters, digits and hyphens only, so names survive every file system and the underscore split. */
        fun slug(text: String): String =
            text.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "unnamed" }

        /** Reads a saved path back; null for anything that is not a recording. */
        fun parse(path: String, taps: Int = 0): RecordingInfo? {
            val parts = path.split('/')
            if (parts.size != 2 || !parts[1].endsWith(".wav")) return null
            val label = TapLabel.entries.firstOrNull { it.folder == parts[0] } ?: return null
            val fields = parts[1].removeSuffix(".wav").split('_')
            if (fields.size < 4) return null
            val date = runCatching { LocalDate.parse(fields.last()) }.getOrNull() ?: return null
            return RecordingInfo(label, fields[0], fields[1], fields.subList(2, fields.size - 1).joinToString("_"), date, taps)
        }
    }
}

/** How far the dataset is from the protocol's minimum: 20 recordings per label across 3 or more floor types. */
data class DatasetProgress(val solid: Int, val hollow: Int, val floorTypes: Set<String>) {
    val ready: Boolean get() = solid >= MIN_PER_LABEL && hollow >= MIN_PER_LABEL && floorTypes.size >= MIN_FLOOR_TYPES

    /** What to record next, in plain words, or null once the minimum is met. */
    val next: String?
        get() = when {
            ready -> null
            floorTypes.size < MIN_FLOOR_TYPES -> "Record on ${MIN_FLOOR_TYPES - floorTypes.size} more floor type(s)."
            solid < hollow -> "Record ${MIN_PER_LABEL - solid} more solid tile(s)."
            else -> "Record ${MIN_PER_LABEL - hollow} more hollow tile(s)."
        }

    companion object {
        const val MIN_PER_LABEL = 20
        const val MIN_FLOOR_TYPES = 3

        fun of(recordings: List<RecordingInfo>) = DatasetProgress(
            solid = recordings.count { it.label == TapLabel.SOLID },
            hollow = recordings.count { it.label == TapLabel.HOLLOW },
            floorTypes = recordings.map { RecordingInfo.slug(it.floor) }.toSet(),
        )
    }
}
