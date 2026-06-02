package com.runnerrehab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class RunnerSessionService : Service(), TextToSpeech.OnInitListener {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingAnnouncement: String? = null

    private var runSeconds = SessionStore.uiState.value.schedule.runSeconds
    private var walkSeconds = SessionStore.uiState.value.schedule.walkSeconds
    private var segment = SessionSegment.IDLE
    private var remainingMillis = 0L
    private var segmentEndElapsedRealtime = 0L
    private var isPaused = false
    private var sessionStartRealtime = 0L
    private var sessionAccumulatedMillis = 0L

    override fun onCreate() {
        super.onCreate()
        SessionStore.init(this)
        createNotificationChannel()
        tts = TextToSpeech(this, this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                runSeconds = intent.getIntExtra(EXTRA_RUN_SECONDS, SessionStore.uiState.value.schedule.runSeconds)
                walkSeconds = intent.getIntExtra(EXTRA_WALK_SECONDS, SessionStore.uiState.value.schedule.walkSeconds)
                SessionStore.saveSchedule(this, ScheduleInput(runSeconds, walkSeconds))
                startWorkout()
            }

            ACTION_PAUSE -> pauseWorkout()
            ACTION_RESUME -> resumeWorkout()
            ACTION_STOP -> stopWorkout()
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        timerJob?.cancel()
        tts?.stop()
        tts?.shutdown()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale.UK
            pendingAnnouncement?.let { message ->
                pendingAnnouncement = null
                speak(message)
            }
        }
    }

    private fun startWorkout() {
        isPaused = false
        sessionStartRealtime = SystemClock.elapsedRealtime()
        sessionAccumulatedMillis = 0L
        startForeground(NOTIFICATION_ID, buildNotification())
        startCountdown(toRun = true)
    }

    private fun startCountdown(toRun: Boolean) {
        segment = if (toRun) SessionSegment.COUNTDOWN_TO_RUN else SessionSegment.COUNTDOWN_TO_WALK
        remainingMillis = COUNTDOWN_MILLIS
        speak(
            if (toRun) {
                "Start running in 3 - 2 - 1. Run"
            } else {
                "Start walking in 3 - 2 - 1. Walk"
            }
        )
        startTicker {
            startActiveSegment(isRun = toRun)
        }
    }

    private fun startActiveSegment(isRun: Boolean) {
        segment = if (isRun) SessionSegment.RUN else SessionSegment.WALK
        remainingMillis = (if (isRun) runSeconds else walkSeconds) * 1000L
        startTicker {
            startCountdown(toRun = !isRun)
        }
    }

    private fun startTicker(onFinished: () -> Unit) {
        timerJob?.cancel()
        segmentEndElapsedRealtime = SystemClock.elapsedRealtime() + remainingMillis
        publishState()

        timerJob = serviceScope.launch {
            while (isActive && !isPaused) {
                remainingMillis = (segmentEndElapsedRealtime - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                publishState()

                if (remainingMillis <= 0L) {
                    break
                }

                delay(minOf(250L, remainingMillis))
            }

            if (!isPaused && isActive) {
                onFinished()
            }
        }
    }

    private fun pauseWorkout() {
        if (segment == SessionSegment.IDLE || isPaused) {
            return
        }

        sessionAccumulatedMillis += SystemClock.elapsedRealtime() - sessionStartRealtime
        remainingMillis = (segmentEndElapsedRealtime - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        isPaused = true
        timerJob?.cancel()
        publishState()
    }

    private fun resumeWorkout() {
        if (segment == SessionSegment.IDLE || !isPaused) {
            return
        }

        isPaused = false
        sessionStartRealtime = SystemClock.elapsedRealtime()
        startForeground(NOTIFICATION_ID, buildNotification())
        startTicker {
            when (segment) {
                SessionSegment.COUNTDOWN_TO_RUN -> startActiveSegment(isRun = true)
                SessionSegment.RUN -> startCountdown(toRun = false)
                SessionSegment.COUNTDOWN_TO_WALK -> startActiveSegment(isRun = false)
                SessionSegment.WALK -> startCountdown(toRun = true)
                SessionSegment.IDLE -> stopWorkout()
            }
        }
    }

    private fun stopWorkout() {
        timerJob?.cancel()
        segment = SessionSegment.IDLE
        remainingMillis = 0L
        isPaused = false
        sessionStartRealtime = 0L
        sessionAccumulatedMillis = 0L
        publishState()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun publishState() {
        val schedule = ScheduleInput(runSeconds = runSeconds, walkSeconds = walkSeconds)
        val elapsedMillis = if (isPaused) {
            sessionAccumulatedMillis
        } else {
            sessionAccumulatedMillis + (SystemClock.elapsedRealtime() - sessionStartRealtime)
        }
        SessionStore.publishSession(
            schedule = schedule,
            segment = segment,
            remainingMillis = remainingMillis,
            elapsedMillis = elapsedMillis,
            isRunning = segment != SessionSegment.IDLE,
            isPaused = isPaused,
        )

        val notification = buildNotification()
        if (segment != SessionSegment.IDLE) {
            NotificationManagerCompatHolder.from(this).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun speak(message: String) {
        if (!ttsReady) {
            pendingAnnouncement = message
            return
        }

        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val actionLabel = if (isPaused) "Resume" else "Pause"
        val actionIntent = PendingIntent.getService(
            this,
            REQUEST_TOGGLE,
            Intent(this, RunnerSessionService::class.java).apply {
                action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            Intent(this, RunnerSessionService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val contentText = when {
            segment == SessionSegment.IDLE -> "Ready for ${formatMmSs(runSeconds)} run / ${formatMmSs(walkSeconds)} walk"
            isPaused -> "${segmentLabel(segment)} paused at ${formatRemaining(remainingMillis)}"
            else -> "${segmentLabel(segment)} • ${formatRemaining(remainingMillis)} left"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_runner)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setOngoing(segment != SessionSegment.IDLE)
            .addAction(0, actionLabel, actionIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val manager = getSystemService(NotificationManager::class.java)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)

        val channel = NotificationChannel(
            CHANNEL_ID,
            "Runner rehab session",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Controls for active rehab interval session"
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }

        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "runner_rehab_session_controls"
        private const val LEGACY_CHANNEL_ID = "runner_rehab_session"
        private const val NOTIFICATION_ID = 7
        private const val COUNTDOWN_MILLIS = 3_000L
        private const val REQUEST_OPEN_APP = 100
        private const val REQUEST_TOGGLE = 101
        private const val REQUEST_STOP = 102
        private const val EXTRA_RUN_SECONDS = "run_seconds"
        private const val EXTRA_WALK_SECONDS = "walk_seconds"

        const val ACTION_START = "com.runnerrehab.action.START"
        const val ACTION_PAUSE = "com.runnerrehab.action.PAUSE"
        const val ACTION_RESUME = "com.runnerrehab.action.RESUME"
        const val ACTION_STOP = "com.runnerrehab.action.STOP"

        fun start(context: Context, runSeconds: Int, walkSeconds: Int) {
            val intent = Intent(context, RunnerSessionService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RUN_SECONDS, runSeconds)
                putExtra(EXTRA_WALK_SECONDS, walkSeconds)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            context.startService(Intent(context, RunnerSessionService::class.java).apply { action = ACTION_PAUSE })
        }

        fun resume(context: Context) {
            context.startService(Intent(context, RunnerSessionService::class.java).apply { action = ACTION_RESUME })
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RunnerSessionService::class.java).apply { action = ACTION_STOP })
        }
    }
}

private object NotificationManagerCompatHolder {
    fun from(context: Context): NotificationManager {
        return context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }
}
