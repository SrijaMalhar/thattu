package com.srijamalhar.thattu.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.srijamalhar.thattu.feature.crackcapture.CrackScreen
import com.srijamalhar.thattu.feature.datacollection.HammerSpikeScreen
import com.srijamalhar.thattu.feature.datacollection.RecordTapsScreen
import com.srijamalhar.thattu.feature.device.DeviceReadinessScreen
import com.srijamalhar.thattu.feature.evidencevault.EvidenceVaultScreen
import com.srijamalhar.thattu.feature.inspection.HomeScreen
import com.srijamalhar.thattu.feature.inspection.InspectRoomScreen
import com.srijamalhar.thattu.feature.onboarding.Onboarding
import com.srijamalhar.thattu.feature.onboarding.OnboardingScreen
import com.srijamalhar.thattu.feature.ponding.PondingScreen
import com.srijamalhar.thattu.feature.propertypassport.TimelineScreen
import com.srijamalhar.thattu.feature.rera.ReraScreen
import com.srijamalhar.thattu.feature.slopetest.SlopeTestScreen
import com.srijamalhar.thattu.feature.tenancy.TenancyScreen
import com.srijamalhar.thattu.feature.witness.WitnessScreen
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
    const val ONBOARDING = "onboarding"
    const val HAMMER = "hammer"
    const val DEVICE = "device"
    const val WITNESS = "witness"
}

@Composable
fun ThattuNavHost(navController: NavHostController = rememberNavController()) {
    val context = LocalContext.current
    val start = remember { if (Onboarding.done(context)) Routes.HOME else Routes.ONBOARDING }
    NavHost(navController = navController, startDestination = start) {
        composable(Routes.ONBOARDING) {
            val leave = { route: String ->
                navController.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                if (route != Routes.HOME) navController.navigate(route)
            }
            OnboardingScreen(onInspect = { leave(Routes.INSPECT) }, onHome = { leave(Routes.HOME) })
        }
        composable(Routes.HOME) { HomeScreen(onOpen = { navController.navigate(it) }) }
        composable(Routes.TILE) { TileTestScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SLOPE) { SlopeTestScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.VAULT) { EvidenceVaultScreen(onBack = { navController.popBackStack() }, onBeWitness = { navController.navigate(Routes.WITNESS) }) }
        composable(Routes.RERA) { ReraScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.CRACK) { CrackScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.PONDING) { PondingScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.TIMELINE) { TimelineScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.TENANCY) { TenancyScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.INSPECT) {
            InspectRoomScreen(onBack = { navController.popBackStack() }, onOpen = { navController.navigate(it) })
        }
        composable(Routes.RECORD_TAPS) {
            RecordTapsScreen(onBack = { navController.popBackStack() }, onHammer = { navController.navigate(Routes.HAMMER) })
        }
        composable(Routes.HAMMER) { HammerSpikeScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.WITNESS) { WitnessScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DEVICE) { DeviceReadinessScreen(onBack = { navController.popBackStack() }) }
    }
}
