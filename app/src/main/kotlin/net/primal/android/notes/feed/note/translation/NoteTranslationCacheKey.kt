package net.primal.android.notes.feed.note.translation

import java.security.MessageDigest

internal fun noteTranslationCacheKey(endpoint: String, targetLanguage: String, sourceText: String): String {
    // The cached result already includes the original entities, so hash the unmasked note.
    val value = "$endpoint\n$targetLanguage\n$sourceText"
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
    return digest.joinToString(separator = "", prefix = "cache_v2_") { "%02x".format(it) }
}
