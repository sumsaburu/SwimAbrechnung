package com.swim.abrechnung.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.swim.abrechnung.data.Entry
import com.swim.abrechnung.utils.TimeUtils
import com.swim.abrechnung.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

private const val ROLE_KR = "Kampfrichter"
private const val ROLE_B = "Betreuer"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryFormScreen(
    viewModel: MainViewModel,
    navController: NavController,
    type: String, // "Trainer" oder "Wettkampf"
    entryId: Int = -1
) {
    val context = LocalContext.current
    val isEditing = entryId != -1
    val isTraining = type == "Trainer"
    val profile by viewModel.userProfile.collectAsState(initial = null)

    var date by remember { mutableStateOf(System.currentTimeMillis()) }
    var startTime by remember { mutableStateOf("08:00") }
    var endTime by remember { mutableStateOf("12:00") }
    var competitionName by remember { mutableStateOf("") }
    var role by remember { mutableStateOf<String?>(null) }
    var hours by remember { mutableStateOf("") }
    var kilometers by remember { mutableStateOf("") }
    var locationOrRoute by remember { mutableStateOf("") }

    var kmEnabled by remember { mutableStateOf(true) }
    var existingEntry by remember { mutableStateOf<Entry?>(null) }
    var prefilled by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }

    val dateFormatter = remember { SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN) }

    // Bearbeiten: vorhandenen Eintrag laden; neues Training: mit dem letzten Training vorbelegen
    LaunchedEffect(entryId) {
        if (isEditing) {
            viewModel.getEntryById(entryId)?.let { entry ->
                existingEntry = entry
                date = entry.date
                startTime = entry.startTime.ifBlank { "08:00" }
                endTime = entry.endTime.ifBlank { "12:00" }
                competitionName = entry.competitionName
                role = when {
                    entry.isKampfrichter -> ROLE_KR
                    entry.isBetreuer -> ROLE_B
                    else -> null
                }
                hours = if (entry.value > 0) TimeUtils.formatNumber(entry.value) else ""
                kilometers = if (entry.kilometers > 0) TimeUtils.formatNumber(entry.kilometers) else ""
                locationOrRoute = entry.locationOrRoute
            }
        } else if (isTraining) {
            viewModel.getLastTraining()?.let { last ->
                hours = if (last.value > 0) TimeUtils.formatNumber(last.value) else ""
                locationOrRoute = last.locationOrRoute
                prefilled = true
            }
        }
    }

    // Kilometer nur einmal pro Tag
    LaunchedEffect(date) {
        kmEnabled = !viewModel.hasKmEntryOnDate(date, entryId)
    }
    val kmLocked = !kmEnabled && !(isEditing && (existingEntry?.kilometers ?: 0.0) > 0.0)

    fun parse(s: String) = s.replace(",", ".").toDoubleOrNull() ?: 0.0

    val hoursValue = parse(hours)
    val kmValue = if (kmLocked) 0.0 else parse(kilometers)
    val compHours = TimeUtils.calculateDurationMinutes(startTime, endTime) / 60.0

    val hoursError = isTraining && hoursValue <= 0.0
    val nameError = !isTraining && competitionName.isBlank()
    val roleError = !isTraining && role == null
    val hasErrors = hoursError || nameError || roleError

    // Live-Vorschau mit den eigenen Saetzen
    val preview: String? = profile?.let { p ->
        if (isTraining) {
            "${TimeUtils.formatNumber(hoursValue)} Std. × ${euro(p.rateTrainer)} = ${euro(hoursValue * p.rateTrainer)}"
        } else {
            val rate = if (role == ROLE_B) p.rateBetreuer else p.rateKampfrichter
            val total = compHours * rate + kmValue * p.rateKm
            val kmPart = if (kmValue > 0) " + ${TimeUtils.formatNumber(kmValue)} km" else ""
            "${TimeUtils.formatNumber(compHours)} Std.$kmPart = ${euro(total)}"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            isEditing -> "Eintrag bearbeiten"
                            isTraining -> "Neues Training"
                            else -> "Neuer Wettkampf"
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Zurück")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (prefilled) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        "Vorbelegt mit deinem letzten Training – nur noch prüfen.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Datum
            OutlinedCard(
                onClick = {
                    val cal = Calendar.getInstance().apply { timeInMillis = date }
                    DatePickerDialog(
                        context,
                        { _, y, m, d ->
                            date = Calendar.getInstance().apply {
                                set(y, m, d, 0, 0, 0)
                                set(Calendar.MILLISECOND, 0)
                            }.timeInMillis
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    ).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DateRange, contentDescription = null)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Datum", style = MaterialTheme.typography.labelMedium)
                        Text(dateFormatter.format(Date(date)), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            if (isTraining) {
                OutlinedTextField(
                    value = hours,
                    onValueChange = { hours = it },
                    label = { Text("Stunden") },
                    isError = showErrors && hoursError,
                    supportingText = if (showErrors && hoursError) {
                        { Text("Bitte die Anzahl der Stunden eintragen.") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = locationOrRoute,
                    onValueChange = { locationOrRoute = it },
                    label = { Text("Ort / Trainingsgruppe") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = competitionName,
                    onValueChange = { competitionName = it },
                    label = { Text("Name des Wettkampfs") },
                    isError = showErrors && nameError,
                    supportingText = if (showErrors && nameError) {
                        { Text("Bitte den Namen des Wettkampfs eintragen.") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Rolle",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (showErrors && roleError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RoleSelector(
                        selected = role,
                        isError = showErrors && roleError,
                        onSelect = { role = it }
                    )
                    if (showErrors && roleError) {
                        Text(
                            "Bitte Kampfrichter oder Betreuer wählen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TimeField("Von", startTime, Modifier.weight(1f)) {
                        val p = startTime.split(":")
                        TimePickerDialog(context, { _, h, m -> startTime = String.format(Locale.GERMAN, "%02d:%02d", h, m) },
                            p.getOrNull(0)?.toIntOrNull() ?: 8, p.getOrNull(1)?.toIntOrNull() ?: 0, true).show()
                    }
                    TimeField("Bis", endTime, Modifier.weight(1f)) {
                        val p = endTime.split(":")
                        TimePickerDialog(context, { _, h, m -> endTime = String.format(Locale.GERMAN, "%02d:%02d", h, m) },
                            p.getOrNull(0)?.toIntOrNull() ?: 12, p.getOrNull(1)?.toIntOrNull() ?: 0, true).show()
                    }
                }

                OutlinedTextField(
                    value = if (kmLocked) "" else kilometers,
                    onValueChange = { kilometers = it },
                    label = { Text("Gefahrene Kilometer") },
                    enabled = !kmLocked,
                    supportingText = if (kmLocked) {
                        { Text("Für diesen Tag wurden bereits Kilometer erfasst.") }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (preview != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text("Ergibt ", style = MaterialTheme.typography.bodyMedium)
                        Text(preview, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    if (hasErrors) {
                        showErrors = true
                        return@Button
                    }
                    viewModel.upsertEntry(
                        Entry(
                            id = if (isEditing) entryId else 0,
                            category = type,
                            date = date,
                            startTime = if (isTraining) "" else startTime,
                            endTime = if (isTraining) "" else endTime,
                            competitionName = if (isTraining) "" else competitionName.trim(),
                            isKampfrichter = !isTraining && role == ROLE_KR,
                            isBetreuer = !isTraining && role == ROLE_B,
                            value = if (isTraining) hoursValue else 0.0,
                            kilometers = if (isTraining) 0.0 else kmValue,
                            locationOrRoute = locationOrRoute.trim(),
                            quarter = 0, // wird im ViewModel berechnet
                            year = 0
                        )
                    )
                    navController.popBackStack()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(if (isEditing) "Änderungen speichern" else "Speichern")
            }

            if (isEditing) {
                TextButton(
                    onClick = {
                        existingEntry?.let { viewModel.deleteEntryWithUndo(it) }
                        navController.popBackStack()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eintrag löschen")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/** Entweder-oder-Auswahl der Rolle (man ist nie gleichzeitig Kampfrichter und Betreuer). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoleSelector(selected: String?, isError: Boolean, onSelect: (String) -> Unit) {
    val borderColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
    Surface(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, borderColor),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.height(48.dp)) {
            listOf(ROLE_KR, ROLE_B).forEachIndexed { index, r ->
                val isSelected = selected == r
                Surface(
                    onClick = { onSelect(r) },
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            if (isSelected) "✓ $r" else r,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                if (index == 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .padding(vertical = 0.dp)
                    ) {
                        Surface(color = borderColor, modifier = Modifier.fillMaxSize()) {}
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeField(label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun euro(value: Double): String = String.format(Locale.GERMAN, "%.2f €", value)
