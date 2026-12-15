package com.srijamalhar.thattu.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [EvidenceEntity::class, ClaimEntity::class], version = 1, exportSchema = false)
abstract class ThattuDatabase : RoomDatabase() {
    abstract fun evidence(): EvidenceDao
    abstract fun claims(): ClaimDao

    companion object {
        fun create(context: Context): ThattuDatabase =
            Room.databaseBuilder(context, ThattuDatabase::class.java, "thattu.db").build()
    }
}
