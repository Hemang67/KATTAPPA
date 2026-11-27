package com.kattappa.assistant.core.data.alias

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "app_alias")
data class AppAliasEntity(@PrimaryKey val alias: String, val packageName: String, val label: String)

@Entity(tableName = "contact_alias")
data class ContactAliasEntity(
    @PrimaryKey val alias: String,
    val lookupKey: String,
    val displayName: String,
    val phoneNumber: String?,
)

@Dao
interface AliasDao {
    @Query("SELECT * FROM app_alias ORDER BY alias")
    suspend fun apps(): List<AppAliasEntity>

    @Query("SELECT * FROM contact_alias ORDER BY alias")
    suspend fun contacts(): List<ContactAliasEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AppAliasEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ContactAliasEntity)

    @Query("DELETE FROM app_alias WHERE alias = :alias")
    suspend fun deleteApp(alias: String)

    @Query("DELETE FROM contact_alias WHERE alias = :alias")
    suspend fun deleteContact(alias: String)
}

/** `aliases.db`: the names the owner taught KATTAPPA. Contains no contact data beyond a lookup key. */
@Database(entities = [AppAliasEntity::class, ContactAliasEntity::class], version = 1, exportSchema = false)
abstract class AliasDatabase : RoomDatabase() {
    abstract fun dao(): AliasDao
}
