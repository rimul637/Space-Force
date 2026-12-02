package com.spaceforce.shooter

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.spaceProgress by preferencesDataStore(
    name = "campaign",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

internal class Progress(context: Context) {
    private val store = context.applicationContext.spaceProgress
    private val unlocked = intPreferencesKey("unlocked")
    private val rewards = intPreferencesKey("rewards")
    private val selected = intPreferencesKey("selected")
    private val owned = intPreferencesKey("ships")
    private val music = booleanPreferencesKey("music")
    private val sound = booleanPreferencesKey("sound")
    private val training = booleanPreferencesKey("training")
    private val stars = List(50) { intPreferencesKey("stars_$it") }
    private val scores = List(50) { intPreferencesKey("score_$it") }
    private val upgrades = List(8) { ship -> List(4) { intPreferencesKey("ship_${ship}_upgrade_$it") } }

    data class State(
        val unlocked: Int = 1, val rewards: Int = 0, val selected: Int = 0, val owned: Int = 1,
        val music: Boolean = true, val sound: Boolean = true, val training: Boolean = false,
        val stars: List<Int> = List(50) { 0 }, val scores: List<Int> = List(50) { 0 },
        val upgrades: List<List<Int>> = List(8) { List(4) { 0 } }
    ) {
        fun owns(ship: Int) = owned and (1 shl ship) != 0
    }

    val state = store.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }.map { p ->
        State(p[unlocked] ?: 1, p[rewards] ?: 0, p[selected] ?: 0, p[owned] ?: 1,
            p[music] ?: true, p[sound] ?: true, p[training] ?: false,
            stars.map { p[it] ?: 0 }, scores.map { p[it] ?: 0 },
            upgrades.map { row -> row.map { p[it] ?: 0 } })
    }

    suspend fun changeMusic() = toggle(music)
    suspend fun changeSound() = toggle(sound)
    private suspend fun toggle(key: Preferences.Key<Boolean>) {
        store.edit { it[key] = !(it[key] ?: true) }
    }

    suspend fun complete(level: Int, rating: Int, score: Int, reward: Int) {
        store.edit { p ->
            p[unlocked] = maxOf(p[unlocked] ?: 1, (level + 1).coerceAtMost(50))
            p[stars[level - 1]] = maxOf(p[stars[level - 1]] ?: 0, rating)
            p[scores[level - 1]] = maxOf(p[scores[level - 1]] ?: 0, score)
            p[rewards] = (p[rewards] ?: 0) + reward
            p[training] = true
        }
    }

    suspend fun select(ship: Int) {
        store.edit { p ->
            val unlockedShips = p[owned] ?: 1
            val flag = 1 shl ship
            if (unlockedShips and flag == 0) {
                val funds = p[rewards] ?: 0
                if (funds < shipCosts[ship]) return@edit
                p[rewards] = funds - shipCosts[ship]
                p[owned] = unlockedShips or flag
            }
            p[selected] = ship
        }
    }

    suspend fun upgrade(ship: Int, index: Int) {
        store.edit { p ->
            if ((p[owned] ?: 1) and (1 shl ship) == 0) return@edit
            val key = upgrades[ship][index]
            val current = p[key] ?: 0
            val credits = p[rewards] ?: 0
            val cost = upgradeCost(current)
            if (current >= 5 || credits < cost) return@edit
            p[rewards] = credits - cost
            p[key] = current + 1
        }
    }
}

internal fun upgradeCost(current: Int) = 45 + current * 30
