package com.example.android.apps

import android.content.Context
import android.content.Intent
import android.net.Uri

sealed interface YouTubeActionOutcome {
    data class Opened(val summary: String) : YouTubeActionOutcome
    data class Failed(val reason: String) : YouTubeActionOutcome
}

class YouTubeService(
    private val context: Context,
    private val appLauncherService: AppLauncherService = AppLauncherService(context)
) {
    fun openYouTube(): YouTubeActionOutcome {
        return when (val outcome = appLauncherService.launchAppByName("YouTube")) {
            is AppLaunchOutcome.Launched -> YouTubeActionOutcome.Opened("YouTube open kar diya.")
            else -> openYouTubeWeb("https://www.youtube.com")
        }
    }

    fun searchYouTube(query: String): YouTubeActionOutcome {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return openYouTube()
        val encoded = Uri.encode(cleanQuery)
        return openYouTubeWeb("https://www.youtube.com/results?search_query=$encoded", cleanQuery)
    }

    fun openYouTubeMusic(query: String? = null): YouTubeActionOutcome {
        val clean = query?.trim().orEmpty()
        if (clean.isNotEmpty()) {
            return searchYouTube(clean)
        }
        return when (appLauncherService.launchAppByName("YT Music")) {
            is AppLaunchOutcome.Launched -> YouTubeActionOutcome.Opened("YouTube Music open kar diya.")
            else -> searchYouTube("my music playlist")
        }
    }

    private fun openYouTubeWeb(url: String, query: String? = null): YouTubeActionOutcome {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            if (query.isNullOrBlank()) {
                YouTubeActionOutcome.Opened("YouTube open kar diya.")
            } else {
                YouTubeActionOutcome.Opened("YouTube par \"$query\" ke search results open kar diye.")
            }
        }.getOrElse {
            YouTubeActionOutcome.Failed("YouTube open nahi ho paya.")
        }
    }
}
