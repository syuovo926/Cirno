package io.github.adkimsm.cirno.ui.core.utils

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.adkimsm.cirno.BuildConfig
import io.github.adkimsm.cirno.log.Diagnostics
import java.net.HttpURLConnection
import java.net.URL

object UpdateChecker {
    private const val CHECK_URL = "https://cirno.bot.cd/api/check-update"
    private const val CI_CHECK_URL = "https://cirno.bot.cd/api/ci"
    private const val PREFS_NAME = "cirno_update"
    private const val KEY_SKIPPED = "update_skipped"
    private const val KEY_SKIPPED_VERSION = "skipped_version_name"
    private const val KEY_CHANNEL = "update_channel"

    const val CHANNEL_RELEASE = "release"
    const val CHANNEL_CI = "ci"

    private val gson = Gson()

    fun getUpdateChannel(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CHANNEL, CHANNEL_RELEASE) ?: CHANNEL_RELEASE
    }

    fun setUpdateChannel(context: Context, channel: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CHANNEL, channel)
            .apply()
    }

    suspend fun checkForUpdate(context: Context): UpdateResult? = null

    fun compareVersions(a: String, b: String): Int {
        val aParts = a.split("-", limit = 2)
        val bParts = b.split("-", limit = 2)

        val aMajor = aParts[0].toIntOrNull() ?: 0
        val bMajor = bParts[0].toIntOrNull() ?: 0
        if (aMajor != bMajor) return aMajor.compareTo(bMajor)

        val aMinor = aParts.getOrNull(1)?.toLongOrNull() ?: 0
        val bMinor = bParts.getOrNull(1)?.toLongOrNull() ?: 0
        return aMinor.compareTo(bMinor)
    }

    fun stripRunNumber(versionName: String): String {
        val parts = versionName.split("-")
        return if (parts.size >= 3) parts.take(2).joinToString("-") else versionName
    }

    fun isSkipped(context: Context, versionName: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(skippedKey(context), false) && prefs.getString(skippedVersionKey(context), null) == versionName
    }

    fun markSkipped(context: Context, versionName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(skippedKey(context), true)
            .putString(skippedVersionKey(context), versionName)
            .apply()
    }

    fun clearSkipped(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(skippedKey(context), false)
            .remove(skippedVersionKey(context))
            .apply()
    }

    private fun skippedKey(context: Context): String {
        return if (getUpdateChannel(context) == CHANNEL_CI) "${KEY_SKIPPED}_ci" else KEY_SKIPPED
    }

    private fun skippedVersionKey(context: Context): String {
        return if (getUpdateChannel(context) == CHANNEL_CI) "${KEY_SKIPPED_VERSION}_ci" else KEY_SKIPPED_VERSION
    }
}

data class UpdateResult(
    val versionName: String,
    val downloadUrl: String,
    val changelog: String?,
    val publishedAt: String?
)
