package ai.fd.thinklet.app.actuator.di

import ai.fd.thinklet.app.actuator.data.mcp.McpServerManager
import ai.fd.thinklet.app.actuator.domain.repository.ServerStatusRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * MCP関連の依存性を提供するHilt Module
 *
 * McpServerManager は @Singleton + @Inject constructor で提供される。
 * ここでは、サーバーの状態を公開するインターフェースに、同じインスタンスを割り当てる。
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class McpModule {

    @Binds
    abstract fun bindServerStatusRepository(manager: McpServerManager): ServerStatusRepository
}
