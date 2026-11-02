package com.autofit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.autofit.presentation.navigation.AutoFitNavHost
import com.autofit.ui.theme.AutoFitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AutoFitTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    AutoFitNavHost(modifier = Modifier.padding(innerPadding))
                }
            }
        }
    }
}
