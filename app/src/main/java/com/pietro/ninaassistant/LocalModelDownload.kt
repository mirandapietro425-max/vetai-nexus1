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

/** Baixa o arquivo GGUF para a pasta privada do aplicativo; não inicia inferência. */
class LocalModelDownload(context: Context) {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val prefs = appContext.getSharedPreferences("nina_model_download", Context.MODE_PRIVATE)

    fun modelFile(): File {
        val folder = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(appContext.filesDir, "downloads")
        return File(folder, LocalModelPlan.MODEL_FILE)
    }

    fun start(): String {
        val target = modelFile()
        if (target.exists() && target.length() > 100_000_000L) {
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
            val request = DownloadManager.Request(Uri.parse(LocalModelPlan.SOURCE_URL))
                .setTitle("Baixando o cérebro da Nina")
                .setDescription("Modelo Qwen3 0.6B • aproximadamente 639 MB")
                .setMimeType("application/octet-stream")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(
                    appContext,
                    Environment.DIRECTORY_DOWNLOADS,
                    LocalModelPlan.MODEL_FILE
                )
            val id = manager.enqueue(request)
            prefs.edit().putLong("download_id", id).apply()
            "Download iniciado. O Android mostrará o andamento na notificação."
        } catch (_: Exception) {
            "Não consegui iniciar o download. Verifica a conexão e o espaço livre."
        }
    }

    fun status(): ModelDownloadStatus {
        val file = modelFile()
        if (file.exists() && file.length() > 100_000_000L) {
            return ModelDownloadStatus("Modelo baixado (${file.length() / 1_000_000} MB). Runtime ainda não conectado.", 100, false, false)
        }
        val id = prefs.getLong("download_id", -1L)
        if (id == -1L) return ModelDownloadStatus("Modelo ainda não baixado.", 0, false, false)
        val cursor = query(id) ?: return ModelDownloadStatus("Download não encontrado. Podes iniciar novamente.", 0, false, false)
        cursor.use {
            val status = it.status
            val downloaded = it.bytesDownloaded.coerceAtLeast(0L)
            val total = it.totalBytes.coerceAtLeast(0L)
            val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
            return when (status) {
                DownloadManager.STATUS_PENDING -> ModelDownloadStatus("Download aguardando início…", percent, false, true)
                DownloadManager.STATUS_RUNNING -> ModelDownloadStatus("Baixando modelo: $percent%", percent, false, true)
                DownloadManager.STATUS_PAUSED -> ModelDownloadStatus("Download pausado pelo Android.", percent, false, true)
                DownloadManager.STATUS_SUCCESSFUL -> ModelDownloadStatus("Download concluído. Runtime ainda não conectado.", 100, false, false)
                DownloadManager.STATUS_FAILED -> ModelDownloadStatus("Download falhou (código ${it.reason}). Tenta novamente.", percent, false, false)
                else -> ModelDownloadStatus("Estado do download indisponível.", percent, false, false)
            }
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
