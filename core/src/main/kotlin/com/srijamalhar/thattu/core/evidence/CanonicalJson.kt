package com.srijamalhar.thattu.core.evidence

/**
 * Deterministic JSON for hashing: keys sorted, no whitespace, fixed number formatting.
 * The same record always produces the same bytes on every device.
 */
object CanonicalJson {

    fun encode(record: EvidenceRecord): String = obj(
        "app_version" to str(record.appVersion),
        "calibration" to (record.calibration?.let(::str) ?: "null"),
        "captured_at" to str(record.capturedAt.toString()),
        "defect_confidence" to num(record.defectConfidence),
        "device" to str(record.device),
        "id" to str(record.id),
        "kind" to str(record.kind.name),
        "location" to str(record.location),
        "measurement" to (record.measurement?.let { obj("unit" to str(it.unit), "value" to num(it.value)) } ?: "null"),
        "measurement_confidence" to num(record.measurementConfidence),
        "media_sha256" to record.mediaSha256.joinToString(",", "[", "]") { str(it) },
        "method" to str(record.method),
        "previous_hash" to str(record.previousHash),
        "room" to str(record.room),
    )

    private fun obj(vararg fields: Pair<String, String>): String =
        fields.sortedBy { it.first }.joinToString(",", "{", "}") { (k, v) -> "${str(k)}:$v" }

    /** Numbers are written with up to six decimals and no trailing zeros, independent of locale. */
    internal fun num(x: Double): String {
        require(x.isFinite()) { "evidence numbers must be finite" }
        val rounded = java.math.BigDecimal(x).setScale(6, java.math.RoundingMode.HALF_EVEN).stripTrailingZeros()
        return if (rounded.signum() == 0) "0" else rounded.toPlainString()
    }

    internal fun str(s: String): String {
        val sb = StringBuilder(s.length + 2).append('"')
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append(String.format(java.util.Locale.ROOT, "\\u%04x", c.code))
                else -> sb.append(c)
            }
        }
        return sb.append('"').toString()
    }
}
