package ai.fd.thinklet.app.actuator.ui

import ai.fd.thinklet.app.actuator.domain.usecase.server.ObserveServerStatusUseCase
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.net.Inet4Address
import java.net.NetworkInterface
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * MainActivityのViewModel
 *
 * MCPサーバーの状態を管理
 */
@HiltViewModel
class MainViewModel @Inject constructor(observeServerStatus: ObserveServerStatusUseCase) :
    ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        updateIpAddress()
        // サーバーの状態を監視して、画面に反映する
        viewModelScope.launch {
            observeServerStatus().collect { status ->
                _uiState.update { it.copy(serverStatus = status) }
            }
        }
    }

    private fun updateIpAddress() {
        val ipAddress = getLocalIpAddress()
        _uiState.value = _uiState.value.copy(ipAddress = ipAddress)
    }

    private fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()
                val addresses = networkInterface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (!address.isLoopbackAddress && address is Inet4Address) {
                        return address.hostAddress ?: "Unknown"
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return "Unknown"
    }
}
