package com.pietro.ninaassistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import java.util.Locale

data class InstalledApp(val label: String, val packageName: String)
class AssistantActions(private val context: Context) {
    fun installedApps(): List<InstalledApp> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return context.packageManager.queryIntentActivities(i, 0).map { InstalledApp(it.loadLabel(context.packageManager).toString(), it.activityInfo.packageName) }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale("pt", "BR")) }
    }
    fun openApp(q: String): String {
        val app = installedApps().firstOrNull { it.label.contains(q, true) || q.contains(it.label, true) } ?: return "Não encontrei o aplicativo “$q”."
        val i = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return "O Android não liberou a abertura desse app."
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); context.startActivity(i); return "Abrindo ${app.label}."
    }
    fun search(q: String): String { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return "Pesquisando no Google: $q" }
    fun timer(min: Int): String { val i = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, min.coerceIn(1, 1440) * 60).putExtra(AlarmClock.EXTRA_MESSAGE, "Timer da Nina").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); return try { context.startActivity(i); "Abrindo timer de $min minutos." } catch (_: Exception) { "Não consegui abrir o timer." } }
    fun alarm(h: Int, m: Int): String { val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h.coerceIn(0,23)).putExtra(AlarmClock.EXTRA_MINUTES, m.coerceIn(0,59)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); return try { context.startActivity(i); "Abrindo criação do alarme." } catch (_: Exception) { "Não consegui abrir o alarme." } }
    fun event(t: String): String { val i = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, t).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); return try { context.startActivity(i); "Abrindo calendário para criar: $t" } catch (_: Exception) { "Não consegui abrir o calendário." } }
}
