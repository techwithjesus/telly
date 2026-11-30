package dev.telly.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import dev.telly.launcher.ui.HomeScreen
import dev.telly.launcher.ui.LauncherViewModel
import dev.telly.launcher.ui.TellyTheme

class MainActivity : ComponentActivity() {

    private val viewModel: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Es la pantalla de inicio: "Atrás" no debe sacarnos de aquí.
        onBackPressedDispatcher.addCallback(this) { }
        setContent {
            TellyTheme {
                HomeScreen(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }
}
