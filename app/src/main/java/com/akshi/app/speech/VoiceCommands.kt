package com.akshi.app.speech

import java.text.Normalizer
import java.util.Locale

/** Understands short spoken answers in English, Hindi and Punjabi (including Roman-script Hinglish). */
object VoiceCommands {
    enum class Command {
        YES, NO, CONTINUE, MENU, FAVOURITES, ALLERGENS, PROFILE, SETTINGS, BACK, REPEAT, HELP, SCAN, ADD, REMOVE, DONE
    }

    private val words: Map<Command, List<String>> = mapOf(
        Command.YES to listOf("yes", "yeah", "yep", "yup", "sure", "ok", "okay", "of course", "haan", "han", "ha", "haanji",
            "hanji", "ji", "jee", "theek hai", "thik hai", "bilkul", "haan ji",
            "हाँ", "हां", "हा", "जी", "हाँ जी", "हांजी", "ठीक", "ठीक है", "बिल्कुल", "यस", "ओके", "ओक",
            "ਹਾਂ", "ਹਾਂਜੀ", "ਹਾਂ ਜੀ", "ਜੀ", "ਠੀਕ", "ਠੀਕ ਹੈ", "ਬਿਲਕੁਲ", "ਯੈੱਸ", "ਯੈਸ", "ਓਕੇ"),
        Command.NO to listOf("no", "nope", "not now", "nahi", "nahin", "nai", "na", "nah", "naa", "skip", "no thanks",
            "नहीं", "नही", "ना", "नो", "मत", "ਨਹੀਂ", "ਨਹੀ", "ਨਾ", "ਨੋ", "ਨਾਂ"),
        Command.CONTINUE to listOf("continue", "next", "go on", "go ahead", "proceed", "move on", "aage", "aagey", "age badho",
            "chalo", "jari", "jaari", "jari rakho",
            "आगे", "आगे बढ़ो", "आगे बढ़ें", "जारी", "जारी रखो", "चलो", "कंटिन्यू", "कॉन्टिन्यू", "नेक्स्ट",
            "ਅੱਗੇ", "ਅਗੇ", "ਅੱਗੇ ਵਧੋ", "ਜਾਰੀ", "ਚੱਲੋ", "ਚਲੋ", "ਕੰਟੀਨਿਊ", "ਨੈਕਸਟ"),
        Command.MENU to listOf("menu", "options", "मेनू", "मेन्यू", "ਮੀਨੂ", "ਮੇਨੂ"),
        Command.FAVOURITES to listOf("favourite", "favourites", "favorite", "favorites", "pasand", "pasandida",
            "पसंद", "पसंदीदा", "फेवरेट", "फ़ेवरेट", "ਪਸੰਦ", "ਪਸੰਦੀਦਾ", "ਫੇਵਰੇਟ"),
        Command.ALLERGENS to listOf("allergen", "allergens", "allergy", "allergies", "एलर्जी", "ऐलर्जी", "ਐਲਰਜੀ"),
        Command.PROFILE to listOf("profile", "account", "प्रोफ़ाइल", "प्रोफाइल", "खाता", "ਪ੍ਰੋਫਾਈਲ", "ਪ੍ਰੋਫ਼ਾਈਲ", "ਖਾਤਾ"),
        Command.SETTINGS to listOf("settings", "setting", "सेटिंग", "सेटिंग्स", "ਸੈਟਿੰਗ", "ਸੈਟਿੰਗਾਂ", "ਸੈਟਿੰਗਜ਼"),
        Command.BACK to listOf("back", "go back", "close", "exit", "wapas", "vapas", "wapis", "वापस", "पीछे", "बंद करो",
            "ਵਾਪਸ", "ਪਿੱਛੇ", "ਬੰਦ ਕਰੋ"),
        Command.REPEAT to listOf("repeat", "again", "say again", "once more", "dobara", "phir se", "fir se",
            "दोबारा", "फिर से", "फिर", "ਦੁਬਾਰਾ", "ਫੇਰ", "ਫਿਰ ਤੋਂ"),
        Command.HELP to listOf("help", "madad", "मदद", "ਮਦਦ"),
        Command.SCAN to listOf("scan", "scanner", "camera", "स्कैन", "स्कैनर", "ਸਕੈਨ", "ਸਕੈਨਰ"),
        Command.ADD to listOf("add", "jodo", "जोड़ो", "जोड़ें", "जोड़", "जोड़ो", "ਜੋੜੋ", "ਜੋੜ"),
        Command.REMOVE to listOf("remove", "delete", "hatao", "hata do", "हटाओ", "हटाएं", "हटा", "हटा दो", "ਹਟਾਓ", "ਹਟਾ", "ਹਟਾ ਦਿਓ"),
        Command.DONE to listOf("done", "finish", "that's all", "that is all", "bas", "ho gaya", "बस", "हो गया", "ਬੱਸ", "ਬਸ", "ਹੋ ਗਿਆ"),
    )

    fun wordsFor(c: Command): List<String> = words[c].orEmpty()

    /** Lower case, one space between words, punctuation removed, padded with spaces for whole-word matching. */
    fun normalise(heard: String): String {
        val nfc = Normalizer.normalize(heard.lowercase(Locale.ROOT), Normalizer.Form.NFC)
        return " " + nfc.replace(Regex("[.,!?।॥;:\"“”'‘’()]"), " ").replace(Regex("\\s+"), " ").trim() + " "
    }

    /** True when [word] (one word or a short phrase) is said as whole words in [heard]. */
    fun says(heard: String, word: String): Boolean {
        val text = normalise(heard)
        val w = normalise(word).trim()
        return w.isNotEmpty() && text.contains(" $w ")
    }

    fun saysAny(heard: String, list: List<String>): Boolean {
        val text = normalise(heard)
        return list.any { w -> val n = normalise(w).trim(); n.isNotEmpty() && text.contains(" $n ") }
    }

    fun has(heard: String?, c: Command): Boolean = heard != null && saysAny(heard, wordsFor(c))

    /** The first command found in [heard], checking the more specific ones first. */
    fun parse(heard: String?, allowed: Collection<Command> = Command.entries): Command? {
        if (heard.isNullOrBlank()) return null
        val order = listOf(Command.FAVOURITES, Command.ALLERGENS, Command.PROFILE, Command.SETTINGS, Command.MENU,
            Command.REPEAT, Command.HELP, Command.SCAN, Command.ADD, Command.REMOVE, Command.DONE, Command.BACK,
            Command.CONTINUE, Command.NO, Command.YES)
        for (c in order) {
            if (c !in allowed) continue
            if (has(heard, c)) return c
        }
        return null
    }

    /**
     * Yes / no for a question. "Continue" counts as yes. Returns null when it is unclear,
     * including when both a yes word and a no word were heard (for example "haan... nahi").
     */
    fun yesNo(heard: String?): Boolean? {
        if (heard.isNullOrBlank()) return null
        val yes = has(heard, Command.YES) || has(heard, Command.CONTINUE)
        val no = has(heard, Command.NO)
        return when {
            yes && !no -> true
            no && !yes -> false
            else -> null
        }
    }

    private val numberWords: Map<String, Int> = mapOf(
        "one" to 1, "first" to 1, "two" to 2, "second" to 2, "three" to 3, "third" to 3, "four" to 4, "fourth" to 4,
        "five" to 5, "fifth" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        "ek" to 1, "do" to 2, "teen" to 3, "char" to 4, "chaar" to 4, "panch" to 5, "paanch" to 5, "chhe" to 6,
        "saat" to 7, "aath" to 8, "nau" to 9, "das" to 10,
        "एक" to 1, "दो" to 2, "तीन" to 3, "चार" to 4, "पांच" to 5, "पाँच" to 5, "छह" to 6, "छः" to 6, "छे" to 6,
        "सात" to 7, "आठ" to 8, "नौ" to 9, "दस" to 10, "पहला" to 1, "दूसरा" to 2, "तीसरा" to 3,
        "ਇੱਕ" to 1, "ਇਕ" to 1, "ਦੋ" to 2, "ਤਿੰਨ" to 3, "ਚਾਰ" to 4, "ਪੰਜ" to 5, "ਛੇ" to 6, "ਸੱਤ" to 7, "ਅੱਠ" to 8,
        "ਨੌਂ" to 9, "ਨੌ" to 9, "ਦਸ" to 10, "ਪਹਿਲਾ" to 1, "ਦੂਜਾ" to 2, "ਤੀਜਾ" to 3,
    )

    /** A list number said as a digit or a word ("2", "two", "do", "दो", "ਦੋ"). */
    fun number(heard: String?): Int? {
        if (heard.isNullOrBlank()) return null
        digitsOf(heard).takeIf { it.isNotEmpty() && it.length <= 2 }?.toIntOrNull()?.let { return it }
        val text = normalise(heard)
        return numberWords.entries.firstOrNull { (w, _) -> text.contains(" $w ") }?.value
    }

    private val digitWords: Map<String, Char> = mapOf(
        "zero" to '0', "oh" to '0', "one" to '1', "two" to '2', "three" to '3', "four" to '4', "five" to '5',
        "six" to '6', "seven" to '7', "eight" to '8', "nine" to '9',
    )

    /** All digits in [heard], in any script, plus English digit words ("nine eight seven ..."). */
    fun digitsOf(heard: String): String {
        val direct = heard.filter { it.isDigit() }.map { Character.getNumericValue(it).coerceIn(0, 9) }.joinToString("")
        if (direct.length >= 3) return direct
        val spoken = normalise(heard).trim().split(' ').mapNotNull { digitWords[it] }.joinToString("")
        return if (spoken.length > direct.length) spoken else direct
    }
}
