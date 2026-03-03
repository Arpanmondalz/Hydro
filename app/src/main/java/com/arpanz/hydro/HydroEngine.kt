package com.arpanz.hydro

import java.util.*

object HydroEngine {

    // Constants
    private const val BALANCE_FLOOR = -300.0
    private const val DEHYDRATION_THRESHOLD_MINS = 60

    /**
     * Base leak rate: weight × 0.03 ml/min
     */
    fun getBaseLeakRate(weightKg: Double, sensitivity: Double = 1.0): Double {
        return weightKg * 0.03 * sensitivity
    }

    /**
     * Get the time bracket multiplier based on minute of day.
     * Uses minute-precision bracket boundaries.
     *
     * @param minuteOfDay Minutes since midnight (0-1439)
     * @param wakeHour Hour the user wakes up (0-23)
     * @param sleepHour Hour the user goes to sleep (0-23)
     * @return Multiplier for the current bracket
     */
    fun getMultiplier(minuteOfDay: Int, wakeHour: Int, sleepHour: Int): Double {
        val wakeMins = wakeHour * 60
        val sleepMins = sleepHour * 60

        // Handle the case where the user is currently in sleep time
        if (minuteOfDay < wakeMins || minuteOfDay >= sleepMins) {
            return 0.25 // Night multiplier
        }

        val awakeDuration = sleepMins - wakeMins
        val morningEnd = wakeMins + (awakeDuration * 0.15).toInt()
        val middayEnd = wakeMins + (awakeDuration * 0.50).toInt()

        return when {
            minuteOfDay < morningEnd -> 0.8   // Morning: slow ramp-up
            minuteOfDay < middayEnd -> 1.5    // Midday: peak activity
            else -> 1.0                        // Afternoon: normal
        }
    }

    /**
     * Get current multiplier based on system time.
     */
    fun getCurrentMultiplier(wakeHour: Int, sleepHour: Int): Double {
        val calendar = Calendar.getInstance()
        val minuteOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        return getMultiplier(minuteOfDay, wakeHour, sleepHour)
    }

    /**
     * Get the current drain rate in ml/min.
     */
    fun getCurrentRate(weight: Double, sensitivity: Double, wakeHour: Int, sleepHour: Int): Double {
        val baseRate = getBaseLeakRate(weight, sensitivity)
        val multiplier = getCurrentMultiplier(wakeHour, sleepHour)
        return baseRate * multiplier
    }

    /**
     * Data class representing a time bracket.
     */
    data class TimeBracket(
        val name: String,
        val startMins: Int,      // Minutes from midnight
        val endMins: Int,        // Minutes from midnight
        val multiplier: Double
    )

    /**
     * Generate the four time brackets for a given wake/sleep schedule.
     * Brackets are returned in order: morning, midday, afternoon, night
     */
    fun getTimeBrackets(wakeHour: Int, sleepHour: Int): List<TimeBracket> {
        val wakeMins = wakeHour * 60
        val sleepMins = sleepHour * 60
        val awakeDuration = sleepMins - wakeMins

        val morningEnd = wakeMins + (awakeDuration * 0.15).toInt()
        val middayEnd = wakeMins + (awakeDuration * 0.50).toInt()

        return listOf(
            TimeBracket("morning", wakeMins, morningEnd, 0.8),
            TimeBracket("midday", morningEnd, middayEnd, 1.5),
            TimeBracket("afternoon", middayEnd, sleepMins, 1.0),
            TimeBracket("night", sleepMins, wakeMins + 1440, 0.25)
        )
    }

    /**
     * Find which bracket a given minute-of-day falls into.
     */
    fun getBracketForMinute(minuteOfDay: Int, brackets: List<TimeBracket>): TimeBracket {
        val wakeMins = brackets[0].startMins // Morning starts at wake time
        val sleepMins = brackets[2].endMins  // Afternoon ends at sleep time

        // Check if it's night time (after sleep or before wake)
        if (minuteOfDay >= sleepMins || minuteOfDay < wakeMins) {
            return brackets[3] // Night bracket
        }

        // Check other brackets
        for (i in 0..2) {
            val bracket = brackets[i]
            if (minuteOfDay >= bracket.startMins && minuteOfDay < bracket.endMins) {
                return bracket
            }
        }

        // Default to night if nothing matches
        return brackets[3]
    }

    /**
     * Calculate how much water has leaked between two timestamps.
     * Uses bracket-walking algorithm for accuracy.
     *
     * @param startTime Start timestamp in milliseconds
     * @param endTime End timestamp in milliseconds
     * @param weight User's weight in kg
     * @param sensitivity Drain sensitivity multiplier
     * @param wakeHour Wake hour
     * @param sleepHour Sleep hour
     * @return Total ml leaked
     */
    fun calculateLeak(
        startTime: Long,
        endTime: Long,
        weight: Double,
        sensitivity: Double,
        wakeHour: Int,
        sleepHour: Int
    ): Double {
        if (endTime <= startTime) return 0.0

        val baseRate = getBaseLeakRate(weight, sensitivity)
        val brackets = getTimeBrackets(wakeHour, sleepHour)

        var totalLeak = 0.0
        var cursor = startTime
        val calendar = Calendar.getInstance()

        while (cursor < endTime) {
            calendar.timeInMillis = cursor
            val minuteOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
            val bracket = getBracketForMinute(minuteOfDay, brackets)

            // Calculate milliseconds until the end of this bracket (or endTime)
            val minsUntilBracketEnd = bracket.endMins - minuteOfDay
            val msUntilBracketEnd = minsUntilBracketEnd * 60 * 1000L
            val segmentEnd = minOf(cursor + msUntilBracketEnd, endTime)
            val segmentDurationMs = segmentEnd - cursor
            val segmentDurationMins = segmentDurationMs / 60000.0

            // Calculate leak for this segment
            val segmentLeak = baseRate * bracket.multiplier * segmentDurationMins
            totalLeak += segmentLeak

            cursor = segmentEnd
        }

        return totalLeak
    }

    /**
     * Calculate the current balance after applying drain since last update.
     *
     * @param previousBalance Balance at last update
     * @param previousTime Timestamp of last update
     * @param now Current timestamp
     * @param weight User's weight in kg
     * @param sensitivity Drain sensitivity
     * @param wakeHour Wake hour
     * @param sleepHour Sleep hour
     * @return New balance (clamped to floor)
     */
    fun calculateCurrentBalance(
        previousBalance: Double,
        previousTime: Long,
        now: Long,
        weight: Double,
        sensitivity: Double,
        wakeHour: Int,
        sleepHour: Int
    ): Double {
        val leaked = calculateLeak(previousTime, now, weight, sensitivity, wakeHour, sleepHour)
        val newBalance = previousBalance - leaked
        return maxOf(newBalance, BALANCE_FLOOR)
    }

    /**
     * Calculate the exact timestamp when balance will hit zero.
     * Uses bracket-walking algorithm.
     *
     * @param currentBalance Current hydration balance
     * @param fromTime Starting timestamp
     * @param weight User's weight in kg
     * @param sensitivity Drain sensitivity
     * @param wakeHour Wake hour
     * @param sleepHour Sleep hour
     * @return Timestamp when balance hits zero
     */
    fun calculateCriticalTime(
        currentBalance: Double,
        fromTime: Long,
        weight: Double,
        sensitivity: Double,
        wakeHour: Int,
        sleepHour: Int
    ): Long {
        if (currentBalance <= 0) return fromTime

        val baseRate = getBaseLeakRate(weight, sensitivity)
        val brackets = getTimeBrackets(wakeHour, sleepHour)

        var remaining = currentBalance
        var cursor = fromTime
        val calendar = Calendar.getInstance()
        val maxTime = fromTime + (48 * 60 * 60 * 1000) // 48 hour safety limit

        while (remaining > 0 && cursor < maxTime) {
            calendar.timeInMillis = cursor
            val minuteOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
            val bracket = getBracketForMinute(minuteOfDay, brackets)

            val effectiveRate = baseRate * bracket.multiplier
            val minsUntilBracketEnd = bracket.endMins - minuteOfDay
            val msUntilBracketEnd = minsUntilBracketEnd * 60 * 1000L
            val potentialLoss = effectiveRate * minsUntilBracketEnd

            if (remaining <= potentialLoss) {
                // Balance will hit zero within this bracket
                val minsToEmpty = remaining / effectiveRate
                return cursor + (minsToEmpty * 60 * 1000).toLong()
            }

            remaining -= potentialLoss
            cursor += msUntilBracketEnd
        }

        return cursor
    }

    /**
     * Calculate how many minutes were spent dehydrated (balance <= 0)
     * between two timestamps.
     *
     * @param previousBalance Balance at start time
     * @param previousTime Start timestamp
     * @param now End timestamp
     * @param weight User's weight in kg
     * @param sensitivity Drain sensitivity
     * @param wakeHour Wake hour
     * @param sleepHour Sleep hour
     * @return Minutes spent with balance <= 0
     */
    /**
     * Calculate how many minutes were spent dehydrated (balance <= 0)
     * between two timestamps.
     */
    fun calculateDehydrationMinutes(
        previousBalance: Double,
        previousTime: Long,
        now: Long,
        weight: Double,
        sensitivity: Double,
        wakeHour: Int,
        sleepHour: Int
    ): Int {
        if (now <= previousTime) return 0

        val baseRate = getBaseLeakRate(weight, sensitivity)
        val brackets = getTimeBrackets(wakeHour, sleepHour)

        var balance = previousBalance
        var cursor = previousTime
        var dehydratedMs = 0L
        val calendar = Calendar.getInstance()

        // Safety limit - don't process more than 24 hours at once
        val maxTime = minOf(now, previousTime + (24 * 60 * 60 * 1000))

        while (cursor < maxTime) {
            calendar.timeInMillis = cursor
            val minuteOfDay = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
            val bracket = getBracketForMinute(minuteOfDay, brackets)

            // Calculate segment duration
            val minsUntilBracketEnd = if (bracket.endMins > minuteOfDay) {
                bracket.endMins - minuteOfDay
            } else {
                // Handle wrap-around for night bracket
                (bracket.endMins + 1440) - minuteOfDay
            }
            val msUntilBracketEnd = minsUntilBracketEnd * 60 * 1000L
            val segmentEnd = minOf(cursor + msUntilBracketEnd, maxTime)
            val segmentDurationMs = segmentEnd - cursor

            if (segmentDurationMs <= 0) {
                cursor = segmentEnd + 1
                continue
            }

            val segmentDurationMins = segmentDurationMs / 60000.0
            val effectiveRate = baseRate * bracket.multiplier

            if (balance <= 0) {
                // Already dehydrated at start of segment - count entire segment
                dehydratedMs += segmentDurationMs
            } else if (effectiveRate > 0) {
                // Calculate when balance hits zero within this segment
                val minsToZero = balance / effectiveRate
                val msToZero = (minsToZero * 60 * 1000).toLong()

                if (msToZero < segmentDurationMs) {
                    // Balance hits zero partway through segment
                    dehydratedMs += (segmentDurationMs - msToZero)
                }
            }

            // Update balance for next segment (with floor)
            val segmentLeak = effectiveRate * segmentDurationMins
            balance = maxOf(balance - segmentLeak, BALANCE_FLOOR)
            cursor = segmentEnd
        }

        return (dehydratedMs / 60000).toInt()
    }

    /**
     * Calculate streak based on dehydration time, not volume.
     * A streak day is any day with less than 60 minutes dehydrated.
     *
     * @param history Map of date strings to DayData
     * @return Number of consecutive streak days
     */
    fun calculateStreak(history: Map<String, DayData>): Int {
        var streak = 0
        val calendar = Calendar.getInstance()
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        // Today always counts as part of the streak (still in progress)
        val todayKey = sdf.format(calendar.time)
        if (history.containsKey(todayKey)) {
            streak++
        }

        // Start checking from yesterday
        calendar.add(Calendar.DAY_OF_YEAR, -1)

        while (true) {
            val dateKey = sdf.format(calendar.time)
            val dayData = history[dateKey]

            if (dayData == null) {
                // No data for this day, streak broken
                break
            }

            if (dayData.timeDehydratedMins < DEHYDRATION_THRESHOLD_MINS) {
                streak++
                calendar.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                // Too much dehydration time, streak broken
                break
            }
        }

        return streak
    }
}

/**
 * Data class representing a single day's hydration data.
 */
data class DayData(
    val date: String,
    val totalIntakeMl: Int = 0,
    val drinkCount: Int = 0,
    val drinks: List<DrinkEntry> = emptyList(),
    val peakBalance: Double = 0.0,
    val timeDehydratedMins: Int = 0,
    val timesCritical: Int = 0
)

/**
 * Data class representing a single drink entry.
 */
data class DrinkEntry(
    val time: Long,
    val amount: Int
)