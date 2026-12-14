// Modified by n-IA-hane for Companion Phone, an independent Android build. See NOTICE.
package io.homeassistant.companion.android.settings.server

import androidx.preference.PreferenceDataStore

interface ServerSettingsPresenter {
    fun init(view: ServerSettingsView, serverId: Int)
    fun getPreferenceDataStore(): PreferenceDataStore
    suspend fun deleteServer()
    fun onFinish()

    /** Whether incoming calls are enabled for this registration. */
    suspend fun acceptsNativeCalls(): Boolean

    /** Update the server-specific opt-in, returning false if registration failed. */
    suspend fun setNativeCallsEnabled(enabled: Boolean): Boolean

    suspend fun hasMultipleServers(): Boolean
    fun updateServerName()
    fun updateUrlStatus()
    fun hasWifi(): Boolean
    fun clearSsids()

    fun setAppActive(active: Boolean)

    suspend fun serverURL(): String?

    suspend fun getAllowInsecureConnection(): Boolean?
}
