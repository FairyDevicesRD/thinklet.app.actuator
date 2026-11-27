package ai.fd.thinklet.app.actuator.ui

import ai.fd.thinklet.app.actuator.domain.usecase.server.GetLocalAddressesUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.server.ObserveServerStatusUseCase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MainActivityのViewModel
 *
 * MCPサーバーの状態と、端末の IP アドレスを管理
 */
@HiltViewModel
class MainViewModel
@Inject
constructor(
    observeServerStatus: ObserveServerStatusUseCase,
    private val getLocalAddresses: GetLocalAddressesUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { refreshAddresses() }
        // サーバーの状態を監視して、画面に反映する
        viewModelScope.launch {
            observeServerStatus().collect { status ->
                _uiState.update { it.copy(serverStatus = status) }
            }
        }
    }

    /**
     * IP アドレスを取得し直す
     *
     * DHCP や、Wi-Fi の切り替えで変わるので、画面が表示されている間、繰り返し呼ぶ。 呼び出し元のコルーチンで実行するので、画面が非表示になれば、取得もキャンセルされる。
     */
    suspend fun refreshAddresses() {
        val addresses = withContext(Dispatchers.IO) { getLocalAddresses() }
        _uiState.update { state ->
            state.copy(
                ipAddress = addresses.firstOrNull()?.address ?: "Unknown",
                otherAddresses = addresses.drop(1).map { "${it.interfaceName}: ${it.address}" },
            )
        }
    }
}
