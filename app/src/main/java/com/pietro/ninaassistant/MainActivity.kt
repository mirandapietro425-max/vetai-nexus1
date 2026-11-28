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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

data class ChatLine(val user: Boolean, val text: String)

class MainActivity : ComponentActivity() {
    private lateinit var actions: AssistantActions
    private val brain by lazy { TinyIntentNet(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actions = AssistantActions(this)
        setContent { NinaScreen() }
    }

    @Composable
    private fun NinaScreen() {
        var input by remember { mutableStateOf("") }
        var apps by remember { mutableStateOf(actions.installedApps()) }
        var showApps by remember { mutableStateOf(false) }
        val memory = remember { LocalMemoryStore(this@MainActivity) }
        val modelDownloader = remember { LocalModelDownload(this@MainActivity) }
        var downloadStatus by remember { mutableStateOf(modelDownloader.status()) }
        var learningStats by remember { mutableStateOf(brain.learningStats()) }
        val usageInsights = remember { UsageInsights(this@MainActivity) }
        var usageAllowed by remember { mutableStateOf(usageInsights.hasAccess()) }
        var usageRows by remember { mutableStateOf(emptyList<UsageInsight>()) }
        val uiScope = rememberCoroutineScope()
        var lastTrainingText by remember { mutableStateOf("") }
        var lastTrainingLabel by remember { mutableStateOf("CHAT") }
        var feedbackMessage by remember { mutableStateOf("") }
        var feedbackSubmitted by remember { mutableStateOf(false) }
        var feedbackStats by remember { mutableStateOf(brain.feedbackStats()) }
        var showCorrectionDialog by remember { mutableStateOf(false) }
        var showResetLearningDialog by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            while (true) {
                downloadStatus = modelDownloader.status()
                val usageSnapshot = withContext(Dispatchers.IO) {
                    val allowed = usageInsights.hasAccess()
                    allowed to if (allowed) usageInsights.lastSevenDays() else emptyList()
                }
                usageAllowed = usageSnapshot.first
                usageRows = usageSnapshot.second
                delay(30000)
            }
        }
        val lines = remember {
            mutableStateListOf(
                ChatLine(false, "Oi! Sou a Nina. Já consigo abrir aplicativos, pesquisar no Google, abrir configurações e criar timers, alarmes e eventos. Também posso guardar lembretes localmente. Minha conversa geral inteligente ainda depende da integração do modelo local.")
            )
        }
        val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) input = spoken
        }
        val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com a Nina")
                try { speech.launch(intent) } catch (_: Exception) { lines.add(ChatLine(false, "O reconhecedor de voz não está disponível neste aparelho.")) }
            } else lines.add(ChatLine(false, "Preciso da permissão do microfone para reconhecer tua fala."))
        }

        fun send() {
            val question = input.trim()
            if (question.isEmpty()) return
            lines.add(ChatLine(true, question))
            val learnedCategory = memory.learnFromUserMessage(question)
            val normalized = question.lowercase(Locale("pt", "BR"))
            val (intent, confidence) = brain.classify(question)
            // Rótulos confiáveis vêm de comandos reconhecidos pelas regras explícitas.
            val trainingLabel = when {
                normalized.startsWith("lembra que ") || normalized.startsWith("guarda que ") ||
                    normalized.startsWith("anota que ") || normalized.startsWith("lembre que ") ||
                    (normalized.contains("o que") && (normalized.contains("lembra") ||
                        normalized.contains("memoria") || normalized.contains("memória"))) ||
                    normalized.startsWith("minhas memorias") || normalized.startsWith("minhas memórias") ||
                    normalized.startsWith("esquece todas as memorias") || normalized.startsWith("apaga minhas memorias") ||
                    normalized.startsWith("apaga minhas memórias") -> "MEMORY"
                normalized.contains("meu uso do celular") || normalized.contains("aplicativos mais usados") ||
                    normalized.contains("o que eu mais uso") || normalized.contains("tempo de tela") -> "USAGE"
                normalized.startsWith("abre configuracoes") || normalized.startsWith("abre configurações") ||
                    normalized.startsWith("abre wifi") || normalized.startsWith("abre wi-fi") ||
                    normalized.startsWith("abre internet") || normalized.startsWith("abre bluetooth") ||
                    normalized.startsWith("abre bateria") || normalized.startsWith("abre brilho") ||
                    normalized.startsWith("abre tela") -> "SETTINGS"
                normalized.contains("mostra") && normalized.contains("bolha") -> "SHOW_BUBBLE"
                normalized.contains("some") || normalized.contains("esconde") || normalized.contains("oculta") -> "HIDE_BUBBLE"
                normalized.startsWith("pesquisa ") || normalized.startsWith("pesquise ") ||
                    normalized.startsWith("procura ") || normalized.startsWith("procure ") ||
                    normalized.startsWith("busca ") -> "SEARCH"
                Regex("(?i)timer.*?(\\d+)|(\\d+)\\s*min").containsMatchIn(question) -> "TIMER"
                normalized.startsWith("alarme ") -> "ALARM"
                normalized.startsWith("evento ") || normalized.startsWith("compromisso ") -> "CALENDAR"
                normalized.startsWith("ajuda") || normalized.startsWith("o que você faz") -> "HELP"
                normalized.startsWith("abre ") || normalized.startsWith("abrir ") -> "OPEN_APP"
                else -> "CHAT"
            }
            lastTrainingText = question
            lastTrainingLabel = trainingLabel
            feedbackMessage = ""
            feedbackSubmitted = false
            brain.learn(question, trainingLabel)
            learningStats = brain.learningStats()
            feedbackStats = brain.feedbackStats()

            val answer = when {
                normalized.startsWith("lembra que ") || normalized.startsWith("guarda que ") ||
                    normalized.startsWith("anota que ") || normalized.startsWith("lembre que ") -> {
                    val value = question.substringAfter(" que ", "").trim().ifBlank { question.substringAfter(" ", "").trim() }
                    if (memory.remember(value)) "Guardei na memória deste celular: $value"
                    else "Não consegui guardar. Tenta escrever a informação de outra forma."
                }
                (normalized.contains("o que") && (normalized.contains("lembra") || normalized.contains("memoria") || normalized.contains("memória"))) ||
                    normalized.startsWith("minhas memorias") || normalized.startsWith("minhas memórias") -> {
                    val saved = memory.memories()
                    if (saved.isEmpty()) "Ainda não guardei nenhuma memória. Podes dizer: “Nina, lembra que...”"
                    else "Estas são as informações guardadas neste celular:\n• " + saved.takeLast(12).joinToString("\n• ")
                }
                normalized.contains("meu uso do celular") || normalized.contains("aplicativos mais usados") ||
                    normalized.contains("o que eu mais uso") || normalized.contains("tempo de tela") ->
                    usageInsights.assistantSummary()
                normalized.startsWith("esquece todas as memorias") || normalized.startsWith("apaga minhas memorias") ||
                    normalized.startsWith("apaga minhas memórias") -> {
                    memory.forgetAll()
                    "Apaguei as memórias locais que a Nina tinha guardado."
                }
                normalized.startsWith("abre configuracoes") || normalized.startsWith("abre configurações") ->
                    actions.openSettings("gerais")
                normalized.startsWith("abre wifi") || normalized.startsWith("abre wi-fi") ||
                    normalized.startsWith("abre internet") -> actions.openSettings("wifi")
                normalized.startsWith("abre bluetooth") -> actions.openSettings("bluetooth")
                normalized.startsWith("abre bateria") -> actions.openSettings("bateria")
                normalized.startsWith("abre brilho") || normalized.startsWith("abre tela") -> actions.openSettings("tela")
                normalized.startsWith("abre ") || normalized.startsWith("abrir ") ->
                    actions.openApp(question.replace(Regex("(?i)^(abre|abrir)( o| a)?\\s*"), ""))
                normalized.startsWith("pesquisa ") || normalized.startsWith("pesquise ") ||
                    normalized.startsWith("procura ") || normalized.startsWith("procure ") ||
                    normalized.startsWith("busca ") -> {
                    val query = question.replace(Regex("(?i)^(pesquisa|pesquise|procura|procure|busca)( no google)?\\s*"), "").trim()
                    if (query.isBlank()) "O que queres que eu pesquise?" else actions.search(query)
                }
                Regex("(?i)timer.*?(\\d+)|(\\d+)\\s*min").containsMatchIn(question) ->
                    actions.timer(Regex("\\d+").find(question)?.value?.toIntOrNull() ?: 1)
                normalized.startsWith("alarme ") -> {
                    val match = Regex("(\\d{1,2}):(\\d{2})").find(question)
                    if (match != null) actions.alarm(match.groupValues[1].toInt(), match.groupValues[2].toInt())
                    else "Diz o horário no formato 07:30 para eu abrir a criação do alarme."
                }
                normalized.startsWith("evento ") || normalized.startsWith("compromisso ") ->
                    actions.event(question.substringAfter(" ").ifBlank { "Novo compromisso" })
                normalized.contains("mostra") && normalized.contains("bolha") -> {
                    if (Settings.canDrawOverlays(this@MainActivity)) startService(Intent(this@MainActivity, OverlayService::class.java))
                    else startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    "Vou mostrar a bolha depois que a permissão de sobreposição for concedida."
                }
                normalized.contains("some") || normalized.contains("esconde") || normalized.contains("oculta") -> {
                    stopService(Intent(this@MainActivity, OverlayService::class.java))
                    "Escondi a bolha. A Nina continua disponível pelo aplicativo."
                }
                intent == "HELP" -> "Posso abrir apps, pesquisar no Google, abrir configurações, criar timer, alarme e evento, além de guardar memórias. Exemplos: “abre YouTube”, “pesquisa planetas”, “abre Wi-Fi”, “timer 5 minutos”, “lembra que minha prova é sexta”."
                else -> {
                    val remembered = memory.search(question)
                    val learnedContext = memory.contextFor(question)
                    val knowledge = LocalKnowledge.answer(question)
                    when {
                        remembered.isNotEmpty() && (normalized.contains("lembra") || normalized.contains("eu te disse") || normalized.contains("meu")) ->
                            "Encontrei isto na tua memória local:\n• " + remembered.joinToString("\n• ")
                        knowledge != null -> knowledge + if (learnedContext.isNotBlank()) "\n\nTambém considerei o que aprendi contigo:\n$learnedContext" else ""
                        confidence > 0.7 && intent == "CHAT" ->
                            "Entendi que queres conversar, mas ainda não tenho o modelo de linguagem local instalado. Posso responder a alguns temas básicos offline e executar meus comandos."
                        else -> "Ainda não sei responder isso sem o modelo de linguagem local. Posso pesquisar no Google quando houver internet ou explicar alguns assuntos da minha base offline." + if (learnedCategory != null) "\n\nAprendi uma informação nova sobre $learnedCategory e guardei no aparelho." else ""
                    }
                }
            }
            lines.add(ChatLine(false, answer))
            input = ""
        }

        MaterialTheme(colorScheme = darkColorScheme(
            primary = Color(0xFFB8A4FF),
            background = Color(0xFF101018),
            surface = Color(0xFF20202D)
        )) {
            Surface(Modifier.fillMaxSize(), color = Color(0xFF101018)) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(Modifier.size(44.dp), shape = CircleShape, color = Color(0xFF6750A4)) {
                            Box(contentAlignment = Alignment.Center) { Text("N", color = Color.White, fontSize = 24.sp) }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Nina", color = Color.White, fontSize = 23.sp)
                            Text("Assistente local • memória no aparelho", color = Color.LightGray, fontSize = 11.sp)
                        }
                        TextButton(onClick = { apps = actions.installedApps(); showApps = true }) { Text("Apps") }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            if (Settings.canDrawOverlays(this@MainActivity)) startService(Intent(this@MainActivity, OverlayService::class.java))
                            else startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                        }) { Text("Mostrar bolha") }
                        OutlinedButton(onClick = { stopService(Intent(this@MainActivity, OverlayService::class.java)) }) { Text("Esconder") }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val message = modelDownloader.start()
                            lines.add(ChatLine(false, message))
                            downloadStatus = modelDownloader.status()
                        },
                        enabled = !downloadStatus.active && !downloadStatus.ready
                    ) { Text(if (downloadStatus.active) "Download em andamento" else if (downloadStatus.ready) "Modelo baixado" else "Baixar cérebro local (aprox. 639 MB)") }
                    Text(downloadStatus.message, color = Color.LightGray, fontSize = 11.sp)
                    Text("Apps encontrados: ${apps.size}  •  Memórias: ${memory.memories().size}", color = Color.LightGray, fontSize = 11.sp)
                    Column(Modifier.fillMaxWidth().heightIn(max = 235.dp).verticalScroll(rememberScrollState())) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF20202D))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp)) {
                            Text("Aprendizado da Nina", color = Color.White, fontSize = 14.sp)
                            Text("Vetor ${brain.architectureStats()["entrada"]} → camada ${brain.architectureStats()["oculta"]} → ${brain.architectureStats()["classes"]} classes • ${brain.architectureStats()["parametros"]} parâmetros ajustáveis", color = Color.LightGray, fontSize = 10.sp)
                            Text("Pesos atualizados por retropropagação; feedback pode corrigir o rótulo.", color = Color.LightGray, fontSize = 10.sp)
                            val chartItems = listOf("Apps" to (learningStats["OPEN_APP"] ?: 0), "Pesquisas" to (learningStats["SEARCH"] ?: 0), "Timers" to (learningStats["TIMER"] ?: 0), "Alarmes" to (learningStats["ALARM"] ?: 0), "Agenda" to (learningStats["CALENDAR"] ?: 0), "Ajustes" to (learningStats["SETTINGS"] ?: 0), "Memória" to (learningStats["MEMORY"] ?: 0), "Uso" to (learningStats["USAGE"] ?: 0), "Conversa" to (learningStats["CHAT"] ?: 0), "Ajuda" to (learningStats["HELP"] ?: 0), "Bolha" to ((learningStats["SHOW_BUBBLE"] ?: 0) + (learningStats["HIDE_BUBBLE"] ?: 0)))
                            val maxCount = (chartItems.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                            chartItems.forEach { (label, count) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(label, color = Color.LightGray, fontSize = 10.sp, modifier = Modifier.width(76.dp))
                                    LinearProgressIndicator(progress = { count.toFloat() / maxCount.toFloat() }, modifier = Modifier.weight(1f).height(7.dp), color = Color(0xFFB8A4FF), trackColor = Color(0xFF393747))
                                    Text(" $count", color = Color.White, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF20202D))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Feedback e correção", color = Color.White, fontSize = 14.sp)
                            Text("A Nina ajusta os pesos da rede de intenções com tua avaliação.", color = Color.LightGray, fontSize = 10.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        brain.confirmHelpful(lastTrainingText, lastTrainingLabel)
                                        learningStats = brain.learningStats()
                                        feedbackStats = brain.feedbackStats()
                                        feedbackMessage = "Confirmação registrada e pesos atualizados."
                                        feedbackSubmitted = true
                                    },
                                    enabled = lastTrainingText.isNotBlank() && !feedbackSubmitted
                                ) { Text("Entendeu certo") }
                                OutlinedButton(
                                    onClick = { showCorrectionDialog = true },
                                    enabled = lastTrainingText.isNotBlank() && !feedbackSubmitted
                                ) { Text("Corrigir") }
                            }
                            Text(
                                "Treinos: ${feedbackStats["treinos"] ?: 0}  •  Amostras: ${feedbackStats["amostras"] ?: 0}  •  Confirmações: ${feedbackStats["confirmacoes"] ?: 0}  •  Correções: ${feedbackStats["correcoes"] ?: 0}",
                                color = Color.LightGray, fontSize = 10.sp
                            )
                            if (feedbackMessage.isNotBlank()) Text(feedbackMessage, color = Color(0xFFB8A4FF), fontSize = 11.sp)
                            TextButton(onClick = { showResetLearningDialog = true }) { Text("Zerar aprendizado da rede") }
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF20202D))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Padrões de uso • últimos 7 dias", color = Color.White, fontSize = 14.sp)
                            Text("Somente tempo de tela por aplicativo; sem ler mensagens ou conteúdo.", color = Color.LightGray, fontSize = 10.sp)
                            if (!usageAllowed) {
                                Text("Ative Acesso ao uso nas configurações do Android para liberar os gráficos.", color = Color.LightGray, fontSize = 11.sp)
                                OutlinedButton(onClick = { startActivity(usageInsights.settingsIntent()) }) {
                                    Text("Autorizar análise de uso")
                                }
                            } else if (usageRows.isEmpty()) {
                                Text("Ainda não há estatísticas disponíveis para os últimos 7 dias.", color = Color.LightGray, fontSize = 11.sp)
                                TextButton(onClick = { uiScope.launch { usageRows = withContext(Dispatchers.IO) { usageInsights.lastSevenDays() } } }) { Text("Atualizar") }
                            } else {
                                val categoryRows = usageRows.groupBy { it.category }
                                    .map { (category, rows) -> category to rows.sumOf { it.minutes } }
                                    .sortedByDescending { it.second }
                                val maxMinutes = (categoryRows.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
                                categoryRows.forEach { (category, minutes) ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(category, color = Color.LightGray, fontSize = 10.sp, modifier = Modifier.width(90.dp))
                                        LinearProgressIndicator(
                                            progress = { minutes.toFloat() / maxMinutes.toFloat() },
                                            modifier = Modifier.weight(1f).height(7.dp),
                                            color = Color(0xFF8BC6A8),
                                            trackColor = Color(0xFF393747)
                                        )
                                        Text(" ${minutes / 60}h ${minutes % 60}m", color = Color.White, fontSize = 10.sp)
                                    }
                                }
                                Divider(color = Color(0xFF393747))
                                Text("Aplicativos mais usados", color = Color.White, fontSize = 11.sp)
                                usageRows.take(5).forEach { row ->
                                    Text("${row.appName} • ${row.category} • ${row.minutes / 60}h ${row.minutes % 60}min", color = Color.LightGray, fontSize = 10.sp)
                                }
                                TextButton(onClick = { uiScope.launch { usageRows = withContext(Dispatchers.IO) { usageInsights.lastSevenDays() } } }) { Text("Atualizar análise") }
                            }
                        }
                    }
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(lines) { line ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (line.user) Arrangement.End else Arrangement.Start) {
                                Surface(color = if (line.user) Color(0xFF493B70) else Color(0xFF242433), shape = RoundedCornerShape(15.dp)) {
                                    Text(line.text, Modifier.padding(12.dp), color = Color.White)
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { mic.launch(Manifest.permission.RECORD_AUDIO) }) {
                            Icon(Icons.Default.Mic, contentDescription = "Falar", tint = Color.White)
                        }
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Fala com a Nina…") },
                            singleLine = true
                        )
                        IconButton(onClick = { send() }) {
                            Icon(Icons.Default.Send, contentDescription = "Enviar", tint = Color.White)
                        }
                    }
                }
            }
        }

        if (showResetLearningDialog) {
            AlertDialog(
                onDismissRequest = { showResetLearningDialog = false },
                title = { Text("Zerar aprendizado?") },
                text = { Text("Os pesos aprendidos e os contadores serão apagados. A rede será treinada novamente apenas com os exemplos originais. As memórias pessoais não serão apagadas.") },
                confirmButton = {
                    TextButton(onClick = {
                        brain.resetLearning()
                        learningStats = brain.learningStats()
                        feedbackStats = brain.feedbackStats()
                        feedbackMessage = "Aprendizado da rede reiniciado."
                        feedbackSubmitted = false
                        lastTrainingText = ""
                        showResetLearningDialog = false
                    }) { Text("Zerar rede") }
                },
                dismissButton = {
                    TextButton(onClick = { showResetLearningDialog = false }) { Text("Cancelar") }
                }
            )
        }

        if (showCorrectionDialog) {
            AlertDialog(
                onDismissRequest = { showCorrectionDialog = false },
                title = { Text("Qual era a intenção correta?") },
                text = {
                    Column {
                        brain.availableLabels().forEach { label ->
                            val display = when (label) {
                                "OPEN_APP" -> "Abrir aplicativo"
                                "SEARCH" -> "Pesquisar"
                                "TIMER" -> "Timer"
                                "ALARM" -> "Alarme"
                                "CALENDAR" -> "Agenda"
                                "SETTINGS" -> "Configurações"
                                "MEMORY" -> "Memória"
                                "USAGE" -> "Análise de uso"
                                "SHOW_BUBBLE" -> "Mostrar bolha"
                                "HIDE_BUBBLE" -> "Esconder bolha"
                                "HELP" -> "Ajuda"
                                else -> "Conversa"
                            }
                            TextButton(
                                onClick = {
                                    brain.correct(lastTrainingText, label)
                                    learningStats = brain.learningStats()
                                    feedbackStats = brain.feedbackStats()
                                    feedbackMessage = "Correção salva: $display. Os pesos foram atualizados."
                                    feedbackSubmitted = true
                                    showCorrectionDialog = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(display, modifier = Modifier.fillMaxWidth()) }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showCorrectionDialog = false }) { Text("Cancelar") }
                }
            )
        }

        if (showApps) {
            AlertDialog(
                onDismissRequest = { showApps = false },
                title = { Text("Aplicativos encontrados") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(apps) { app ->
                            TextButton(
                                onClick = {
                                    val result = actions.openApp(app.label)
                                    lines.add(ChatLine(false, result))
                                    showApps = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(app.label, modifier = Modifier.fillMaxWidth()) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showApps = false }) { Text("Fechar") } }
            )
        }
    }
}
