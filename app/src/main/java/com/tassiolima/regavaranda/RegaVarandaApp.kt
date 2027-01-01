package com.tassiolima.regavaranda

import android.app.Application
import com.tassiolima.regavaranda.di.ServiceLocator
import kotlinx.coroutines.launch

class RegaVarandaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Processo novo: nenhuma análise pode estar em andamento, então as marcadas assim ficaram presas.
        ServiceLocator.appScope.launch {
            runCatching { ServiceLocator.plantPhotoRepository(this@RegaVarandaApp).failInterruptedAnalyses() }
        }
    }
}
