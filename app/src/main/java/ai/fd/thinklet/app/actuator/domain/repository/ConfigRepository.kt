package ai.fd.thinklet.app.actuator.domain.repository

import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult

/** Actuator の設定を読み込むリポジトリインターフェース */
interface ConfigRepository {
    /**
     * 設定を読み込む
     *
     * 設定ファイルが無ければ [ConfigLoadResult.NotFound]、あるが読めなければ [ConfigLoadResult.Invalid] を返す。
     */
    fun load(): ConfigLoadResult
}
