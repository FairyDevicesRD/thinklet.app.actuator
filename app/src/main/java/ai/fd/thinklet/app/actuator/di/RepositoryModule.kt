package ai.fd.thinklet.app.actuator.di

import ai.fd.mimi.client.engine.MimiNetworkEngine
import ai.fd.thinklet.app.actuator.data.repository.AppLauncherRepositoryImpl
import ai.fd.thinklet.app.actuator.data.repository.TtsRepositoryImpl
import ai.fd.thinklet.app.actuator.data.repository.VolumeRepositoryImpl
import ai.fd.thinklet.app.actuator.domain.repository.AppLauncherRepository
import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import ai.fd.thinklet.app.actuator.domain.repository.VolumeRepository
import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Repository層の依存性を提供するHilt Module
 */
@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideVolumeRepository(
        @ApplicationContext context: Context
    ): VolumeRepository {
        return VolumeRepositoryImpl(context)
    }

    @Provides
    @Singleton
    fun provideTtsRepository(
        engineFactory: MimiNetworkEngine.Factory
    ): TtsRepository {
        return TtsRepositoryImpl(engineFactory)
    }

    @Provides
    @Singleton
    fun provideAppLauncherRepository(
        @ApplicationContext context: Context
    ): AppLauncherRepository {
        return AppLauncherRepositoryImpl(context)
    }
}
