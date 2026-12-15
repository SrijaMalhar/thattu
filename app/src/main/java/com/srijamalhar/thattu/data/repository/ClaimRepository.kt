package com.srijamalhar.thattu.data.repository

import com.srijamalhar.thattu.core.rera.DefectClaim
import com.srijamalhar.thattu.core.rera.RescanResult
import com.srijamalhar.thattu.data.db.ClaimDao
import com.srijamalhar.thattu.data.db.ClaimEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

data class StoredClaim(val id: Long, val claim: DefectClaim)

class ClaimRepository(private val dao: ClaimDao) {

    val latest: Flow<StoredClaim?> = dao.observeLatest().map { it?.toStored() }

    suspend fun serve(possessionOn: LocalDate, servedOn: LocalDate): Long =
        dao.insert(ClaimEntity(possessionOn = possessionOn.toString(), noticeServedOn = servedOn.toString()))

    suspend fun recordRescan(id: Long, result: RescanResult, on: LocalDate) {
        val row = dao.byId(id) ?: return
        dao.update(row.copy(rescan = result.name, rescanOn = on.toString()))
    }

    private fun ClaimEntity.toStored() = StoredClaim(
        id,
        DefectClaim(
            possessionOn = LocalDate.parse(possessionOn),
            noticeServedOn = LocalDate.parse(noticeServedOn),
            rescan = rescan?.let(RescanResult::valueOf),
            rescanOn = rescanOn?.let(LocalDate::parse),
        ),
    )
}
