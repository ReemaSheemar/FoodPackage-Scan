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
import com.akshi.app.AppContainer
import com.akshi.app.data.Favourite
import com.akshi.app.ui.askYesNo
import com.akshi.app.ui.converse
import com.akshi.app.ui.tapChoice
import com.akshi.app.ui.VoiceOption
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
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
    // Only the first way out counts (a tap can both answer the spoken menu and press a circle).
    val left = remember { booleanArrayOf(false) }
    fun go(f: () -> Unit) { if (!left[0]) { left[0] = true; f() } }
    LaunchedEffect(Unit) {
        // Reem: Akshi reads the options one by one; tapping anywhere picks the one being read.
        val options = listOf(
            VoiceOption("favourites", c.text(R.string.favourites_title), emptyList()),
            VoiceOption("allergens", c.text(R.string.allergens_title), emptyList()),
            VoiceOption("profile", c.text(R.string.profile_title), emptyList()),
            VoiceOption("settings", c.text(R.string.settings_title), emptyList()),
            VoiceOption("back", c.text(R.string.back_to_scanner), emptyList()),
        )
        when (c.tapChoice(c.text(R.string.menu_tap_prompt), options)?.id) {
            "favourites" -> go(onFavourites)
            "allergens" -> go(onAllergens)
            "profile" -> go(onProfile)
            "settings" -> go(onSettings)
            else -> { c.speaker.speak(c.text(R.string.going_back)); go(onBack) }
        }
    }
    Column(
        Modifier.fillMaxSize().background(Akshi.colors.background).systemBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BackBar { go(onBack) }
        Spacer(Modifier.height(8.dp))
        val hero = screenFraction(0.42f, 130.dp, 220.dp)
        Aperture(hero) { AkshiEye(Modifier.width(hero * 0.5f)) }
        Spacer(Modifier.height(32.dp))
        Column(
            Modifier.widthIn(max = 420.dp).padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                MenuCircle(Icons.Rounded.Favorite, stringResource(R.string.favourites_title), { go(onFavourites) }, Modifier.weight(1f))
                MenuCircle(Icons.Rounded.Shield, stringResource(R.string.allergens_title), { go(onAllergens) }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                MenuCircle(Icons.Rounded.Person, stringResource(R.string.profile_title), { go(onProfile) }, Modifier.weight(1f))
                MenuCircle(Icons.Rounded.Settings, stringResource(R.string.settings_title), { go(onSettings) }, Modifier.weight(1f))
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

/** What Akshi says about one saved product: name, brand, size and the allergen check. */
suspend fun favouriteDetails(c: AppContainer, f: Favourite): String {
    val product = c.db.products().find(f.barcode) ?: return f.name
    val r = ProductReport.evaluate(product, c.settings.value?.allergens ?: emptySet())
    val warn = when (r.status) {
        AllergenStatus.CONTAINS -> c.text(R.string.alert_contains, r.matched.joinToString(", ") { c.text(allergenLabel(it)) })
        AllergenStatus.MAY_CONTAIN -> c.text(R.string.alert_may, r.matched.joinToString(", ") { c.text(allergenLabel(it)) })
        AllergenStatus.UNKNOWN -> c.text(R.string.alert_unknown)
        else -> c.text(R.string.alert_none)
    }
    return listOf(product.name, product.brand, product.quantity).filter { it.isNotBlank() }.joinToString(", ") + ". " + warn
}

private sealed interface ListAnswer {
    data object Back : ListAnswer
    data class Play(val n: Int) : ListAnswer
    data class Remove(val n: Int) : ListAnswer
}

/**
 * Favourites by voice: Akshi reads the numbered list, then the user says a number to hear it,
 * "remove" and a number to remove it, or "back". Taps on the list still work.
 */
@Composable
fun FavouritesScreen(onBack: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val favourites by c.favourites.all().collectAsState(initial = null)
    var round by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    LaunchedEffect(round) {
        // Reem: Akshi reads each saved product; a tap anywhere picks it. Then "Remove it?" (tap = yes, wait = no).
        while (true) {
            val list = c.favourites.all().first()
            if (list.isEmpty()) {
                c.speaker.speak(c.text(R.string.favourites_empty) + " " + c.text(R.string.going_back))
                onBack(); return@LaunchedEffect
            }
            val options = list.map { VoiceOption(it.barcode, it.name, emptyList()) } +
                VoiceOption("back", c.text(R.string.back), emptyList())
            val intro = c.text(R.string.favourites_title) + ". " + c.text(R.string.count_items, list.size) + "."
            val pick = c.tapChoice(intro, options)
            val f = list.firstOrNull { it.barcode == pick?.id }
            if (f == null) { c.speaker.speak(c.text(R.string.going_back)); onBack(); return@LaunchedEffect }
            c.speaker.speak(favouriteDetails(c, f))
            if (c.askYesNo(c.text(R.string.remove_confirm, f.name))) {
                c.favourites.remove(f.barcode)
                c.haptics.success()
                c.speaker.speak(c.text(R.string.removed, f.name))
            }
        }
    }
    ListScreen(onBack, stringResource(R.string.favourites_title), stringResource(R.string.favourites_body)) {
        val list = favourites ?: emptyList()
        if (list.isEmpty()) {
            Text(stringResource(R.string.favourites_empty), color = Akshi.colors.textSecondary, style = MaterialTheme.typography.bodyLarge)
        }
        list.forEachIndexed { i, f ->
            val removeLabel = stringResource(R.string.remove_item, f.name)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // A tap answers the spoken question, just like saying the number.
                OptionRow(f.name, { scope.launch { c.speaker.speak(favouriteDetails(c, f)) } },
                    Modifier.weight(1f), icon = Icons.Rounded.Favorite, value = f.brand.ifBlank { null }, tint = Akshi.colors.allergen)
                IconButton(onClick = { scope.launch { c.favourites.remove(f.barcode); round++ } }, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = removeLabel, tint = Akshi.colors.text)
                }
            }
        }
    }
}

private sealed interface AllergenEdit {
    data object Back : AllergenEdit
    data class Add(val ids: Set<String>) : AllergenEdit
    data class Remove(val ids: Set<String>) : AllergenEdit
}

/** My allergens by voice: say an allergen to add it, "remove" and the allergen to remove it, or "back". */
@Composable
fun AllergensScreen(onBack: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val settings by c.settings.collectAsState()
    val chosen = settings?.allergens ?: emptySet()
    var round by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    fun spokenList(ids: Set<String>) =
        if (ids.isEmpty()) c.text(R.string.allergens_none) else c.text(R.string.allergens_current, ids.joinToString(", ") { c.text(allergenLabel(it)) })
    fun names(ids: Set<String>) = ids.joinToString(", ") { c.text(allergenLabel(it)) }

    LaunchedEffect(round) {
        // Reem: options are read one by one and a tap picks: "Add an allergen", each saved allergen (to remove it), or Back.
        var intro = (note + " " + spokenList(c.settingsRepo.settings.first().allergens)).trim()
        note = ""
        while (true) {
            val current = c.settingsRepo.settings.first().allergens
            val options = listOf(VoiceOption("add", c.text(R.string.add_allergen), emptyList())) +
                current.map { VoiceOption(it, c.text(allergenLabel(it)), emptyList()) } +
                VoiceOption("back", c.text(R.string.back), emptyList())
            val pick = c.tapChoice(intro, options)
            when (pick?.id) {
                null, "back" -> { c.speaker.speak(c.text(R.string.going_back)); onBack(); return@LaunchedEffect }
                "add" -> {
                    val found = c.pickAllergens(exclude = current)
                    if (found.isNotEmpty()) {
                        c.settingsRepo.setAllergens(current + found)
                        c.haptics.success()
                        c.speaker.speak(c.text(R.string.allergen_added, names(found)))
                    }
                }
                else -> {
                    val id = pick!!.id
                    if (c.askYesNo(c.text(R.string.remove_allergen_q, c.text(allergenLabel(id))))) {
                        c.settingsRepo.setAllergens(current - id)
                        c.haptics.tick()
                        c.speaker.speak(c.text(R.string.allergen_removed, c.text(allergenLabel(id))))
                    }
                }
            }
            intro = spokenList(c.settingsRepo.settings.first().allergens)
        }
    }

    ListScreen(onBack, stringResource(R.string.allergens_title), stringResource(R.string.allergens_body)) {
        PillButton(stringResource(R.string.add_by_voice), {
            scope.launch {
                val current = c.settingsRepo.settings.first().allergens
                val found = c.pickAllergens(exclude = current)
                if (found.isNotEmpty()) {
                    c.settingsRepo.setAllergens(current + found)
                    note = c.text(R.string.allergen_added, names(found))
                }
                round++
            }
        })
        Allergens.all.forEach { a ->
            val selected = a.id in chosen
            val name = stringResource(allergenLabel(a.id))
            OptionRow(name, {
                // Change it, then let the voice loop say what changed (so the microphone never hears Akshi itself).
                scope.launch {
                    if (selected) {
                        c.settingsRepo.setAllergens(chosen - a.id)
                        note = c.text(R.string.allergen_removed, name)
                    } else {
                        c.settingsRepo.setAllergens(chosen + a.id)
                        c.haptics.tick()
                        note = c.text(R.string.allergen_added, name)
                    }
                    round++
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
