package com.moneybalancer.app.ui.entry

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.moneybalancer.app.logic.cleanAmountInput
import com.moneybalancer.app.ui.motion.isPageSettled

@Composable
internal fun BigAmountField(
    text: String,
    onChange: (String) -> Unit,
    error: String?,
    startsFocused: Boolean,
    onNext: () -> Unit,
) {
    val style = MaterialTheme.typography.displayMedium
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    // The keyboard waits until the page has opened, which keeps both movements smooth.
    var hasFocused by rememberSaveable { mutableStateOf(!startsFocused) }
    val isSettled = isPageSettled
    LaunchedEffect(isSettled) {
        if (isSettled && !hasFocused) {
            hasFocused = true
            focus.requestFocus()
        }
    }
    Column {
        BasicTextField(
            value = text,
            onValueChange = { typed -> cleanAmountInput(typed)?.let(onChange) },
            singleLine = true,
            textStyle = style.copy(color = scheme.onBackground),
            visualTransformation = ThousandsCommas,
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions { onNext() },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .heightIn(min = 64.dp)
                .semantics {
                    contentDescription = "Amount in rupees"
                    if (error != null) error(error)
                },
            decorationBox = { field ->
                Row {
                    Text(
                        "Rs. ",
                        Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = scheme.onSurfaceVariant,
                    )
                    Box(Modifier.alignByBaseline()) {
                        if (text.isEmpty()) Text("0", style = style, color = scheme.onSurfaceVariant)
                        field()
                    }
                }
            },
        )
        if (error != null) {
            Text(error, style = MaterialTheme.typography.bodyMedium, color = scheme.error)
        }
    }
}

/** Shows 1400 as 1,400 while the field itself keeps plain digits. */
private object ThousandsCommas : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val whole = text.text.substringBefore('.').length
        fun commasBefore(offset: Int) =
            (1 until minOf(offset, whole)).count { (whole - it) % 3 == 0 }
        val shown = buildString {
            text.text.forEachIndexed { i, c ->
                if (i in 1 until whole && (whole - i) % 3 == 0) append(',')
                append(c)
            }
        }
        return TransformedText(
            AnnotatedString(shown),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = offset + commasBefore(offset)
                override fun transformedToOriginal(offset: Int) =
                    (0..text.length).last { originalToTransformed(it) <= offset }
            },
        )
    }
}
