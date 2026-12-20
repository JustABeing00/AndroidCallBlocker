package com.yash.caller

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yash.caller.ui.CallerRoot
import com.yash.caller.ui.CallerViewModel
import com.yash.caller.ui.theme.CallerTheme

class MainActivity : FragmentActivity() {

    private val viewModel: CallerViewModel by viewModels {
        CallerViewModel.factory((application as CallerApp).container)
    }

    private var promptInFlight = false

    private val biometricCallback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            promptInFlight = false
            viewModel.onBiometricUnlocked()
        }

        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            promptInFlight = false
        }
    }

    private val biometricPrompt: BiometricPrompt by lazy {
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), biometricCallback)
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
                val ui by viewModel.uiState.collectAsStateWithLifecycle()
                val autoPrompt = ui.loaded && ui.lock.locked && ui.lock.biometricEnabled && ui.lock.biometricAvailable
                LaunchedEffect(autoPrompt) {
                    if (autoPrompt) showBiometricPrompt()
                }
                CallerRoot(viewModel, onRequestBiometric = { showBiometricPrompt() })
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app (home, recents, screen off) re-engages the lock.
        if (!isChangingConfigurations) viewModel.lockNow()
    }

    private fun showBiometricPrompt() {
        if (promptInFlight) return
        promptInFlight = true
        try {
            biometricPrompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle(getString(R.string.biometric_title))
                    .setSubtitle(getString(R.string.biometric_subtitle))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    .setNegativeButtonText(getString(R.string.biometric_negative))
                    .build(),
            )
        } catch (_: Exception) {
            promptInFlight = false
        }
    }
}
