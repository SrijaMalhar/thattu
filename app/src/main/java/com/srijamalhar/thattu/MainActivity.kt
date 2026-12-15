package com.srijamalhar.thattu

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.srijamalhar.thattu.ui.navigation.ThattuNavHost
import com.srijamalhar.thattu.ui.theme.ThattuTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ThattuTheme { ThattuNavHost() }
        }
    }
}
