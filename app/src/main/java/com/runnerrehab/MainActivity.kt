package com.runnerrehab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SessionStore.init(this)
        MapStore.init(this)
        enableEdgeToEdge()

        setContent {
            MaterialTheme {
                RunnerRehabApp()
            }
        }
    }
}
