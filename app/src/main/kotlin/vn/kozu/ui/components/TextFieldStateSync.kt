package vn.kozu.ui.components

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun rememberSyncedTextFieldState(
    value: String,
    onValueChange: (String) -> Unit,
): TextFieldState {
    val state = rememberTextFieldState(initialText = value)
    val latestValue = rememberUpdatedState(value)
    val latestOnValueChange = rememberUpdatedState(onValueChange)

    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { newText ->
                if (newText != latestValue.value) {
                    latestOnValueChange.value(newText)
                }
            }
    }

    return state
}

internal fun transformTextInput(transform: (String) -> String): InputTransformation =
    InputTransformation {
        val currentText = asCharSequence().toString()
        val transformedText = transform(currentText)
        if (transformedText != currentText) {
            val currentSelection = selection
            val transformedStart =
                transform(currentText.substring(0, currentSelection.start)).length
            val transformedEnd = transform(currentText.substring(0, currentSelection.end)).length
            replace(0, length, transformedText)
            selection =
                TextRange(
                    transformedStart.coerceIn(0, transformedText.length),
                    transformedEnd.coerceIn(0, transformedText.length),
                )
        }
    }
