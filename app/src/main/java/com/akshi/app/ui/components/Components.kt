package com.akshi.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akshi.app.R
import com.akshi.app.speech.ListenStep
import com.akshi.app.speech.ListenUi
import com.akshi.app.ui.theme.Akshi
import kotlin.math.sin

/** Reem's logo eye (exported from her Figma component). Width comes from [modifier]; height keeps the ratio. */
@Composable
fun AkshiEye(modifier: Modifier = Modifier, color: Color = Akshi.colors.action) {
    Image(
        painter = painterResource(R.drawable.akshi_logo_eye),
        contentDescription = null,
        colorFilter = ColorFilter.tint(color),
        contentScale = ContentScale.Fit,
        modifier = modifier.aspectRatio(315f / 170f),
    )
}

/** Reem's "AKSHI" wordmark (outlined Manrope ExtraBold from her Figma). */
@Composable
fun AkshiWordmark(modifier: Modifier = Modifier, color: Color = Akshi.colors.action) {
    Image(
        painter = painterResource(R.drawable.akshi_logo_wordmark),
        contentDescription = null,
        colorFilter = ColorFilter.tint(color),
        contentScale = ContentScale.Fit,
        modifier = modifier.aspectRatio(190f / 45f),
    )
}

/** A size that follows the phone: [fraction] of the screen width, kept between [min] and [max]. */
@Composable
fun screenFraction(fraction: Float, min: Dp, max: Dp): Dp {
    val width = LocalConfiguration.current.screenWidthDp.dp
    return (width * fraction).coerceIn(min, max)
}

/** Primary pill button: 64 high, theme action colour. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, secondary: Boolean = false) {
    val c = Akshi.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(if (secondary) Color.Transparent else c.action)
            .border(BorderStroke(2.dp, c.action), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (secondary) c.action else c.onAction,
            style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
        )
    }
}

/** A choice row: icon + label (+ value). Selected = subtle accent tint, 2px accent border, tick. Never black fill. */
@Composable
fun OptionRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    value: String? = null,
    selected: Boolean = false,
    tint: Color? = null,
) {
    val c = Akshi.colors
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(if (selected) c.accentSubtle else c.surface)
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.action else c.hairline), shape)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint ?: (if (selected) c.action else c.text), modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, color = if (selected) c.action else c.text, style = MaterialTheme.typography.titleMedium)
            if (value != null) Text(value, color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = c.action, modifier = Modifier.size(28.dp))
        }
    }
}

/** Top bar for Profile/Settings screens: back arrow only (48dp, TalkBack "Back"). */
@Composable
fun BackBar(onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.size(56.dp)) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = Akshi.colors.text, modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
fun ScreenTitle(title: String, body: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            title, color = Akshi.colors.text, style = MaterialTheme.typography.headlineLarge,
            textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() },
        )
        if (body != null) {
            Spacer(Modifier.height(8.dp))
            Text(body, color = Akshi.colors.textSecondary, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}

/** Soft glowing aperture behind a hero icon (premium style). Hidden in high contrast. */
@Composable
fun Aperture(size: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Akshi.colors
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        if (!c.isHighContrast) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(c.glow, radius = this.size.minDimension / 2f)
                drawCircle(c.hairline, radius = this.size.minDimension * 0.42f, style = Stroke(1.5f))
                drawCircle(c.hairline, radius = this.size.minDimension * 0.34f, style = Stroke(1.5f))
                drawCircle(c.background, radius = this.size.minDimension * 0.28f)
            }
        }
        content()
    }
}

/**
 * Reem's 3-step listening sheet, shown whenever the user answers by voice:
 * 1 Idle (dotted line + "Say ..."), 2 Writing (live bars + partial words), 3 Heard (fuller bars + words).
 */
@Composable
fun ListeningSheet(state: ListenUi, onChoice: (String) -> Unit) {
    val c = Akshi.colors
    AnimatedVisibility(
        visible = state.active,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .background(c.background)
                    .border(BorderStroke(1.dp, c.hairline), RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.width(40.dp).height(4.dp).clip(CircleShape).background(c.hairline))
                Spacer(Modifier.height(20.dp))
                Waveform(step = state.step, level = state.level, modifier = Modifier.fillMaxWidth().height(56.dp))
                Spacer(Modifier.height(16.dp))
                val words = state.words
                Text(
                    if (words.isBlank()) state.hint else words,
                    color = if (words.isBlank()) c.textSecondary else c.text,
                    style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    when (state.step) {
                        ListenStep.IDLE -> stringResource(R.string.listen_idle)
                        ListenStep.WRITING -> stringResource(R.string.listen_writing)
                        ListenStep.HEARD -> stringResource(R.string.listen_heard)
                    },
                    color = c.textSecondary, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                )
                if (state.choices.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        state.choices.forEachIndexed { i, choice ->
                            PillButton(choice, { onChoice(choice) }, Modifier.weight(1f), secondary = i > 0)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun Waveform(step: ListenStep, level: Float, modifier: Modifier) {
    val c = Akshi.colors
    val t = rememberInfiniteTransition(label = "wave")
    val phase by t.animateFloat(0f, 6.283f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "phase")
    val shimmer by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "shimmer")
    val target = when (step) {
        ListenStep.IDLE -> 0f
        ListenStep.WRITING -> 0.35f + level * 0.65f
        ListenStep.HEARD -> 0.85f
    }
    val amp by animateFloatAsState(target, tween(160), label = "amp")
    Canvas(modifier) {
        val bars = 28
        val gap = size.width / bars
        val barW = gap * 0.45f
        for (i in 0 until bars) {
            val x = gap * i + gap / 2f
            if (step == ListenStep.IDLE) {
                val a = if (i % 2 == 0) shimmer else 1.3f - shimmer
                drawCircle(c.action.copy(alpha = a.coerceIn(0.2f, 1f)), radius = barW / 2.2f, center = Offset(x, size.height / 2f))
            } else {
                val wave = (sin(phase + i * 0.55f) + 1f) / 2f
                val hgt = (0.15f + amp * (0.35f + 0.65f * wave)) * size.height
                drawRoundRect(
                    c.action,
                    topLeft = Offset(x - barW / 2f, (size.height - hgt) / 2f),
                    size = Size(barW, hgt),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }
    }
}
