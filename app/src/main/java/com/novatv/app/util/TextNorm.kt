package com.novatv.app.util

/** Arabic-aware text matching for search: ignores hamza forms, taa marbuta, diacritics and case. */
object TextNorm {
    private val diacritics = Regex("[\\u064B-\\u0652\\u0670\\u0640]")

    fun normalize(s: String): String = s.lowercase()
        .replace(diacritics, "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
        .replace('ة', 'ه')
        .replace('ى', 'ي')
        .replace('ؤ', 'و')
        .replace('ئ', 'ي')
        .replace(Regex("\\s+"), " ")
        .trim()

    /** True when every word of the query appears in the text ("جزي مباشر" matches "الجزيرة مباشر"). */
    fun matches(text: String, query: String): Boolean {
        val t = normalize(text)
        val words = normalize(query).split(' ').filter { it.isNotBlank() }
        return words.isNotEmpty() && words.all { t.contains(it) }
    }
}
