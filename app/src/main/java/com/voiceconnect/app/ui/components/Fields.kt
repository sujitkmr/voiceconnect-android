package com.voiceconnect.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.ui.theme.VcColors

@Composable
fun FieldLabel(text: String, required: Boolean, modifier: Modifier = Modifier) {
    Text(
        buildAnnotatedString {
            append(text)
            if (required) withStyle(SpanStyle(color = VcColors.Danger)) { append(" *") }
        },
        style = MaterialTheme.typography.labelMedium,
        color = VcColors.TextPrimary,
        modifier = modifier.padding(start = 4.dp, bottom = 6.dp),
    )
}

@Composable
fun VcTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    required: Boolean = false,
    leadingIcon: ImageVector? = null,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLength: Int? = null,
    readOnly: Boolean = false,
    onDone: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth()) {
        FieldLabel(label, required)
        OutlinedTextField(
            value = value,
            onValueChange = { v -> onValueChange(if (maxLength != null) v.take(maxLength) else v) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(placeholder, color = VcColors.TextSecondary.copy(alpha = 0.7f)) },
            leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null, tint = VcColors.PrimaryDark) } },
            trailingIcon = trailing,
            isError = error != null,
            supportingText = when {
                error != null -> { { Text(error) } }
                maxLength != null && !singleLine -> { { Text("${value.length}/$maxLength", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End) } }
                else -> null
            },
            singleLine = singleLine,
            minLines = minLines,
            readOnly = readOnly,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = VcColors.Primary,
                unfocusedBorderColor = VcColors.LavenderStrong,
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
            ),
        )
    }
}

/**
 * Six-box one-time code input. Backed by one text field, so paste and the keyboard's
 * SMS suggestion fill all boxes at once.
 */
@Composable
fun OtpField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    length: Int = 6,
    isError: Boolean = false,
) {
    BasicTextField(
        value = value,
        onValueChange = { v -> onValueChange(v.filter { it.isDigit() }.take(length)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        modifier = modifier.semantics {
            contentDescription = "One-time code, ${value.length} of $length digits entered"
            contentType = ContentType.SmsOtpCode
        },
        decorationBox = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                repeat(length) { i ->
                    val ch = value.getOrNull(i)?.toString() ?: ""
                    val focused = i == value.length
                    Box(
                        Modifier
                            .width(48.dp)
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .border(
                                width = if (focused) 2.dp else 1.dp,
                                color = when {
                                    isError -> VcColors.Danger
                                    focused -> VcColors.Primary
                                    else -> VcColors.LavenderStrong
                                },
                                shape = RoundedCornerShape(12.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(ch, style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
                    }
                }
            }
        },
    )
}

/** Dots joined by a line; the current step is a filled dot with a ring. */
@Composable
fun StepProgress(total: Int, current: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.semantics { contentDescription = "Step ${current + 1} of $total" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(total) { i ->
            val done = i <= current
            Box(
                Modifier
                    .size(if (i == current) 14.dp else 10.dp)
                    .clip(CircleShape)
                    .background(if (done) VcColors.Primary else VcColors.LavenderStrong),
            )
            if (i < total - 1) {
                Box(
                    Modifier
                        .width(22.dp)
                        .height(2.dp)
                        .background(if (i < current) VcColors.Primary else VcColors.LavenderStrong),
                )
            }
        }
    }
}
