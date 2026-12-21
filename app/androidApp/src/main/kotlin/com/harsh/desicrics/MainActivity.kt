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

    /** The path of a link the app was opened with, e.g. "/join/AB3XY9", until the app has handled it. */
    private val link = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) link.value = intent.linkPath()

        setContent {
            App(link = link.value, onLinkHandled = { link.value = null })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.linkPath()?.let { link.value = it }
    }

    /** The widget catches up with whatever was just scored or followed here. */
    override fun onStop() {
        super.onStop()
        lifecycleScope.launch { runCatching { MatchWidget.refresh(applicationContext) } }
    }

    private fun Intent.linkPath(): String? = linkPath(this)

    companion object {
        /**
         * The path to open for [intent]: a shared link's, or for a push Android showed while the app was in the
         * background, its match, team or tournament, which Firebase passes as extras on the launcher intent (#217).
         */
        fun linkPath(intent: Intent): String? =
            intent.data?.takeIf { intent.action == Intent.ACTION_VIEW }?.path
                ?: intent.extras?.let { extras -> PushService.linkFor { key -> extras.getString(key) } }
    }
}
