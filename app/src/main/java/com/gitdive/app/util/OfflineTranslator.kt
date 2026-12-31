package com.gitdive.app.util

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface TranslationResult {
    data class Success(val text: String) : TranslationResult
    data class Unavailable(val reason: String) : TranslationResult
}

/**
 * Free, zero-API-key, on-device offline translator powered by Google ML Kit Translation.
 * Downloads the compact English↔Arabic model once on-device and translates locally forever after.
 */
object OfflineTranslator {

    suspend fun translateText(
        text: String,
        targetArabic: Boolean = true,
        requireWifiForModel: Boolean = false
    ): TranslationResult {
        val input = text.trim()
        if (input.isEmpty()) return TranslationResult.Success("")

        val sourceLang = if (targetArabic) TranslateLanguage.ENGLISH else TranslateLanguage.ARABIC
        val targetLang = if (targetArabic) TranslateLanguage.ARABIC else TranslateLanguage.ENGLISH

        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceLang)
            .setTargetLanguage(targetLang)
            .build()

        val translator: Translator = Translation.getClient(options)
        return try {
            val conditions = DownloadConditions.Builder().apply {
                if (requireWifiForModel) requireWifi()
            }.build()

            translator.downloadModelIfNeeded(conditions).awaitTask()
            val translated = translator.translate(input.take(5_000)).awaitTask()
            TranslationResult.Success(translated)
        } catch (e: Exception) {
            TranslationResult.Unavailable(e.message ?: "Offline translation model unavailable")
        } finally {
            runCatching { translator.close() }
        }
    }

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitTask(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
            addOnCanceledListener {
                if (cont.isActive) cont.cancel()
            }
        }
}
