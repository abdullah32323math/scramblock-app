package com.scramblock.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.scramblock.app.data.AppState
import com.scramblock.app.data.Schedule
import com.scramblock.app.data.SessionMode
import com.scramblock.app.data.Store
import com.scramblock.app.data.TrustedClock
import com.scramblock.app.guard.Engine
import com.scramblock.app.ui.components.ChoiceChip
import com.scramblock.app.ui.components.GhostButton
import com.scramblock.app.ui.components.Panel
import com.scramblock.app.ui.components.PrimaryButton
import com.scramblock.app.ui.components.ScreenHeader
import com.scramblock.app.ui.components.SectionLabel
import com.scramblock.app.ui.components.ToggleRow
import com.scramblock.app.ui.components.formatMinuteOfDay
import com.scramblock.app.ui.theme.Palette
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
fun ScheduleScreen(state: AppState) {
    var editing by remember { mutableStateOf<Schedule?>(null) }
    val locked = Store.activeSession() != null
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 22.dp)) {
        Spacer(Modifier.height(18.dp))
        ScreenHeader("Schedule", "Make it automatic.",
            subtitle = "A schedule starts a session on its own, for example every night from 23:00 to 07:00.")
        Spacer(Modifier.height(16.dp))
        if (locked) {
            Text("Schedules can't be changed while a session is running.", style = MaterialTheme.typography.bodyMedium, color = Palette.Gold)
            Spacer(Modifier.height(10.dp))
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.schedules, key = { it.id }) { sch ->
                Panel(Modifier.fillMaxWidth(), onClick = if (locked) null else ({ editing = sch })) {
                    SectionLabel(if (sch.mode == SessionMode.PHONE) "Whole phone" else "Chosen apps", color = Palette.Steel)
                    Spacer(Modifier.height(4.dp))
                    Text(sch.name, style = MaterialTheme.typography.titleLarge, color = Palette.Bone)
                    Text("${formatMinuteOfDay(sch.startMinute)} to ${formatMinuteOfDay(sch.endMinute)}",
                        style = MaterialTheme.typography.headlineMedium, color = Palette.Gold)
                    Text(sch.days.sorted().joinToString(" ") { dayNames[it - 1] }, style = MaterialTheme.typography.bodyMedium, color = Palette.Steel)
                    val next = Engine.nextStart(sch, TrustedClock.now())
                    if (next != null && sch.enabled) Text("Next: " + next.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)),
                        style = MaterialTheme.typography.bodyMedium, color = Palette.SteelDim)
                    ToggleRow("Active", null, sch.enabled, enabled = !locked) { on ->
                        Store.update { s -> s.copy(schedules = s.schedules.map { if (it.id == sch.id) it.copy(enabled = on) else it }) }
                    }
                }
            }
            if (state.schedules.isEmpty()) item {
                Text("No schedules yet.", style = MaterialTheme.typography.bodyLarge, color = Palette.SteelDim)
            }
        }
        PrimaryButton("New schedule", Modifier.fillMaxWidth(), enabled = !locked, icon = Icons.Outlined.Add) {
            editing = Schedule(Store.newId(), "Night lock", setOf(1, 2, 3, 4, 5, 6, 7), 23 * 60, 7 * 60, SessionMode.APPS, true)
        }
        Spacer(Modifier.height(16.dp))
    }
    editing?.let { sch ->
        ScheduleEditor(sch, isNew = state.schedules.none { it.id == sch.id }, onDismiss = { editing = null }) { result, delete ->
            Store.update { s ->
                val others = s.schedules.filterNot { it.id == sch.id }
                s.copy(schedules = if (delete) others else others + result)
            }
            editing = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditor(initial: Schedule, isNew: Boolean, onDismiss: () -> Unit, onSave: (Schedule, Boolean) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var days by remember { mutableStateOf(initial.days) }
    var start by remember { mutableIntStateOf(initial.startMinute) }
    var end by remember { mutableIntStateOf(initial.endMinute) }
    var mode by remember { mutableStateOf(initial.mode) }
    var picking by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Graphite,
        title = { Text(if (isNew) "New schedule" else "Edit schedule", color = Palette.Bone) },
        text = {
            Column {
                OutlinedTextField(name, { name = it.take(30) }, singleLine = true, label = { Text("Name") },
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Gold, unfocusedBorderColor = Palette.Line, cursorColor = Palette.Gold, focusedLabelColor = Palette.Gold),
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("From ${formatMinuteOfDay(start)}", Modifier.weight(1f), color = Palette.Gold) { picking = "start" }
                    GhostButton("To ${formatMinuteOfDay(end)}", Modifier.weight(1f), color = Palette.Gold) { picking = "end" }
                }
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayNames.forEachIndexed { i, d ->
                        val v = i + 1
                        ChoiceChip(d, v in days) { days = if (v in days) days - v else days + v }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Chosen apps", mode == SessionMode.APPS, Modifier.weight(1f)) { mode = SessionMode.APPS }
                    ChoiceChip("Whole phone", mode == SessionMode.PHONE, Modifier.weight(1f)) { mode = SessionMode.PHONE }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = days.isNotEmpty() && start != end, onClick = {
                onSave(initial.copy(name = name.ifBlank { "Schedule" }, days = days, startMinute = start, endMinute = end, mode = mode), false)
            }) { Text("Save", color = Palette.Gold) }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = { onSave(initial, true) }) { Text("Delete", color = Palette.Danger) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = Palette.Steel) }
            }
        }
    )

    picking?.let { which ->
        val cur = if (which == "start") start else end
        val tp = rememberTimePickerState(initialHour = cur / 60, initialMinute = cur % 60)
        AlertDialog(
            onDismissRequest = { picking = null },
            containerColor = Palette.Graphite,
            text = {
                TimePicker(tp, colors = TimePickerDefaults.colors(
                    clockDialColor = Palette.Slate, selectorColor = Palette.Gold,
                    timeSelectorSelectedContainerColor = Palette.GoldGlow, timeSelectorSelectedContentColor = Palette.Gold,
                    timeSelectorUnselectedContainerColor = Palette.Slate, timeSelectorUnselectedContentColor = Palette.Bone,
                ))
            },
            confirmButton = {
                TextButton(onClick = {
                    val m = tp.hour * 60 + tp.minute
                    if (which == "start") start = m else end = m
                    picking = null
                }) { Text("Set", color = Palette.Gold) }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("Cancel", color = Palette.Steel) } }
        )
    }
}
