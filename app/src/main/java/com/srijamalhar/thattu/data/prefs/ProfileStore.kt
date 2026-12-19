package com.srijamalhar.thattu.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.srijamalhar.thattu.core.rera.FlatDetails
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

private val Context.profile by preferencesDataStore(name = "profile")

/** The flat and the people in the letters, kept on the phone only. */
class ProfileStore(private val context: Context) {

    private object Keys {
        val OWNER = stringPreferencesKey("owner")
        val FLAT = stringPreferencesKey("flat")
        val PROJECT = stringPreferencesKey("project")
        val RERA_REG = stringPreferencesKey("rera_registration")
        val BUILDER = stringPreferencesKey("builder")
        val POSSESSION = stringPreferencesKey("possession_on")
        val MOVE_OUT_FROM = longPreferencesKey("move_out_from")
    }

    val details: Flow<FlatDetails> = context.profile.data.map { it.toDetails() }

    /** Possession date as yyyy-mm-dd, if the user has entered it. */
    val possessionOn: Flow<String?> = context.profile.data.map { it[Keys.POSSESSION] }

    /** When the tenant started the move-out scan; records before it belong to the move-in scan. */
    val moveOutFrom: Flow<Instant?> = context.profile.data.map { p -> p[Keys.MOVE_OUT_FROM]?.let(Instant::ofEpochMilli) }

    suspend fun setMoveOutFrom(at: Instant?) {
        context.profile.edit { p ->
            if (at != null) p[Keys.MOVE_OUT_FROM] = at.toEpochMilli() else p.remove(Keys.MOVE_OUT_FROM)
        }
    }

    suspend fun save(details: FlatDetails, possessionOn: String?) {
        context.profile.edit { p ->
            p[Keys.OWNER] = details.ownerName
            p[Keys.FLAT] = details.flat
            p[Keys.PROJECT] = details.project
            p[Keys.RERA_REG] = details.reraRegistration
            p[Keys.BUILDER] = details.builder
            if (possessionOn != null) p[Keys.POSSESSION] = possessionOn else p.remove(Keys.POSSESSION)
        }
    }

    private fun Preferences.toDetails() = FlatDetails(
        ownerName = this[Keys.OWNER] ?: "",
        flat = this[Keys.FLAT] ?: "",
        project = this[Keys.PROJECT] ?: "",
        reraRegistration = this[Keys.RERA_REG] ?: "",
        builder = this[Keys.BUILDER] ?: "",
    )
}
