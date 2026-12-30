package com.zenkit.flashlight.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.zenkit.flashlight.FlashlightApplication
import com.zenkit.flashlight.MainActivity
import com.zenkit.flashlight.R
import com.zenkit.flashlight.domain.SessionAction
import com.zenkit.flashlight.domain.StrobeClock
import com.zenkit.flashlight.domain.StrobeMode
import com.zenkit.flashlight.domain.StrobePattern
import com.zenkit.flashlight.ui.FlashlightUiState
import com.zenkit.flashlight.widget.FlashlightWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 手电筒会话前台服务：驱动 [SOS 节奏][com.zenkit.flashlight.domain.SosPattern]、
 * [爆闪 / 信标节奏][com.zenkit.flashlight.domain.StrobePattern] 与定时关闭倒计时，
 * 并在需要时（含用户开启的常亮常驻通知）显示带亮度 ±5%、循环定时与关闭动作的通知，
 * 使切到后台或锁屏后仍能继续工作并从通知栏控制。
 *
 * 状态与界面共用同一个 [com.zenkit.flashlight.ui.FlashlightViewModel]；
 * 所有硬件操作仍由 ViewModel 同步执行，服务只负责计时、动作分发与通知。
 */
class FlashlightSessionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var blinkJob: Job? = null
    private var blinkSignature: String? = null
    private var timerJob: Job? = null

    private val container get() = (application as FlashlightApplication).container
    private val viewModel get() = container.flashlightViewModel

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = SessionAction.fromIntentAction(intent?.action)
        if (action != null) {
            // 从通知进入时可能通过 startForegroundService 拉起服务，先满足前台时限再分发动作。
            startAsForeground()
            viewModel.executeSessionAction(action)
            val state = viewModel.uiState.value
            FlashlightWidgetUpdater.updateAll(this)
            if (!state.needsSession) {
                stopSelf()
                return START_NOT_STICKY
            }
            // 熄灭失败或仍有时钟 / 闪烁 / 常亮通知时保留会话与通知，用户可再次操作。
            ensureSessionJobs()
            return START_STICKY
        }
        // startForegroundService 启动后必须尽快进入前台，即使当前已无会话待执行。
        startAsForeground()
        ensureSessionJobs()
        FlashlightWidgetUpdater.updateAll(this)
        return START_STICKY
    }

    private fun startAsForeground() {
        val notification = buildNotification(viewModel.uiState.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureSessionJobs() {
        val state = viewModel.uiState.value
        val signature = blinkSignatureFor(state)
        if (signature == null) {
            blinkJob?.cancel()
            blinkJob = null
            blinkSignature = null
        } else if (blinkSignature != signature || blinkJob?.isActive != true) {
            blinkJob?.cancel()
            blinkSignature = signature
            blinkJob = scope.launch {
                var previousDeadline = 0L
                while (isActive) {
                    val current = viewModel.uiState.value
                    if (blinkSignatureFor(current) != signature) break
                    val durationMs = if (current.isSos) {
                        viewModel.performNextSosStep()
                    } else {
                        viewModel.performNextStrobeStep()
                    }
                    if (durationMs <= 0L) break
                    val now = SystemClock.uptimeMillis()
                    val deadline = StrobeClock.nextDeadline(previousDeadline, now, durationMs)
                    previousDeadline = deadline
                    delay((deadline - SystemClock.uptimeMillis()).coerceAtLeast(1L))
                }
                maybeStopSelf()
            }
        }
        if (timerJob?.isActive != true) {
            timerJob = scope.launch {
                while (isActive) {
                    val state = viewModel.uiState.value
                    if (!state.hasActiveTimer) break
                    delay(1_000L)
                    viewModel.tickTimer()
                    refreshNotification()
                }
                maybeStopSelf()
            }
        }
        refreshNotification()
    }

    /** 闪烁节奏签名：SOS 速度、爆闪 / 信标模式或频率变化时重启驱动循环。 */
    private fun blinkSignatureFor(state: FlashlightUiState): String? = when {
        state.isSos -> "sos:${state.settings.sosSpeed.name}"
        state.isStrobe -> "strobe:${state.strobeMode.name}:${state.strobeFrequencyTenths}"
        else -> null
    }

    private fun maybeStopSelf() {
        val state = viewModel.uiState.value
        FlashlightWidgetUpdater.updateAll(this)
        if (!state.needsSession) {
            stopSelf()
        }
    }

    private fun refreshNotification() {
        val state = viewModel.uiState.value
        if (!state.needsSession) return
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun buildNotification(state: FlashlightUiState): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = actionIntent(SessionAction.STOP, requestCode = 1)
        val brightnessDownIntent = actionIntent(SessionAction.BRIGHTNESS_DOWN, requestCode = 2)
        val brightnessUpIntent = actionIntent(SessionAction.BRIGHTNESS_UP, requestCode = 3)
        val timerIntent = actionIntent(SessionAction.CYCLE_TIMER, requestCode = 4)
        val steadyNotification = state.isOn && !state.isBlinking && state.settings.steadyNotification
        val title = when {
            state.isSos -> getString(R.string.session_notification_sos_title)
            state.isStrobe -> if (state.strobeMode == StrobeMode.BEACON) {
                getString(R.string.session_notification_beacon_title)
            } else {
                getString(R.string.session_notification_strobe_title)
            }

            steadyNotification -> getString(R.string.session_notification_steady_title)
            state.hasActiveTimer -> getString(R.string.session_notification_timer_title)
            else -> getString(R.string.session_notification_idle_title)
        }
        val frequencyText = StrobePattern.formatHz(state.strobeFrequencyTenths)
        val text = when {
            state.isSos && state.hasActiveTimer -> getString(
                R.string.session_notification_sos_and_timer_text,
                formatRemaining(state.timerRemainingSeconds),
            )

            state.isSos -> getString(R.string.session_notification_sos_text)
            state.isStrobe && state.hasActiveTimer -> getString(
                R.string.session_notification_blink_and_timer_text,
                frequencyText,
                formatRemaining(state.timerRemainingSeconds),
            )

            state.isStrobe && state.strobeMode == StrobeMode.BEACON -> getString(
                R.string.session_notification_beacon_text,
                frequencyText,
            )

            state.isStrobe -> getString(R.string.session_notification_strobe_text, frequencyText)
            steadyNotification && state.hasActiveTimer -> if (state.usesScreenFill) {
                getString(
                    R.string.session_notification_fill_and_timer_text,
                    state.brightnessPercent,
                    formatRemaining(state.timerRemainingSeconds),
                )
            } else {
                getString(
                    R.string.session_notification_steady_and_timer_text,
                    state.brightnessPercent,
                    formatRemaining(state.timerRemainingSeconds),
                )
            }

            steadyNotification -> if (state.usesScreenFill) {
                getString(R.string.session_notification_fill_text, state.brightnessPercent)
            } else {
                getString(R.string.session_notification_steady_text, state.brightnessPercent)
            }

            state.hasActiveTimer -> getString(
                R.string.session_notification_timer_text,
                formatRemaining(state.timerRemainingSeconds),
            )

            else -> getString(R.string.session_notification_idle_text)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_flashlight)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            // 折叠态只显示前 3 个动作，把“关闭”放在第 3 位；展开后可看到第 4 个“定时”。
            .addAction(
                0,
                getString(R.string.session_notification_brightness_down_action),
                brightnessDownIntent,
            )
            .addAction(
                0,
                getString(R.string.session_notification_brightness_up_action),
                brightnessUpIntent,
            )
            .addAction(0, getString(R.string.session_notification_stop_action), stopIntent)
            .addAction(0, getString(R.string.session_notification_timer_action), timerIntent)
            .build()
    }

    private fun actionIntent(action: SessionAction, requestCode: Int): PendingIntent {
        val intent = Intent(this, FlashlightSessionService::class.java)
            .setAction(action.intentAction)
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun formatRemaining(totalSeconds: Int): String {
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.session_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.session_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        scope.cancel()
        blinkJob = null
        blinkSignature = null
        timerJob = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        FlashlightWidgetUpdater.updateAll(this)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "flashlight_session"
        private const val NOTIFICATION_ID = 1001

        /**
         * 按当前状态同步会话服务：SOS / 爆闪 / 定时运行中则拉起前台服务，否则停止。
         * 外部快捷入口等后台场景可能受前台服务启动限制，这里吞掉启动异常避免崩溃。
         */
        fun sync(context: Context, state: FlashlightUiState) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, FlashlightSessionService::class.java)
            if (state.needsSession) {
                runCatching { ContextCompat.startForegroundService(appContext, intent) }
            } else {
                appContext.stopService(intent)
            }
        }
    }
}
