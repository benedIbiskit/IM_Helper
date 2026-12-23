package io.github.benedibiskit.imhelper

internal fun List<Medicine>.matchingName(query: String): List<Medicine> {
    val term = query.trim()
    return if (term.isEmpty()) this else filter { it.name.contains(term, ignoreCase = true) }
}
