package io.homeassistant.companion.android.calls

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import io.homeassistant.companion.android.common.util.supportsNativeCalls

internal fun Context.canReceiveNativeCalls(): Boolean = supportsNativeCalls() &&
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
    getSystemService(NotificationManager::class.java).areNotificationsEnabled()
