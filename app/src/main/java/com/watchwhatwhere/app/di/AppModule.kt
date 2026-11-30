package com.watchwhatwhere.app.di

import com.watchwhatwhere.app.data.api.AppAuthApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import retrofit2.Retrofit
import javax.inject.Qualifier
import javax.inject.Singleton

/** A scope that lives as long as the app process, for work that must outlive a screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/**
 * Something that holds per-account data and must forget it when the user signs out (so the
 * next account on the device never sees it). Contribute with @Binds @IntoSet.
 *
 * AuthRepository runs the hooks while it holds its session lock (on Sign out, and when a session
 * check finds the session ended), so [onSignedOut] must never call back into it (checkSession,
 * logout or a sign-in): that would wait on the lock forever.
 */
interface SignOutHook {
    suspend fun onSignedOut()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppBindings {
    @Multibinds
    abstract fun signOutHooks(): Set<SignOutHook>
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideAppAuthApi(retrofit: Retrofit): AppAuthApi = retrofit.create(AppAuthApi::class.java)
}
