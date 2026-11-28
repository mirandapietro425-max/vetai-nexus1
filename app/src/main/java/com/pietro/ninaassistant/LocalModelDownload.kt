package com.pietro.ninaassistant

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import java.io.File

data class ModelDownloadStatus(
    val message: String,
    val progressPercent: Int,
    val ready: Boolean,
    val active: Boolean
)

/**
 * Baixa o GGUF para armazenamento privado externo do app.
 * "ready" significa apenas arquivo completo; inferência depende do runtime llama.cpp.
 */
class LocalModelDownload(context: Context) {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val prefs = appContext.getSharedPreferences("nina_model_download", Context.MODE_PRIVATE)
    private val minimumExpectedBytes = 600_000_000L

    fun modelFile(): File? {
        val folder = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return null
        return File(folder, LocalModelPlan.MODEL_FILE)
    }

    fun start(): String {
        val target = modelFile()
            ?: return "O Android não disponibilizou a pasta privada para guardar o modelo."
        if (target.exists() && target.length() >= minimumExpectedBytes) {
            return "O arquivo do modelo já está neste aparelho."
        }

        val oldId = prefs.getLong("download_id", -1L)
        if (oldId != -1L) {
            val old = query(oldId)
            if (old != null && (old.status == DownloadManager.STATUS_RUNNING ||
                    old.status == DownloadManager.STATUS_PENDING ||
                    old.status == DownloadManager.STATUS_PAUSED)) {
                return "O download do modelo já está em andamento."
            }
        }

        return try {
            target.parentFile?.mkdirs()
            if (target.exists()) target.delete()
            val request = DownloadManager.Request(Uri.parse(LocalModelPlan.SOURCE_URL))
                .setTitle("Baixando o cérebro da Nina")
                .setDescription("Qwen3 0.6B • aproximadamente 639 MB • somente Wi-Fi")
                .setMimeType("application/octet-stream")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(false)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(
                    appContext,
                    Environment.DIRECTORY_DOWNLOADS,
                    LocalModelPlan.MODEL_FILE
                )
            val id = manager.enqueue(request)
            prefs.edit().putLong("download_id", id).apply()
            "Download iniciado. Para evitar gastar teu pacote de dados, ele usa somente uma conexão não tarifada, normalmente Wi-Fi."
        } catch (_: Exception) {
            "Não consegui iniciar o download. Verifica a conexão Wi-Fi e o espaço livre."
        }
    }

    fun status(): ModelDownloadStatus {
        val file = modelFile()
        val id = prefs.getLong("download_id", -1L)
        if (file != null && file.exists() && file.length() >= minimumExpectedBytes) {
            return ModelDownloadStatus("Arquivo baixado (" + file.length() / 1_000_000 + " MB). Runtime ainda não conectado.", 100, true, false)
        }
        if (id == -1L) return ModelDownloadStatus("Modelo ainda não baixado.", 0, false, false)

        val row = query(id)
            ?: return ModelDownloadStatus("Download não encontrado. Podes iniciar novamente.", 0, false, false)
        val downloaded = row.bytesDownloaded.coerceAtLeast(0L)
        val total = row.totalBytes.coerceAtLeast(0L)
        val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0

        return when (row.status) {
            DownloadManager.STATUS_PENDING -> ModelDownloadStatus("Download aguardando Wi-Fi ou início do Android…", percent, false, true)
            DownloadManager.STATUS_RUNNING -> ModelDownloadStatus("Baixando modelo: " + percent + "% (" + downloaded / 1_000_000 + " MB)", percent, false, true)
            DownloadManager.STATUS_PAUSED -> ModelDownloadStatus("Download pausado. O Android pode estar aguardando uma conexão Wi-Fi.", percent, false, true)
            DownloadManager.STATUS_SUCCESSFUL -> {
                val size = file?.takeIf { it.exists() }?.length() ?: 0L
                if (size >= minimumExpectedBytes) ModelDownloadStatus("Arquivo baixado (" + size / 1_000_000 + " MB). Runtime ainda não conectado.", 100, true, false)
                else ModelDownloadStatus("O Android informou conclusão, mas o arquivo está ausente ou incompleto. Inicia novamente.", percent, false, false)
            }
            DownloadManager.STATUS_FAILED -> ModelDownloadStatus("Download falhou (código " + row.reason + "). Tenta novamente.", percent, false, false)
            else -> ModelDownloadStatus("Estado do download indisponível.", percent, false, false)
        }
    }

    private data class DownloadRow(val status: Int, val reason: Int, val bytesDownloaded: Long, val totalBytes: Long)

    private fun query(id: Long): DownloadRow? {
        val cursor: Cursor = manager.query(DownloadManager.Query().setFilterById(id)) ?: return null
        cursor.use {
            if (!it.moveToFirst()) return null
            fun long(name: String): Long = it.getLong(it.getColumnIndexOrThrow(name))
            return DownloadRow(
                long(DownloadManager.COLUMN_STATUS).toInt(),
                long(DownloadManager.COLUMN_REASON).toInt(),
                long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
                long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            )
        }
    }
}