package com.example.ruzhtranslator.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * Voice input button supporting Push-to-Talk (Hold-to-Record) & Tap-to-Talk (Short tap).
 *
 * - Hold (> 250ms): [onHoldStart] triggers on press; [onHoldRelease] triggers on release.
 * - Short Tap (< 250ms): [onShortClick] triggers for standard phrase recognition.
 */
@Composable
fun VoiceInputButton(
    onShortClick: () -> Unit,
    onHoldStart: () -> Unit,
    onHoldRelease: () -> Unit,
    modifier: Modifier = Modifier,
    holdThresholdMs: Long = 250L,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .semantics { role = Role.Button }
            .indication(interactionSource, ripple(bounded = false))
            .pointerInput(enabled, holdThresholdMs) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onTap = {
                        onShortClick()
                    },
                    onPress = {
                        val triggeredHold = try {
                            withTimeout(holdThresholdMs) {
                                awaitRelease()
                                false
                            }
                        } catch (e: TimeoutCancellationException) {
                            true
                        }

                        if (triggeredHold) {
                            onHoldStart()
                            awaitRelease()
                            onHoldRelease()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
