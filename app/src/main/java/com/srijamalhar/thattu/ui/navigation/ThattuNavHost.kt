package com.srijamalhar.thattu.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.srijamalhar.thattu.feature.crackcapture.CrackScreen
import com.srijamalhar.thattu.feature.datacollection.RecordTapsScreen
import com.srijamalhar.thattu.feature.evidencevault.EvidenceVaultScreen
import com.srijamalhar.thattu.feature.inspection.HomeScreen
import com.srijamalhar.thattu.feature.inspection.InspectRoomScreen
import com.srijamalhar.thattu.feature.ponding.PondingScreen
import com.srijamalhar.thattu.feature.propertypassport.TimelineScreen
import com.srijamalhar.thattu.feature.rera.ReraScreen
import com.srijamalhar.thattu.feature.slopetest.SlopeTestScreen
import com.srijamalhar.thattu.feature.tenancy.TenancyScreen
import com.srijamalhar.thattu.feature.tiletest.TileTestScreen

object Routes {
    const val HOME = "home"
    const val TILE = "tile"
    const val SLOPE = "slope"
    const val VAULT = "vault"
    const val RERA = "rera"
    const val CRACK = "crack"
    const val PONDING = "ponding"
    const val TIMELINE = "timeline"
    const val TENANCY = "tenancy"
    const val RECORD_TAPS = "record_taps"
    const val INSPECT = "inspect"
}

@Composable
fun ThattuNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) { HomeScreen(onOpen = { navController.navigate(it) }) }
        composable(Routes.TILE) { TileTestScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SLOPE) { SlopeTestScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.VAULT) { EvidenceVaultScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.RERA) { ReraScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.CRACK) { CrackScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.PONDING) { PondingScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.TIMELINE) { TimelineScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.TENANCY) { TenancyScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.INSPECT) {
            InspectRoomScreen(onBack = { navController.popBackStack() }, onOpen = { navController.navigate(it) })
        }
        composable(Routes.RECORD_TAPS) { RecordTapsScreen(onBack = { navController.popBackStack() }) }
    }
}
