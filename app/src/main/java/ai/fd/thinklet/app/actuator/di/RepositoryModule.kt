package ai.fd.thinklet.app.actuator.di

import ai.fd.thinklet.app.actuator.data.repository.AppLauncherRepositoryImpl
import ai.fd.thinklet.app.actuator.data.repository.ConfigRepositoryImpl
import ai.fd.thinklet.app.actuator.data.repository.NetworkAddressRepositoryImpl
import ai.fd.thinklet.app.actuator.data.repository.TtsRepositoryImpl
import ai.fd.thinklet.app.actuator.data.repository.VolumeRepositoryImpl
import ai.fd.thinklet.app.actuator.domain.repository.AppLauncherRepository
import ai.fd.thinklet.app.actuator.domain.repository.ConfigRepository
import ai.fd.thinklet.app.actuator.domain.repository.NetworkAddressRepository
import ai.fd.thinklet.app.actuator.domain.repository.TtsRepository
import ai.fd.thinklet.app.actuator.domain.repository.VolumeRepository
import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Repository層の依存性を提供するHilt Module */
@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideVolumeRepository(@ApplicationContext context: Context): VolumeRepository {
        return VolumeRepositoryImpl(context)
    }

    @Provides
    @Singleton
    fun provideTtsRepository(@ApplicationContext context: Context): TtsRepository {
        return TtsRepositoryImpl(context)
    }

    @Provides
    @Singleton
    fun provideAppLauncherRepository(@ApplicationContext context: Context): AppLauncherRepository {
        return AppLauncherRepositoryImpl(context)
    }

    @Provides
    @Singleton
    fun provideConfigRepository(@ApplicationContext context: Context): ConfigRepository {
        // 置き場所は、読み込みのたびに求める(ストレージが、あとから使えなくなっても検出するため)。
        // 使えないときは null になり、Repository が不正として扱う(認証なしで起動しない)
        return ConfigRepositoryImpl(directoryProvider = { context.getExternalFilesDir(null) })
    }

    @Provides
    @Singleton
    fun provideNetworkAddressRepository(): NetworkAddressRepository {
        return NetworkAddressRepositoryImpl()
    }
}
