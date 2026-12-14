package com.kex.pocket.core.network

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val HTTP_CACHE_SIZE_BYTES = 10L * 1024L * 1024L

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

    @OptIn(ExperimentalSerializationApi::class)
    @Provides
    @Singleton
    @Named("restJson")
    fun provideRestJson(): Json = Json {
        namingStrategy = JsonNamingStrategy.SnakeCase
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideTokenRefresher(): TokenRefresher = TokenRefresher { null }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        @ApplicationContext context: Context,
        runtimeContext: RuntimeNetworkContext,
        tokenRefresher: TokenRefresher
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .cache(Cache(File(context.cacheDir, "kex_http_cache"), HTTP_CACHE_SIZE_BYTES))
        .addInterceptor(
            EnvironmentHeaderInterceptor(
                environmentProvider = { runtimeContext.environment },
                tenantIdProvider = { runtimeContext.tenantId }
            )
        )
        .addInterceptor(AuthTokenInterceptor { runtimeContext.accessToken })
        .addInterceptor(IdempotentRetryInterceptor())
        .addInterceptor(SensitiveDataRedactingLogger())
        .authenticator(OAuthTokenAuthenticator(runtimeContext, tokenRefresher))
        .build()

    @Provides
    @Singleton
    @Named("sse")
    fun provideSseOkHttpClient(baseClient: OkHttpClient): OkHttpClient = baseClient.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .cache(null)
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(
        okHttpClient: OkHttpClient,
        @Named("restJson") restJson: Json,
        config: KexBackendConfig
    ): Retrofit = Retrofit.Builder()
        .baseUrl(config.apiBaseUrl)
        .client(okHttpClient)
        .addConverterFactory(restJson.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideKexMobileApi(retrofit: Retrofit): KexMobileApi =
        retrofit.create(KexMobileApi::class.java)
}
