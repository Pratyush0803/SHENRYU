package app.shenryu.core.model

import kotlinx.serialization.Serializable
import java.text.DateFormatSymbols
import java.util.Calendar

@Serializable
data class FuzzyDate(
    val year: Int? = null,
    val month: Int? = null,
    val day: Int? = null,
) : Comparable<FuzzyDate> {

    override fun toString(): String {
        if (day == null && year == null && month == null) return "??"
        val monthName = if (month != null && month in 1..12) {
            DateFormatSymbols().months[month - 1]
        } else ""
        return buildString {
            if (day != null) append("$day ")
            append(monthName)
            if (year != null) append(", $year")
        }.trim()
    }

    fun toVariableString(): String = buildString {
        append("{")
        val parts = buildList {
            if (year != null) add("year:$year")
            if (month != null) add("month:$month")
            if (day != null) add("day:$day")
        }
        append(parts.joinToString(","))
        append("}")
    }

    fun toIsoString(): String =
        "${(year ?: 0).toString().padStart(4, '0')}-" +
            "${(month ?: 1).toString().padStart(2, '0')}-" +
            (day ?: 1).toString().padStart(2, '0')

    fun isEmpty(): Boolean = year == null && month == null && day == null

    override fun compareTo(other: FuzzyDate): Int = when {
        year != other.year -> (year ?: 0) - (other.year ?: 0)
        month != other.month -> (month ?: 0) - (other.month ?: 0)
        else -> (day ?: 0) - (other.day ?: 0)
    }

    companion object {
        fun today(): FuzzyDate {
            val cal = Calendar.getInstance()
            return FuzzyDate(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1,
                day = cal.get(Calendar.DAY_OF_MONTH),
            )
        }
    }
}
