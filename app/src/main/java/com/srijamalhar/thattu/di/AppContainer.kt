package com.srijamalhar.thattu.di

import android.content.Context
import android.os.Build
import com.srijamalhar.thattu.core.model.LinearTapModel
import com.srijamalhar.thattu.data.dataset.DatasetStore
import com.srijamalhar.thattu.data.db.ThattuDatabase
import com.srijamalhar.thattu.data.prefs.ProfileStore
import com.srijamalhar.thattu.data.repository.ClaimRepository
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.platform.audio.MicSource
import com.srijamalhar.thattu.platform.security.KeystoreSigner
import com.srijamalhar.thattu.platform.sensors.GravitySensor

/** Creates long-lived objects once and hands them to view models. */
class AppContainer(val context: Context) {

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
