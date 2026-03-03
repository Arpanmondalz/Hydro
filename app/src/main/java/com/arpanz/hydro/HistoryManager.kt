package com.arpanz.hydro

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.*

/**
 * Manages hydration history with detailed daily tracking.
 */
object HistoryManager {

    private const val HISTORY_KEY = "history_v2"
    private const val MAX_DAYS = 90

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val gson = Gson()

    /**
     * Get today's date key
     */
    fun getTodayKey(): String = dateFormat.format(Date())

    /**
     * Load all history from SharedPreferences
     */
    fun loadHistory(prefs: SharedPreferences): MutableMap<String, DayData> {
        val json = prefs.getString(HISTORY_KEY, null) ?: return mutableMapOf()
        return try {
            val type = object : TypeToken<MutableMap<String, DayData>>() {}.type
            gson.fromJson(json, type) ?: mutableMapOf()
        } catch (e: Exception) {
            // If parsing fails, try to migrate from old format
            migrateOldHistory(prefs)
        }
    }

    /**
     * Save history to SharedPreferences
     */
    fun saveHistory(prefs: SharedPreferences, history: Map<String, DayData>) {
        val pruned = pruneOldEntries(history)
        val json = gson.toJson(pruned)
        prefs.edit().putString(HISTORY_KEY, json).apply()
    }

    /**
     * Get or create today's entry
     */
    fun getOrCreateToday(history: MutableMap<String, DayData>): DayData {
        val todayKey = getTodayKey()
        return history.getOrPut(todayKey) {
            DayData(date = todayKey)
        }
    }

    /**
     * Log a drink and update today's history
     */
    fun logDrink(
        prefs: SharedPreferences,
        amount: Int,
        currentBalance: Double,
        previousBalance: Double,
        previousTime: Long,
        now: Long,
        weight: Double,
        sensitivity: Double,
        wakeHour: Int,
        sleepHour: Int
    ): DayData {
        val history = loadHistory(prefs)
        val today = getOrCreateToday(history)

        // Calculate dehydration time since last update
        val dehydrationMins = HydroEngine.calculateDehydrationMinutes(
            previousBalance, previousTime, now, weight, sensitivity, wakeHour, sleepHour
        )

        // Check if we hit critical before this drink
        val wasAtCritical = previousBalance <= -300 ||
                HydroEngine.calculateCurrentBalance(
                    previousBalance, previousTime, now, weight, sensitivity, wakeHour, sleepHour
                ) <= -300

        // Create drink entry
        val drink = DrinkEntry(time = now, amount = amount)

        // Update today's data
        val updatedToday = today.copy(
            totalIntakeMl = today.totalIntakeMl + amount,
            drinkCount = today.drinkCount + 1,
            drinks = today.drinks + drink,
            peakBalance = maxOf(today.peakBalance, currentBalance),
            timeDehydratedMins = today.timeDehydratedMins + dehydrationMins,
            timesCritical = today.timesCritical + if (wasAtCritical && currentBalance > -300) 1 else 0
        )

        history[getTodayKey()] = updatedToday
        saveHistory(prefs, history)

        return updatedToday
    }

    /**
     * Update dehydration time without logging a drink.
     * Call this periodically while app is open.
     */
    fun updateDehydrationTime(
        prefs: SharedPreferences,
        previousBalance: Double,
        previousTime: Long,
        now: Long,
        currentBalance: Double,
        weight: Double,
        sensitivity: Double,
        wakeHour: Int,
        sleepHour: Int
    ) {
        val history = loadHistory(prefs)
        val today = getOrCreateToday(history)

        val dehydrationMins = HydroEngine.calculateDehydrationMinutes(
            previousBalance, previousTime, now, weight, sensitivity, wakeHour, sleepHour
        )

        if (dehydrationMins > 0) {
            val updatedToday = today.copy(
                timeDehydratedMins = today.timeDehydratedMins + dehydrationMins,
                peakBalance = maxOf(today.peakBalance, currentBalance)
            )
            history[getTodayKey()] = updatedToday
            saveHistory(prefs, history)
        }
    }

    /**
     * Remove entries older than MAX_DAYS
     */
    private fun pruneOldEntries(history: Map<String, DayData>): Map<String, DayData> {
        val cutoff = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -MAX_DAYS)
        }.time
        val cutoffKey = dateFormat.format(cutoff)

        return history.filter { (date, _) -> date >= cutoffKey }
    }

    /**
     * Migrate from old simple history format to new format
     */
    private fun migrateOldHistory(prefs: SharedPreferences): MutableMap<String, DayData> {
        val oldJson = prefs.getString("history", null) ?: return mutableMapOf()

        return try {
            val type = object : TypeToken<Map<String, Int>>() {}.type
            val oldHistory: Map<String, Int> = gson.fromJson(oldJson, type) ?: return mutableMapOf()

            val newHistory = oldHistory.mapValues { (date, intake) ->
                DayData(
                    date = date,
                    totalIntakeMl = intake,
                    drinkCount = intake / 200, // Estimate
                    drinks = emptyList(),
                    peakBalance = 0.0,
                    timeDehydratedMins = if (intake >= 1500) 0 else 60, // Estimate
                    timesCritical = 0
                )
            }.toMutableMap()

            // Save in new format
            saveHistory(prefs, newHistory)

            newHistory
        } catch (e: Exception) {
            mutableMapOf()
        }
    }

    /**
     * Get stats for display
     */
    fun getStats(history: Map<String, DayData>): HistoryStats {
        if (history.isEmpty()) {
            return HistoryStats()
        }

        val sortedDays = history.values.sortedByDescending { it.date }
        val todayKey = getTodayKey()
        val today = history[todayKey]

        // Find best day
        val bestDay = history.values.maxByOrNull { it.totalIntakeMl }

        // Calculate average (excluding today if incomplete)
        val completedDays = sortedDays.filter { it.date != todayKey && it.totalIntakeMl > 0 }
        val avgIntake = if (completedDays.isNotEmpty()) {
            completedDays.map { it.totalIntakeMl }.average().toInt()
        } else {
            0
        }

        // Last 7 days
        val last7Days = getLast7Days(history)

        return HistoryStats(
            streak = HydroEngine.calculateStreak(history),
            todayIntake = today?.totalIntakeMl ?: 0,
            todayDrinks = today?.drinkCount ?: 0,
            todayDehydratedMins = today?.timeDehydratedMins ?: 0,
            bestDayIntake = bestDay?.totalIntakeMl ?: 0,
            bestDayDate = bestDay?.date ?: "",
            averageIntake = avgIntake,
            last7Days = last7Days
        )
    }

    /**
     * Get last 7 days of data for chart
     */
    fun getLast7Days(history: Map<String, DayData>): List<DayData> {
        val calendar = Calendar.getInstance()
        val days = mutableListOf<DayData>()

        repeat(7) {
            val dateKey = dateFormat.format(calendar.time)
            days.add(history[dateKey] ?: DayData(date = dateKey))
            calendar.add(Calendar.DAY_OF_YEAR, -1)
        }

        return days.reversed() // Oldest to newest
    }

    /**
     * Get last 30 days of intake for sparkline
     */
    fun getLast30DaysIntake(history: Map<String, DayData>): List<Int> {
        val calendar = Calendar.getInstance()
        val intakes = mutableListOf<Int>()

        repeat(30) {
            val dateKey = dateFormat.format(calendar.time)
            intakes.add(history[dateKey]?.totalIntakeMl ?: 0)
            calendar.add(Calendar.DAY_OF_YEAR, -1)
        }

        return intakes.reversed() // Oldest to newest
    }
}

/**
 * Stats summary for display
 */
data class HistoryStats(
    val streak: Int = 0,
    val todayIntake: Int = 0,
    val todayDrinks: Int = 0,
    val todayDehydratedMins: Int = 0,
    val bestDayIntake: Int = 0,
    val bestDayDate: String = "",
    val averageIntake: Int = 0,
    val last7Days: List<DayData> = emptyList()
)