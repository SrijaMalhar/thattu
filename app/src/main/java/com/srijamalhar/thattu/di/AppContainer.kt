package com.srijamalhar.thattu.di

import android.content.Context
import android.os.Build
import com.srijamalhar.thattu.core.inspection.RoomType
import com.srijamalhar.thattu.core.model.LinearTapModel
import com.srijamalhar.thattu.data.dataset.DatasetStore
import com.srijamalhar.thattu.data.db.ThattuDatabase
import com.srijamalhar.thattu.data.prefs.ProfileStore
import com.srijamalhar.thattu.data.repository.ClaimRepository
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.platform.audio.MicSource
import com.srijamalhar.thattu.platform.security.KeystoreSigner
import com.srijamalhar.thattu.platform.perf.PerfMonitor
import com.srijamalhar.thattu.platform.sensors.GravitySensor
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The room a guided inspection is walking through, and when it started. */
data class ActiveInspection(val room: RoomType, val startedAt: Instant = Instant.now().truncatedTo(ChronoUnit.SECONDS))

/** Creates long-lived objects once and hands them to view models. */
class AppContainer(val context: Context) {

    /** Set by the guided flow; each instrument opens already pointed at this room. */
    val inspection = MutableStateFlow<ActiveInspection?>(null)

    /** Battery, heat and inference cost of the current inspection (the cost-of-truth meter). */
    val perf: PerfMonitor by lazy { PerfMonitor(context) }

    val database: ThattuDatabase by lazy { ThattuDatabase.create(context) }

    val mic: MicSource by lazy { MicSource(context) }

    val gravity: GravitySensor by lazy { GravitySensor(context) }

    val signer: KeystoreSigner by lazy { KeystoreSigner() }

    /** Trained tap model from ml/, if one has been bundled as assets/tap_model.json; otherwise the calibrated baseline is used. */
    val tapModel: LinearTapModel? by lazy {
        runCatching {
            context.assets.open("tap_model.json").bufferedReader().use { LinearTapModel.fromJson(it.readText()) }
        }.getOrNull()
    }

    val device: String = "${Build.MANUFACTURER} ${Build.MODEL}"

    val appVersion: String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "dev"

    val claims: ClaimRepository by lazy { ClaimRepository(database.claims()) }

    val profile: ProfileStore by lazy { ProfileStore(context) }

    /** Labelled tap recordings collected for training the tap model. */
    val dataset: DatasetStore by lazy { DatasetStore(context) }

    val evidence: EvidenceRepository by lazy {
        EvidenceRepository(database.evidence(), signer, device, appVersion)
    }
}
