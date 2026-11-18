package com.autofit.data.settings

import android.content.SharedPreferences
import com.autofit.domain.settings.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Minimal in-memory SharedPreferences (an Android interface, so a fake works on the plain JVM). */
private class FakePrefs : SharedPreferences {
    val map = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = map
    override fun getString(key: String, defValue: String?) = map[key] as? String ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String, defValue: Int) = map[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long) = map[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float) = map[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = map[key] as? Boolean ?: defValue
    override fun contains(key: String) = map.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        override fun putString(key: String, value: String?) = apply { pending[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?) = apply { pending[key] = values }
        override fun putInt(key: String, value: Int) = apply { pending[key] = value }
        override fun putLong(key: String, value: Long) = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
        override fun remove(key: String) = apply { pending[key] = null }
        override fun clear() = apply { map.clear() }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() { map.putAll(pending) }
    }
}

class SettingsRepositoryTest {

    @Test fun defaultsWhenNothingIsStored() = runBlocking {
        val s = SharedPreferencesSettingsRepository(FakePrefs()).current()
        assertEquals(AppSettings(), s)
        assertTrue(s.autoWarmups)
        assertEquals(20.0, s.barWeightKg, 0.0)
        assertEquals(listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25), s.availablePlatesKg)
    }

    @Test fun showRirAdvanced_defaultsOff_andSurvivesARestart() = runBlocking {
        val prefs = FakePrefs()
        val repo = SharedPreferencesSettingsRepository(prefs)
        assertFalse(repo.current().showRirAdvanced)
        repo.setShowRirAdvanced(true)
        assertTrue(SharedPreferencesSettingsRepository(prefs).current().showRirAdvanced)
        assertTrue(repo.observe().first().showRirAdvanced)
        repo.setShowRirAdvanced(false)
        assertFalse(SharedPreferencesSettingsRepository(prefs).current().showRirAdvanced)
    }

    @Test fun askCheckIn_defaultsOn_andSurvivesARestart() = runBlocking {
        val prefs = FakePrefs()
        val repo = SharedPreferencesSettingsRepository(prefs)
        assertTrue(repo.current().askCheckIn)
        repo.setAskCheckIn(false)
        assertFalse(SharedPreferencesSettingsRepository(prefs).current().askCheckIn)
        assertFalse(repo.observe().first().askCheckIn)
        repo.setAskCheckIn(true)
        assertTrue(SharedPreferencesSettingsRepository(prefs).current().askCheckIn)
    }

    @Test fun roundTrip_survivesANewRepositoryOverTheSamePrefs() = runBlocking {
        val prefs = FakePrefs()
        val repo = SharedPreferencesSettingsRepository(prefs)
        repo.setAutoWarmups(false)
        repo.setBarWeightKg(15.0)
        repo.setAvailablePlatesKg(listOf(20.0, 10.0, 5.0, 1.25))

        val reloaded = SharedPreferencesSettingsRepository(prefs).current()
        assertFalse(reloaded.autoWarmups)
        assertEquals(15.0, reloaded.barWeightKg, 0.0)
        assertEquals(listOf(20.0, 10.0, 5.0, 1.25), reloaded.availablePlatesKg)
        assertEquals(reloaded, repo.observe().first()) // observers see the write at once
    }

    @Test fun weightSteps_default125_roundTrip_andIgnoreUnknownValues() = runBlocking {
        val prefs = FakePrefs()
        val repo = SharedPreferencesSettingsRepository(prefs)
        assertEquals(1.25f, repo.current().dumbbellStepKg, 0f)
        assertEquals(1.25f, repo.current().machineStepKg, 0f)

        repo.setDumbbellStepKg(2f)
        repo.setMachineStepKg(5f)
        repo.setDumbbellStepKg(3f)  // not an option: ignored
        repo.setMachineStepKg(0.5f) // not a machine option: ignored
        val reloaded = SharedPreferencesSettingsRepository(prefs).current()
        assertEquals(2f, reloaded.dumbbellStepKg, 0f)
        assertEquals(5f, reloaded.machineStepKg, 0f)
    }

    @Test fun restDefaults_are2minAnd90s_andRoundTrip() = runBlocking {
        val prefs = FakePrefs()
        val repo = SharedPreferencesSettingsRepository(prefs)
        assertEquals(120, repo.current().defaultRestCompoundSec)
        assertEquals(90, repo.current().defaultRestIsolationSec)

        repo.setDefaultRestCompoundSec(150)
        repo.setDefaultRestIsolationSec(60)
        val reloaded = SharedPreferencesSettingsRepository(prefs).current()
        assertEquals(150, reloaded.defaultRestCompoundSec)
        assertEquals(60, reloaded.defaultRestIsolationSec)
    }

    @Test fun restDefaults_areClampedToThirtySecondsToFiveMinutes() = runBlocking {
        val repo = SharedPreferencesSettingsRepository(FakePrefs())
        repo.setDefaultRestCompoundSec(5)
        repo.setDefaultRestIsolationSec(9_999)
        assertEquals(30, repo.current().defaultRestCompoundSec)
        assertEquals(300, repo.current().defaultRestIsolationSec)
    }

    @Test fun restNotifications_defaultOn_andRoundTrip() = runBlocking {
        val prefs = FakePrefs()
        val repo = SharedPreferencesSettingsRepository(prefs)
        assertTrue(repo.current().restNotifications)
        assertFalse(repo.current().notificationPermissionAsked)

        repo.setRestNotifications(false)
        repo.markNotificationPermissionAsked()
        val reloaded = SharedPreferencesSettingsRepository(prefs).current()
        assertFalse(reloaded.restNotifications)
        assertTrue(reloaded.notificationPermissionAsked)
    }

    @Test fun theme_defaultsToSystem_andRoundTrips() = runBlocking {
        val prefs = FakePrefs()
        val repo = SharedPreferencesSettingsRepository(prefs)
        assertEquals(com.autofit.domain.settings.ThemeChoice.SYSTEM, repo.current().theme)
        com.autofit.domain.settings.ThemeChoice.entries.forEach { choice ->
            repo.setTheme(choice)
            assertEquals(choice, SharedPreferencesSettingsRepository(prefs).current().theme)
        }
    }

    @Test fun aCorruptStoredThemeFallsBackToSystem() = runBlocking {
        val prefs = FakePrefs().also { it.map["theme"] = "purple" }
        assertEquals(com.autofit.domain.settings.ThemeChoice.SYSTEM, SharedPreferencesSettingsRepository(prefs).current().theme)
    }

    @Test fun anEmptyPlateListIsIgnored_soAtLeastOnePlateStays() = runBlocking {
        val repo = SharedPreferencesSettingsRepository(FakePrefs())
        repo.setAvailablePlatesKg(listOf(25.0))
        repo.setAvailablePlatesKg(emptyList())
        assertEquals(listOf(25.0), repo.current().availablePlatesKg)
    }

    @Test fun aCorruptStoredPlateListFallsBackToTheDefaults() = runBlocking {
        val prefs = FakePrefs().also { it.map["available_plates_kg"] = "abc,,-3" }
        assertEquals(AppSettings().availablePlatesKg, SharedPreferencesSettingsRepository(prefs).current().availablePlatesKg)
    }
}
