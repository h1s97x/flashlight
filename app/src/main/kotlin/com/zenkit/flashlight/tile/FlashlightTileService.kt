package com.zenkit.flashlight.tile

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.zenkit.flashlight.FlashlightApplication
import com.zenkit.flashlight.R
import com.zenkit.flashlight.domain.StrobeMode
import com.zenkit.flashlight.service.FlashlightSessionService
import com.zenkit.flashlight.ui.FlashlightUiState
import com.zenkit.flashlight.widget.FlashlightWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 快捷设置磁贴：展示当前手电筒状态，点击与主页主按钮等效（关闭 / 常亮切换，
 * SOS 运行中点击会整体关闭）。直接复用应用的共享 ViewModel，与界面状态保持一致。
 */
class FlashlightTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null

    private val container get() = (application as FlashlightApplication).container

    override fun onStartListening() {
        super.onStartListening()
        val viewModel = container.flashlightViewModel
        updateTile(viewModel.uiState.value)
        collectJob?.cancel()
        collectJob = scope.launch {
            viewModel.uiState.collect { state -> updateTile(state) }
        }
    }

    override fun onStopListening() {
        super.onStopListening()
        collectJob?.cancel()
        collectJob = null
    }

    override fun onClick() {
        super.onClick()
        val viewModel = container.flashlightViewModel
        viewModel.onPowerClick()
        val state = viewModel.uiState.value
        FlashlightSessionService.sync(this, state)
        FlashlightWidgetUpdater.updateAll(this)
        updateTile(state)
    }

    private fun updateTile(state: FlashlightUiState) {
        val tile = qsTile ?: return
        val unavailable = !state.hasFlash || !state.torchAvailable
        tile.label = getString(R.string.tile_label)
        tile.state = when {
            unavailable -> Tile.STATE_UNAVAILABLE
            state.isOn -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(
                when {
                    unavailable -> R.string.tile_subtitle_unavailable
                    state.isSos -> R.string.tile_subtitle_sos
                    state.isStrobe && state.strobeMode == StrobeMode.BEACON -> R.string.tile_subtitle_beacon
                    state.isStrobe -> R.string.tile_subtitle_strobe
                    state.isOn -> R.string.tile_subtitle_on
                    else -> R.string.tile_subtitle_off
                },
            )
        }
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_flashlight)
        tile.updateTile()
    }

    override fun onDestroy() {
        collectJob = null
        scope.cancel()
        super.onDestroy()
    }
}
