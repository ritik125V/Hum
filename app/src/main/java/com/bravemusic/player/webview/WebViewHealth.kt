package com.bravemusic.player.webview

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebSettings
import android.webkit.WebView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The whole app runs on the phone's Android System WebView, so its version decides
 * how fast and correct YouTube Music renders. This helper:
 *  - builds a user agent that reports the *real* Chrome version (so YouTube never ships
 *    code the engine can't run), while keeping the plain-Chrome format Google sign-in requires;
 *  - prompts the user once per version to update an outdated WebView from the Play Store.
 */
object WebViewHealth {

    /** Below this, modern CSS/JS that YouTube Music relies on (e.g. `dvh` units, Chrome 108) is missing. */
    const val MIN_RECOMMENDED_MAJOR = 110

    private const val FALLBACK_CHROME_VERSION = "131.0.0.0"
    private const val PREFS = "brave_music_settings"
    private const val KEY_DISMISSED_VERSION = "key_webview_update_dismissed_for"

    data class Info(val packageName: String, val versionName: String, val major: Int)

    fun info(): Info? = try {
        WebView.getCurrentWebViewPackage()?.let { pkg ->
            val version = pkg.versionName ?: ""
            Info(pkg.packageName, version, version.substringBefore('.').toIntOrNull() ?: 0)
        }
    } catch (e: Exception) {
        null
    }

    /**
     * Plain Chrome Mobile UA with the engine's real version. Deliberately omits the "; wv"
     * WebView marker, which Google's sign-in page rejects.
     */
    fun userAgent(context: Context): String {
        val chromeVersion = try {
            Regex("""Chrome/([\d.]+)""").find(WebSettings.getDefaultUserAgent(context))?.groupValues?.get(1)
        } catch (e: Exception) {
            null
        } ?: info()?.versionName?.takeIf { it.isNotBlank() } ?: FALLBACK_CHROME_VERSION
        return "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/$chromeVersion Mobile Safari/537.36"
    }

    /** Shows a one-time (per installed version) dialog if the WebView is outdated. */
    fun promptUpdateIfOutdated(activity: Activity) {
        val info = info() ?: return
        if (info.major == 0 || info.major >= MIN_RECOMMENDED_MAJOR) return

        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_DISMISSED_VERSION, null) == info.versionName) return

        MaterialAlertDialogBuilder(activity)
            .setTitle("Update Android System WebView")
            .setMessage(
                "Hum runs on your phone's built-in web engine, which is outdated " +
                    "(version ${info.major}). Updating it from the Play Store makes Hum " +
                    "much smoother and fixes display glitches."
            )
            .setPositiveButton("Update") { _, _ -> openStore(activity, info.packageName) }
            .setNegativeButton("Not now") { _, _ ->
                prefs.edit().putString(KEY_DISMISSED_VERSION, info.versionName).apply()
            }
            .show()
    }

    private fun openStore(activity: Activity, packageName: String) {
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
        try {
            activity.startActivity(market)
        } catch (e: Exception) {
            try { activity.startActivity(web) } catch (_: Exception) {}
        }
    }
}
