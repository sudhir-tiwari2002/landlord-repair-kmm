package app.landlordrepair.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.landlordrepair.domain.Format
import app.landlordrepair.presentation.AppContainer

@Composable
fun RepairsScreen(
    container: AppContainer,
    onOpen: (String) -> Unit,
    onNew: () -> Unit,
) {
    val model = remember { container.repairs() }
    DisposableEffect(model) { onDispose { model.close() } }
    LaunchedEffect(Unit) { model.refresh() }
    val state by model.state.collectAsStateCompat()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenTitle("Repairs")
            Text("Open, in progress, or closed. A closed repair keeps its photo, notes, and status times.")
            Spacer(Modifier.height(8.dp))
            FilterChip(
                selected = state.openWorkOnly,
                onClick = { model.setOpenWorkOnly(!state.openWorkOnly) },
                label = { Text("Open or in progress") },
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = onNew) { Text("Open a repair") }
            ErrorText(state.error)
            if (state.loading) Loading()
            if (!state.loading && state.repairs.isEmpty()) {
                Text(if (state.openWorkOnly) "No open repairs." else "No repairs yet.")
            }
        }
        items(state.repairs, key = { it.id }) { repair ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(repair.id) }) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RemoteImage(repair.openingPhotoUrl, "Opening photo")
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(repair.unitLabel, style = MaterialTheme.typography.titleMedium)
                        StatusPill(repair.status)
                    }
                    Text(repair.description)
                    Text(Format.longDate(repair.openedAtIso), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun RepairDetailScreen(
    container: AppContainer,
    repairId: String,
    onBack: () -> Unit,
) {
    val model = remember(repairId) { container.repairDetail(repairId) }
    DisposableEffect(model) { onDispose { model.close() } }
    LaunchedEffect(repairId) { model.load() }
    val state by model.state.collectAsStateCompat()
    val repair = state.repair
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Repair", onBack)
        if (state.loading && repair == null) Loading()
        ErrorText(state.error)
        if (repair != null) {
            Text(repair.unitLabel, style = MaterialTheme.typography.titleMedium)
            Text(repair.description, style = MaterialTheme.typography.bodyLarge)
            Text("Opening photo", style = MaterialTheme.typography.labelLarge)
            RemoteImage(repair.openingPhotoUrl, "Opening photo")
            Text("Status", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.statuses.forEach { status ->
                    val selected = repair.status == status
                    if (selected) {
                        Button(onClick = { model.setStatus(status) }, enabled = !state.saving) { Text(status.label()) }
                    } else {
                        OutlinedButton(onClick = { model.setStatus(status) }, enabled = !state.saving) {
                            Text(status.label())
                        }
                    }
                }
            }
            Text("Status history", style = MaterialTheme.typography.titleMedium)
            if (repair.statusHistory.isEmpty()) {
                Text("No status changes yet.")
            }
            repair.statusHistory.forEach { change ->
                Text(Format.statusLine(change))
            }
            Text("Notes", style = MaterialTheme.typography.titleMedium)
            if (repair.notes.isEmpty()) Text("No notes yet.")
            repair.notes.forEach { note ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(note.text)
                        Text(Format.noteByline(note), style = MaterialTheme.typography.bodySmall)
                        if (!note.photoUrl.isNullOrBlank()) {
                            RemoteImage(note.photoUrl, "Note photo")
                        }
                    }
                }
            }
            Text("Add a note", style = MaterialTheme.typography.titleMedium)
            Text("A photo here is a follow-up, including a photo of the finished work. It does not replace the opening photo.")
            OutlinedTextField(
                value = state.noteText,
                onValueChange = model::setNote,
                label = { Text("Note") },
                modifier = Modifier.fillMaxWidth(),
            )
            PhotoField(
                hasPhoto = state.hasNotePhoto,
                buttonLabel = "Add a photo",
                onPhoto = model::setNotePhoto,
                onClear = model::clearNotePhoto,
                onFailure = { model.setNote(state.noteText) },
            )
            Button(onClick = model::addNote, enabled = !state.saving) {
                Text(if (state.saving) "Saving…" else "Add note")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun NewRepairScreen(
    container: AppContainer,
    preselectedUnitId: String?,
    onBack: () -> Unit,
    onCreated: () -> Unit,
) {
    val unitsModel = remember { container.units() }
    val model = remember { container.newRepair() }
    DisposableEffect(unitsModel, model) {
        onDispose {
            unitsModel.close()
            model.close()
        }
    }
    LaunchedEffect(Unit) { unitsModel.refresh() }
    LaunchedEffect(preselectedUnitId) {
        if (!preselectedUnitId.isNullOrBlank()) model.setUnitId(preselectedUnitId)
    }
    val state by model.state.collectAsStateCompat()
    val units by unitsModel.state.collectAsStateCompat()
    LaunchedEffect(state.createdId) {
        if (state.createdId != null) onCreated()
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Open a repair", onBack)
        Text("One photo and a short description. The repair starts as Open, including on a vacant unit.")
        if (units.units.isEmpty() && !units.loading) {
            Text("Add a unit first.")
        }
        units.units.forEach { unit ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = state.unitId == unit.id, onClick = { model.setUnitId(unit.id) })
                Text(unit.label + if (unit.occupied) "" else " · vacant")
            }
        }
        OutlinedTextField(
            value = state.description,
            onValueChange = model::setDescription,
            label = { Text("What is wrong") },
            modifier = Modifier.fillMaxWidth(),
        )
        PhotoField(
            hasPhoto = state.hasPhoto,
            buttonLabel = if (state.hasPhoto) "Change photo" else "Add one photo",
            onPhoto = model::setPhoto,
            onClear = model::clearPhoto,
            onFailure = { /* The field stays without a photo. */ },
        )
        ErrorText(state.error ?: units.error)
        Button(onClick = model::submit, enabled = !state.saving) {
            Text(if (state.saving) "Sending…" else "Send")
        }
        Spacer(Modifier.height(24.dp))
    }
}
