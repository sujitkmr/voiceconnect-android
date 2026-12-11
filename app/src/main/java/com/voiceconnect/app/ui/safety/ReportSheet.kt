package com.voiceconnect.app.ui.safety

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.voiceconnect.core.safety.ReportReason

/**
 * Report sheet used on profiles, during calls and after calls. The reporter's identity is never
 * shown to the reported person. "Also block" is on by default.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(
    name: String,
    onDismiss: () -> Unit,
    onSubmit: (reason: ReportReason, note: String, alsoBlock: Boolean) -> Unit,
) {
    var reason by remember { mutableStateOf<ReportReason?>(null) }
    var note by remember { mutableStateOf("") }
    var block by remember { mutableStateOf(true) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.White,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding(),
        ) {
            Text("Report $name", style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
            Text(
                "$name won't know who reported them. Reports about safety or anyone under 18 are reviewed first.",
                style = MaterialTheme.typography.bodySmall,
                color = VcColors.TextSecondary,
            )
            Spacer(Modifier.height(12.dp))
            Column(Modifier.selectableGroup()) {
                ReportReason.entries.forEach { r ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.RadioButton) { reason = r }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = reason == r, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = VcColors.Primary))
                        Text(r.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            VcTextField(note, { note = it }, "Details (optional)", singleLine = false, minLines = 2, maxLength = 500)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { block = !block },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = block, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = VcColors.Primary))
                Text("Also block $name", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 12.dp))
            }
            PrimaryButton("Send report", { reason?.let { onSubmit(it, note, block) } }, enabled = reason != null)
            Spacer(Modifier.height(8.dp))
            Text(
                "If you are in danger, call 112.",
                style = MaterialTheme.typography.bodySmall,
                color = VcColors.TextSecondary,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
