package ai.fd.thinklet.app.actuator

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Actuatorアプリケーションクラス
 *
 * Hiltによる依存性注入を有効化
 */
@HiltAndroidApp class ActuatorApplication : Application()
