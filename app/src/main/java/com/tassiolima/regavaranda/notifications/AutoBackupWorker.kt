package com.tassiolima.regavaranda.notifications

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tassiolima.regavaranda.di.ServiceLocator
import com.tassiolima.regavaranda.util.BackupManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Grava um backup por semana na pasta que o usuário escolheu, mantendo só os mais recentes. */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settingsRepo = ServiceLocator.settingsRepository(applicationContext)
        val folder = settingsRepo.settingsFlow.first().autoBackupFolder ?: return Result.success()
        return try {
            val zip = BackupManager.exportBackup(applicationContext)
            try {
                withContext(Dispatchers.IO) { copyToFolder(zip, Uri.parse(folder)) }
            } finally {
                zip.delete()
            }
            settingsRepo.setAutoBackupResult(succeededAt = System.currentTimeMillis())
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (runAttemptCount < MAX_RETRIES) return Result.retry()
            settingsRepo.setAutoBackupResult(succeededAt = null)
            Result.success() // Sucesso para o WorkManager manter a próxima semana agendada.
        }
    }

    private fun copyToFolder(zip: File, folderUri: Uri) {
        val folder = DocumentFile.fromTreeUri(applicationContext, folderUri)
            ?.takeIf { it.canWrite() }
            ?: throw IOException("Sem acesso à pasta de backup")
        val name = PREFIX + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")) + ".zip"
        val target = folder.createFile("application/zip", name) ?: throw IOException("Não foi possível criar o arquivo")
        try {
            val output = applicationContext.contentResolver.openOutputStream(target.uri)
                ?: throw IOException("Não foi possível gravar o backup")
            output.use { out -> zip.inputStream().use { it.copyTo(out) } }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        // Só depois de gravar o novo, e só arquivos criados por este backup automático.
        backupsToDelete(folder.listFiles().mapNotNull { it.name }).forEach { folder.findFile(it)?.delete() }
    }

    companion object {
        private const val WORK_NAME = "auto_backup"
        private const val MAX_RETRIES = 2
        private const val KEEP = 4
        const val PREFIX = "regavaranda_auto_"

        fun backupsToDelete(names: List<String>): List<String> =
            names.filter { it.startsWith(PREFIX) && it.endsWith(".zip") }.sortedDescending().drop(KEEP)

        /** O primeiro backup sai logo, para o usuário ver que funcionou. */
        fun start(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                PeriodicWorkRequestBuilder<AutoBackupWorker>(Duration.ofDays(7)).build()
            )
        }

        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
