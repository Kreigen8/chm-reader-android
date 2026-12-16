package org.chmreader.data

import org.chmreader.core.TocEntry

internal fun sectionMatches(entries: List<TocEntry>, query: String) =
    entries.withIndex().filter { it.value.title.contains(query, ignoreCase = true) }.take(200)

internal data class PageQuery(val sql: String, val args: List<String>)

private val words = Regex("[\\p{L}\\p{N}_]+")

internal fun pageQuery(query: String): PageQuery? {
    val terms = words.findAll(query).take(12).map { it.value }.toList()
    if (terms.isEmpty()) return null

    // unicode61 can treat an entire unsegmented sentence as one token.
    // Check Han terms literally against the stored FTS4 text, including old indexes.
    val (literal, indexed) = terms.partition { term ->
        term.codePoints().anyMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }
    }
    val filters = mutableListOf<String>()
    val args = mutableListOf<String>()
    val excerpt = if (literal.isEmpty()) {
        "snippet(pages,'','',' … ',1,28)"
    } else {
        args.add(literal.first())
        "substr(body,max(1,instr(body,?)-40),160)"
    }
    if (indexed.isNotEmpty()) {
        filters.add("pages MATCH ?")
        // Whitespace requires all terms in both FTS4 syntaxes. Basic FTS4 treats AND as a word.
        args.add(indexed.joinToString(" ") { "\"$it*\"" })
    }
    for (term in literal) {
        filters.add("(instr(title,?) > 0 OR instr(body,?) > 0)")
        args.add(term)
        args.add(term)
    }
    val where = filters.joinToString(" AND ")
    return PageQuery("SELECT title,path,$excerpt FROM pages WHERE $where LIMIT 150", args)
}
