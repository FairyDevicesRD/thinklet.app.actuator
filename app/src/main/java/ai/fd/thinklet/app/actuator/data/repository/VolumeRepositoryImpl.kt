package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.repository.VolumeRepository
import ai.fd.thinklet.sdk.audio.VolumeControl
import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry

/**
 * 音量制御リポジトリの実装
 * THINKLET SDKのVolumeControlを使用して音量を制御
 *
 * VolumeControl は、渡された Lifecycle が STARTED の間だけ、音量の変化の受信と音量の同期を行う
 * (ON_START で受信を登録して同期し、ON_STOP で解除する)。
 * ProcessLifecycleOwner を渡すと、Activity が背面にある間や、サービスだけが再生成されたとき(Activity なし)に、
 * 例外を出さずに何もしなくなる。MCPのツールは Activity と無関係に呼ばれるので、常に STARTED の Lifecycle を渡す。
 */
internal class VolumeRepositoryImpl(
    context: Context
) : VolumeRepository {
    private val lifecycleOwner = AlwaysStartedLifecycleOwner()
    private val volumeCtrl = VolumeControl(context, lifecycleOwner.lifecycle).apply {
        enable()
    }

    override suspend fun stepUp(): Result<Unit> = runCatching {
        volumeCtrl.stepUp(enableLoop = false)
    }

    override suspend fun stepDown(): Result<Unit> = runCatching {
        volumeCtrl.stepDown(enableLoop = false)
    }

    /**
     * 作った時点から、常に STARTED の Lifecycle を持つ LifecycleOwner
     * Repository は @Singleton でプロセスと同じ寿命なので、終了させない。
     */
    private class AlwaysStartedLifecycleOwner : LifecycleOwner {
        // メインスレッド以外から作られても動くよう、スレッドの検査をしない版を使う
        private val registry = LifecycleRegistry.createUnsafe(this).apply {
            currentState = Lifecycle.State.STARTED
        }

        override val lifecycle: Lifecycle
            get() = registry
    }
}
