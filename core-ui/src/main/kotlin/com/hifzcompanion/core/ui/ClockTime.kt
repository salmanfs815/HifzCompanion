package com.hifzcompanion.core.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Whether the phone shows 13:00 or 1:00 PM; the app follows it. */
@Composable
fun uses24HourClock(): Boolean = DateFormat.is24HourFormat(LocalContext.current)

/** The time of day part of a [DateTimeFormatter] pattern. */
fun clockPattern(uses24Hours: Boolean): String = if (uses24Hours) "HH:mm" else "h:mm a"

@Composable
fun clockFormat(): DateTimeFormatter = DateTimeFormatter.ofPattern(clockPattern(uses24HourClock()), Locale.getDefault())
