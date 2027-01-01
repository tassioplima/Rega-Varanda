package com.tassiolima.regavaranda

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tassiolima.regavaranda.di.ServiceLocator
import com.tassiolima.regavaranda.notifications.ReminderScheduler
import com.tassiolima.regavaranda.ui.navigation.RegaVarandaNavGraph
import com.tassiolima.regavaranda.ui.theme.RegaVarandaTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingPlantId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        ServiceLocator.appScope.launch {
            val settings = ServiceLocator.settingsRepository(applicationContext).settingsFlow.first()
            ReminderScheduler.schedule(applicationContext, settings)
        }
        // Só na abertura: ao girar a tela, o mesmo intent reabriria a planta da notificação.
        if (savedInstanceState == null) pendingPlantId = extractPlantId(intent)

        val themeFlow = ServiceLocator.settingsRepository(applicationContext).settingsFlow
            .map { it.themeMode }
            .distinctUntilChanged()
        setContent {
            // Espera a escolha de tema (leitura local, um instante) para não piscar na cor errada.
            val themeMode = themeFlow.collectAsState(initial = null).value ?: return@setContent
            val darkTheme = themeMode.isDark(isSystemInDarkTheme())
            // Os ícones das barras do sistema acompanham o tema do app, não o do celular.
            LaunchedEffect(darkTheme) {
                val transparent = Color.TRANSPARENT
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(transparent, transparent) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(NAV_SCRIM_LIGHT, NAV_SCRIM_DARK) { darkTheme }
                )
            }
            RegaVarandaTheme(darkTheme) {
                RegaVarandaNavGraph(
                    pendingPlantId = pendingPlantId,
                    onPendingPlantIdConsumed = { pendingPlantId = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingPlantId = extractPlantId(intent)
    }

    private fun extractPlantId(intent: Intent?): Long? =
        intent?.getLongExtra(EXTRA_PLANT_ID, -1L)?.takeIf { it > 0 }

    companion object {
        // Os mesmos tons que o enableEdgeToEdge() usa por padrão na navegação por botões.
        private val NAV_SCRIM_LIGHT = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        private val NAV_SCRIM_DARK = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

        /** Extra usado pelas notificações para abrir direto no card de uma planta específica. */
        const val EXTRA_PLANT_ID = "extra_plant_id"
    }
}
