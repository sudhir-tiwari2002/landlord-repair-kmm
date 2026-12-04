package app.landlordrepair

import androidx.compose.ui.window.ComposeUIViewController
import app.landlordrepair.presentation.AppContainer
import app.landlordrepair.ui.App
import platform.Foundation.NSBundle
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    val configured = NSBundle.mainBundle.objectForInfoDictionaryKey("API_BASE_URL") as? String
    val container = AppContainer.create(configured ?: "http://127.0.0.1:3000")
    return ComposeUIViewController { App(container) }
}
