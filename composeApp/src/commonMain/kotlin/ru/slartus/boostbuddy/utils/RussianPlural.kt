package ru.slartus.boostbuddy.utils

/** Picks the Russian plural form: 1 подписчик, 2 подписчика, 5 подписчиков. */
internal fun pluralRu(count: Int, one: String, few: String, many: String): String {
    val n = kotlin.math.abs(count)
    val lastTwo = n % 100
    val last = n % 10
    return when {
        lastTwo in 11..14 -> many
        last == 1 -> one
        last in 2..4 -> few
        else -> many
    }
}

/** 1220179 → "1 220 179" (non-breaking spaces). */
internal fun formatThousands(value: Int): String {
    val digits = kotlin.math.abs(value).toString()
    val grouped = digits.reversed().chunked(3).joinToString("\u00A0").reversed()
    return if (value < 0) "-$grouped" else grouped
}
