package com.swim.abrechnung.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.swim.abrechnung.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel, navController: NavController) {
    val message by viewModel.message.collectAsState()
    val lastBackup by viewModel.lastBackup.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmImport by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) viewModel.exportBackup(uri) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.importBackup(uri) }

    LaunchedEffect(message) {
        val msg = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg.text, duration = SnackbarDuration.Short)
        viewModel.clearMessage(msg)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Zurück")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SettingsButton(
                text = "Profil bearbeiten",
                subText = "Name, Adresse, IBAN, Unterschrift",
                icon = Icons.Default.AccountCircle
            ) {
                navController.navigate("profile_edit")
            }

            SettingsButton(
                text = "Abrechnungssätze & Status",
                subText = "€/Std, €/km, Trainer-Qualifikation",
                icon = Icons.Default.Settings
            ) {
                navController.navigate("rates_edit")
            }

            Text(
                "Datensicherung",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                "Die Daten liegen nur auf diesem Gerät. Speichere regelmäßig eine Sicherung, " +
                    "z. B. in deiner Cloud oder per Mail – vor allem vor einem Handywechsel.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val lastText = if (lastBackup > 0L) {
                "Letzte Sicherung: " + SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMAN).format(Date(lastBackup))
            } else {
                "Noch keine Sicherung erstellt"
            }

            SettingsButton(
                text = "Daten exportieren",
                subText = lastText,
                icon = Icons.Default.Share
            ) {
                exportLauncher.launch(viewModel.backupFileName())
            }

            SettingsButton(
                text = "Daten importieren",
                subText = "Sicherung einspielen (ersetzt die aktuellen Daten)",
                icon = Icons.Default.Refresh
            ) {
                confirmImport = true
            }
        }
    }

    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text("Sicherung einspielen?") },
            text = {
                Text(
                    "Alle Einträge und das Profil auf diesem Gerät werden durch den Inhalt der Sicherung ersetzt. " +
                        "Das lässt sich nicht rückgängig machen."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmImport = false
                    importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                }) { Text("Datei wählen") }
            },
            dismissButton = {
                TextButton(onClick = { confirmImport = false }) { Text("Abbrechen") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsButton(text: String, subText: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        ListItem(
            headlineContent = { Text(text, style = MaterialTheme.typography.titleMedium) },
            supportingContent = { Text(subText) },
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        )
    }
}
