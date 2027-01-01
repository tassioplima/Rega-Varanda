package com.tassiolima.regavaranda.ui.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tassiolima.regavaranda.data.model.AiProvider
import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.data.model.SunSpot
import com.tassiolima.regavaranda.data.model.ThemeMode
import com.tassiolima.regavaranda.data.repository.VarandaSettings
import com.tassiolima.regavaranda.ui.components.AppCard
import com.tassiolima.regavaranda.ui.components.ButtonLabel
import com.tassiolima.regavaranda.ui.components.ChipChoice
import com.tassiolima.regavaranda.ui.components.DayNightSwitch
import com.tassiolima.regavaranda.ui.components.LabeledRow
import com.tassiolima.regavaranda.ui.components.SectionCard
import com.tassiolima.regavaranda.ui.components.SupportingText
import com.tassiolima.regavaranda.util.BackgroundReliabilityHelper
import com.tassiolima.regavaranda.util.ImageUtils
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VarandaSettingsScreen(
    bottomBar: @Composable () -> Unit,
    onOpenCompass: () -> Unit,
    pickedOrientationName: String?,
    onPickedOrientationConsumed: () -> Unit,
    viewModel: VarandaSettingsViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsState()
    // Só a primeira leitura preenche o campo: refazer a cada gravação trocaria "5," por "5.0" ao digitar.
    var manualHoursText by remember(settings != null) {
        mutableStateOf(settings?.manualSunHoursOverride?.toString()?.removeSuffix(".0")?.replace('.', ',') ?: "")
    }
    var selectedProvider by remember { mutableStateOf(viewModel.getSelectedProvider()) }
    var apiKeyText by remember(selectedProvider) { mutableStateOf(viewModel.getApiKey(selectedProvider) ?: "") }
    var apiKeyVisible by remember { mutableStateOf(false) }
    val isExporting by viewModel.isExporting.collectAsState()
    val backupFile by viewModel.backupFile.collectAsState()
    val exportError by viewModel.exportError.collectAsState()
    val isImporting by viewModel.isImporting.collectAsState()
    val importResult by viewModel.importResult.collectAsState()
    val importError by viewModel.importError.collectAsState()
    val isReclassifying by viewModel.isReclassifying.collectAsState()
    val reclassifyProgress by viewModel.reclassifyProgress.collectAsState()
    val reclassifyResult by viewModel.reclassifyResult.collectAsState()
    val reclassifyError by viewModel.reclassifyError.collectAsState()
    val context = LocalContext.current

    // Reavalia ao voltar da tela de configurações do sistema (o usuário pode ter concedido
    // a isenção de bateria lá e voltado para o app).
    var batteryExempt by remember { mutableStateOf(BackgroundReliabilityHelper.isIgnoringBatteryOptimizations(context)) }
    var notificationsEnabled by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
                batteryExempt = BackgroundReliabilityHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::enableAutoBackup)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importBackup(it) }
    }

    // Qual lugar pediu a bússola; nulo é a varanda principal. Salvável porque a bússola abre em outra tela.
    var compassPlace by rememberSaveable { mutableStateOf<String?>(null) }
    val places by viewModel.places.collectAsState()
    LaunchedEffect(pickedOrientationName) {
        pickedOrientationName?.let { name ->
            Orientation.entries.firstOrNull { it.name == name }?.let { viewModel.setPickedOrientation(compassPlace, it) }
            onPickedOrientationConsumed()
        }
    }

    LaunchedEffect(backupFile) {
        backupFile?.let { file ->
            val uri = ImageUtils.uriForFile(context, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartilhar backup"))
            viewModel.onBackupShared()
        }
    }

    val themeMode = settings?.themeMode ?: ThemeMode.SYSTEM
    // Vem do tema já aplicado: as configurações chegam um instante depois e o botão mudaria sozinho ao abrir a tela.
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Scaffold(bottomBar = bottomBar) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentPadding = PaddingValues(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ajustes", style = MaterialTheme.typography.headlineMedium)
                    DayNightSwitch(isNight = isDark, onChange = { viewModel.setThemeMode(ThemeMode.fixed(dark = it)) })
                }
            }

            item {
                SectionCard(
                    title = "Sol da varanda",
                    description = "Para qual direção a varanda principal está virada? Vale para as plantas sem lugar e " +
                        "para os lugares sem direção."
                ) {
                    SunSpotEditor(settings?.mainSpot ?: SunSpot(), viewModel::setMainSpot) {
                        compassPlace = null
                        onOpenCompass()
                    }
                    OutlinedTextField(
                        value = manualHoursText,
                        onValueChange = { value ->
                            manualHoursText = value.filter { it.isDigit() || it == '.' || it == ',' }
                            viewModel.setManualSunHours(manualHoursText.replace(',', '.').toFloatOrNull())
                        },
                        label = { Text("Horas de sol direto (opcional)") },
                        supportingText = { Text("Se você já mediu num dia de céu limpo, este valor vale mais que a direção.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                PlacesCard(
                    places = places,
                    latitude = settings?.lastLat,
                    onChange = viewModel::setPlace,
                    onRemove = viewModel::removePlace,
                    onOpenCompass = { place ->
                        compassPlace = place
                        onOpenCompass()
                    }
                )
            }

            item {
                SectionCard(
                    title = "Lembretes",
                    description = "O da manhã avisa tudo o que precisa de água. O da tarde só reforça as plantas que " +
                        "pedem mais de uma rega no dia."
                ) {
                    ReminderTimeRow("Manhã", settings?.morningReminderMinutes, viewModel::setMorningReminder)
                    ReminderTimeRow("Tarde", settings?.eveningReminderMinutes, viewModel::setEveningReminder)
                    if (!notificationsEnabled) {
                        SupportingText("As notificações do app estão desligadas.", color = MaterialTheme.colorScheme.error)
                        Button(
                            onClick = { BackgroundReliabilityHelper.openNotificationSettings(context) },
                            modifier = Modifier.fillMaxWidth()
                        ) { ButtonLabel(Icons.Filled.Notifications, "Ativar notificações") }
                    }
                    if (batteryExempt) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            SupportingText("Liberados em segundo plano: chegam mesmo com o app fechado.")
                        }
                    } else {
                        SupportingText("O Android pode encerrar o app antes do lembrete. Libere o segundo plano para ele chegar.")
                        Button(
                            onClick = { BackgroundReliabilityHelper.requestIgnoreBatteryOptimizations(context) },
                            modifier = Modifier.fillMaxWidth()
                        ) { ButtonLabel(Icons.Filled.BatteryAlert, "Permitir em segundo plano") }
                        if (BackgroundReliabilityHelper.isXiaomi()) {
                            SupportingText("Em aparelhos Xiaomi, ative também o início automático do Rega Varanda.")
                            OutlinedButton(
                                onClick = { BackgroundReliabilityHelper.openXiaomiAutoStartSettings(context) },
                                modifier = Modifier.fillMaxWidth()
                            ) { ButtonLabel(Icons.Filled.RocketLaunch, "Abrir início automático") }
                        }
                    }
                }
            }

            item {
                AppCard {
                    LabeledRow(title = "Tema igual ao do celular", description = "Muda junto com o tema do Android.") {
                        Switch(
                            checked = themeMode == ThemeMode.SYSTEM,
                            // Ao desligar, fica o tema que já está na tela.
                            onCheckedChange = { viewModel.setThemeMode(if (it) ThemeMode.SYSTEM else ThemeMode.fixed(isDark)) }
                        )
                    }
                }
            }

            item {
                SectionCard(
                    title = "Análise de fotos com IA",
                    description = "A chave fica criptografada neste aparelho e só é usada para falar direto com o " +
                        "provedor escolhido. Gere a sua em ${selectedProvider.consoleUrl}."
                ) {
                    ChipChoice(AiProvider.entries, selectedProvider, label = { it.label }) { provider ->
                        selectedProvider = provider
                        viewModel.setSelectedProvider(provider)
                    }
                    OutlinedTextField(
                        value = apiKeyText,
                        onValueChange = { value ->
                            apiKeyText = value
                            viewModel.setApiKey(selectedProvider, value)
                        },
                        label = { Text(selectedProvider.keyHint) },
                        singleLine = true,
                        visualTransformation = if (apiKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { apiKeyVisible = !apiKeyVisible }) {
                                Icon(
                                    if (apiKeyVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (apiKeyVisible) "Ocultar chave" else "Mostrar chave"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    SupportingText(
                        "Reclassificar reanalisa a última foto de cada planta para atualizar tipo, espécie e intervalo de rega."
                    )
                    BusyButton(
                        icon = Icons.Filled.AutoAwesome,
                        text = reclassifyProgress?.let { (done, total) -> "Reclassificando $done de $total" }
                            ?: "Reclassificar plantas",
                        busy = isReclassifying,
                        onClick = viewModel::reclassifyExistingPlants
                    )
                    reclassifyResult?.let { count ->
                        ResultText(
                            if (count > 0) "Plantas reclassificadas: $count." else "Nenhuma planta foi reclassificada."
                        )
                    }
                    reclassifyError?.let { ResultText(it, isError = true) }
                }
            }

            item {
                SectionCard(
                    title = "Backup",
                    description = "Salva plantas, fotos, regas e conversas num arquivo .zip. Importar soma ao que " +
                        "você já tem, sem apagar nada."
                ) {
                    LabeledRow(title = "Backup automático", description = autoBackupStatus(settings)) {
                        Switch(
                            checked = settings?.autoBackupFolder != null,
                            onCheckedChange = { if (it) folderLauncher.launch(null) else viewModel.disableAutoBackup() }
                        )
                    }
                    BusyButton(Icons.Filled.Save, "Exportar backup", isExporting, viewModel::exportBackup)
                    exportError?.let { ResultText(it, isError = true) }
                    BusyButton(Icons.Filled.FileUpload, "Importar backup", isImporting) {
                        importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                    }
                    importResult?.let { result ->
                        ResultText(
                            "Importado. Plantas: ${result.plantsImported}, fotos: ${result.photosImported}, " +
                                "mensagens: ${result.chatMessagesImported}, regas: ${result.wateringLogImported}."
                        )
                    }
                    importError?.let { ResultText(it, isError = true) }
                }
            }
        }
    }
}

private fun autoBackupStatus(settings: VarandaSettings?): String = when {
    settings?.autoBackupFolder == null -> "Uma vez por semana, numa pasta que você escolhe. Guarda os 4 mais recentes."
    settings.autoBackupFailed -> "O último não funcionou. Desligue e escolha a pasta de novo."
    settings.lastAutoBackupAt == null -> "Ligado. O primeiro está sendo criado."
    else -> "Último em " + DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.forLanguageTag("pt-BR"))
        .format(Date(settings.lastAutoBackupAt)) + "."
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimeRow(title: String, minutes: Int?, onChange: (Int) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    LabeledRow(title = title) {
        FilledTonalButton(onClick = { showPicker = true }, enabled = minutes != null) {
            Text(minutes?.let { "%02d:%02d".format(it / 60, it % 60) } ?: "")
        }
    }
    if (showPicker && minutes != null) {
        val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Lembrete: ${title.lowercase()}") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(state.hour * 60 + state.minute)
                    showPicker = false
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun BusyButton(icon: ImageVector, text: String, busy: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(text, modifier = Modifier.padding(start = 8.dp))
        } else {
            ButtonLabel(icon, text)
        }
    }
}

@Composable
private fun ResultText(text: String, isError: Boolean = false) {
    SupportingText(text, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
}
