package de.nico.mail.calendar.domain


data class Event(
    val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val calendar: String, val location: String = "", val color: Int = 0,
)
