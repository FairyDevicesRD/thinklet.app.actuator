package ai.fd.thinklet.app.actuator.di

import ai.fd.mimi.client.engine.MimiNetworkEngine
import ai.fd.mimi.client.engine.ktor.Ktor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import javax.inject.Singleton

/**
 * ネットワーク関連の依存性を提供するHilt Module
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideHttpClient(): HttpClient {
        return HttpClient(CIO)
    }

    @Provides
    @Singleton
    fun provideMimiNetworkEngineFactory(
        httpClient: HttpClient
    ): MimiNetworkEngine.Factory {
        return MimiNetworkEngine.Ktor(httpClient)
    }
}
