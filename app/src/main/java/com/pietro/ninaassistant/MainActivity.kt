package com.pietro.ninaassistant

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

data class ChatLine(val user: Boolean, val text: String)
class MainActivity : ComponentActivity() {
    private lateinit var actions: AssistantActions
    private val brain by lazy { TinyIntentNet() }
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); actions=AssistantActions(this); setContent { Screen() } }
    @Composable private fun Screen() {
        var input by remember { mutableStateOf("") }; var appCount by remember { mutableIntStateOf(actions.installedApps().size) }
        val lines = remember { mutableStateListOf(ChatLine(false, "Oi! Sou a Nina. Posso abrir apps, pesquisar, criar timers, alarmes e eventos. Minha inteligência de conversa geral ainda será adicionada.")) }
        val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> input = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: input }
        val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if(ok) { val i=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"pt-BR"); try { speech.launch(i) } catch (_:Exception){} } }
        fun send() {
            val q=input.trim(); if(q.isEmpty()) return; lines.add(ChatLine(true,q)); val (kind,score)=brain.classify(q); val low=q.lowercase(Locale("pt","BR"))
            val answer=when {
                low.startsWith("abre ") || low.startsWith("abrir ") -> actions.openApp(q.replace(Regex("(?i)^(abre|abrir)( o| a)?\\s*"),""))
                low.startsWith("pesquisa ") || low.startsWith("procura ") || low.startsWith("pesquise ") || low.startsWith("procure ") -> actions.search(q.replace(Regex("(?i)^(pesquisa|pesquise|procura|procure)( no google)?\\s*"),""))
                Regex("(?i)timer.*?(\\d+)|(\\d+)\\s*min").containsMatchIn(q) -> actions.timer(Regex("\\d+").find(q)?.value?.toIntOrNull() ?: 1)
                low.contains("mostra") && low.contains("bolha") -> { if(Settings.canDrawOverlays(this@MainActivity)) startService(Intent(this@MainActivity,OverlayService::class.java)) else startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))); "Vou mostrar a bolha quando a permissão for concedida." }
                low.contains("some") || low.contains("esconde") || low.contains("oculta") -> { stopService(Intent(this@MainActivity,OverlayService::class.java)); "Bolha escondida." }
                low.startsWith("alarme ") -> { val m=Regex("(\\d{1,2}):(\\d{2})").find(q); if(m!=null) actions.alarm(m.groupValues[1].toInt(),m.groupValues[2].toInt()) else "Diz o horário, por exemplo: alarme 07:30." }
                low.startsWith("evento ") || low.startsWith("compromisso ") -> actions.event(q.substringAfter(" "))
                kind=="HELP" -> "Posso abrir apps, pesquisar no Google, criar timers, alarmes e eventos. Ex.: abre YouTube; pesquisa planetas; timer 5 minutos; alarme 07:30."
                else -> "Ainda não tenho um modelo de conversa geral instalado. Posso executar comandos locais e pesquisar na internet quando houver conexão."
            }
            lines.add(ChatLine(false,answer)); input=""
        }
        MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFFB8A4FF),background=Color(0xFF101018),surface=Color(0xFF20202D))) {
            Surface(Modifier.fillMaxSize(),color=Color(0xFF101018)) { Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) { Surface(Modifier.size(44.dp),shape=CircleShape,color=Color(0xFF6750A4)) { Box(contentAlignment=Alignment.Center){ Text("N",color=Color.White,fontSize=24.sp) } }; Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)){ Text("Nina",color=Color.White,fontSize=23.sp); Text("Assistente local • sem API de LLM",color=Color.LightGray,fontSize=11.sp) }; TextButton(onClick={appCount=actions.installedApps().size}){Text("Apps") } }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){ OutlinedButton(onClick={ if(Settings.canDrawOverlays(this@MainActivity)) startService(Intent(this@MainActivity,OverlayService::class.java)) else startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))) }){Text("Mostrar bolha")}; OutlinedButton(onClick={stopService(Intent(this@MainActivity,OverlayService::class.java))}){Text("Esconder") } }
                Text("Aplicativos localizados: $appCount",color=Color.LightGray,fontSize=11.sp)
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)){ items(lines){ line -> Row(Modifier.fillMaxWidth(),horizontalArrangement=if(line.user) Arrangement.End else Arrangement.Start){ Surface(color=if(line.user) Color(0xFF493B70) else Color(0xFF242433),shape=RoundedCornerShape(15.dp)){ Text(line.text,Modifier.padding(12.dp),color=Color.White) } } } }
                Row(verticalAlignment=Alignment.CenterVertically){ IconButton(onClick={mic.launch(Manifest.permission.RECORD_AUDIO)}){Icon(Icons.Default.Mic,contentDescription="Falar",tint=Color.White)}; OutlinedTextField(input,{input=it},Modifier.weight(1f),placeholder={Text("Fala com a Nina…")},singleLine=true); IconButton(onClick={send}){Icon(Icons.Default.Send,contentDescription="Enviar",tint=Color.White)} }
            } }
        }
    }
}
