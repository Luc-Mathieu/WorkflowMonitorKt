package com.workflowmonitor.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.workflowmonitor.data.model.Workflow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkflowSelectorRow(
    workflows: List<Workflow>,
    selected: Workflow?,
    onSelect: (Workflow) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("MONITORING WORKFLOW",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
        ) {
            OutlinedTextField(
                value = selected?.name ?: "Select a workflow",
                onValueChange = {},
                readOnly = true,
                modifier = Modifier.menuAnchor().fillMaxWidth(),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                singleLine = true,
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                workflows.forEach { wf ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(wf.name, style = MaterialTheme.typography.bodyMedium)
                                Text(wf.path, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        onClick = { onSelect(wf); expanded = false },
                        trailingIcon = if (wf.id == selected?.id) ({
                            Text("✓", color = MaterialTheme.colorScheme.primary)
                        }) else null,
                    )
                }
            }
        }
    }
}
