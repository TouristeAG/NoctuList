package com.eventmanager.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import com.eventmanager.app.resources.*

fun appendNumpadDigit(current: String, digit: String): String {
    if (digit == ".") {
        if (current.contains('.')) return current
        return if (current.isEmpty()) "0." else "$current."
    }
    if (current == "0" && digit != ".") return digit
    val parts = if (current.contains('.')) current.split('.') else listOf(current)
    if (parts.size == 2 && parts[1].length >= 2) return current
    return current + digit
}

fun backspaceNumpad(current: String): String =
    if (current.length <= 1) "" else current.dropLast(1)
