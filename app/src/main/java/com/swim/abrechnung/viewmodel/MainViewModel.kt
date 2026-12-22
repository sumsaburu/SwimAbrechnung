package com.swim.abrechnung.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.swim.abrechnung.utils.BackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.swim.abrechnung.data.AppDatabase
import com.swim.abrechnung.data.Entry
import com.swim.abrechnung.data.UserProfile
import com.swim.abrechnung.repository.AppRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: AppRepository
    private val database: AppDatabase
    val userProfile: Flow<UserProfile?>

    private val _selectedQuarter = MutableStateFlow(getCurrentQuarter())
    val selectedQuarter: StateFlow<Int> = _selectedQuarter.asStateFlow()

    private val _selectedYear = MutableStateFlow(Calendar.getInstance().get(Calendar.YEAR))
    val selectedYear: StateFlow<Int> = _selectedYear.asStateFlow()

    // "Letzter Bericht" je Jahr/Quartal; bewusst in SharedPreferences statt in der
    // Datenbank, damit keine Schema-Migration (und kein Datenverlust) noetig ist
    private val reportPrefs = application.getSharedPreferences("report_tracking", Context.MODE_PRIVATE)
    private val _reportTick = MutableStateFlow(0)

    val lastReportForSelected: Flow<Long> =
        combine(_selectedQuarter, _selectedYear, _reportTick) { quarter, year, _ ->
            reportPrefs.getLong(reportKey(quarter, year), 0L)
        }

    private fun reportKey(quarter: Int, year: Int) = "last_report_${year}_Q$quarter"

    fun markReportSent(quarter: Int, year: Int, timestamp: Long) {
        reportPrefs.edit().putLong(reportKey(quarter, year), timestamp).apply()
        _reportTick.value = _reportTick.value + 1
        updateLastReportTimestamp(timestamp)
    }

    // Kurze Rueckmeldung fuer die Snackbar auf der Uebersicht; optional mit Rueckgaengig
    data class UiMessage(val text: String, val undoEntry: Entry? = null, val id: Long = System.nanoTime())

    private val _message = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = _message.asStateFlow()

    fun showMessage(text: String, undoEntry: Entry? = null) {
        _message.value = UiMessage(text, undoEntry)
    }

    fun clearMessage(msg: UiMessage) {
        if (_message.value?.id == msg.id) _message.value = null
    }

    fun deleteEntryWithUndo(entry: Entry) {
        viewModelScope.launch {
            repository.deleteEntry(entry.id)
            showMessage("Eintrag gelöscht", undoEntry = entry)
        }
    }

    fun restoreEntry(entry: Entry) {
        viewModelScope.launch {
            repository.insertEntry(entry)
            showMessage("Eintrag wiederhergestellt")
        }
    }

    // ---- Datensicherung ----
    private val backupPrefs = application.getSharedPreferences("backup", Context.MODE_PRIVATE)
    private val _lastBackup = MutableStateFlow(backupPrefs.getLong("last_export", 0L))
    val lastBackup: StateFlow<Long> = _lastBackup.asStateFlow()

    fun backupFileName(): String {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.GERMANY)
        return "SwimAbrechnung-Sicherung-${fmt.format(java.util.Date())}.json"
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val count = withContext(Dispatchers.IO) {
                    val entries = repository.getAllEntries()
                    val reports = reportPrefs.all
                        .filter { it.key.startsWith("last_report_") && it.value is Long }
                        .mapValues { it.value as Long }
                    val json = BackupManager.toJson(userProfile.first(), entries, reports, now)
                    val out = getApplication<Application>().contentResolver.openOutputStream(uri, "w")
                        ?: throw IllegalStateException("no stream")
                    out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    entries.size
                }
                backupPrefs.edit().putLong("last_export", now).apply()
                _lastBackup.value = now
                showMessage("Sicherung gespeichert ($count Einträge)")
            } catch (e: Exception) {
                showMessage("Sicherung fehlgeschlagen. Bitte einen anderen Speicherort wählen.")
            }
        }
    }

    fun importBackup(uri: Uri, onSuccess: (hasProfile: Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val backup = withContext(Dispatchers.IO) {
                    val input = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?: throw BackupManager.InvalidBackupException("Die Datei konnte nicht geöffnet werden.")
                    val text = input.use { it.readBytes().toString(Charsets.UTF_8) }
                    BackupManager.parse(text)
                }
                withContext(Dispatchers.IO) {
                    database.withTransaction {
                        repository.replaceAllEntries(backup.entries)
                        backup.profile?.let { repository.insertProfile(it) }
                    }
                    val edit = reportPrefs.edit()
                    reportPrefs.all.keys.filter { it.startsWith("last_report_") }.forEach { edit.remove(it) }
                    backup.reports.forEach { (k, v) -> edit.putLong(k, v) }
                    edit.apply()
                    fixOldEntries()
                }
                _reportTick.value = _reportTick.value + 1
                showMessage("Sicherung eingespielt (${backup.entries.size} Einträge)")
                onSuccess(backup.profile != null && backup.profile.fullName.isNotEmpty())
            } catch (e: BackupManager.InvalidBackupException) {
                showMessage(e.message ?: "Die Sicherung konnte nicht gelesen werden.")
            } catch (e: Exception) {
                showMessage("Die Sicherung konnte nicht eingespielt werden.")
            }
        }
    }

    suspend fun getLastTraining(): Entry? = repository.getLastTraining()

    fun stepQuarter(delta: Int) {
        var q = _selectedQuarter.value + delta
        var y = _selectedYear.value
        if (q < 1) { q = 4; y -= 1 }
        if (q > 4) { q = 1; y += 1 }
        _selectedYear.value = y
        _selectedQuarter.value = q
    }

    init {
        database = AppDatabase.getDatabase(application)
        repository = AppRepository(database.userDao(), database.entryDao())
        userProfile = repository.userProfile
        
        viewModelScope.launch {
            fixOldEntries()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val filteredEntries: Flow<List<Entry>> = combine(_selectedQuarter, _selectedYear) { quarter, year ->
        Pair(quarter, year)
    }.flatMapLatest { (quarter, year) ->
        repository.getEntriesByQuarter(quarter, year)
    }

    private suspend fun fixOldEntries() {
        val entries = repository.getAllEntries()
        entries.forEach { entry ->
            val normalizedDate = normalizeDate(entry.date)
            val calendar = Calendar.getInstance().apply { timeInMillis = normalizedDate }
            val month = calendar.get(Calendar.MONTH)
            val year = calendar.get(Calendar.YEAR)
            val quarter = (month / 3) + 1
            
            if (entry.quarter != quarter || entry.year != year || entry.date != normalizedDate) {
                repository.updateEntry(entry.copy(date = normalizedDate, quarter = quarter, year = year))
            }
        }
    }

    fun setQuarter(quarter: Int) {
        _selectedQuarter.value = quarter
    }

    fun setYear(year: Int) {
        _selectedYear.value = year
    }

    fun saveProfile(profile: UserProfile) {
        viewModelScope.launch {
            repository.insertProfile(profile)
        }
    }

    fun updateLastReportTimestamp(timestamp: Long) {
        viewModelScope.launch {
            val currentProfile = userProfile.first()
            if (currentProfile != null) {
                saveProfile(currentProfile.copy(lastReportGeneratedAt = timestamp))
            }
        }
    }

    fun upsertEntry(entry: Entry) {
        val normalizedDate = normalizeDate(entry.date)
        val calendar = Calendar.getInstance().apply { timeInMillis = normalizedDate }
        val month = calendar.get(Calendar.MONTH)
        val year = calendar.get(Calendar.YEAR)
        val quarter = (month / 3) + 1
        
        val updatedEntry = entry.copy(date = normalizedDate, quarter = quarter, year = year)
        
        viewModelScope.launch {
            if (entry.id == 0) {
                repository.insertEntry(updatedEntry)
                showMessage("Eintrag gespeichert")
            } else {
                repository.updateEntry(updatedEntry)
                showMessage("Änderungen gespeichert")
            }
        }
    }

    fun deleteEntry(id: Int) {
        viewModelScope.launch {
            repository.deleteEntry(id)
        }
    }

    suspend fun getEntryById(id: Int): Entry? {
        return repository.getEntryById(id)
    }

    suspend fun hasKmEntryOnDate(date: Long, excludeId: Int = -1): Boolean {
        return repository.hasKmEntryOnDate(normalizeDate(date), excludeId)
    }

    private fun normalizeDate(timeInMillis: Long): Long {
        return Calendar.getInstance().apply {
            this.timeInMillis = timeInMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun getCurrentQuarter(): Int {
        return (Calendar.getInstance().get(Calendar.MONTH) / 3) + 1
    }
}
