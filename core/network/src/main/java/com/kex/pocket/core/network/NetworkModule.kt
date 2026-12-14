package com.kex.pocket.core.network

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideBackendConfig(): KexBackendConfig = KexBackendConfig(
        apiBaseUrl = BuildConfig.KEX_API_BASE_URL,
        a2aBaseUrl = BuildConfig.KEX_A2A_BASE_URL
    )

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(runtimeContext: RuntimeNetworkContext): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .addInterceptor(
            EnvironmentHeaderInterceptor(
                environmentProvider = { runtimeContext.environment },
                tenantIdProvider = { runtimeContext.tenantId }
            )
        )
        .addInterceptor(AuthTokenInterceptor { runtimeContext.accessToken })
        .addInterceptor(SensitiveDataRedactingLogger())
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        json: Json,
        config: KexBackendConfig
    ): Retrofit = Retrofit.Builder()
        .baseUrl(config.apiBaseUrl)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideKexMobileApi(retrofit: Retrofit): KexMobileApi =
        retrofit.create(KexMobileApi::class.java)
}
