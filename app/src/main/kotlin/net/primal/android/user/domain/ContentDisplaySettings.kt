package net.primal.android.user.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ContentDisplaySettings(
    val autoPlayVideos: Int = AUTO_PLAY_VIDEO_NEVER,
    val autoPlayVideoSoundOn: Boolean = true,
    val showAnimatedAvatars: Boolean = false,
    val focusModeEnabled: Boolean = true,
    @SerialName("noteAppearance") val contentAppearance: ContentAppearance = ContentAppearance.Default,
    /** BCP-47 target language for note translation; empty follows the device language. */
    val translationTargetLanguage: String = "",
    /** Translate notes automatically when they appear, instead of only on tap. */
    val translationAutoTranslate: Boolean = false,
    /** User-configured LibreTranslate-compatible endpoint; empty means translation is not set up. */
    val translationProviderUrl: String = "",
    /** Optional API key for the configured translation endpoint. Stored only on this device. */
    val translationProviderApiKey: String = "",
    /** Translation provider mode: "auto" (on-device first) or "libre_only" (server only). */
    val translationProviderMode: String = "auto",
) {
    companion object {
        const val AUTO_PLAY_VIDEO_NEVER = 0
        const val AUTO_PLAY_VIDEO_ALWAYS = 1
    }
}
