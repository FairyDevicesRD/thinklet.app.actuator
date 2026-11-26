package ai.fd.thinklet.app.actuator.domain.repository

/** 他のアプリケーションを起動するリポジトリインターフェース */
interface AppLauncherRepository {
    /**
     * 指定されたパッケージ名のアプリを起動する
     *
     * @param packageName 起動するアプリのパッケージ名
     * @return 成功した場合は Result.success、失敗した場合は Result.failure
     */
    suspend fun launchApp(packageName: String): Result<Unit>
}
