package com.akshi.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.akshi.app.R
import com.akshi.app.container
import com.akshi.app.ui.components.AkshiEye
import com.akshi.app.ui.components.AkshiWordmark
import com.akshi.app.ui.components.screenFraction
import androidx.compose.foundation.layout.width
import com.akshi.app.ui.theme.Akshi
import kotlinx.coroutines.delay

/** Logo, "AKSHI", "Know beyond sight", a spoken cue, no buttons, then on to the app. */
@Composable
fun SplashScreen(onDone: (onboarded: Boolean) -> Unit) {
    val c = LocalContext.current.container
    val alpha = remember { Animatable(0f) }
    val tagline = stringResource(R.string.tagline)
    val appName = stringResource(R.string.app_name)
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(500))
        c.speaker.speak(c.text(R.string.splash_spoken))
        delay(300)
        var s = c.settings.value
        while (s == null) { delay(50); s = c.settings.value }
        onDone(s.onboarded)
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Akshi.colors.background)
            .clearAndSetSemantics { contentDescription = "$appName. $tagline" }
            .alpha(alpha.value),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AkshiEye(Modifier.width(screenFraction(0.42f, 120.dp, 260.dp)))
        Spacer(Modifier.height(20.dp))
        AkshiWordmark(Modifier.width(screenFraction(0.55f, 150.dp, 320.dp)))
        Spacer(Modifier.height(8.dp))
        Text(tagline, color = Akshi.colors.textSecondary, style = MaterialTheme.typography.bodyLarge)
    }
}
