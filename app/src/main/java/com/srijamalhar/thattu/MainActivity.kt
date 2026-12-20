package com.srijamalhar.thattu

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.srijamalhar.thattu.ui.locale.AppLocales
import com.srijamalhar.thattu.ui.navigation.ThattuNavHost
import com.srijamalhar.thattu.ui.theme.ThattuTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocales.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ThattuTheme { ThattuNavHost() }
        }
    }
}
