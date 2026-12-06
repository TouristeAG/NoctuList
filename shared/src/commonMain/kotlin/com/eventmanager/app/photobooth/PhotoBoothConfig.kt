package com.eventmanager.app.photobooth

import java.time.Instant
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * What the organisation set for its booth, one synced value read live by the booth. Every field has a default, so a
 * value written by an older or newer version, or damaged, still gives a booth that works.
 */
data class PhotoBoothConfig(
    val appearance: PhotoBoothAppearance = PhotoBoothAppearance.DEFAULT,
    val publicChoice: Boolean = false,
    /** Camera ids the public may choose from, in the museum's order, known ids only. */
    val publicCameras: List<String> = emptyList(),
    val logo: Boolean = false,
    /** The logo's place and size per format; a format that is not here has [LogoPlacement.DEFAULT]. */
    val logoPlacements: Map<PhotoBoothMode, LogoPlacement> = emptyMap(),
    /** At most [CAPTION_MAX] characters, one line. */
    val caption: String = "",
    /** Never empty. */
    val modes: Set<PhotoBoothMode> = PhotoBoothMode.entries.toSet(),
    /** One of the booth's timer choices. */
    val timerSeconds: Int = CaptureSequence.DEFAULT_TIMER,
    val sound: Boolean = true,
    val fillLight: Boolean = true,
    /** One of [LINK_HOUR_CHOICES]. */
    val linkHours: Int = 24,
    /** The question about the use of the photos, asked while they are sent. */
    val useQuestion: PhotoBoothUseQuestion = PhotoBoothUseQuestion(),
) {
    fun logoPlacement(mode: PhotoBoothMode): LogoPlacement = logoPlacements[mode] ?: LogoPlacement.DEFAULT

    /** This configuration with [placement] for [mode]; the default placement is not stored. */
    fun withLogoPlacement(mode: PhotoBoothMode, placement: LogoPlacement): PhotoBoothConfig =
        copy(logoPlacements = if (placement == LogoPlacement.DEFAULT) logoPlacements - mode else logoPlacements + (mode to placement))

    fun encode(): String = buildJsonObject {
        put(K_APPEARANCE, appearance.encode())
        put(K_PUBLIC_CHOICE, publicChoice)
        put(K_PUBLIC_CAMERAS, buildJsonArray { publicCameras.forEach { add(JsonPrimitive(it)) } })
        put(K_LOGO, logo)
        put(K_LOGO_PLACES, buildJsonObject { logoPlacements.forEach { (mode, place) -> put(mode.name, place.encode()) } })
        put(K_CAPTION, caption)
        put(K_MODES, buildJsonArray { modes.forEach { add(JsonPrimitive(it.name)) } })
        put(K_TIMER, timerSeconds)
        put(K_SOUND, sound)
        put(K_FILL_LIGHT, fillLight)
        put(K_LINK_HOURS, linkHours)
        put(K_USE_ON, useQuestion.enabled)
        put(K_USE_QUESTION, useQuestion.question)
        put(K_USE_YES, useQuestion.yes)
        put(K_USE_NO, useQuestion.no)
    }.toString()

    companion object {
        val DEFAULT = PhotoBoothConfig()
        const val CAPTION_MAX = 40
        val LINK_HOUR_CHOICES: List<Int> = listOf(1, 3, 6, 12, 24, 48, 72, 168)

        private const val K_APPEARANCE = "a"
        private const val K_PUBLIC_CHOICE = "pc"
        private const val K_PUBLIC_CAMERAS = "pcs"
        private const val K_LOGO = "lg"
        private const val K_LOGO_PLACES = "lp"
        private const val K_CAPTION = "cp"
        private const val K_MODES = "m"
        private const val K_TIMER = "t"
        private const val K_SOUND = "s"
        private const val K_FILL_LIGHT = "fl"
        private const val K_LINK_HOURS = "lh"
        private const val K_USE_ON = "uq"
        private const val K_USE_QUESTION = "uqq"
        private const val K_USE_YES = "uqy"
        private const val K_USE_NO = "uqn"

        /** Reads a stored value. Null, blank or unreadable gives [DEFAULT]; a bad field falls back alone. */
        fun decode(raw: String?): PhotoBoothConfig {
            if (raw.isNullOrBlank()) return DEFAULT
            val obj = try {
                Json.parseToJsonElement(raw) as? JsonObject
            } catch (_: Exception) {
                null
            } ?: return DEFAULT
            val d = DEFAULT
            return PhotoBoothConfig(
                appearance = obj.text(K_APPEARANCE)?.let(PhotoBoothAppearance::decode) ?: d.appearance,
                publicChoice = obj.flag(K_PUBLIC_CHOICE) ?: d.publicChoice,
                publicCameras = obj.strings(K_PUBLIC_CAMERAS)
                    ?.filter { VintageCameras.byId(it) != null }?.distinct() ?: d.publicCameras,
                logo = obj.flag(K_LOGO) ?: d.logo,
                logoPlacements = (obj[K_LOGO_PLACES] as? JsonObject)?.let { places ->
                    PhotoBoothMode.entries.mapNotNull { mode ->
                        val place = places.text(mode.name)?.let(LogoPlacement::decode)
                        if (place == null || place == LogoPlacement.DEFAULT) null else mode to place
                    }.toMap()
                } ?: d.logoPlacements,
                caption = obj.text(K_CAPTION)?.let(::cleanCaption) ?: d.caption,
                modes = obj.strings(K_MODES)
                    ?.mapNotNull { name -> PhotoBoothMode.entries.firstOrNull { it.name == name } }
                    ?.toSet()?.takeIf { it.isNotEmpty() } ?: d.modes,
                timerSeconds = obj.number(K_TIMER)?.takeIf { it in CaptureSequence.TIMER_CHOICES } ?: d.timerSeconds,
                sound = obj.flag(K_SOUND) ?: d.sound,
                fillLight = obj.flag(K_FILL_LIGHT) ?: d.fillLight,
                linkHours = obj.number(K_LINK_HOURS)?.takeIf { it in LINK_HOUR_CHOICES } ?: d.linkHours,
                useQuestion = PhotoBoothUseQuestion(
                    enabled = obj.flag(K_USE_ON) ?: false,
                    question = obj.text(K_USE_QUESTION)?.let(PhotoBoothUseQuestion::cleanQuestion).orEmpty(),
                    yes = obj.text(K_USE_YES)?.let(PhotoBoothUseQuestion::cleanAnswer).orEmpty(),
                    no = obj.text(K_USE_NO)?.let(PhotoBoothUseQuestion::cleanAnswer).orEmpty(),
                ),
            )
        }

        /** One line, trimmed, cut at [CAPTION_MAX]. */
        fun cleanCaption(text: String): String =
            text.replace(Regex("\\s+"), " ").trim().take(CAPTION_MAX).trimEnd()

        private fun JsonObject.primitive(key: String): JsonPrimitive? = (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }
        private fun JsonObject.text(key: String): String? = primitive(key)?.takeIf { it.isString }?.content
        private fun JsonObject.flag(key: String): Boolean? = primitive(key)?.takeIf { !it.isString }?.booleanOrNull
        private fun JsonObject.number(key: String): Int? = primitive(key)?.takeIf { !it.isString }?.intOrNull
        private fun JsonObject.strings(key: String): List<String>? {
            val array = this[key] as? JsonArray ?: return null
            return array.mapNotNull { e: JsonElement -> (e as? JsonPrimitive)?.takeIf { it.isString }?.content }
        }
    }
}

/**
 * The question a group answers while its photos are sent: may the organisation use them, or are they for the group
 * alone? An empty text stands for the app's own wording, in the booth's language. Off by default.
 */
data class PhotoBoothUseQuestion(
    val enabled: Boolean = false,
    /** At most [QUESTION_MAX] characters. */
    val question: String = "",
    /** The answer that allows the use, at most [ANSWER_MAX] characters. */
    val yes: String = "",
    /** The answer that keeps the photos for the group alone, at most [ANSWER_MAX] characters. */
    val no: String = "",
) {
    companion object {
        const val QUESTION_MAX = 400
        const val ANSWER_MAX = 48

        /** Line breaks kept, runs of spaces folded, trimmed, cut at [QUESTION_MAX]. */
        fun cleanQuestion(text: String): String =
            text.replace("\r", "").lines().joinToString("\n") { it.replace(Regex("[ \\t]+"), " ").trim() }
                .replace(Regex("\n{3,}"), "\n\n").trim().take(QUESTION_MAX).trimEnd()

        /** One line, trimmed, cut at [ANSWER_MAX]. */
        fun cleanAnswer(text: String): String = text.replace(Regex("\\s+"), " ").trim().take(ANSWER_MAX).trimEnd()
    }
}

enum class AutoDeleteUnit(val code: Char) { DAYS('D'), MONTHS('M'), YEARS('Y') }

/** Photos older than this are deleted from the gallery, by the server. Off is null. */
data class PhotoBoothAutoDelete(val amount: Int, val unit: AutoDeleteUnit) {
    fun encode(): String = "$amount:${unit.code}"

    /** The instant [amount] [unit] before [nowMillis], counted in calendar months and years, in UTC. */
    fun cutoffMillis(nowMillis: Long): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(ZoneOffset.UTC)
        val then = when (unit) {
            AutoDeleteUnit.DAYS -> now.minusDays(amount.toLong())
            AutoDeleteUnit.MONTHS -> now.minusMonths(amount.toLong())
            AutoDeleteUnit.YEARS -> now.minusYears(amount.toLong())
        }
        return then.toInstant().toEpochMilli()
    }

    companion object {
        const val MAX_AMOUNT = 999

        /** Blank, null or malformed means off. */
        fun decode(raw: String?): PhotoBoothAutoDelete? {
            val parts = raw?.trim()?.split(":") ?: return null
            if (parts.size != 2) return null
            val digits = parts[0]
            if (digits.isEmpty() || digits.length > 3 || !digits.all { it in '0'..'9' }) return null
            val amount = digits.toInt()
            if (amount !in 1..MAX_AMOUNT) return null
            val unit = AutoDeleteUnit.entries.firstOrNull { parts[1].length == 1 && it.code == parts[1][0] } ?: return null
            return PhotoBoothAutoDelete(amount, unit)
        }
    }
}
