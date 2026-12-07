package net.primal.android.core.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.primal.core.utils.runCatching
import net.primal.domain.nostr.Naddr
import net.primal.domain.nostr.Nevent
import net.primal.domain.nostr.Nip19TLV.toNeventString
import net.primal.domain.nostr.Nip19TLV.toNprofileString
import net.primal.domain.nostr.Nprofile

fun systemShareText(context: Context, text: String) {
    val sendIntent: Intent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, text)
        type = "text/plain"
    }

    val shareIntent = Intent.createChooser(sendIntent, null)
    context.startActivity(shareIntent)
}

/**
 * Hands [text] to a translation app installed on the device (Google Translate, DeepL, etc.).
 *
 * Tries [Intent.ACTION_TRANSLATE] first (Android 10+), then falls back to
 * [Intent.ACTION_PROCESS_TEXT], which most translation apps also handle.
 *
 * @return `false` if no installed app can handle either intent.
 */
fun systemTranslateText(context: Context, text: String): Boolean {
    val intents = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(Intent(Intent.ACTION_TRANSLATE).putExtra(Intent.EXTRA_TEXT, text))
        }
        add(
            Intent(Intent.ACTION_PROCESS_TEXT)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
                .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true),
        )
    }

    return intents.any { intent -> runCatching { context.startActivity(intent) }.isSuccess }
}

suspend fun systemShareImage(context: Context, bitmap: Bitmap) =
    runCatching {
        val file = withContext(Dispatchers.IO) {
            val shareDir = context.externalCacheDir
            val timestamp = System.currentTimeMillis()
            val imageFile = File(shareDir, "PrimalSharedImage_$timestamp.png")

            FileOutputStream(imageFile).use { outputStream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, IMAGE_COMPRESSION_QUALITY, outputStream)
            }
            imageFile
        }

        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)

        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_STREAM, uri)
            type = "image/png"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        context.startActivity(Intent.createChooser(shareIntent, "Share Image"))
    }

fun resolvePrimalNoteLink(noteId: String) = resolvePrimalNoteLink(nevent = Nevent(eventId = noteId))

fun resolvePrimalNoteLink(nevent: Nevent) = "https://primal.net/e/${nevent.toNeventString()}"

fun resolvePrimalArticleLink(
    naddr: String,
    primalName: String?,
    articleSlug: String? = null,
): String {
    return if (!primalName.isNullOrBlank() && !articleSlug.isNullOrBlank()) {
        "https://primal.net/$primalName/$articleSlug"
    } else {
        "https://primal.net/a/$naddr"
    }
}

fun resolvePrimalStreamLink(naddr: Naddr, primalName: String?): String {
    val identifier = naddr.identifier

    return if (!primalName.isNullOrBlank()) {
        "https://primal.net/$primalName/live/$identifier"
    } else {
        val nprofile = Nprofile(pubkey = naddr.userId).toNprofileString()
        "https://primal.net/$nprofile/live/$identifier"
    }
}

fun resolvePrimalProfileLink(profileId: String, primalName: String?): String {
    val path = primalName ?: "p/${Nprofile(pubkey = profileId).toNprofileString()}"
    return "https://primal.net/$path"
}
