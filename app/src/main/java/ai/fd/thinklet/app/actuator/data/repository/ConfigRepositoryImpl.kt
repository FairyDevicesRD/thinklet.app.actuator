package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult
import ai.fd.thinklet.app.actuator.domain.repository.ConfigRepository
import java.io.File
import java.io.IOException

/**
 * 設定リポジトリの実装
 * 指定されたファイル(actuator_config.json)を読み込む。
 * Context ではなく File を受け取るので、JVM の単体テストができる。
 */
internal class ConfigRepositoryImpl(
    private val file: File
) : ConfigRepository {

    override fun load(): ConfigLoadResult {
        if (!file.exists()) {
            return ConfigLoadResult.NotFound
        }

        val text = try {
            file.readText(Charsets.UTF_8)
        } catch (e: IOException) {
            return ConfigLoadResult.Invalid("ファイルを読めません: ${e.message}")
        } catch (e: SecurityException) {
            return ConfigLoadResult.Invalid("ファイルを読む権限がありません: ${e.message}")
        }

        return ActuatorConfigParser.parse(text)
    }
}
