package com.example.util

import java.util.Locale

/**
 * Formats Traveling Sheet route entries consistently:
 * - First letter of each word uppercase, remaining letters lowercase (Title Case).
 * - Automatically inserts a comma after a completed place word typed with a trailing space,
 *   unless the user manually removed a comma (never re-inserts a deleted comma).
 * - Ends finalized routes with a single trailing period ('.').
 */
object RouteTextFormatter {

    fun toTitleCase(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        var capitalizeNext = true
        for (ch in input) {
            when {
                ch.isLetter() -> {
                    sb.append(if (capitalizeNext) ch.titlecase(Locale.getDefault()) else ch.lowercaseChar())
                    capitalizeNext = false
                }
                ch == ' ' || ch == ',' || ch == '.' || ch == '-' || ch == '/' || ch == '\n' || ch == '\t' -> {
                    sb.append(ch)
                    capitalizeNext = true
                }
                else -> {
                    sb.append(ch)
                    capitalizeNext = false
                }
            }
        }
        return sb.toString()
    }

    /**
     * Handles live typing updates in a route field.
     *
     * Rules:
     * 1. Converts letters to Title Case ("sangli" -> "Sangli").
     * 2. If the user types a space immediately after a word (and did NOT just delete a comma),
     *    auto-appends ", " right after that word ("Sangli" + " " -> "Sangli, ").
     * 3. If the user deletes a comma (e.g. "Sangli, " -> "Sangli " or "Sangli," -> "Sangli"),
     *    never forcibly re-inserts the comma.
     */
    fun onRouteChanged(previous: String, updated: String): String {
        if (updated.isEmpty()) return ""

        val deletedSomething = updated.length < previous.length
        val userDeletedComma = deletedSomething &&
            previous.count { it == ',' } > updated.count { it == ',' }

        if (userDeletedComma) {
            // Respect the user's deletion — just normalize casing without adding commas back.
            return toTitleCase(updated)
        }

        val addedTrailingSpace = updated.length == previous.length + 1 &&
            updated.endsWith(" ") &&
            !previous.endsWith(" ") &&
            !previous.endsWith(",") &&
            !previous.endsWith(".") &&
            previous.isNotEmpty() &&
            previous.last().isLetterOrDigit()

        if (addedTrailingSpace) {
            val base = toTitleCase(previous)
            return "$base, "
        }

        // Collapse accidental double commas like ",,"
        val cleaned = updated.replace(Regex(",\\s*,"), ",")
        return toTitleCase(cleaned)
    }

    /**
     * Finalizes a completed day's route when saving / moving focus / syncing from Punch-In:
     * - Title Case on every place name
     * - Clean comma-space separation (", ")
     * - Ends with a single trailing period (".")
     */
    fun finalizeRoute(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withoutEdgePunct = trimmed
            .trimStart(',', '.', ' ', '\t', '\n')
            .trimEnd(',', '.', ' ', '\t', '\n')
        if (withoutEdgePunct.isEmpty()) return ""

        val normalizedParts = withoutEdgePunct
            .split(',')
            .map { part -> part.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }
            .map { toTitleCase(it) }

        if (normalizedParts.isEmpty()) return ""
        return normalizedParts.joinToString(", ") + "."
    }
}
