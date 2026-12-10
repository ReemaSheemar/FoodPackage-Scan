package com.akshi.app

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.akshi.app.data.AppLanguage
import com.akshi.app.scan.ScannerViewModel
import com.akshi.app.ui.components.ListeningSheet
import com.akshi.app.ui.screens.AllergensScreen
import com.akshi.app.ui.screens.FavouritesScreen
import com.akshi.app.ui.screens.MenuScreen
import com.akshi.app.ui.screens.OnboardingScreen
import com.akshi.app.ui.screens.ProfileScreen
import com.akshi.app.ui.screens.ScannerScreen
import com.akshi.app.ui.screens.SettingsScreen
import com.akshi.app.ui.screens.SplashScreen
import com.akshi.app.ui.theme.AkshiTheme
import com.akshi.app.ui.theme.LightColors
import com.akshi.app.ui.theme.colorsFor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val c = container
        setContent {
            val settings by c.settings.collectAsState()
            val language = settings?.language ?: AppLanguage.ENGLISH
            val colors = colorsFor(settings?.theme ?: com.akshi.app.data.AppTheme.LIGHT, systemDark = false)
            // Status bar icons follow the app's own theme, not the phone's dark mode.
            val view = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect {
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !colors.isDark
                controller.isAppearanceLightNavigationBars = !colors.isDark
            }
            Localized(language) {
                AkshiTheme(colors = colors, language = language, boldText = settings?.boldText ?: false) {
                    Box(Modifier.fillMaxSize().background(colors.background)) {
                        AkshiNav()
                        val listen by c.listener.ui.collectAsState()
                        ListeningSheet(listen) { c.listener.answerByTap(it) }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) container.speaker.stop()
        super.onDestroy()
    }
}

/** Switches every stringResource() to the app's chosen language without restarting the activity. */
@Composable
private fun Localized(language: AppLanguage, content: @Composable () -> Unit) {
    val base = LocalContext.current
    val localized = remember(language, base) {
        val config = android.content.res.Configuration(base.resources.configuration)
        config.setLocale(language.locale)
        val res = base.createConfigurationContext(config).resources
        object : ContextWrapper(base) {
            override fun getResources(): Resources = res
        } as Context
    }
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalConfiguration provides localized.resources.configuration,
        content = content,
    )
}

@Composable
private fun AkshiNav() {
    val nav = rememberNavController()
    val app = LocalContext.current.container
    val scannerVm: ScannerViewModel = viewModel { ScannerViewModel(app) }
    NavHost(navController = nav, startDestination = "splash") {
        composable("splash") {
            SplashScreen { onboarded ->
                nav.navigate(if (onboarded) "scanner" else "onboarding") { popUpTo("splash") { inclusive = true } }
            }
        }
        composable("onboarding") {
            OnboardingScreen {
                nav.navigate("scanner") { popUpTo("onboarding") { inclusive = true } }
            }
        }
        composable("scanner") {
            ScannerScreen(
                vm = scannerVm,
                onMenu = { nav.navigate("menu") { launchSingleTop = true } },
                onNeedPermission = { nav.navigate("onboarding") { popUpTo("scanner") { inclusive = true } } },
            )
        }
        composable("menu") {
            MenuScreen(
                onFavourites = { nav.navigate("favourites") },
                onAllergens = { nav.navigate("allergens") },
                onProfile = { nav.navigate("profile") },
                onSettings = { nav.navigate("settings") },
                onBack = { nav.popBackStack() },
            )
        }
        composable("favourites") { FavouritesScreen(onBack = { nav.popBackStack() }) }
        composable("allergens") { AllergensScreen(onBack = { nav.popBackStack() }) }
        composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
        composable("profile") {
            ProfileScreen(
                onBack = { nav.popBackStack() },
                onAllergens = { nav.navigate("allergens") },
                onFavourites = { nav.navigate("favourites") },
            )
        }
    }
}
