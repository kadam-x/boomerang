package hu.kadam.boomerang.core

import android.content.Context
import androidx.core.content.edit

/** Small preferences. Currently just the return delay. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /**
     * The return delay ("Back every 15 min"): minutes until an unfinished thought comes back after each swipe-away, and after
     * capture unless it has a "+" time code.
     */
    var returnDelayMinutes: Int
        get() = prefs.getInt(KEY_RETURN_DELAY, DEFAULT_MINUTES)
        set(value) = prefs.edit { putInt(KEY_RETURN_DELAY, value) }

    val returnDelayMillis: Long
        get() = returnDelayMinutes * 60_000L

    companion object {
        const val DEFAULT_MINUTES = 15

        private const val KEY_RETURN_DELAY = "return_delay_minutes"
    }
}
