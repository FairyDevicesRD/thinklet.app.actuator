package ai.fd.thinklet.app.actuator.domain.usecase.server

import ai.fd.thinklet.app.actuator.domain.model.LocalAddress
import ai.fd.thinklet.app.actuator.domain.repository.NetworkAddressRepository
import javax.inject.Inject

/** 端末の IPv4 アドレスを取得するユースケース */
class GetLocalAddressesUseCase
@Inject
constructor(private val networkAddressRepository: NetworkAddressRepository) {
    operator fun invoke(): List<LocalAddress> = networkAddressRepository.localAddresses()
}
