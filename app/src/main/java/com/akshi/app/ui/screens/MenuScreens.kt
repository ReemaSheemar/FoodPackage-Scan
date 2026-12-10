package com.akshi.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.akshi.app.R
import com.akshi.app.container
import com.akshi.app.domain.AllergenStatus
import com.akshi.app.domain.Allergens
import com.akshi.app.domain.ProductReport
import com.akshi.app.scan.allergenLabel
import com.akshi.app.speech.VoiceCommands
import com.akshi.app.speech.VoiceCommands.Command
import com.akshi.app.ui.askYesNo
import com.akshi.app.ui.canListen
import com.akshi.app.ui.components.AkshiEye
import com.akshi.app.ui.components.Aperture
import com.akshi.app.ui.components.BackBar
import com.akshi.app.ui.components.OptionRow
import com.akshi.app.ui.components.PillButton
import com.akshi.app.ui.components.ScreenTitle
import com.akshi.app.ui.components.screenFraction
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.akshi.app.ui.theme.Akshi
import kotlinx.coroutines.launch

/** Voice menu: a speaking aperture and four option circles. No text on screen; TalkBack names each circle. */
@Composable
fun MenuScreen(
    onFavourites: () -> Unit,
    onAllergens: () -> Unit,
    onProfile: () -> Unit,
    onSettings: () -> Unit,
    onBack: () -> Unit,
) {
    val c = LocalContext.current.container
    LaunchedEffect(Unit) {
        if (c.canListen()) c.listener.show(c.text(R.string.hint_menu))
        c.speaker.speak(c.text(R.string.menu_spoken))
        if (!c.canListen()) return@LaunchedEffect
        repeat(2) { attempt ->
            if (attempt > 0) c.speaker.speak(c.text(R.string.didnt_catch_choice))
            val heard = c.listener.listen(c.currentLanguage().locale, c.text(R.string.hint_menu))
            when (VoiceCommands.parse(heard)) {
                Command.FAVOURITES -> { onFavourites(); return@LaunchedEffect }
                Command.ALLERGENS -> { onAllergens(); return@LaunchedEffect }
                Command.PROFILE -> { onProfile(); return@LaunchedEffect }
                Command.SETTINGS -> { onSettings(); return@LaunchedEffect }
                Command.BACK, Command.SCAN, Command.NO -> { onBack(); return@LaunchedEffect }
                Command.HELP -> c.speaker.speak(c.text(R.string.help_spoken))
                else -> {}
            }
        }
    }
    Column(
        Modifier.fillMaxSize().background(Akshi.colors.background).systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BackBar(onBack)
        Spacer(Modifier.height(8.dp))
        val hero = screenFraction(0.42f, 130.dp, 220.dp)
        Aperture(hero) { AkshiEye(Modifier.width(hero * 0.5f)) }
        Spacer(Modifier.height(32.dp))
        Column(
            Modifier.widthIn(max = 420.dp).padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                MenuCircle(Icons.Rounded.Favorite, stringResource(R.string.favourites_title), onFavourites, Modifier.weight(1f))
                MenuCircle(Icons.Rounded.Shield, stringResource(R.string.allergens_title), onAllergens, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                MenuCircle(Icons.Rounded.Person, stringResource(R.string.profile_title), onProfile, Modifier.weight(1f))
                MenuCircle(Icons.Rounded.Settings, stringResource(R.string.settings_title), onSettings, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MenuCircle(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    val c = Akshi.colors
    Box(
        modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(c.surface)
            .border(BorderStroke(2.dp, c.action), CircleShape)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = c.action, modifier = Modifier.size(48.dp))
    }
}

@Composable
fun FavouritesScreen(onBack: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val favourites by c.favourites.all().collectAsState(initial = null)
    LaunchedEffect(favourites == null) {
        val list = favourites ?: return@LaunchedEffect
        c.speaker.speak(
            if (list.isEmpty()) c.text(R.string.favourites_empty)
            else c.text(R.string.favourites_spoken, list.size, list.take(5).joinToString(", ") { it.name })
        )
    }
    ListScreen(onBack, stringResource(R.string.favourites_title), stringResource(R.string.favourites_body)) {
        val list = favourites ?: emptyList()
        if (list.isEmpty()) {
            Text(stringResource(R.string.favourites_empty), color = Akshi.colors.textSecondary, style = MaterialTheme.typography.bodyLarge)
        }
        list.forEach { f ->
            val removeLabel = stringResource(R.string.remove_item, f.name)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OptionRow(f.name, {
                    scope.launch {
                        val product = c.db.products().find(f.barcode)
                        val text = if (product == null) f.name else {
                            val r = ProductReport.evaluate(product, c.settings.value?.allergens ?: emptySet())
                            val warn = when (r.status) {
                                AllergenStatus.CONTAINS -> c.text(R.string.alert_contains, r.matched.joinToString(", ") { c.text(allergenLabel(it)) })
                                AllergenStatus.MAY_CONTAIN -> c.text(R.string.alert_may, r.matched.joinToString(", ") { c.text(allergenLabel(it)) })
                                AllergenStatus.UNKNOWN -> c.text(R.string.alert_unknown)
                                else -> c.text(R.string.alert_none)
                            }
                            listOf(product.name, product.brand, product.quantity).filter { it.isNotBlank() }.joinToString(", ") + ". " + warn
                        }
                        c.speaker.speak(text)
                    }
                }, Modifier.weight(1f), icon = Icons.Rounded.Favorite, value = f.brand.ifBlank { null }, tint = Akshi.colors.allergen)
                IconButton(onClick = {
                    scope.launch {
                        if (c.askYesNo(c.text(R.string.remove_confirm, f.name)) == true) {
                            c.favourites.remove(f.barcode)
                            c.haptics.success()
                            c.speaker.speak(c.text(R.string.removed, f.name))
                        }
                    }
                }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = removeLabel, tint = Akshi.colors.text)
                }
            }
        }
    }
}

@Composable
fun AllergensScreen(onBack: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val settings by c.settings.collectAsState()
    val chosen = settings?.allergens ?: emptySet()
    fun spokenList(ids: Set<String>) =
        if (ids.isEmpty()) c.text(R.string.allergens_none) else c.text(R.string.allergens_current, ids.joinToString(", ") { c.text(allergenLabel(it)) })

    LaunchedEffect(Unit) { c.speaker.speak(spokenList(chosen) + " " + c.text(R.string.allergens_screen_hint)) }

    ListScreen(onBack, stringResource(R.string.allergens_title), stringResource(R.string.allergens_body)) {
        PillButton(stringResource(R.string.add_by_voice), {
            scope.launch {
                c.speaker.speak(c.text(R.string.allergens_say_now))
                val heard = c.listener.listen(c.currentLanguage().locale, c.text(R.string.hint_allergens))
                val found = Allergens.fromSpeech(heard ?: "")
                if (found.isEmpty()) {
                    c.speaker.speak(c.text(R.string.allergens_not_understood))
                } else {
                    c.settingsRepo.setAllergens(chosen + found)
                    c.haptics.success()
                    c.speaker.speak(c.text(R.string.allergens_saved, found.joinToString(", ") { c.text(allergenLabel(it)) }))
                }
            }
        })
        Allergens.all.forEach { a ->
            val selected = a.id in chosen
            val name = stringResource(allergenLabel(a.id))
            OptionRow(name, {
                scope.launch {
                    if (selected) {
                        c.settingsRepo.setAllergens(chosen - a.id)
                        c.speaker.speak(c.text(R.string.allergen_removed, name))
                    } else {
                        c.settingsRepo.setAllergens(chosen + a.id)
                        c.haptics.tick()
                        c.speaker.speak(c.text(R.string.allergen_added, name))
                    }
                }
            }, icon = Icons.Rounded.Shield, selected = selected, tint = if (selected) Akshi.colors.allergen else null)
        }
    }
}

/** Shared layout for list screens: back arrow only, centred title and body, scrolling content. */
@Composable
fun ListScreen(onBack: () -> Unit, title: String, body: String?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Akshi.colors.background).systemBarsPadding()) {
        BackBar(onBack)
        Column(
            Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScreenTitle(title, body)
            Spacer(Modifier.height(8.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun MicHint() {
    Icon(Icons.Rounded.Mic, contentDescription = null, tint = Akshi.colors.action)
}
