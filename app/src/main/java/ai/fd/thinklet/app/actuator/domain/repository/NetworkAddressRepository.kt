package ai.fd.thinklet.app.actuator.domain.repository

import ai.fd.thinklet.app.actuator.domain.model.LocalAddress

/** 端末のネットワークアドレスを提供するリポジトリインターフェース */
interface NetworkAddressRepository {
    /**
     * 他の機器から接続に使える IPv4 アドレスを、使う価値の高い順に返す
     *
     * 見つからなければ、空のリスト。
     */
    fun localAddresses(): List<LocalAddress>
}
