package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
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
import com.example.BuildConfig
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.clavioPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "clavio_user_preferences"
)

data class BackendConfig(
    val customSupabaseUrl: String = "",
    val customSupabaseAnonKey: String = "",
    val customGeminiApiKey: String = ""
) {
    private fun String.cleanConfiguredValue(): String {
        val trimmed = trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("YOUR_", ignoreCase = true)) return ""
        if (trimmed.endsWith("_DEFAULT_VALUE", ignoreCase = true)) return ""
        return trimmed
    }

    val effectiveSupabaseUrl: String
        get() = customSupabaseUrl.cleanConfiguredValue()
            .ifBlank { BuildConfig.SUPABASE_URL.cleanConfiguredValue() }
            .trimEnd('/')

    val effectiveSupabaseAnonKey: String
        get() = customSupabaseAnonKey.cleanConfiguredValue()
            .ifBlank { BuildConfig.SUPABASE_ANON_KEY.cleanConfiguredValue() }

    val effectiveGeminiApiKey: String
        get() = customGeminiApiKey.cleanConfiguredValue()
            .ifBlank { BuildConfig.GEMINI_API_KEY.cleanConfiguredValue() }

    val isSupabaseConfigured: Boolean
        get() = effectiveSupabaseUrl.startsWith("https://", ignoreCase = true) &&
            effectiveSupabaseUrl.length > 12 &&
            effectiveSupabaseAnonKey.length >= 20

    val isGeminiConfigured: Boolean
        get() = effectiveGeminiApiKey.length >= 16

    val hasBuildConfigSupabase: Boolean
        get() = BuildConfig.SUPABASE_URL.cleanConfiguredValue().startsWith("https://", ignoreCase = true) &&
            BuildConfig.SUPABASE_ANON_KEY.cleanConfiguredValue().length >= 20

    val hasBuildConfigGemini: Boolean
        get() = BuildConfig.GEMINI_API_KEY.cleanConfiguredValue().length >= 16
}

class PreferencesRepository(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val guestModeKey = booleanPreferencesKey("is_guest_mode")
    private val supabaseUrlKey = stringPreferencesKey("custom_supabase_url")
    private val supabaseAnonKeyKey = stringPreferencesKey("custom_supabase_anon_key")
    private val geminiApiKeyKey = stringPreferencesKey("custom_gemini_api_key")

    val themeMode: Flow<ThemeMode> = context.clavioPrefsDataStore.data.map { prefs ->
        val saved = prefs[themeModeKey]
        ThemeMode.entries.firstOrNull { it.name == saved } ?: ThemeMode.SYSTEM
    }

    val isGuestMode: Flow<Boolean> = context.clavioPrefsDataStore.data.map { prefs ->
        prefs[guestModeKey] ?: false
    }

    val backendConfig: Flow<BackendConfig> = context.clavioPrefsDataStore.data.map { prefs ->
        BackendConfig(
            customSupabaseUrl = prefs[supabaseUrlKey].orEmpty(),
            customSupabaseAnonKey = prefs[supabaseAnonKeyKey].orEmpty(),
            customGeminiApiKey = prefs[geminiApiKeyKey].orEmpty()
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.clavioPrefsDataStore.edit { prefs ->
            prefs[themeModeKey] = mode.name
        }
    }

    suspend fun setGuestMode(enabled: Boolean) {
        context.clavioPrefsDataStore.edit { prefs ->
            prefs[guestModeKey] = enabled
        }
    }

    suspend fun saveBackendOverrides(
        supabaseUrl: String,
        supabaseAnonKey: String,
        geminiApiKey: String
    ) {
        context.clavioPrefsDataStore.edit { prefs ->
            prefs[supabaseUrlKey] = supabaseUrl.trim().trimEnd('/')
            prefs[supabaseAnonKeyKey] = supabaseAnonKey.trim()
            prefs[geminiApiKeyKey] = geminiApiKey.trim()
        }
    }

    suspend fun clearBackendOverrides() {
        context.clavioPrefsDataStore.edit { prefs ->
            prefs.remove(supabaseUrlKey)
            prefs.remove(supabaseAnonKeyKey)
            prefs.remove(geminiApiKeyKey)
        }
    }
}

@Entity(tableName = "cached_study_notes")
data class CachedNoteEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val subject: String,
    val semester: String,
    val content: String,
    val keyFormulas: String,
    val pdfUri: String?,
    val pdfDisplayName: String?,
    val aiSummary: String?,
    val cachedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface LocalStudyDao {
    @Query("SELECT * FROM cached_study_notes WHERE userId = :userId ORDER BY cachedAtMillis DESC")
    fun observeCachedNotes(userId: String): Flow<List<CachedNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotes(notes: List<CachedNoteEntity>)

    @Query("DELETE FROM cached_study_notes WHERE userId = :userId")
    suspend fun clearUserNotes(userId: String)
}

@Database(
    entities = [CachedNoteEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ClavioLocalDatabase : RoomDatabase() {
    abstract fun localStudyDao(): LocalStudyDao

    companion object {
        @Volatile
        private var INSTANCE: ClavioLocalDatabase? = null

        fun getInstance(context: Context): ClavioLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClavioLocalDatabase::class.java,
                    "clavio_local_cache.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
