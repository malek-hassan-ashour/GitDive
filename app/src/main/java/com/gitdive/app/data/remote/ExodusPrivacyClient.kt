package com.gitdive.app.data.remote

import com.gitdive.app.data.core.CachePolicy
import com.gitdive.app.data.core.HyperNetwork
import com.gitdive.app.data.core.MultiLayerCache
import com.gitdive.app.data.model.ExodusReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Free Exodus Privacy API client (no API key required for public search reports).
 * Fetches real tracker counts & names for an Android package ID.
 */
class ExodusPrivacyClient(
    private val multiLayerCache: MultiLayerCache? = null,
    private val okHttp: OkHttpClient = HyperNetwork.baseOkHttpBuilder(
        connectTimeoutSec = 8,
        readTimeoutSec = 10,
        writeTimeoutSec = 6,
        callTimeoutSec = 14
    ).build()
) {
    companion object {
        private const val BASE_URL = "https://reports.exodus-privacy.eu.org/api/search/"
        private const val WEB_URL = "https://reports.exodus-privacy.eu.org/en/reports/"
        private val CACHE_POLICY = CachePolicy(
            namespace = "exodus",
            freshTtlMs = 24 * 60 * 60 * 1000L,
            staleTtlMs = 7 * 24 * 60 * 60 * 1000L
        )

        /** Parses the JSON response returned by `/api/search/{packageName}/`. */
        fun parseSearchResponse(packageName: String, rawJson: String): ExodusReport {
            val root = runCatching { HyperNetwork.json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
                ?: return ExodusReport(packageName = packageName, trackerCount = 0, found = false)
            val entry = root[packageName]?.jsonObject
                ?: root.entries.firstOrNull { it.key.equals(packageName, ignoreCase = true) }?.value?.jsonObject
                ?: return ExodusReport(packageName = packageName, trackerCount = 0, found = false)

            val reports = entry["reports"]?.jsonArray ?: JsonArray(emptyList())
            val latest = reports.firstOrNull()?.jsonObject
                ?: return ExodusReport(packageName = packageName, trackerCount = 0, found = false)

            val trackersRaw = latest["trackers"]?.jsonArray ?: JsonArray(emptyList())
            val trackerNames = trackersRaw.mapNotNull { el ->
                when (el) {
                    is JsonObject -> el["name"]?.jsonPrimitive?.content
                    else -> runCatching { "Tracker #${el.jsonPrimitive.content}" }.getOrNull()
                }
            }
            val versionName = latest["version"]?.jsonPrimitive?.content
                ?.takeIf { it.isNotBlank() }

            return ExodusReport(
                packageName = packageName,
                trackerCount = trackerNames.size,
                trackers = trackerNames,
                versionName = versionName,
                reportUrl = "$WEB_URL$packageName/latest/",
                found = true
            )
        }
    }

    suspend fun fetchReport(packageName: String): ExodusReport {
        val pkg = packageName.trim()
        if (pkg.isBlank() || !pkg.contains('.')) {
            return ExodusReport(packageName = pkg, trackerCount = 0, found = false)
        }
        val cacheKey = "exodus:$pkg"
        val cached = multiLayerCache?.get(cacheKey, ExodusReport.serializer())
        if (cached != null && cached.isFresh) return cached.value

        return try {
            val report = withContext(Dispatchers.IO) {
                val req = Request.Builder()
                    .url("$BASE_URL$pkg/")
                    .header("User-Agent", "GitDive-Android/1.0 (+privacy-report)")
                    .header("Accept", "application/json")
                    .build()
                okHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext cached?.value
                            ?: ExodusReport(packageName = pkg, trackerCount = 0, found = false)
                    }
                    val body = resp.body?.string().orEmpty()
                    parseSearchResponse(pkg, body)
                }
            }
            multiLayerCache?.put(cacheKey, report, ExodusReport.serializer(), CACHE_POLICY)
            report
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            cached?.value ?: ExodusReport(packageName = pkg, trackerCount = 0, found = false)
        }
    }
}
