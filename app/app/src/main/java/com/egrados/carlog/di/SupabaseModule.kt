package com.egrados.carlog.di

import com.egrados.carlog.BuildConfig
import com.egrados.carlog.data.auth.AuthRepository
import com.egrados.carlog.data.auth.SupabaseAuthRepository
import com.egrados.carlog.data.remote.SupabaseRemoteDataSource
import com.egrados.carlog.data.sync.RemoteDataSource
import com.egrados.carlog.dev.DevAuthRepository
import com.egrados.carlog.dev.DevMode
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import javax.inject.Provider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SupabaseModule {

    /**
     * Cliente de Supabase con la URL y la clave pública (publishable). Nunca se debe usar aquí
     * la clave secret ni service_role: la seguridad la aplica RLS en la base de datos.
     */
    @Provides
    @Singleton
    fun provideSupabaseClient(): SupabaseClient {
        check(BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()) {
            "Faltan supabase.url y supabase.publishableKey en local.properties"
        }
        return createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        ) {
            install(Auth)
            install(Postgrest)
            install(Storage)
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RemoteBindingsModule {
    @Binds
    abstract fun bindRemoteDataSource(impl: SupabaseRemoteDataSource): RemoteDataSource

}

/** Elige la sesión real (Supabase) o, solo en el modo de desarrollo de depuración, la simulada. */
@Module
@InstallIn(SingletonComponent::class)
object AuthModule {
    @Provides
    @Singleton
    fun provideAuthRepository(
        real: Provider<SupabaseAuthRepository>,
        dev: Provider<DevAuthRepository>,
    ): AuthRepository = if (DevMode.isActive) dev.get() else real.get()
}
