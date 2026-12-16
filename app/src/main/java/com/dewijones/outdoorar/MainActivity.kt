package com.dewijones.outdoorar

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.dewijones.outdoorar.ui.OutdoorArScreen
import com.dewijones.outdoorar.ui.OutdoorArViewModel
import com.dewijones.outdoorar.ui.theme.OutdoorArTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModel = ViewModelProvider(this)[OutdoorArViewModel::class.java]
        setContent {
            OutdoorArTheme {
                OutdoorArScreen(viewModel = viewModel)
            }
        }
    }
}
