package com.paulalexander.mcideck

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

// Settings > Check for update. Every build on main publishes MCIDeck.apk and
// version.txt (the build number) to the "latest" GitHub release.
object Updates {
    private const val BASE = "https://github.com/paul-alexander360/mci-deck/releases/latest/download/"
    const val APK_URL = BASE + "MCIDeck.apk"
    private const val VERSION_URL = BASE + "version.txt"

    // Newest build number, or null if it couldn't be read.
    fun latestBuild(): Int? = try {
        val conn = URL(VERSION_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.instanceFollowRedirects = true
        conn.useCaches = false
        try {
            if (conn.responseCode != 200) null
            else conn.inputStream.bufferedReader().readText().trim().toIntOrNull()
        } finally {
            conn.disconnect()
        }
    } catch (_: Exception) {
        null
    }

    // Opens the APK link in the browser, which downloads it. Tap the download to install.
    fun download(context: Context) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(APK_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
fun UpdateRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // null = not checked yet
    var status by remember { mutableStateOf<String?>(null) }
    var newer by remember { mutableStateOf<Int?>(null) }
    var failed by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }

    val title = when {
        checking -> "Checking…"
        newer != null -> "Download update"
        failed -> "Download latest build"
        else -> "Check for update"
    }
    val body = status ?: "You have version ${BuildConfig.VERSION_NAME}. Tap to look for a newer test build."

    ChoiceRowPlain(title, body) {
        when {
            checking -> {}
            newer != null || failed -> Updates.download(context)
            else -> {
                checking = true
                scope.launch {
                    val latest = withContext(Dispatchers.IO) { Updates.latestBuild() }
                    checking = false
                    when {
                        latest == null -> {
                            failed = true
                            status = "Couldn't check right now. Tap to download the latest build anyway."
                        }
                        latest > BuildConfig.VERSION_CODE -> {
                            newer = latest
                            status = "Version 1.0.$latest is ready (you have ${BuildConfig.VERSION_NAME}). Tap to download, then open the file to install."
                        }
                        else -> status = "You're up to date (version ${BuildConfig.VERSION_NAME})."
                    }
                }
            }
        }
    }
}
