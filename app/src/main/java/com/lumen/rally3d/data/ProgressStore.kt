package com.lumen.rally3d.data

import android.content.Context
import android.content.SharedPreferences

class ProgressStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("rally3d_prefs", Context.MODE_PRIVATE)

    var championshipPoints: Int
        get() = prefs.getInt("champ_points", 0)
        set(value) = prefs.edit().putInt("champ_points", value).apply()

    var championshipTrackIndex: Int
        get() = prefs.getInt("champ_track_idx", 0).coerceIn(0, TrackCatalog.tracks.lastIndex)
        set(value) = prefs.edit().putInt("champ_track_idx", value).apply()

    var selectedCarId: CarId
        get() {
            val raw = prefs.getString("selected_car", CarId.GOOD_OLDIE.name)
            return runCatching { CarId.valueOf(raw ?: CarId.GOOD_OLDIE.name) }
                .getOrDefault(CarId.GOOD_OLDIE)
        }
        set(value) = prefs.edit().putString("selected_car", value.name).apply()

    var soundEnabled: Boolean
        get() = prefs.getBoolean("sound_enabled", true)
        set(value) = prefs.edit().putBoolean("sound_enabled", value).apply()

    var tiltSteering: Boolean
        get() = prefs.getBoolean("tilt_steering", false)
        set(value) = prefs.edit().putBoolean("tilt_steering", value).apply()

    var useMph: Boolean
        get() = prefs.getBoolean("use_mph", false)
        set(value) = prefs.edit().putBoolean("use_mph", value).apply()

    var bumperCam: Boolean
        get() = prefs.getBoolean("bumper_cam", false)
        set(value) = prefs.edit().putBoolean("bumper_cam", value).apply()

    var unlockAllFreePlay: Boolean
        get() = prefs.getBoolean("unlock_all", false)
        set(value) = prefs.edit().putBoolean("unlock_all", value).apply()

    fun isCarUnlocked(car: CarSpec): Boolean =
        unlockAllFreePlay || championshipPoints >= car.unlockPoints

    fun isTrackUnlocked(track: TrackSpec): Boolean =
        unlockAllFreePlay || championshipPoints >= track.unlockPoints

    fun getBestLapMs(trackId: String): Long =
        prefs.getLong("best_lap_$trackId", 0L)

    fun recordLapTime(trackId: String, lapMs: Long): Boolean {
        if (lapMs <= 0L) return false
        val prev = getBestLapMs(trackId)
        if (prev == 0L || lapMs < prev) {
            prefs.edit().putLong("best_lap_$trackId", lapMs).apply()
            return true
        }
        return false
    }

    fun getBestRaceMs(trackId: String): Long =
        prefs.getLong("best_race_$trackId", 0L)

    fun recordRaceTime(trackId: String, raceMs: Long): Boolean {
        if (raceMs <= 0L) return false
        val prev = getBestRaceMs(trackId)
        if (prev == 0L || raceMs < prev) {
            prefs.edit().putLong("best_race_$trackId", raceMs).apply()
            return true
        }
        return false
    }

    fun getBestPosition(trackId: String): Int =
        prefs.getInt("best_pos_$trackId", 0)

    fun recordFinishPosition(trackId: String, position: Int) {
        val prev = getBestPosition(trackId)
        if (prev == 0 || position < prev) {
            prefs.edit().putInt("best_pos_$trackId", position).apply()
        }
    }

    fun resetProgress() {
        prefs.edit().clear().apply()
    }
}
