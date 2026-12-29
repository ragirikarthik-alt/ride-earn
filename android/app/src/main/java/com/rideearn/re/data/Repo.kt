package com.rideearn.re.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.rideearn.re.logic.Stats
import com.rideearn.re.logic.shiftDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime

@Dao
interface ShiftDao {
    @Query("SELECT * FROM shifts ORDER BY date") fun all(): Flow<List<Shift>>
    @Upsert suspend fun put(shift: Shift)
    @Upsert suspend fun putAll(shifts: List<Shift>)
    @Query("DELETE FROM shifts") suspend fun clear()
    @Query("DELETE FROM shifts WHERE date = :date") suspend fun delete(date: String)
}

@Database(entities = [Shift::class], version = 1)
abstract class Db : RoomDatabase() { abstract fun shifts(): ShiftDao }

private val Context.store by preferencesDataStore("settings")
private val KEY = stringPreferencesKey("settings_json")

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true; prettyPrint = true }

class Repo(private val context: Context) {
    private val dao = Room.databaseBuilder(context, Db::class.java, "rideearn.db").build().shifts()

    val shifts: Flow<List<Shift>> = dao.all()
    val settings: Flow<Settings> = context.store.data
        .map { p -> p[KEY].decode() }
        .distinctUntilChanged()

    private fun String?.decode() = this?.let { runCatching { AppJson.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings()

    suspend fun edit(change: (Settings) -> Settings) {
        context.store.edit { it[KEY] = AppJson.encodeToString(Settings.serializer(), change(it[KEY].decode())) }
    }

    suspend fun put(shift: Shift) = dao.put(shift)
    suspend fun putAll(shifts: List<Shift>) = dao.putAll(shifts)
    suspend fun clearShifts() = dao.clear()
    suspend fun delete(date: LocalDate) = dao.delete(date.toString())

    fun stats(): Flow<Stats> = combine(shifts, settings) { all, s -> Stats(all, s, shiftDate(LocalDateTime.now(), s.cutoffMinute)) }
    suspend fun statsNow(): Stats = stats().first()
}
