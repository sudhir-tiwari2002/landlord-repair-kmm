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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.landlordrepair.domain.CalendarMonths
import app.landlordrepair.domain.Format
import app.landlordrepair.presentation.AppContainer

@Composable
fun UnitsScreen(
    container: AppContainer,
    landlordName: String,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onSignOut: () -> Unit,
) {
    val model = remember { container.units() }
    DisposableEffect(model) { onDispose { model.close() } }
    LaunchedEffect(Unit) { model.refresh() }
    val state by model.state.collectAsStateCompat()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenTitle("Units")
            if (landlordName.isNotBlank()) Text(landlordName)
            Text("One login. Copy a tenant link and send it in the chat you already use. This app does not send it.")
            Spacer(Modifier.height(8.dp))
            Button(onClick = onAdd) { Text("Add a unit") }
            ErrorText(state.error)
            if (state.loading) Loading()
            if (!state.loading && state.units.isEmpty()) Text("Add a unit to start.")
        }
        items(state.units, key = { it.id }) { unit ->
            Card(Modifier.fillMaxWidth().clickable { onOpen(unit.id) }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(unit.label, style = MaterialTheme.typography.titleMedium)
                    Text(if (unit.occupied) unit.tenancy?.tenantName ?: "Occupied" else "Vacant")
                    unit.tenancy?.let { tenancy ->
                        Text("${Format.rupees(tenancy.monthlyRentRupees)} · due day ${tenancy.dueDay}")
                    }
                }
            }
        }
        item {
            TextButton(onClick = onSignOut) { Text("Sign out") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun UnitDetailScreen(
    container: AppContainer,
    unitId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onRepair: (String) -> Unit,
    onNewRepair: () -> Unit,
    onRecord: (tenancyId: String, month: String) -> Unit,
) {
    val model = remember(unitId) { container.unitDetail(unitId) }
    DisposableEffect(model) { onDispose { model.close() } }
    LaunchedEffect(unitId) { model.load() }
    val state by model.state.collectAsStateCompat()
    val record = state.record
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val currentMonth = CalendarMonths.currentMonth(container.today.isoDate())
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(record?.unit?.label ?: "Unit", onBack)
        if (state.loading && record == null) Loading()
        ErrorText(state.error)
        if (record != null) {
            val unit = record.unit
            Text(if (unit.occupied) "Occupied" else "Vacant")
            OutlinedButton(onClick = onEdit) { Text("Edit unit") }
            val tenancy = unit.tenancy
            if (unit.occupied && tenancy != null) {
                Text(tenancy.tenantName, style = MaterialTheme.typography.titleMedium)
                Text(tenancy.tenantPhone)
                Text("${Format.rupees(tenancy.monthlyRentRupees)} a month · due day ${tenancy.dueDay}")
                tenancy.leaseEndDate?.let { end ->
                    Text("Lease end ${Format.longDate(end)}")
                    Text("This date is only a record. It does not create a reminder or a document.")
                }
                val link = tenancy.tenantLink
                if (link.isNullOrBlank()) {
                    Text("The tenant link is not available yet.")
                } else {
                    Text(link)
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(link))
                            copied = true
                        },
                    ) { Text(if (copied) "Link copied" else "Copy tenant link") }
                }
            } else {
                Text("Vacant. There is no tenant link and no rent line.")
            }
            Button(onClick = onNewRepair) { Text("Open a repair") }
            Text("Repairs", style = MaterialTheme.typography.titleMedium)
            if (record.repairs.isEmpty()) Text("No repairs on this unit.")
            record.repairs.forEach { repair ->
                Card(Modifier.fillMaxWidth().clickable { onRepair(repair.id) }) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(repair.description)
                        StatusPill(repair.status)
                        Text(Format.longDate(repair.openedAtIso), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (unit.occupied) {
                Text("Rent", style = MaterialTheme.typography.titleMedium)
                if (record.rentLines.isEmpty()) Text("No rent lines yet.")
                record.rentLines.forEach { line ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(Format.monthLabel(line.month), style = MaterialTheme.typography.titleSmall)
                            Text("Due ${Format.rupees(line.amountDueRupees)}")
                            Text("Received ${Format.rupees(line.amountReceivedRupees)}")
                            Text(Format.rentPosition(line.amountDueRupees, line.amountReceivedRupees))
                            line.entries.forEach { entry ->
                                Text(Format.receiptLine(entry), style = MaterialTheme.typography.bodySmall)
                            }
                            if (line.month == currentMonth) {
                                Button(onClick = { onRecord(line.tenancyId, line.month) }) {
                                    Text("Record what arrived")
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun UnitEditorScreen(
    container: AppContainer,
    unitId: String?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val model = remember(unitId) { container.unitEditor(unitId) }
    DisposableEffect(model) { onDispose { model.close() } }
    LaunchedEffect(unitId) { model.load() }
    val state by model.state.collectAsStateCompat()
    val draft = state.draft
    LaunchedEffect(state.savedId) {
        if (state.savedId != null) onSaved()
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(if (unitId == null) "Add a unit" else "Edit unit", onBack)
        if (state.loading) Loading()
        OutlinedTextField(
            value = draft.label,
            onValueChange = model::setLabel,
            label = { Text("Label") },
            placeholder = { Text("B-204, Andheri") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(if (draft.occupied) "Occupied" else "Vacant")
            Switch(checked = draft.occupied, onCheckedChange = model::setOccupied)
        }
        if (draft.occupied) {
            OutlinedTextField(
                value = draft.tenantName,
                onValueChange = model::setTenantName,
                label = { Text("Tenant name") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = draft.tenantPhone,
                onValueChange = model::setTenantPhone,
                label = { Text("Tenant phone") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            OutlinedTextField(
                value = draft.monthlyRentRupees,
                onValueChange = model::setMonthlyRent,
                label = { Text("Monthly rent (₹)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(
                value = draft.dueDay,
                onValueChange = model::setDueDay,
                label = { Text("Due day") },
                supportingText = { Text("A day of the month. Leave this as 1, or set another day. The rent line is still the calendar month.") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            OutlinedTextField(
                value = draft.leaseEndDate,
                onValueChange = model::setLeaseEnd,
                label = { Text("Lease end (optional)") },
                placeholder = { Text("2027-03-31") },
                supportingText = { Text("Only a date. Saving it does not create a document, a reminder, or a renewal.") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }
        ErrorText(state.error)
        Button(onClick = model::save, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.saving) "Saving…" else "Save unit")
        }
        Spacer(Modifier.height(24.dp))
    }
}
