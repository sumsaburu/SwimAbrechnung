package com.swim.abrechnung.utils

import com.swim.abrechnung.data.Entry
import com.swim.abrechnung.data.UserProfile

/**
 * Rechnet ein Quartal so ab wie das PDF: jeder Wettkampf-Eintrag zaehlt fuer
 * genau EINE Rolle (Kampfrichter hat Vorrang, falls ein alter Eintrag beides hat).
 */
object PayCalculator {

    data class Summary(
        val trainerHours: Double,
        val competitionMinutes: Int,
        val kilometers: Double,
        val euro: Double
    )

    fun isKampfrichter(entry: Entry) = entry.isKampfrichter
    fun isBetreuer(entry: Entry) = entry.isBetreuer && !entry.isKampfrichter

    fun entryEuro(entry: Entry, profile: UserProfile?): Double {
        val p = profile ?: return 0.0
        return if (entry.category == "Trainer") {
            entry.value * p.rateTrainer
        } else {
            val hours = TimeUtils.calculateDurationMinutes(entry.startTime, entry.endTime) / 60.0
            val rate = if (isKampfrichter(entry)) p.rateKampfrichter else p.rateBetreuer
            hours * rate + entry.kilometers * p.rateKm
        }
    }

    fun summarize(entries: List<Entry>, profile: UserProfile?): Summary {
        var trainerHours = 0.0
        var minutes = 0
        var km = 0.0
        var euro = 0.0
        entries.forEach { e ->
            if (e.category == "Trainer") {
                trainerHours += e.value
            } else {
                minutes += TimeUtils.calculateDurationMinutes(e.startTime, e.endTime)
                km += e.kilometers
            }
            euro += entryEuro(e, profile)
        }
        return Summary(trainerHours, minutes, km, euro)
    }
}
