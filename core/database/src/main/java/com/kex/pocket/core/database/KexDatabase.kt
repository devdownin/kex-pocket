package com.kex.pocket.core.database

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.kex.pocket.core.model.KexEnvironment
import com.kex.pocket.core.model.UserRole
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.kexDataStore by preferencesDataStore(name = "kex_pocket_prefs")

@Entity(tableName = "cached_snapshots")
data class CachedSnapshotEntity(
    @PrimaryKey val cacheKey: String,
    val environmentCode: String,
    val payloadJson: String,
    val serverTimestampEpochMs: Long,
    val fetchedAtEpochMs: Long
)

@Dao
interface SnapshotCacheDao {
    @Query("SELECT * FROM cached_snapshots WHERE cacheKey = :key LIMIT 1")
    suspend fun get(key: String): CachedSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedSnapshotEntity)

    @Query("DELETE FROM cached_snapshots WHERE environmentCode = :envCode")
    suspend fun clearForEnvironment(envCode: String)

    @Query("DELETE FROM cached_snapshots WHERE fetchedAtEpochMs < :cutoffEpochMs")
    suspend fun purgeOlderThan(cutoffEpochMs: Long)
}

@Database(
    entities = [CachedSnapshotEntity::class],
    version = 1,
    exportSchema = false
)
abstract class KexDatabase : RoomDatabase() {
    abstract fun snapshotCacheDao(): SnapshotCacheDao
}

data class UserPreferences(
    val environment: KexEnvironment = KexEnvironment.PROD_EU_WEST,
    val darkTheme: Boolean = true,
    val simulatedOffline: Boolean = false,
    val userRole: UserRole = UserRole.SRE_ADMIN
)

@Singleton
class UserPreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ENVIRONMENT = stringPreferencesKey("environment")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val SIMULATED_OFFLINE = booleanPreferencesKey("simulated_offline")
        val USER_ROLE = stringPreferencesKey("user_role")
    }

    val preferences: Flow<UserPreferences> = context.kexDataStore.data.map { prefs ->
        UserPreferences(
            environment = prefs[Keys.ENVIRONMENT]?.let { code ->
                KexEnvironment.entries.firstOrNull { it.code == code }
            } ?: KexEnvironment.PROD_EU_WEST,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            simulatedOffline = prefs[Keys.SIMULATED_OFFLINE] ?: false,
            userRole = prefs[Keys.USER_ROLE]?.let { name ->
                UserRole.entries.firstOrNull { it.name == name }
            } ?: UserRole.SRE_ADMIN
        )
    }

    suspend fun setEnvironment(environment: KexEnvironment) {
        context.kexDataStore.edit { it[Keys.ENVIRONMENT] = environment.code }
    }

    suspend fun setDarkTheme(darkTheme: Boolean) {
        context.kexDataStore.edit { it[Keys.DARK_THEME] = darkTheme }
    }

    suspend fun setSimulatedOffline(offline: Boolean) {
        context.kexDataStore.edit { it[Keys.SIMULATED_OFFLINE] = offline }
    }

    suspend fun setUserRole(role: UserRole) {
        context.kexDataStore.edit { it[Keys.USER_ROLE] = role.name }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideKexDatabase(@ApplicationContext context: Context): KexDatabase =
        Room.databaseBuilder(context, KexDatabase::class.java, "kex_pocket.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideSnapshotCacheDao(db: KexDatabase): SnapshotCacheDao = db.snapshotCacheDao()
}
