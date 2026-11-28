package com.pietro.ninaassistant

import android.content.Context
import org.json.JSONArray
import kotlin.math.exp
import kotlin.math.max
import kotlin.random.Random

/**
 * MLP pequena para classificar intenções. Faz atualização supervisionada online
 * quando a aplicação já identificou um comando por uma regra explícita.
 * Não substitui o modelo generativo Qwen/LLM.
 */
class TinyIntentNet(context: Context) {
    private val labels = listOf("OPEN_APP", "SEARCH", "TIMER", "ALARM", "CALENDAR", "SHOW_BUBBLE", "HIDE_BUBBLE", "SETTINGS", "MEMORY", "USAGE", "HELP", "CHAT")
    private val size = 256
    private val hidden = 32
    private val prefs = context.getSharedPreferences("nina_online_learning", Context.MODE_PRIVATE)
    private val w1 = Array(hidden) { j -> DoubleArray(size) { i -> Random(17 + j * 257 + i).nextDouble(-0.08, 0.08) } }
    private val b1 = DoubleArray(hidden)
    private val w2 = Array(labels.size) { j -> DoubleArray(hidden) { i -> Random(71 + j * 37 + i).nextDouble(-0.08, 0.08) } }
    private val b2 = DoubleArray(labels.size)
    private val examples = listOf(
        "abre abrir aplicativo app iniciar executar youtube whatsapp instagram" to "OPEN_APP",
        "abre spotify maps configurações fotos câmera calculadora" to "OPEN_APP",
        "pesquisa pesquisar procure procura google busca internet encontre" to "SEARCH",
        "pesquise notícias clima previsão assunto na web" to "SEARCH",
        "timer cronômetro contagem regressiva minutos" to "TIMER",
        "alarme despertador acordar horas" to "ALARM",
        "calendário compromisso evento reunião agenda" to "CALENDAR",
        "mostra mostrar aparece bolha nina assistente" to "SHOW_BUBBLE",
        "some esconder ocultar desaparece fecha bolha" to "HIDE_BUBBLE",
        "wifi wi-fi bluetooth configurações ajustes bateria brilho tela" to "SETTINGS",
        "lembra que guarda que anota que minhas memórias apaga memória" to "MEMORY",
        "meu uso do celular aplicativos mais usados tempo de tela" to "USAGE",
        "ajuda comandos funções o que você faz" to "HELP",
        "oi olá bom dia tudo bem conversar" to "CHAT",
        "me explica uma dúvida quero saber sobre" to "CHAT"
    )
    private val counts = mutableMapOf<String, Int>()
    private var helpfulFeedback = 0
    private var correctionFeedback = 0

    init {
        train(examples.map { vector(it.first) to labels.indexOf(it.second) }, 140, 0.035)
        load()
    }

    private fun vector(s: String): DoubleArray {
        val v = DoubleArray(size)
        Regex("[\\p{L}\\p{N}]+").findAll(s.lowercase()).forEach { m ->
            var h = 0x811c9dc5.toInt()
            m.value.forEach { h = (h xor it.code) * 16777619 }
            v[(h and Int.MAX_VALUE) % size] += 1.0
        }
        val sum = max(1.0, v.sum())
        return DoubleArray(size) { v[it] / sum }
    }

    private fun forward(x: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val h = DoubleArray(hidden) { j -> max(0.0, b1[j] + (0 until size).sumOf { i -> w1[j][i] * x[i] }) }
        val z = DoubleArray(labels.size) { k -> b2[k] + (0 until hidden).sumOf { j -> w2[k][j] * h[j] } }
        val mx = z.maxOrNull() ?: 0.0
        val e = DoubleArray(z.size) { exp(z[it] - mx) }
        val sum = e.sum().coerceAtLeast(1e-12)
        return h to DoubleArray(e.size) { e[it] / sum }
    }

    private fun train(data: List<Pair<DoubleArray, Int>>, epochs: Int, lr: Double) {
        repeat(epochs) {
            data.forEach { (x, target) ->
                val (h, p) = forward(x)
                val d2 = DoubleArray(labels.size) { k -> p[k] - if (k == target) 1.0 else 0.0 }
                val d1 = DoubleArray(hidden) { j -> if (h[j] <= 0) 0.0 else labels.indices.sumOf { k -> d2[k] * w2[k][j] } }
                for (k in labels.indices) {
                    for (j in 0 until hidden) w2[k][j] -= lr * d2[k] * h[j]
                    b2[k] -= lr * d2[k]
                }
                for (j in 0 until hidden) {
                    for (i in 0 until size) w1[j][i] -= lr * d1[j] * x[i]
                    b1[j] -= lr * d1[j]
                }
            }
        }
    }

    /** Um passo de gradiente por interação rotulada; taxa pequena para evitar instabilidade. */
    @Synchronized fun learn(text: String, label: String): Boolean {
        val target = labels.indexOf(label)
        if (target < 0 || text.isBlank()) return false
        train(listOf(vector(text) to target), 3, 0.008)
        counts[label] = (counts[label] ?: 0) + 1
        save()
        return true
    }

    /** Reforça uma classificação que o usuário confirmou como útil. */
    @Synchronized fun confirmHelpful(text: String, label: String): Boolean {
        val target = labels.indexOf(label)
        if (target < 0 || text.isBlank()) return false
        train(listOf(vector(text) to target), 2, 0.0025)
        helpfulFeedback++
        counts[label] = (counts[label] ?: 0) + 1
        save()
        return true
    }

    /** Corrige o rótulo com supervisão explícita do usuário. */
    @Synchronized fun correct(text: String, correctLabel: String): Boolean {
        val target = labels.indexOf(correctLabel)
        if (target < 0 || text.isBlank()) return false
        train(listOf(vector(text) to target), 6, 0.008)
        correctionFeedback++
        counts[correctLabel] = (counts[correctLabel] ?: 0) + 1
        save()
        return true
    }

    /** Retorna a rede aos pesos iniciais, mantendo o conjunto-base de treino. */
    @Synchronized fun resetLearning() {
        for (j in 0 until hidden) {
            b1[j] = 0.0
            for (i in 0 until size) {
                w1[j][i] = Random(17 + j * 257 + i).nextDouble(-0.08, 0.08)
            }
        }
        for (j in labels.indices) {
            b2[j] = 0.0
            for (i in 0 until hidden) {
                w2[j][i] = Random(71 + j * 37 + i).nextDouble(-0.08, 0.08)
            }
        }
        counts.clear()
        helpfulFeedback = 0
        correctionFeedback = 0
        train(examples.map { vector(it.first) to labels.indexOf(it.second) }, 140, 0.035)
        save()
    }

    @Synchronized fun availableLabels(): List<String> = labels.toList()

    @Synchronized fun feedbackStats(): Map<String, Int> = mapOf(
        "confirmacoes" to helpfulFeedback,
        "correcoes" to correctionFeedback,
        "treinos" to counts.values.sum()
    )

    @Synchronized fun classify(text: String): Pair<String, Double> {
        val p = forward(vector(text)).second
        val i = p.indices.maxByOrNull { p[it] } ?: labels.lastIndex
        return labels[i] to p[i]
    }

    @Synchronized fun architectureStats(): Map<String, Int> = mapOf(
        "entrada" to size,
        "oculta" to hidden,
        "classes" to labels.size,
        "parametros" to (size * hidden + hidden + hidden * labels.size + labels.size)
    )

    @Synchronized fun learningStats(): Map<String, Int> = counts.toMap()

    private fun save() {
        fun encode(values: DoubleArray) = JSONArray().also { a -> values.forEach { a.put(it) } }
        val root = org.json.JSONObject()
        root.put("schemaVersion", 2)
        root.put("w1", JSONArray().also { a -> w1.forEach { a.put(encode(it)) } })
        root.put("b1", encode(b1))
        root.put("w2", JSONArray().also { a -> w2.forEach { a.put(encode(it)) } })
        root.put("b2", encode(b2))
        root.put("counts", org.json.JSONObject().also { o -> counts.forEach { (k,v) -> o.put(k,v) } })
        root.put("helpfulFeedback", helpfulFeedback)
        root.put("correctionFeedback", correctionFeedback)
        prefs.edit().putString("weights", root.toString()).apply()
    }

    private fun load() {
        val raw = prefs.getString("weights", null) ?: return
        try {
            val root = org.json.JSONObject(raw)
            if (root.optInt("schemaVersion", 0) != 2) {
                prefs.edit().remove("weights").apply()
                return
            }
            fun readArray(array: JSONArray, target: DoubleArray) {
                for (i in target.indices) target[i] = array.getDouble(i)
            }
            val a1 = root.getJSONArray("w1")
            val a2 = root.getJSONArray("w2")
            for (j in 0 until hidden) readArray(a1.getJSONArray(j), w1[j])
            readArray(root.getJSONArray("b1"), b1)
            for (j in labels.indices) readArray(a2.getJSONArray(j), w2[j])
            readArray(root.getJSONArray("b2"), b2)
            val savedCounts = root.optJSONObject("counts") ?: org.json.JSONObject()
            labels.forEach { label -> counts[label] = savedCounts.optInt(label, 0) }
            helpfulFeedback = root.optInt("helpfulFeedback", 0)
            correctionFeedback = root.optInt("correctionFeedback", 0)
        } catch (_: Exception) {
            prefs.edit().remove("weights").apply()
            counts.clear()
        }
    }
}
