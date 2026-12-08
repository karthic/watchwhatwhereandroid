package com.watchwhatwhere.app.data.rooms

import android.content.Context
import androidx.core.content.edit
import com.watchwhatwhere.app.data.api.RoomsApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the Rooms remember on this device: the people whose chat messages the user hid (spec
 * F14.14: per device, every room) and whether the old WebView cookie store was cleared once
 * (spec Appendix C).
 */
@Singleton
class RoomPrefs @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _hiddenUsers = MutableStateFlow(prefs.getStringSet(KEY_HIDDEN, null)?.toSet().orEmpty())

    /** User ids whose chat messages and whispers are not shown. */
    val hiddenUsers: StateFlow<Set<String>> = _hiddenUsers.asStateFlow()

    fun hide(userId: String) = save(_hiddenUsers.value + userId)

    fun show(userId: String) = save(_hiddenUsers.value - userId)

    /**
     * App versions up to 1.0.6 kept the site session in the WebView cookie store, which 1.1.0
     * never cleared: true once it has been cleared, before the first player WebView.
     */
    var webViewCookiesCleared: Boolean
        get() = prefs.getBoolean(KEY_COOKIES_CLEARED, false)
        set(value) = prefs.edit { putBoolean(KEY_COOKIES_CLEARED, value) }

    private fun save(ids: Set<String>) {
        _hiddenUsers.value = ids
        prefs.edit { putStringSet(KEY_HIDDEN, HashSet(ids)) }
    }

    private companion object {
        const val PREFS = "rooms"
        const val KEY_HIDDEN = "hidden_room_users"
        const val KEY_COOKIES_CLEARED = "webview_cookies_cleared"
    }
}

@Module
@InstallIn(SingletonComponent::class)
object RoomsModule {
    @Provides
    @Singleton
    fun provideRoomsApi(retrofit: Retrofit): RoomsApi = retrofit.create(RoomsApi::class.java)
}
