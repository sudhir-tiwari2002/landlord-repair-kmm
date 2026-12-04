package app.landlordrepair.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.landlordrepair.data.platformEngine
import app.landlordrepair.data.remote.createHttpClient
import app.landlordrepair.domain.Format
import app.landlordrepair.domain.RepairStatus
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val Ink = Color(0xFF1C1917)
private val Paper = Color(0xFFF6F3EE)
private val Card = Color(0xFFFFFCF8)
private val Green = Color(0xFF0F6E56)

@Composable
fun LandlordTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD7EFE6),
            onPrimaryContainer = Color(0xFF08382C),
            background = Paper,
            onBackground = Ink,
            surface = Card,
            onSurface = Ink,
            error = Color(0xFF8C3A2F),
            onError = Color.White,
        ),
        content = content,
    )
}

@Composable
fun InstallImages() {
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .components {
                add(KtorNetworkFetcherFactory(createHttpClient(platformEngine())))
            }
            .build()
    }
}

fun RepairStatus.tint(): Color = when (this) {
    RepairStatus.OPEN -> Color(0xFF8A5A00)
    RepairStatus.IN_PROGRESS -> Color(0xFF0F4C81)
    RepairStatus.CLOSED -> Green
}

@Composable
fun ScreenTitle(title: String, onBack: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ErrorText(message: String?) {
    if (!message.isNullOrBlank()) {
        Text(
            message,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
}

@Composable
fun Loading() {
    Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
        CircularProgressIndicator()
    }
}

@Composable
fun StatusPill(status: RepairStatus) {
    Surface(color = status.tint().copy(alpha = 0.12f), shape = RoundedCornerShape(999.dp)) {
        Text(
            status.label(),
            color = status.tint(),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun RemoteImage(url: String, description: String) {
    if (url.isBlank()) return
    AsyncImage(
        model = url,
        contentDescription = description,
        modifier = Modifier.fillMaxWidth().height(220.dp),
        contentScale = ContentScale.Crop,
    )
}

@Composable
fun PhotoField(
    hasPhoto: Boolean,
    buttonLabel: String,
    onPhoto: (ByteArray) -> Unit,
    onClear: () -> Unit,
    onFailure: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val launcher = rememberFilePickerLauncher(type = FileKitType.Image) { file ->
        if (file == null) return@rememberFilePickerLauncher
        scope.launch {
            try {
                onPhoto(file.readBytes())
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                onFailure("The photo could not be opened.")
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { launcher.launch() }) { Text(buttonLabel) }
            if (hasPhoto) {
                TextButton(onClick = onClear) { Text("Remove") }
            }
        }
        Text(
            if (hasPhoto) "One photo attached." else "No photo yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: String, onValue: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        supportingText = { Text(Format.longDate(value)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
    TextButton(onClick = { show = true }) { Text("Pick a date") }
    if (show) {
        val picker = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        picker.selectedDateMillis?.let { onValue(Format.isoDateFromEpochMillis(it)) }
                        show = false
                    },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = picker)
        }
    }
}
