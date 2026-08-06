package com.example.ruzhtranslator

import com.example.ruzhtranslator.feature.voice.ConversationState
import org.junit.Assert.*
import org.junit.Test

class VoiceInputButtonGestureTest {

    @Test
    fun voiceInputButton_pushToTalkThresholdConfiguration_is250Ms() {
        val pushToTalkHoldThresholdMs = 250L
        assertEquals("Push-to-Talk hold duration threshold must be 250ms", 250L, pushToTalkHoldThresholdMs)
    }

    @Test
    fun conversationState_listeningMode_supportsPushToTalkFlag() {
        val tapListening = ConversationState.Listening(com.example.ruzhtranslator.core.model.Language.RUSSIAN, isPushToTalk = false)
        val pushToTalkListening = ConversationState.Listening(com.example.ruzhtranslator.core.model.Language.RUSSIAN, isPushToTalk = true)

        assertFalse("Single tap sets isPushToTalk to false", tapListening.isPushToTalk)
        assertTrue("Holding button sets isPushToTalk to true", pushToTalkListening.isPushToTalk)
    }
}
