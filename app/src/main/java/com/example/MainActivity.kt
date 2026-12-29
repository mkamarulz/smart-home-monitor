package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.SmartHomeViewModel
import com.example.ui.screens.SmartHomeApp
import com.example.ui.theme.SmartHomeMonitorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SmartHomeMonitorTheme {
                val smartHomeViewModel: SmartHomeViewModel = viewModel(
                    factory = SmartHomeViewModel.Factory(application),
                )
                SmartHomeApp(viewModel = smartHomeViewModel)
            }
        }
    }
}
