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
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tassiolima.regavaranda.data.model.AiProvider
import com.tassiolima.regavaranda.data.model.Orientation
import com.tassiolima.regavaranda.ui.components.ButtonLabel
import com.tassiolima.regavaranda.ui.components.ChipChoice
import com.tassiolima.regavaranda.ui.components.OrientationPicker
import com.tassiolima.regavaranda.ui.components.SectionCard
import com.tassiolima.regavaranda.ui.components.SupportingText
import com.tassiolima.regavaranda.util.BackgroundReliabilityHelper
import com.tassiolima.regavaranda.util.ImageUtils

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
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryExempt = BackgroundReliabilityHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importBackup(it) }
    }

    LaunchedEffect(pickedOrientationName) {
        pickedOrientationName?.let { name ->
            Orientation.entries.firstOrNull { it.name == name }?.let(viewModel::setOrientation)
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

    Scaffold(bottomBar = bottomBar) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentPadding = PaddingValues(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text("Ajustes", style = MaterialTheme.typography.headlineMedium) }

            item {
                SectionCard(
                    title = "Sol da varanda",
                    description = "Para qual direção a varanda está virada? Isso define quanto sol direto ela recebe."
                ) {
                    OrientationPicker(settings?.orientation, viewModel::setOrientation, onOpenCompass)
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
                if (batteryExempt) {
                    SectionCard(title = "Lembretes") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            SupportingText("Liberados em segundo plano: chegam mesmo com o app fechado.")
                        }
                    }
                } else {
                    SectionCard(
                        title = "Lembretes",
                        description = "O Android pode encerrar o app antes do lembrete de rega. Libere o segundo " +
                            "plano para o aviso chegar com o app fechado."
                    ) {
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
