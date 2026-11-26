package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.repository.AppLauncherRepository
import android.content.Context
import android.content.Intent

/**
 * アプリ起動リポジトリの実装
 *
 * PackageManagerを使用して他のアプリケーションを起動
 */
internal class AppLauncherRepositoryImpl(private val context: Context) : AppLauncherRepository {
    override suspend fun launchApp(packageName: String): Result<Unit> = runCatching {
        val packageManager = context.packageManager
        val intent =
            packageManager.getLaunchIntentForPackage(packageName)
                ?: throw IllegalStateException("App not found: $packageName")

        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)

        context.startActivity(intent)
    }
}
