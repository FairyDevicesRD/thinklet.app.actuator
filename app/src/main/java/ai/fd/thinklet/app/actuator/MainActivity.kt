package ai.fd.thinklet.app.actuator

import ai.fd.thinklet.app.actuator.data.service.McpServerService
import ai.fd.thinklet.app.actuator.domain.model.ServerStatus
import ai.fd.thinklet.app.actuator.ui.MainViewModel
import ai.fd.thinklet.app.actuator.ui.theme.ActuatorTheme
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay

private const val IP_REFRESH_INTERVAL_MS = 5_000L

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { ActuatorTheme { MainScreen() } }
    }

    override fun onStart() {
        super.onStart()
        // 画面が前面に出るたびに、サービスを開始する。
        // 通知の「停止」で止めたあと、画面が残ったままでも、アプリを開き直せば、サーバーが再び起動する(onCreate だけでは起動しない)。
        // 起動中・稼働中なら、サーバーは何もしない。起動に失敗した後は、設定を直して開き直せば、再び試す
        startForegroundService(Intent(this, McpServerService::class.java))
    }
}

@Composable
fun MainScreen(viewModel: MainViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // 画面が表示されている間、IP アドレスを定期的に取得し直す(DHCP や Wi-Fi の切り替えに追従するため)
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refreshAddresses()
                delay(IP_REFRESH_INTERVAL_MS)
            }
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        ServerInfo(
            ipAddress = uiState.ipAddress,
            otherAddresses = uiState.otherAddresses,
            port = uiState.port,
            serverStatus = uiState.serverStatus,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

@Composable
fun ServerInfo(
    ipAddress: String,
    port: Int,
    serverStatus: ServerStatus,
    modifier: Modifier = Modifier,
    otherAddresses: List<String> = emptyList(),
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "MCP Server",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )

        val (statusLabel, statusColor) =
            when (serverStatus) {
                is ServerStatus.Running -> "Running" to MaterialTheme.colorScheme.primary
                ServerStatus.Starting -> "Starting..." to MaterialTheme.colorScheme.onSurface
                ServerStatus.Stopped -> "Stopped" to MaterialTheme.colorScheme.onSurface
                is ServerStatus.Failed -> "Failed" to MaterialTheme.colorScheme.error
            }
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.titleMedium,
            color = statusColor,
            modifier = Modifier.padding(top = 8.dp),
        )

        when (serverStatus) {
            is ServerStatus.Running -> {
                Text(
                    text = "Server Address:",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 32.dp),
                )
                Text(
                    text = "http://$ipAddress:$port/mcp",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 8.dp),
                )
                // 認証なしのときは、誰でも操作できることを、目立つ色で知らせる
                Text(
                    text = if (serverStatus.authEnabled) "認証: あり" else "認証: なし(同じネットワークの誰でも操作できます)",
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        if (serverStatus.authEnabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    modifier = Modifier.padding(top = 16.dp),
                )
            }

            is ServerStatus.Failed -> {
                Text(
                    text = serverStatus.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 24.dp, start = 24.dp, end = 24.dp),
                )
            }

            ServerStatus.Starting,
            ServerStatus.Stopped -> Unit
        }

        Text(
            text = "IP: $ipAddress",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 16.dp),
        )
        otherAddresses.forEach {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Text(
            text = "Port: $port",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
fun ServerInfoPreview() {
    ActuatorTheme {
        ServerInfo(
            ipAddress = "192.168.1.100",
            port = 9000,
            serverStatus = ServerStatus.Running(authEnabled = false),
        )
    }
}
