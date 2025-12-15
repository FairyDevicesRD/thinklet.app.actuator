package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.repository.VolumeRepository
import ai.fd.thinklet.sdk.audio.VolumeControl
import android.content.Context
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * 音量制御リポジトリの実装
 * THINKLET SDKのVolumeControlを使用して音量を制御
 */
internal class VolumeRepositoryImpl(
    context: Context
) : VolumeRepository {
    private val lifecycle = ProcessLifecycleOwner.get().lifecycle
    private val volumeCtrl = VolumeControl(context, lifecycle).apply {
        enable()
    }

    override suspend fun stepUp(): Result<Unit> = runCatching {
        volumeCtrl.stepUp(enableLoop = false)
    }

    override suspend fun stepDown(): Result<Unit> = runCatching {
        volumeCtrl.stepDown(enableLoop = false)
    }
}
