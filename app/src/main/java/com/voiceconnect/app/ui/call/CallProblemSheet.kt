package com.voiceconnect.app.ui.call

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.VcTextField
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.model.CallProblem

/** 1-5 stars. Tapping a star sends the rating straight away. */
@Composable
fun StarRating(rating: Int, onRate: (Int) -> Unit, enabled: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        (1..5).forEach { n ->
            IconButton(onClick = { onRate(n) }, enabled = enabled) {
                Icon(
                    if (n <= rating) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = "$n star" + if (n > 1) "s" else "",
                    tint = if (n <= rating) VcColors.Gold else VcColors.Offline,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
    }
}

/** "Report a problem with this call": dropped, no audio, poor sound, charged wrongly. Support can refund the chips. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallProblemSheet(onDismiss: () -> Unit, onSubmit: (CallProblem, String) -> Unit) {
    var problem by remember { mutableStateOf<CallProblem?>(null) }
    var note by remember { mutableStateOf("") }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding()) {
            Text("What went wrong?", style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
            Text(
                "Our team checks every report within 2 days. If the problem was on our side, we return the money to your balance.",
                style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary,
            )
            Spacer(Modifier.height(12.dp))
            Column(Modifier.selectableGroup()) {
                CallProblem.entries.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { problem = p }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = problem == p, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = VcColors.Primary))
                        Text(p.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            VcTextField(note, { note = it }, "Details (optional)", singleLine = false, minLines = 2, maxLength = 500)
            PrimaryButton("Send", { problem?.let { onSubmit(it, note) } }, enabled = problem != null)
            Spacer(Modifier.height(16.dp))
        }
    }
}
