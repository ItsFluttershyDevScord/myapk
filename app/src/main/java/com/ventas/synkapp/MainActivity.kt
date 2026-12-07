package com.ventas.synkapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ventas.synkapp.ui.AppRoot
import com.ventas.synkapp.ui.SynkTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SynkTheme {
                AppRoot()
            }
        }
    }
}
