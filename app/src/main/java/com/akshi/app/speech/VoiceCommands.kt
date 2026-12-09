package com.akshi.app.speech

import java.util.Locale

/** Understands short spoken answers in English, Hindi and Punjabi (including Roman-script Hinglish). */
object VoiceCommands {
    enum class Command { YES, NO, MENU, FAVOURITES, ALLERGENS, PROFILE, SETTINGS, BACK, REPEAT, HELP, SCAN, ADD, REMOVE, DONE }

    private val words: Map<Command, List<String>> = mapOf(
        Command.YES to listOf("yes", "yeah", "yep", "sure", "ok", "okay", "haan", "han", "ha", "haanji", "ji", "jee", "theek hai",
            "हाँ", "हां", "हा", "जी", "ठीक", "ਹਾਂ", "ਹਾਂਜੀ", "ਜੀ", "ਠੀਕ"),
        Command.NO to listOf("no", "nope", "not now", "nahi", "nahin", "na", "nah", "naa", "skip",
            "नहीं", "नही", "ना", "ਨਹੀਂ", "ਨਹੀ", "ਨਾ"),
        Command.MENU to listOf("menu", "options", "मेनू", "मेन्यू", "ਮੀਨੂ", "ਮੇਨੂ"),
        Command.FAVOURITES to listOf("favourite", "favourites", "favorite", "favorites", "pasand", "पसंद", "पसंदीदा", "ਪਸੰਦ", "ਪਸੰਦੀਦਾ"),
        Command.ALLERGENS to listOf("allergen", "allergens", "allergy", "allergies", "एलर्जी", "ਐਲਰਜੀ"),
        Command.PROFILE to listOf("profile", "account", "प्रोफ़ाइल", "प्रोफाइल", "खाता", "ਪ੍ਰੋਫਾਈਲ", "ਖਾਤਾ"),
        Command.SETTINGS to listOf("settings", "setting", "सेटिंग", "सेटिंग्स", "ਸੈਟਿੰਗ", "ਸੈਟਿੰਗਾਂ", "ਸੈਟਿੰਗਜ਼"),
        Command.BACK to listOf("back", "go back", "close", "exit", "wapas", "vapas", "वापस", "बंद", "ਵਾਪਸ", "ਬੰਦ"),
        Command.REPEAT to listOf("repeat", "again", "say again", "dobara", "phir se", "दोबारा", "फिर से", "ਦੁਬਾਰਾ", "ਫੇਰ"),
        Command.HELP to listOf("help", "madad", "मदद", "ਮਦਦ"),
        Command.SCAN to listOf("scan", "scanner", "camera", "स्कैन", "ਸਕੈਨ"),
        Command.ADD to listOf("add", "jodo", "जोड़ो", "जोड़ें", "जोड़", "ਜੋੜੋ", "ਜੋੜ"),
        Command.REMOVE to listOf("remove", "delete", "hatao", "हटाओ", "हटाएं", "हटा", "ਹਟਾਓ", "ਹਟਾ"),
        Command.DONE to listOf("done", "finish", "that's all", "bas", "ho gaya", "बस", "हो गया", "ਬੱਸ", "ਹੋ ਗਿਆ"),
    )

    /** The first command found in [heard], checking the more specific ones first. */
    fun parse(heard: String?, allowed: Collection<Command> = Command.entries): Command? {
        if (heard.isNullOrBlank()) return null
        val text = " " + heard.lowercase(Locale.ROOT).replace(Regex("[.,!?।]"), " ") + " "
        val order = listOf(Command.FAVOURITES, Command.ALLERGENS, Command.PROFILE, Command.SETTINGS, Command.MENU,
            Command.REPEAT, Command.HELP, Command.SCAN, Command.ADD, Command.REMOVE, Command.DONE, Command.BACK,
            Command.NO, Command.YES)
        for (c in order) {
            if (c !in allowed) continue
            val list = words[c] ?: continue
            if (list.any { w -> matches(text, w) }) return c
        }
        return null
    }

    private fun matches(text: String, word: String): Boolean {
        val latin = word.all { it.code < 0x0250 }
        return if (latin) text.contains(" $word ") else text.contains(word)
    }
}
