package app.landlordrepair

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import app.landlordrepair.presentation.AppContainer
import app.landlordrepair.ui.App

class MainActivity : ComponentActivity() {
    private val graph by viewModels<AppGraph> {
        ViewModelProvider.AndroidViewModelFactory.getInstance(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            App(graph.container)
        }
    }
}

class AppGraph(application: android.app.Application) : AndroidViewModel(application) {
    val container: AppContainer = AppContainer.create(BuildConfig.API_BASE_URL)

    override fun onCleared() {
        container.close()
    }
}
