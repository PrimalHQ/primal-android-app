package net.primal.android.notes.translation

import io.kotest.matchers.shouldBe
import org.junit.Test

class NoteTranslationPhaseTest {

    @Test
    fun loadingIsNotSavedSoANoteDoesNotComeBackStuck() {
        phaseNameToSave(TranslationPhase.Loading.name) shouldBe TranslationPhase.Idle.name
    }

    @Test
    fun finishedPhasesAreSavedAsTheyAre() {
        phaseNameToSave(TranslationPhase.Translated.name) shouldBe TranslationPhase.Translated.name
        phaseNameToSave(TranslationPhase.Original.name) shouldBe TranslationPhase.Original.name
        phaseNameToSave(TranslationPhase.Error.name) shouldBe TranslationPhase.Error.name
    }
}
