package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.LaunchApp
import ai.fd.thinklet.app.actuator.domain.model.LaunchExtraValue
import ai.fd.thinklet.app.actuator.domain.repository.AppLauncherRepository
import android.content.Context
import android.content.Intent

/**
 * アプリ起動リポジトリの実装
 *
 * 設定の [LaunchApp] から Intent を組み立てて、他のアプリを起動する。
 */
internal class AppLauncherRepositoryImpl(private val context: Context) : AppLauncherRepository {
    override suspend fun launchApp(app: LaunchApp): Result<Unit> = runCatching {
        val intent = buildIntent(app)
        try {
            context.startActivity(intent)
        } catch (e: RuntimeException) {
            // ActivityNotFoundException と SecurityException は、直す手がかりのある文言にする
            throw IllegalStateException(launchFailureMessage(app, e), e)
        }
    }

    private fun buildIntent(app: LaunchApp): Intent {
        val intent =
            if (app.className != null) {
                Intent().setClassName(app.packageName, app.className)
            } else {
                context.packageManager.getLaunchIntentForPackage(app.packageName)
                    ?: throw IllegalStateException("アプリが入っていないか、起動できる画面がありません: ${app.packageName}")
            }
        app.action?.let { intent.action = it }
        app.extras.forEach { extra ->
            when (val value = extra.value) {
                is LaunchExtraValue.Text -> intent.putExtra(extra.key, value.value)
                is LaunchExtraValue.Number -> intent.putExtra(extra.key, value.value)
            }
        }
        intent.addFlags(app.flags.toFlagBits())
        return intent
    }
}
