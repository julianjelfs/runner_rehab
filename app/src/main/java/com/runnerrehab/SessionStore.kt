package com.runnerrehab

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ScheduleInput(
    val runSeconds: Int = 120,
    val walkSeconds: Int = 120,
)

enum class SessionSegment {
    IDLE,
    COUNTDOWN_TO_RUN,
    RUN,
    COUNTDOWN_TO_WALK,
    WALK,
}

data class SessionUiState(
    val schedule: ScheduleInput = ScheduleInput(),
    val segment: SessionSegment = SessionSegment.IDLE,
    val remainingMillis: Long = 0L,
    val elapsedMillis: Long = 0L,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
)

object SessionStore {
    private const val PREFS_NAME = "runner_rehab_prefs"
    private const val KEY_RUN_SECONDS = "run_seconds"
    private const val KEY_WALK_SECONDS = "walk_seconds"

    private val state = MutableStateFlow(SessionUiState())
    private var initialized = false

    val uiState: StateFlow<SessionUiState> = state.asStateFlow()

    fun init(context: Context) {
        if (initialized) {
            return
        }

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val schedule = ScheduleInput(
            runSeconds = prefs.getInt(KEY_RUN_SECONDS, 120).coerceIn(1, MAX_DURATION_SECONDS),
            walkSeconds = prefs.getInt(KEY_WALK_SECONDS, 120).coerceIn(1, MAX_DURATION_SECONDS),
        )

        state.value = state.value.copy(schedule = schedule)
        initialized = true
    }

    fun saveSchedule(context: Context, schedule: ScheduleInput) {
        init(context)
        val normalizedSchedule = ScheduleInput(
            runSeconds = schedule.runSeconds.coerceIn(1, MAX_DURATION_SECONDS),
            walkSeconds = schedule.walkSeconds.coerceIn(1, MAX_DURATION_SECONDS),
        )
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_RUN_SECONDS, normalizedSchedule.runSeconds)
            .putInt(KEY_WALK_SECONDS, normalizedSchedule.walkSeconds)
            .apply()

        state.update { current -> current.copy(schedule = normalizedSchedule) }
    }

    fun publishSession(
        schedule: ScheduleInput,
        segment: SessionSegment,
        remainingMillis: Long,
        elapsedMillis: Long,
        isRunning: Boolean,
        isPaused: Boolean,
    ) {
        state.update { current ->
            current.copy(
                schedule = schedule,
                segment = segment,
                remainingMillis = remainingMillis.coerceAtLeast(0L),
                elapsedMillis = elapsedMillis.coerceAtLeast(0L),
                isRunning = isRunning,
                isPaused = isPaused,
            )
        }
    }
}
