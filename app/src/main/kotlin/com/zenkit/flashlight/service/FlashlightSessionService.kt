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
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.zenkit.flashlight.FlashlightApplication
import com.zenkit.flashlight.MainActivity
import com.zenkit.flashlight.R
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
 * 手电筒会话前台服务：驱动 [SOS 节奏][com.zenkit.flashlight.domain.SosPattern] 与定时关闭倒计时，
 * 并显示可一键关闭的常驻通知，使切到后台或锁屏后仍能继续工作。
 *
 * 状态与界面共用同一个 [com.zenkit.flashlight.ui.FlashlightViewModel]；
 * 所有硬件操作仍由 ViewModel 同步执行，服务只负责计时与通知。
 */
class FlashlightSessionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var sosJob: Job? = null
    private var timerJob: Job? = null

    private val container get() = (application as FlashlightApplication).container
    private val viewModel get() = container.flashlightViewModel

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            viewModel.stopActiveLight()
            val state = viewModel.uiState.value
            FlashlightWidgetUpdater.updateAll(this)
            if (!state.needsSession) {
                stopSelf()
                return START_NOT_STICKY
            }
            // 熄灭失败时保留会话与通知，用户可再次关闭，定时倒计时也不会因服务退出而停摆。
            startAsForeground()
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
        if (sosJob?.isActive != true) {
            sosJob = scope.launch {
                while (isActive && viewModel.uiState.value.isSos) {
                    val durationMs = viewModel.performNextSosStep()
                    if (durationMs <= 0L) break
                    delay(durationMs)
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
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FlashlightSessionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = when {
            state.isSos -> getString(R.string.session_notification_sos_title)
            state.hasActiveTimer -> getString(R.string.session_notification_timer_title)
            else -> getString(R.string.session_notification_idle_title)
        }
        val text = when {
            state.isSos && state.hasActiveTimer -> getString(
                R.string.session_notification_sos_and_timer_text,
                formatRemaining(state.timerRemainingSeconds),
            )
            state.isSos -> getString(R.string.session_notification_sos_text)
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
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.session_notification_stop_action), stopIntent)
            .build()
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
        sosJob = null
        timerJob = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        FlashlightWidgetUpdater.updateAll(this)
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.zenkit.flashlight.action.STOP_SESSION"
        private const val CHANNEL_ID = "flashlight_session"
        private const val NOTIFICATION_ID = 1001

        /**
         * 按当前状态同步会话服务：SOS / 定时运行中则拉起前台服务，否则停止。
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
