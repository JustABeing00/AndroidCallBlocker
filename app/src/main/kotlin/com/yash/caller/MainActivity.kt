package com.yash.caller

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.yash.caller.ui.CallerRoot
import com.yash.caller.ui.CallerViewModel
import com.yash.caller.ui.theme.CallerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CallerViewModel by viewModels {
        CallerViewModel.factory((application as CallerApp).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Hold the system splash until the first settings snapshot has been read.
        splashScreen.setKeepOnScreenCondition { !viewModel.uiState.value.loaded }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            CallerTheme {
                CallerRoot(viewModel)
            }
        }
    }
}
