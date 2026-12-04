package app.landlordrepair.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.landlordrepair.presentation.AppContainer

private sealed interface Screen {
    data object Repairs : Screen
    data class RepairDetail(val id: String) : Screen
    data class NewRepair(val unitId: String?) : Screen
    data object Rent : Screen
    data class RecordRent(val tenancyId: String, val month: String) : Screen
    data object Units : Screen
    data class UnitDetail(val id: String) : Screen
    data class UnitEditor(val id: String?) : Screen
}

@Composable
fun App(container: AppContainer) {
    InstallImages()
    LandlordTheme {
        val session by rememberSession(container)
        if (!session.signedIn) {
            val login = remember { container.login() }
            DisposableEffect(login) { onDispose { login.close() } }
            LoginScreen(login)
        } else {
            Portfolio(container, session.name)
        }
    }
}

@Composable
private fun rememberSession(container: AppContainer) =
    container.session.state.collectAsStateCompat()

@Composable
private fun Portfolio(container: AppContainer, landlordName: String) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Repairs) }
    val top = stack.last()
    SystemBack(enabled = stack.size > 1) {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }
    Scaffold(
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
        bottomBar = {
            if (stack.size == 1) {
                NavigationBar {
                    Tab("Repairs", top is Screen.Repairs) { stack.replace(Screen.Repairs) }
                    Tab("Rent", top is Screen.Rent) { stack.replace(Screen.Rent) }
                    Tab("Units", top is Screen.Units) { stack.replace(Screen.Units) }
                }
            }
        },
    ) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            when (val screen = top) {
                Screen.Repairs -> RepairsScreen(
                    container = container,
                    onOpen = { stack.add(Screen.RepairDetail(it)) },
                    onNew = { stack.add(Screen.NewRepair(null)) },
                )
                is Screen.RepairDetail -> RepairDetailScreen(
                    container = container,
                    repairId = screen.id,
                    onBack = { stack.removeAt(stack.lastIndex) },
                )
                is Screen.NewRepair -> NewRepairScreen(
                    container = container,
                    preselectedUnitId = screen.unitId,
                    onBack = { stack.removeAt(stack.lastIndex) },
                    onCreated = { stack.removeAt(stack.lastIndex) },
                )
                Screen.Rent -> RentScreen(
                    container = container,
                    onRecord = { tenancyId, month -> stack.add(Screen.RecordRent(tenancyId, month)) },
                )
                is Screen.RecordRent -> RecordRentScreen(
                    container = container,
                    tenancyId = screen.tenancyId,
                    month = screen.month,
                    onBack = { stack.removeAt(stack.lastIndex) },
                    onSaved = { stack.removeAt(stack.lastIndex) },
                )
                Screen.Units -> UnitsScreen(
                    container = container,
                    landlordName = landlordName,
                    onOpen = { stack.add(Screen.UnitDetail(it)) },
                    onAdd = { stack.add(Screen.UnitEditor(null)) },
                    onSignOut = { container.session.signOut() },
                )
                is Screen.UnitDetail -> UnitDetailScreen(
                    container = container,
                    unitId = screen.id,
                    onBack = { stack.removeAt(stack.lastIndex) },
                    onEdit = { stack.add(Screen.UnitEditor(screen.id)) },
                    onRepair = { stack.add(Screen.RepairDetail(it)) },
                    onNewRepair = { stack.add(Screen.NewRepair(screen.id)) },
                    onRecord = { tenancyId, month -> stack.add(Screen.RecordRent(tenancyId, month)) },
                )
                is Screen.UnitEditor -> UnitEditorScreen(
                    container = container,
                    unitId = screen.id,
                    onBack = { stack.removeAt(stack.lastIndex) },
                    onSaved = { stack.removeAt(stack.lastIndex) },
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Tab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        icon = {},
    )
}

private fun MutableList<Screen>.replace(screen: Screen) {
    clear()
    add(screen)
}
