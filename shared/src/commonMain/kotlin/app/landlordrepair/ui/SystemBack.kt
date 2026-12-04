package app.landlordrepair.ui

import androidx.compose.runtime.Composable

@Composable
expect fun SystemBack(enabled: Boolean, onBack: () -> Unit)
