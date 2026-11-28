package com.pietro.ninaassistant

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import android.provider.Settings

data class UsageInsight(
    val appName: String,
    val packageName: String,
    val category: String,
    val minutes: Long
)

/**
 * Relatório local e agregado de tempo em primeiro plano.
 * Não lê telas, mensagens, notificações, teclas ou conteúdo dos aplicativos.
 */
class UsageInsights(private val context: Context) {
    fun hasAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun settingsIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun lastSevenDays(limit: Int = 100): List<UsageInsight> {
        if (!hasAccess()) return emptyList()
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val start = end - 7L * 24L * 60L * 60L * 1000L
        val stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
            ?: return emptyList()

        return stats
            .filter { it.packageName != context.packageName && it.totalTimeInForeground > 0L }
            .groupBy { it.packageName }
            .map { (packageName, entries) ->
                val foreground = entries.sumOf { it.totalTimeInForeground }
                UsageInsight(
                    appName = appLabel(packageName),
                    packageName = packageName,
                    category = categoryFor(packageName),
                    minutes = foreground / 60_000L
                )
            }
            .filter { it.minutes > 0L }
            .sortedByDescending { it.minutes }
            .take(limit)
    }

    fun assistantSummary(): String {
        if (!hasAccess()) return "Ainda não tenho autorização para analisar o tempo de uso dos aplicativos."
        val rows = lastSevenDays(100)
        if (rows.isEmpty()) return "Ainda não há dados suficientes de uso para montar um resumo."
        val categories = rows.groupBy { it.category }
            .map { (name, items) -> name to items.sumOf { it.minutes } }
            .sortedByDescending { it.second }
            .take(4)
            .joinToString(", ") { (name, minutes) -> "$name: ${minutes / 60}h ${minutes % 60}min" }
        val apps = rows.take(5)
            .joinToString("; ") { "${it.appName}: ${it.minutes / 60}h ${it.minutes % 60}min" }
        return "Resumo local dos últimos 7 dias. Categorias com mais tempo: $categories. Aplicativos mais usados: $apps. Isso indica tempo de tela, não necessariamente preferência ou interesse pessoal."
    }

    private fun appLabel(packageName: String): String {
        return try {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.').take(24)
        }
    }

    private fun categoryFor(packageName: String): String {
        val p = packageName.lowercase()
        return when {
            listOf("instagram", "tiktok", "facebook", "snapchat", "discord", "whatsapp",
                "telegram", "twitter", "x.android").any { p.contains(it) } -> "Social"
            listOf("youtube", "netflix", "spotify", "twitch", "primevideo", "video").any { p.contains(it) } -> "Vídeo/áudio"
            listOf("game", "roblox", "minecraft", "supercell", "pubg", "freefire").any { p.contains(it) } -> "Jogos"
            listOf("duolingo", "khan", "classroom", "education", "coursera", "school").any { p.contains(it) } -> "Estudo"
            listOf("docs", "drive", "office", "notion", "calendar", "gmail").any { p.contains(it) } -> "Produtividade"
            listOf("chrome", "browser", "firefox", "opera").any { p.contains(it) } -> "Navegação"
            else -> "Outros"
        }
    }
}
