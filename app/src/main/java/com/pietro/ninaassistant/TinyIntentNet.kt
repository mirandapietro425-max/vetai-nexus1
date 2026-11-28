package com.pietro.ninaassistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.max
import kotlin.random.Random

/**
 * MLP local para classificar intenções.
 * Usa vetor bag-of-words com hashing, retropropagação e replay balanceado
 * de exemplos. Não é o modelo generativo Qwen/LLM.
 */
class TinyIntentNet(context: Context) {
    private val labels = listOf(
        "OPEN_APP", "SEARCH", "TIMER", "ALARM", "CALENDAR",
        "SHOW_BUBBLE", "HIDE_BUBBLE", "SETTINGS", "MEMORY",
        "USAGE", "HELP", "CHAT"
    )
    private val size = 256
    private val hidden = 32
    private val prefs = context.getSharedPreferences("nina_online_learning", Context.MODE_PRIVATE)
    private val w1 = Array(hidden) { DoubleArray(size) }
    private val b1 = DoubleArray(hidden)
    private val w2 = Array(labels.size) { DoubleArray(hidden) }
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
    private val replay = mutableListOf<Pair<DoubleArray, Int>>()
    private var helpfulFeedback = 0
    private var correctionFeedback = 0

    init {
        resetToBaseWeights()
        load()
    }

    /** Vetor de frequência normalizada em 256 dimensões com hashing determinístico. */
    private fun vector(s: String): DoubleArray {
        val v = DoubleArray(size)
        Regex("[\\p{L}\\p{N}]+").findAll(s.lowercase()).forEach { match ->
            var hash = 0x811c9dc5.toInt()
            match.value.forEach { hash = (hash xor it.code) * 16777619 }
            v[(hash and Int.MAX_VALUE) % size] += 1.0
        }
        val sum = max(1.0, v.sum())
        return DoubleArray(size) { v[it] / sum }
    }

    private fun forward(x: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val h = DoubleArray(hidden) { j ->
            max(0.0, b1[j] + (0 until size).sumOf { i -> w1[j][i] * x[i] })
        }
        val z = DoubleArray(labels.size) { k ->
            b2[k] + (0 until hidden).sumOf { j -> w2[k][j] * h[j] }
        }
        val maximum = z.maxOrNull() ?: 0.0
        val exponentials = DoubleArray(z.size) { exp(z[it] - maximum) }
        val total = exponentials.sum().coerceAtLeast(1e-12)
        return h to DoubleArray(exponentials.size) { exponentials[it] / total }
    }

    /** Gradiente descendente para um minibatch de vetores já rotulados. */
    private fun train(data: List<Pair<DoubleArray, Int>>, epochs: Int, learningRate: Double) {
        if (data.isEmpty()) return
        repeat(epochs) {
            data.forEach { (x, target) ->
                val (hiddenValues, probabilities) = forward(x)
                val outputGradient = DoubleArray(labels.size) { k ->
                    probabilities[k] - if (k == target) 1.0 else 0.0
                }
                val hiddenGradient = DoubleArray(hidden) { j ->
                    if (hiddenValues[j] <= 0.0) 0.0
                    else labels.indices.sumOf { k -> outputGradient[k] * w2[k][j] }
                }
                for (k in labels.indices) {
                    for (j in 0 until hidden) {
                        w2[k][j] -= learningRate * outputGradient[k] * hiddenValues[j]
                    }
                    b2[k] -= learningRate * outputGradient[k]
                }
                for (j in 0 until hidden) {
                    for (i in 0 until size) {
                        w1[j][i] -= learningRate * hiddenGradient[j] * x[i]
                    }
                    b1[j] -= learningRate * hiddenGradient[j]
                }
            }
        }
    }

    /** Recria a rede original e os exemplos-base. */
    private fun resetToBaseWeights() {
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
        replay.clear()
        val base = examples.map { vector(it.first) to labels.indexOf(it.second) }
        replay.addAll(base)
        train(base, 140, 0.035)
    }

    private fun rememberSample(features: DoubleArray, target: Int) {
        val existing = replay.indexOfFirst { it.first.contentEquals(features) }
        if (existing >= 0) replay[existing] = features to target
        else replay.add(features to target)
        while (replay.size > 120) replay.removeAt(0)
    }

    /** Até três amostras recentes por classe, para reduzir esquecimento de classes antigas. */
    private fun balancedReplayBatch(): List<Pair<DoubleArray, Int>> =
        replay.groupBy { it.second }.values.flatMap { samples -> samples.takeLast(3) }.take(36)

    /** Treina com o rótulo identificado pelas regras explícitas do aplicativo. */
    @Synchronized fun learn(text: String, label: String): Boolean {
        val target = labels.indexOf(label)
        if (target < 0 || text.isBlank()) return false
        rememberSample(vector(text), target)
        train(balancedReplayBatch(), 1, 0.0035)
        counts[label] = (counts[label] ?: 0) + 1
        save()
        return true
    }

    /** Reforça com pouca intensidade uma classificação que o usuário aprovou. */
    @Synchronized fun confirmHelpful(text: String, label: String): Boolean {
        val target = labels.indexOf(label)
        if (target < 0 || text.isBlank()) return false
        rememberSample(vector(text), target)
        train(balancedReplayBatch(), 2, 0.0025)
        helpfulFeedback++
        counts[label] = (counts[label] ?: 0) + 1
        save()
        return true
    }

    /** A correção substitui o rótulo anterior do mesmo vetor e retreina o replay. */
    @Synchronized fun correct(text: String, correctLabel: String): Boolean {
        val target = labels.indexOf(correctLabel)
        if (target < 0 || text.isBlank()) return false
        rememberSample(vector(text), target)
        train(balancedReplayBatch(), 4, 0.006)
        correctionFeedback++
        counts[correctLabel] = (counts[correctLabel] ?: 0) + 1
        save()
        return true
    }

    /** Zera o aprendizado pessoal e retorna ao treinamento-base. */
    @Synchronized fun resetLearning() {
        resetToBaseWeights()
        counts.clear()
        helpfulFeedback = 0
        correctionFeedback = 0
        save()
    }

    @Synchronized fun availableLabels(): List<String> = labels.toList()

    @Synchronized fun feedbackStats(): Map<String, Int> = mapOf(
        "confirmacoes" to helpfulFeedback,
        "correcoes" to correctionFeedback,
        "treinos" to counts.values.sum(),
        "amostras" to replay.size
    )

    @Synchronized fun classify(text: String): Pair<String, Double> {
        val probabilities = forward(vector(text)).second
        val index = probabilities.indices.maxByOrNull { probabilities[it] } ?: labels.lastIndex
        return labels[index] to probabilities[index]
    }

    @Synchronized fun learningStats(): Map<String, Int> = counts.toMap()

    @Synchronized fun architectureStats(): Map<String, Int> = mapOf(
        "entrada" to size,
        "oculta" to hidden,
        "classes" to labels.size,
        "parametros" to (size * hidden + hidden + hidden * labels.size + labels.size)
    )

    private fun save() {
        fun encode(values: DoubleArray) =
            JSONArray().also { array -> values.forEach { array.put(it) } }
        fun encodeSparse(values: DoubleArray) = JSONArray().also { pairs ->
            values.forEachIndexed { index, value ->
                if (value != 0.0) pairs.put(JSONArray().put(index).put(value))
            }
        }

        val root = JSONObject()
        root.put("schemaVersion", 4)
        root.put("w1", JSONArray().also { array -> w1.forEach { array.put(encode(it)) } })
        root.put("b1", encode(b1))
        root.put("w2", JSONArray().also { array -> w2.forEach { array.put(encode(it)) } })
        root.put("b2", encode(b2))
        root.put("counts", JSONObject().also { obj -> counts.forEach { (key, value) -> obj.put(key, value) } })
        root.put("helpfulFeedback", helpfulFeedback)
        root.put("correctionFeedback", correctionFeedback)
        root.put("replay", JSONArray().also { array ->
            replay.forEach { (features, target) ->
                array.put(JSONObject().put("label", labels[target]).put("vector", encodeSparse(features)))
            }
        })
        prefs.edit().putString("weights", root.toString()).apply()
    }

    private fun load() {
        val raw = prefs.getString("weights", null) ?: return
        try {
            val root = JSONObject(raw)
            if (root.optInt("schemaVersion", 0) != 4) {
                prefs.edit().remove("weights").apply()
                return
            }

            fun readArray(array: JSONArray, target: DoubleArray) {
                require(array.length() == target.size) { "Incompatible neural array size" }
                for (i in target.indices) target[i] = array.getDouble(i)
            }

            val savedW1 = root.getJSONArray("w1")
            val savedW2 = root.getJSONArray("w2")
            require(savedW1.length() == hidden && savedW2.length() == labels.size) {
                "Incompatible neural matrix dimensions"
            }
            for (j in 0 until hidden) readArray(savedW1.getJSONArray(j), w1[j])
            readArray(root.getJSONArray("b1"), b1)
            for (j in labels.indices) readArray(savedW2.getJSONArray(j), w2[j])
            readArray(root.getJSONArray("b2"), b2)

            counts.clear()
            val savedCounts = root.optJSONObject("counts") ?: JSONObject()
            labels.forEach { label -> counts[label] = savedCounts.optInt(label, 0) }
            helpfulFeedback = root.optInt("helpfulFeedback", 0)
            correctionFeedback = root.optInt("correctionFeedback", 0)

            val savedReplay = root.optJSONArray("replay")
            if (savedReplay != null) {
                replay.clear()
                for (i in 0 until savedReplay.length()) {
                    val sample = savedReplay.optJSONObject(i) ?: continue
                    val target = labels.indexOf(sample.optString("label"))
                    val values = sample.optJSONArray("vector") ?: continue
                    if (target < 0) continue
                    val features = DoubleArray(size)
                    for (pairIndex in 0 until values.length()) {
                        val pair = values.optJSONArray(pairIndex) ?: continue
                        val featureIndex = pair.optInt(0, -1)
                        if (featureIndex in 0 until size) {
                            features[featureIndex] = pair.optDouble(1, 0.0)
                        }
                    }
                    replay.add(features to target)
                }
            }
            if (replay.isEmpty()) {
                replay.addAll(examples.map { vector(it.first) to labels.indexOf(it.second) })
            }
        } catch (_: Exception) {
            prefs.edit().remove("weights").apply()
            counts.clear()
            helpfulFeedback = 0
            correctionFeedback = 0
            resetToBaseWeights()
        }
    }
}
