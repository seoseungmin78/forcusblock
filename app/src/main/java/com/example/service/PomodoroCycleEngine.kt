package com.example.service

import com.example.data.local.AppListMode
import com.example.data.local.PomodoroPhase
import com.example.data.local.PomodoroStateEntity

enum class PomodoroTransitionKind {
    NONE,
    ENTERED_BREAK,
    ENTERED_NEXT_FOCUS,
    COMPLETED_ALL_CYCLES
}

data class PomodoroStepResult(
    val nextState: PomodoroStateEntity,
    val transition: PomodoroTransitionKind,
    val shouldStartQuickBlockForMillis: Long? = null,
    val shouldStopQuickBlock: Boolean = false
)

/**
 * Pure, deterministic Pomodoro focus/break cycle state machine.
 */
object PomodoroCycleEngine {

    /** `0` indicates continuous all-day repetition until manually stopped or replaced. */
    const val UNLIMITED_CYCLES = 0
    const val MAX_FINITE_CYCLES = 96

    fun isUnlimited(totalCycles: Int): Boolean = totalCycles <= UNLIMITED_CYCLES

    fun sanitizeCycles(totalCycles: Int): Int =
        if (totalCycles <= UNLIMITED_CYCLES) UNLIMITED_CYCLES else totalCycles.coerceIn(1, MAX_FINITE_CYCLES)

    fun formatCyclesShort(totalCycles: Int, isEnglish: Boolean = false): String =
        if (isUnlimited(totalCycles)) {
            if (isEnglish) "All day" else "하루 종일"
        } else {
            if (isEnglish) "${totalCycles}x" else "${totalCycles}세트"
        }

    fun formatCycleProgress(currentCycle: Int, totalCycles: Int, isEnglish: Boolean = false): String =
        if (isUnlimited(totalCycles)) {
            if (isEnglish) "Set $currentCycle · All day" else "${currentCycle}세트 · 하루 종일"
        } else {
            if (isEnglish) "$currentCycle/$totalCycles" else "$currentCycle/${totalCycles}세트"
        }

    fun createStartedState(
        focusMinutes: Int,
        breakMinutes: Int,
        totalCycles: Int,
        nowMillis: Long = System.currentTimeMillis(),
        selectedProfileId: Long = -1L,
        ruleName: String = "",
        rulePackagesCsv: String = "",
        ruleListMode: AppListMode = AppListMode.BLOCKLIST
    ): PomodoroStateEntity {
        val cleanFocus = focusMinutes.coerceIn(1, 180)
        val cleanBreak = breakMinutes.coerceIn(1, 60)
        val cleanCycles = sanitizeCycles(totalCycles)
        return PomodoroStateEntity(
            id = 1,
            isActive = true,
            phase = PomodoroPhase.FOCUS.name,
            phaseEndTimeMillis = nowMillis + cleanFocus * 60_000L,
            focusMinutes = cleanFocus,
            breakMinutes = cleanBreak,
            currentCycle = 1,
            totalCycles = cleanCycles,
            selectedProfileId = selectedProfileId,
            ruleName = ruleName,
            rulePackagesCsv = rulePackagesCsv,
            ruleListMode = ruleListMode.name
        )
    }

    /**
     * Evaluates whether an active Pomodoro phase has expired at [nowMillis] and returns the exact
     * next phase + QuickBlock action (pause during break, auto-resume on next focus cycle).
     */
    fun evaluateStep(
        current: PomodoroStateEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): PomodoroStepResult {
        if (!current.isActive || current.phaseEndTimeMillis > nowMillis) {
            return PomodoroStepResult(current, PomodoroTransitionKind.NONE)
        }

        val unlimited = isUnlimited(current.totalCycles)

        return when (current.parsedPhase) {
            PomodoroPhase.FOCUS -> {
                if (!unlimited && current.currentCycle >= current.totalCycles) {
                    PomodoroStepResult(
                        nextState = current.copy(
                            isActive = false,
                            phaseEndTimeMillis = 0L
                        ),
                        transition = PomodoroTransitionKind.COMPLETED_ALL_CYCLES,
                        shouldStopQuickBlock = true
                    )
                } else {
                    val breakMs = current.breakMinutes.coerceAtLeast(1) * 60_000L
                    PomodoroStepResult(
                        nextState = current.copy(
                            isActive = true,
                            phase = PomodoroPhase.BREAK.name,
                            phaseEndTimeMillis = nowMillis + breakMs
                        ),
                        transition = PomodoroTransitionKind.ENTERED_BREAK,
                        shouldStopQuickBlock = true
                    )
                }
            }

            PomodoroPhase.BREAK -> {
                val nextCycle = current.currentCycle + 1
                if (!unlimited && nextCycle > current.totalCycles) {
                    PomodoroStepResult(
                        nextState = current.copy(
                            isActive = false,
                            phaseEndTimeMillis = 0L
                        ),
                        transition = PomodoroTransitionKind.COMPLETED_ALL_CYCLES,
                        shouldStopQuickBlock = true
                    )
                } else {
                    val focusMs = current.focusMinutes.coerceAtLeast(1) * 60_000L
                    PomodoroStepResult(
                        nextState = current.copy(
                            isActive = true,
                            phase = PomodoroPhase.FOCUS.name,
                            phaseEndTimeMillis = nowMillis + focusMs,
                            currentCycle = nextCycle
                        ),
                        transition = PomodoroTransitionKind.ENTERED_NEXT_FOCUS,
                        shouldStartQuickBlockForMillis = focusMs
                    )
                }
            }
        }
    }
}
