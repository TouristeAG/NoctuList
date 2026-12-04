package com.eventmanager.app.data.cloakroom

import com.eventmanager.app.data.models.CloakroomCard

private val NUMBER_OR_RANGE = Regex("""(\d+)(?:\s*[-–—]\s*(\d+))?""")

/**
 * The numbers typed in one line: single numbers and ranges in any mix, such as "4, 12, 20-25".
 * Anything that is not a digit or a dash separates two entries. A range may be typed backwards.
 * Numbers outside 1..[CloakroomTransitions.MAX_NUMBER] are dropped. Sorted, each number once.
 */
fun parseCloakroomNumbers(text: String): List<Int> {
    val allowed = 1..CloakroomTransitions.MAX_NUMBER
    val numbers = mutableSetOf<Int>()
    for (match in NUMBER_OR_RANGE.findAll(text)) {
        val first = match.groupValues[1].toIntOrNull() ?: continue
        val second = match.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull()
        if (second == null) {
            if (first in allowed) numbers += first
        } else {
            val low = minOf(first, second).coerceAtLeast(allowed.first)
            val high = maxOf(first, second).coerceAtMost(allowed.last)
            for (number in low..high) numbers += number
        }
    }
    return numbers.sorted()
}

/** Numbers in the shortest form to read: runs that follow each other become "20-25". */
fun formatCloakroomNumbers(numbers: Collection<Int>): String {
    val sorted = numbers.distinct().sorted()
    val parts = mutableListOf<String>()
    var index = 0
    while (index < sorted.size) {
        var end = index
        while (end + 1 < sorted.size && sorted[end + 1] == sorted[end] + 1) end++
        parts += if (end > index) "${sorted[index]}-${sorted[end]}" else sorted[index].toString()
        index = end + 1
    }
    return parts.joinToString(", ")
}

/** What a typed list of numbers means for a venue: the cards that can be reported lost, and the rest. */
data class CloakroomLossSelection(
    /** Cards in use among the typed numbers, by number. */
    val cards: List<CloakroomCard>,
    /** Typed numbers that cannot be reported: not in this venue, without a card, or already lost. */
    val skipped: List<Int>,
)

fun cloakroomLossSelection(venueCards: List<CloakroomCard>, text: String): CloakroomLossSelection {
    val byNumber = venueCards.associateBy { it.number }
    val cards = mutableListOf<CloakroomCard>()
    val skipped = mutableListOf<Int>()
    for (number in parseCloakroomNumbers(text)) {
        val card = byNumber[number]
        if (card != null && card.state == CloakroomCardState.ACTIVE) cards += card else skipped += number
    }
    return CloakroomLossSelection(cards, skipped)
}

/** The typed list [text] with [number] added or taken out, written again in its shortest form. */
fun setCloakroomNumberSelected(text: String, number: Int, selected: Boolean): String {
    val numbers = parseCloakroomNumbers(text).toMutableSet()
    if (selected) numbers += number else numbers -= number
    return formatCloakroomNumbers(numbers)
}
