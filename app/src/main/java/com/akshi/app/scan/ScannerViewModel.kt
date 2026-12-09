package com.akshi.app.scan

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.akshi.app.AppContainer
import com.akshi.app.R
import com.akshi.app.data.Favourite
import com.akshi.app.data.Product
import com.akshi.app.data.ProductRepository
import com.akshi.app.data.Verbosity
import com.akshi.app.domain.AllergenReport
import com.akshi.app.domain.AllergenStatus
import com.akshi.app.domain.Allergens
import com.akshi.app.domain.ProductReport
import com.akshi.app.speech.VoiceCommands
import com.akshi.app.speech.VoiceCommands.Command
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** The visual cue on the voice-only scanner (no text, no buttons): corner colour, chevrons, edge glow. */
enum class Cue { SEARCHING, GUIDING, READING, ALLERGEN, MAY_CONTAIN, NO_ALLERGEN, UNCLEAR, NOT_IDENTIFIED, ASK_BACK_LABEL, LABEL_CAPTURE, ASK_FAVOURITE, SAVED }

data class ScannerUi(
    val cue: Cue = Cue.SEARCHING,
    val framing: Framing = Framing.NOTHING,
    val torch: Boolean = false,
)

class ScannerViewModel(private val c: AppContainer) : ViewModel(), ScanListener {
    val analyzer = ScanAnalyzer(this)

    private val _ui = MutableStateFlow(ScannerUi())
    val ui: StateFlow<ScannerUi> = _ui

    private val _openMenu = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openMenu: SharedFlow<Unit> = _openMenu

    private val busy = AtomicBoolean(false)
    private var flowJob: Job? = null
    private var lastSpoken = ""
    private var lastDetails = ""
    private var hintGiven = false

    private var lastBarcode: String? = null
    private var lastBarcodeAt = 0L
    private var lastFraming = Framing.NOTHING
    private var framingSince = 0L
    private var lastGuidanceAt = 0L
    private var nothingSince = 0L

    // Label reading
    private var labelStartedAt = 0L
    private var labelFor: Product? = null
    private var labelBarcode: String? = null
    private var lastLabelText = ""
    private var labelReported = false
    private var lastLabelHintAt = 0L

    private val settings get() = c.settings.value
    private fun t(id: Int, vararg args: Any) = c.text(id, *args)

    fun onShown() {
        analyzer.mode.set(ScanMode.BARCODE)
        busy.set(false)
        _ui.value = _ui.value.copy(cue = Cue.SEARCHING)
        lastGuidanceAt = SystemClock.elapsedRealtime()
        say(t(R.string.scanner_intro))
    }

    fun onHidden() {
        flowJob?.cancel()
        analyzer.mode.set(ScanMode.PAUSED)
        c.listener.cancel()
        c.speaker.stop()
        busy.set(false)
    }

    // ---- gestures ----

    fun repeat() {
        if (lastSpoken.isNotBlank()) say(lastSpoken) else say(t(R.string.scanner_intro))
    }

    fun details() {
        if (lastDetails.isNotBlank()) say(lastDetails) else say(t(R.string.no_details_yet))
    }

    fun openMenu() {
        c.speaker.stop()
        c.listener.cancel()
        _openMenu.tryEmit(Unit)
    }

    // ---- ScanListener (camera thread) ----

    override fun onBarcode(value: String) {
        val now = SystemClock.elapsedRealtime()
        if (value == lastBarcode && now - lastBarcodeAt < 8000) return
        if (!busy.compareAndSet(false, true)) return
        analyzer.mode.set(ScanMode.PAUSED)
        lastBarcode = value
        lastBarcodeAt = now
        flowJob = viewModelScope.launch {
            try {
                handleBarcode(value)
            } finally {
                lastBarcodeAt = SystemClock.elapsedRealtime()
            }
        }
    }

    override fun onFraming(framing: Framing) {
        if (busy.get()) return
        val now = SystemClock.elapsedRealtime()
        if (framing != lastFraming) {
            lastFraming = framing
            framingSince = now
            if (framing == Framing.OK) c.haptics.tick()
        }
        if (framing == Framing.NOTHING) { if (nothingSince == 0L) nothingSince = now } else nothingSince = 0L
        _ui.value = _ui.value.copy(
            framing = framing,
            cue = if (framing == Framing.OK || framing == Framing.NOTHING) Cue.SEARCHING else Cue.GUIDING,
        )
        if (c.speaker.speaking.value) return
        val stableFor = now - framingSince
        val sinceLast = now - lastGuidanceAt
        val message = when (framing) {
            Framing.NOTHING -> if (now - nothingSince > 5000 && sinceLast > 9000) t(R.string.guide_nothing) else null
            Framing.OK -> if (stableFor > 4000 && sinceLast > 7000) t(R.string.guide_turn) else null
            else -> if (stableFor > 700 && sinceLast > 3000) guidanceText(framing) else null
        }
        if (message != null) {
            lastGuidanceAt = now
            viewModelScope.launch { c.speaker.speak(message) }
        }
    }

    private fun guidanceText(f: Framing): String = when (f) {
        Framing.MOVE_LEFT -> t(R.string.guide_left)
        Framing.MOVE_RIGHT -> t(R.string.guide_right)
        Framing.MOVE_UP -> t(R.string.guide_up)
        Framing.MOVE_DOWN -> t(R.string.guide_down)
        Framing.CLOSER -> t(R.string.guide_closer)
        Framing.FARTHER -> t(R.string.guide_farther)
        Framing.PARTIAL -> t(R.string.guide_partial)
        Framing.OK -> t(R.string.guide_ok)
        Framing.NOTHING -> t(R.string.guide_nothing)
    }

    override fun onBrightness(dark: Boolean) {
        if (dark && !_ui.value.torch) {
            _ui.value = _ui.value.copy(torch = true)
            viewModelScope.launch { c.speaker.speak(t(R.string.turning_on_light), interrupt = false) }
        }
    }

    override fun onLabelText(text: String, lineCount: Int) {
        if (analyzer.mode.get() != ScanMode.LABEL) return
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - labelStartedAt
        val ingredients = Allergens.extractIngredients(text)
        val steady = lineCount >= 4 && similar(text, lastLabelText)
        lastLabelText = text
        when {
            ingredients != null && steady -> finishLabel(text, ingredients)
            elapsed > 30000 -> giveUpLabel()
            lineCount >= 4 && steady && elapsed > 7000 && !labelReported -> {
                labelReported = true
                // Text but no ingredient heading: say what the front says, then ask for the back.
                if (!busy.compareAndSet(false, true)) return
                analyzer.mode.set(ScanMode.PAUSED)
                flowJob = viewModelScope.launch {
                    val summary = summarise(text)
                    rememberUnknownFromLabel(summary)
                    speakResult(t(R.string.label_says, summary) + " " + t(R.string.label_no_ingredients))
                    busy.set(false)
                    analyzer.mode.set(ScanMode.LABEL)
                }
            }
            !c.speaker.speaking.value && now - lastLabelHintAt > 6000 -> {
                lastLabelHintAt = now
                c.speaker.say(if (lineCount == 0) t(R.string.label_none) else t(R.string.label_keep))
            }
        }
    }

    // ---- flows ----

    private suspend fun handleBarcode(code: String) {
        c.haptics.captured()
        _ui.value = _ui.value.copy(cue = Cue.READING)
        c.speaker.speak(t(R.string.barcode_found))
        when (val r = c.products.lookup(code)) {
            is ProductRepository.Lookup.Found -> presentProduct(r.product, fromLabel = false)
            ProductRepository.Lookup.OfflineNotFound -> {
                _ui.value = _ui.value.copy(cue = Cue.NOT_IDENTIFIED)
                c.haptics.problem()
                speakResult(t(R.string.not_identified_offline))
                startLabelMode(null, code)
            }
            ProductRepository.Lookup.NotFound -> {
                _ui.value = _ui.value.copy(cue = Cue.NOT_IDENTIFIED)
                c.haptics.problem()
                speakResult(t(R.string.not_identified))
                startLabelMode(null, code)
            }
        }
    }

    private suspend fun presentProduct(product: Product, fromLabel: Boolean) {
        val s = settings
        val report = ProductReport.evaluate(product, s?.allergens ?: emptySet(), fromLabel)
        _ui.value = _ui.value.copy(cue = cueFor(report.status))
        when (report.status) {
            AllergenStatus.CONTAINS -> c.haptics.allergen()
            AllergenStatus.MAY_CONTAIN -> c.haptics.caution()
            AllergenStatus.UNKNOWN -> c.haptics.problem()
            else -> c.haptics.success()
        }
        val main = buildString {
            if (report.status == AllergenStatus.CONTAINS || report.status == AllergenStatus.MAY_CONTAIN) {
                // Danger first, then the name.
                append(allergenSentence(report)).append(' ')
                append(nameSentence(product))
            } else {
                append(nameSentence(product)).append(' ')
                append(allergenSentence(report))
            }
            if (s?.verbosity == Verbosity.DETAILED) append(' ').append(extraSentence(product))
            if (!hintGiven) { hintGiven = true; append(' ').append(t(R.string.details_hint)) }
        }
        lastDetails = buildString {
            append(nameSentence(product)).append(' ')
            append(extraSentence(product)).append(' ')
            if (product.ingredients.isNotBlank()) append(t(R.string.ingredients_say, product.ingredients))
        }
        speakResult(main)

        if (product.ingredients.isBlank() && !fromLabel) {
            _ui.value = _ui.value.copy(cue = Cue.ASK_BACK_LABEL)
            val yes = askYesNo(t(R.string.ask_back_label)) ?: return
            if (yes) {
                startLabelMode(product, product.barcode)
                return
            }
        }
        askFavourite(product)
        resumeScanning()
    }

    private suspend fun askFavourite(product: Product) {
        if (c.favourites.isFavourite(product.barcode)) return
        _ui.value = _ui.value.copy(cue = Cue.ASK_FAVOURITE)
        val yes = askYesNo(t(R.string.ask_favourite)) ?: return
        if (yes) {
            c.favourites.add(Favourite(product.barcode, product.name, product.brand))
            _ui.value = _ui.value.copy(cue = Cue.SAVED)
            c.haptics.success()
            c.speaker.speak(t(R.string.added_favourite))
        } else {
            c.speaker.speak(t(R.string.not_saved))
        }
    }

    /** true = yes, false = no, null = the user asked for the menu (already opened). */
    private suspend fun askYesNo(question: String): Boolean? {
        val yesWord = t(R.string.yes)
        val noWord = t(R.string.no)
        repeat(2) { attempt ->
            c.speaker.speak(if (attempt == 0) question else t(R.string.didnt_catch))
            val heard = c.listener.listen(c.currentLanguage().locale, t(R.string.hint_yes_no), listOf(yesWord, noWord))
            val cmd = when (heard) {
                yesWord -> Command.YES
                noWord -> Command.NO
                else -> VoiceCommands.parse(heard, listOf(Command.YES, Command.NO, Command.MENU, Command.REPEAT))
            }
            when (cmd) {
                Command.YES -> { c.haptics.tick(); return true }
                Command.NO -> return false
                Command.MENU -> { openMenu(); return null }
                Command.REPEAT -> { repeat(); c.speaker.awaitSilence() }
                else -> {}
            }
        }
        return false
    }

    private suspend fun startLabelMode(product: Product?, barcode: String) {
        labelFor = product
        labelBarcode = barcode
        labelStartedAt = SystemClock.elapsedRealtime()
        lastLabelHintAt = labelStartedAt
        labelReported = false
        lastLabelText = ""
        _ui.value = _ui.value.copy(cue = Cue.LABEL_CAPTURE)
        c.speaker.speak(t(R.string.label_start))
        busy.set(false)
        analyzer.mode.set(ScanMode.LABEL)
        // The label flow keeps busy off so text frames are handled; barcodes are ignored in LABEL mode.
    }

    private fun finishLabel(text: String, ingredients: String) {
        if (!busy.compareAndSet(false, true)) return
        analyzer.mode.set(ScanMode.PAUSED)
        flowJob = viewModelScope.launch {
            c.haptics.captured()
            val findings = Allergens.scanText(ingredients)
            val base = labelFor
            val product = (base ?: Product(
                barcode = labelBarcode ?: "label-${System.currentTimeMillis()}",
                name = summarise(text, words = 6),
                source = "label",
            )).copy(
                ingredients = ingredients,
                allergens = ((base?.allergenIds ?: emptySet()) + findings.contains).joinToString(","),
                traces = ((base?.traceIds ?: emptySet()) + findings.mayContain).joinToString(","),
                updatedAt = System.currentTimeMillis(),
            )
            // Remember it, so next time this barcode is known offline.
            if (labelBarcode != null) c.products.saveFromLabel(product)
            c.speaker.speak(t(R.string.label_ingredients_found))
            presentProduct(product, fromLabel = true)
        }
    }

    private fun giveUpLabel() {
        if (!busy.compareAndSet(false, true)) return
        analyzer.mode.set(ScanMode.PAUSED)
        flowJob = viewModelScope.launch {
            _ui.value = _ui.value.copy(cue = Cue.UNCLEAR)
            c.haptics.problem()
            speakResult(t(R.string.label_failed))
            resumeScanning()
        }
    }

    private suspend fun rememberUnknownFromLabel(summary: String) {
        val code = labelBarcode ?: return
        if (labelFor == null) {
            val p = Product(barcode = code, name = summary, source = "label")
            labelFor = p
            c.products.saveFromLabel(p)
        }
    }

    private suspend fun resumeScanning() {
        delay(400)
        _ui.value = _ui.value.copy(cue = Cue.SEARCHING, framing = Framing.NOTHING)
        c.speaker.speak(t(R.string.ready_next))
        lastGuidanceAt = SystemClock.elapsedRealtime()
        busy.set(false)
        analyzer.mode.set(ScanMode.BARCODE)
    }

    private suspend fun speakResult(text: String) {
        lastSpoken = text
        c.speaker.speak(text)
    }

    private fun say(text: String) {
        viewModelScope.launch { c.speaker.speak(text) }
    }

    // ---- sentences ----

    private fun nameSentence(p: Product): String {
        val name = if (p.brand.isNotBlank() && !p.name.contains(p.brand, ignoreCase = true)) {
            t(R.string.product_by, p.name, p.brand)
        } else {
            t(R.string.product_name, p.name)
        }
        return if (p.quantity.isNotBlank()) name + " " + t(R.string.product_quantity, p.quantity) else name
    }

    private fun allergenSentence(r: AllergenReport): String {
        val matched = names(r.matched)
        val core = when (r.status) {
            AllergenStatus.CONTAINS -> t(R.string.alert_contains, matched)
            AllergenStatus.MAY_CONTAIN -> t(R.string.alert_may, matched)
            AllergenStatus.UNKNOWN -> t(R.string.alert_unknown)
            AllergenStatus.NONE_FOUND -> if (r.fromLabelReading) t(R.string.alert_none_label) else t(R.string.alert_none)
            AllergenStatus.NO_PROFILE -> buildString {
                if (r.contains.isNotEmpty()) append(t(R.string.contains_general, names(r.contains)))
                else append(t(R.string.contains_nothing_known))
                if (r.mayContain.isNotEmpty()) append(' ').append(t(R.string.may_general, names(r.mayContain)))
            }
        }
        return core
    }

    private fun extraSentence(p: Product): String = buildString {
        when (p.vegetarian) {
            "veg" -> append(t(R.string.vegetarian)).append(' ')
            "nonveg" -> append(t(R.string.non_vegetarian)).append(' ')
        }
        if (p.energyKcal100g != null) {
            append(t(R.string.nutrition, fmt(p.energyKcal100g), fmt(p.sugar100g ?: 0.0), fmt(p.fat100g ?: 0.0), fmt(p.salt100g ?: 0.0)))
        }
    }.trim()

    private fun names(ids: Set<String>): String {
        val list = ids.map { allergenName(it) }
        return when (list.size) {
            0 -> ""
            1 -> list[0]
            else -> list.dropLast(1).joinToString(", ") + " " + t(R.string.and) + " " + list.last()
        }
    }

    fun allergenName(id: String): String = t(allergenLabel(id))

    private fun fmt(d: Double): String =
        if (d == Math.floor(d)) d.toLong().toString() else String.format(java.util.Locale.ROOT, "%.1f", d)

    private fun summarise(text: String, words: Int = 20): String =
        text.lines().map { it.trim() }.filter { it.count(Char::isLetter) >= 3 }
            .joinToString(" ").split(Regex("\\s+")).take(words).joinToString(" ")

    private fun similar(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        val wa = a.lowercase().split(Regex("\\W+")).filter { it.length > 2 }.toSet()
        val wb = b.lowercase().split(Regex("\\W+")).filter { it.length > 2 }.toSet()
        if (wa.isEmpty() || wb.isEmpty()) return false
        val common = (wa intersect wb).size
        return common >= 0.5 * minOf(wa.size, wb.size)
    }

    private fun cueFor(s: AllergenStatus): Cue = when (s) {
        AllergenStatus.CONTAINS -> Cue.ALLERGEN
        AllergenStatus.MAY_CONTAIN -> Cue.MAY_CONTAIN
        AllergenStatus.NONE_FOUND, AllergenStatus.NO_PROFILE -> Cue.NO_ALLERGEN
        AllergenStatus.UNKNOWN -> Cue.UNCLEAR
    }

    override fun onCleared() {
        analyzer.close()
        super.onCleared()
    }
}

fun allergenLabel(id: String): Int = when (id) {
    "peanut" -> R.string.allergen_peanut
    "tree_nuts" -> R.string.allergen_tree_nuts
    "milk" -> R.string.allergen_milk
    "egg" -> R.string.allergen_egg
    "gluten" -> R.string.allergen_gluten
    "soy" -> R.string.allergen_soy
    "sesame" -> R.string.allergen_sesame
    "fish" -> R.string.allergen_fish
    "crustaceans" -> R.string.allergen_crustaceans
    "molluscs" -> R.string.allergen_molluscs
    "mustard" -> R.string.allergen_mustard
    "celery" -> R.string.allergen_celery
    "sulphites" -> R.string.allergen_sulphites
    "lupin" -> R.string.allergen_lupin
    else -> R.string.allergen_unknown
}
