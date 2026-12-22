package com.swim.abrechnung.repository

import com.swim.abrechnung.data.Entry
import com.swim.abrechnung.data.EntryDao
import com.swim.abrechnung.data.UserDao
import com.swim.abrechnung.data.UserProfile
import kotlinx.coroutines.flow.Flow

class AppRepository(private val userDao: UserDao, private val entryDao: EntryDao) {
    val userProfile: Flow<UserProfile?> = userDao.getUserProfile()

    suspend fun insertProfile(profile: UserProfile) {
        userDao.insertProfile(profile)
    }

    fun getEntriesByQuarter(quarter: Int, year: Int): Flow<List<Entry>> {
        return entryDao.getEntriesByQuarter(quarter, year)
    }

    suspend fun getAllEntries(): List<Entry> {
        return entryDao.getAllEntries()
    }

    suspend fun insertEntry(entry: Entry) {
        entryDao.insertEntry(entry)
    }

    suspend fun updateEntry(entry: Entry) {
        entryDao.updateEntry(entry)
    }

    suspend fun deleteEntry(id: Int) {
        entryDao.deleteEntry(id)
    }

    suspend fun getEntryById(id: Int): Entry? {
        return entryDao.getEntryById(id)
    }

    suspend fun getLastTraining(): Entry? = entryDao.getLastTraining()

    // Ersetzt alle Eintraege (fuer den Import einer Sicherung; innerhalb einer Transaktion aufrufen)
    suspend fun replaceAllEntries(entries: List<Entry>) {
        entryDao.deleteAll()
        entryDao.insertAll(entries)
    }

    suspend fun hasKmEntryOnDate(date: Long, excludeId: Int = -1): Boolean {
        return entryDao.countEntriesWithKmOnDate(date, excludeId) > 0
    }
}
