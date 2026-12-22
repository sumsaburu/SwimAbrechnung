package com.swim.abrechnung.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.swim.abrechnung.data.UserProfile
import com.swim.abrechnung.viewmodel.MainViewModel
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(
    viewModel: MainViewModel,
    navController: NavController,
    isEditing: Boolean = false
) {
    val userProfile by viewModel.userProfile.collectAsState(initial = null)

    var fullName by remember { mutableStateOf("") }
    var street by remember { mutableStateOf("") }
    var houseNumber by remember { mutableStateOf("") }
    var zip by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var iban by remember { mutableStateOf("") }
    var bankName by remember { mutableStateOf("") }
    var signatureBase64 by remember { mutableStateOf<String?>(null) }

    val message by viewModel.message.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        val msg = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg.text, duration = SnackbarDuration.Short)
        viewModel.clearMessage(msg)
    }

    // Ersteinrichtung auf neuem Geraet: vorhandene Sicherung einspielen
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackup(uri) { hasProfile ->
                if (hasProfile) {
                    navController.navigate("home") { popUpTo("profile_setup") { inclusive = true } }
                }
            }
        }
    }

    LaunchedEffect(userProfile) {
        userProfile?.let {
            fullName = it.fullName
            street = it.street
            houseNumber = it.houseNumber
            zip = it.zip
            city = it.city
            iban = it.iban
            bankName = it.bankName
            signatureBase64 = it.signatureBase64
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEditing) "Profil bearbeiten" else "Profil einrichten") },
                navigationIcon = {
                    if (isEditing) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Zurück")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isEditing) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Neues Handy?", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Wenn du eine Sicherung aus der App hast, kannst du sie hier einspielen.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
                        }) { Text("Sicherung einspielen") }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Vollständiger Name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = street, onValueChange = { street = it }, label = { Text("Straße") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = houseNumber, onValueChange = { houseNumber = it }, label = { Text("Hausnummer") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = zip, onValueChange = { zip = it }, label = { Text("PLZ") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("Stadt") }, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = iban, onValueChange = { iban = it }, label = { Text("IBAN") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bankname") }, modifier = Modifier.fillMaxWidth())
            
            Spacer(modifier = Modifier.height(16.dp))
            Text("Unterschrift:", style = MaterialTheme.typography.titleMedium)
            
            SignatureField(
                signatureBase64 = signatureBase64,
                onSignatureChanged = { signatureBase64 = it }
            )

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = {
                    // Bestehendes Profil nur aktualisieren, damit Saetze, Trainerstatus
                    // und Berichtsdatum beim Bearbeiten erhalten bleiben
                    val base = userProfile ?: UserProfile(
                        fullName = "", street = "", houseNumber = "", zip = "",
                        city = "", iban = "", bankName = ""
                    )
                    viewModel.saveProfile(
                        base.copy(
                            fullName = fullName,
                            street = street,
                            houseNumber = houseNumber,
                            zip = zip,
                            city = city,
                            iban = iban,
                            bankName = bankName,
                            signatureBase64 = signatureBase64
                        )
                    )
                    if (!isEditing) {
                        navController.navigate("home") { popUpTo("profile_setup") { inclusive = true } }
                    } else {
                        navController.popBackStack()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Profil speichern")
            }
        }
    }
}

/**
 * Zeigt im Formular nur eine Vorschau der Unterschrift. Gezeichnet wird in einem
 * eigenen Dialog, damit das Formular normal scrollbar bleibt.
 */
@Composable
fun SignatureField(
    signatureBase64: String?,
    onSignatureChanged: (String?) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    val preview = remember(signatureBase64) { decodeSignature(signatureBase64) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline)
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            if (preview != null) {
                Image(
                    bitmap = preview,
                    contentDescription = "Gespeicherte Unterschrift",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                )
            } else {
                Text("Noch keine Unterschrift", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { showDialog = true }) {
                Text(if (signatureBase64 == null) "Unterschreiben" else "Neu unterschreiben")
            }
            if (signatureBase64 != null) {
                TextButton(onClick = { onSignatureChanged(null) }) {
                    Icon(Icons.Default.Clear, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Entfernen")
                }
            }
        }
        if (signatureBase64 != null) {
            Text("Wird mit „Profil speichern“ gespeichert.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }

    if (showDialog) {
        SignatureDialog(
            onDismiss = { showDialog = false },
            onConfirm = { base64 ->
                onSignatureChanged(base64)
                showDialog = false
            }
        )
    }
}

@Composable
private fun SignatureDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val paths = remember { mutableStateListOf<Path>() }
    var currentPath by remember { mutableStateOf<Path?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // Punkte auf die Zeichenflaeche begrenzen, damit kein Strich nach aussen laeuft
    fun clamp(o: Offset) = Offset(
        o.x.coerceIn(0f, canvasSize.width.toFloat()),
        o.y.coerceIn(0f, canvasSize.height.toFloat())
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth(0.95f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Bitte im weißen Feld unterschreiben", style = MaterialTheme.typography.titleMedium)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline)
                        .background(Color.White)
                        .clipToBounds()
                        .onGloballyPositioned { canvasSize = it.size }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val p = clamp(offset)
                                    currentPath = Path().apply { moveTo(p.x, p.y) }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val p = clamp(change.position)
                                    currentPath?.lineTo(p.x, p.y)
                                    val cp = currentPath
                                    currentPath = null
                                    currentPath = cp
                                },
                                onDragEnd = {
                                    currentPath?.let { paths.add(it) }
                                    currentPath = null
                                },
                                onDragCancel = {
                                    currentPath?.let { paths.add(it) }
                                    currentPath = null
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        paths.forEach { drawPath(path = it, color = Color.Black, style = stroke) }
                        currentPath?.let { drawPath(path = it, color = Color.Black, style = stroke) }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { paths.clear(); currentPath = null }) {
                        Text("Löschen")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) { Text("Abbrechen") }
                        Button(
                            enabled = paths.isNotEmpty(),
                            onClick = { captureSignature(paths, canvasSize)?.let(onConfirm) }
                        ) { Text("Übernehmen") }
                    }
                }
            }
        }
    }
}

private fun decodeSignature(base64: String?) = try {
    base64?.let {
        val bytes = Base64.decode(it, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
} catch (e: Exception) {
    null
}

/** Rendert die gezeichneten Pfade hochaufgeloest (4x) als PNG und gibt sie Base64-kodiert zurueck. */
private fun captureSignature(paths: List<Path>, canvasSize: IntSize): String? {
    if (paths.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) return null
    val scaleFactor = 4f
    val bitmap = Bitmap.createBitmap(
        (canvasSize.width * scaleFactor).toInt(),
        (canvasSize.height * scaleFactor).toInt(),
        Bitmap.Config.ARGB_8888
    )
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.scale(scaleFactor, scaleFactor)

    val paint = android.graphics.Paint().apply {
        color = android.graphics.Color.BLACK
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 6f
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
        isAntiAlias = true
        isFilterBitmap = true
    }
    paths.forEach { composePath -> canvas.drawPath(composePath.asAndroidPath(), paint) }

    val outputStream = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
    return Base64.encodeToString(outputStream.toByteArray(), Base64.DEFAULT)
}
