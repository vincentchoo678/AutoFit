package com.autofit.domain.readiness

import com.autofit.domain.common.AutoFitConstants

/**
 * Demo mode (debug builds only): sample inputs that REPLACE the real heart-rate, last-session effort and saved red
 * streak. The real evaluation, fusion and overload maths then run on them unchanged.
 */
data class DemoSignals(
    val todayRhr: Int,
    val baseline: List<Int>,
    val rirDelta: Float,
    val savedRedStreak: Int,
    val label: String
)

enum class DemoScenario(val label: String) {
    OFF("Off"), GREEN("Green"), YELLOW("Yellow"), RED("Red"), DELOAD("Deload")
}

/** The sample signals of a scenario; null for [DemoScenario.OFF]. Numbers live in AutoFitConstants. */
fun demoSignalsFor(scenario: DemoScenario): DemoSignals? {
    val baseline = List(AutoFitConstants.DEMO_BASELINE_DAYS) { AutoFitConstants.DEMO_BASELINE_RHR }
    return when (scenario) {
        DemoScenario.OFF -> null
        DemoScenario.GREEN -> DemoSignals(AutoFitConstants.DEMO_GREEN_RHR, baseline, AutoFitConstants.DEMO_GREEN_RIR_DELTA, 0, scenario.label)
        DemoScenario.YELLOW -> DemoSignals(AutoFitConstants.DEMO_YELLOW_RHR, baseline, AutoFitConstants.DEMO_YELLOW_RIR_DELTA, 0, scenario.label)
        DemoScenario.RED -> DemoSignals(AutoFitConstants.DEMO_RED_RHR, baseline, AutoFitConstants.DEMO_RED_RIR_DELTA, 0, scenario.label)
        DemoScenario.DELOAD -> DemoSignals(
            AutoFitConstants.DEMO_RED_RHR, baseline, AutoFitConstants.DEMO_RED_RIR_DELTA,
            AutoFitConstants.DEMO_DELOAD_SAVED_RED_STREAK, scenario.label
        )
    }
}

/** Debug-only control of the active scenario, so ViewModels never depend on the data-layer store. */
interface DemoScenarioController {
    val scenario: kotlinx.coroutines.flow.StateFlow<DemoScenario>
    fun set(scenario: DemoScenario)
}

/**
 * Port for demo mode. [current] is null in normal use (and always in release builds), so the real signals are used.
 * While it returns signals, nothing may be saved to readiness history either.
 */
fun interface ReadinessSignalOverride {
    fun current(): DemoSignals?

    companion object {
        val None = ReadinessSignalOverride { null }
    }
}
