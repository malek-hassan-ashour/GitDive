package com.gitdive.app.data.remote

import android.util.JsonReader
import android.util.JsonToken
import com.gitdive.app.data.model.FDroidPackageInfo
import java.io.InputStream
import java.io.InputStreamReader
import java.time.Instant

/**
 * Streaming parser for F-Droid index-v2.json.
 * Extracts lightweight package metadata without loading the full multi-megabyte
 * JSON document into memory.
 */
object FDroidIndexV2Parser {

    private const val REPO_BASE = "https://f-droid.org/repo"

    /**
     * Parses packages from an index-v2.json input stream.
     *
     * @param inputStream JSON stream for index-v2.json.
     * @param filter optional predicate applied to each parsed package entry.
     * @param maxResults maximum number of matching entries to collect.
     */
    fun parseStream(
        inputStream: InputStream,
        filter: (FDroidPackageInfo) -> Boolean = { true },
        maxResults: Int = 40,
        repoBaseUrl: String = REPO_BASE
    ): List<FDroidPackageInfo> {
        val base = repoBaseUrl.trimEnd('/')
        val results = mutableListOf<FDroidPackageInfo>()
        JsonReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
            if (reader.peek() != JsonToken.BEGIN_OBJECT) return emptyList()
            reader.beginObject()
            while (reader.hasNext()) {
                val rootKey = reader.nextName()
                if (rootKey == "packages" && reader.peek() == JsonToken.BEGIN_OBJECT) {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        val pkgName = reader.nextName()
                        if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                            val entry = readPackageEntry(reader, pkgName, base)
                            if (entry != null && filter(entry)) {
                                results.add(entry)
                                if (results.size >= maxResults) {
                                    return results
                                }
                            }
                        } else {
                            reader.skipValue()
                        }
                    }
                    reader.endObject()
                } else {
                    reader.skipValue()
                }
            }
            reader.endObject()
        }
        return results
    }

    private fun readPackageEntry(
        reader: JsonReader,
        packageName: String,
        repoBaseUrl: String = REPO_BASE
    ): FDroidPackageInfo? {
        var name = packageName
        var summary = ""
        var license: String? = null
        var sourceCode: String? = null
        var iconPath: String? = null
        var lastUpdatedMs = 0L

        var bestVersionCode = -1L
        var bestVersionName = ""
        var bestSize = 0L
        var bestSha256: String? = null
        var bestApkName: String? = null

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "metadata" -> {
                    if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "name" -> name = readLocalizedString(reader) ?: name
                                "summary" -> summary = readLocalizedString(reader) ?: summary
                                "license" -> license = readStringOrNull(reader)
                                "sourceCode" -> sourceCode = readStringOrNull(reader)
                                "icon" -> iconPath = readLocalizedIconPath(reader)
                                "lastUpdated" -> lastUpdatedMs = readLongOrZero(reader)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
                "versions" -> {
                    if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            reader.nextName() // sha256 version key
                            if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                                val ver = readVersionEntry(reader)
                                if (ver != null && ver.versionCode > bestVersionCode) {
                                    bestVersionCode = ver.versionCode
                                    bestVersionName = ver.versionName
                                    bestSize = ver.size
                                    bestSha256 = ver.sha256
                                    bestApkName = ver.apkName
                                }
                            } else {
                                reader.skipValue()
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (bestApkName.isNullOrBlank() || bestVersionCode <= 0L) return null
        val cleanApk = bestApkName.trimStart('/')
        return FDroidPackageInfo(
            packageName = packageName,
            name = name.ifBlank { packageName },
            summary = summary,
            versionName = bestVersionName.ifBlank { bestVersionCode.toString() },
            versionCode = bestVersionCode,
            sizeBytes = bestSize,
            sha256 = bestSha256?.lowercase(),
            downloadUrl = "$repoBaseUrl/$cleanApk",
            apkName = cleanApk,
            license = license?.takeIf { it.isNotBlank() },
            sourceCodeUrl = sourceCode?.takeIf { it.isNotBlank() },
            iconUrl = iconPath?.let { "$repoBaseUrl/${it.trimStart('/')}" },
            lastUpdatedIso = if (lastUpdatedMs > 0L) Instant.ofEpochMilli(lastUpdatedMs).toString() else null
        )
    }

    private data class ParsedVersion(
        val versionName: String,
        val versionCode: Long,
        val size: Long,
        val sha256: String?,
        val apkName: String?
    )

    private fun readVersionEntry(reader: JsonReader): ParsedVersion? {
        var apkName: String? = null
        var size = 0L
        var sha256: String? = null
        var versionName = ""
        var versionCode = 0L

        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "file" -> {
                    if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "name" -> apkName = readStringOrNull(reader)
                                "sha256" -> sha256 = readStringOrNull(reader)
                                "size" -> size = readLongOrZero(reader)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
                "manifest" -> {
                    if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "versionName" -> versionName = readStringOrNull(reader).orEmpty()
                                "versionCode" -> versionCode = readLongOrZero(reader)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    } else {
                        reader.skipValue()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return ParsedVersion(versionName, versionCode, size, sha256, apkName)
    }

    private fun readLocalizedString(reader: JsonReader): String? {
        return when (reader.peek()) {
            JsonToken.STRING -> reader.nextString()
            JsonToken.BEGIN_OBJECT -> {
                var en: String? = null
                var first: String? = null
                reader.beginObject()
                while (reader.hasNext()) {
                    val lang = reader.nextName()
                    val v = readStringOrNull(reader)
                    if (first == null && !v.isNullOrBlank()) first = v
                    if (lang.startsWith("en") && !v.isNullOrBlank()) en = v
                }
                reader.endObject()
                en ?: first
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun readLocalizedIconPath(reader: JsonReader): String? {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            reader.skipValue()
            return null
        }
        var enPath: String? = null
        var firstPath: String? = null
        reader.beginObject()
        while (reader.hasNext()) {
            val lang = reader.nextName()
            var path: String? = null
            if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                reader.beginObject()
                while (reader.hasNext()) {
                    if (reader.nextName() == "name") path = readStringOrNull(reader)
                    else reader.skipValue()
                }
                reader.endObject()
            } else {
                reader.skipValue()
            }
            if (firstPath == null && !path.isNullOrBlank()) firstPath = path
            if (lang.startsWith("en") && !path.isNullOrBlank()) enPath = path
        }
        reader.endObject()
        return enPath ?: firstPath
    }

    private fun readStringOrNull(reader: JsonReader): String? =
        if (reader.peek() == JsonToken.STRING) reader.nextString()
        else {
            reader.skipValue()
            null
        }

    private fun readLongOrZero(reader: JsonReader): Long =
        if (reader.peek() == JsonToken.NUMBER) reader.nextLong()
        else {
            reader.skipValue()
            0L
        }
}
