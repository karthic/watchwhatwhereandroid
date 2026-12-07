package com.watchwhatwhere.app.data

import android.content.Context
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.cache.ResponseCache
import com.watchwhatwhere.app.data.net.ConnectivityObserver
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AdultFilter
import com.watchwhatwhere.app.data.repository.AdultListSource
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.ProfileRepository
import com.watchwhatwhere.app.data.repository.SessionProbe
import com.watchwhatwhere.app.data.repository.SiteJson
import com.watchwhatwhere.app.di.SignOutHook
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    /** Saved copies of public JSON in the cache folder (the system may clear it when space is low). */
    @Provides
    @Singleton
    fun provideResponseCache(@ApplicationContext context: Context): ResponseCache =
        ResponseCache(
            dir = File(context.cacheDir, "public_json"),
            legacyDirs = listOf(File(context.cacheDir, "api_cache"))
        )

    @Provides
    @Singleton
    fun provideAdultFilter(
        @ApplicationContext context: Context,
        api: WatchWhatWhereApi,
        json: Json,
        configRepository: MobileConfigRepository
    ): AdultFilter = AdultFilter(
        file = File(context.noBackupFilesDir, "adult_titles.json"),
        json = json,
        source = AdultListSource { type, offset ->
            val genre = AdultFilter.ADULT_GENRE
            val response = if (offset == 0) api.getTypesWithGenre(type, genre)
            else api.getTypesWithGenreAndOffset(type, genre, offset)
            when {
                response.code() == 404 -> {
                    response.errorBody()?.close()
                    emptyList()
                }
                !response.isSuccessful -> {
                    response.errorBody()?.close()
                    throw HttpException(response)
                }
                else -> SiteJson.parseIds(response.body()?.use { it.string() }.orEmpty())
            }
        },
        pageSize = { configRepository.config.value?.api?.paginationSize?.takeIf { it > 0 } ?: AdultFilter.DEFAULT_PAGE_SIZE }
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {
    /** The default share list belongs to the signed-in account: forgotten on sign-out. */
    @Binds
    @IntoSet
    abstract fun bindProfileSignOutHook(repository: ProfileRepository): SignOutHook

    /** Confirms a "nobody is signed in" reply with a session check (spec F1.3). */
    @Binds
    abstract fun bindSessionProbe(repository: AuthRepository): SessionProbe

    @Binds
    abstract fun bindNetworkStatus(observer: ConnectivityObserver): NetworkStatus
}
