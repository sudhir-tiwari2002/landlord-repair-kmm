package app.landlordrepair.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.landlordrepair.domain.Format
import app.landlordrepair.presentation.AppContainer

@Composable
fun RentScreen(
    container: AppContainer,
    onRecord: (tenancyId: String, month: String) -> Unit,
) {
    val model = remember { container.rent() }
    DisposableEffect(model) { onDispose { model.close() } }
    LaunchedEffect(Unit) { model.refresh() }
    val state by model.state.collectAsStateCompat()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenTitle(state.monthLabel)
            Text("This is the calendar month. Recording what arrived does not collect a payment.")
            Spacer(Modifier.height(8.dp))
            FilterChip(
                selected = state.unpaidOnly,
                onClick = { model.setUnpaidOnly(!state.unpaidOnly) },
                label = { Text("Unpaid") },
            )
            ErrorText(state.error)
            if (state.loading) Loading()
            if (!state.loading && state.lines.isEmpty()) {
                Text(if (state.unpaidOnly) "Nothing unpaid for this month." else "No occupied units for this month.")
            }
        }
        items(state.lines, key = { it.tenancyId }) { line ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(line.unitLabel, style = MaterialTheme.typography.titleMedium)
                    Text(line.tenantName)
                    Text("Due ${Format.rupees(line.amountDueRupees)}")
                    Text("Received ${Format.rupees(line.amountReceivedRupees)}")
                    Text(Format.rentPosition(line.amountDueRupees, line.amountReceivedRupees))
                    line.entries.forEach { entry ->
                        Text(Format.receiptLine(entry), style = MaterialTheme.typography.bodySmall)
                    }
                    Button(onClick = { onRecord(line.tenancyId, line.month) }) { Text("Record what arrived") }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun RecordRentScreen(
    container: AppContainer,
    tenancyId: String,
    month: String,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val model = remember(tenancyId, month) { container.recordRent(tenancyId, month) }
    DisposableEffect(model) { onDispose { model.close() } }
    val state by model.state.collectAsStateCompat()
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle("Record ${state.monthLabel}", onBack)
        Text("Save the landlord’s note of what arrived. This does not move money, and there is no charge to confirm.")
        OutlinedTextField(
            value = state.amount,
            onValueChange = model::setAmount,
            label = { Text("Amount received (₹)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        DateField(label = "Date", value = state.date, onValue = model::setDate)
        OutlinedTextField(
            value = state.method,
            onValueChange = model::setMethod,
            label = { Text("How it arrived") },
            placeholder = { Text("UPI, bank, cash, or other") },
            supportingText = { Text("Type the words. This is not a payment.") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = state.reference,
            onValueChange = model::setReference,
            label = { Text("Reference (optional)") },
            placeholder = { Text("UTR or other note") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        ErrorText(state.error)
        Button(onClick = model::save, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.saving) "Saving…" else "Save record")
        }
        Spacer(Modifier.height(24.dp))
    }
}
