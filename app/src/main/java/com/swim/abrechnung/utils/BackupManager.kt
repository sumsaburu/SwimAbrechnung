package com.swim.abrechnung.utils

import com.swim.abrechnung.data.Entry
import com.swim.abrechnung.data.UserProfile
import org.json.JSONArray
import org.json.JSONObject

/**
 * Datensicherung als JSON-Datei (Profil inkl. Unterschrift und Saetzen, alle Eintraege,
 * Zeitstempel der erstellten Berichte). Nutzt nur org.json aus dem Android-SDK.
 */
object BackupManager {
    const val FORMAT_VERSION = 1
    private const val APP_ID = "SwimAbrechnung"

    data class Backup(
        val profile: UserProfile?,
        val entries: List<Entry>,
        val reports: Map<String, Long>,
        val exportedAt: Long
    )

    class InvalidBackupException(message: String) : Exception(message)

    fun toJson(profile: UserProfile?, entries: List<Entry>, reports: Map<String, Long>, now: Long): String {
        val root = JSONObject()
        root.put("app", APP_ID)
        root.put("format", FORMAT_VERSION)
        root.put("exportedAt", now)
        if (profile != null) root.put("profile", profileToJson(profile))
        val arr = JSONArray()
        entries.sortedWith(compareBy({ it.date }, { it.id })).forEach { arr.put(entryToJson(it)) }
        root.put("entries", arr)
        val rep = JSONObject()
        reports.forEach { (k, v) -> rep.put(k, v) }
        root.put("reports", rep)
        return root.toString(2)
    }

    fun parse(text: String): Backup {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw InvalidBackupException("Die Datei ist keine gültige Sicherung.")
        }
        if (root.optString("app") != APP_ID) {
            throw InvalidBackupException("Die Datei ist keine SwimAbrechnung-Sicherung.")
        }
        val format = root.optInt("format", 0)
        if (format < 1 || format > FORMAT_VERSION) {
            throw InvalidBackupException("Diese Sicherung stammt aus einer neueren App-Version. Bitte zuerst die App aktualisieren.")
        }
        try {
            val profile = root.optJSONObject("profile")?.let { profileFromJson(it) }
            val arr = root.optJSONArray("entries") ?: JSONArray()
            val entries = (0 until arr.length()).map { entryFromJson(arr.getJSONObject(it)) }
            val rep = root.optJSONObject("reports")
            val reports = mutableMapOf<String, Long>()
            if (rep != null) {
                val keys = rep.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    if (k.startsWith("last_report_")) reports[k] = rep.optLong(k, 0L)
                }
            }
            return Backup(profile, entries, reports, root.optLong("exportedAt", 0L))
        } catch (e: InvalidBackupException) {
            throw e
        } catch (e: Exception) {
            throw InvalidBackupException("Die Sicherung ist beschädigt und kann nicht gelesen werden.")
        }
    }

    private fun profileToJson(p: UserProfile) = JSONObject().apply {
        put("fullName", p.fullName)
        put("street", p.street)
        put("houseNumber", p.houseNumber)
        put("zip", p.zip)
        put("city", p.city)
        put("iban", p.iban)
        put("bankName", p.bankName)
        if (p.signatureBase64 != null) put("signatureBase64", p.signatureBase64)
        put("rateKampfrichter", p.rateKampfrichter)
        put("rateBetreuer", p.rateBetreuer)
        put("rateTrainer", p.rateTrainer)
        put("rateKm", p.rateKm)
        put("trainerStatus", p.trainerStatus)
        put("lastReportGeneratedAt", p.lastReportGeneratedAt)
    }

    private fun profileFromJson(o: JSONObject) = UserProfile(
        id = 1,
        fullName = o.optString("fullName", ""),
        street = o.optString("street", ""),
        houseNumber = o.optString("houseNumber", ""),
        zip = o.optString("zip", ""),
        city = o.optString("city", ""),
        iban = o.optString("iban", ""),
        bankName = o.optString("bankName", ""),
        signatureBase64 = if (o.has("signatureBase64") && !o.isNull("signatureBase64")) o.getString("signatureBase64") else null,
        rateKampfrichter = o.optDouble("rateKampfrichter", 1.0),
        rateBetreuer = o.optDouble("rateBetreuer", 1.0),
        rateTrainer = o.optDouble("rateTrainer", 2.0),
        rateKm = o.optDouble("rateKm", 0.20),
        trainerStatus = o.optString("trainerStatus", "kein Trainerschein"),
        lastReportGeneratedAt = o.optLong("lastReportGeneratedAt", 0L)
    )

    private fun entryToJson(e: Entry) = JSONObject().apply {
        put("category", e.category)
        put("date", e.date)
        put("startTime", e.startTime)
        put("endTime", e.endTime)
        put("competitionName", e.competitionName)
        put("isKampfrichter", e.isKampfrichter)
        put("isBetreuer", e.isBetreuer)
        put("value", e.value)
        put("kilometers", e.kilometers)
        put("locationOrRoute", e.locationOrRoute)
        put("quarter", e.quarter)
        put("year", e.year)
    }

    private fun entryFromJson(o: JSONObject): Entry {
        val category = o.getString("category")
        if (category != "Trainer" && category != "Wettkampf") {
            throw InvalidBackupException("Die Sicherung enthält einen unbekannten Eintragstyp.")
        }
        return Entry(
            id = 0,
            category = category,
            date = o.getLong("date"),
            startTime = o.optString("startTime", ""),
            endTime = o.optString("endTime", ""),
            competitionName = o.optString("competitionName", ""),
            isKampfrichter = o.optBoolean("isKampfrichter", false),
            isBetreuer = o.optBoolean("isBetreuer", false),
            value = o.optDouble("value", 0.0),
            kilometers = o.optDouble("kilometers", 0.0),
            locationOrRoute = o.optString("locationOrRoute", ""),
            quarter = o.optInt("quarter", 1),
            year = o.optInt("year", 2000)
        )
    }
}
