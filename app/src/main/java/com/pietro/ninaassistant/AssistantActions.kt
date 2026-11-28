package com.pietro.ninaassistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import java.text.Normalizer
import java.util.Locale

data class InstalledApp(val label: String, val packageName: String)

class AssistantActions(private val context: Context) {
    private fun fold(value: String): String = Normalizer.normalize(value.lowercase(Locale("pt", "BR")), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "").trim()

    fun installedApps(): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return context.packageManager.queryIntentActivities(intent, 0)
            .map { InstalledApp(it.loadLabel(context.packageManager).toString(), it.activityInfo.packageName) }
            .distinctBy { it.packageName }
            .sortedBy { fold(it.label) }
    }

    fun openApp(query: String): String {
        val wanted = fold(query).removePrefix("o ").removePrefix("a ").removePrefix("app ")
        val apps = installedApps()
        val app = apps.firstOrNull { fold(it.label) == wanted }
            ?: apps.firstOrNull { fold(it.label).contains(wanted) || wanted.contains(fold(it.label)) }
            ?: return "Não encontrei um aplicativo chamado “$query”. Toca em Apps para ver os nomes que o Android disponibilizou."
        val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: return "O Android não disponibilizou um atalho de abertura para ${app.label}."
        return try {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            "Abrindo ${app.label}."
        } catch (_: Exception) { "Não consegui abrir ${app.label} agora." }
    }

    fun search(query: String): String = try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        "Abri uma pesquisa do Google sobre: $query"
    } catch (_: Exception) { "Não consegui abrir o navegador para pesquisar." }

    fun openSettings(section: String): String {
        val action = when (section.lowercase(Locale.ROOT)) {
            "wifi", "wi-fi", "internet", "rede" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "som", "audio" -> Settings.ACTION_SOUND_SETTINGS
            "tela", "display", "brilho" -> Settings.ACTION_DISPLAY_SETTINGS
            "bateria" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "apps", "aplicativos" -> Settings.ACTION_APPLICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Abrindo as configurações de $section."
        } catch (_: Exception) { "Não consegui abrir essa tela de configurações." }
    }

    fun timer(minutes: Int): String {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, minutes.coerceIn(1, 1440) * 60)
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Timer da Nina")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { context.startActivity(intent); "Abrindo timer de $minutes minutos." }
        catch (_: Exception) { "Não consegui abrir o timer neste aparelho." }
    }

    fun alarm(hour: Int, minute: Int): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            .putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            .putExtra(AlarmClock.EXTRA_MESSAGE, "Alarme da Nina")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { context.startActivity(intent); "Abrindo a criação do alarme." }
        catch (_: Exception) { "Não consegui abrir o alarme." }
    }

    fun event(title: String): String {
        val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { context.startActivity(intent); "Abrindo o calendário para criar: $title." }
        catch (_: Exception) { "Não consegui abrir o calendário." }
    }
}
