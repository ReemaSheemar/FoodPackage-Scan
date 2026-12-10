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
import com.akshi.app.domain.BackInfo
import com.akshi.app.domain.FrontInfo
import com.akshi.app.domain.PackageText
import com.akshi.app.domain.ProductReport
import com.akshi.app.domain.Side
import com.akshi.app.speech.VoiceCommands
import com.akshi.app.speech.VoiceCommands.Command
import com.akshi.app.ui.converse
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

/**
 * The scan flow Reem asked for (Dec 10):
 * 1. Point the camera at a package. Akshi reads the printed text, works out whether it is the
 *    front or the back, and reads it: front = product name and company; back = allergens,
 *    ingredients, maker and best-before date.
 * 2. It then asks "Do you want to scan the back side also?" (or the front, if the back came first).
 *    Yes: it tells the user to turn the product over and reads that side too.
 * 3. Then "Add to favourites?", then it is ready for the next package.
 * A barcode, if one happens to be visible, is only used to improve the name and ingredients.
 */
class ScannerViewModel(private val c: AppContainer) : ViewModel(), ScanListener {
    val analyzer = ScanAnalyzer(this)

    private val _ui = MutableStateFlow(ScannerUi())
    val ui: StateFlow<ScannerUi> = _ui

    private val _openMenu = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openMenu: SharedFlow<Unit> = _openMenu

    private enum class Expect { ANY, BACK, FRONT }

    private class Session {
        var front: FrontInfo? = null
        var back: BackInfo? = null
        var backText: String = ""
        var barcode: String? = null
        var known: Product? = null
    }

    private val busy = AtomicBoolean(false)
    private var flowJob: Job? = null
    private var session = Session()
    private var expect = Expect.ANY
    private var expectSince = 0L
    private var lastTurnHintAt = 0L
    private var backTries = 0

    private var lastSpoken = ""
    private var lastDetails = ""
    private var hintGiven = false

    private var lastText = ""
    private var stableFrames = 0
    private var lastReadText = ""   // the package just read; a new one must look different
    private var lastFraming = Framing.NOTHING
    private var framingSince = 0L
    private var lastGuidanceAt = 0L
    private var nothingSince = 0L
    private var lookingUp: String? = null

    private fun t(id: Int, vararg args: Any) = c.text(id, *args)

    fun onShown() {
        analyzer.mode.set(ScanMode.PACKAGE)
        busy.set(false)
        resetSession()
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

    // ---- camera frames (camera thread) ----

    override fun onPackageFrame(frame: PackageFrame) {
        if (busy.get()) return
        val now = SystemClock.elapsedRealtime()

        frame.barcode?.let { code -> if (session.barcode == null) lookUp(code) }

        val readable = PackageText.letters(frame.text) >= 8
        stableFrames = if (readable && similar(frame.text, lastText)) stableFrames + 1 else 0
        lastText = frame.text

        // After a package is read, wait until the camera sees something different.
        if (expect == Expect.ANY && lastReadText.isNotEmpty()) {
            if (!readable || !similar(frame.text, lastReadText)) lastReadText = "" else return
        }

        val badlyFramed = frame.framing == Framing.PARTIAL || frame.framing == Framing.FARTHER
        if (!readable || (badlyFramed && now - framingSince < 4000)) {
            guide(frame.framing, now)
            return
        }
        if (stableFrames < 1) {
            _ui.value = _ui.value.copy(cue = Cue.READING)
            return
        }

        val side = PackageText.classify(frame.text)
        when (expect) {
            Expect.ANY -> start { if (side == Side.BACK) readBack(frame) else readFront(frame) }
            Expect.BACK -> if (side == Side.BACK) start { readBack(frame) } else turnHint(now, R.string.still_front)
            Expect.FRONT -> if (side == Side.FRONT) start { readFront(frame) } else turnHint(now, R.string.still_back)
        }
        if (expect != Expect.ANY && now - expectSince > 40000) start { otherSideTimedOut() }
    }

    private fun start(block: suspend () -> Unit) {
        if (!busy.compareAndSet(false, true)) return
        analyzer.mode.set(ScanMode.PAUSED)
        flowJob = viewModelScope.launch { block() }
    }

    private fun turnHint(now: Long, id: Int) {
        if (now - lastTurnHintAt > 7000 && !c.speaker.speaking.value) {
            lastTurnHintAt = now
            c.speaker.say(t(id))
        }
    }

    private fun lookUp(code: String) {
        if (lookingUp == code) return
        lookingUp = code
        session.barcode = code
        c.haptics.tick()
        viewModelScope.launch {
            val r = c.products.lookup(code)
            if (r is ProductRepository.Lookup.Found) session.known = r.product
        }
    }

    private fun guide(framing: Framing, now: Long) {
        if (framing != lastFraming) {
            lastFraming = framing
            framingSince = now
            if (framing == Framing.OK) c.haptics.tick()
        }
        if (framing == Framing.NOTHING) { if (nothingSince == 0L) nothingSince = now } else nothingSince = 0L
        _ui.value = _ui.value.copy(
            framing = framing,
            cue = when {
                expect != Expect.ANY -> Cue.LABEL_CAPTURE
                framing == Framing.OK || framing == Framing.NOTHING -> Cue.SEARCHING
                else -> Cue.GUIDING
            },
        )
        if (c.speaker.speaking.value) return
        val stableFor = now - framingSince
        val sinceLast = now - lastGuidanceAt
        val message = when (framing) {
            Framing.NOTHING -> if (now - nothingSince > 5000 && sinceLast > 9000) t(R.string.guide_nothing) else null
            Framing.OK -> if (stableFor > 5000 && sinceLast > 8000) t(R.string.guide_text_closer) else null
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

    // ---- reading each side ----

    private suspend fun readFront(frame: PackageFrame) {
        c.haptics.captured()
        _ui.value = _ui.value.copy(cue = Cue.READING)
        val front = PackageText.front(frame.lines, frame.text)
        session.front = front
        lastReadText = frame.text
        val known = session.known
        val sentence = buildString {
            // Reem: read the company and the description too ("Biscoff, by Lotus. The original caramelised biscuit.").
            val brand = known?.brand?.takeIf { it.isNotBlank() } ?: front.brand
            val name = known?.name?.takeIf { it.isNotBlank() } ?: front.name
            if (brand != null && !name.contains(brand, ignoreCase = true)) {
                append(t(R.string.product_by, name, brand))
            } else {
                append(t(R.string.product_name, name))
            }
            front.description.forEach { append(' ').append(t(R.string.product_also, it)) }
            val qty = known?.quantity?.takeIf { it.isNotBlank() } ?: front.quantity
            if (qty != null) append(' ').append(t(R.string.product_quantity, qty))
            // Allergen words printed on the front ("with peanuts") still count.
            val user = c.settings.value?.allergens ?: emptySet()
            val onFront = Allergens.scanText(frame.text).contains intersect user
            if (onFront.isNotEmpty()) {
                c.haptics.allergen()
                _ui.value = _ui.value.copy(cue = Cue.ALLERGEN)
                append(' ').append(t(R.string.alert_contains, names(onFront)))
            }
            if (known != null && known.ingredients.isNotBlank() && session.back == null) {
                append(' ').append(allergenSentence(ProductReport.evaluate(known, user)))
            }
        }
        lastDetails = buildString {
            append(sentence)
            if (front.prominent.size > 1) append(' ').append(t(R.string.package_says, front.prominent.joinToString(", ")))
        }
        speakResult(sentence)
        if (!offerRepeat()) return
        if (session.back == null) askOtherSide(Expect.BACK) else finish()
    }

    private suspend fun readBack(frame: PackageFrame) {
        val back = PackageText.back(frame.text)
        if (back.ingredients == null && backTries < 2) {
            // It is the back, but the ingredients are not readable yet: keep the user holding it.
            backTries++
            c.speaker.speak(t(R.string.back_no_ingredients))
            if (expect == Expect.ANY) { expect = Expect.BACK; expectSince = SystemClock.elapsedRealtime() }
            continueScanning()
            return
        }
        c.haptics.captured()
        session.back = back
        session.backText = frame.text
        lastReadText = frame.text
        val product = currentProduct()
        val report = ProductReport.evaluate(product, c.settings.value?.allergens ?: emptySet(), fromLabelReading = session.known?.ingredients.isNullOrBlank())
        _ui.value = _ui.value.copy(cue = cueFor(report.status))
        when (report.status) {
            AllergenStatus.CONTAINS -> c.haptics.allergen()
            AllergenStatus.MAY_CONTAIN -> c.haptics.caution()
            AllergenStatus.UNKNOWN -> c.haptics.problem()
            else -> c.haptics.success()
        }
        val sentence = buildString {
            append(allergenSentence(report))
            back.company?.let { append(' ').append(t(R.string.made_by, it)) }
            back.bestBefore?.let { append(' ').append(t(R.string.best_before, it)) }
            if (c.settings.value?.verbosity == Verbosity.DETAILED && product.ingredients.isNotBlank()) {
                append(' ').append(t(R.string.ingredients_say, product.ingredients))
            }
        }
        lastDetails = buildString {
            append(sentence)
            if (product.ingredients.isNotBlank()) append(' ').append(t(R.string.ingredients_say, product.ingredients))
        }
        speakResult(sentence)
        if (!offerRepeat()) return
        if (session.front == null && session.known == null) askOtherSide(Expect.FRONT) else finish()
    }

    private suspend fun askOtherSide(side: Expect) {
        _ui.value = _ui.value.copy(cue = Cue.ASK_BACK_LABEL)
        val question = t(if (side == Expect.BACK) R.string.ask_back_side else R.string.ask_front_side)
        val yes = askYesNo(question) ?: return
        if (yes) {
            expect = side
            expectSince = SystemClock.elapsedRealtime()
            lastTurnHintAt = expectSince
            backTries = 0
            _ui.value = _ui.value.copy(cue = Cue.LABEL_CAPTURE)
            c.speaker.speak(t(if (side == Expect.BACK) R.string.turn_to_back else R.string.turn_to_front))
            continueScanning()
        } else {
            finish()
        }
    }

    private suspend fun otherSideTimedOut() {
        c.haptics.problem()
        speakResult(t(R.string.other_side_timeout))
        finish()
    }

    private suspend fun finish() {
        val product = currentProduct()
        if (product.name.isNotBlank()) {
            c.products.saveFromLabel(product)
            askFavourite(product)
        }
        resumeScanning()
    }

    /** What we know so far, as a product that can be saved and checked for allergens. */
    private fun currentProduct(): Product {
        val known = session.known
        val front = session.front
        val back = session.back
        val ingredients = back?.ingredients ?: known?.ingredients ?: ""
        val findings = if (back?.ingredients != null) Allergens.scanText(back.ingredients) else null
        val name = known?.name ?: front?.name ?: ""
        val key = session.barcode ?: known?.barcode ?: ("pack:" + name.lowercase().replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), "-"))
        return Product(
            barcode = key,
            name = name,
            brand = known?.brand?.takeIf { it.isNotBlank() } ?: front?.brand ?: back?.company ?: "",
            quantity = known?.quantity?.takeIf { it.isNotBlank() } ?: front?.quantity ?: back?.quantity ?: "",
            ingredients = ingredients,
            allergens = ((known?.allergenIds ?: emptySet()) + (findings?.contains ?: emptySet())).joinToString(","),
            traces = ((known?.traceIds ?: emptySet()) + (findings?.mayContain ?: emptySet())).joinToString(","),
            energyKcal100g = known?.energyKcal100g,
            sugar100g = known?.sugar100g,
            fat100g = known?.fat100g,
            salt100g = known?.salt100g,
            vegetarian = known?.vegetarian ?: "",
            source = if (known != null) known.source else "label",
        )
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

    /** Reem: after reading, ask "Do you want to hear it again?" and repeat until the user says no. */
    private suspend fun offerRepeat(): Boolean {
        while (true) {
            val again = askYesNo(t(R.string.ask_hear_again)) ?: return false
            if (!again) return true
            c.speaker.speak(lastSpoken)
        }
    }

    /**
     * true = yes, false = no, null = the user asked for the menu (already opened).
     * It never answers by itself: silence or unclear speech makes Akshi ask again.
     */
    private suspend fun askYesNo(question: String): Boolean? {
        val yesWord = t(R.string.yes)
        val noWord = t(R.string.no)
        val answer: Int = c.converse(question, t(R.string.hint_yes_no), listOf(yesWord, noWord)) { heard ->
            when {
                heard == yesWord -> 1
                heard == noWord -> 0
                VoiceCommands.has(heard, Command.MENU) -> 2
                else -> VoiceCommands.yesNo(heard)?.let { if (it) 1 else 0 }
            }
        }
        return when (answer) {
            1 -> true
            0 -> false
            else -> { openMenu(); null }
        }
    }

    private fun continueScanning() {
        stableFrames = 0
        lastText = ""
        busy.set(false)
        analyzer.mode.set(ScanMode.PACKAGE)
    }

    private fun resetSession() {
        session = Session()
        expect = Expect.ANY
        backTries = 0
        lookingUp = null
        stableFrames = 0
        lastText = ""
    }

    private suspend fun resumeScanning() {
        delay(300)
        resetSession()
        _ui.value = _ui.value.copy(cue = Cue.SEARCHING, framing = Framing.NOTHING)
        c.speaker.speak(t(R.string.ready_next))
        lastGuidanceAt = SystemClock.elapsedRealtime()
        continueScanning()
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
        return when (r.status) {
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
    }

    private fun names(ids: Set<String>): String {
        val list = ids.map { t(allergenLabel(it)) }
        return when (list.size) {
            0 -> ""
            1 -> list[0]
            else -> list.dropLast(1).joinToString(", ") + " " + t(R.string.and) + " " + list.last()
        }
    }

    private fun similar(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        val wa = a.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.length > 2 }.toSet()
        val wb = b.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.length > 2 }.toSet()
        if (wa.isEmpty() || wb.isEmpty()) return a.trim() == b.trim()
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
