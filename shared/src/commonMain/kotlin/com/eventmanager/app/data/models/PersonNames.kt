package com.eventmanager.app.data.models

/** First name and last name joined by a space, blanks dropped. */
fun personFullName(firstName: String, lastName: String): String =
    listOf(firstName.trim(), lastName.trim()).filter { it.isNotEmpty() }.joinToString(" ")

/**
 * The name to show everywhere a volunteer appears. Several people often share a first name,
 * so the last name always goes with it.
 */
val Volunteer.fullName: String get() = personFullName(name, lastNameAbbreviation)

/** Same rule as [Volunteer.fullName] for guests. */
val Guest.fullName: String get() = personFullName(name, lastNameAbbreviation)
