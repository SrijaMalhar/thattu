package com.srijamalhar.thattu.core.evidence

import java.security.MessageDigest

object EvidenceHash {
    /** Hash that starts every flat's chain. */
    val GENESIS: String = "0".repeat(64)

    fun of(record: EvidenceRecord): String = sha256Hex(CanonicalJson.encode(record).toByteArray(Charsets.UTF_8))

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

/**
 * Append-only list of records where each one carries the hash of the one before it.
 * Changing, removing or reordering any record breaks every link after it.
 */
class EvidenceChain(records: List<EvidenceRecord> = emptyList()) {

    private val items = records.toMutableList()

    val records: List<EvidenceRecord> get() = items.toList()

    /** Hash the next record must carry as its previousHash. */
    val head: String get() = items.lastOrNull()?.let(EvidenceHash::of) ?: EvidenceHash.GENESIS

    fun append(record: EvidenceRecord): String {
        require(record.previousHash == head) { "record ${record.id} does not follow the current head" }
        items += record
        return head
    }

    /** Index of the first record whose link is broken, or null when the whole chain holds. */
    fun firstBrokenLink(): Int? {
        var expected = EvidenceHash.GENESIS
        for ((i, r) in items.withIndex()) {
            if (r.previousHash != expected) return i
            expected = EvidenceHash.of(r)
        }
        return null
    }
}
