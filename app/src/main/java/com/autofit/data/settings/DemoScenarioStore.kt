package com.autofit.data.settings

import android.content.SharedPreferences
import com.autofit.domain.readiness.DemoScenario
import com.autofit.domain.readiness.DemoScenarioController
import com.autofit.domain.readiness.DemoSignals
import com.autofit.domain.readiness.ReadinessSignalOverride
import com.autofit.domain.readiness.demoSignalsFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Demo mode (debug builds only): the chosen scenario on SharedPreferences, mirrored in a StateFlow so the readiness
 * use cases can read it synchronously. Only AutoFitApplication creates it, and only when BuildConfig.DEBUG.
 */
class DemoScenarioStore(private val prefs: SharedPreferences) : DemoScenarioController {
    private val state = MutableStateFlow(read())
    override val scenario: StateFlow<DemoScenario> = state.asStateFlow()

    override fun set(scenario: DemoScenario) {
        prefs.edit().putString(KEY_SCENARIO, toKey(scenario)).apply()
        state.value = scenario
    }

    private fun read(): DemoScenario = fromKey(prefs.getString(KEY_SCENARIO, null))

    companion object {
        const val FILE_NAME = "autofit_demo"
        private const val KEY_SCENARIO = "scenario"

        // Exhaustive mappers (CLAUDE.md: never valueOf(name)); an unknown stored key means Off.
        internal fun toKey(s: DemoScenario): String = when (s) {
            DemoScenario.OFF -> "off"
            DemoScenario.GREEN -> "green"
            DemoScenario.YELLOW -> "yellow"
            DemoScenario.RED -> "red"
            DemoScenario.DELOAD -> "deload"
        }

        internal fun fromKey(key: String?): DemoScenario = when (key) {
            "green" -> DemoScenario.GREEN
            "yellow" -> DemoScenario.YELLOW
            "red" -> DemoScenario.RED
            "deload" -> DemoScenario.DELOAD
            else -> DemoScenario.OFF
        }
    }
}

/** Maps the stored scenario to the sample signals (null while Off). */
class DemoSignalOverride(private val store: DemoScenarioStore) : ReadinessSignalOverride {
    override fun current(): DemoSignals? = demoSignalsFor(store.scenario.value)
}

/**
 * The only place that decides whether demo mode exists. Release (debug = false) gets [ReadinessSignalOverride.None]
 * and the store lambda is never called, so nothing is even created.
 */
fun demoOverrideFor(debug: Boolean, store: () -> DemoScenarioStore?): ReadinessSignalOverride =
    if (!debug) ReadinessSignalOverride.None else store()?.let { DemoSignalOverride(it) } ?: ReadinessSignalOverride.None
