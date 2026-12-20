package com.srijamalhar.thattu

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import com.srijamalhar.thattu.ui.locale.AppLocales
import com.srijamalhar.thattu.ui.navigation.ThattuNavHost
import com.srijamalhar.thattu.ui.theme.ThattuTheme
import com.srijamalhar.thattu.ui.theme.ThemeChoice
import com.srijamalhar.thattu.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocales.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeChoice.load(this)
        enableEdgeToEdge()
        setContent {
            val light = ThemeMode.light
            // Status and navigation bar icons follow the palette: dark icons on paper, light icons on night blue.
            LaunchedEffect(light) {
                val bars = if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT) else SystemBarStyle.dark(Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            ThattuTheme { ThattuNavHost() }
        }
    }
}
