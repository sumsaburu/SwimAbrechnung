package com.swim.abrechnung.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.swim.abrechnung.data.Entry
import com.swim.abrechnung.ui.theme.*
import com.swim.abrechnung.utils.PayCalculator
import com.swim.abrechnung.utils.PdfGenerator
import com.swim.abrechnung.utils.TimeUtils
import com.swim.abrechnung.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(viewModel: MainViewModel, navController: NavController) {
    val context = LocalContext.current
    val quarter by viewModel.selectedQuarter.collectAsState()
    val year by viewModel.selectedYear.collectAsState()
    val entries by viewModel.filteredEntries.collectAsState(initial = emptyList())
    val profile by viewModel.userProfile.collectAsState(initial = null)
    val lastReport by viewModel.lastReportForSelected.collectAsState(initial = 0L)
    val message by viewModel.message.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSheet by remember { mutableStateOf(false) }

    val dayFormat = remember { SimpleDateFormat("dd.MM.", Locale.GERMAN) }
    val monthFormat = remember { SimpleDateFormat("MMMM", Locale.GERMAN) }

    LaunchedEffect(message) {
        val msg = message ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = msg.text,
            actionLabel = if (msg.undoEntry != null) "Rückgängig" else null,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            msg.undoEntry?.let { viewModel.restoreEntry(it) }
        }
        viewModel.clearMessage(msg)
    }

    val summary = PayCalculator.summarize(entries, profile)
    val groups = entries.groupBy { monthFormat.format(Date(it.date)) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SwimAbrechnung") },
                actions = {
                    IconButton(onClick = { navController.navigate("settings") }) {
                        Icon(Icons.Default.Settings, contentDescription = "Einstellungen")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showSheet = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Eintrag") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Quartal waehlen
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { viewModel.stepQuarter(-1) }) {
                        Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Vorheriges Quartal")
                    }
                    Text("$quarter. Quartal $year", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { viewModel.stepQuarter(1) }) {
                        Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Nächstes Quartal")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (1..4).forEach { q ->
                        FilterChip(
                            selected = q == quarter,
                            onClick = { viewModel.setQuarter(q) },
                            label = {
                                Text("Q$q", modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Summenkarte
            item {
                SummaryCard(
                    euro = if (profile != null) "≈ " + formatEuro(summary.euro) else "–",
                    details = summaryLine(summary),
                    status = when {
                        entries.isEmpty() -> StatusChip("keine Einträge", Color.White.copy(alpha = 0.2f), MaterialTheme.colorScheme.onPrimary)
                        lastReport > 0 -> StatusChip("PDF erstellt " + dayFormat.format(Date(lastReport)), DoneContainer, OnDoneContainer)
                        else -> StatusChip("noch offen", CompContainer, OnCompContainer)
                    },
                    showPdf = entries.isNotEmpty(),
                    pdfLabel = if (lastReport > 0) "PDF erneut erstellen" else "PDF erstellen & senden",
                    onPdf = {
                        profile?.let { p ->
                            PdfGenerator.generateAndSendPdf(
                                context = context,
                                profile = p,
                                entries = entries,
                                quarter = quarter,
                                year = year,
                                onGenerated = { ts -> viewModel.markReportSent(quarter, year, ts) }
                            )
                        }
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (entries.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Noch nichts erfasst", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "In diesem Quartal gibt es keine Einträge.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = { showSheet = true }) {
                            Text("Ersten Eintrag anlegen")
                        }
                    }
                }
            }

            groups.forEach { (month, monthEntries) ->
                item(key = "header_$month") {
                    Text(
                        month.uppercase(Locale.GERMAN),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp)
                    )
                }
                items(monthEntries, key = { it.id }) { entry ->
                    EntryRow(entry, dayFormat) {
                        navController.navigate("entry_form/${entry.category}?entryId=${entry.id}")
                    }
                }
            }
        }
    }

    if (showSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showSheet = false }, sheetState = sheetState) {
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Was möchtest du erfassen?",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp, bottom = 4.dp)
                )
                SheetOption("T", "Training", "Vorbelegt mit deinem letzten Training", false) {
                    showSheet = false
                    navController.navigate("entry_form/Trainer")
                }
                SheetOption("W", "Wettkampf", "Als Kampfrichter oder Betreuer", true) {
                    showSheet = false
                    navController.navigate("entry_form/Wettkampf")
                }
            }
        }
    }
}

private data class StatusChip(val label: String, val bg: Color, val fg: Color)

@Composable
private fun SummaryCard(
    euro: String,
    details: String,
    status: StatusChip,
    showPdf: Boolean,
    pdfLabel: String,
    onPdf: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Voraussichtliche Auszahlung", style = MaterialTheme.typography.bodyMedium)
                Text(
                    status.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = status.fg,
                    modifier = Modifier
                        .background(status.bg, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Text(
                euro,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
            )
            Text(details, style = MaterialTheme.typography.bodyMedium)
            if (showPdf) {
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onPdf,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onPrimary,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text(pdfLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryRow(entry: Entry, dayFormat: SimpleDateFormat, onClick: () -> Unit) {
    val isTraining = entry.category == "Trainer"
    val badge = when {
        isTraining -> "T"
        PayCalculator.isKampfrichter(entry) -> "KR"
        else -> "B"
    }
    val title = if (isTraining) {
        if (entry.locationOrRoute.isNotBlank()) "Training · ${entry.locationOrRoute}" else "Training"
    } else {
        entry.competitionName
    }
    val subtitle = buildString {
        append(dayFormat.format(Date(entry.date)))
        if (!isTraining) {
            append(if (PayCalculator.isKampfrichter(entry)) " · Kampfrichter" else " · Betreuer")
            append(" · ${entry.startTime}–${entry.endTime}")
            if (entry.kilometers > 0) append(" · ${TimeUtils.formatNumber(entry.kilometers)} km")
        }
    }
    val hours = if (isTraining) entry.value else TimeUtils.calculateDurationMinutes(entry.startTime, entry.endTime) / 60.0

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            EntryBadge(badge, competition = !isTraining)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${TimeUtils.formatNumber(hours)} Std.", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun EntryBadge(text: String, competition: Boolean) {
    val bg = if (competition) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
    val fg = if (competition) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetOption(badge: String, title: String, subtitle: String, competition: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            EntryBadge(badge, competition)
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun formatEuro(value: Double): String =
    String.format(Locale.GERMAN, "%.2f €", value)

private fun summaryLine(s: PayCalculator.Summary): String {
    val parts = mutableListOf<String>()
    if (s.trainerHours > 0) parts.add("${TimeUtils.formatNumber(s.trainerHours)} Std. Training")
    if (s.competitionMinutes > 0) parts.add("${TimeUtils.formatNumber(s.competitionMinutes / 60.0)} Std. Wettkampf")
    if (s.kilometers > 0) parts.add("${TimeUtils.formatNumber(s.kilometers)} km")
    return if (parts.isEmpty()) "Noch keine Einsätze" else parts.joinToString(" · ")
}
