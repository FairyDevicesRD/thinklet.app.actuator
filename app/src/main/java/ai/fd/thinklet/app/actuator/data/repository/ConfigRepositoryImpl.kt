package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult
import ai.fd.thinklet.app.actuator.domain.repository.ConfigRepository
import java.io.File
import java.io.IOException

/**
 * 設定リポジトリの実装
 * 設定ファイル(actuator_config.json)を、指定されたディレクトリから読み込む。
 *
 * 「設定なし(認証なし)」として扱うのは、**置き場所が使えて、そこにファイルが無いときだけ**。
 * ストレージが使えない、置き場所のディレクトリを読めない、といったときは、
 * 認証を意図した設定が、読めていないだけかもしれない。「ファイルが無い」と区別して、不正(Invalid)として扱い、
 * サーバーを起動させない(気づかず認証なしで公開しないため)。
 *
 * 置き場所は、読み込みのたびに求める(ストレージが、あとから使えなくなる場合を検出するため)。
 * Context ではなく、ディレクトリを返す関数を受け取るので、JVM の単体テストができる。
 *
 * @param directoryProvider 設定ファイルを置くディレクトリを返す。使えないときは null(または例外)
 */
internal class ConfigRepositoryImpl(
    private val directoryProvider: () -> File?
) : ConfigRepository {

    override fun load(): ConfigLoadResult {
        val directory = try {
            directoryProvider()
        } catch (e: SecurityException) {
            return ConfigLoadResult.Invalid("設定ファイルの置き場所を取得する権限がありません: ${e.message}")
        } ?: return ConfigLoadResult.Invalid(
            "設定ファイルの置き場所(外部ストレージ)を使えません。端末のストレージの状態を確認してください"
        )

        // exists() は、ファイルが無いときも、置き場所にアクセスできないときも false になる。
        // 先に置き場所を確かめて、両者を区別する
        if (!directory.isDirectory || !directory.canRead()) {
            return ConfigLoadResult.Invalid(
                "設定ファイルの置き場所を読めません(ストレージが使えない、または権限がありません)"
            )
        }

        val file = File(directory, FILE_NAME)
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

    companion object {
        /** 設定ファイルの名前 */
        const val FILE_NAME = "actuator_config.json"
    }
}
