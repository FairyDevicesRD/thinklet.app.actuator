package ai.fd.thinklet.app.actuator.domain.repository

import ai.fd.thinklet.app.actuator.domain.model.LaunchApp

/** 他のアプリケーションを起動するリポジトリインターフェース */
interface AppLauncherRepository {
    /**
     * 指定されたアプリの起動を要求する
     *
     * @param app 起動するアプリ(設定ファイルの `launchApps` の 1 項目)
     * @return 要求が受け付けられた場合は Result.success、失敗した場合は Result.failure
     */
    suspend fun launchApp(app: LaunchApp): Result<Unit>
}
