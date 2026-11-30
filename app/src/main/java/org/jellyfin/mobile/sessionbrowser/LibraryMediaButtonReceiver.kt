package org.jellyfin.mobile.sessionbrowser

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.media3.session.MediaButtonReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jellyfin.mobile.app.AppPreferences
import org.jellyfin.mobile.data.dao.UserDao
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class LibraryMediaButtonReceiver : MediaButtonReceiver(), KoinComponent {
    private val appPreferences: AppPreferences by inject()
    private val userDao: UserDao by inject()

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MEDIA_BUTTON) return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handleIntentAndMaybeStartTheService(context, intent)
            } finally {
                result.finish()
            }
        }
    }

    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean {
        // Before Android 8, active sessions use this receiver for media buttons.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val server = appPreferences.currentServerId ?: return false
        val user = appPreferences.currentUserId ?: return false
        if (userDao.getServerUser(server, user)?.user?.accessToken == null) return false
        return PlaybackHistory.canResume(context, "$server/$user")
    }
}
