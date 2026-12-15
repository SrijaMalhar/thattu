package com.srijamalhar.thattu.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.srijamalhar.thattu.ThattuApp
import com.srijamalhar.thattu.di.AppContainer

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as ThattuApp).container
