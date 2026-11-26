package ai.fd.thinklet.app.actuator.data.repository

import ai.fd.thinklet.app.actuator.domain.model.ConfigLoadResult
import ai.fd.thinklet.app.actuator.domain.repository.ConfigRepository

/**
 * 設定ファイルの置き場所を確保できないときの Repository
 *
 * 外部ストレージが使えないときに、別の場所を見に行って「設定なし(認証なし)」になると、
 * 認証を意図した設定があっても、気づかず認証なしで起動してしまう。そのため、常に不正として扱い、サーバーを起動させない。
 */
internal class UnavailableConfigRepository(
    private val reason: String
) : ConfigRepository {
    override fun load(): ConfigLoadResult = ConfigLoadResult.Invalid(reason)
}
