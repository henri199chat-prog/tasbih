package com.ayman.galart

import java.text.Normalizer
import java.util.Locale

/** Names as he may write them: no diacritics, no difference between the forms of one letter. */
object Search {
    fun norm(s: String): String {
        val b = StringBuilder()
        for (c in Normalizer.normalize(s, Normalizer.Form.NFD).lowercase(Locale.ROOT)) when (c) {
            in '\u0300'..'\u036F', in '\u064B'..'\u065F', '\u0670', '\u0640', in '\u200B'..'\u200F', in '\u202A'..'\u202E', in '\u2066'..'\u2069' -> {}
            'أ', 'إ', 'آ', 'ٱ' -> b.append('ا')
            'ى' -> b.append('ي')
            'ة' -> b.append('ه')
            'ؤ' -> b.append('و')
            'ئ' -> b.append('ي')
            else -> b.append(c)
        }
        return b.toString().trim()
    }

    /** without the article: «الرسائل» stands under ر */
    fun bare(n: String) = if (n.startsWith("ال") && n.length > 4) n.substring(2) else n

    fun arabic(c: Char) = c in '\u0600'..'\u06FF'

    /** the letter an app stands under on the rail */
    fun letter(n: String): String {
        val c = bare(n).firstOrNull { it.isLetterOrDigit() } ?: return "#"
        return if (arabic(c) && c.isLetter()) c.toString() else if (c in 'a'..'z') c.uppercase() else "#"
    }

    /** Arabic first, then Latin, then the rest */
    fun group(n: String): Int { val l = letter(n); return if (l == "#") 2 else if (arabic(l[0])) 0 else 1 }

    /** how well a name answers what was written: 0 is best, -1 = not at all. [pkg] finds «whats» when the label is «واتساب» */
    fun score(name: String, pkg: String, q: String): Int {
        if (q.isEmpty()) return -1
        if (name.startsWith(q) || bare(name).startsWith(q)) return 0
        val words = name.split(' ', '-', '_', '.')
        if (words.any { it.startsWith(q) || bare(it).startsWith(q) }) return 1
        if (q.length >= 2 && words.size > 1 && words.filter { it.isNotEmpty() }.joinToString("") { it.take(1) }.startsWith(q)) return 2
        if (name.contains(q)) return 3
        if (q.length >= 3 && pkg.split('.').drop(1).any { it.lowercase(Locale.ROOT).startsWith(q) }) return 4
        return -1
    }

    /** the matches, best first (in the order of the list where they are equal), then all others; and how many match */
    fun <T> order(all: List<T>, q: String, name: (T) -> String, pkg: (T) -> String): Pair<List<T>, Int> {
        val n = norm(q)
        if (n.isEmpty()) return all to -1
        val s = all.map { it to score(name(it), pkg(it), n) }
        val hit = s.filter { it.second >= 0 }.sortedBy { it.second }.map { it.first }
        return (hit + s.filter { it.second < 0 }.map { it.first }) to hit.size
    }
}

/** The twelve places of Home: 0..7 favourites, 8..11 the dock. Keys of apps, or "" for an empty place. */
object Slots {
    const val N = 12
    fun parse(s: String?): List<String> = (s ?: "").split('\n').let { v -> List(N) { v.getOrElse(it) { "" } } }
    fun text(v: List<String>) = v.joinToString("\n")
    fun swap(v: List<String>, a: Int, b: Int) = v.toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t }
    fun without(v: List<String>, key: String) = v.map { if (it == key) "" else it }
    /** null = no room */
    fun add(v: List<String>, key: String, dock: Boolean): List<String>? {
        if (key in v) return v
        val i = (if (dock) 8..11 else 0..7).firstOrNull { v[it].isEmpty() } ?: return null
        return v.toMutableList().also { it[i] = key }
    }
}
