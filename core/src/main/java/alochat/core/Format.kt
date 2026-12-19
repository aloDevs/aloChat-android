package alochat.core

import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun parseTime(iso: String?): Instant? = iso?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }

private val dayFmt = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
private val yearFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val fullFmt = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.ENGLISH)

/** Experimental display options, set by the app from its settings. */
object DisplayPrefs {
    @Volatile var absoluteTime = false
    @Volatile var showIds = false
    @Volatile var is24h = true
    @Volatile var showRegion = false
}

/** "🇩🇪 DE" for a two-letter country code, or null when hidden/unknown. */
fun regionLabel(code: String?): String? {
    if (!DisplayPrefs.showRegion || code == null || code.length != 2) return null
    val c = code.uppercase()
    val flag = String(Character.toChars(0x1F1E6 + (c[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (c[1] - 'A')))
    return "$flag $c"
}

fun phoneDateTime(iso: String?): String {
    val t = parseTime(iso)?.atZone(ZoneId.systemDefault()) ?: return ""
    val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date.from(t.toInstant()))
    val time = DateTimeFormatter.ofPattern(if (DisplayPrefs.is24h) "HH:mm" else "h:mm a").format(t)
    return "$date $time"
}

fun relativeTime(iso: String?): String {
    if (DisplayPrefs.absoluteTime) return phoneDateTime(iso)
    val t = parseTime(iso) ?: return ""
    val d = Duration.between(t, Instant.now())
    val zt = t.atZone(ZoneId.systemDefault())
    return when {
        d.seconds < 60 -> "now"
        d.toMinutes() < 60 -> "${d.toMinutes()}m"
        d.toHours() < 24 -> "${d.toHours()}h"
        d.toDays() < 7 -> "${d.toDays()}d"
        zt.year == java.time.LocalDate.now().year -> dayFmt.format(zt)
        else -> yearFmt.format(zt)
    }
}

/** Short stamp for chat lists: relative, or (exact-time mode) "14:05" today, "Mon" this week, "Nov 24", "Nov 24, 2025". */
fun listTime(iso: String?): String {
    if (!DisplayPrefs.absoluteTime) return relativeTime(iso)
    val t = parseTime(iso)?.atZone(ZoneId.systemDefault()) ?: return ""
    val today = java.time.LocalDate.now()
    val day = t.toLocalDate()
    return when {
        day == today -> DateTimeFormatter.ofPattern(if (DisplayPrefs.is24h) "HH:mm" else "h:mm a", Locale.ENGLISH).format(t)
        day.isAfter(today.minusDays(7)) -> DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH).format(t)
        day.year == today.year -> dayFmt.format(t)
        else -> yearFmt.format(t)
    }
}

/** Day separator in chats, always the date itself: "November 24", or "November 24, 2025" for other years. */
fun dayLabel(iso: String?): String {
    val t = parseTime(iso)?.atZone(ZoneId.systemDefault()) ?: return ""
    val pattern = if (t.year == java.time.LocalDate.now().year) "MMMM d" else "MMMM d, yyyy"
    return DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH).format(t)
}

/** True when both times fall on the same local day. */
fun sameDay(a: String?, b: String?): Boolean {
    val x = parseTime(a)?.atZone(ZoneId.systemDefault())?.toLocalDate() ?: return false
    val y = parseTime(b)?.atZone(ZoneId.systemDefault())?.toLocalDate() ?: return false
    return x == y
}

fun clockTime(iso: String?): String = parseTime(iso)?.atZone(ZoneId.systemDefault())?.let { timeFmt.format(it) } ?: ""

fun fullDate(iso: String?): String = parseTime(iso)?.atZone(ZoneId.systemDefault())?.let { fullFmt.format(it) } ?: ""

fun dateOnly(iso: String?): String = parseTime(iso)?.atZone(ZoneId.systemDefault())?.let { yearFmt.format(it) } ?: ""

/** "1 like", "2 likes". */
fun plural(n: Int, word: String): String = "$n $word" + if (n == 1) "" else "s"

/** "1 member", "1.2K subscribers". */
fun memberLabel(n: Int, channel: Boolean = false): String =
    "${compactCount(n)} " + (if (channel) "subscriber" else "member") + if (n == 1) "" else "s"

fun compactCount(n: Int): String = when {
    n < 1000 -> n.toString()
    n < 1_000_000 -> String.format(Locale.ENGLISH, "%.1fK", n / 1000f).replace(".0K", "K")
    else -> String.format(Locale.ENGLISH, "%.1fM", n / 1_000_000f).replace(".0M", "M")
}

fun bytes(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "${n / 1024} KB"
    n < 1024L * 1024 * 1024 -> String.format(Locale.ENGLISH, "%.1f MB", n / 1048576.0)
    else -> String.format(Locale.ENGLISH, "%.1f GB", n / 1073741824.0)
}

fun UserBrief.name(): String = when {
    banned -> "[null]"
    displayName.isNullOrBlank() -> "aloChat user"
    else -> displayName
}

fun Profile.name(): String = brief().name()

/** Text length limits (characters); the server enforces the same numbers. */
object Limits {
    const val POST = 4096
    const val COMMENT = 1000
    const val CAPTION = 2200
    const val MESSAGE = 4096
    const val STORY_TEXT = 200
    const val BIO = 160
    const val NAME = 48
    const val CHAT_ABOUT = 255
}