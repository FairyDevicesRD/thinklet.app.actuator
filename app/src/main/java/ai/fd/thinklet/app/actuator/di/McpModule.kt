package ai.fd.thinklet.app.actuator.di

import ai.fd.thinklet.app.actuator.data.mcp.McpServerManager
import ai.fd.thinklet.app.actuator.domain.usecase.app.LaunchAppUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.tts.SpeakTextUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeDownUseCase
import ai.fd.thinklet.app.actuator.domain.usecase.volume.VolumeUpUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * MCP関連の依存性を提供するHilt Module
 */
@Module
@InstallIn(SingletonComponent::class)
object McpModule {

    @Provides
    @Singleton
    fun provideMcpServerManager(
        volumeUpUseCase: VolumeUpUseCase,
        volumeDownUseCase: VolumeDownUseCase,
        speakTextUseCase: SpeakTextUseCase,
        launchAppUseCase: LaunchAppUseCase
    ): McpServerManager {
        return McpServerManager(
            volumeUpUseCase = volumeUpUseCase,
            volumeDownUseCase = volumeDownUseCase,
            speakTextUseCase = speakTextUseCase,
            launchAppUseCase = launchAppUseCase
        )
    }
}
