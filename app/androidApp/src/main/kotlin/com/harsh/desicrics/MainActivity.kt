package com.harsh.desicrics

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.lifecycleScope
import com.harsh.desicrics.widget.MatchWidget
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /**
     * The path of a link the app was opened with, e.g. "/join/AB3XY9", until the app has handled it. Kept in
     * the saved state, so a link opened while signed out outlasts a rotation or the app being killed while
     * the person signs in (#220).
     */
    private val link = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        link.value = if (savedInstanceState == null) launchLink(intent) else savedInstanceState.getString(KEY_LINK)

        setContent {
            App(link = link.value, onLinkHandled = { link.value = null })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.linkPath()?.let { link.value = it }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_LINK, link.value)
    }

    /** The widget catches up with whatever was just scored or followed here. */
    override fun onStop() {
        super.onStop()
        lifecycleScope.launch { runCatching { MatchWidget.refresh(applicationContext) } }
    }

    private fun Intent.linkPath(): String? = linkPath(this)

    companion object {
        private const val KEY_LINK = "pending_link"

        /**
         * The link to open when the activity starts fresh. Reopened from Recents after Back finished it (Android 11
         * and lower), Android replays the intent it first started with, push extras and shared link included; that
         * was handled then, so it opens nothing now (#257).
         */
        fun launchLink(intent: Intent): String? =
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) null else linkPath(intent)

        /**
         * The path to open for [intent]: a shared link's, or for a push Android showed while the app was in the
         * background, its match, team or tournament, which Firebase passes as extras on the launcher intent (#217).
         */
        fun linkPath(intent: Intent): String? =
            intent.data?.takeIf { intent.action == Intent.ACTION_VIEW }?.path
                ?: intent.extras?.let { extras -> PushService.linkFor { key -> extras.getString(key) } }
    }
}
